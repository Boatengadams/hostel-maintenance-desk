package com.bagsgraphics.hmd.audit;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AuditRepository extends JpaRepository<AuditEvent, UUID> {

    @Query("""
            select a from AuditEvent a
            where (:action is null or a.action = :action)
              and (:actor is null or lower(a.actorEmail) like lower(concat('%', cast(:actor as string), '%')))
            """)
    Page<AuditEvent> search(@Param("action") String action, @Param("actor") String actor, Pageable pageable);
}
