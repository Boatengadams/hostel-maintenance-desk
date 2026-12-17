package com.bagsgraphics.hmd.audit;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.bagsgraphics.hmd.IntegrationTest;

class AuditTest extends IntegrationTest {

    @Autowired JdbcTemplate jdbc;

    @Test
    void loginsAreRecordedAndSearchable() throws Exception {
        String admin = adminToken();
        mvc.perform(get("/api/admin/audit").param("action", "LOGIN").param("actor", ADMIN_EMAIL)
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].action").value("LOGIN"))
                .andExpect(jsonPath("$.items[0].actorEmail").value(ADMIN_EMAIL));
    }

    @Test
    void auditRowsCannotBeChangedOrDeleted() throws Exception {
        adminToken();
        assertThatThrownBy(() -> jdbc.update("update audit_events set action = 'X'"))
                .hasMessageContaining("append-only");
        assertThatThrownBy(() -> jdbc.update("delete from audit_events"))
                .hasMessageContaining("append-only");
    }
}
