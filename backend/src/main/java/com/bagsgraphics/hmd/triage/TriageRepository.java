package com.bagsgraphics.hmd.triage;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TriageRepository extends JpaRepository<Triage, UUID> {

    @Query("select count(t) from Triage t where t.source = :source and t.confirmedAt between :from and :to")
    long countConfirmed(@Param("source") Triage.Source source, @Param("from") Instant from, @Param("to") Instant to);

    @Query("""
            select count(t) from Triage t where t.source = :source and t.confirmedAt between :from and :to
              and t.suggestedCategoryId = t.finalCategoryId and t.suggestedPriority = t.finalPriority
            """)
    long countAgreed(@Param("source") Triage.Source source, @Param("from") Instant from, @Param("to") Instant to);
}
