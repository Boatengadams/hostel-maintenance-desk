package com.bagsgraphics.hmd.booking;

import java.util.UUID;

import org.springframework.stereotype.Component;

import com.bagsgraphics.hmd.ticket.TicketViewerCheck;

/** The artisan booked for a ticket may read it (and its photos) only while the job is live. */
@Component
class ArtisanTicketAccess implements TicketViewerCheck {

    private final BookingRepository bookings;

    ArtisanTicketAccess(BookingRepository bookings) {
        this.bookings = bookings;
    }

    @Override
    public boolean canView(UUID ticketId, UUID userId) {
        return bookings.artisanHasLiveJob(ticketId, userId);
    }
}
