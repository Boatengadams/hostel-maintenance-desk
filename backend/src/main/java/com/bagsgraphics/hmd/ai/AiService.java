package com.bagsgraphics.hmd.ai;

import java.util.List;
import java.util.Map;

/**
 * The only way modules use AI. Results are suggestions for a human to accept or change;
 * never take a final action (dispatch, approve, allocate, refund) from them automatically.
 * Every call is logged to ai_suggestions. With no API key, no internet, an error or a refusal,
 * the rule-based fallback answers instead and {@code fallback} is true.
 */
public interface AiService {

    /**
     * @param task         short stable name for the log, e.g. "fault-summary"
     * @param system       instructions for the model
     * @param prompt       the user content; keep personal data to the minimum the task needs
     * @param fallbackText what to return when AI is unavailable
     */
    record CompletionRequest(String task, String system, String prompt, String fallbackText, List<Image> images) {
        public CompletionRequest(String task, String system, String prompt, String fallbackText) {
            this(task, system, prompt, fallbackText, List.of());
        }

        public CompletionRequest {
            images = images == null ? List.of() : List.copyOf(images);
        }
    }

    /**
     * A picture for the model to look at (JPEG, PNG, GIF or WebP, ideally under 1 MB).
     * Only send photos the user was told would go to an AI service.
     */
    record Image(byte[] data, String mediaType) {}

    record CompletionResult(String text, String provider, String model, boolean fallback) {}

    /**
     * @param labels each allowed label with keywords the rule-based fallback uses, e.g.
     *               {"urgent": ["fire", "flood", "injury"], "normal": []}. The last label is the default.
     */
    record ClassifyRequest(String task, String instructions, String text, Map<String, List<String>> labels) {}

    record ClassifyResult(String label, String provider, String model, boolean fallback) {}

    CompletionResult complete(CompletionRequest request);

    ClassifyResult classify(ClassifyRequest request);

    boolean claudeConfigured();

    String model();
}
