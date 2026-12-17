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

    public record ReportRequest(
            @NotBlank @Size(min = 10, max = 1000, message = "must be 10 to 1000 characters") String description,
            @NotBlank @Size(max = 120) String spot,
            @Size(max = 3, message = "attach at most 3 photos") List<@NotNull UUID> photoFileIds,
            @NotNull @Size(min = 1, max = 5, message = "choose 1 to 5 times") List<@Valid Window> preferredWindows) {}

    public record ConfirmRequest(@Min(1) @Max(5) int rating, @Size(max = 500) String comment) {}

    public record CommentRequest(@NotBlank @Size(max = 500) String comment) {}

    public record RoomInfo(UUID roomId, UUID hostelId, String hostel, String block, String roomNo) {}

    public record LogEntry(TicketStatus from, TicketStatus to, String actor, String note, Instant at) {}

    public record TicketSummary(UUID id, String number, TicketStatus status, Priority priority, String category,
                                boolean triageConfirmed, RoomInfo room, String spot, Instant createdAt, Instant dueAt,
                                boolean overdue, int photoCount) {}

    public record TicketDetail(UUID id, String number, TicketStatus status, String description, String spot, RoomInfo room,
                               String reporterName, String reporterPhone, List<Window> preferredWindows,
                               UUID categoryId, String category, Priority priority, boolean triageConfirmed,
                               Instant createdAt, Instant dueAt, boolean overdue, Instant fixedAt, Instant closedAt,
                               Integer rating, String ratingComment, List<Integer> photoPositions, List<LogEntry> log,
                               boolean isReporter, boolean canManage) {}
}
