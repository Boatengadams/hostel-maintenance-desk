package com.bagsgraphics.hmd.people;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import java.util.regex.Pattern;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;

import com.bagsgraphics.hmd.IntegrationTest;
import com.bagsgraphics.hmd.common.ApiException;
import com.bagsgraphics.hmd.common.PhoneNumbers;
import com.bagsgraphics.hmd.user.User;

class PeopleTest extends IntegrationTest {

    private String signUp(String email) throws Exception {
        mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"fullName\":\"Ama Student\"}".formatted(email)))
                .andExpect(status().isAccepted());
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(emailSender, timeout(5000)).send(eq(email.toLowerCase()), eq("Confirm your email"), body.capture());
        var m = Pattern.compile("token=([A-Za-z0-9_-]+)").matcher(body.getValue());
        assertThat(m.find()).isTrue();
        return m.group(1);
    }

    private static String verifyBody(String token) {
        return "{\"token\":\"" + token + "\",\"fullName\":\"Ama Owner\",\"password\":\"" + PASSWORD + "\"}";
    }

    @Test
    void studentSignsUpWithKnustEmailVerifiesAndSignsIn() throws Exception {
        String email = "s" + UUID.randomUUID().toString().substring(0, 8) + "@st.knust.edu.gh";
        String token = signUp(email);

        // No usable password exists until the link is opened.
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD)))
                .andExpect(status().isUnauthorized());
        // The password must meet the rules when it is chosen.
        mvc.perform(post("/api/auth/verify-email").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + token + "\",\"fullName\":\"Ama Owner\",\"password\":\"short\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.password").exists());

        mvc.perform(post("/api/auth/verify-email").contentType(MediaType.APPLICATION_JSON).content(verifyBody(token)))
                .andExpect(status().isNoContent());
        mvc.perform(post("/api/auth/verify-email").contentType(MediaType.APPLICATION_JSON).content(verifyBody(token)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("invalid_link"));

        String t = token(email, PASSWORD);
        mvc.perform(get("/api/auth/me").header("Authorization", bearer(t))).andExpect(jsonPath("$.roles[0]").value("RESIDENT"))
                .andExpect(jsonPath("$.permissions[0]").value("tickets:report"));
    }

    @Test
    void otherDomainsAreRefusedAndExistingAccountsAreNotRevealed() throws Exception {
        mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"x@gmail.com\",\"fullName\":\"X\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("email_domain_not_allowed"));

        // Signing up again with a verified address answers the same, and emails "you already have an account".
        String email = "s" + UUID.randomUUID().toString().substring(0, 8) + "@st.knust.edu.gh";
        String token = signUp(email);
        mvc.perform(post("/api/auth/verify-email").contentType(MediaType.APPLICATION_JSON).content(verifyBody(token)));
        mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"fullName\":\"Someone\"}".formatted(email)))
                .andExpect(status().isAccepted());
        verify(emailSender, timeout(5000)).send(eq(email), eq("You already have an account"), anyString());
        login(email, PASSWORD); // password unchanged
    }

    @Test
    void resendGivesANewLinkAndExpiresTheOld() throws Exception {
        String email = "s" + UUID.randomUUID().toString().substring(0, 8) + "@st.knust.edu.gh";
        String first = signUp(email);
        clearInvocations(emailSender);
        mvc.perform(post("/api/auth/resend-verification").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"" + email + "\"}"))
                .andExpect(status().isAccepted());
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(emailSender, timeout(5000)).send(eq(email), eq("Confirm your email"), body.capture());
        var m = Pattern.compile("token=([A-Za-z0-9_-]+)").matcher(body.getValue());
        assertThat(m.find()).isTrue();
        mvc.perform(post("/api/auth/verify-email").contentType(MediaType.APPLICATION_JSON).content(verifyBody(first)))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/auth/verify-email").contentType(MediaType.APPLICATION_JSON).content(verifyBody(m.group(1))))
                .andExpect(status().isNoContent());
        // Unknown email: same answer.
        mvc.perform(post("/api/auth/resend-verification").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"nobody@st.knust.edu.gh\"}"))
                .andExpect(status().isAccepted());
    }

    @Test
    void residentProfileNeedsNoticeAndValidPhoneAndCanMoveRooms() throws Exception {
        User u = tx.execute(s -> {
            var r = roles.findByName("RESIDENT").orElseThrow();
            User x = new User("res-" + UUID.randomUUID() + "@st.knust.edu.gh", "New Resident", passwordEncoder.encode(PASSWORD));
            x.setRoles(java.util.Set.of(r));
            return users.save(x);
        });
        String t = token(u.getEmail(), PASSWORD);
        mvc.perform(get("/api/residents/me").header("Authorization", bearer(t))).andExpect(status().isNotFound());
        String body = "{\"roomId\":\"%s\",\"phone\":\"%s\",\"noticeAccepted\":%s}";
        mvc.perform(put("/api/residents/me").header("Authorization", bearer(t)).contentType(MediaType.APPLICATION_JSON)
                .content(body.formatted(roomId(HALL_A, "B03"), "024 123 4567", false)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("notice_required"));
        mvc.perform(put("/api/residents/me").header("Authorization", bearer(t)).contentType(MediaType.APPLICATION_JSON)
                .content(body.formatted(roomId(HALL_A, "B03"), "12345", true)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("bad_phone"));
        mvc.perform(put("/api/residents/me").header("Authorization", bearer(t)).contentType(MediaType.APPLICATION_JSON)
                .content(body.formatted(roomId(HALL_A, "B03"), "024 123 4567", true)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.phone").value("+233241234567"))
                .andExpect(jsonPath("$.room.roomNo").value("B03"));
        mvc.perform(put("/api/residents/me").header("Authorization", bearer(t)).contentType(MediaType.APPLICATION_JSON)
                .content(body.formatted(roomId(HALL_B, "C10"), "+233 50 111 2222", false)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.room.hostelName").value("Queen Elizabeth II Hall"));
        // Staff can't use the resident endpoints.
        mvc.perform(get("/api/residents/me").header("Authorization", bearer(token(newArtisan("Plumbing").getEmail(), PASSWORD))))
                .andExpect(status().isForbidden());
    }

    @Test
    void managersAddArtisansButNotOtherStaff() throws Exception {
        String m = token(newManager(HALL_A).getEmail(), PASSWORD);
        String email = "art-" + UUID.randomUUID() + "@example.test";
        String body = """
                {"email":"%s","fullName":"Kojo Plumber","password":"%s","phone":"0201234567","categoryIds":["%s"]}
                """.formatted(email, PASSWORD, categoryId("Plumbing"));
        String id = JsonPath.read(mvc.perform(post("/api/admin/artisans").header("Authorization", bearer(m))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.trades[0]").value("Plumbing"))
                .andReturn().getResponse().getContentAsString(), "$.id");
        String at = token(email, PASSWORD);
        mvc.perform(get("/api/auth/me").header("Authorization", bearer(at))).andExpect(jsonPath("$.permissions[0]").value("jobs:work"));

        mvc.perform(post("/api/admin/artisans").header("Authorization", bearer(m)).contentType(MediaType.APPLICATION_JSON)
                .content(body)).andExpect(status().isConflict());
        mvc.perform(post("/api/admin/artisans").header("Authorization", bearer(m)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"z-%s@example.test\",\"fullName\":\"Z\",\"password\":\"%s\",\"phone\":\"0201234567\",\"categoryIds\":[]}"
                        .formatted(UUID.randomUUID(), PASSWORD)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("trades_required"));

        // Deactivating an artisan blocks their sign-in.
        mvc.perform(put("/api/admin/artisans/" + id).header("Authorization", bearer(m)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"fullName\":\"Kojo Plumber\",\"phone\":\"0201234567\",\"categoryIds\":[\"%s\",\"%s\"],\"active\":false}"
                        .formatted(categoryId("Plumbing"), categoryId("Masonry"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.trades.length()").value(2));
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD))).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/artisans").header("Authorization", bearer(m))).andExpect(status().isOk());

        // Managers can't create managers or edit the catalogue.
        mvc.perform(post("/api/admin/managers").header("Authorization", bearer(m)).contentType(MediaType.APPLICATION_JSON)
                .content(body)).andExpect(status().isForbidden());
        // Residents can't add artisans.
        mvc.perform(get("/api/admin/artisans").header("Authorization", bearer(token(newResident(HALL_A, "A02").getEmail(), PASSWORD))))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCreatesManagersAndSetsTheirHostels() throws Exception {
        String a = adminToken();
        String email = "mgr-" + UUID.randomUUID() + "@example.test";
        String id = JsonPath.read(mvc.perform(post("/api/admin/managers").header("Authorization", bearer(a))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"fullName\":\"Efua Manager\",\"password\":\"%s\",\"hostelIds\":[\"%s\"]}"
                                .formatted(email, PASSWORD, HALL_A)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.hostelIds.length()").value(1))
                .andReturn().getResponse().getContentAsString(), "$.id");
        mvc.perform(put("/api/admin/managers/" + id + "/hostels").header("Authorization", bearer(a)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"hostelIds\":[\"%s\",\"%s\"]}".formatted(HALL_A, HALL_B))).andExpect(jsonPath("$.hostelIds.length()").value(2));
        mvc.perform(put("/api/admin/managers/" + id + "/hostels").header("Authorization", bearer(a)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"hostelIds\":[\"%s\"]}".formatted(UUID.randomUUID()))).andExpect(jsonPath("$.code").value("unknown_hostel"));
        mvc.perform(get("/api/admin/managers").header("Authorization", bearer(a))).andExpect(jsonPath("$[?(@.email=='" + email + "')]").exists());
        // A resident isn't a manager.
        mvc.perform(put("/api/admin/managers/" + newResident(HALL_A, "A03").getId() + "/hostels").header("Authorization", bearer(a))
                .contentType(MediaType.APPLICATION_JSON).content("{\"hostelIds\":[]}")).andExpect(jsonPath("$.code").value("not_a_manager"));
    }

    @Test
    void ghanaPhoneNumbers() {
        assertThat(PhoneNumbers.normalizeGhana("024-123-4567")).isEqualTo("+233241234567");
        assertThat(PhoneNumbers.normalizeGhana("233241234567")).isEqualTo("+233241234567");
        assertThat(PhoneNumbers.normalizeGhana("00233 24 123 4567")).isEqualTo("+233241234567");
        assertThat(PhoneNumbers.normalizeGhana("241234567")).isEqualTo("+233241234567");
        assertThatThrownBy(() -> PhoneNumbers.normalizeGhana("0912345678")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> PhoneNumbers.normalizeGhana(null)).isInstanceOf(ApiException.class);
    }

    @Test
    void onlyTheMailboxOwnerEverChoosesThePassword() throws Exception {
        String email = "s" + UUID.randomUUID().toString().substring(0, 8) + "@st.knust.edu.gh";
        // An attacker signing up first or again can't set a password: sign-up takes none.
        mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"fullName\":\"Attacker\",\"password\":\"Attacker-Pass-1\"}".formatted(email)))
                .andExpect(status().isAccepted());
        // Emails go out in the background: wait for the attacker's one before forgetting it, or it can land later
        // and be counted as the owner's.
        verify(emailSender, timeout(5000)).send(eq(email), eq("Confirm your email"), org.mockito.ArgumentMatchers.anyString());
        clearInvocations(emailSender);
        String token = signUp(email);
        mvc.perform(post("/api/auth/verify-email").contentType(MediaType.APPLICATION_JSON).content(verifyBody(token)))
                .andExpect(status().isNoContent());
        String t = token(email, PASSWORD);
        mvc.perform(get("/api/auth/me").header("Authorization", bearer(t))).andExpect(jsonPath("$.fullName").value("Ama Owner"));
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"Attacker-Pass-1\"}".formatted(email))).andExpect(status().isUnauthorized());
    }

    @Test
    void namesCannotCarryLinksAndEmailsDoNotEchoThem() throws Exception {
        mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"x%s@st.knust.edu.gh\",\"fullName\":\"Win a prize at https://evil.example\"}"
                        .formatted(UUID.randomUUID().toString().substring(0, 6))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.fullName").exists());
        mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"x%s@st.knust.edu.gh\",\"fullName\":\"Ama\\nClick here\"}"
                        .formatted(UUID.randomUUID().toString().substring(0, 6))))
                .andExpect(status().isBadRequest());
        String email = "s" + UUID.randomUUID().toString().substring(0, 8) + "@st.knust.edu.gh";
        mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"fullName\":\"Kwabena O'Neil-Asare\"}".formatted(email)))
                .andExpect(status().isAccepted());
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(emailSender, timeout(5000)).send(eq(email), eq("Confirm your email"), body.capture());
        assertThat(body.getValue()).doesNotContain("Kwabena");
    }

    @Test
    void adminDisablingAnUnverifiedAccountKillsItsLink() throws Exception {
        String email = "s" + UUID.randomUUID().toString().substring(0, 8) + "@st.knust.edu.gh";
        String token = signUp(email);
        User u = users.findByEmail(email).orElseThrow();
        mvc.perform(put("/api/admin/users/" + u.getId()).header("Authorization", bearer(adminToken())).contentType(MediaType.APPLICATION_JSON)
                .content("{\"fullName\":\"Ama Student\",\"enabled\":false,\"roleIds\":[\"%s\"]}"
                        .formatted(roles.findByName("RESIDENT").orElseThrow().getId())))
                .andExpect(status().isOk());
        mvc.perform(post("/api/auth/verify-email").contentType(MediaType.APPLICATION_JSON).content(verifyBody(token)))
                .andExpect(status().isBadRequest());
        // Asking for a new link or signing up again doesn't revive it.
        clearInvocations(emailSender);
        mvc.perform(post("/api/auth/resend-verification").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"" + email + "\"}"))
                .andExpect(status().isAccepted());
        mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"fullName\":\"Ama Student\"}".formatted(email))).andExpect(status().isAccepted());
        org.mockito.Mockito.verify(emailSender, org.mockito.Mockito.after(1500).never()).send(eq(email), anyString(), anyString());
    }

    @Test
    void managersCantReEnableAnArtisanAnAdminDisabled() throws Exception {
        User art = newArtisan("Plumbing");
        String body = "{\"fullName\":\"Yaw\",\"phone\":\"0201234567\",\"categoryIds\":[\"%s\"],\"active\":%s}";
        // Admin disables the account (users endpoint sets disabled_by_admin).
        mvc.perform(put("/api/admin/users/" + art.getId()).header("Authorization", bearer(adminToken())).contentType(MediaType.APPLICATION_JSON)
                .content("{\"fullName\":\"Yaw\",\"enabled\":false,\"roleIds\":[\"%s\"]}".formatted(roles.findByName("ARTISAN").orElseThrow().getId())))
                .andExpect(status().isOk());
        String m = token(newManager(HALL_A).getEmail(), PASSWORD);
        mvc.perform(put("/api/admin/artisans/" + art.getId()).header("Authorization", bearer(m)).contentType(MediaType.APPLICATION_JSON)
                .content(body.formatted(categoryId("Plumbing"), true))).andExpect(status().isForbidden());
        // An admin can.
        mvc.perform(put("/api/admin/artisans/" + art.getId()).header("Authorization", bearer(adminToken())).contentType(MediaType.APPLICATION_JSON)
                .content(body.formatted(categoryId("Plumbing"), true))).andExpect(status().isOk());
    }

    @Test
    void managersSeeTheirOwnHallsOnly() throws Exception {
        String m = token(newManager(HALL_A).getEmail(), PASSWORD);
        mvc.perform(get("/api/manage/my-hostels").header("Authorization", bearer(m)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0]").value(HALL_A.toString()));
        mvc.perform(get("/api/manage/my-hostels").header("Authorization", bearer(adminToken()))).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/manage/my-hostels").header("Authorization", bearer(token(newResident(HALL_A, "C08").getEmail(), PASSWORD))))
                .andExpect(status().isForbidden());
    }
}
