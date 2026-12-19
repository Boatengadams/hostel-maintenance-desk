package com.bagsgraphics.hmd.campus;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bagsgraphics.hmd.audit.AuditService;
import com.bagsgraphics.hmd.common.ApiException;

/** Public interface of the campus module: places, trades and overdue times. */
@Service
public class CampusService {

    private final HostelRepository hostels;
    private final RoomRepository rooms;
    private final CategoryRepository categories;
    private final PrioritySlaRepository slas;
    private final AuditService audit;

    public CampusService(HostelRepository hostels, RoomRepository rooms, CategoryRepository categories,
                         PrioritySlaRepository slas, AuditService audit) {
        this.hostels = hostels;
        this.rooms = rooms;
        this.categories = categories;
        this.slas = slas;
        this.audit = audit;
    }

    // ---------- DTOs ----------
    public record HostelDto(UUID id, String name, String area, boolean active, String colorPrimary, String colorSecondary) {
        static HostelDto from(Hostel h) {
            return new HostelDto(h.getId(), h.getName(), h.getArea(), h.isActive(), h.getColorPrimary(), h.getColorSecondary());
        }
    }

    public record RoomDto(UUID id, UUID hostelId, String hostelName, String block, String roomNo, int capacity, boolean active) {
        public static RoomDto from(Room r) {
            return new RoomDto(r.getId(), r.getHostel().getId(), r.getHostel().getName(), r.getBlock(), r.getRoomNo(),
                    r.getCapacity(), r.isActive());
        }
    }

    public record CategoryDto(UUID id, String name, List<String> keywords, boolean active, int sortOrder) {
        public static CategoryDto from(Category c) {
            return new CategoryDto(c.getId(), c.getName(), c.keywordList(), c.isActive(), c.getSortOrder());
        }
    }

    public record SlaDto(Priority priority, int hours, List<String> keywords) {
        static SlaDto from(PrioritySla s) { return new SlaDto(s.getPriority(), s.getHours(), s.keywordList()); }
    }

    public record HostelRequest(@NotBlank @Size(max = 80) String name, @Size(max = 120) String area, boolean active,
                                @Pattern(regexp = "#[0-9a-fA-F]{6}", message = "use a colour like #f5c400") String colorPrimary,
                                @Pattern(regexp = "#[0-9a-fA-F]{6}", message = "use a colour like #111111") String colorSecondary) {}

    public record RoomRequest(@NotBlank @Size(max = 20) @Pattern(regexp = "[A-Za-z0-9-]+") String block,
                              @NotBlank @Size(max = 20) @Pattern(regexp = "[A-Za-z0-9-]+") String roomNo,
                              @Min(1) @Max(20) int capacity) {}

    /** Adds rooms block+from … block+to, e.g. block "A", 1–12 → A01 … A12. */
    public record RoomRangeRequest(@NotBlank @Size(max = 20) @Pattern(regexp = "[A-Za-z0-9-]+") String block,
                                   @Min(1) @Max(999) int from, @Min(1) @Max(999) int to, @Min(1) @Max(20) int capacity) {}

    public record RoomUpdate(@Min(1) @Max(20) int capacity, boolean active) {}

    public record CategoryRequest(@NotBlank @Size(max = 60) String name, @NotNull @Size(max = 200) List<@Size(max = 40) String> keywords,
                                  boolean active, @Min(0) @Max(10000) int sortOrder) {}

    public record SlaRequest(@Min(1) @Max(24 * 60) int hours, @NotNull @Size(max = 200) List<@Size(max = 40) String> keywords) {}

    // ---------- reads used by other modules ----------
    @Transactional(readOnly = true)
    public List<HostelDto> hostels(boolean includeInactive) {
        return hostels.findAllByOrderByNameAsc().stream().filter(h -> includeInactive || h.isActive()).map(HostelDto::from).toList();
    }

    @Transactional(readOnly = true)
    public List<RoomDto> roomsOf(UUID hostelId, boolean includeInactive) {
        hostel(hostelId);
        return rooms.findByHostelIdOrderByBlockAscRoomNoAsc(hostelId).stream()
                .filter(r -> includeInactive || r.isActive()).map(RoomDto::from).toList();
    }

    public Room room(UUID id) {
        return rooms.findById(id).orElseThrow(() -> ApiException.notFound("Room"));
    }

    public Category category(UUID id) {
        return categories.findById(id).orElseThrow(() -> ApiException.notFound("Category"));
    }

    @Transactional(readOnly = true)
    public List<CategoryDto> categories(boolean includeInactive) {
        var list = includeInactive ? categories.findAllByOrderBySortOrderAscNameAsc() : categories.findByActiveTrueOrderBySortOrderAscNameAsc();
        return list.stream().map(CategoryDto::from).toList();
    }

    /** Active categories with their keywords, in sort order; the last one is the fallback default ("General"). */
    @Transactional(readOnly = true)
    public Map<UUID, List<String>> categoryKeywords() {
        Map<UUID, List<String>> out = new LinkedHashMap<>();
        categories.findByActiveTrueOrderBySortOrderAscNameAsc().forEach(c -> out.put(c.getId(), c.keywordList()));
        return out;
    }

    @Transactional(readOnly = true)
    public Duration overdueAfter(Priority priority) {
        return Duration.ofHours(slas.findById(priority).map(PrioritySla::getHours).orElse(72));
    }

    /** Priority → keywords, most urgent first; LOW (no keywords) is the default. */
    @Transactional(readOnly = true)
    public Map<Priority, List<String>> priorityKeywords() {
        Map<Priority, List<String>> out = new LinkedHashMap<>();
        for (Priority p : Priority.values()) {
            out.put(p, slas.findById(p).map(PrioritySla::keywordList).orElse(List.of()));
        }
        return out;
    }

    @Transactional(readOnly = true)
    public List<SlaDto> slas() {
        List<SlaDto> out = new ArrayList<>();
        for (Priority p : Priority.values()) {
            slas.findById(p).ifPresent(s -> out.add(SlaDto.from(s)));
        }
        return out;
    }

    // ---------- admin (catalog:manage) ----------
    @Transactional
    public HostelDto createHostel(HostelRequest req) {
        if (hostels.existsByNameIgnoreCase(req.name().strip())) {
            throw ApiException.conflict("hostel_exists", "A hostel with this name already exists.");
        }
        Hostel h = new Hostel(req.name(), req.area());
        h.setColours(req.colorPrimary(), req.colorSecondary());
        h = hostels.save(h);
        audit.record("HOSTEL_CREATED", "hostel", h.getId().toString(), h.getName());
        return HostelDto.from(h);
    }

    @Transactional
    public HostelDto updateHostel(UUID id, HostelRequest req) {
        Hostel h = hostel(id);
        if (!h.getName().equalsIgnoreCase(req.name().strip()) && hostels.existsByNameIgnoreCase(req.name().strip())) {
            throw ApiException.conflict("hostel_exists", "A hostel with this name already exists.");
        }
        h.update(req.name(), req.area(), req.active());
        h.setColours(req.colorPrimary(), req.colorSecondary());
        audit.record("HOSTEL_UPDATED", "hostel", id.toString(), "active=" + req.active());
        return HostelDto.from(h);
    }

    @Transactional
    public RoomDto addRoom(UUID hostelId, RoomRequest req) {
        Hostel h = hostel(hostelId);
        Room r = new Room(h, req.block(), req.roomNo(), req.capacity());
        if (rooms.existsByHostelIdAndBlockAndRoomNo(hostelId, r.getBlock(), r.getRoomNo())) {
            throw ApiException.conflict("room_exists", "This room already exists in this hostel.");
        }
        rooms.save(r);
        audit.record("ROOM_CREATED", "room", r.getId().toString(), r.label());
        return RoomDto.from(r);
    }

    /** Adds a numbered range of rooms in one block, skipping any that already exist. Returns how many were added. */
    @Transactional
    public int addRoomRange(UUID hostelId, RoomRangeRequest req) {
        if (req.to() < req.from() || req.to() - req.from() > 200) {
            throw ApiException.badRequest("bad_range", "Use a range of at most 200 rooms, with 'to' not below 'from'.");
        }
        Hostel h = hostel(hostelId);
        String block = req.block().strip().toUpperCase(java.util.Locale.ROOT);
        int added = 0;
        for (int n = req.from(); n <= req.to(); n++) {
            String no = block + String.format("%02d", n);
            if (!rooms.existsByHostelIdAndBlockAndRoomNo(hostelId, block, no)) {
                rooms.save(new Room(h, block, no, req.capacity()));
                added++;
            }
        }
        audit.record("ROOMS_CREATED", "hostel", hostelId.toString(), added + " rooms in block " + block);
        return added;
    }

    @Transactional
    public RoomDto updateRoom(UUID id, RoomUpdate req) {
        Room r = room(id);
        r.update(req.capacity(), req.active());
        audit.record("ROOM_UPDATED", "room", id.toString(), "active=" + req.active());
        return RoomDto.from(r);
    }

    @Transactional
    public CategoryDto createCategory(CategoryRequest req) {
        if (categories.existsByNameIgnoreCase(req.name().strip())) {
            throw ApiException.conflict("category_exists", "A category with this name already exists.");
        }
        Category c = categories.save(new Category(req.name(), req.keywords(), req.sortOrder()));
        audit.record("CATEGORY_CREATED", "category", c.getId().toString(), c.getName());
        return CategoryDto.from(c);
    }

    @Transactional
    public CategoryDto updateCategory(UUID id, CategoryRequest req) {
        Category c = category(id);
        if (!c.getName().equalsIgnoreCase(req.name().strip()) && categories.existsByNameIgnoreCase(req.name().strip())) {
            throw ApiException.conflict("category_exists", "A category with this name already exists.");
        }
        c.update(req.name(), req.keywords(), req.active(), req.sortOrder());
        audit.record("CATEGORY_UPDATED", "category", id.toString(), "active=" + req.active());
        return CategoryDto.from(c);
    }

    /** Changes apply to tickets whose priority is confirmed after the change; existing due times stay. */
    @Transactional
    public SlaDto updateSla(Priority priority, SlaRequest req) {
        PrioritySla s = slas.findById(priority).orElseThrow(() -> ApiException.notFound("Priority"));
        s.update(req.hours(), req.keywords());
        audit.record("SLA_UPDATED", "priority", priority.name(), req.hours() + "h");
        return SlaDto.from(s);
    }

    private Hostel hostel(UUID id) {
        return hostels.findById(id).orElseThrow(() -> ApiException.notFound("Hostel"));
    }
}
