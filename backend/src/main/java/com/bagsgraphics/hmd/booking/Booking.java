package com.bagsgraphics.hmd.booking;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import com.bagsgraphics.hmd.common.BaseEntity;

/**
 * A visit by one artisan to one ticket, for a 2-hour window. The database refuses two current visits for the same
 * artisan that overlap (exclusion constraint) and more than one current visit per ticket.
 */
@Entity
@Table(name = "bookings")
public class Booking extends BaseEntity {

    @Column(nullable = false)
    private UUID ticketId;

    @Column(nullable = false)
    private UUID artisanId;

    @Column(nullable = false)
    private UUID bookedBy;

    @Column(nullable = false)
    private Instant visitStart;

    @Column(nullable = false)
    private Instant visitEnd;

    @Column(nullable = false)
    private boolean current = true;

    @Column(length = 500)
    private String endReason;

    protected Booking() {}

    Booking(UUID ticketId, UUID artisanId, UUID bookedBy, Instant start, Instant end) {
        this.ticketId = ticketId;
        this.artisanId = artisanId;
        this.bookedBy = bookedBy;
        this.visitStart = start;
        this.visitEnd = end;
    }

    void end(String reason) {
        current = false;
        endReason = reason == null ? null : (reason.length() > 500 ? reason.substring(0, 500) : reason);
    }

    public UUID getTicketId() { return ticketId; }
    public UUID getArtisanId() { return artisanId; }
    public UUID getBookedBy() { return bookedBy; }
    public Instant getVisitStart() { return visitStart; }
    public Instant getVisitEnd() { return visitEnd; }
    public boolean isCurrent() { return current; }
    public String getEndReason() { return endReason; }
}
