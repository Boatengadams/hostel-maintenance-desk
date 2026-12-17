package com.bagsgraphics.hmd.triage;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import com.bagsgraphics.hmd.campus.Priority;

/** FR4: deterministic fallback. Most keyword hits wins; ties go to the earlier entry; no hits gives the last entry. */
final class KeywordTriage {

    private KeywordTriage() {}

    record Result(UUID categoryId, Priority priority, int hits) {}

    static Result classify(String text, Map<UUID, List<String>> categories, Map<Priority, List<String>> priorities) {
        String hay = " " + (text == null ? "" : text.toLowerCase(Locale.ROOT)) + " ";
        UUID bestCat = null;
        int bestCatHits = 0;
        UUID lastCat = null;
        for (var e : categories.entrySet()) {
            lastCat = e.getKey();
            int hits = hits(hay, e.getValue());
            if (hits > bestCatHits) {
                bestCat = e.getKey();
                bestCatHits = hits;
            }
        }
        Priority bestPri = Priority.LOW;
        int bestPriHits = 0;
        for (var e : priorities.entrySet()) { // most urgent first, so urgency wins ties
            int hits = hits(hay, e.getValue());
            if (hits > bestPriHits) {
                bestPri = e.getKey();
                bestPriHits = hits;
            }
        }
        return new Result(bestCat != null ? bestCat : lastCat, bestPri, bestCatHits + bestPriHits);
    }

    private static int hits(String hay, List<String> keywords) {
        int n = 0;
        for (String k : keywords) {
            if (!k.isBlank() && hay.contains(k.toLowerCase(Locale.ROOT))) n++;
        }
        return n;
    }

    static String safetyTip(Priority p) {
        return switch (p) {
            case EMERGENCY -> "Keep away from the fault. If it is electrical and safe to do so, switch off the power at the room's main switch. For fire or gas, leave the room and alert the porter.";
            case HIGH -> "Avoid using the faulty item until the artisan has checked it.";
            case MEDIUM, LOW -> "No special precautions. Avoid forcing or repairing it yourself.";
        };
    }
}
