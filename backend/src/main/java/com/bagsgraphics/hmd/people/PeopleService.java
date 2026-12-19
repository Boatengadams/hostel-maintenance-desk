package com.bagsgraphics.hmd.people;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bagsgraphics.hmd.audit.AuditService;
import com.bagsgraphics.hmd.auth.RefreshTokenRepository;
import com.bagsgraphics.hmd.campus.CampusService;
import com.bagsgraphics.hmd.campus.CampusService.RoomDto;
import com.bagsgraphics.hmd.campus.Category;
import com.bagsgraphics.hmd.campus.Room;
import com.bagsgraphics.hmd.common.ApiException;
import com.bagsgraphics.hmd.common.CurrentUser;
import com.bagsgraphics.hmd.common.PhoneNumbers;
import com.bagsgraphics.hmd.user.RoleRepository;
import com.bagsgraphics.hmd.user.User;
import com.bagsgraphics.hmd.user.UserRepository;

/** Public interface of the people module: residents, artisans and which hostels each manager runs. */
@Service
public class PeopleService {

    private final ResidentRepository residents;
    private final ArtisanRepository artisans;
    private final UserRepository users;
    private final RoleRepository roles;
    private final CampusService campus;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenRepository refreshTokens;
    private final JdbcTemplate jdbc;
    private final AuditService audit;
    private final org.springframework.context.ApplicationEventPublisher events;

    public PeopleService(ResidentRepository residents, ArtisanRepository artisans, UserRepository users, RoleRepository roles,
                         CampusService campus, PasswordEncoder passwordEncoder, RefreshTokenRepository refreshTokens,
                         JdbcTemplate jdbc, AuditService audit, org.springframework.context.ApplicationEventPublisher events) {
        this.events = events;
        this.residents = residents;
        this.artisans = artisans;
        this.users = users;
        this.roles = roles;
        this.campus = campus;
        this.passwordEncoder = passwordEncoder;
        this.refreshTokens = refreshTokens;
        this.jdbc = jdbc;
        this.audit = audit;
    }

    // ---------- DTOs ----------
    public record ResidentRequest(@NotNull UUID roomId, @NotBlank @Size(max = 20) String phone, boolean noticeAccepted) {}

    public record ResidentDto(RoomDto room, String phone, Instant noticeAcceptedAt) {
        static ResidentDto from(Resident r) { return new ResidentDto(RoomDto.from(r.getRoom()), r.getPhone(), r.getNoticeAcceptedAt()); }
    }

    public record StaffCreate(@NotBlank @Email @Size(max = 254) String email, @NotBlank @Size(max = 120) String fullName,
                              @NotBlank @Size(min = 10, max = 128, message = "must be 10 to 128 characters") String password,
                              @Size(max = 20) String phone, Set<UUID> categoryIds, Set<UUID> hostelIds) {}

    public record ArtisanUpdate(@NotBlank @Size(max = 120) String fullName, @NotBlank @Size(max = 20) String phone,
                                @NotEmpty Set<UUID> categoryIds, boolean active) {}

    public record ArtisanDto(UUID id, String email, String fullName, String phone, boolean active, List<String> trades,
                             Set<UUID> categoryIds) {}

    public record ManagerDto(UUID id, String email, String fullName, boolean enabled, Set<UUID> hostelIds) {}

    public record HostelsUpdate(@NotNull Set<UUID> hostelIds) {}

    // ---------- residents ----------
    public Optional<Resident> resident(UUID userId) {
        return residents.findById(userId);
    }

    @Transactional(readOnly = true)
    public ResidentDto myProfile() {
        return residents.findById(CurrentUser.requireId()).map(ResidentDto::from)
                .orElseThrow(() -> ApiException.notFound("Profile"));
    }

    @Transactional
    public ResidentDto saveMyProfile(ResidentRequest req) {
        UUID me = CurrentUser.requireId();
        Room room = campus.room(req.roomId());
        if (!room.isActive() || !room.getHostel().isActive()) {
            throw ApiException.badRequest("room_inactive", "This room is not open for residents.");
        }
        String phone = PhoneNumbers.normalizeGhana(req.phone());
        Resident r = residents.findById(me).orElse(null);
        if (r == null) {
            if (!req.noticeAccepted()) {
                throw ApiException.badRequest("notice_required", "Please read and accept the privacy notice.");
            }
            r = residents.save(new Resident(me, room, phone));
            audit.record("RESIDENT_REGISTERED", "room", room.getId().toString(), room.label());
        } else {
            r.moveTo(room, phone);
            audit.record("RESIDENT_UPDATED", "room", room.getId().toString(), room.label());
        }
        return ResidentDto.from(r);
    }

    // ---------- artisans ----------
    public Optional<Artisan> artisan(UUID userId) {
        return artisans.findById(userId);
    }

    /** Row lock so bookings for one artisan happen one at a time (avoids deadlocks on the no-overlap constraint). */
    @Transactional
    public void lockArtisan(UUID userId) {
        jdbc.queryForList("select user_id from artisans where user_id = ? for update", UUID.class, userId);
    }

    @Transactional(readOnly = true)
    public List<Artisan> activeArtisansFor(UUID categoryId) {
        return artisans.findActiveSkilledIn(categoryId);
    }

    @Transactional(readOnly = true)
    public List<ArtisanDto> listArtisans() {
        Map<UUID, User> byId = users.findAllById(artisans.findAll().stream().map(Artisan::getUserId).toList())
                .stream().collect(Collectors.toMap(User::getId, u -> u));
        return artisans.findAll().stream()
                .map(a -> toDto(a, byId.get(a.getUserId())))
                .sorted(java.util.Comparator.comparing(ArtisanDto::fullName))
                .toList();
    }

    /** artisans:manage may create ARTISAN accounts only (not a general user-creation right). */
    @Transactional
    public ArtisanDto createArtisan(StaffCreate req) {
        if (req.categoryIds() == null || req.categoryIds().isEmpty()) {
            throw ApiException.badRequest("trades_required", "Choose at least one trade.");
        }
        String phone = PhoneNumbers.normalizeGhana(req.phone());
        Set<Category> trades = categories(req.categoryIds());
        User u = newStaffUser(req, "ARTISAN");
        Artisan a = artisans.save(new Artisan(u.getId(), phone, trades));
        audit.record("ARTISAN_CREATED", "user", u.getId().toString(), trades.stream().map(Category::getName).toList().toString());
        return toDto(a, u);
    }

    @Transactional
    public ArtisanDto updateArtisan(UUID id, ArtisanUpdate req) {
        Artisan a = artisans.findById(id).orElseThrow(() -> ApiException.notFound("Artisan"));
        User u = users.findById(id).orElseThrow(() -> ApiException.notFound("Artisan"));
        boolean admin = CurrentUser.hasAuthority("catalog:manage");
        if (!admin && !u.roleNames().equals(java.util.Set.of("ARTISAN"))) {
            throw ApiException.forbidden("You can only edit artisan accounts.");
        }
        if (!admin && req.active() && u.isDisabledByAdmin()) {
            throw ApiException.forbidden("An administrator disabled this artisan. Only an administrator can re-enable them.");
        }
        a.update(PhoneNumbers.normalizeGhana(req.phone()), categories(req.categoryIds()), req.active());
        u.setFullName(req.fullName());
        if (u.isEnabled() && !req.active()) {
            refreshTokens.revokeAllForUser(id, Instant.now());
            events.publishEvent(new com.bagsgraphics.hmd.user.UserService.UserDisabled(id));
        }
        u.setEnabled(req.active());
        audit.record("ARTISAN_UPDATED", "user", id.toString(), "active=" + req.active());
        return toDto(a, u);
    }

    // ---------- managers (D2) ----------
    /** Hostels this user may manage. Admins (catalog:manage) manage all, shown as an empty Optional. */
    @Transactional(readOnly = true)
    public Optional<Set<UUID>> managedHostelIdsOfCurrentUser() {
        if (CurrentUser.hasAuthority("catalog:manage")) {
            return Optional.empty();
        }
        return Optional.of(managedHostelIds(CurrentUser.requireId()));
    }

    @Transactional(readOnly = true)
    public Set<UUID> managedHostelIds(UUID userId) {
        return new HashSet<>(jdbc.queryForList("select hostel_id from hostel_managers where user_id = ?", UUID.class, userId));
    }

    /** True if the current user is an admin or manages this hostel. */
    public boolean currentUserManages(UUID hostelId) {
        return managedHostelIdsOfCurrentUser().map(ids -> ids.contains(hostelId)).orElse(true);
    }

    @Transactional(readOnly = true)
    public List<UUID> managersOf(UUID hostelId) {
        return jdbc.queryForList("select user_id from hostel_managers where hostel_id = ?", UUID.class, hostelId);
    }

    @Transactional(readOnly = true)
    public List<ManagerDto> listManagers() {
        var managerRole = roles.findByName("MANAGER").orElseThrow();
        return users.findAll().stream()
                .filter(u -> u.getRoles().contains(managerRole))
                .map(u -> new ManagerDto(u.getId(), u.getEmail(), u.getFullName(), u.isEnabled(), managedHostelIds(u.getId())))
                .sorted(java.util.Comparator.comparing(ManagerDto::fullName))
                .toList();
    }

    @Transactional
    public ManagerDto createManager(StaffCreate req) {
        User u = newStaffUser(req, "MANAGER");
        setHostels(u.getId(), req.hostelIds() == null ? Set.of() : req.hostelIds());
        audit.record("MANAGER_CREATED", "user", u.getId().toString(), "hostels=" + req.hostelIds());
        return new ManagerDto(u.getId(), u.getEmail(), u.getFullName(), true, managedHostelIds(u.getId()));
    }

    @Transactional
    public ManagerDto updateManagerHostels(UUID userId, Set<UUID> hostelIds) {
        User u = users.findById(userId).orElseThrow(() -> ApiException.notFound("Manager"));
        if (u.getRoles().stream().noneMatch(r -> r.getName().equals("MANAGER"))) {
            throw ApiException.badRequest("not_a_manager", "This user is not a hostel manager.");
        }
        setHostels(userId, hostelIds);
        audit.record("MANAGER_HOSTELS_UPDATED", "user", userId.toString(), "hostels=" + hostelIds);
        return new ManagerDto(u.getId(), u.getEmail(), u.getFullName(), u.isEnabled(), managedHostelIds(userId));
    }

    private void setHostels(UUID userId, Set<UUID> hostelIds) {
        var known = campus.hostels(true).stream().map(CampusService.HostelDto::id).collect(Collectors.toSet());
        if (!known.containsAll(hostelIds)) {
            throw ApiException.badRequest("unknown_hostel", "One or more hostels do not exist.");
        }
        jdbc.update("delete from hostel_managers where user_id = ?", userId);
        for (UUID h : hostelIds) {
            jdbc.update("insert into hostel_managers (user_id, hostel_id) values (?, ?)", userId, h);
        }
    }

    private User newStaffUser(StaffCreate req, String roleName) {
        String email = User.normalizeEmail(req.email());
        if (users.existsByEmail(email)) {
            throw ApiException.conflict("email_taken", "A user with this email already exists.");
        }
        User u = new User(email, req.fullName(), passwordEncoder.encode(req.password()));
        u.setRoles(Set.of(roles.findByName(roleName).orElseThrow()));
        return users.saveAndFlush(u); // flushed: plain-SQL inserts (hostel_managers) reference it next

    }

    private Set<Category> categories(Set<UUID> ids) {
        Set<Category> out = new HashSet<>();
        for (UUID id : ids) {
            Category c = campus.category(id);
            if (!c.isActive()) {
                throw ApiException.badRequest("category_inactive", "The trade " + c.getName() + " is not active.");
            }
            out.add(c);
        }
        return out;
    }

    private static ArtisanDto toDto(Artisan a, User u) {
        return new ArtisanDto(a.getUserId(), u == null ? null : u.getEmail(), u == null ? null : u.getFullName(), a.getPhone(),
                a.isActive(), a.getCategories().stream().map(Category::getName).sorted().toList(),
                a.getCategories().stream().map(Category::getId).collect(Collectors.toSet()));
    }
}
