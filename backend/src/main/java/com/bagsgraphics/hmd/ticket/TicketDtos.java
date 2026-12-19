package com.bagsgraphics.hmd.ticket;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import com.bagsgraphics.hmd.campus.Priority;

/** Request and response shapes for the ticket endpoints. */
public final class TicketDtos {

    private TicketDtos() {}

    /** A time the student is free: [start, start + 2 h). */
    public record Window(@NotNull Instant start, Instant end) {}

    /**
     * One fault. With a catalogue fault the details are optional (the fault says what it is); for "Something else"
     * (no faultTypeId) the description must be 10 to 1000 characters.
     */
    public record ReportRequest(
            UUID faultTypeId,
            @Size(max = 1000, message = "must be at most 1000 characters") String description,
            @NotBlank @Size(max = 120) String spot,
            @Size(max = 3, message = "attach at most 3 photos") List<@NotNull UUID> photoFileIds,
            @NotNull @Size(min = 1, max = 5, message = "choose 1 to 5 times") List<@Valid Window> preferredWindows) {}

    public record ReportItem(
            UUID faultTypeId,
            @Size(max = 1000, message = "must be at most 1000 characters") String description,
            @NotBlank @Size(max = 120) String spot,
            @Size(max = 3, message = "attach at most 3 photos") List<@NotNull UUID> photoFileIds) {}

    /** Several faults in one go; each becomes its own ticket (own artisan, own booking). */
    public record BatchReportRequest(
            @NotNull @Size(min = 1, max = 5, message = "report 1 to 5 faults at a time") List<@Valid ReportItem> items,
            @NotNull @Size(min = 1, max = 5, message = "choose 1 to 5 times") List<@Valid Window> preferredWindows) {}

    /** An open report of the same fault in the student's block, for "Me too" instead of a duplicate. */
    public record SimilarTicket(UUID id, String number, String fault, String block, Instant createdAt, int meToo, boolean mine) {}

    public record ConfirmRequest(@Min(1) @Max(5) int rating, @Size(max = 500) String comment) {}

    public record CommentRequest(@NotBlank @Size(max = 500) String comment) {}

    public record RoomInfo(UUID roomId, UUID hostelId, String hostel, String block, String roomNo) {}

    public record LogEntry(TicketStatus from, TicketStatus to, String actor, String note, Instant at) {}

    public record TicketSummary(UUID id, String number, TicketStatus status, Priority priority, String category,
                                boolean triageConfirmed, RoomInfo room, String spot, Instant createdAt, Instant dueAt,
                                boolean overdue, int photoCount, String fault, int meToo) {}

    public record TicketDetail(UUID id, String number, TicketStatus status, String description, String spot, RoomInfo room,
                               String reporterName, String reporterPhone, List<Window> preferredWindows,
                               UUID categoryId, String category, Priority priority, boolean triageConfirmed,
                               Instant createdAt, Instant dueAt, boolean overdue, Instant fixedAt, Instant closedAt,
                               Integer rating, String ratingComment, List<Integer> photoPositions, List<LogEntry> log,
                               boolean isReporter, boolean canManage, UUID faultTypeId, String fault, int meToo,
                               Viewer viewer) {}

    /**
     * Who is looking, decided on the server. FOLLOWER = a student who tapped "Me too": they see progress, not the
     * reporter's details, photos or times. Use this (not isReporter/canManage) to decide what else to reveal.
     */
    public enum Viewer { REPORTER, MANAGER, ARTISAN, FOLLOWER;
        public boolean staff() { return this == MANAGER || this == ARTISAN; }
    }
}
