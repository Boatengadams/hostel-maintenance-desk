package com.bagsgraphics.hmd.ai;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.core.JsonValue;
import com.anthropic.models.beta.messages.BetaBase64ImageSource;
import com.anthropic.models.beta.messages.BetaContentBlockParam;
import com.anthropic.models.beta.messages.BetaImageBlockParam;
import com.anthropic.models.beta.messages.BetaMessage;
import com.anthropic.models.beta.messages.BetaTextBlockParam;
import com.anthropic.models.beta.messages.BetaOutputConfig;
import com.anthropic.models.beta.messages.MessageCreateParams;

import org.springframework.stereotype.Component;

import com.bagsgraphics.hmd.common.AppProperties;

/**
 * Thin wrapper over the official Anthropic Java SDK. Returns empty when the model refused
 * or produced no text, so the caller falls back to rules. Throws SDK exceptions on API errors.
 * Server-side refusal fallbacks (beta) are on by default; set AI_SERVER_FALLBACKS=false to turn them off.
 */
@Component
public class ClaudeClient {

    static final String FALLBACK_BETA = "server-side-fallback-2026-07-01";

    private final AppProperties.Ai cfg;
    private final AnthropicClient client;

    public ClaudeClient(AppProperties props) {
        this.cfg = props.ai();
        this.client = cfg.claudeConfigured()
                ? AnthropicOkHttpClient.builder()
                        .apiKey(cfg.apiKey())
                        .timeout(cfg.timeout())
                        .maxRetries(2)
                        .build()
                : null;
    }

    public boolean available() {
        return client != null;
    }

    public String model() {
        return cfg.model();
    }

    public Optional<String> complete(String system, String prompt) {
        return complete(system, prompt, List.of());
    }

    public Optional<String> complete(String system, String prompt, List<AiService.Image> images) {
        if (client == null) {
            return Optional.empty();
        }
        MessageCreateParams.Builder params = MessageCreateParams.builder()
                .model(cfg.model())
                .maxTokens(cfg.maxTokens())
                .system(system)
                .outputConfig(BetaOutputConfig.builder().effort(effort()).build());
        if (images.isEmpty()) {
            params.addUserMessage(prompt);
        } else {
            // Images first, then the text that refers to them.
            List<BetaContentBlockParam> blocks = new ArrayList<>();
            for (AiService.Image img : images) {
                blocks.add(BetaContentBlockParam.ofImage(BetaImageBlockParam.builder()
                        .source(BetaBase64ImageSource.builder()
                                .data(Base64.getEncoder().encodeToString(img.data()))
                                .mediaType(BetaBase64ImageSource.MediaType.of(img.mediaType()))
                                .build())
                        .build()));
            }
            blocks.add(BetaContentBlockParam.ofText(BetaTextBlockParam.builder().text(prompt).build()));
            params.addUserMessageOfContentBlockParams(blocks);
        }
        if (cfg.serverFallbacks()) {
            params.addBeta(FALLBACK_BETA).putAdditionalBodyProperty("fallbacks", JsonValue.from("default"));
        }
        BetaMessage message = client.beta().messages().create(params.build());
        boolean refused = message.stopReason().map(r -> "refusal".equals(r.toString())).orElse(false);
        if (refused) {
            return Optional.empty();
        }
        String text = message.content().stream()
                .flatMap(block -> block.text().stream())
                .map(t -> t.text())
                .collect(Collectors.joining("\n"))
                .strip();
        return text.isEmpty() ? Optional.empty() : Optional.of(text);
    }

    private BetaOutputConfig.Effort effort() {
        return switch (cfg.effort().toLowerCase(java.util.Locale.ROOT)) {
            case "medium" -> BetaOutputConfig.Effort.MEDIUM;
            case "high" -> BetaOutputConfig.Effort.HIGH;
            case "xhigh" -> BetaOutputConfig.Effort.XHIGH;
            case "max" -> BetaOutputConfig.Effort.MAX;
            default -> BetaOutputConfig.Effort.LOW;
        };
    }
}
