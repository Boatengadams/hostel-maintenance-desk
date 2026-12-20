package com.bagsgraphics.hmd.people;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.bagsgraphics.hmd.people.PeopleService.ArtisanDto;
import com.bagsgraphics.hmd.people.PeopleService.ArtisanUpdate;
import com.bagsgraphics.hmd.people.PeopleService.HostelsUpdate;
import com.bagsgraphics.hmd.people.PeopleService.ManagerDto;
import com.bagsgraphics.hmd.people.PeopleService.ResidentDto;
import com.bagsgraphics.hmd.people.PeopleService.ResidentRequest;
import com.bagsgraphics.hmd.people.PeopleService.StaffCreate;

@RestController
public class PeopleController {

    private final PeopleService people;
    private final SignupService signup;

    public PeopleController(PeopleService people, SignupService signup) {
        this.people = people;
        this.signup = signup;
    }

    /** Names: letters (any language), spaces and . ' - only. No links or line breaks can reach an email. */
    public record SignupRequest(@NotBlank @Email @Size(max = 254) String email,
                                @NotBlank @Size(max = 120)
                                @jakarta.validation.constraints.Pattern(regexp = "\\s*\\p{L}[\\p{L} .'-]*\\s*", message = "use letters, spaces and . ' - only") String fullName) {}

    public record EmailRequest(@NotBlank @Email String email) {}

    /** The password is chosen here, after the mailbox owner opened the link. */
    public record VerifyRequest(@NotBlank @Size(max = 200) String token,
                                @NotBlank @Size(max = 120)
                                @jakarta.validation.constraints.Pattern(regexp = "\\s*\\p{L}[\\p{L} .'-]*\\s*", message = "use letters, spaces and . ' - only") String fullName,
                                @NotBlank @Size(min = 10, max = 128, message = "must be 10 to 128 characters") String password) {}

    // ---------- public sign-up (D1) ----------
    @PostMapping("/api/auth/signup")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void signUp(@Valid @RequestBody SignupRequest req) {
        signup.signUp(req.email(), req.fullName());
    }

    @PostMapping("/api/auth/verify-email")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void verify(@Valid @RequestBody VerifyRequest req) {
        signup.verify(req.token(), req.fullName(), req.password());
    }

    @PostMapping("/api/auth/resend-verification")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void resend(@Valid @RequestBody EmailRequest req) {
        signup.resend(req.email());
    }

    // ---------- resident profile ----------
    /** The halls the signed-in manager looks after (for their hall's colours). Admins (all halls) get an empty list. */
    @GetMapping("/api/manage/my-hostels")
    @PreAuthorize("hasAuthority('tickets:manage')")
    public java.util.List<java.util.UUID> myHostels() {
        return people.managedHostelIdsOfCurrentUser().map(java.util.List::copyOf).orElse(java.util.List.of());
    }

    @GetMapping("/api/residents/me")
    @PreAuthorize("hasAuthority('tickets:report')")
    public ResidentDto me() {
        return people.myProfile();
    }

    @PutMapping("/api/residents/me")
    @PreAuthorize("hasAuthority('tickets:report')")
    public ResidentDto saveMe(@Valid @RequestBody ResidentRequest req) {
        return people.saveMyProfile(req);
    }

    // ---------- artisans (managers and admins) ----------
    @GetMapping("/api/admin/artisans")
    @PreAuthorize("hasAuthority('artisans:manage')")
    public List<ArtisanDto> artisans() {
        return people.listArtisans();
    }

    @PostMapping("/api/admin/artisans")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('artisans:manage')")
    public ArtisanDto createArtisan(@Valid @RequestBody StaffCreate req) {
        return people.createArtisan(req);
    }

    @PutMapping("/api/admin/artisans/{id}")
    @PreAuthorize("hasAuthority('artisans:manage')")
    public ArtisanDto updateArtisan(@PathVariable UUID id, @Valid @RequestBody ArtisanUpdate req) {
        return people.updateArtisan(id, req);
    }

    // ---------- managers (admins) ----------
    @GetMapping("/api/admin/managers")
    @PreAuthorize("hasAuthority('catalog:manage')")
    public List<ManagerDto> managers() {
        return people.listManagers();
    }

    @PostMapping("/api/admin/managers")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('catalog:manage')")
    public ManagerDto createManager(@Valid @RequestBody StaffCreate req) {
        return people.createManager(req);
    }

    @PutMapping("/api/admin/managers/{id}/hostels")
    @PreAuthorize("hasAuthority('catalog:manage')")
    public ManagerDto managerHostels(@PathVariable UUID id, @Valid @RequestBody HostelsUpdate req) {
        return people.updateManagerHostels(id, req.hostelIds());
    }
}
