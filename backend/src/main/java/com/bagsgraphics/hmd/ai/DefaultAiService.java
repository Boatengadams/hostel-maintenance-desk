package com.bagsgraphics.hmd.ai;

import java.util.Optional;


import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.bagsgraphics.hmd.common.CurrentUser;

/** Claude first; rules when Claude is not configured, fails, refuses, or answers outside the allowed labels. */
@Service
public class DefaultAiService implements AiService {

    private static final Logger log = LoggerFactory.getLogger(DefaultAiService.class);
    private static final int EXCERPT = 500;

    private final ClaudeClient claude;
    private final AiSuggestionRepository suggestions;

    public DefaultAiService(ClaudeClient claude, AiSuggestionRepository suggestions) {
        this.claude = claude;
        this.suggestions = suggestions;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public CompletionResult complete(CompletionRequest req) {
        long start = System.nanoTime();
        String error = null;
        if (claude.available()) {
            try {
                Optional<String> text = claude.complete(req.system(), req.prompt(), req.images());
                if (text.isPresent()) {
                    return logged(req.task(), req.prompt(), new CompletionResult(text.get(), "claude", claude.model(), false), start, null);
                }
                error = "refused or empty";
            } catch (RuntimeException e) { // AI must never break the feature: any failure falls back to rules
                error = e.getClass().getSimpleName() + ": " + e.getMessage();
                log.warn("Claude call for task {} failed, using fallback: {}", req.task(), error);
            }
        }
        return logged(req.task(), req.prompt(), new CompletionResult(req.fallbackText(), "rules", null, true), start, error);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ClassifyResult classify(ClassifyRequest req) {
        long start = System.nanoTime();
        String error = null;
        if (claude.available()) {
            String system = req.instructions() + "\n\nReply with exactly one of these labels and nothing else: "
                    + String.join(", ", req.labels().keySet()) + ".";
            try {
                Optional<String> answer = claude.complete(system, req.text());
                String label = answer.map(a -> RuleBasedAi.matchLabel(a, req.labels().keySet())).orElse(null);
                if (label != null) {
                    ClassifyResult r = new ClassifyResult(label, "claude", claude.model(), false);
                    save(req.task(), req.text(), label, r.provider(), r.model(), false, start, null);
                    return r;
                }
                error = answer.isPresent() ? "label not in allowed set: " + truncate(answer.get(), 100) : "refused or empty";
            } catch (RuntimeException e) { // AI must never break the feature: any failure falls back to rules
                error = e.getClass().getSimpleName() + ": " + e.getMessage();
                log.warn("Claude classify for task {} failed, using fallback: {}", req.task(), error);
            }
        }
        String label = RuleBasedAi.classify(req.text(), req.labels());
        save(req.task(), req.text(), label, "rules", null, true, start, error);
        return new ClassifyResult(label, "rules", null, true);
    }

    @Override
    public boolean claudeConfigured() {
        return claude.available();
    }

    @Override
    public String model() {
        return claude.model();
    }

    private CompletionResult logged(String task, String input, CompletionResult r, long start, String error) {
        save(task, input, r.text(), r.provider(), r.model(), r.fallback(), start, error);
        return r;
    }

    private void save(String task, String input, String output, String provider, String model, boolean fallback,
                      long start, String error) {
        int ms = (int) ((System.nanoTime() - start) / 1_000_000);
        suggestions.save(new AiSuggestion(task, CurrentUser.id().orElse(null), provider, model, fallback,
                input == null ? 0 : input.length(), truncate(input, EXCERPT), output, ms, truncate(error, 500)));
    }

    private static String truncate(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }
}
