package com.bagsgraphics.hmd.audit;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.bagsgraphics.hmd.common.CurrentUser;
import com.bagsgraphics.hmd.common.PageResponse;

/**
 * Writes audit rows in their own transaction, so a failed action (e.g. a bad login)
 * is still recorded even when the caller's transaction rolls back.
 */
@Service
public class AuditService {

    private static final int MAX_DETAILS = 2000;

    private final AuditRepository repo;

    public AuditService(AuditRepository repo) {
        this.repo = repo;
    }

    /** Record an action by the signed-in user. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(String action, String targetType, String targetId, String details) {
        recordAs(CurrentUser.id().orElse(null), CurrentUser.email().orElse(null), action, targetType, targetId, details);
    }

    /** Record an action for an explicit actor (used before a token exists, e.g. login). */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordAs(UUID actorId, String actorEmail, String action, String targetType, String targetId, String details) {
        String trimmed = details != null && details.length() > MAX_DETAILS ? details.substring(0, MAX_DETAILS) : details;
        repo.save(new AuditEvent(actorId, actorEmail, action, targetType, targetId, trimmed, CurrentUser.ip().orElse(null)));
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditResponse> search(String action, String actor, Pageable pageable) {
        String a = action == null || action.isBlank() ? null : action.strip();
        String who = actor == null || actor.isBlank() ? null : actor.strip();
        return PageResponse.of(repo.search(a, who, pageable), AuditResponse::from);
    }

    public record AuditResponse(UUID id, Instant createdAt, UUID actorId, String actorEmail, String action,
                                String targetType, String targetId, String details, String ip) {
        static AuditResponse from(AuditEvent e) {
            return new AuditResponse(e.getId(), e.getCreatedAt(), e.getActorId(), e.getActorEmail(), e.getAction(),
                    e.getTargetType(), e.getTargetId(), e.getDetails(), e.getIp());
        }
    }
}
