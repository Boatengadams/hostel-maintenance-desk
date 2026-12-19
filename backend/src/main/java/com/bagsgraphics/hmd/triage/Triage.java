package com.bagsgraphics.hmd.triage;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import com.bagsgraphics.hmd.campus.Priority;

/** The suggestion for one ticket and the manager's final decision (FR3, FR8). */
@Entity
@Table(name = "triage")
public class Triage {

    /** FAULT: trade and urgency from the catalogue fault the student picked (urgency possibly raised by words or AI). */
    public enum Source { AI, KEYWORDS, MANUAL, FAULT }

    @Id
    private UUID ticketId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Source source;

    @Column(nullable = false)
    private UUID suggestedCategoryId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Priority suggestedPriority;

    @Column(nullable = false, precision = 3, scale = 2)
    private BigDecimal confidence;

    @Column(length = 300) private String reason;
    @Column(length = 300) private String safetyTip;
    @Column(length = 300) private String tools;

    private UUID finalCategoryId;

    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private Priority finalPriority;

    private UUID confirmedBy;
    private Instant confirmedAt;

    @Column(nullable = false) private Instant createdAt;
    @Column(nullable = false) private Instant updatedAt;

    protected Triage() {}

    Triage(UUID ticketId, Source source, UUID categoryId, Priority priority, double confidence,
           String reason, String safetyTip, String tools) {
        this.ticketId = ticketId;
        this.source = source;
        this.suggestedCategoryId = categoryId;
        this.suggestedPriority = priority;
        this.confidence = BigDecimal.valueOf(Math.clamp(confidence, 0.0, 1.0)).setScale(2, java.math.RoundingMode.HALF_UP);
        this.reason = cut(reason);
        this.safetyTip = cut(safetyTip);
        this.tools = cut(tools);
    }

    void confirm(UUID categoryId, Priority priority, UUID by) {
        finalCategoryId = categoryId;
        finalPriority = priority;
        confirmedBy = by;
        confirmedAt = Instant.now();
    }

    /** The AI's suggestion matched the manager's final choice exactly. */
    public boolean agreed() {
        return confirmedAt != null && suggestedCategoryId.equals(finalCategoryId) && suggestedPriority == finalPriority;
    }

    /**
     * AI text is shown to staff and copied into messages: strip anything that could pass as an instruction to
     * contact or pay someone (links, phone numbers, money amounts). Prompt injection via the report can't add them.
     */
    static String clean(String s) {
        if (s == null) return null;
        return s.replaceAll("(?i)\\b(?:https?://|www\\.)\\S+", "[link removed]")
                .replaceAll("(?:\\+?\\d[\\d\\s-]{7,}\\d)", "[number removed]")
                .replaceAll("(?i)(?:GH[S₵C]?|₵|\\$|USD|cedis?)\\s?\\d[\\d,.]*|\\d[\\d,.]*\\s?(?:GH[S₵C]?|₵|cedis?)", "[amount removed]");
    }

    private static String cut(String s) {
        if (s == null || s.isBlank()) return null;
        String t = clean(s).strip().replaceAll("\\s+", " ");
        return t.length() > 300 ? t.substring(0, 297) + "..." : t;
    }

    @PrePersist void onCreate() { createdAt = updatedAt = Instant.now(); }
    @PreUpdate void onUpdate() { updatedAt = Instant.now(); }

    public UUID getTicketId() { return ticketId; }
    public Source getSource() { return source; }
    public UUID getSuggestedCategoryId() { return suggestedCategoryId; }
    public Priority getSuggestedPriority() { return suggestedPriority; }
    public BigDecimal getConfidence() { return confidence; }
    public String getReason() { return reason; }
    public String getSafetyTip() { return safetyTip; }
    public String getTools() { return tools; }
    public UUID getFinalCategoryId() { return finalCategoryId; }
    public Priority getFinalPriority() { return finalPriority; }
    public UUID getConfirmedBy() { return confirmedBy; }
    public Instant getConfirmedAt() { return confirmedAt; }
}
