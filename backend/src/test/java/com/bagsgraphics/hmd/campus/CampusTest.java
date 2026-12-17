package com.bagsgraphics.hmd.campus;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import com.bagsgraphics.hmd.IntegrationTest;

class CampusTest extends IntegrationTest {

    @Autowired CampusService campus;

    @Test
    void anySignedInUserSeesActiveHostelsRoomsAndCategories() throws Exception {
        String t = token(newResident(HALL_A, "A01").getEmail(), PASSWORD);
        mvc.perform(get("/api/hostels").header("Authorization", bearer(t))).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.name=='Asante Hall')]").exists());
        mvc.perform(get("/api/hostels/" + HALL_A + "/rooms").header("Authorization", bearer(t))).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(36))
                .andExpect(jsonPath("$[0].roomNo").value("A01"));
        mvc.perform(get("/api/categories").header("Authorization", bearer(t))).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Electrical"))
                .andExpect(jsonPath("$[-1].name").value("General"));
        mvc.perform(get("/api/hostels")).andExpect(status().isUnauthorized());
        // Students can't change the catalogue.
        mvc.perform(post("/api/admin/hostels").header("Authorization", bearer(t)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"X\",\"active\":true}")).andExpect(status().isForbidden());
    }

    @Test
    void adminManagesHostelsRoomsCategoriesAndSla() throws Exception {
        String a = adminToken();
        String name = "Test Hall " + UUID.randomUUID().toString().substring(0, 6);
        String id = JsonPath.read(mvc.perform(post("/api/admin/hostels").header("Authorization", bearer(a))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"" + name + "\",\"area\":\"East\",\"active\":true}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
        mvc.perform(post("/api/admin/hostels").header("Authorization", bearer(a)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"" + name.toUpperCase() + "\",\"active\":true}")).andExpect(status().isConflict());

        mvc.perform(post("/api/admin/hostels/" + id + "/rooms/range").header("Authorization", bearer(a)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"block\":\"d\",\"from\":1,\"to\":5,\"capacity\":2}")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.added").value(5));
        // Running the same range again adds nothing.
        mvc.perform(post("/api/admin/hostels/" + id + "/rooms/range").header("Authorization", bearer(a)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"block\":\"D\",\"from\":1,\"to\":6,\"capacity\":2}")).andExpect(jsonPath("$.added").value(1));
        mvc.perform(post("/api/admin/hostels/" + id + "/rooms").header("Authorization", bearer(a)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"block\":\"D\",\"roomNo\":\"d01\",\"capacity\":2}")).andExpect(status().isConflict());
        mvc.perform(post("/api/admin/hostels/" + id + "/rooms/range").header("Authorization", bearer(a)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"block\":\"E\",\"from\":5,\"to\":1,\"capacity\":2}")).andExpect(status().isBadRequest());
        String roomId = JsonPath.read(mvc.perform(get("/api/admin/hostels/" + id + "/rooms").header("Authorization", bearer(a)))
                .andReturn().getResponse().getContentAsString(), "$[0].id");
        mvc.perform(put("/api/admin/rooms/" + roomId).header("Authorization", bearer(a)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"capacity\":3,\"active\":false}")).andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
        mvc.perform(get("/api/hostels/" + id + "/rooms").header("Authorization", bearer(a))).andExpect(jsonPath("$.length()").value(5));

        String cat = "Glazing " + UUID.randomUUID().toString().substring(0, 4);
        String catId = JsonPath.read(mvc.perform(post("/api/admin/categories").header("Authorization", bearer(a))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + cat + "\",\"keywords\":[\" Glass \",\"pane\",\"glass\"],\"active\":true,\"sortOrder\":70}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.keywords.length()").value(2))
                .andReturn().getResponse().getContentAsString(), "$.id");
        mvc.perform(put("/api/admin/categories/" + catId).header("Authorization", bearer(a)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"" + cat + "\",\"keywords\":[\"glass\"],\"active\":false,\"sortOrder\":70}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/categories").header("Authorization", bearer(a)))
                .andExpect(jsonPath("$[?(@.name=='" + cat + "')]").doesNotExist());

        mvc.perform(get("/api/admin/sla").header("Authorization", bearer(a))).andExpect(jsonPath("$[0].priority").value("EMERGENCY"))
                .andExpect(jsonPath("$[0].hours").value(4));
        mvc.perform(put("/api/admin/sla/LOW").header("Authorization", bearer(a)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"hours\":120,\"keywords\":[]}")).andExpect(status().isOk());
        org.assertj.core.api.Assertions.assertThat(campus.overdueAfter(Priority.LOW).toHours()).isEqualTo(120);
        mvc.perform(put("/api/admin/sla/LOW").header("Authorization", bearer(a)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"hours\":168,\"keywords\":[]}")).andExpect(status().isOk());
        org.assertj.core.api.Assertions.assertThat(campus.priorityKeywords().get(Priority.EMERGENCY)).contains("sparks");
        org.assertj.core.api.Assertions.assertThat(campus.categoryKeywords()).isNotEmpty();
    }
}
