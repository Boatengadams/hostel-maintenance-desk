package com.bagsgraphics.hmd.user;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import com.bagsgraphics.hmd.IntegrationTest;

class UserAdminTest extends IntegrationTest {

    private String roleId(String name) {
        return roles.findByName(name).orElseThrow().getId().toString();
    }

    @Test
    void adminCreatesUserWhoCanSignIn() throws Exception {
        String email = "new-" + UUID.randomUUID() + "@Example.test";
        mvc.perform(post("/api/admin/users").header("Authorization", bearer(adminToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","fullName":"Ama Mensah","password":"%s","roleIds":["%s"]}
                                """.formatted(email, PASSWORD, roleId("USER"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(email.toLowerCase()))
                .andExpect(jsonPath("$.roles[0]").value("USER"));
        login(email, PASSWORD);
    }

    @Test
    void duplicateEmailAndBadInputAreRejected() throws Exception {
        String admin = adminToken();
        mvc.perform(post("/api/admin/users").header("Authorization", bearer(admin)).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","fullName":"Dup","password":"%s","roleIds":[]}
                                """.formatted(ADMIN_EMAIL, PASSWORD)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("email_taken"));
        mvc.perform(post("/api/admin/users").header("Authorization", bearer(admin)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"not-an-email\",\"fullName\":\"\",\"password\":\"x\",\"roleIds\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"))
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.password").exists());
        mvc.perform(post("/api/admin/users").header("Authorization", bearer(admin)).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"x-%s@example.test","fullName":"X","password":"%s","roleIds":["%s"]}
                                """.formatted(UUID.randomUUID(), PASSWORD, UUID.randomUUID())))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("unknown_role"));
    }

    @Test
    void plainUsersCannotUseAdminEndpoints() throws Exception {
        User u = newUser();
        String t = token(u.getEmail(), PASSWORD);
        mvc.perform(get("/api/admin/users").header("Authorization", bearer(t))).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("forbidden"));
        mvc.perform(get("/api/admin/audit").header("Authorization", bearer(t))).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/roles").header("Authorization", bearer(t))).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/users")).andExpect(status().isUnauthorized());
    }

    @Test
    void searchPagesAndFetchesOne() throws Exception {
        User u = newUser();
        String admin = adminToken();
        mvc.perform(get("/api/admin/users").param("q", u.getEmail()).header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(u.getId().toString()));
        mvc.perform(get("/api/admin/users/" + u.getId()).header("Authorization", bearer(admin))).andExpect(status().isOk());
        mvc.perform(get("/api/admin/users/" + UUID.randomUUID()).header("Authorization", bearer(admin)))
                .andExpect(status().isNotFound());
    }

    @Test
    void disablingAUserBlocksSignIn() throws Exception {
        User u = newUser();
        mvc.perform(put("/api/admin/users/" + u.getId()).header("Authorization", bearer(adminToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Test User","enabled":false,"roleIds":["%s"]}
                                """.formatted(roleId("USER"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.enabled").value(false));
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(u.getEmail(), PASSWORD)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminCannotLockThemselvesOut() throws Exception {
        String admin = adminToken();
        String me = JsonPath.read(mvc.perform(get("/api/auth/me").header("Authorization", bearer(admin)))
                .andReturn().getResponse().getContentAsString(), "$.id");
        mvc.perform(put("/api/admin/users/" + me).header("Authorization", bearer(admin)).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Administrator","enabled":false,"roleIds":["%s"]}
                                """.formatted(roleId("ADMIN"))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("cannot_disable_self"));
        mvc.perform(put("/api/admin/users/" + me).header("Authorization", bearer(admin)).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Administrator","enabled":true,"roleIds":["%s"]}
                                """.formatted(roleId("USER"))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("cannot_remove_own_admin"));
    }

    @Test
    void rolesLifecycle() throws Exception {
        String admin = adminToken();
        mvc.perform(get("/api/admin/permissions").header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].code").value("users:read"));

        mvc.perform(post("/api/admin/roles").header("Authorization", bearer(admin)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"BAD\",\"description\":\"x\",\"permissions\":[\"nope:nope\"]}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("unknown_permission"));

        String name = "AUDITOR_" + UUID.randomUUID().toString().substring(0, 8).toUpperCase().replace('-', '_');
        String created = mvc.perform(post("/api/admin/roles").header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"%s\",\"description\":\"Reads audit\",\"permissions\":[\"audit:read\"]}".formatted(name)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(created, "$.id");

        mvc.perform(post("/api/admin/roles").header("Authorization", bearer(admin)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"%s\",\"permissions\":[]}".formatted(name)))
                .andExpect(status().isConflict());

        mvc.perform(put("/api/admin/roles/" + id).header("Authorization", bearer(admin)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"%s\",\"description\":\"Reads audit and users\",\"permissions\":[\"audit:read\",\"users:read\"]}".formatted(name)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.permissions.length()").value(2));

        User u = newUser();
        mvc.perform(put("/api/admin/users/" + u.getId()).header("Authorization", bearer(admin)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Auditor\",\"enabled\":true,\"roleIds\":[\"%s\"]}".formatted(id)))
                .andExpect(status().isOk());
        mvc.perform(get("/api/admin/audit").header("Authorization", bearer(token(u.getEmail(), PASSWORD))))
                .andExpect(status().isOk());

        mvc.perform(delete("/api/admin/roles/" + id).header("Authorization", bearer(admin)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("role_in_use"));
        mvc.perform(put("/api/admin/users/" + u.getId()).header("Authorization", bearer(admin)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Auditor\",\"enabled\":true,\"roleIds\":[\"%s\"]}".formatted(roleId("USER"))))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/admin/roles/" + id).header("Authorization", bearer(admin))).andExpect(status().isNoContent());
    }

    @Test
    void systemRolesAreProtected() throws Exception {
        String admin = adminToken();
        mvc.perform(put("/api/admin/roles/" + roleId("ADMIN")).header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"ADMIN\",\"permissions\":[\"users:read\"]}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("admin_role"));
        mvc.perform(put("/api/admin/roles/" + roleId("USER")).header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"MEMBER\",\"permissions\":[]}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("system_role"));
        mvc.perform(delete("/api/admin/roles/" + roleId("USER")).header("Authorization", bearer(admin)))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/admin/roles").header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$[?(@.name=='ADMIN')].system").value(true));
    }

    @Test
    void userManagersCannotGrantOrTouchMoreAccessThanTheyHave() throws Exception {
        String admin = adminToken();
        String name = "USERMGR_" + UUID.randomUUID().toString().substring(0, 8).toUpperCase().replace('-', '_');
        String roleId = JsonPath.read(mvc.perform(post("/api/admin/roles").header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"%s\",\"permissions\":[\"users:read\",\"users:write\"]}".formatted(name)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
        User mgr = newUser();
        mvc.perform(put("/api/admin/users/" + mgr.getId()).header("Authorization", bearer(admin)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"fullName\":\"Manager\",\"enabled\":true,\"roleIds\":[\"%s\"]}".formatted(roleId)))
                .andExpect(status().isOk());
        String m = token(mgr.getEmail(), PASSWORD);

        // Cannot make themselves ADMIN.
        mvc.perform(put("/api/admin/users/" + mgr.getId()).header("Authorization", bearer(m)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Manager\",\"enabled\":true,\"roleIds\":[\"%s\",\"%s\"]}".formatted(roleId, roleId("ADMIN"))))
                .andExpect(status().isForbidden());
        // Cannot create a new ADMIN.
        mvc.perform(post("/api/admin/users").header("Authorization", bearer(m)).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"esc-%s@example.test","fullName":"X","password":"%s","roleIds":["%s"]}
                                """.formatted(UUID.randomUUID(), PASSWORD, roleId("ADMIN"))))
                .andExpect(status().isForbidden());
        // Cannot disable or edit the admin.
        String adminId = JsonPath.read(mvc.perform(get("/api/auth/me").header("Authorization", bearer(admin)))
                .andReturn().getResponse().getContentAsString(), "$.id");
        mvc.perform(put("/api/admin/users/" + adminId).header("Authorization", bearer(m)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Administrator\",\"enabled\":false,\"roleIds\":[\"%s\"]}".formatted(roleId("ADMIN"))))
                .andExpect(status().isForbidden());
        // Can still manage ordinary users with roles they hold.
        User plain = newUser();
        mvc.perform(put("/api/admin/users/" + plain.getId()).header("Authorization", bearer(m)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Renamed\",\"enabled\":true,\"roleIds\":[\"%s\"]}".formatted(roleId("USER"))))
                .andExpect(status().isOk());
    }

    @Test
    void roleEditorsCannotGrantThemselvesMore() throws Exception {
        String admin = adminToken();
        String name = "ROLEED_" + UUID.randomUUID().toString().substring(0, 8).toUpperCase().replace('-', '_');
        String roleId = JsonPath.read(mvc.perform(post("/api/admin/roles").header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"%s\",\"permissions\":[\"roles:read\",\"roles:write\"]}".formatted(name)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
        User editor = newUser();
        mvc.perform(put("/api/admin/users/" + editor.getId()).header("Authorization", bearer(admin)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"fullName\":\"Editor\",\"enabled\":true,\"roleIds\":[\"%s\"]}".formatted(roleId)))
                .andExpect(status().isOk());
        String e = token(editor.getEmail(), PASSWORD);

        // Can't add users:write to their own role, can't create a stronger role, can't touch ADMIN.
        mvc.perform(put("/api/admin/roles/" + roleId).header("Authorization", bearer(e)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"%s\",\"permissions\":[\"roles:read\",\"roles:write\",\"users:write\"]}".formatted(name)))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/roles").header("Authorization", bearer(e)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"SNEAKY\",\"permissions\":[\"audit:read\"]}"))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/admin/roles/" + roleId("ADMIN")).header("Authorization", bearer(e)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"ADMIN\",\"permissions\":[\"roles:read\"]}"))
                .andExpect(status().isForbidden());
        // Can still make a role within their own permissions.
        mvc.perform(post("/api/admin/roles").header("Authorization", bearer(e)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"%s_X\",\"permissions\":[\"roles:read\"]}".formatted(name)))
                .andExpect(status().isCreated());
    }
}
