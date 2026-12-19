package com.bagsgraphics.hmd.fault;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;

import com.bagsgraphics.hmd.IntegrationTest;

class FaultTest extends IntegrationTest {

    static final byte[] PNG = Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==");

    @Autowired FaultTypeRepository faults;
    @Autowired FaultService faultService;

    private UUID fault(String name) {
        return jdbc.queryForObject("select id from fault_types where name = ?", UUID.class, name);
    }

    private static String window() {
        return "{\"start\":\"" + Instant.now().plus(26, ChronoUnit.HOURS).truncatedTo(ChronoUnit.HOURS) + "\"}";
    }

    private void awaitTriage(String ticketId) throws InterruptedException {
        for (int i = 0; i < 50 && jdbc.queryForObject("select count(*) from triage where ticket_id = ?::uuid", Integer.class, ticketId) == 0; i++) {
            Thread.sleep(100);
        }
    }

    @Test
    void theCatalogueListsFaultsWithTradeUrgencyAndHallCounts() throws Exception {
        String t = token(newResident(HALL_A, "C01").getEmail(), PASSWORD);
        mvc.perform(get("/api/faults").header("Authorization", bearer(t))).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(40)))
                .andExpect(jsonPath("$[?(@.name=='Toilet blocked or overflowing')].category").value("Plumbing"))
                .andExpect(jsonPath("$[?(@.name=='Toilet blocked or overflowing')].defaultPriority").value("HIGH"))
                .andExpect(jsonPath("$[?(@.name=='No power in the room')].keywords[0]").value("no current"));
        // Reported in this hall → counted for "common in your hall".
        mvc.perform(post("/api/tickets").header("Authorization", bearer(t)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"faultTypeId\":\"%s\",\"spot\":\"Bathroom\",\"preferredWindows\":[%s]}".formatted(fault("Bedbugs"), window())))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/faults").param("hostelId", HALL_A.toString()).header("Authorization", bearer(t)))
                .andExpect(jsonPath("$[?(@.name=='Bedbugs')].recentInHall").value(org.hamcrest.Matchers.contains(org.hamcrest.Matchers.greaterThanOrEqualTo(1))));
        mvc.perform(get("/api/faults")).andExpect(status().isUnauthorized());
    }

    @Test
    void searchFindsEverydayWordsAndNeverInventsFaults() throws Exception {
        String t = token(newResident(HALL_A, "C02").getEmail(), PASSWORD);
        mvc.perform(post("/api/faults/suggest").header("Authorization", bearer(t)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"there is no current in my room since morning\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.faults[0].name").value("No power in the room"))
                .andExpect(jsonPath("$.fromAi").value(false));
        mvc.perform(post("/api/faults/suggest").header("Authorization", bearer(t)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"my toilet is choked\"}"))
                .andExpect(jsonPath("$.faults[0].name").value("Toilet blocked or overflowing"));
        // The AI's answer is only ever names from the list.
        List<FaultType> active = faults.findAll();
        assertThat(faultService.pickNames("{\"faults\":[\"Bedbugs\",\"Dragon in the shower\",\"bedbugs\"]}", active))
                .extracting(FaultType::getName).containsExactly("Bedbugs");
        assertThat(faultService.pickNames("not json", active)).isEmpty();
    }

    @Test
    void severalFaultsBecomeSeparateTicketsSortedByTheirFault() throws Exception {
        String t = token(newResident(HALL_B, "C03").getEmail(), PASSWORD);
        String body = """
                {"items":[
                  {"faultTypeId":"%s","spot":"Wall by the bed","description":"and now there is smoke coming out"},
                  {"faultTypeId":"%s","spot":"Bathroom"},
                  {"description":"The wardrobe mirror fell and cracked","spot":"Wardrobe"}
                ],"preferredWindows":[%s]}""".formatted(fault("Socket not working"), fault("Leaking or dripping tap"), window());
        String res = mvc.perform(post("/api/tickets/batch").header("Authorization", bearer(t)).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].fault").value("Socket not working"))
                .andExpect(jsonPath("$[0].description").value("Socket not working: and now there is smoke coming out"))
                .andExpect(jsonPath("$[1].description").value("Leaking or dripping tap"))
                .andExpect(jsonPath("$[2].fault").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        List<String> ids = JsonPath.read(res, "$[*].id");
        ids.forEach(id -> {
            try {
                awaitTriage(id);
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
        });
        // Smoke in the details raises a Medium fault to Emergency; the tap keeps its usual urgency; both FAULT-sourced.
        mvc.perform(get("/api/tickets/" + ids.get(0) + "/triage").header("Authorization", bearer(t)))
                .andExpect(jsonPath("$.source").value("FAULT"))
                .andExpect(jsonPath("$.suggestedCategory").value("Electrical"))
                .andExpect(jsonPath("$.suggestedPriority").value("EMERGENCY"));
        mvc.perform(get("/api/tickets/" + ids.get(1) + "/triage").header("Authorization", bearer(t)))
                .andExpect(jsonPath("$.suggestedCategory").value("Plumbing"))
                .andExpect(jsonPath("$.suggestedPriority").value("MEDIUM"));
        // "Something else" still needs a real description; a picked fault doesn't.
        mvc.perform(post("/api/tickets").header("Authorization", bearer(t)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"broken\",\"spot\":\"Room\",\"preferredWindows\":[%s]}".formatted(window())))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("description_required"));
    }

    @Test
    void sameFaultInTheBlockCanBeJoinedWithMeToo() throws Exception {
        String reporter = token(newResident(HALL_A, "B01").getEmail(), PASSWORD);
        String neighbour = token(newResident(HALL_A, "B02").getEmail(), PASSWORD);
        String otherBlock = token(newResident(HALL_A, "C04").getEmail(), PASSWORD);
        UUID noWater = fault("No water in the taps");
        String photo = JsonPath.read(mvc.perform(multipart("/api/files").file(new MockMultipartFile("file", "tap.png", "image/png", PNG))
                .header("Authorization", bearer(reporter))).andReturn().getResponse().getContentAsString(), "$.id");
        String id = JsonPath.read(mvc.perform(post("/api/tickets").header("Authorization", bearer(reporter)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"faultTypeId\":\"%s\",\"spot\":\"Bathroom\",\"description\":\"since my exam\",\"photoFileIds\":[\"%s\"],\"preferredWindows\":[%s]}"
                                .formatted(noWater, photo, window())))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");

        mvc.perform(get("/api/tickets/similar").param("faultTypeId", noWater.toString()).header("Authorization", bearer(neighbour)))
                .andExpect(jsonPath("$[0].id").value(id))
                .andExpect(jsonPath("$[0].block").value("B"))
                .andExpect(jsonPath("$[0].mine").value(false));
        mvc.perform(post("/api/tickets/" + id + "/me-too").header("Authorization", bearer(neighbour)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.meToo").value(1)).andExpect(jsonPath("$.mine").value(true));
        mvc.perform(post("/api/tickets/" + id + "/me-too").header("Authorization", bearer(neighbour)))
                .andExpect(jsonPath("$.meToo").value(1)); // once per student
        // The neighbour can follow the report, but sees nothing personal: no name, phone, room, words, times or photos.
        mvc.perform(get("/api/tickets/" + id).header("Authorization", bearer(neighbour))).andExpect(status().isOk())
                .andExpect(jsonPath("$.viewer").value("FOLLOWER"))
                .andExpect(jsonPath("$.meToo").value(1))
                .andExpect(jsonPath("$.description").value("No water in the taps"))
                .andExpect(jsonPath("$.reporterName").doesNotExist())
                .andExpect(jsonPath("$.reporterPhone").doesNotExist())
                .andExpect(jsonPath("$.room.roomNo").doesNotExist())
                .andExpect(jsonPath("$.room.block").value("B"))
                .andExpect(jsonPath("$.preferredWindows.length()").value(0))
                .andExpect(jsonPath("$.photoPositions.length()").value(0))
                .andExpect(jsonPath("$.log[0].actor").value("Student"));
        mvc.perform(get("/api/tickets/" + id + "/photos/1").header("Authorization", bearer(neighbour))).andExpect(status().isNotFound());
        mvc.perform(get("/api/tickets/" + id + "/photos/1").header("Authorization", bearer(reporter))).andExpect(status().isOk());
        mvc.perform(get("/api/tickets/" + id).header("Authorization", bearer(reporter))).andExpect(jsonPath("$.viewer").value("REPORTER"));
        // It's in the neighbour's "My tickets", without the reporter's room or spot.
        mvc.perform(get("/api/tickets/mine").header("Authorization", bearer(neighbour)))
                .andExpect(jsonPath("$.items[?(@.id=='" + id + "')].room.roomNo").value(org.hamcrest.Matchers.contains((Object) null)))
                .andExpect(jsonPath("$.items[?(@.id=='" + id + "')].spot").value("")) ;
        // Another block sees nothing and can't join.
        mvc.perform(get("/api/tickets/similar").param("faultTypeId", noWater.toString()).header("Authorization", bearer(otherBlock)))
                .andExpect(jsonPath("$[?(@.id=='" + id + "')]").isEmpty());
        mvc.perform(post("/api/tickets/" + id + "/me-too").header("Authorization", bearer(otherBlock))).andExpect(status().isNotFound());
    }

    @Test
    void typedWordsFindTheSameProblemInTheBlock() throws Exception {
        String reporter = token(newResident(HALL_B, "B03").getEmail(), PASSWORD);
        String neighbour = token(newResident(HALL_B, "B04").getEmail(), PASSWORD);
        String otherBlock = token(newResident(HALL_B, "C07").getEmail(), PASSWORD);
        String id = JsonPath.read(mvc.perform(post("/api/tickets").header("Authorization", bearer(reporter)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"No water in the bathroom taps since Kofi left\",\"spot\":\"Bathroom\",\"preferredWindows\":[%s]}".formatted(window())))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
        awaitTriage(id); // the report's trade (Plumbing) is set by triage

        mvc.perform(get("/api/tickets/similar").param("text", "There is no water coming from our taps").header("Authorization", bearer(neighbour)))
                .andExpect(jsonPath("$[0].id").value(id))
                .andExpect(jsonPath("$[0].fault").value("Plumbing fault")); // the trade only, never the other student's words
        // Words outside the maintenance vocabulary (a name, a place) can't be used to probe what someone wrote.
        mvc.perform(get("/api/tickets/similar").param("text", "Kofi left bathroom since").header("Authorization", bearer(neighbour)))
                .andExpect(jsonPath("$.length()").value(0));
        // Unrelated words don't match; another block never sees it.
        mvc.perform(get("/api/tickets/similar").param("text", "The wardrobe door hinge is broken").header("Authorization", bearer(neighbour)))
                .andExpect(jsonPath("$[?(@.id=='" + id + "')]").isEmpty());
        mvc.perform(get("/api/tickets/similar").param("text", "There is no water coming from our taps").header("Authorization", bearer(otherBlock)))
                .andExpect(jsonPath("$[?(@.id=='" + id + "')]").isEmpty());
        // "Me too" works on reports without a picked fault.
        mvc.perform(post("/api/tickets/" + id + "/me-too").header("Authorization", bearer(neighbour)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.meToo").value(1));
    }

    @Test
    void staffSeeTheRoomsHistoryStudentsDoNot() throws Exception {
        var student = newResident(HALL_B, "C05");
        String t = token(student.getEmail(), PASSWORD);
        String first = JsonPath.read(mvc.perform(post("/api/tickets").header("Authorization", bearer(t)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"faultTypeId\":\"%s\",\"spot\":\"Desk\",\"preferredWindows\":[%s]}".formatted(fault("Socket not working"), window())))
                .andReturn().getResponse().getContentAsString(), "$.id");
        String second = JsonPath.read(mvc.perform(post("/api/tickets").header("Authorization", bearer(t)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"faultTypeId\":\"%s\",\"spot\":\"Bed\",\"preferredWindows\":[%s]}".formatted(fault("Socket not working"), window())))
                .andReturn().getResponse().getContentAsString(), "$.id");
        String manager = token(newManager(HALL_B).getEmail(), PASSWORD);
        mvc.perform(get("/api/tickets/" + second + "/room-history").header("Authorization", bearer(manager)))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(first)).andExpect(jsonPath("$[0].fault").value("Socket not working"));
        mvc.perform(get("/api/tickets/" + second + "/room-history").header("Authorization", bearer(t))).andExpect(status().isNotFound());
        // A manager of another hall can't read it either.
        String other = token(newManager(HALL_A).getEmail(), PASSWORD);
        mvc.perform(get("/api/tickets/" + second + "/room-history").header("Authorization", bearer(other))).andExpect(status().isNotFound());
    }

    @Test
    void adminsEditFaults() throws Exception {
        String a = adminToken();
        String name = "Test fault " + UUID.randomUUID().toString().substring(0, 6);
        String body = "{\"name\":\"%s\",\"categoryId\":\"%s\",\"defaultPriority\":\"LOW\",\"keywords\":[\" Squeaky \",\"squeaky\"],\"icon\":\"door\",\"sortOrder\":5,\"active\":true}";
        String id = JsonPath.read(mvc.perform(post("/api/admin/faults").header("Authorization", bearer(a)).contentType(MediaType.APPLICATION_JSON)
                        .content(body.formatted(name, categoryId("Carpentry"))))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.keywords[0]").value("squeaky")).andExpect(jsonPath("$.keywords.length()").value(1))
                .andReturn().getResponse().getContentAsString(), "$.id");
        mvc.perform(post("/api/admin/faults").header("Authorization", bearer(a)).contentType(MediaType.APPLICATION_JSON)
                .content(body.formatted(name.toUpperCase(), categoryId("Carpentry")))).andExpect(status().isConflict());
        String student = token(newResident(HALL_A, "C06").getEmail(), PASSWORD);
        // Hidden faults leave the student list and can't be reported.
        mvc.perform(put("/api/admin/faults/" + id).header("Authorization", bearer(a)).contentType(MediaType.APPLICATION_JSON)
                .content(body.formatted(name, categoryId("Carpentry")).replace("\"active\":true", "\"active\":false"))).andExpect(status().isOk());
        mvc.perform(get("/api/faults").header("Authorization", bearer(student))).andExpect(jsonPath("$[?(@.name=='" + name + "')]").isEmpty());
        mvc.perform(post("/api/tickets").header("Authorization", bearer(student)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"faultTypeId\":\"%s\",\"spot\":\"Door\",\"preferredWindows\":[%s]}".formatted(id, window())))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("fault_inactive"));
        // Students and managers can't edit the list.
        mvc.perform(post("/api/admin/faults").header("Authorization", bearer(student)).contentType(MediaType.APPLICATION_JSON)
                .content(body.formatted("X", categoryId("Carpentry")))).andExpect(status().isForbidden());
    }
}
