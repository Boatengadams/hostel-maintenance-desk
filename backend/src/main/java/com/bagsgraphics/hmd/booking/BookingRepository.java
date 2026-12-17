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

    @Query("""
            select b from Booking b where b.current = true and b.artisanId = :artisanId
              and b.visitStart < :to and b.visitEnd > :from order by b.visitStart
            """)
    List<Booking> currentBetween(@Param("artisanId") UUID artisanId, @Param("from") Instant from, @Param("to") Instant to);

    @Query("select count(b) from Booking b where b.current = true and b.artisanId = :artisanId and b.visitStart between :from and :to")
    long workload(@Param("artisanId") UUID artisanId, @Param("from") Instant from, @Param("to") Instant to);
}
