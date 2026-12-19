package com.bagsgraphics.hmd.ticket;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TicketRepository extends JpaRepository<Ticket, UUID> {

    Page<Ticket> findByReporterIdOrderByCreatedAtDesc(UUID reporterId, Pageable pageable);

    /** The student's own reports plus the ones they joined with "Me too". */
    @Query(value = """
            select t from Ticket t where t.reporterId = :me
               or t.id in (select m.ticketId from TicketMeToo m where m.userId = :me)
            order by t.createdAt desc""",
            countQuery = "select count(t) from Ticket t where t.reporterId = :me or t.id in (select m.ticketId from TicketMeToo m where m.userId = :me)")
    Page<Ticket> findMine(@Param("me") UUID me, Pageable pageable);

    long countByReporterIdAndCreatedAtAfter(UUID reporterId, Instant after);

    /** Manager queue: unclassified first, then most urgent, then oldest (FR7). hostelIds null = all hostels. */
    @Query("""
            select t from Ticket t
            where t.status in :statuses
              and (:allHostels = true or t.room.hostel.id in :hostelIds)
              and (:hostelId is null or t.room.hostel.id = :hostelId)
            order by case when t.priority is null then 0
                          when t.priority = com.bagsgraphics.hmd.campus.Priority.EMERGENCY then 1
                          when t.priority = com.bagsgraphics.hmd.campus.Priority.HIGH then 2
                          when t.priority = com.bagsgraphics.hmd.campus.Priority.MEDIUM then 3
                          else 4 end,
                     t.createdAt asc
            """)
    Page<Ticket> queue(@Param("statuses") Collection<TicketStatus> statuses, @Param("allHostels") boolean allHostels,
                       @Param("hostelIds") Collection<UUID> hostelIds, @Param("hostelId") UUID hostelId, Pageable pageable);

    @Query("select t from Ticket t where t.status = com.bagsgraphics.hmd.ticket.TicketStatus.FIXED and t.fixedAt < :before")
    List<Ticket> fixedBefore(@Param("before") Instant before);

    List<Ticket> findTop10ByRoomIdAndIdNotOrderByCreatedAtDesc(UUID roomId, UUID id);
}
