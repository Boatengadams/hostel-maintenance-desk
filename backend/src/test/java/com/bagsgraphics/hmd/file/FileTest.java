package com.bagsgraphics.hmd.file;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Base64;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import com.bagsgraphics.hmd.IntegrationTest;
import com.bagsgraphics.hmd.user.User;

class FileTest extends IntegrationTest {

    @org.springframework.beans.factory.annotation.Autowired FileService files;

    /** A real 1×1 PNG. */
    static final byte[] PNG = Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==");
    /** Starts like a Windows executable. */
    static final byte[] EXE = {'M', 'Z', (byte) 0x90, 0, 3, 0, 0, 0, 4, 0, 0, 0, (byte) 0xFF, (byte) 0xFF, 0, 0};

    @Test
    void uploadDownloadAndDelete() throws Exception {
        User owner = newResident(HALL_A, "A11");
        User other = newResident(HALL_A, "A12");
        String to = token(owner.getEmail(), PASSWORD);

        String body = mvc.perform(multipart("/api/files")
                        .file(new MockMultipartFile("file", "../../etc/My photo<1>.png", "image/png", PNG))
                        .header("Authorization", bearer(to)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.contentType").value("image/png"))
                .andExpect(jsonPath("$.name").value("My photo_1_.png"))
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(body, "$.id");

        mvc.perform(get("/api/files/" + id + "/content").header("Authorization", bearer(to)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/png"))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("attachment")));

        // Another user can't see it; it looks like it doesn't exist.
        mvc.perform(get("/api/files/" + id).header("Authorization", bearer(token(other.getEmail(), PASSWORD))))
                .andExpect(status().isNotFound());
        // An admin (files:manage-all) can.
        mvc.perform(get("/api/files/" + id).header("Authorization", bearer(adminToken()))).andExpect(status().isOk());

        mvc.perform(delete("/api/files/" + id).header("Authorization", bearer(to))).andExpect(status().isNoContent());
        mvc.perform(get("/api/files/" + id).header("Authorization", bearer(to))).andExpect(status().isNotFound());
    }

    @Test
    void disguisedAndEmptyFilesAreRejected() throws Exception {
        String t = token(newResident(HALL_B, "A01").getEmail(), PASSWORD);
        mvc.perform(multipart("/api/files").file(new MockMultipartFile("file", "cat.png", "image/png", EXE))
                        .header("Authorization", bearer(t)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("file_type_not_allowed"));
        mvc.perform(multipart("/api/files").file(new MockMultipartFile("file", "empty.png", "image/png", new byte[0]))
                        .header("Authorization", bearer(t)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("empty_file"));
        mvc.perform(multipart("/api/files").file(new MockMultipartFile("file", "cat.png", "image/png", PNG)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void cleanNameHandlesOddInput() {
        assertThat(FileService.cleanName(null)).isEqualTo("file");
        assertThat(FileService.cleanName("C:\\Users\\x\\report.pdf")).isEqualTo("report.pdf");
        assertThat(FileService.cleanName("..")).isEqualTo("file");
        assertThat(FileService.cleanName("a".repeat(300) + ".pdf")).hasSize(150).endsWith(".pdf");
    }

    @Test
    void onlyResidentsUploadAndThereIsADailyCap() throws Exception {
        mvc.perform(multipart("/api/files").file(new MockMultipartFile("file", "cat.png", "image/png", PNG))
                .header("Authorization", bearer(token(newUser().getEmail(), PASSWORD)))).andExpect(status().isForbidden());
        User r = newResident(HALL_B, "A03");
        String t = token(r.getEmail(), PASSWORD);
        // Earlier uploads today (as recorded in the audit log), all but one slot used.
        jdbc.update("""
                insert into audit_events (id, created_at, actor_id, action, target_type)
                select gen_random_uuid(), now(), ?, 'FILE_UPLOADED', 'file' from generate_series(1, ?)
                """, r.getId(), FileService.MAX_UPLOADS_PER_DAY - 1);
        String last = JsonPath.read(mvc.perform(multipart("/api/files").file(new MockMultipartFile("file", "cat.png", "image/png", PNG))
                .header("Authorization", bearer(t))).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
        // Deleting it doesn't give the slot back.
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/files/" + last)
                .header("Authorization", bearer(t))).andExpect(status().isNoContent());
        mvc.perform(multipart("/api/files").file(new MockMultipartFile("file", "cat.png", "image/png", PNG))
                .header("Authorization", bearer(t)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("too_many_uploads"));
    }

    @Test
    void parallelUploadsCantPassTheCapTogether() throws Exception {
        User r = newResident(HALL_B, "A04");
        jdbc.update("""
                insert into audit_events (id, created_at, actor_id, action, target_type)
                select gen_random_uuid(), now(), ?, 'FILE_UPLOADED', 'file' from generate_series(1, ?)
                """, r.getId(), FileService.MAX_UPLOADS_PER_DAY - 2);
        var ok = new java.util.concurrent.atomic.AtomicInteger();
        var go = new java.util.concurrent.CountDownLatch(1);
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(8)) {
            for (int i = 0; i < 8; i++) {
                pool.submit(() -> {
                    go.await();
                    try {
                        files.upload(r.getId(), new MockMultipartFile("file", "cat.png", "image/png", PNG));
                        ok.incrementAndGet();
                    } catch (com.bagsgraphics.hmd.common.ApiException refused) {
                        // expected for all but two
                    }
                    return null;
                });
            }
            go.countDown();
        }
        org.assertj.core.api.Assertions.assertThat(ok.get()).isEqualTo(2);
    }
}
