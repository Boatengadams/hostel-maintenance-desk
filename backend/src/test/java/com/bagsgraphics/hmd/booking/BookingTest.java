package com.bagsgraphics.hmd.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import com.bagsgraphics.hmd.IntegrationTest;
import com.bagsgraphics.hmd.ticket.TicketService;
import com.bagsgraphics.hmd.ticket.TicketStatus;
import com.bagsgraphics.hmd.user.User;

class BookingTest extends IntegrationTest {

    @Autowired TicketService tickets;
    @Autowired BookingRepository bookings;

    /** A day well in the future, so all its windows are bookable. */
    static final LocalDate DAY = LocalDate.now(BookingService.ZONE).plusDays(10);

    static Instant at(LocalDate day, int hour) {
        return day.atStartOfDay(BookingService.ZONE).plusHours(hour).toInstant();
    }

    private UUID ticket(String studentToken, String description) throws Exception {
        String w = "{\"start\":\"" + at(DAY, 10) + "\"}";
        return UUID.fromString(JsonPath.read(mvc.perform(post("/api/tickets").header("Authorization", bearer(studentToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"%s\",\"spot\":\"Bathroom\",\"preferredWindows\":[%s]}".formatted(description, w)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id"));
    }

    private void confirm(String managerToken, UUID id, String category) throws Exception {
        mvc.perform(put("/api/manage/tickets/" + id + "/triage").header("Authorization", bearer(managerToken))
                .contentType(MediaType.APPLICATION_JSON).content("{\"categoryId\":\"%s\",\"priority\":\"HIGH\"}".formatted(categoryId(category))))
                .andExpect(status().isOk());
    }

    private org.springframework.test.web.servlet.ResultActions book(String managerToken, UUID id, UUID artisan, Instant start) throws Exception {
        return mvc.perform(post("/api/manage/tickets/" + id + "/booking").header("Authorization", bearer(managerToken))
                .contentType(MediaType.APPLICATION_JSON).content("{\"artisanId\":\"%s\",\"start\":\"%s\"}".formatted(artisan, start)));
    }

    @Test
    void suggestBookViewDaySheetAndWorkTheJob() throws Exception {
        User student = newResident(HALL_A, "A10");
        String s = token(student.getEmail(), PASSWORD);
        String m = token(newManager(HALL_A).getEmail(), PASSWORD);
        User plumber = newArtisan("Plumbing");
        User electrician = newArtisan("Electrical");
        UUID id = ticket(s, "Shower pipe is leaking onto the floor");

        // Booking needs a confirmed triage first (R2).
        book(m, id, plumber.getId(), at(DAY, 10)).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("triage_not_confirmed"));
        mvc.perform(get("/api/manage/tickets/" + id + "/artisan-suggestions").param("date", DAY.toString()).header("Authorization", bearer(m)))
                .andExpect(status().isConflict());
        confirm(m, id, "Plumbing");

        String sug = mvc.perform(get("/api/manage/tickets/" + id + "/artisan-suggestions").param("date", DAY.toString())
                .header("Authorization", bearer(m))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<String> ids = JsonPath.read(sug, "$[*].artisanId");
        assertThat(ids).contains(plumber.getId().toString()).doesNotContain(electrician.getId().toString());
        List<Boolean> match = JsonPath.read(sug, "$[?(@.artisanId=='" + plumber.getId() + "')].freeWindows[?(@.start=='" + at(DAY, 10) + "')].studentAvailable");
        assertThat(match).containsExactly(true);

        book(m, id, electrician.getId(), at(DAY, 10)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("wrong_trade"));
        String res = book(m, id, plumber.getId(), at(DAY, 10)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.whatsAppToStudent").value(org.hamcrest.Matchers.startsWith("https://wa.me/233241234567?text=")))
                .andExpect(jsonPath("$.whatsAppToArtisan").value(org.hamcrest.Matchers.startsWith("https://wa.me/233201112222?text=")))
                .andReturn().getResponse().getContentAsString();
        String bookingId = JsonPath.read(res, "$.booking.id");
        assertThat(tickets.find(id).getStatus()).isEqualTo(TicketStatus.BOOKED);

        // The booked artisan may now see the ticket; another artisan may not.
        String p = token(plumber.getEmail(), PASSWORD);
        mvc.perform(get("/api/tickets/" + id).header("Authorization", bearer(p))).andExpect(status().isOk());
        mvc.perform(get("/api/tickets/" + id).header("Authorization", bearer(token(newArtisan("Plumbing").getEmail(), PASSWORD))))
                .andExpect(status().isNotFound());
        // The student sees who and when, but not the artisan's phone.
        mvc.perform(get("/api/tickets/" + id + "/booking").header("Authorization", bearer(s))).andExpect(status().isOk())
                .andExpect(jsonPath("$.artisanName").value("ARTISAN Person")).andExpect(jsonPath("$.artisanPhone").doesNotExist());
        mvc.perform(get("/api/tickets/" + id + "/booking").header("Authorization", bearer(m))).andExpect(jsonPath("$.artisanPhone").value("+233201112222"));

        mvc.perform(get("/api/jobs/day").param("date", DAY.toString()).header("Authorization", bearer(p))).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].bookingId").value(bookingId)).andExpect(jsonPath("$[0].roomNo").value("A10"))
                .andExpect(jsonPath("$[0].studentPhone").value("+233241234567")).andExpect(jsonPath("$[0].category").value("Plumbing"));
        mvc.perform(get("/api/jobs/day").param("date", DAY.toString()).header("Authorization", bearer(s))).andExpect(status().isForbidden());

        // Only the booked artisan can update the job.
        mvc.perform(post("/api/jobs/" + bookingId + "/status").header("Authorization", bearer(token(electrician.getEmail(), PASSWORD)))
                .contentType(MediaType.APPLICATION_JSON).content("{\"action\":\"ON_THE_WAY\"}")).andExpect(status().isNotFound());
        job(p, bookingId, "ON_THE_WAY", null).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ON_THE_WAY"));
        job(p, bookingId, "STARTED", null).andExpect(jsonPath("$.status").value("IN_PROGRESS"));
        job(p, bookingId, "FIXED", null).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("note_required"));
        job(p, bookingId, "FIXED", "Replaced the shower hose").andExpect(jsonPath("$.status").value("FIXED"));
        job(p, bookingId, "STARTED", null).andExpect(status().isConflict());
        // "Can't attend" can't be used to reopen a fixed job.
        job(p, bookingId, "CANNOT_ATTEND", "Changed my mind").andExpect(status().isConflict());
        job(p, bookingId, "ON_THE_WAY", null).andExpect(status().isConflict());

        // Student reopens: the old visit ends and the artisan loses access.
        mvc.perform(post("/api/tickets/" + id + "/reopen").header("Authorization", bearer(s)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"comment\":\"Still dripping\"}")).andExpect(status().isOk());
        assertThat(bookings.findByTicketIdAndCurrentTrue(id)).isEmpty();
        mvc.perform(get("/api/tickets/" + id).header("Authorization", bearer(p))).andExpect(status().isNotFound());
    }

    @Test
    void artisanLosesAccessWhenTheTicketCloses() throws Exception {
        User student = newResident(HALL_A, "C03");
        String s = token(student.getEmail(), PASSWORD);
        String m = token(newManager(HALL_A).getEmail(), PASSWORD);
        User app = newArtisan("Appliances");
        UUID id = ticket(s, "Ceiling fan makes a grinding noise");
        confirm(m, id, "Appliances");
        String bookingId = JsonPath.read(book(m, id, app.getId(), at(DAY, 16)).andReturn().getResponse().getContentAsString(), "$.booking.id");
        String a = token(app.getEmail(), PASSWORD);
        job(a, bookingId, "STARTED", null).andExpect(status().isOk());
        job(a, bookingId, "FIXED", "Greased the bearing").andExpect(status().isOk());
        mvc.perform(get("/api/tickets/" + id).header("Authorization", bearer(a))).andExpect(status().isOk()); // still live: awaiting the student
        mvc.perform(post("/api/tickets/" + id + "/confirm").header("Authorization", bearer(s)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"rating\":5}")).andExpect(status().isOk());
        mvc.perform(get("/api/tickets/" + id).header("Authorization", bearer(a))).andExpect(status().isNotFound());
        mvc.perform(get("/api/tickets/" + id + "/photos/1").header("Authorization", bearer(a))).andExpect(status().isNotFound());
        assertThat(bookings.findByTicketIdAndCurrentTrue(id)).isEmpty();
    }

    private org.springframework.test.web.servlet.ResultActions job(String token, String bookingId, String action, String note) throws Exception {
        String body = note == null ? "{\"action\":\"%s\"}".formatted(action) : "{\"action\":\"%s\",\"note\":\"%s\"}".formatted(action, note);
        return mvc.perform(post("/api/jobs/" + bookingId + "/status").header("Authorization", bearer(token))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    void noDoubleBookingRescheduleAndCantAttend() throws Exception {
        String s = token(newResident(HALL_A, "B12").getEmail(), PASSWORD);
        String m = token(newManager(HALL_A).getEmail(), PASSWORD);
        User carp = newArtisan("Carpentry");
        UUID a = ticket(s, "Wardrobe door has come off its hinge");
        UUID b = ticket(s, "Bed frame slat is broken in the middle");
        confirm(m, a, "Carpentry");
        confirm(m, b, "Carpentry");

        book(m, a, carp.getId(), at(DAY, 9)).andExpect(status().isCreated());
        // Overlapping window for the same artisan: refused by the database.
        book(m, b, carp.getId(), at(DAY, 10)).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("slot_taken"));
        assertThat(tickets.find(b).getStatus()).isEqualTo(TicketStatus.OPEN);
        // Back-to-back is fine.
        book(m, b, carp.getId(), at(DAY, 11)).andExpect(status().isCreated());
        // Suggestions no longer offer the booked hours.
        String sug = mvc.perform(get("/api/manage/tickets/" + a + "/artisan-suggestions").param("date", DAY.toString())
                .header("Authorization", bearer(m))).andReturn().getResponse().getContentAsString();
        List<String> starts = JsonPath.read(sug, "$[?(@.artisanId=='" + carp.getId() + "')].freeWindows[*].start");
        assertThat(starts).doesNotContain(at(DAY, 9).toString(), at(DAY, 10).toString(), at(DAY, 11).toString(), at(DAY, 12).toString())
                .contains(at(DAY, 13).toString());

        // Reschedule ticket a to the afternoon: one current booking, old one ended.
        book(m, a, carp.getId(), at(DAY, 14)).andExpect(status().isCreated());
        assertThat(bookings.findByTicketIdAndCurrentTrue(a).orElseThrow().getVisitStart()).isEqualTo(at(DAY, 14));
        assertThat(jdbc.queryForObject("select count(*) from bookings where ticket_id = ?", Integer.class, a)).isEqualTo(2);

        // Can't attend: reason required; ticket goes back to the queue.
        String bookingId = bookings.findByTicketIdAndCurrentTrue(b).orElseThrow().getId().toString();
        String c = token(carp.getEmail(), PASSWORD);
        job(c, bookingId, "CANNOT_ATTEND", null).andExpect(status().isBadRequest());
        job(c, bookingId, "CANNOT_ATTEND", "Sick today").andExpect(status().isOk());
        assertThat(tickets.find(b).getStatus()).isEqualTo(TicketStatus.OPEN);
        assertThat(bookings.findByTicketIdAndCurrentTrue(b)).isEmpty();

        // Other hostel's manager can't book; past times are refused.
        book(token(newManager(HALL_B).getEmail(), PASSWORD), b, carp.getId(), at(DAY, 15)).andExpect(status().isNotFound());
        book(m, b, carp.getId(), Instant.now().minus(1, ChronoUnit.HOURS)).andExpect(status().isBadRequest());
    }

    @Test
    void twoManagersBookingTheSameSlotAtOnceOnlyOneWins() throws Exception {
        String s = token(newResident(HALL_B, "C02").getEmail(), PASSWORD);
        String m1 = token(newManager(HALL_B).getEmail(), PASSWORD);
        String m2 = token(newManager(HALL_B).getEmail(), PASSWORD);
        User mason = newArtisan("Masonry");
        UUID a = ticket(s, "Large crack in the wall above the window");
        UUID b = ticket(s, "Floor tiles are lifting near the door");
        confirm(m1, a, "Masonry");
        confirm(m1, b, "Masonry");
        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var f1 = pool.submit(() -> book(m1, a, mason.getId(), at(DAY, 12)).andReturn().getResponse().getStatus());
            var f2 = pool.submit(() -> book(m2, b, mason.getId(), at(DAY, 12)).andReturn().getResponse().getStatus());
            assertThat(List.of(f1.get(), f2.get())).containsExactlyInAnyOrder(201, 409);
        } finally {
            pool.shutdown();
        }
    }
}
