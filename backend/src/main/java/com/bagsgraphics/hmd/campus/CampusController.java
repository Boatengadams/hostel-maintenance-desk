package com.bagsgraphics.hmd.campus;

import java.util.List;
import java.util.Map;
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

import com.bagsgraphics.hmd.campus.CampusService.CategoryDto;
import com.bagsgraphics.hmd.campus.CampusService.CategoryRequest;
import com.bagsgraphics.hmd.campus.CampusService.HostelDto;
import com.bagsgraphics.hmd.campus.CampusService.HostelRequest;
import com.bagsgraphics.hmd.campus.CampusService.RoomDto;
import com.bagsgraphics.hmd.campus.CampusService.RoomRangeRequest;
import com.bagsgraphics.hmd.campus.CampusService.RoomRequest;
import com.bagsgraphics.hmd.campus.CampusService.RoomUpdate;
import com.bagsgraphics.hmd.campus.CampusService.SlaDto;
import com.bagsgraphics.hmd.campus.CampusService.SlaRequest;

@RestController
public class CampusController {

    private final CampusService campus;

    public CampusController(CampusService campus) {
        this.campus = campus;
    }

    // Any signed-in user (students pick their room; managers filter by hostel).
    @GetMapping("/api/hostels")
    public List<HostelDto> hostels() {
        return campus.hostels(false);
    }

    @GetMapping("/api/hostels/{id}/rooms")
    public List<RoomDto> rooms(@PathVariable UUID id) {
        return campus.roomsOf(id, false);
    }

    @GetMapping("/api/categories")
    public List<CategoryDto> categories() {
        return campus.categories(false);
    }

    // Admin
    @GetMapping("/api/admin/hostels")
    @PreAuthorize("hasAuthority('catalog:manage')")
    public List<HostelDto> allHostels() {
        return campus.hostels(true);
    }

    @PostMapping("/api/admin/hostels")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('catalog:manage')")
    public HostelDto createHostel(@Valid @RequestBody HostelRequest req) {
        return campus.createHostel(req);
    }

    @PutMapping("/api/admin/hostels/{id}")
    @PreAuthorize("hasAuthority('catalog:manage')")
    public HostelDto updateHostel(@PathVariable UUID id, @Valid @RequestBody HostelRequest req) {
        return campus.updateHostel(id, req);
    }

    @GetMapping("/api/admin/hostels/{id}/rooms")
    @PreAuthorize("hasAuthority('catalog:manage')")
    public List<RoomDto> allRooms(@PathVariable UUID id) {
        return campus.roomsOf(id, true);
    }

    @PostMapping("/api/admin/hostels/{id}/rooms")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('catalog:manage')")
    public RoomDto addRoom(@PathVariable UUID id, @Valid @RequestBody RoomRequest req) {
        return campus.addRoom(id, req);
    }

    @PostMapping("/api/admin/hostels/{id}/rooms/range")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('catalog:manage')")
    public Map<String, Integer> addRooms(@PathVariable UUID id, @Valid @RequestBody RoomRangeRequest req) {
        return Map.of("added", campus.addRoomRange(id, req));
    }

    @PutMapping("/api/admin/rooms/{id}")
    @PreAuthorize("hasAuthority('catalog:manage')")
    public RoomDto updateRoom(@PathVariable UUID id, @Valid @RequestBody RoomUpdate req) {
        return campus.updateRoom(id, req);
    }

    @GetMapping("/api/admin/categories")
    @PreAuthorize("hasAuthority('catalog:manage')")
    public List<CategoryDto> allCategories(@RequestParam(defaultValue = "true") boolean includeInactive) {
        return campus.categories(includeInactive);
    }

    @PostMapping("/api/admin/categories")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('catalog:manage')")
    public CategoryDto createCategory(@Valid @RequestBody CategoryRequest req) {
        return campus.createCategory(req);
    }

    @PutMapping("/api/admin/categories/{id}")
    @PreAuthorize("hasAuthority('catalog:manage')")
    public CategoryDto updateCategory(@PathVariable UUID id, @Valid @RequestBody CategoryRequest req) {
        return campus.updateCategory(id, req);
    }

    @GetMapping("/api/admin/sla")
    @PreAuthorize("hasAuthority('catalog:manage')")
    public List<SlaDto> slas() {
        return campus.slas();
    }

    @PutMapping("/api/admin/sla/{priority}")
    @PreAuthorize("hasAuthority('catalog:manage')")
    public SlaDto updateSla(@PathVariable Priority priority, @Valid @RequestBody SlaRequest req) {
        return campus.updateSla(priority, req);
    }
}
