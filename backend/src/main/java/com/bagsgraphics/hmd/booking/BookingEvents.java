package com.bagsgraphics.hmd.booking;

import java.util.UUID;

/** Published inside the booking transaction; alerts listens after commit. */
public final class BookingEvents {

    private BookingEvents() {}

    public record BookingMade(UUID ticketId, UUID bookingId, UUID artisanId, UUID previousArtisanId) {}
}
