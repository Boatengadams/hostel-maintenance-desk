package com.bagsgraphics.hmd.ai;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Deterministic fallback: keyword scoring for classification, fixed text for completion. */
final class RuleBasedAi {

    private RuleBasedAi() {}

    /** Picks the label whose keywords appear most often; ties go to the earlier label; no hits gives the last label. */
    static String classify(String text, Map<String, List<String>> labels) {
        List<String> names = new ArrayList<>(labels.keySet());
        if (names.isEmpty()) {
            throw new IllegalArgumentException("At least one label is required");
        }
        String haystack = text == null ? "" : text.toLowerCase(Locale.ROOT);
        String best = names.getLast();
        int bestScore = 0;
        for (String label : names) {
            int score = 0;
            for (String kw : labels.get(label)) {
                String k = kw.toLowerCase(Locale.ROOT).strip();
                if (!k.isEmpty() && haystack.contains(k)) {
                    score++;
                }
            }
            if (score > bestScore) {
                best = label;
                bestScore = score;
            }
        }
        return best;
    }

    /** Matches the model's answer to one of the allowed labels, ignoring case and stray punctuation. */
    static String matchLabel(String answer, Iterable<String> labels) {
        if (answer == null) {
            return null;
        }
        String cleaned = answer.strip().toLowerCase(Locale.ROOT).replaceAll("^[^a-z0-9]+|[^a-z0-9]+$", "");
        for (String label : labels) {
            if (label.toLowerCase(Locale.ROOT).equals(cleaned)) {
                return label;
            }
        }
        return null;
    }
}
