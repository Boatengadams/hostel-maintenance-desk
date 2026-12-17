package com.bagsgraphics.hmd.insights;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import com.bagsgraphics.hmd.IntegrationTest;
import com.bagsgraphics.hmd.booking.BookingService;
import com.bagsgraphics.hmd.user.User;

class InsightsTest extends IntegrationTest {

    @Test
    void figuresAreCorrectAndScopedToTheManagersHostels() throws Exception {
        String admin = adminToken();
        UUID hostel = UUID.fromString(JsonPath.read(mvc.perform(post("/api/admin/hostels").header("Authorization", bearer(admin))
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Insight Hall " + UUID.randomUUID().toString().substring(0, 6) + "\",\"active\":true}"))
                .andReturn().getResponse().getContentAsString(), "$.id"));
        mvc.perform(post("/api/admin/hostels/" + hostel + "/rooms/range").header("Authorization", bearer(admin))
                .contentType(MediaType.APPLICATION_JSON).content("{\"block\":\"A\",\"from\":1,\"to\":2,\"capacity\":2}")).andExpect(status().isCreated());
        User student = newResident(hostel, "A01");
        String s = token(student.getEmail(), PASSWORD);
        User manager = newManager(hostel);
        String m = token(manager.getEmail(), PASSWORD);
        User plumber = newArtisan("Plumbing");
        LocalDate day = LocalDate.now(BookingService.ZONE).plusDays(15);
        String w = "{\"start\":\"" + day.atStartOfDay(BookingService.ZONE).plusHours(9).toInstant() + "\"}";

        String[] ids = new String[3];
        for (int i = 0; i < 3; i++) {
            ids[i] = JsonPath.read(mvc.perform(post("/api/tickets").header("Authorization", bearer(s)).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"description\":\"Leaking pipe under the sink number %d\",\"spot\":\"Sink\",\"preferredWindows\":[%s]}".formatted(i, w)))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
        }
        for (String tid : ids) { // all background triage done before we edit anything
            for (int i = 0; i < 50 && jdbc.queryForObject("select count(*) from triage where ticket_id = ?::uuid", Integer.class, tid) == 0; i++) Thread.sleep(100);
        }

        // Ticket 0: confirmed, booked, fixed, closed with rating 4.
        mvc.perform(put("/api/manage/tickets/" + ids[0] + "/triage").header("Authorization", bearer(m)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"categoryId\":\"%s\",\"priority\":\"HIGH\"}".formatted(categoryId("Plumbing")))).andExpect(status().isOk());
        String booking = JsonPath.read(mvc.perform(post("/api/manage/tickets/" + ids[0] + "/booking").header("Authorization", bearer(m))
                .contentType(MediaType.APPLICATION_JSON).content("{\"artisanId\":\"%s\",\"start\":\"%s\"}"
                        .formatted(plumber.getId(), day.atStartOfDay(BookingService.ZONE).plusHours(9).toInstant())))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.booking.id");
        String p = token(plumber.getEmail(), PASSWORD);
        mvc.perform(post("/api/jobs/" + booking + "/status").header("Authorization", bearer(p)).contentType(MediaType.APPLICATION_JSON).content("{\"action\":\"STARTED\"}"));
        mvc.perform(post("/api/jobs/" + booking + "/status").header("Authorization", bearer(p)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"action\":\"FIXED\",\"note\":\"New washer\"}")).andExpect(status().isOk());
        mvc.perform(post("/api/tickets/" + ids[0] + "/confirm").header("Authorization", bearer(s)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"rating\":4}")).andExpect(status().isOk());
        // Ticket 1: pretend an AI suggestion that the manager confirmed unchanged; ticket 2 overdue.
        jdbc.update("update triage set source = 'AI', suggested_category_id = ?, suggested_priority = 'MEDIUM' where ticket_id = ?::uuid", categoryId("Plumbing"), ids[1]);
        mvc.perform(put("/api/manage/tickets/" + ids[1] + "/triage").header("Authorization", bearer(m)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"categoryId\":\"%s\",\"priority\":\"MEDIUM\"}".formatted(categoryId("Plumbing")))).andExpect(status().isOk());
        jdbc.update("update tickets set due_at = now() - interval '1 hour' where id = ?::uuid", ids[2]);

        mvc.perform(get("/api/manage/insights").header("Authorization", bearer(m))).andExpect(status().isOk())
                .andExpect(jsonPath("$.reported").value(3))
                .andExpect(jsonPath("$.closed").value(1))
                .andExpect(jsonPath("$.overdueNow").value(1))
                .andExpect(jsonPath("$.byCategory.Plumbing").value(3))
                .andExpect(jsonPath("$.avgRating").value(4.0))
                .andExpect(jsonPath("$.aiAgreementRate").value(1.0))
                .andExpect(jsonPath("$.avgHoursToBook").isNumber())
                .andExpect(jsonPath("$.avgHoursToFix").isNumber())
                .andExpect(jsonPath("$.repeatRooms[0].roomNo").value("A01"))
                .andExpect(jsonPath("$.repeatRooms[0].tickets").value(3))
                .andExpect(jsonPath("$.openByPriority.MEDIUM").value(1));

        // Another hostel's manager sees none of it and can't ask for this hostel.
        String other = token(newManager(HALL_B).getEmail(), PASSWORD);
        mvc.perform(get("/api/manage/insights").param("hostelId", hostel.toString()).header("Authorization", bearer(other)))
                .andExpect(status().isForbidden());
        String otherBody = mvc.perform(get("/api/manage/insights").header("Authorization", bearer(other)))
                .andReturn().getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat((java.util.List<Object>) JsonPath.read(otherBody, "$.repeatRooms[?(@.roomNo=='A01' && @.tickets==3)]")).isEmpty();
        // Admin can filter to the hostel; residents can't read insights; bad ranges are refused.
        mvc.perform(get("/api/manage/insights").param("hostelId", hostel.toString()).header("Authorization", bearer(admin)))
                .andExpect(jsonPath("$.reported").value(3));
        mvc.perform(get("/api/manage/insights").header("Authorization", bearer(s))).andExpect(status().isForbidden());
        mvc.perform(get("/api/manage/insights").param("from", Instant.now().toString())
                .param("to", Instant.now().minus(1, ChronoUnit.DAYS).toString()).header("Authorization", bearer(m)))
                .andExpect(status().isBadRequest());
    }
}
