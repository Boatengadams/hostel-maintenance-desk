package com.bagsgraphics.hmd.ticket;

import java.util.UUID;

/** Events other modules listen to (after the transaction commits). */
public final class TicketEvents {

    private TicketEvents() {}

    public record TicketReported(UUID ticketId) {}

    public record TicketStatusChanged(UUID ticketId, TicketStatus from, TicketStatus to, UUID actorId, String note) {}

    /** Category or priority changed (AI suggestion arrived, or the manager confirmed). */
    public record TicketTriaged(UUID ticketId, boolean confirmed) {}
}
