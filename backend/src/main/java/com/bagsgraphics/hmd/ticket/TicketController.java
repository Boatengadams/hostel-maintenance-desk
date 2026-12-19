package com.bagsgraphics.hmd.ticket;

import java.util.Set;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.bagsgraphics.hmd.common.PageResponse;
import com.bagsgraphics.hmd.file.FileService.FileContent;
import com.bagsgraphics.hmd.ticket.TicketDtos.BatchReportRequest;
import com.bagsgraphics.hmd.ticket.TicketDtos.CommentRequest;
import com.bagsgraphics.hmd.ticket.TicketDtos.ConfirmRequest;
import com.bagsgraphics.hmd.ticket.TicketDtos.ReportRequest;
import com.bagsgraphics.hmd.ticket.TicketDtos.SimilarTicket;
import com.bagsgraphics.hmd.ticket.TicketDtos.TicketDetail;
import com.bagsgraphics.hmd.ticket.TicketDtos.TicketSummary;

@RestController
public class TicketController {

    private final TicketService tickets;

    public TicketController(TicketService tickets) {
        this.tickets = tickets;
    }

    @PostMapping("/api/tickets")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('tickets:report')")
    public TicketDetail report(@Valid @RequestBody ReportRequest req) {
        return tickets.report(req);
    }

    /** Several faults at once; one ticket each. */
    @PostMapping("/api/tickets/batch")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('tickets:report')")
    public java.util.List<TicketDetail> reportMany(@Valid @RequestBody BatchReportRequest req) {
        return tickets.reportMany(req.items(), req.preferredWindows());
    }

    @GetMapping("/api/tickets/similar")
    @PreAuthorize("hasAuthority('tickets:report')")
    public java.util.List<SimilarTicket> similar(@RequestParam(required = false) UUID faultTypeId,
                                                 @RequestParam(required = false) @jakarta.validation.constraints.Size(max = 1000) String text) {
        return faultTypeId != null ? tickets.similar(faultTypeId) : tickets.similarByText(text);
    }

    @PostMapping("/api/tickets/{id}/me-too")
    @PreAuthorize("hasAuthority('tickets:report')")
    public SimilarTicket meToo(@PathVariable UUID id) {
        return tickets.meToo(id);
    }

    /** Managers and artisans: other faults in the same room. */
    @GetMapping("/api/tickets/{id}/room-history")
    public java.util.List<TicketSummary> roomHistory(@PathVariable UUID id) {
        return tickets.roomHistory(id);
    }

    @GetMapping("/api/tickets/mine")
    @PreAuthorize("hasAuthority('tickets:report')")
    public PageResponse<TicketSummary> mine(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return tickets.mine(page, size);
    }

    /** Reporter, a manager of the hostel, or the booked artisan; everyone else gets 404. */
    @GetMapping("/api/tickets/{id}")
    public TicketDetail get(@PathVariable UUID id) {
        return tickets.get(id);
    }

    @GetMapping("/api/tickets/{id}/photos/{position}")
    public ResponseEntity<InputStreamResource> photo(@PathVariable UUID id, @PathVariable int position) {
        FileContent fc = tickets.photo(id, position);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(fc.meta().getContentType()))
                .contentLength(fc.meta().getSizeBytes())
                .header(HttpHeaders.CACHE_CONTROL, "private, max-age=300")
                .header("Content-Security-Policy", "default-src 'none'; img-src 'self'; sandbox")
                .body(new InputStreamResource(fc.stream()));
    }

    @PostMapping("/api/tickets/{id}/confirm")
    @PreAuthorize("hasAuthority('tickets:report')")
    public TicketDetail confirm(@PathVariable UUID id, @Valid @RequestBody ConfirmRequest req) {
        return tickets.confirm(id, req.rating(), req.comment());
    }

    @PostMapping("/api/tickets/{id}/reopen")
    @PreAuthorize("hasAuthority('tickets:report')")
    public TicketDetail reopen(@PathVariable UUID id, @Valid @RequestBody CommentRequest req) {
        return tickets.reopen(id, req.comment());
    }

    @GetMapping("/api/manage/queue")
    @PreAuthorize("hasAuthority('tickets:manage')")
    public PageResponse<TicketSummary> queue(@RequestParam(required = false) Set<TicketStatus> status,
                                             @RequestParam(required = false) UUID hostelId,
                                             @RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "50") int size) {
        return tickets.queue(status, hostelId, page, size);
    }

    @PostMapping("/api/manage/tickets/{id}/cancel")
    @PreAuthorize("hasAuthority('tickets:manage')")
    public TicketDetail cancel(@PathVariable UUID id, @Valid @RequestBody CommentRequest req) {
        return tickets.cancel(id, req.comment());
    }
}
