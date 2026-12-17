package com.bagsgraphics.hmd.booking;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.bagsgraphics.hmd.booking.BookingService.BookRequest;
import com.bagsgraphics.hmd.booking.BookingService.BookResult;
import com.bagsgraphics.hmd.booking.BookingService.BookingDto;
import com.bagsgraphics.hmd.booking.BookingService.Job;
import com.bagsgraphics.hmd.booking.BookingService.JobRequest;
import com.bagsgraphics.hmd.booking.BookingService.Suggestion;

@RestController
public class BookingController {

    private final BookingService booking;

    public BookingController(BookingService booking) {
        this.booking = booking;
    }

    @GetMapping("/api/manage/tickets/{id}/artisan-suggestions")
    @PreAuthorize("hasAuthority('tickets:manage')")
    public List<Suggestion> suggestions(@PathVariable UUID id,
                                        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return booking.suggest(id, date);
    }

    @PostMapping("/api/manage/tickets/{id}/booking")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('tickets:manage')")
    public BookResult book(@PathVariable UUID id, @Valid @RequestBody BookRequest req) {
        return booking.book(id, req);
    }

    @GetMapping("/api/tickets/{id}/booking")
    public ResponseEntity<BookingDto> current(@PathVariable UUID id) {
        return booking.currentFor(id).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/api/jobs/day")
    @PreAuthorize("hasAuthority('jobs:work')")
    public List<Job> day(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return booking.daySheet(date == null ? LocalDate.now(BookingService.ZONE) : date);
    }

    @PostMapping("/api/jobs/{bookingId}/status")
    @PreAuthorize("hasAuthority('jobs:work')")
    public Job update(@PathVariable UUID bookingId, @Valid @RequestBody JobRequest req) {
        return booking.update(bookingId, req);
    }
}
