package com.bagsgraphics.hmd.triage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import com.bagsgraphics.hmd.IntegrationTest;
import com.bagsgraphics.hmd.campus.Priority;
import com.bagsgraphics.hmd.ticket.TicketService;

class TriageTest extends IntegrationTest {

    @Autowired TriageRepository triage;
    @Autowired TicketService tickets;
    @Autowired TriageService triageService;

    private UUID report(String token, String description, String spot) throws Exception {
        String w = "{\"start\":\"" + Instant.now().plus(20, ChronoUnit.HOURS).truncatedTo(ChronoUnit.HOURS) + "\"}";
        return UUID.fromString(JsonPath.read(mvc.perform(post("/api/tickets").header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"%s\",\"spot\":\"%s\",\"preferredWindows\":[%s]}".formatted(description, spot, w)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id"));
    }

    private void awaitTriage(UUID id) throws InterruptedException {
        for (int i = 0; i < 50 && !triage.existsById(id); i++) Thread.sleep(100);
        assertThat(triage.existsById(id)).as("triage arrives after commit").isTrue();
    }

    @Test
    void demoCaseIsSortedByKeywordsWithoutAnApiKey() throws Exception {
        String s = token(newResident(HALL_A, "C11").getEmail(), PASSWORD);
        UUID id = report(s, "Sparks from the socket beside my bed", "Wall socket");
        awaitTriage(id);
        mvc.perform(get("/api/tickets/" + id + "/triage").header("Authorization", bearer(s))).andExpect(status().isOk())
                .andExpect(jsonPath("$.source").value("KEYWORDS"))
                .andExpect(jsonPath("$.suggestedCategory").value("Electrical"))
                .andExpect(jsonPath("$.suggestedPriority").value("EMERGENCY"))
                .andExpect(jsonPath("$.safetyTip").value(org.hamcrest.Matchers.containsString("switch off")));
        var t = tickets.find(id);
        assertThat(t.getPriority()).isEqualTo(Priority.EMERGENCY);
        assertThat(t.isTriageConfirmed()).isFalse();
        assertThat(t.getDueAt()).isBefore(t.getCreatedAt().plusSeconds(4 * 3600 + 1));
        // Nothing matched: falls back to the last category (General) and LOW.
        UUID vague = report(s, "Something is not quite right here", "Somewhere");
        awaitTriage(vague);
        var tr = triage.findById(vague).orElseThrow();
        assertThat(tr.getSuggestedCategoryId()).isEqualTo(categoryId("General"));
    }

    @Test
    void managerConfirmsOrCorrectsAndAgreementIsMeasured() throws Exception {
        String s = token(newResident(HALL_B, "A11").getEmail(), PASSWORD);
        UUID id = report(s, "Water leaking from the pipe under the sink", "Sink");
        awaitTriage(id);
        String other = token(newManager(HALL_A).getEmail(), PASSWORD);
        String m = token(newManager(HALL_B).getEmail(), PASSWORD);
        String body = "{\"categoryId\":\"%s\",\"priority\":\"MEDIUM\"}".formatted(categoryId("Plumbing"));
        mvc.perform(put("/api/manage/tickets/" + id + "/triage").header("Authorization", bearer(other))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isNotFound());
        mvc.perform(put("/api/manage/tickets/" + id + "/triage").header("Authorization", bearer(s))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        mvc.perform(put("/api/manage/tickets/" + id + "/triage").header("Authorization", bearer(m))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk())
                .andExpect(jsonPath("$.finalCategory").value("Plumbing")).andExpect(jsonPath("$.finalPriority").value("MEDIUM"));
        assertThat(tickets.find(id).isTriageConfirmed()).isTrue();
        assertThat(tickets.find(id).getPriority()).isEqualTo(Priority.MEDIUM);
        // Other students can't read it.
        mvc.perform(get("/api/tickets/" + id + "/triage").header("Authorization", bearer(token(newResident(HALL_B, "A12").getEmail(), PASSWORD))))
                .andExpect(status().isNotFound());
        // Only AI suggestions count towards agreement; keyword ones don't.
        assertThat(triageService.agreementRate(Instant.now().minusSeconds(3600), Instant.now().plusSeconds(60))).isNull();
    }

    @Test
    void managerMayConfirmBeforeAnySuggestionExists() throws Exception {
        String s = token(newResident(HALL_A, "C12").getEmail(), PASSWORD);
        UUID id = report(s, "Door lock is jammed shut", "Door");
        awaitTriage(id);
        jdbc.update("delete from triage where ticket_id = ?", id); // simulate "AI still running"
        String m = token(newManager(HALL_A).getEmail(), PASSWORD);
        mvc.perform(put("/api/manage/tickets/" + id + "/triage").header("Authorization", bearer(m)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"categoryId\":\"%s\",\"priority\":\"HIGH\"}".formatted(categoryId("Carpentry"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.source").value("MANUAL"));
        // A late suggestion doesn't overwrite the manager's decision.
        triageService.classify(id);
        assertThat(tickets.find(id).getPriority()).isEqualTo(Priority.HIGH);
    }
}
