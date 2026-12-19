package com.bagsgraphics.hmd.ticket;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bagsgraphics.hmd.campus.CampusService;
import com.bagsgraphics.hmd.campus.Category;
import com.bagsgraphics.hmd.campus.Priority;
import com.bagsgraphics.hmd.campus.Room;
import com.bagsgraphics.hmd.common.ApiException;
import com.bagsgraphics.hmd.common.CurrentUser;
import com.bagsgraphics.hmd.common.PageResponse;
import com.bagsgraphics.hmd.fault.FaultService;
import com.bagsgraphics.hmd.fault.FaultType;
import com.bagsgraphics.hmd.file.FileService;
import com.bagsgraphics.hmd.file.FileService.FileContent;
import com.bagsgraphics.hmd.people.PeopleService;
import com.bagsgraphics.hmd.people.Resident;
import com.bagsgraphics.hmd.ticket.TicketDtos.LogEntry;
import com.bagsgraphics.hmd.ticket.TicketDtos.ReportItem;
import com.bagsgraphics.hmd.ticket.TicketDtos.ReportRequest;
import com.bagsgraphics.hmd.ticket.TicketDtos.SimilarTicket;
import com.bagsgraphics.hmd.ticket.TicketDtos.RoomInfo;
import com.bagsgraphics.hmd.ticket.TicketDtos.TicketDetail;
import com.bagsgraphics.hmd.ticket.TicketDtos.TicketSummary;
import com.bagsgraphics.hmd.ticket.TicketDtos.Viewer;
import com.bagsgraphics.hmd.ticket.TicketDtos.Window;
import com.bagsgraphics.hmd.ticket.TicketEvents.TicketReported;
import com.bagsgraphics.hmd.ticket.TicketEvents.TicketStatusChanged;
import com.bagsgraphics.hmd.ticket.TicketEvents.TicketTriaged;
import com.bagsgraphics.hmd.user.User;
import com.bagsgraphics.hmd.user.UserRepository;

/**
 * Public interface of the ticket module. The only class that changes a ticket's status, and it always
 * writes the log row and publishes an event in the same transaction.
 */
@Service
public class TicketService {

    static final int MAX_REPORTS_PER_DAY = 10;
    static final Duration WINDOW = Duration.ofHours(2);
    static final Duration AUTO_CLOSE_AFTER = Duration.ofDays(5);
    static final Duration PHOTO_RETENTION = Duration.ofDays(365);
    static final Duration SIMILAR_WITHIN = Duration.ofDays(7);

    private final TicketRepository tickets;
    private final TicketStatusLogRepository log;
    private final PeopleService people;
    private final CampusService campus;
    private final FileService files;
    private final UserRepository users;
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final ApplicationEventPublisher events;
    private final List<TicketViewerCheck> viewerChecks;
    private final FaultService faults;

    public TicketService(TicketRepository tickets, TicketStatusLogRepository log, PeopleService people, CampusService campus,
                         FileService files, UserRepository users, JdbcTemplate jdbc, ObjectMapper json,
                         ApplicationEventPublisher events, List<TicketViewerCheck> viewerChecks, FaultService faults) {
        this.tickets = tickets;
        this.log = log;
        this.people = people;
        this.campus = campus;
        this.files = files;
        this.users = users;
        this.jdbc = jdbc;
        this.json = json;
        this.events = events;
        this.viewerChecks = viewerChecks;
        this.faults = faults;
    }

    // ---------- student ----------
    /** FR2 + R1: saved first; triage happens after commit and can never lose the report. */
    @Transactional
    public TicketDetail report(ReportRequest req) {
        return reportMany(List.of(new ReportItem(req.faultTypeId(), req.description(), req.spot(), req.photoFileIds())),
                req.preferredWindows()).get(0);
    }

    /** Several faults at once: one ticket each (own trade, artisan and booking), all or none saved. */
    @Transactional
    public List<TicketDetail> reportMany(List<ReportItem> items, List<Window> preferredWindows) {
        UUID me = CurrentUser.requireId();
        Resident resident = people.resident(me)
                .orElseThrow(() -> ApiException.conflict("profile_required", "Add your hostel and room before reporting a fault."));
        Instant now = Instant.now();
        // Lock this student's profile row so parallel reports are counted one after another (no limit bypass by racing).
        jdbc.queryForObject("select user_id from residents where user_id = ? for update", UUID.class, me);
        if (tickets.countByReporterIdAndCreatedAtAfter(me, now.minus(Duration.ofDays(1))) + items.size() > MAX_REPORTS_PER_DAY) {
            throw ApiException.conflict("too_many_reports", "You can report at most " + MAX_REPORTS_PER_DAY + " faults a day.");
        }
        List<Window> windows = normaliseWindows(preferredWindows, now);
        List<UUID> allPhotos = items.stream().flatMap(i -> i.photoFileIds() == null ? java.util.stream.Stream.empty() : i.photoFileIds().stream()).toList();
        if (new HashSet<>(allPhotos).size() != allPhotos.size()) {
            throw ApiException.badRequest("bad_photo", "The same photo was attached twice.");
        }
        allPhotos.forEach(id -> {
            files.requireOwnedImage(id, me);
            Boolean used = jdbc.queryForObject("select exists (select 1 from ticket_photos where file_id = ?)", Boolean.class, id);
            if (Boolean.TRUE.equals(used)) {
                throw ApiException.badRequest("bad_photo", "One of the photos is already attached to another report. Add it again.");
            }
        });

        List<TicketDetail> out = new ArrayList<>();
        for (ReportItem item : items) {
            FaultType fault = item.faultTypeId() == null ? null : faults.require(item.faultTypeId());
            String details = item.description() == null ? "" : item.description().strip();
            if (fault == null && (details.length() < 10 || details.length() > 1000)) {
                throw ApiException.badRequest("description_required", "Describe the fault in 10 to 1000 characters.");
            }
            String description = fault == null ? details : details.isEmpty() ? fault.getName() : fault.getName() + ": " + details;
            if (description.length() > 1000) {
                description = description.substring(0, 1000);
            }
            Ticket t = tickets.saveAndFlush(new Ticket(me, resident.getRoom(), fault == null ? null : fault.getId(), description,
                    item.spot(), toJson(windows)));
            List<UUID> photoIds = item.photoFileIds() == null ? List.of() : item.photoFileIds();
            for (int i = 0; i < photoIds.size(); i++) {
                jdbc.update("insert into ticket_photos (ticket_id, file_id, position) values (?, ?, ?)", t.getId(), photoIds.get(i), i + 1);
            }
            log.save(new TicketStatusLogEntry(t.getId(), null, TicketStatus.OPEN, me, null, now));
            events.publishEvent(new TicketReported(t.getId()));
            out.add(detail(t, me));
        }
        return out;
    }

    /** Open reports of the same fault in the student's block from the last week ("Same fault nearby?"). */
    @Transactional(readOnly = true)
    public List<SimilarTicket> similar(UUID faultTypeId) {
        UUID me = CurrentUser.requireId();
        Resident resident = people.resident(me).orElse(null);
        if (resident == null || faultTypeId == null) {
            return List.of();
        }
        Room room = resident.getRoom();
        List<UUID> ids = jdbc.queryForList("""
                select t.id from tickets t join rooms r on r.id = t.room_id
                where t.fault_type_id = ? and r.hostel_id = ? and r.block = ?
                  and t.status not in ('FIXED', 'CLOSED', 'CANCELLED') and t.created_at > ?
                order by t.created_at desc limit 5
                """, UUID.class, faultTypeId, room.getHostel().getId(), room.getBlock(),
                java.sql.Timestamp.from(Instant.now().minus(SIMILAR_WITHIN)));
        return tickets.findAllById(ids).stream()
                .sorted(java.util.Comparator.comparing(Ticket::getCreatedAt).reversed())
                .map(t -> similarOf(t, me)).toList();
    }

    private static final Set<String> STOP = Set.of("the", "and", "with", "from", "this", "that", "there", "have", "has", "been", "room",
            "my", "is", "it", "in", "on", "of", "to", "a", "an", "not", "no", "since", "beside", "near", "very", "also", "please");

    /** Significant words of a report: lower case, 3+ letters, no filler words. */
    static Set<String> words(String text) {
        Set<String> out = new HashSet<>();
        for (String w : (text == null ? "" : text.toLowerCase(java.util.Locale.ROOT)).split("[^a-z0-9]+")) {
            if (w.length() >= 3 && !STOP.contains(w)) out.add(w.endsWith("s") && !w.endsWith("ss") && w.length() > 3 ? w.substring(0, w.length() - 1) : w);
        }
        return out;
    }

    static final int SIMILAR_CHECKS_PER_HOUR = 60;
    private final Map<UUID, java.util.Deque<Instant>> similarChecks = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * "Same fault nearby?" from what the student is typing: open reports in their block from the last week that look
     * like the same problem. Privacy (security review): matching uses only a fixed maintenance vocabulary (the trades'
     * and fault list's search words), never other words a student wrote, never the spot; the trade must match; and each
     * student gets {@value #SIMILAR_CHECKS_PER_HOUR} checks an hour. Only the other report's trade is shown.
     */
    @Transactional(readOnly = true)
    public List<SimilarTicket> similarByText(String text) {
        UUID me = CurrentUser.requireId();
        Resident resident = people.resident(me).orElse(null);
        Set<String> typed = words(text);
        typed.retainAll(vocabulary());
        if (resident == null || typed.isEmpty() || !allowSimilarCheck(me)) {
            return List.of();
        }
        Room room = resident.getRoom();
        String hay = " " + String.join(" ", typed) + " " + (text == null ? "" : text.toLowerCase(java.util.Locale.ROOT)) + " ";
        UUID typedTrade = null;
        int best = 0;
        for (var e : campus.categoryKeywords().entrySet()) {
            int hits = (int) e.getValue().stream().filter(k -> !k.isBlank() && hay.contains(k)).count();
            if (hits > best) {
                best = hits;
                typedTrade = e.getKey();
            }
        }
        List<UUID> ids = jdbc.queryForList("""
                select t.id from tickets t join rooms r on r.id = t.room_id
                where r.hostel_id = ? and r.block = ? and t.reporter_id <> ?
                  and t.status not in ('FIXED', 'CLOSED', 'CANCELLED') and t.created_at > ?
                order by t.created_at desc limit 50
                """, UUID.class, room.getHostel().getId(), room.getBlock(), me,
                java.sql.Timestamp.from(Instant.now().minus(SIMILAR_WITHIN)));
        if (typedTrade == null) {
            return List.of();
        }
        UUID trade = typedTrade;
        record Scored(Ticket t, int score) {}
        return tickets.findAllById(ids).stream().filter(t -> trade.equals(t.getCategoryId())).map(t -> {
            Set<String> shared = words(t.getDescription()); // maintenance words only: typed was narrowed to the vocabulary
            shared.retainAll(typed);
            return new Scored(t, shared.size());
        }).filter(s -> s.score() >= 1)
                .sorted(java.util.Comparator.comparingInt(Scored::score).reversed().thenComparing(s -> s.t().getCreatedAt(), java.util.Comparator.reverseOrder()))
                .limit(3).map(s -> similarOf(s.t(), me)).toList();
    }

    /** Maintenance words only: the trades' keywords and the fault list's search words, split into single words. */
    private Set<String> vocabulary() {
        Set<String> v = new HashSet<>();
        campus.categoryKeywords().values().forEach(ks -> ks.forEach(k -> v.addAll(words(k))));
        faults.list(null, false).forEach(f -> {
            v.addAll(words(f.name()));
            f.keywords().forEach(k -> v.addAll(words(k)));
        });
        return v;
    }

    private boolean allowSimilarCheck(UUID user) {
        java.util.Deque<Instant> d = similarChecks.computeIfAbsent(user, k -> new java.util.ArrayDeque<>());
        synchronized (d) {
            Instant cutoff = Instant.now().minus(Duration.ofHours(1));
            while (!d.isEmpty() && d.peekFirst().isBefore(cutoff)) d.pollFirst();
            if (d.size() >= SIMILAR_CHECKS_PER_HOUR) {
                return false;
            }
            d.addLast(Instant.now());
            return true;
        }
    }

    /** "Me too": the student has the same fault as an open report in their block; no duplicate ticket. */
    @Transactional
    public SimilarTicket meToo(UUID id) {
        UUID me = CurrentUser.requireId();
        Resident resident = people.resident(me)
                .orElseThrow(() -> ApiException.conflict("profile_required", "Add your hostel and room first."));
        Ticket t = lock(id);
        Room mine = resident.getRoom();
        boolean sameBlock = t.getRoom().getHostel().getId().equals(mine.getHostel().getId()) && t.getRoom().getBlock().equals(mine.getBlock());
        boolean open = !Set.of(TicketStatus.FIXED, TicketStatus.CLOSED, TicketStatus.CANCELLED).contains(t.getStatus());
        if (!sameBlock) {
            throw ApiException.notFound("Ticket");
        }
        if (!open) {
            throw ApiException.conflict("not_open", "That report is already fixed or closed. Report your fault instead.");
        }
        if (!t.getReporterId().equals(me)) {
            jdbc.update("insert into ticket_me_too (ticket_id, user_id, created_at) values (?, ?, now()) on conflict do nothing", id, me);
        }
        return similarOf(t, me);
    }

    /** Staff only: other faults in the same room, newest first (e.g. the third socket fault this term). */
    @Transactional(readOnly = true)
    public List<TicketSummary> roomHistory(UUID id) {
        UUID me = CurrentUser.requireId();
        if (!CurrentUser.hasAuthority("tickets:manage") && !CurrentUser.hasAuthority("jobs:work")) {
            throw ApiException.notFound("Ticket");
        }
        Ticket t = requireViewable(id, me);
        List<Ticket> past = tickets.findTop10ByRoomIdAndIdNotOrderByCreatedAtDesc(t.getRoom().getId(), t.getId());
        return past.stream().map(summarizer(past)).toList();
    }

    private SimilarTicket similarOf(Ticket t, UUID me) {
        Integer count = jdbc.queryForObject("select count(*) from ticket_me_too where ticket_id = ?", Integer.class, t.getId());
        Boolean joined = jdbc.queryForObject("select exists (select 1 from ticket_me_too where ticket_id = ? and user_id = ?)",
                Boolean.class, t.getId(), me);
        String fault = faults.find(t.getFaultTypeId()).map(FaultType::getName)
                .orElseGet(() -> t.getCategoryId() == null ? "A fault" : campus.category(t.getCategoryId()).getName() + " fault");
        return new SimilarTicket(t.getId(), t.label(), fault, t.getRoom().getBlock(), t.getCreatedAt(), count == null ? 0 : count,
                t.getReporterId().equals(me) || Boolean.TRUE.equals(joined));
    }

    @Transactional(readOnly = true)
    public PageResponse<TicketSummary> mine(int page, int size) {
        UUID me = CurrentUser.requireId();
        var result = tickets.findMine(me, PageResponse.pageable(page, size, org.springframework.data.domain.Sort.unsorted()));
        Function<Ticket, TicketSummary> full = summarizer(result.getContent());
        // Joined ("me too") reports: progress only, without the reporter's room number or spot.
        return PageResponse.of(result, t -> {
            TicketSummary s = full.apply(t);
            return t.getReporterId().equals(me) ? s : new TicketSummary(s.id(), s.number(), s.status(), s.priority(), s.category(),
                    s.triageConfirmed(), new RoomInfo(null, s.room().hostelId(), s.room().hostel(), s.room().block(), null), "",
                    s.createdAt(), s.dueAt(), s.overdue(), 0, s.fault(), s.meToo());
        });
    }

    @Transactional
    public TicketDetail confirm(UUID id, int rating, String comment) {
        Ticket t = requireReporter(id);
        if (t.getStatus() != TicketStatus.FIXED) {
            throw ApiException.conflict("not_fixed", "You can confirm a ticket only after it is marked fixed.");
        }
        t.rate(rating, comment);
        transition(t, TicketStatus.CLOSED, t.getReporterId(), "Confirmed fixed, rated " + rating + "/5");
        return detail(t, t.getReporterId());
    }

    @Transactional
    public TicketDetail reopen(UUID id, String comment) {
        Ticket t = requireReporter(id);
        if (t.getStatus() != TicketStatus.FIXED) {
            throw ApiException.conflict("not_fixed", "You can reopen a ticket only after it is marked fixed.");
        }
        transition(t, TicketStatus.OPEN, t.getReporterId(), "Still faulty: " + comment.strip());
        return detail(t, t.getReporterId());
    }

    // ---------- anyone allowed to see it ----------
    @Transactional(readOnly = true)
    public TicketDetail get(UUID id) {
        UUID me = CurrentUser.requireId();
        Ticket t = tickets.findById(id).orElseThrow(() -> ApiException.notFound("Ticket"));
        if (mayView(t, me)) {
            return detail(t, me);
        }
        if (joinedMeToo(id, me)) {
            return followerDetail(t);
        }
        throw ApiException.notFound("Ticket");
    }

    @Transactional(readOnly = true)
    public FileContent photo(UUID id, int position) {
        requireViewable(id, CurrentUser.requireId());
        List<UUID> fileIds = jdbc.queryForList("select file_id from ticket_photos where ticket_id = ? and position = ?", UUID.class, id, position);
        if (fileIds.isEmpty()) {
            throw ApiException.notFound("Photo");
        }
        return files.openAsSystem(fileIds.getFirst());
    }

    /** Photos of a ticket, as bytes, for the AI (triage module). No access check: system use only. */
    @Transactional(readOnly = true)
    public List<FileContent> photosForSystem(UUID id) {
        return jdbc.queryForList("select file_id from ticket_photos where ticket_id = ? order by position", UUID.class, id)
                .stream().map(files::openAsSystem).toList();
    }

    /** Number of photos on a ticket (for summaries and day sheets). */
    @Transactional(readOnly = true)
    public int photosCount(UUID id) {
        Integer n = jdbc.queryForObject("select count(*) from ticket_photos where ticket_id = ?", Integer.class, id);
        return n == null ? 0 : n;
    }

    // ---------- manager ----------
    @Transactional(readOnly = true)
    public PageResponse<TicketSummary> queue(Set<TicketStatus> statuses, UUID hostelId, int page, int size) {
        Optional<Set<UUID>> scope = people.managedHostelIdsOfCurrentUser();
        if (hostelId != null && scope.isPresent() && !scope.get().contains(hostelId)) {
            throw ApiException.forbidden("You do not manage this hostel.");
        }
        Set<TicketStatus> wanted = statuses == null || statuses.isEmpty()
                ? Set.of(TicketStatus.OPEN, TicketStatus.BOOKED, TicketStatus.ON_THE_WAY, TicketStatus.IN_PROGRESS, TicketStatus.FIXED)
                : statuses;
        Set<UUID> hostels = scope.orElse(Set.of(UUID.randomUUID()));
        var result = tickets.queue(wanted, scope.isEmpty(), hostels.isEmpty() ? Set.of(UUID.randomUUID()) : hostels, hostelId,
                PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 100)));
        return PageResponse.of(result, summarizer(result.getContent()));
    }

    @Transactional
    public TicketDetail cancel(UUID id, String reason) {
        requireManageable(id);
        Ticket t = lock(id);
        if (t.getStatus() != TicketStatus.OPEN) {
            throw ApiException.conflict("bad_transition", "Only open tickets can be cancelled.");
        }
        transition(t, TicketStatus.CANCELLED, CurrentUser.requireId(), "Cancelled: " + reason.strip());
        return detail(t, CurrentUser.requireId());
    }

    /** For the triage and booking modules: the ticket, if the current user may manage it; 404 otherwise. */
    @Transactional(readOnly = true)
    public Ticket requireManageable(UUID id) {
        Ticket t = tickets.findById(id).orElseThrow(() -> ApiException.notFound("Ticket"));
        if (!CurrentUser.hasAuthority("tickets:manage") || !people.currentUserManages(t.getRoom().getHostel().getId())) {
            throw ApiException.notFound("Ticket");
        }
        return t;
    }

    public Ticket find(UUID id) {
        return tickets.findById(id).orElseThrow(() -> ApiException.notFound("Ticket"));
    }

    @jakarta.persistence.PersistenceContext
    private jakarta.persistence.EntityManager em;

    /**
     * Locks the ticket row (SELECT ... FOR UPDATE) and reloads it fresh, so concurrent changes to one ticket
     * (AI arriving, manager confirming, artisan updating, manager booking) happen one after another.
     */
    @Transactional
    public Ticket lock(UUID id) {
        Ticket t = em.find(Ticket.class, id, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
        if (t == null) {
            throw ApiException.notFound("Ticket");
        }
        em.refresh(t, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
        return t;
    }

    // ---------- used by other modules ----------
    /** Sets category and priority (and the due time from the priority's overdue time). */
    @Transactional
    public void applyTriage(UUID id, UUID categoryId, Priority priority, boolean confirmed) {
        Ticket t = lock(id);
        if (!t.getStatus().isActive() && t.getStatus() != TicketStatus.FIXED) {
            throw ApiException.conflict("ticket_closed", "This ticket is already closed.");
        }
        t.applyTriage(categoryId, priority, confirmed, campus.overdueAfter(priority));
        events.publishEvent(new TicketTriaged(id, confirmed));
    }

    /** The only way to change a ticket's status: state machine + log + event. */
    @Transactional
    public void transition(UUID id, TicketStatus to, UUID actorId, String note) {
        transition(lock(id), to, actorId, note);
    }

    private void transition(Ticket t, TicketStatus to, UUID actorId, String note) {
        Instant now = Instant.now();
        TicketStatus from = t.moveTo(to, now);
        String n = note == null ? null : (note.length() > 500 ? note.substring(0, 500) : note);
        log.save(new TicketStatusLogEntry(t.getId(), from, to, actorId, n, now));
        events.publishEvent(new TicketStatusChanged(t.getId(), from, to, actorId, n));
    }

    /** Users who may see this ticket and should hear about changes: reporter + its hostel's managers. */
    @Transactional(readOnly = true)
    public Set<UUID> stakeholders(UUID id) {
        Ticket t = find(id);
        Set<UUID> out = new HashSet<>(people.managersOf(t.getRoom().getHostel().getId()));
        out.add(t.getReporterId());
        return out;
    }

    // ---------- jobs ----------
    /** FR17: fixed tickets the student never confirmed close after 5 days. Returns how many closed. */
    @Transactional
    public int autoCloseFixed() {
        List<Ticket> due = tickets.fixedBefore(Instant.now().minus(AUTO_CLOSE_AFTER));
        due.forEach(t -> transition(t, TicketStatus.CLOSED, null, "Closed automatically: no reply from the student in 5 days"));
        return due.size();
    }

    /** NFR8: photos are deleted 12 months after a ticket closes. Returns how many photos were deleted. */
    public int deleteOldPhotos() {
        List<UUID> fileIds = jdbc.queryForList("""
                select p.file_id from ticket_photos p join tickets t on t.id = p.ticket_id
                where t.status in ('CLOSED', 'CANCELLED') and t.closed_at < ?
                """, UUID.class, java.sql.Timestamp.from(Instant.now().minus(PHOTO_RETENTION)));
        fileIds.forEach(id -> files.deleteAsSystem(id, "ticket photo retention (12 months after close)"));
        return fileIds.size();
    }

    /** Uploads never attached to a report are removed after a day (no unbounded disk use, Act 843). */
    public int deleteUnattachedUploads() {
        List<UUID> ids = jdbc.queryForList("""
                select f.id from files f where f.created_at < ?
                  and not exists (select 1 from ticket_photos p where p.file_id = f.id)
                """, UUID.class, java.sql.Timestamp.from(Instant.now().minus(Duration.ofDays(1))));
        ids.forEach(id -> files.deleteAsSystem(id, "unattached upload older than 24 hours"));
        return ids.size();
    }

    /** L5: the AI log keeps the student's text excerpt for 12 months only. */
    public int purgeOldAiExcerpts() {
        return jdbc.update("update ai_suggestions set input_excerpt = null where input_excerpt is not null and created_at < ?",
                java.sql.Timestamp.from(Instant.now().minus(PHOTO_RETENTION)));
    }

    // ---------- helpers ----------
    private Ticket requireReporter(UUID id) {
        Ticket t = lock(id);
        if (!t.getReporterId().equals(CurrentUser.requireId())) {
            throw ApiException.notFound("Ticket");
        }
        return t;
    }

    private Ticket requireViewable(UUID id, UUID me) {
        Ticket t = tickets.findById(id).orElseThrow(() -> ApiException.notFound("Ticket"));
        if (mayView(t, me)) {
            return t;
        }
        throw ApiException.notFound("Ticket"); // 404, not 403: don't confirm the ticket exists
    }

    /** Full access: the reporter, a manager of the hostel, or the booked artisan. "Me too" followers are NOT included. */
    private boolean mayView(Ticket t, UUID me) {
        return t.getReporterId().equals(me) || canManage(t) || viewerChecks.stream().anyMatch(c -> c.canView(t.getId(), me));
    }

    /** A student who tapped "Me too" can follow the report (not see the reporter's details: those are staff-only). */
    private boolean joinedMeToo(UUID ticketId, UUID me) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "select exists (select 1 from ticket_me_too where ticket_id = ? and user_id = ?)", Boolean.class, ticketId, me));
    }

    private boolean canManage(Ticket t) {
        return CurrentUser.hasAuthority("tickets:manage") && people.currentUserManages(t.getRoom().getHostel().getId());
    }

    private List<Window> normaliseWindows(List<Window> in, Instant now) {
        Set<Instant> seen = new HashSet<>();
        List<Window> out = new ArrayList<>();
        for (Window w : in) {
            if (w.start().isBefore(now.minus(Duration.ofMinutes(5))) || w.start().isAfter(now.plus(Duration.ofDays(30)))) {
                throw ApiException.badRequest("bad_window", "Choose times between now and 30 days from now.");
            }
            if (seen.add(w.start())) {
                out.add(new Window(w.start(), w.start().plus(WINDOW)));
            }
        }
        out.sort(java.util.Comparator.comparing(Window::start));
        return out;
    }

    private String toJson(List<Window> windows) {
        return json.writeValueAsString(windows);
    }

    private List<Window> windowsOf(Ticket t) {
        return json.readValue(t.getPreferredWindows(), new TypeReference<List<Window>>() {});
    }

    private static RoomInfo roomInfo(Room r) {
        return new RoomInfo(r.getId(), r.getHostel().getId(), r.getHostel().getName(), r.getBlock(), r.getRoomNo());
    }

    private Function<Ticket, TicketSummary> summarizer(List<Ticket> page) {
        Map<UUID, String> categoryNames = campus.categories(true).stream()
                .collect(Collectors.toMap(CampusService.CategoryDto::id, CampusService.CategoryDto::name));
        Map<UUID, Integer> photoCounts = new java.util.HashMap<>();
        if (!page.isEmpty()) {
            String in = page.stream().map(x -> "?").collect(Collectors.joining(","));
            jdbc.query("select ticket_id, count(*) from ticket_photos where ticket_id in (" + in + ") group by ticket_id",
                    rs -> { photoCounts.put(rs.getObject(1, UUID.class), rs.getInt(2)); },
                    page.stream().map(Ticket::getId).toArray());
        }
        Map<UUID, Integer> meToo = new java.util.HashMap<>();
        if (!page.isEmpty()) {
            String in = page.stream().map(x -> "?").collect(Collectors.joining(","));
            jdbc.query("select ticket_id, count(*) from ticket_me_too where ticket_id in (" + in + ") group by ticket_id",
                    rs -> { meToo.put(rs.getObject(1, UUID.class), rs.getInt(2)); },
                    page.stream().map(Ticket::getId).toArray());
        }
        Map<UUID, String> faultNames = faultNames();
        Instant now = Instant.now();
        return t -> new TicketSummary(t.getId(), t.label(), t.getStatus(), t.getPriority(),
                t.getCategoryId() == null ? null : categoryNames.get(t.getCategoryId()), t.isTriageConfirmed(),
                roomInfo(t.getRoom()), t.getSpot(), t.getCreatedAt(), t.getDueAt(), t.isOverdue(now),
                photoCounts.getOrDefault(t.getId(), 0), t.getFaultTypeId() == null ? null : faultNames.get(t.getFaultTypeId()),
                meToo.getOrDefault(t.getId(), 0));
    }

    private Map<UUID, String> faultNames() {
        Map<UUID, String> m = new java.util.HashMap<>();
        faults.list(null, true).forEach(f -> m.put(f.id(), f.name()));
        return m;
    }

    private TicketDetail detail(Ticket t, UUID viewer) {
        boolean isReporter = t.getReporterId().equals(viewer);
        boolean manages = canManage(t);
        Viewer role = isReporter ? Viewer.REPORTER : manages ? Viewer.MANAGER : Viewer.ARTISAN; // only called after mayView
        User reporter = users.findById(t.getReporterId()).orElse(null);
        String phone = people.resident(t.getReporterId()).map(Resident::getPhone).orElse(null);
        Integer meToo = jdbc.queryForObject("select count(*) from ticket_me_too where ticket_id = ?", Integer.class, t.getId());
        String fault = faults.find(t.getFaultTypeId()).map(FaultType::getName).orElse(null);
        String category = t.getCategoryId() == null ? null : Optional.of(campus.category(t.getCategoryId())).map(Category::getName).orElse(null);
        List<TicketStatusLogEntry> entries = log.findByTicketIdOrderByAtAsc(t.getId());
        Map<UUID, String> names = users.findAllById(entries.stream().map(TicketStatusLogEntry::getActorId)
                        .filter(java.util.Objects::nonNull).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(User::getId, User::getFullName));
        List<LogEntry> history = entries.stream().map(e -> new LogEntry(e.getFromStatus(), e.getToStatus(),
                e.getActorId() == null ? "System" : names.getOrDefault(e.getActorId(), "Unknown"), e.getNote(), e.getAt())).toList();
        List<Integer> positions = jdbc.queryForList("select position from ticket_photos where ticket_id = ? order by position", Integer.class, t.getId());
        return new TicketDetail(t.getId(), t.label(), t.getStatus(), t.getDescription(), t.getSpot(), roomInfo(t.getRoom()),
                reporter == null ? null : reporter.getFullName(), phone, windowsOf(t), t.getCategoryId(), category, t.getPriority(),
                t.isTriageConfirmed(), t.getCreatedAt(), t.getDueAt(), t.isOverdue(Instant.now()), t.getFixedAt(), t.getClosedAt(),
                t.getRating() == null ? null : t.getRating().intValue(), t.getRatingComment(), positions, history,
                isReporter, manages, t.getFaultTypeId(), fault, meToo == null ? 0 : meToo, role);
    }

    /**
     * A "me too" student following the report: progress only. No reporter name or phone, no preferred times, no photos,
     * no room number or spot, and the reporter appears as "Student" in the history.
     */
    private TicketDetail followerDetail(Ticket t) {
        List<TicketStatusLogEntry> entries = log.findByTicketIdOrderByAtAsc(t.getId());
        Map<UUID, String> staffNames = users.findAllById(entries.stream().map(TicketStatusLogEntry::getActorId)
                        .filter(java.util.Objects::nonNull).filter(a -> !a.equals(t.getReporterId())).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(User::getId, User::getFullName));
        List<LogEntry> history = entries.stream().map(e -> new LogEntry(e.getFromStatus(), e.getToStatus(),
                e.getActorId() == null ? "System" : e.getActorId().equals(t.getReporterId()) ? "Student" : staffNames.getOrDefault(e.getActorId(), "Staff"),
                null, e.getAt())).toList();
        String category = t.getCategoryId() == null ? null : campus.category(t.getCategoryId()).getName();
        Integer meToo = jdbc.queryForObject("select count(*) from ticket_me_too where ticket_id = ?", Integer.class, t.getId());
        String fault = faults.find(t.getFaultTypeId()).map(FaultType::getName).orElse(null);
        return new TicketDetail(t.getId(), t.label(), t.getStatus(), fault != null ? fault : "Fault in Block " + t.getRoom().getBlock(),
                "", new RoomInfo(null, t.getRoom().getHostel().getId(), t.getRoom().getHostel().getName(), t.getRoom().getBlock(), null),
                null, null, List.of(), t.getCategoryId(), category, t.getPriority(),
                t.isTriageConfirmed(), t.getCreatedAt(), t.getDueAt(), t.isOverdue(Instant.now()), t.getFixedAt(), t.getClosedAt(),
                null, null, List.of(), history, false, false, t.getFaultTypeId(), fault, meToo == null ? 0 : meToo, Viewer.FOLLOWER);
    }
}
