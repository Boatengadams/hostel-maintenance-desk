package com.bagsgraphics.hmd.ticket;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface TicketStatusLogRepository extends JpaRepository<TicketStatusLogEntry, UUID> {

    List<TicketStatusLogEntry> findByTicketIdOrderByAtAsc(UUID ticketId);
}
