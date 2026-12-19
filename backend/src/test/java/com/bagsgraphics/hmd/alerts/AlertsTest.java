package com.bagsgraphics.hmd.alerts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import com.bagsgraphics.hmd.IntegrationTest;
import com.bagsgraphics.hmd.booking.BookingService;
import com.bagsgraphics.hmd.user.User;

class AlertsTest extends IntegrationTest {

    @Autowired LiveHub live;

    static final LocalDate DAY = LocalDate.now(BookingService.ZONE).plusDays(12);

    private int notes(UUID user, String titleLike) {
        return jdbc.queryForObject("select count(*) from notifications where user_id = ? and title like ?", Integer.class, user, titleLike);
    }

    private void await(UUID user, String titleLike) throws InterruptedException {
        for (int i = 0; i < 50 && notes(user, titleLike) == 0; i++) Thread.sleep(100);
        assertThat(notes(user, titleLike)).as(titleLike).isPositive();
    }

    @Test
    void theRightPeopleHearAboutEachStepAndScreensUpdateWithin5Seconds() throws Exception {
        User student = newResident(HALL_A, "C07");
        User manager = newManager(HALL_A);
        User otherManager = newManager(HALL_B);
        User artisan = newArtisan("Electrical");
        String s = token(student.getEmail(), PASSWORD);
        String m = token(manager.getEmail(), PASSWORD);

        // The manager's screen is open on a live stream.
        MvcResult stream = mvc.perform(get("/api/live").header("Authorization", bearer(m)))
                .andExpect(request().asyncStarted()).andReturn();
        mvc.perform(get("/api/live")).andExpect(status().isUnauthorized());

        String start = DAY.atStartOfDay(BookingService.ZONE).plusHours(10).toInstant().toString();
        String id = JsonPath.read(mvc.perform(post("/api/tickets").header("Authorization", bearer(s)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"description\":\"Sparks and a burning smell from the socket\",\"spot\":\"Desk socket\",\"preferredWindows\":[{\"start\":\"%s\"}]}"
                        .formatted(start))).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");

        await(manager.getId(), "New fault %");
        await(manager.getId(), "Emergency: %");
        verify(emailSender, timeout(5000)).send(eq(manager.getEmail()), org.mockito.ArgumentMatchers.startsWith("Emergency: "), anyString());
        assertThat(notes(otherManager.getId(), "%")).isZero(); // other hostel hears nothing

        mvc.perform(put("/api/manage/tickets/" + id + "/triage").header("Authorization", bearer(m)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"categoryId\":\"%s\",\"priority\":\"EMERGENCY\"}".formatted(categoryId("Electrical")))).andExpect(status().isOk());
        long before = System.nanoTime();
        String booking = JsonPath.read(mvc.perform(post("/api/manage/tickets/" + id + "/booking").header("Authorization", bearer(m))
                .contentType(MediaType.APPLICATION_JSON).content("{\"artisanId\":\"%s\",\"start\":\"%s\"}".formatted(artisan.getId(), start)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.booking.id");

        // NFR2: the open screen gets the change within 5 seconds.
        String body = "";
        for (int i = 0; i < 50 && !body.contains("\"status\":\"BOOKED\""); i++) {
            Thread.sleep(100);
            body = stream.getResponse().getContentAsString();
        }
        assertThat(body).contains("event:ticket-changed").contains(id).contains("\"status\":\"BOOKED\"");
        assertThat((System.nanoTime() - before) / 1_000_000).isLessThan(5000);

        await(student.getId(), "Visit booked %");
        await(artisan.getId(), "New job %");
        verify(emailSender, timeout(5000)).send(eq(student.getEmail()), org.mockito.ArgumentMatchers.startsWith("Visit booked"), anyString());
        verify(emailSender, timeout(5000)).send(eq(artisan.getEmail()), org.mockito.ArgumentMatchers.startsWith("New job"), anyString());

        String a = token(artisan.getEmail(), PASSWORD);
        mvc.perform(post("/api/jobs/" + booking + "/status").header("Authorization", bearer(a)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"action\":\"STARTED\"}")).andExpect(status().isOk());
        mvc.perform(post("/api/jobs/" + booking + "/status").header("Authorization", bearer(a)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"action\":\"FIXED\",\"note\":\"Replaced the socket\"}")).andExpect(status().isOk());
        await(student.getId(), "% is marked fixed");
        mvc.perform(post("/api/tickets/" + id + "/confirm").header("Authorization", bearer(s)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"rating\":5}")).andExpect(status().isOk());
        await(artisan.getId(), "% closed");
    }

    @Test
    void cantAttendWarnsManagerAndStudent() throws Exception {
        User student = newResident(HALL_B, "A04");
        User manager = newManager(HALL_B);
        User artisan = newArtisan("Plumbing");
        String s = token(student.getEmail(), PASSWORD);
        String m = token(manager.getEmail(), PASSWORD);
        String start = DAY.atStartOfDay(BookingService.ZONE).plusHours(14).toInstant().toString();
        String id = JsonPath.read(mvc.perform(post("/api/tickets").header("Authorization", bearer(s)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"description\":\"No water coming from the tap\",\"spot\":\"Sink\",\"preferredWindows\":[{\"start\":\"%s\"}]}".formatted(start)))
                .andReturn().getResponse().getContentAsString(), "$.id");
        mvc.perform(put("/api/manage/tickets/" + id + "/triage").header("Authorization", bearer(m)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"categoryId\":\"%s\",\"priority\":\"HIGH\"}".formatted(categoryId("Plumbing")))).andExpect(status().isOk());
        String booking = JsonPath.read(mvc.perform(post("/api/manage/tickets/" + id + "/booking").header("Authorization", bearer(m))
                .contentType(MediaType.APPLICATION_JSON).content("{\"artisanId\":\"%s\",\"start\":\"%s\"}".formatted(artisan.getId(), start)))
                .andReturn().getResponse().getContentAsString(), "$.booking.id");
        mvc.perform(post("/api/jobs/" + booking + "/status").header("Authorization", bearer(token(artisan.getEmail(), PASSWORD)))
                .contentType(MediaType.APPLICATION_JSON).content("{\"action\":\"CANNOT_ATTEND\",\"note\":\"Bus broke down\"}")).andExpect(status().isOk());
        await(manager.getId(), "Artisan can't attend %");
        await(student.getId(), "%: visit cancelled");
        verify(emailSender, timeout(5000)).send(eq(manager.getEmail()), org.mockito.ArgumentMatchers.startsWith("Artisan can't attend"), anyString());
    }

    @Test
    void streamsCloseWhenTheUserIsDisabled() {
        UUID u = UUID.randomUUID();
        live.open(u);
        live.open(u);
        live.onUserDisabled(new com.bagsgraphics.hmd.user.UserService.UserDisabled(u));
        assertThat(live.openStreams(u)).isZero();
    }

    @Test
    void streamsArePerUserAndCapped() {
        UUID u = UUID.randomUUID();
        for (int i = 0; i < LiveHub.MAX_STREAMS_PER_USER + 3; i++) live.open(u);
        assertThat(live.openStreams(u)).isEqualTo(LiveHub.MAX_STREAMS_PER_USER);
        live.heartbeat();
        live.ticketChanged(java.util.List.of(u, UUID.randomUUID()), UUID.randomUUID(), "OPEN");
    }
}
