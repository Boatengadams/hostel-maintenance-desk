package com.bagsgraphics.hmd.alerts;

import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

import com.bagsgraphics.hmd.booking.BookingEvents.BookingMade;
import com.bagsgraphics.hmd.booking.BookingRepository;
import com.bagsgraphics.hmd.booking.BookingService;
import com.bagsgraphics.hmd.campus.Priority;
import com.bagsgraphics.hmd.notification.NotificationService;
import com.bagsgraphics.hmd.ticket.Ticket;
import com.bagsgraphics.hmd.ticket.TicketEvents.TicketReported;
import com.bagsgraphics.hmd.ticket.TicketEvents.TicketStatusChanged;
import com.bagsgraphics.hmd.ticket.TicketEvents.TicketTriaged;
import com.bagsgraphics.hmd.ticket.TicketService;
import com.bagsgraphics.hmd.ticket.TicketStatus;

/**
 * FR13: tells the people affected, after each change is committed. In-app always; email only for the moments
 * that need action (a booking, a fix to confirm, an emergency, a cancelled visit). Live screens refresh via LiveHub.
 */
@Service
public class AlertService {

    private static final Logger log = LoggerFactory.getLogger(AlertService.class);
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("EEE d MMM, HH:mm", Locale.UK);

    private final TicketService tickets;
    private final BookingRepository bookings;
    private final NotificationService notifications;
    private final LiveHub live;

    public AlertService(TicketService tickets, BookingRepository bookings, NotificationService notifications, LiveHub live) {
        this.tickets = tickets;
        this.bookings = bookings;
        this.notifications = notifications;
        this.live = live;
    }

    @Async
    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onReported(TicketReported e) {
        safely(e.ticketId(), () -> {
            Ticket t = tickets.find(e.ticketId());
            for (UUID m : managers(t)) {
                notifications.notify(m, "New fault " + t.label(), t.getRoom().label() + ": " + t.getSpot(), link(t), false);
            }
            push(t);
        });
    }

    @Async
    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onTriaged(TicketTriaged e) {
        safely(e.ticketId(), () -> {
            Ticket t = tickets.find(e.ticketId());
            if (!e.confirmed() && t.getPriority() == Priority.EMERGENCY) {
                for (UUID m : managers(t)) {
                    // No student-typed text in the email: read it in the app, where it is clearly the student's words.
                    notifications.notify(m, "Emergency: " + t.label(), t.getRoom().label()
                            + ". A report was sorted as an emergency.\nOpen the ticket to check it and book an artisan now.", link(t), true);
                }
            }
            push(t);
        });
    }

    @Async
    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onBooked(BookingMade e) {
        safely(e.ticketId(), () -> {
            Ticket t = tickets.find(e.ticketId());
            var b = bookings.findById(e.bookingId()).orElseThrow();
            String when = WHEN.format(b.getVisitStart().atZone(BookingService.ZONE)) + "–"
                    + DateTimeFormatter.ofPattern("HH:mm").format(b.getVisitEnd().atZone(BookingService.ZONE));
            notifications.notify(t.getReporterId(), "Visit booked for " + t.label(),
                    "An artisan will come to " + t.getRoom().label() + " on " + when + ". Please make sure someone is in the room.", link(t), true);
            notifications.notify(e.artisanId(), "New job " + t.label(), t.getRoom().label() + ", " + when + ": " + t.getSpot(), "/jobs", true);
            if (e.previousArtisanId() != null && !e.previousArtisanId().equals(e.artisanId())) {
                notifications.notify(e.previousArtisanId(), "Job moved: " + t.label(), "This job was given to another artisan.", "/jobs", false);
                live.ticketChanged(Set.of(e.previousArtisanId()), t.getId(), t.getStatus().name());
            }
            push(t);
        });
    }

    @Async
    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onStatusChanged(TicketStatusChanged e) {
        safely(e.ticketId(), () -> {
            Ticket t = tickets.find(e.ticketId());
            UUID student = t.getReporterId();
            switch (e.to()) {
                case ON_THE_WAY -> notifications.notify(student, t.label() + ": artisan on the way", "The artisan is on the way to your room.", link(t), false);
                case IN_PROGRESS -> notifications.notify(student, t.label() + ": work started", "The artisan has started work.", link(t), false);
                case FIXED -> notifications.notify(student, t.label() + " is marked fixed",
                        "Please check it and confirm, or reopen the ticket if the fault is still there. It closes by itself after 5 days.", link(t), true);
                case CLOSED -> bookings.findFirstByTicketIdOrderByCreatedAtDesc(t.getId()).ifPresent(b ->
                        notifications.notify(b.getArtisanId(), t.label() + " closed",
                                t.getRating() == null ? "The job was closed." : "The student rated your work " + t.getRating() + "/5.", "/jobs", false));
                case CANCELLED -> notifications.notify(student, t.label() + " was cancelled", e.note(), link(t), true);
                case OPEN -> {
                    if (e.from() == TicketStatus.FIXED) {
                        managers(t).forEach(m -> notifications.notify(m, t.label() + " reopened", e.note(), link(t), false));
                    } else if (e.from() == TicketStatus.BOOKED || e.from() == TicketStatus.ON_THE_WAY) {
                        managers(t).forEach(m -> notifications.notify(m, "Artisan can't attend " + t.label(), e.note() + "\nPlease book again.", link(t), true));
                        notifications.notify(student, t.label() + ": visit cancelled", "The artisan can't come. The hostel manager will book a new time.", link(t), true);
                    }
                }
                default -> { }
            }
            push(t);
        });
    }

    private void push(Ticket t) {
        Set<UUID> to = new HashSet<>(tickets.stakeholders(t.getId()));
        bookings.findByTicketIdAndCurrentTrue(t.getId()).ifPresent(b -> to.add(b.getArtisanId()));
        live.ticketChanged(to, t.getId(), t.getStatus().name());
    }

    private Set<UUID> managers(Ticket t) {
        Set<UUID> s = new HashSet<>(tickets.stakeholders(t.getId()));
        s.remove(t.getReporterId());
        return s;
    }

    private static String link(Ticket t) {
        return "/tickets/" + t.getId();
    }

    private static void safely(UUID ticketId, Runnable r) {
        try {
            r.run();
        } catch (RuntimeException ex) {
            log.error("Alert failed for ticket {}", ticketId, ex);
        }
    }
}
