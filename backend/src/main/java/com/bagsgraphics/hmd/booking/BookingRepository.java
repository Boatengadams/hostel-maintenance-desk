package com.bagsgraphics.hmd.booking;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BookingRepository extends JpaRepository<Booking, UUID> {

    Optional<Booking> findByTicketIdAndCurrentTrue(UUID ticketId);

    boolean existsByTicketIdAndArtisanIdAndCurrentTrue(UUID ticketId, UUID artisanId);

    /** The artisan has a current visit AND the job is still live (booked, under way or awaiting the student's confirmation). */
    @Query("""
            select count(b) > 0 from Booking b, com.bagsgraphics.hmd.ticket.Ticket t
            where t.id = b.ticketId and b.ticketId = :ticketId and b.artisanId = :artisanId and b.current = true
              and t.status in (com.bagsgraphics.hmd.ticket.TicketStatus.BOOKED, com.bagsgraphics.hmd.ticket.TicketStatus.ON_THE_WAY,
                               com.bagsgraphics.hmd.ticket.TicketStatus.IN_PROGRESS, com.bagsgraphics.hmd.ticket.TicketStatus.FIXED)
            """)
    boolean artisanHasLiveJob(@Param("ticketId") UUID ticketId, @Param("artisanId") UUID artisanId);

    Optional<Booking> findFirstByTicketIdOrderByCreatedAtDesc(UUID ticketId);

    @Query("""
            select b from Booking b where b.current = true and b.artisanId = :artisanId
              and b.visitStart < :to and b.visitEnd > :from order by b.visitStart
            """)
    List<Booking> currentBetween(@Param("artisanId") UUID artisanId, @Param("from") Instant from, @Param("to") Instant to);

    @Query("select count(b) from Booking b where b.current = true and b.artisanId = :artisanId and b.visitStart between :from and :to")
    long workload(@Param("artisanId") UUID artisanId, @Param("from") Instant from, @Param("to") Instant to);
}
