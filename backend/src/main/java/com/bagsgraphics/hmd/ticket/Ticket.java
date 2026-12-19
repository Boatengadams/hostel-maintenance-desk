package com.bagsgraphics.hmd.ticket;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import org.hibernate.annotations.Generated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.generator.EventType;
import org.hibernate.type.SqlTypes;

import com.bagsgraphics.hmd.campus.Priority;
import com.bagsgraphics.hmd.campus.Room;
import com.bagsgraphics.hmd.common.ApiException;
import com.bagsgraphics.hmd.common.BaseEntity;

/** A fault report. Status changes only through {@link #moveTo}, which enforces the state machine. */
@Entity
@Table(name = "tickets")
public class Ticket extends BaseEntity {

    @Generated(event = EventType.INSERT)
    @Column(insertable = false, updatable = false)
    private Long number;

    @Column(nullable = false)
    private UUID reporterId;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "room_id")
    private Room room;

    @Column(nullable = false, length = 1000)
    private String description;

    @Column(nullable = false, length = 120)
    private String spot;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private String preferredWindows = "[]";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TicketStatus status = TicketStatus.OPEN;

    private UUID categoryId;

    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private Priority priority;

    @Column(nullable = false)
    private boolean triageConfirmed;

    private Instant dueAt;
    private Instant fixedAt;
    private Instant closedAt;
    private Short rating;

    @Column(length = 500)
    private String ratingComment;

    /** The catalogue fault the student picked; null for "Something else". */
    @Column(name = "fault_type_id")
    private UUID faultTypeId;

    protected Ticket() {}

    public Ticket(UUID reporterId, Room room, String description, String spot, String preferredWindowsJson) {
        this(reporterId, room, null, description, spot, preferredWindowsJson);
    }

    public Ticket(UUID reporterId, Room room, UUID faultTypeId, String description, String spot, String preferredWindowsJson) {
        this.faultTypeId = faultTypeId;
        this.reporterId = reporterId;
        this.room = room;
        this.description = description.strip();
        this.spot = spot.strip();
        this.preferredWindows = preferredWindowsJson;
    }

    /** Applies the state machine; returns the previous status. */
    TicketStatus moveTo(TicketStatus next, Instant now) {
        if (!status.canMoveTo(next)) {
            throw ApiException.conflict("bad_transition", "A ticket that is " + label(status) + " cannot become " + label(next) + ".");
        }
        TicketStatus from = status;
        status = next;
        if (next == TicketStatus.FIXED) fixedAt = now;
        if (next == TicketStatus.OPEN) fixedAt = null;
        if (next == TicketStatus.CLOSED || next == TicketStatus.CANCELLED) closedAt = now;
        return from;
    }

    void applyTriage(UUID categoryId, Priority priority, boolean confirmed, Duration overdueAfter) {
        this.categoryId = categoryId;
        this.priority = priority;
        this.triageConfirmed = this.triageConfirmed || confirmed;
        this.dueAt = getCreatedAt().plus(overdueAfter);
    }

    void rate(int rating, String comment) {
        this.rating = (short) rating;
        this.ratingComment = comment == null || comment.isBlank() ? null : comment.strip();
    }

    public boolean isOverdue(Instant now) {
        return status.isActive() && dueAt != null && now.isAfter(dueAt);
    }

    public String label() {
        return "HMD-" + String.format("%04d", number == null ? 0 : number);
    }

    static String label(TicketStatus s) {
        return s.name().toLowerCase(java.util.Locale.ROOT).replace('_', ' ');
    }

    public Long getNumber() { return number; }
    public UUID getReporterId() { return reporterId; }
    public Room getRoom() { return room; }
    public String getDescription() { return description; }
    public String getSpot() { return spot; }
    public String getPreferredWindows() { return preferredWindows; }
    public TicketStatus getStatus() { return status; }
    public UUID getCategoryId() { return categoryId; }
    public Priority getPriority() { return priority; }
    public boolean isTriageConfirmed() { return triageConfirmed; }
    public Instant getDueAt() { return dueAt; }
    public Instant getFixedAt() { return fixedAt; }
    public Instant getClosedAt() { return closedAt; }
    public Short getRating() { return rating; }
    public String getRatingComment() { return ratingComment; }

    public UUID getFaultTypeId() { return faultTypeId; }
}
