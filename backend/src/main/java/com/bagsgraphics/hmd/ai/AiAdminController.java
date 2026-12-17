package com.bagsgraphics.hmd.ai;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.bagsgraphics.hmd.common.PageResponse;

@RestController
@RequestMapping("/api/admin/ai")
public class AiAdminController {

    private final AiService ai;
    private final AiSuggestionRepository suggestions;

    public AiAdminController(AiService ai, AiSuggestionRepository suggestions) {
        this.ai = ai;
        this.suggestions = suggestions;
    }

    public record AiStatus(boolean claudeConfigured, String model) {}

    public record SuggestionResponse(UUID id, Instant createdAt, String task, String provider, String model,
                                     boolean fallback, int inputChars, String output, int latencyMs, String error) {
        static SuggestionResponse from(AiSuggestion s) {
            return new SuggestionResponse(s.getId(), s.getCreatedAt(), s.getTask(), s.getProvider(), s.getModel(),
                    s.isFallback(), s.getInputChars(), s.getOutput(), s.getLatencyMs(), s.getError());
        }
    }

    @GetMapping("/status")
    @PreAuthorize("hasAuthority('ai:read')")
    public AiStatus status() {
        return new AiStatus(ai.claudeConfigured(), ai.model());
    }

    /** The input excerpt is left out of the list on purpose; it may hold personal data. */
    @GetMapping("/suggestions")
    @PreAuthorize("hasAuthority('ai:read')")
    @Transactional(readOnly = true)
    public PageResponse<SuggestionResponse> suggestions(@RequestParam(defaultValue = "0") int page,
                                                        @RequestParam(defaultValue = "50") int size) {
        return PageResponse.of(suggestions.findAll(
                PageResponse.pageable(page, size, Sort.by(Sort.Direction.DESC, "createdAt"))), SuggestionResponse::from);
    }
}
