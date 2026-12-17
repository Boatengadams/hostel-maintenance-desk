package com.bagsgraphics.hmd.ticket;

import java.util.UUID;

/**
 * Lets other modules grant read access to a ticket without the ticket module depending on them
 * (e.g. booking: the artisan booked for it). Keeps the module graph free of cycles.
 */
public interface TicketViewerCheck {

    boolean canView(UUID ticketId, UUID userId);
}
