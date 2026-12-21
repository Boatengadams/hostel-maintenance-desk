package com.bagsgraphics.hmd.alerts;

import java.io.IOException;
import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;

import org.springframework.context.annotation.Lazy;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * NFR2: pushes "ticket-changed" events to open screens (server-sent events). One instance only;
 * with several API instances, fan out through Postgres LISTEN/NOTIFY.
 */
// Scheduled jobs and start-up work must run even when the app starts lazily (render profile).
@Lazy(false)
@Component
public class LiveHub {

    /** Same as the access-token lifetime: the client reconnects with a fresh token, or not at all if signed out. */
    static final long TIMEOUT_MS = Duration.ofMinutes(15).toMillis();
    static final int MAX_STREAMS_PER_USER = 5;

    private final Map<UUID, Set<SseEmitter>> streams = new ConcurrentHashMap<>();

    public SseEmitter open(UUID userId) {
        Set<SseEmitter> mine = streams.computeIfAbsent(userId, k -> new CopyOnWriteArraySet<>());
        if (mine.size() >= MAX_STREAMS_PER_USER) {
            mine.stream().findFirst().ifPresent(old -> { mine.remove(old); old.complete(); });
        }
        SseEmitter e = new SseEmitter(TIMEOUT_MS);
        mine.add(e);
        Runnable drop = () -> mine.remove(e);
        e.onCompletion(drop);
        e.onTimeout(drop);
        e.onError(x -> drop.run());
        send(e, SseEmitter.event().name("ready").data("{}"));
        return e;
    }

    public record TicketChanged(UUID ticketId, String status) {}

    public void ticketChanged(Collection<UUID> userIds, UUID ticketId, String status) {
        for (UUID u : userIds) {
            for (SseEmitter e : streams.getOrDefault(u, Set.of())) {
                send(e, SseEmitter.event().name("ticket-changed").data(new TicketChanged(ticketId, status), MediaType.APPLICATION_JSON));
            }
        }
    }

    /** Keeps proxies from closing idle streams. */
    @Scheduled(fixedRate = 25_000)
    public void heartbeat() {
        streams.values().forEach(set -> set.forEach(e -> send(e, SseEmitter.event().comment("ping"))));
    }

    /** A disabled or deactivated user stops receiving events at once. */
    @org.springframework.context.event.EventListener
    public void onUserDisabled(com.bagsgraphics.hmd.user.UserService.UserDisabled event) {
        Set<SseEmitter> mine = streams.remove(event.userId());
        if (mine != null) mine.forEach(SseEmitter::complete);
    }

    int openStreams(UUID userId) {
        return streams.getOrDefault(userId, Set.of()).size();
    }

    private void send(SseEmitter e, SseEmitter.SseEventBuilder event) {
        try {
            e.send(event);
        } catch (IOException | IllegalStateException ex) {
            streams.values().forEach(set -> set.remove(e));
        }
    }

    List<UUID> connectedUsers() {
        return List.copyOf(streams.keySet());
    }
}
