package com.bagsgraphics.hmd.ai;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import com.bagsgraphics.hmd.common.BaseEntity;

/** Log row for one AI call: what was asked (excerpt), what came back, and who answered. */
@Entity
@Table(name = "ai_suggestions")
public class AiSuggestion extends BaseEntity {

    @Column(nullable = false, length = 80)
    private String task;

    private UUID userId;

    @Column(nullable = false, length = 20)
    private String provider;

    @Column(length = 60)
    private String model;

    @Column(nullable = false)
    private boolean fallback;

    @Column(nullable = false)
    private int inputChars;

    @Column(columnDefinition = "text")
    private String inputExcerpt;

    @Column(columnDefinition = "text")
    private String output;

    @Column(nullable = false)
    private int latencyMs;

    @Column(length = 500)
    private String error;

    protected AiSuggestion() {}

    public AiSuggestion(String task, UUID userId, String provider, String model, boolean fallback, int inputChars,
                        String inputExcerpt, String output, int latencyMs, String error) {
        this.task = task;
        this.userId = userId;
        this.provider = provider;
        this.model = model;
        this.fallback = fallback;
        this.inputChars = inputChars;
        this.inputExcerpt = inputExcerpt;
        this.output = output;
        this.latencyMs = latencyMs;
        this.error = error;
    }

    public String getTask() { return task; }
    public UUID getUserId() { return userId; }
    public String getProvider() { return provider; }
    public String getModel() { return model; }
    public boolean isFallback() { return fallback; }
    public int getInputChars() { return inputChars; }
    public String getInputExcerpt() { return inputExcerpt; }
    public String getOutput() { return output; }
    public int getLatencyMs() { return latencyMs; }
    public String getError() { return error; }
}
