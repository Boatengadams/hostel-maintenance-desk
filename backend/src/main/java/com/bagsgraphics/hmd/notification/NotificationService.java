package com.bagsgraphics.hmd.notification;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bagsgraphics.hmd.common.ApiException;
import com.bagsgraphics.hmd.common.PageResponse;
import com.bagsgraphics.hmd.user.UserRepository;

/** In-app notifications, optionally copied by email. Other modules call {@link #notify}. */
@Service
public class NotificationService {

    private final NotificationRepository repo;
    private final UserRepository users;
    private final EmailService email;

    public NotificationService(NotificationRepository repo, UserRepository users, EmailService email) {
        this.repo = repo;
        this.users = users;
        this.email = email;
    }

    public record NotificationResponse(UUID id, String title, String body, String link, boolean read, Instant createdAt) {
        static NotificationResponse from(Notification n) {
            return new NotificationResponse(n.getId(), n.getTitle(), n.getBody(), n.getLink(), n.getReadAt() != null, n.getCreatedAt());
        }
    }

    /**
     * @param link app-relative path the user opens from the notification, e.g. "/requests/123"
     * @param alsoEmail send an email copy to the user's address as well
     */
    @Transactional
    public NotificationResponse notify(UUID userId, String title, String body, String link, boolean alsoEmail) {
        Notification n = repo.save(new Notification(userId, title, body, link));
        if (alsoEmail) {
            users.findById(userId).filter(u -> u.isEnabled())
                    .ifPresent(u -> email.send(u.getEmail(), title, body == null ? title : body));
        }
        return NotificationResponse.from(n);
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> mine(UUID userId, Pageable pageable) {
        return PageResponse.of(repo.findByUserId(userId, pageable), NotificationResponse::from);
    }

    @Transactional(readOnly = true)
    public long unreadCount(UUID userId) {
        return repo.countByUserIdAndReadAtIsNull(userId);
    }

    @Transactional
    public void markRead(UUID userId, UUID notificationId) {
        Notification n = repo.findById(notificationId)
                .filter(x -> x.getUserId().equals(userId))
                .orElseThrow(() -> ApiException.notFound("Notification"));
        n.markRead();
    }

    @Transactional
    public int markAllRead(UUID userId) {
        return repo.markAllRead(userId, Instant.now());
    }
}
