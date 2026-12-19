package com.bagsgraphics.hmd.ticket;

import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

/** A student who said "me too" to an open report in their block (read-only mapping, written with SQL). */
@Entity
@Table(name = "ticket_me_too")
@IdClass(TicketMeToo.Key.class)
class TicketMeToo {

    record Key(UUID ticketId, UUID userId) implements Serializable {}

    @Id
    @Column(name = "ticket_id")
    private UUID ticketId;

    @Id
    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected TicketMeToo() {}
}
