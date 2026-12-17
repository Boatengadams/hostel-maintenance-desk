package com.bagsgraphics.hmd.triage;

import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.bagsgraphics.hmd.triage.TriageService.ConfirmRequest;
import com.bagsgraphics.hmd.triage.TriageService.TriageDto;

@RestController
public class TriageController {

    private final TriageService triage;

    public TriageController(TriageService triage) {
        this.triage = triage;
    }

    /** 204 while the suggestion is still being made. */
    @GetMapping("/api/tickets/{id}/triage")
    public ResponseEntity<TriageDto> get(@PathVariable UUID id) {
        return triage.forTicket(id).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PutMapping("/api/manage/tickets/{id}/triage")
    @PreAuthorize("hasAuthority('tickets:manage')")
    public TriageDto confirm(@PathVariable UUID id, @Valid @RequestBody ConfirmRequest req) {
        return triage.confirm(id, req);
    }
}
