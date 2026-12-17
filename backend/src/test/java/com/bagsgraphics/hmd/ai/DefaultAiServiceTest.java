package com.bagsgraphics.hmd.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.bagsgraphics.hmd.ai.AiService.ClassifyRequest;
import com.bagsgraphics.hmd.ai.AiService.CompletionRequest;

/** Unit tests: no network, no database. */
class DefaultAiServiceTest {

    ClaudeClient claude;
    AiSuggestionRepository repo;
    DefaultAiService ai;
    Map<String, List<String>> labels;

    @BeforeEach
    void setUp() {
        claude = mock(ClaudeClient.class);
        repo = mock(AiSuggestionRepository.class);
        when(claude.model()).thenReturn("claude-opus-5-5");
        ai = new DefaultAiService(claude, repo);
        labels = new LinkedHashMap<>();
        labels.put("urgent", List.of("fire", "flood", "injury", "smoke"));
        labels.put("normal", List.of());
    }

    @Test
    void withoutKeyUsesRulesAndLogs() {
        when(claude.available()).thenReturn(false);
        var r = ai.classify(new ClassifyRequest("triage", "Sort by urgency", "There is SMOKE in room 4", labels));
        assertThat(r.label()).isEqualTo("urgent");
        assertThat(r.fallback()).isTrue();
        assertThat(r.provider()).isEqualTo("rules");
        verify(claude, never()).complete(anyString(), anyString());
        ArgumentCaptor<AiSuggestion> saved = ArgumentCaptor.forClass(AiSuggestion.class);
        verify(repo).save(saved.capture());
        assertThat(saved.getValue().isFallback()).isTrue();
        assertThat(saved.getValue().getOutput()).isEqualTo("urgent");
    }

    @Test
    void claudeAnswerIsUsedWhenItIsAnAllowedLabel() {
        when(claude.available()).thenReturn(true);
        when(claude.complete(anyString(), anyString())).thenReturn(Optional.of(" Normal. "));
        var r = ai.classify(new ClassifyRequest("triage", "Sort", "There is smoke", labels));
        assertThat(r.label()).isEqualTo("normal");
        assertThat(r.fallback()).isFalse();
        assertThat(r.model()).isEqualTo("claude-opus-5-5");
    }

    @Test
    void unknownLabelRefusalOrErrorFallBackToRules() {
        when(claude.available()).thenReturn(true);
        when(claude.complete(anyString(), anyString())).thenReturn(Optional.of("maybe?"));
        assertThat(ai.classify(new ClassifyRequest("t", "i", "flood", labels)).fallback()).isTrue();

        when(claude.complete(anyString(), anyString())).thenReturn(Optional.empty());
        assertThat(ai.classify(new ClassifyRequest("t", "i", "flood", labels)).label()).isEqualTo("urgent");

        when(claude.complete(anyString(), anyString())).thenThrow(new IllegalStateException("network down"));
        var r = ai.classify(new ClassifyRequest("t", "i", "nothing matches", labels));
        assertThat(r.label()).isEqualTo("normal");
        assertThat(r.fallback()).isTrue();
    }

    @Test
    void completeUsesClaudeThenFallbackText() {
        when(claude.available()).thenReturn(true);
        when(claude.complete(anyString(), anyString(), any())).thenReturn(Optional.of("A short summary."));
        var ok = ai.complete(new CompletionRequest("summary", "Summarise", "long text", "Summary unavailable."));
        assertThat(ok.text()).isEqualTo("A short summary.");
        assertThat(ok.fallback()).isFalse();

        when(claude.complete(anyString(), anyString(), any())).thenThrow(new RuntimeException("boom"));
        var fb = ai.complete(new CompletionRequest("summary", "Summarise", "long text", "Summary unavailable."));
        assertThat(fb.text()).isEqualTo("Summary unavailable.");
        assertThat(fb.fallback()).isTrue();

        when(claude.available()).thenReturn(false);
        assertThat(ai.complete(new CompletionRequest("summary", "s", "p", "F")).provider()).isEqualTo("rules");
        assertThat(ai.claudeConfigured()).isFalse();
        assertThat(ai.model()).isEqualTo("claude-opus-5-5");
    }

    @Test
    void longInputsAreTruncatedInTheLog() {
        when(claude.available()).thenReturn(false);
        ai.complete(new CompletionRequest("t", "s", "x".repeat(2000), "F"));
        ArgumentCaptor<AiSuggestion> saved = ArgumentCaptor.forClass(AiSuggestion.class);
        verify(repo).save(saved.capture());
        assertThat(saved.getValue().getInputExcerpt()).hasSize(500);
        assertThat(saved.getValue().getInputChars()).isEqualTo(2000);
    }

    @Test
    void ruleHelpers() {
        assertThat(RuleBasedAi.matchLabel(null, labels.keySet())).isNull();
        assertThat(RuleBasedAi.matchLabel("URGENT!", labels.keySet())).isEqualTo("urgent");
        assertThat(RuleBasedAi.classify(null, labels)).isEqualTo("normal");
        assertThatThrownBy(() -> RuleBasedAi.classify("x", Map.of())).isInstanceOf(IllegalArgumentException.class);
        verify(repo, never()).save(any());
    }

    @Test
    void imagesArePassedToClaude() {
        when(claude.available()).thenReturn(true);
        var img = new AiService.Image(new byte[] {1, 2, 3}, "image/jpeg");
        when(claude.complete(anyString(), anyString(), org.mockito.ArgumentMatchers.eq(List.of(img))))
                .thenReturn(Optional.of("Looks like a scorched socket."));
        var r = ai.complete(new CompletionRequest("photo", "Describe", "What is wrong?", "F", List.of(img)));
        assertThat(r.text()).isEqualTo("Looks like a scorched socket.");
        assertThat(new CompletionRequest("t", "s", "p", "F", null).images()).isEmpty();
    }
}
