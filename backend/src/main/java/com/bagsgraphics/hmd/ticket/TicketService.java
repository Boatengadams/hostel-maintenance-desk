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
import com.bagsgraphics.hmd.file.FileService;
import com.bagsgraphics.hmd.file.FileService.FileContent;
import com.bagsgraphics.hmd.people.PeopleService;
import com.bagsgraphics.hmd.people.Resident;
import com.bagsgraphics.hmd.ticket.TicketDtos.LogEntry;
import com.bagsgraphics.hmd.ticket.TicketDtos.ReportRequest;
import com.bagsgraphics.hmd.ticket.TicketDtos.RoomInfo;
import com.bagsgraphics.hmd.ticket.TicketDtos.TicketDetail;
import com.bagsgraphics.hmd.ticket.TicketDtos.TicketSummary;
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

    public TicketService(TicketRepository tickets, TicketStatusLogRepository log, PeopleService people, CampusService campus,
                         FileService files, UserRepository users, JdbcTemplate jdbc, ObjectMapper json,
                         ApplicationEventPublisher events, List<TicketViewerCheck> viewerChecks) {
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
    }

    // ---------- student ----------
    /** FR2 + R1: saved first; triage happens after commit and can never lose the report. */
    @Transactional
    public TicketDetail report(ReportRequest req) {
        UUID me = CurrentUser.requireId();
        Resident resident = people.resident(me)
                .orElseThrow(() -> ApiException.conflict("profile_required", "Add your hostel and room before reporting a fault."));
        Instant now = Instant.now();
        // Lock this student's profile row so parallel reports are counted one after another (no limit bypass by racing).
        jdbc.queryForObject("select user_id from residents where user_id = ? for update", UUID.class, me);
        if (tickets.countByReporterIdAndCreatedAtAfter(me, now.minus(Duration.ofDays(1))) >= MAX_REPORTS_PER_DAY) {
            throw ApiException.conflict("too_many_reports", "You can report at most " + MAX_REPORTS_PER_DAY + " faults a day.");
        }
        List<Window> windows = normaliseWindows(req.preferredWindows(), now);
        List<UUID> photoIds = req.photoFileIds() == null ? List.of() : req.photoFileIds();
        if (new HashSet<>(photoIds).size() != photoIds.size()) {
            throw ApiException.badRequest("bad_photo", "The same photo was attached twice.");
        }
        photoIds.forEach(id -> {
            files.requireOwnedImage(id, me);
            Boolean used = jdbc.queryForObject("select exists (select 1 from ticket_photos where file_id = ?)", Boolean.class, id);
            if (Boolean.TRUE.equals(used)) {
                throw ApiException.badRequest("bad_photo", "One of the photos is already attached to another report. Add it again.");
            }
        });

        Ticket t = tickets.saveAndFlush(new Ticket(me, resident.getRoom(), req.description(), req.spot(), toJson(windows)));
        for (int i = 0; i < photoIds.size(); i++) {
            jdbc.update("insert into ticket_photos (ticket_id, file_id, position) values (?, ?, ?)", t.getId(), photoIds.get(i), i + 1);
        }
        log.save(new TicketStatusLogEntry(t.getId(), null, TicketStatus.OPEN, me, null, now));
        events.publishEvent(new TicketReported(t.getId()));
        return detail(t, me);
    }

    @Transactional(readOnly = true)
    public PageResponse<TicketSummary> mine(int page, int size) {
        UUID me = CurrentUser.requireId();
        var result = tickets.findByReporterIdOrderByCreatedAtDesc(me, PageResponse.pageable(page, size, org.springframework.data.domain.Sort.unsorted()));
        return PageResponse.of(result, summarizer(result.getContent()));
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
        return detail(requireViewable(id, me), me);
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
        if (t.getReporterId().equals(me) || canManage(t) || viewerChecks.stream().anyMatch(c -> c.canView(id, me))) {
            return t;
        }
        throw ApiException.notFound("Ticket"); // 404, not 403: don't confirm the ticket exists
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
        Instant now = Instant.now();
        return t -> new TicketSummary(t.getId(), t.label(), t.getStatus(), t.getPriority(),
                t.getCategoryId() == null ? null : categoryNames.get(t.getCategoryId()), t.isTriageConfirmed(),
                roomInfo(t.getRoom()), t.getSpot(), t.getCreatedAt(), t.getDueAt(), t.isOverdue(now),
                photoCounts.getOrDefault(t.getId(), 0));
    }

    private TicketDetail detail(Ticket t, UUID viewer) {
        boolean isReporter = t.getReporterId().equals(viewer);
        User reporter = users.findById(t.getReporterId()).orElse(null);
        String phone = people.resident(t.getReporterId()).map(Resident::getPhone).orElse(null);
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
                isReporter, canManage(t));
    }
}
