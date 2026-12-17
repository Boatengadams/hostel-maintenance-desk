package com.bagsgraphics.hmd.alerts;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.bagsgraphics.hmd.common.CurrentUser;

@RestController
public class LiveController {

    private final LiveHub live;

    public LiveController(LiveHub live) {
        this.live = live;
    }

    /** Server-sent events for the signed-in user. The web app reads it with fetch (so the bearer token is sent). */
    @GetMapping(value = "/api/live", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter live() {
        return live.open(CurrentUser.requireId());
    }
}
