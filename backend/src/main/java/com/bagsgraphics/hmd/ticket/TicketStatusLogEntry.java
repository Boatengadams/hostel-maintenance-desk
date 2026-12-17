package com.bagsgraphics.hmd.ticket;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.Immutable;

/** One step in a ticket's history (FR5). Append-only: a trigger rejects UPDATE and DELETE. */
@Entity
@Immutable
@Table(name = "ticket_status_log")
public class TicketStatusLogEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private UUID ticketId;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private TicketStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TicketStatus toStatus;

    private UUID actorId;

    @Column(length = 500)
    private String note;

    @Column(nullable = false)
    private Instant at;

    protected TicketStatusLogEntry() {}

    TicketStatusLogEntry(UUID ticketId, TicketStatus from, TicketStatus to, UUID actorId, String note, Instant at) {
        this.ticketId = ticketId;
        this.fromStatus = from;
        this.toStatus = to;
        this.actorId = actorId;
        this.note = note;
        this.at = at;
    }

    public UUID getTicketId() { return ticketId; }
    public TicketStatus getFromStatus() { return fromStatus; }
    public TicketStatus getToStatus() { return toStatus; }
    public UUID getActorId() { return actorId; }
    public String getNote() { return note; }
    public Instant getAt() { return at; }
}
