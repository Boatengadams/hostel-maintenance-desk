package com.bagsgraphics.hmd.fault;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.bagsgraphics.hmd.fault.FaultService.FaultDto;
import com.bagsgraphics.hmd.fault.FaultService.FaultRequest;
import com.bagsgraphics.hmd.fault.FaultService.SuggestRequest;
import com.bagsgraphics.hmd.fault.FaultService.Suggestions;

@RestController
public class FaultController {

    private final FaultService faults;

    public FaultController(FaultService faults) {
        this.faults = faults;
    }

    /** Any signed-in user. With hostelId, each fault carries its recent count in that hall (no personal data). */
    @GetMapping("/api/faults")
    public List<FaultDto> list(@RequestParam(required = false) UUID hostelId) {
        return faults.list(hostelId, false);
    }

    @PostMapping("/api/faults/suggest")
    @PreAuthorize("hasAuthority('tickets:report')")
    public Suggestions suggest(@Valid @RequestBody SuggestRequest req) {
        return faults.suggest(req.text());
    }


    @GetMapping("/api/admin/faults")
    @PreAuthorize("hasAuthority('catalog:manage')")
    public List<FaultDto> all() {
        return faults.list(null, true);
    }

    @PostMapping("/api/admin/faults")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('catalog:manage')")
    public FaultDto create(@Valid @RequestBody FaultRequest req) {
        return faults.create(req);
    }

    @PutMapping("/api/admin/faults/{id}")
    @PreAuthorize("hasAuthority('catalog:manage')")
    public FaultDto update(@PathVariable UUID id, @Valid @RequestBody FaultRequest req) {
        return faults.update(id, req);
    }


}
