package com.bagsgraphics.hmd.booking;

import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bagsgraphics.hmd.campus.CampusService;
import com.bagsgraphics.hmd.campus.Category;
import com.bagsgraphics.hmd.campus.Priority;
import com.bagsgraphics.hmd.common.ApiException;
import com.bagsgraphics.hmd.common.CurrentUser;
import com.bagsgraphics.hmd.common.WhatsAppLinks;
import com.bagsgraphics.hmd.people.Artisan;
import com.bagsgraphics.hmd.people.PeopleService;
import com.bagsgraphics.hmd.people.Resident;
import com.bagsgraphics.hmd.ticket.Ticket;
import com.bagsgraphics.hmd.ticket.TicketDtos.Window;
import com.bagsgraphics.hmd.ticket.TicketEvents.TicketStatusChanged;
import com.bagsgraphics.hmd.ticket.TicketService;
import com.bagsgraphics.hmd.ticket.TicketStatus;
import com.bagsgraphics.hmd.triage.TriageService;
import com.bagsgraphics.hmd.user.User;
import com.bagsgraphics.hmd.user.UserRepository;

/** FR9–FR12: suggest, book without clashes (R3), day sheets, and the artisan's side of the job (R8). */
@Service
public class BookingService {

    public static final ZoneId ZONE = ZoneId.of("Africa/Accra");
    static final Duration VISIT = Duration.ofHours(2);
    static final int FIRST_START_HOUR = 8;
    static final int LAST_START_HOUR = 16; // last visit ends 18:00
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("EEE d MMM, HH:mm", Locale.UK);
    private static final DateTimeFormatter HOUR = DateTimeFormatter.ofPattern("HH:mm", Locale.UK);

    private final BookingRepository bookings;
    private final TicketService tickets;
    private final PeopleService people;
    private final CampusService campus;
    private final TriageService triage;
    private final UserRepository users;
    private final ApplicationEventPublisher events;

    public BookingService(BookingRepository bookings, TicketService tickets, PeopleService people, CampusService campus,
                          TriageService triage, UserRepository users, ApplicationEventPublisher events) {
        this.bookings = bookings;
        this.tickets = tickets;
        this.people = people;
        this.campus = campus;
        this.triage = triage;
        this.users = users;
        this.events = events;
    }

    // ---------- DTOs ----------
    public enum JobAction { ON_THE_WAY, STARTED, FIXED, CANNOT_ATTEND }

    public record FreeWindow(Instant start, Instant end, boolean studentAvailable) {}

    public record Suggestion(UUID artisanId, String name, List<String> trades, long bookingsNext7Days, List<FreeWindow> freeWindows) {}

    public record BookRequest(@NotNull UUID artisanId, @NotNull Instant start) {}

    public record BookingDto(UUID id, UUID ticketId, UUID artisanId, String artisanName, String artisanPhone,
                             Instant visitStart, Instant visitEnd, Instant bookedAt) {}

    public record BookResult(BookingDto booking, String whatsAppToStudent, String whatsAppToArtisan) {}

    public record JobRequest(@NotNull JobAction action, @Size(max = 500) String note) {}

    public record Job(UUID bookingId, UUID ticketId, String number, TicketStatus status, Instant visitStart, Instant visitEnd,
                      String hostel, String block, String roomNo, String spot, String description, String category,
                      Priority priority, String tools, String studentName, String studentPhone, int photoCount) {}

    // ---------- manager ----------
    /** Skilled, active artisans, fewest bookings in the next 7 days first, with their free 2-hour windows on that day. */
    @Transactional(readOnly = true)
    public List<Suggestion> suggest(UUID ticketId, LocalDate date) {
        Ticket t = requireBookable(ticketId);
        List<Window> studentTimes = tickets.get(ticketId).preferredWindows();
        Instant now = Instant.now();
        List<Suggestion> out = new ArrayList<>();
        for (Artisan a : people.activeArtisansFor(t.getCategoryId())) {
            long load = bookings.workload(a.getUserId(), now, now.plus(Duration.ofDays(7)));
            out.add(new Suggestion(a.getUserId(), name(a.getUserId()),
                    a.getCategories().stream().map(Category::getName).sorted().toList(), load,
                    freeWindows(a.getUserId(), date, studentTimes, now)));
        }
        out.sort(Comparator.comparingLong(Suggestion::bookingsNext7Days).thenComparing(Suggestion::name));
        return out;
    }

    /** Books or reschedules. The database's exclusion constraint is the final word on clashes, even under races. */
    @Transactional
    public BookResult book(UUID ticketId, BookRequest req) {
        requireBookable(ticketId);
        Ticket t = tickets.lock(ticketId); // two managers booking one ticket: one after the other
        if (t.getStatus() != TicketStatus.OPEN && t.getStatus() != TicketStatus.BOOKED) {
            throw ApiException.conflict("bad_transition", "Only open or booked tickets can be (re)booked.");
        }
        Artisan a = people.artisan(req.artisanId()).filter(Artisan::isActive)
                .orElseThrow(() -> ApiException.badRequest("artisan_unavailable", "This artisan is not available."));
        if (!a.isSkilledIn(t.getCategoryId())) {
            throw ApiException.badRequest("wrong_trade", "This artisan does not work in this trade.");
        }
        if (req.start().isBefore(Instant.now())) {
            throw ApiException.badRequest("bad_window", "Choose a time in the future.");
        }
        UUID me = CurrentUser.requireId();
        people.lockArtisan(a.getUserId()); // one booking at a time per artisan: the loser gets a clean 409, not a deadlock
        Optional<Booking> previous = bookings.findByTicketIdAndCurrentTrue(ticketId);
        previous.ifPresent(p -> {
            p.end("Rescheduled");
            bookings.saveAndFlush(p);
        });
        Booking b;
        try {
            b = bookings.saveAndFlush(new Booking(ticketId, a.getUserId(), me, req.start(), req.start().plus(VISIT)));
        } catch (DataIntegrityViolationException e) {
            if (isOverlap(e)) {
                throw ApiException.conflict("slot_taken", "This artisan already has a visit at that time. Choose another time.");
            }
            throw e;
        }
        tickets.transition(ticketId, TicketStatus.BOOKED, me, "Booked " + name(a.getUserId()) + " for " + when(b));
        events.publishEvent(new BookingEvents.BookingMade(ticketId, b.getId(), a.getUserId(),
                previous.map(Booking::getArtisanId).orElse(null)));
        return new BookResult(dto(b), studentMessage(t, b, a), artisanMessage(t, b, a));
    }

    // ---------- artisan ----------
    @Transactional(readOnly = true)
    public List<Job> daySheet(LocalDate date) {
        UUID me = CurrentUser.requireId();
        Instant from = date.atStartOfDay(ZONE).toInstant();
        return bookings.currentBetween(me, from, from.plus(Duration.ofDays(1))).stream().map(this::job).toList();
    }

    @Transactional
    public Job update(UUID bookingId, JobRequest req) {
        UUID me = CurrentUser.requireId();
        Booking b = bookings.findById(bookingId).filter(x -> x.isCurrent() && x.getArtisanId().equals(me))
                .orElseThrow(() -> ApiException.notFound("Job"));
        String note = req.note() == null || req.note().isBlank() ? null : req.note().strip();
        // Each action only from the statuses where it makes sense (checked on the locked, fresh ticket).
        TicketStatus now = tickets.lock(b.getTicketId()).getStatus();
        java.util.Set<TicketStatus> allowed = switch (req.action()) {
            case ON_THE_WAY -> java.util.EnumSet.of(TicketStatus.BOOKED);
            case STARTED -> java.util.EnumSet.of(TicketStatus.BOOKED, TicketStatus.ON_THE_WAY);
            case FIXED -> java.util.EnumSet.of(TicketStatus.IN_PROGRESS);
            case CANNOT_ATTEND -> java.util.EnumSet.of(TicketStatus.BOOKED, TicketStatus.ON_THE_WAY);
        };
        if (!allowed.contains(now)) {
            throw ApiException.conflict("bad_transition", "This job can't be updated that way now.");
        }
        switch (req.action()) {
            case ON_THE_WAY -> tickets.transition(b.getTicketId(), TicketStatus.ON_THE_WAY, me, "On the way");
            case STARTED -> tickets.transition(b.getTicketId(), TicketStatus.IN_PROGRESS, me, "Work started");
            case FIXED -> {
                if (note == null) throw ApiException.badRequest("note_required", "Say briefly what you fixed.");
                tickets.transition(b.getTicketId(), TicketStatus.FIXED, me, "Fixed: " + note);
            }
            case CANNOT_ATTEND -> {
                if (note == null) throw ApiException.badRequest("note_required", "Say why you can't attend.");
                b.end("Artisan can't attend: " + note);
                tickets.transition(b.getTicketId(), TicketStatus.OPEN, me, "Can't attend: " + note);
            }
        }
        return job(b);
    }

    // ---------- anyone who may see the ticket ----------
    @Transactional(readOnly = true)
    public Optional<BookingDto> currentFor(UUID ticketId) {
        var detail = tickets.get(ticketId); // access check
        return bookings.findByTicketIdAndCurrentTrue(ticketId).map(b -> {
            BookingDto d = dto(b);
            // Students (reporter or "me too" follower) see who and when; only staff see the artisan's phone.
            return !detail.viewer().staff()
                    ? new BookingDto(d.id(), d.ticketId(), d.artisanId(), d.artisanName(), null, d.visitStart(), d.visitEnd(), d.bookedAt())
                    : d;
        });
    }

    /** Visits end when the ticket is reopened, closed or cancelled (and the artisan's access with them). */
    @EventListener
    public void onStatusChanged(TicketStatusChanged e) {
        String reason = switch (e.to()) {
            case OPEN -> e.from() == TicketStatus.FIXED ? "Reopened by the student" : null;
            case CLOSED -> "Ticket closed";
            case CANCELLED -> "Ticket cancelled";
            default -> null;
        };
        if (reason != null) {
            bookings.findByTicketIdAndCurrentTrue(e.ticketId()).ifPresent(b -> b.end(reason));
        }
    }

    // ---------- helpers ----------
    private Ticket requireBookable(UUID ticketId) {
        Ticket t = tickets.requireManageable(ticketId);
        if (!t.isTriageConfirmed() || t.getCategoryId() == null) {
            throw ApiException.conflict("triage_not_confirmed", "Confirm the category and priority first.");
        }
        return t;
    }

    private List<FreeWindow> freeWindows(UUID artisanId, LocalDate date, List<Window> studentTimes, Instant now) {
        ZonedDateTime dayStart = date.atStartOfDay(ZONE);
        List<Booking> busy = bookings.currentBetween(artisanId, dayStart.toInstant(), dayStart.plusDays(1).toInstant());
        List<FreeWindow> out = new ArrayList<>();
        for (int h = FIRST_START_HOUR; h <= LAST_START_HOUR; h++) {
            Instant s = dayStart.plusHours(h).toInstant();
            Instant e = s.plus(VISIT);
            boolean clash = busy.stream().anyMatch(b -> b.getVisitStart().isBefore(e) && b.getVisitEnd().isAfter(s));
            if (!clash && s.isAfter(now)) {
                boolean match = studentTimes.stream().anyMatch(w -> w.start().isBefore(e) && w.end().isAfter(s));
                out.add(new FreeWindow(s, e, match));
            }
        }
        return out;
    }

    private static boolean isOverlap(DataIntegrityViolationException e) {
        for (Throwable c = e; c != null; c = c.getCause()) {
            if (c instanceof SQLException sql && ("23P01".equals(sql.getSQLState()) || "23505".equals(sql.getSQLState()))) {
                return true;
            }
        }
        return false;
    }

    private String name(UUID userId) {
        return users.findById(userId).map(User::getFullName).orElse("Unknown");
    }

    private BookingDto dto(Booking b) {
        String phone = people.artisan(b.getArtisanId()).map(Artisan::getPhone).orElse(null);
        return new BookingDto(b.getId(), b.getTicketId(), b.getArtisanId(), name(b.getArtisanId()), phone,
                b.getVisitStart(), b.getVisitEnd(), b.getCreatedAt());
    }

    private Job job(Booking b) {
        Ticket t = tickets.find(b.getTicketId());
        var room = t.getRoom();
        String phone = people.resident(t.getReporterId()).map(Resident::getPhone).orElse(null);
        String category = t.getCategoryId() == null ? null : campus.category(t.getCategoryId()).getName();
        int photos = tickets.photosCount(t.getId());
        return new Job(b.getId(), t.getId(), t.label(), t.getStatus(), b.getVisitStart(), b.getVisitEnd(),
                room.getHostel().getName(), room.getBlock(), room.getRoomNo(), t.getSpot(), t.getDescription(), category,
                t.getPriority(), triage.toolsFor(t.getId()).orElse(null), name(t.getReporterId()), phone, photos);
    }

    private static String when(Booking b) {
        ZonedDateTime s = b.getVisitStart().atZone(ZONE);
        return WHEN.format(s) + "–" + HOUR.format(b.getVisitEnd().atZone(ZONE));
    }

    private String studentMessage(Ticket t, Booking b, Artisan a) {
        String phone = people.resident(t.getReporterId()).map(Resident::getPhone).orElse(null);
        if (phone == null) return null;
        return WhatsAppLinks.link(phone, "Hello " + name(t.getReporterId()) + ", your fault report " + t.label()
                + " is booked. " + name(a.getUserId()) + " will come to " + t.getRoom().label() + " on " + when(b)
                + ". Please make sure someone is in the room. Hostel Maintenance Desk");
    }

    private String artisanMessage(Ticket t, Booking b, Artisan a) {
        String category = t.getCategoryId() == null ? "" : campus.category(t.getCategoryId()).getName();
        // Tools come from the AI suggestion: include them only after a manager confirmed the triage.
        String tools = t.isTriageConfirmed() ? triage.toolsFor(t.getId()).map(x -> " Suggested tools: " + x + ".").orElse("") : "";
        String student = people.resident(t.getReporterId()).map(r -> " Student: " + name(t.getReporterId()) + ", " + r.getPhone() + ".").orElse("");
        String priority = t.getPriority() == null ? "" : ", " + t.getPriority().name().charAt(0) + t.getPriority().name().substring(1).toLowerCase(Locale.ROOT);
        return WhatsAppLinks.link(a.getPhone(), "New job " + t.label() + " (" + category + priority + "): "
                + t.getRoom().label() + ", " + t.getSpot() + ". Visit " + when(b) + ". Problem: " + t.getDescription() + "." + tools + student);
    }
}
