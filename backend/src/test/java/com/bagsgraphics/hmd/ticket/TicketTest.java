package com.bagsgraphics.hmd.ticket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;

import com.bagsgraphics.hmd.IntegrationTest;
import com.bagsgraphics.hmd.campus.Priority;
import com.bagsgraphics.hmd.user.User;

class TicketTest extends IntegrationTest {

    static final byte[] PNG = Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==");

    @Autowired TicketService tickets;

    private String upload(String token) throws Exception {
        return JsonPath.read(mvc.perform(multipart("/api/files").file(new MockMultipartFile("file", "socket.png", "image/png", PNG))
                .header("Authorization", bearer(token))).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
    }

    static String window(int hoursFromNow) {
        return "{\"start\":\"" + Instant.now().plus(hoursFromNow, ChronoUnit.HOURS).truncatedTo(ChronoUnit.HOURS) + "\"}";
    }

    String report(String token, String description, String photosJson) throws Exception {
        String body = "{\"description\":\"%s\",\"spot\":\"Socket beside the bed\",\"photoFileIds\":%s,\"preferredWindows\":[%s,%s]}"
                .formatted(description, photosJson, window(20), window(44));
        return JsonPath.read(mvc.perform(post("/api/tickets").header("Authorization", bearer(token))
                .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
    }

    private void awaitTriage(String ticketId) throws InterruptedException {
        for (int i = 0; i < 50 && jdbc.queryForObject("select count(*) from triage where ticket_id = ?::uuid", Integer.class, ticketId) == 0; i++) {
            Thread.sleep(100);
        }
    }

    @Test
    void studentReportsWithPhotoAndSeesItInMyTickets() throws Exception {
        User s = newResident(HALL_A, "A05");
        String t = token(s.getEmail(), PASSWORD);
        String photo = upload(t);
        String id = report(t, "Sparks from the socket beside my bed", "[\"" + photo + "\"]");

        mvc.perform(get("/api/tickets/" + id).header("Authorization", bearer(t))).andExpect(status().isOk())
                .andExpect(jsonPath("$.number").value(org.hamcrest.Matchers.startsWith("HMD-")))
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.room.roomNo").value("A05"))
                .andExpect(jsonPath("$.preferredWindows.length()").value(2))
                .andExpect(jsonPath("$.photoPositions[0]").value(1))
                .andExpect(jsonPath("$.log[0].to").value("OPEN"))
                .andExpect(jsonPath("$.isReporter").value(true));
        mvc.perform(get("/api/tickets/" + id + "/photos/1").header("Authorization", bearer(t)))
                .andExpect(status().isOk()).andExpect(header().string("Content-Type", "image/png"));
        mvc.perform(get("/api/tickets/mine").header("Authorization", bearer(t)))
                .andExpect(jsonPath("$.items[0].id").value(id)).andExpect(jsonPath("$.items[0].photoCount").value(1));
    }

    @Test
    void reportingNeedsAProfileValidTimesAndOwnPhotos() throws Exception {
        // No room profile yet.
        User noProfile = tx.execute(x -> {
            var u = new User("np-" + UUID.randomUUID() + "@st.knust.edu.gh", "No Profile", passwordEncoder.encode(PASSWORD));
            u.setRoles(java.util.Set.of(roles.findByName("RESIDENT").orElseThrow()));
            return users.save(u);
        });
        String body = "{\"description\":\"The tap in the bathroom drips all night\",\"spot\":\"Bathroom\",\"preferredWindows\":[%s]}".formatted(window(20));
        mvc.perform(post("/api/tickets").header("Authorization", bearer(token(noProfile.getEmail(), PASSWORD)))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("profile_required"));

        String t = token(newResident(HALL_A, "A06").getEmail(), PASSWORD);
        mvc.perform(post("/api/tickets").header("Authorization", bearer(t)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"description\":\"Short\",\"spot\":\"x\",\"preferredWindows\":[]}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.preferredWindows").exists());
        // "Something else" (no fault picked) needs at least 10 characters; checked once the shape is valid.
        mvc.perform(post("/api/tickets").header("Authorization", bearer(t)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"description\":\"Short\",\"spot\":\"x\",\"preferredWindows\":[" + window(30) + "]}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("description_required"));
        mvc.perform(post("/api/tickets").header("Authorization", bearer(t)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"description\":\"The tap in the bathroom drips all night\",\"spot\":\"Bathroom\",\"preferredWindows\":[%s]}".formatted(window(-48))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("bad_window"));
        // Someone else's photo can't be attached.
        String otherPhoto = upload(token(newResident(HALL_A, "A07").getEmail(), PASSWORD));
        mvc.perform(post("/api/tickets").header("Authorization", bearer(t)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"description\":\"The tap in the bathroom drips all night\",\"spot\":\"Bathroom\",\"photoFileIds\":[\"%s\"],\"preferredWindows\":[%s]}"
                        .formatted(otherPhoto, window(20))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("bad_photo"));
        // Staff can't report.
        mvc.perform(post("/api/tickets").header("Authorization", bearer(token(newArtisan("Plumbing").getEmail(), PASSWORD)))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
    }

    @Test
    void tenReportsADayAtMost() throws Exception {
        String t = token(newResident(HALL_B, "B01").getEmail(), PASSWORD);
        for (int i = 0; i < TicketService.MAX_REPORTS_PER_DAY; i++) {
            report(t, "Light bulb number " + i + " is not working", "[]");
        }
        mvc.perform(post("/api/tickets").header("Authorization", bearer(t)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"description\":\"One more broken light bulb here\",\"spot\":\"Ceiling\",\"preferredWindows\":[%s]}".formatted(window(20))))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("too_many_reports"));
    }

    @Test
    void parallelReportsCannotBeatTheDailyLimit() throws Exception {
        String t = token(newResident(HALL_B, "B02").getEmail(), PASSWORD);
        String body = "{\"description\":\"The corridor light outside is flickering\",\"spot\":\"Door\",\"preferredWindows\":[%s]}".formatted(window(20));
        var pool = java.util.concurrent.Executors.newFixedThreadPool(8);
        try {
            var calls = java.util.stream.IntStream.range(0, 16).mapToObj(i -> pool.submit(() ->
                    mvc.perform(post("/api/tickets").header("Authorization", bearer(t)).contentType(MediaType.APPLICATION_JSON).content(body))
                            .andReturn().getResponse().getStatus())).toList();
            long created = 0;
            for (var f : calls) if (f.get() == 201) created++;
            assertThat(created).isEqualTo(TicketService.MAX_REPORTS_PER_DAY);
        } finally {
            pool.shutdown();
        }
    }

    @Test
    void onlyReporterHostelManagersAndAdminsCanSeeATicket() throws Exception {
        String t = token(newResident(HALL_A, "A08").getEmail(), PASSWORD);
        String id = report(t, "The window latch is broken and won't close", "[\"" + upload(t) + "\"]");
        String otherStudent = token(newResident(HALL_A, "A09").getEmail(), PASSWORD);
        String managerA = token(newManager(HALL_A).getEmail(), PASSWORD);
        String managerB = token(newManager(HALL_B).getEmail(), PASSWORD);
        String artisan = token(newArtisan("Carpentry").getEmail(), PASSWORD);

        mvc.perform(get("/api/tickets/" + id).header("Authorization", bearer(otherStudent))).andExpect(status().isNotFound());
        mvc.perform(get("/api/tickets/" + id + "/photos/1").header("Authorization", bearer(otherStudent))).andExpect(status().isNotFound());
        mvc.perform(get("/api/tickets/" + id).header("Authorization", bearer(managerB))).andExpect(status().isNotFound());
        mvc.perform(get("/api/tickets/" + id).header("Authorization", bearer(artisan))).andExpect(status().isNotFound());
        mvc.perform(get("/api/tickets/" + id).header("Authorization", bearer(managerA))).andExpect(status().isOk())
                .andExpect(jsonPath("$.canManage").value(true)).andExpect(jsonPath("$.reporterPhone").value("+233241234567"));
        mvc.perform(get("/api/tickets/" + id + "/photos/1").header("Authorization", bearer(managerA))).andExpect(status().isOk());
        mvc.perform(get("/api/tickets/" + id).header("Authorization", bearer(adminToken()))).andExpect(status().isOk());
        mvc.perform(get("/api/tickets/" + UUID.randomUUID()).header("Authorization", bearer(managerA))).andExpect(status().isNotFound());
    }

    @Test
    void managerQueueIsScopedSortedAndFlagsOverdue() throws Exception {
        String hall = token(newResident(HALL_B, "C01").getEmail(), PASSWORD);
        String low = report(hall, "Wardrobe door hinge is a little loose", "[]");
        String emergency = report(hall, "Smoke coming from the ceiling light", "[]");
        awaitTriage(low);
        awaitTriage(emergency); // let the background triage finish first, or it would overwrite what we set below
        tickets.applyTriage(UUID.fromString(low), categoryId("Carpentry"), Priority.LOW, false);
        tickets.applyTriage(UUID.fromString(emergency), categoryId("Electrical"), Priority.EMERGENCY, false);
        // Make the emergency overdue (older than 4 h).
        jdbc.update("update tickets set due_at = now() - interval '1 hour' where id = ?", UUID.fromString(emergency));

        String managerB = token(newManager(HALL_B).getEmail(), PASSWORD);
        String body = mvc.perform(get("/api/manage/queue").param("hostelId", HALL_B.toString()).header("Authorization", bearer(managerB)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        java.util.List<String> ids = JsonPath.read(body, "$.items[*].id");
        assertThat(ids.indexOf(emergency)).isLessThan(ids.indexOf(low));
        assertThat((java.util.List<Boolean>) JsonPath.read(body, "$.items[?(@.id=='" + emergency + "')].overdue")).containsExactly(true);
        assertThat((java.util.List<String>) JsonPath.read(body, "$.items[?(@.id=='" + emergency + "')].category")).containsExactly("Electrical");

        String managerA = token(newManager(HALL_A).getEmail(), PASSWORD);
        String a = mvc.perform(get("/api/manage/queue").header("Authorization", bearer(managerA))).andReturn().getResponse().getContentAsString();
        assertThat((java.util.List<String>) JsonPath.read(a, "$.items[*].id")).doesNotContain(emergency, low);
        mvc.perform(get("/api/manage/queue").param("hostelId", HALL_B.toString()).header("Authorization", bearer(managerA)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/manage/queue").header("Authorization", bearer(hall))).andExpect(status().isForbidden());
        // A manager with no hostels sees nothing.
        String none = token(newManager().getEmail(), PASSWORD);
        mvc.perform(get("/api/manage/queue").header("Authorization", bearer(none))).andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void fullLifecycleConfirmReopenAndCancel() throws Exception {
        User s = newResident(HALL_A, "B10");
        String t = token(s.getEmail(), PASSWORD);
        UUID id = UUID.fromString(report(t, "Toilet cistern keeps running water", "[]"));
        User manager = newManager(HALL_A);
        String m = token(manager.getEmail(), PASSWORD);

        // Student can't confirm before it is fixed.
        mvc.perform(post("/api/tickets/" + id + "/confirm").header("Authorization", bearer(t)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"rating\":5}")).andExpect(status().isConflict());

        tickets.applyTriage(id, categoryId("Plumbing"), Priority.HIGH, true);
        tickets.transition(id, TicketStatus.BOOKED, manager.getId(), "Booked");
        tickets.transition(id, TicketStatus.IN_PROGRESS, manager.getId(), null);
        tickets.transition(id, TicketStatus.FIXED, manager.getId(), "Replaced the float valve");
        assertThatThrownBy(() -> tickets.transition(id, TicketStatus.BOOKED, manager.getId(), null))
                .hasMessageContaining("cannot become");

        // Another student can't confirm or reopen it.
        String other = token(newResident(HALL_A, "B11").getEmail(), PASSWORD);
        mvc.perform(post("/api/tickets/" + id + "/reopen").header("Authorization", bearer(other)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"comment\":\"no\"}")).andExpect(status().isNotFound());

        mvc.perform(post("/api/tickets/" + id + "/reopen").header("Authorization", bearer(t)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"comment\":\"Still running at night\"}")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("OPEN"));
        tickets.transition(id, TicketStatus.BOOKED, manager.getId(), "Rebooked");
        tickets.transition(id, TicketStatus.IN_PROGRESS, manager.getId(), null);
        tickets.transition(id, TicketStatus.FIXED, manager.getId(), "New cistern");

        mvc.perform(post("/api/tickets/" + id + "/confirm").header("Authorization", bearer(t)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"rating\":6}")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/tickets/" + id + "/confirm").header("Authorization", bearer(t)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"rating\":4,\"comment\":\"Quick work\"}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED")).andExpect(jsonPath("$.rating").value(4))
                .andExpect(jsonPath("$.log.length()").value(9));

        // Cancel: only OPEN tickets, only by the hostel's manager.
        UUID dup = UUID.fromString(report(t, "Toilet cistern keeps running water again", "[]"));
        mvc.perform(post("/api/manage/tickets/" + dup + "/cancel").header("Authorization", bearer(token(newManager(HALL_B).getEmail(), PASSWORD)))
                .contentType(MediaType.APPLICATION_JSON).content("{\"comment\":\"Duplicate\"}")).andExpect(status().isNotFound());
        mvc.perform(post("/api/manage/tickets/" + dup + "/cancel").header("Authorization", bearer(m))
                .contentType(MediaType.APPLICATION_JSON).content("{\"comment\":\"Duplicate of the earlier report\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
        mvc.perform(post("/api/manage/tickets/" + dup + "/cancel").header("Authorization", bearer(m))
                .contentType(MediaType.APPLICATION_JSON).content("{\"comment\":\"again\"}")).andExpect(status().isConflict());
        assertThatThrownBy(() -> tickets.applyTriage(dup, categoryId("Plumbing"), Priority.LOW, true)).hasMessageContaining("closed");

        // The log can't be rewritten.
        assertThatThrownBy(() -> jdbc.update("delete from ticket_status_log where ticket_id = ?", id)).hasMessageContaining("append-only");
    }

    @Test
    void fixedTicketsAutoCloseAndOldPhotosAreDeleted() throws Exception {
        String t = token(newResident(HALL_A, "C05").getEmail(), PASSWORD);
        UUID id = UUID.fromString(report(t, "Ceiling fan wobbles loudly at speed three", "[\"" + upload(t) + "\"]"));
        User manager = newManager(HALL_A);
        tickets.applyTriage(id, categoryId("Appliances"), Priority.MEDIUM, true);
        tickets.transition(id, TicketStatus.BOOKED, manager.getId(), null);
        tickets.transition(id, TicketStatus.IN_PROGRESS, manager.getId(), null);
        tickets.transition(id, TicketStatus.FIXED, manager.getId(), "Balanced the blades");
        jdbc.update("update tickets set fixed_at = now() - interval '6 days' where id = ?", id);

        assertThat(tickets.autoCloseFixed()).isGreaterThanOrEqualTo(1);
        assertThat(tickets.find(id).getStatus()).isEqualTo(TicketStatus.CLOSED);

        assertThat(jdbc.queryForObject("select count(*) from ticket_photos where ticket_id = ?", Integer.class, id)).isEqualTo(1);
        jdbc.update("update tickets set closed_at = now() - interval '400 days' where id = ?", id);
        assertThat(tickets.deleteOldPhotos()).isGreaterThanOrEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from ticket_photos where ticket_id = ?", Integer.class, id)).isZero();
    }

    @Test
    void attachedPhotosCantBeReusedOrDeletedByTheirUploader() throws Exception {
        String t = token(newResident(HALL_A, "C06").getEmail(), PASSWORD);
        String photo = upload(t);
        report(t, "Mould is growing on the wall above the bed", "[\"" + photo + "\"]");
        // Re-using it on another report: a clear 400, not a 500.
        mvc.perform(post("/api/tickets").header("Authorization", bearer(t)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"description\":\"Same mould again on the other wall\",\"spot\":\"Wall\",\"photoFileIds\":[\"%s\"],\"preferredWindows\":[%s]}"
                        .formatted(photo, window(20))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("bad_photo"));
        // Deleting evidence from a report: refused.
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/files/" + photo).header("Authorization", bearer(t)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("file_in_use"));
        // An unattached upload can still be deleted.
        String loose = upload(t);
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/files/" + loose).header("Authorization", bearer(t)))
                .andExpect(status().isNoContent());
    }

    @Test
    void unattachedUploadsAndOldAiExcerptsArePurged() throws Exception {
        String t = token(newResident(HALL_B, "B05").getEmail(), PASSWORD);
        String loose = upload(t);
        String kept = upload(t);
        report(t, "The bathroom light switch is cracked", "[\"" + kept + "\"]");
        jdbc.update("update files set created_at = now() - interval '2 days' where id in (?::uuid, ?::uuid)", loose, kept);
        org.assertj.core.api.Assertions.assertThat(tickets.deleteUnattachedUploads()).isGreaterThanOrEqualTo(1);
        org.assertj.core.api.Assertions.assertThat(jdbc.queryForObject("select count(*) from files where id = ?::uuid", Integer.class, loose)).isZero();
        org.assertj.core.api.Assertions.assertThat(jdbc.queryForObject("select count(*) from files where id = ?::uuid", Integer.class, kept)).isEqualTo(1);
        jdbc.update("""
                insert into ai_suggestions (id, task, provider, fallback, input_chars, input_excerpt, latency_ms, created_at, updated_at)
                values (gen_random_uuid(), 'triage', 'rules', true, 10, 'old text', 1, now() - interval '400 days', now())""");
        org.assertj.core.api.Assertions.assertThat(tickets.purgeOldAiExcerpts()).isGreaterThanOrEqualTo(1);
        org.assertj.core.api.Assertions.assertThat(jdbc.queryForObject("select count(*) from ai_suggestions where input_excerpt = 'old text'", Integer.class)).isZero();
    }
}
