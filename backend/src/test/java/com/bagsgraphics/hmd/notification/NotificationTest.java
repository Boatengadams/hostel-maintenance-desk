package com.bagsgraphics.hmd.notification;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.bagsgraphics.hmd.IntegrationTest;
import com.bagsgraphics.hmd.user.User;

class NotificationTest extends IntegrationTest {

    @Autowired NotificationService notifications;

    @Test
    void usersSeeOnlyTheirOwnNotifications() throws Exception {
        User a = newUser();
        User b = newUser();
        var n1 = notifications.notify(a.getId(), "Request updated", "Your request is now in progress.", "/requests/1", true);
        notifications.notify(a.getId(), "Second", null, null, false);
        verify(emailSender, timeout(5000)).send(eq(a.getEmail()), eq("Request updated"), eq("Your request is now in progress."));

        String ta = token(a.getEmail(), PASSWORD);
        String tb = token(b.getEmail(), PASSWORD);

        mvc.perform(get("/api/notifications").header("Authorization", bearer(ta)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].title").value("Second"));
        mvc.perform(get("/api/notifications/unread-count").header("Authorization", bearer(ta)))
                .andExpect(jsonPath("$.count").value(2));
        mvc.perform(get("/api/notifications").header("Authorization", bearer(tb)))
                .andExpect(jsonPath("$.total").value(0));

        // B cannot touch A's notification.
        mvc.perform(post("/api/notifications/" + n1.id() + "/read").header("Authorization", bearer(tb)))
                .andExpect(status().isNotFound());

        mvc.perform(post("/api/notifications/" + n1.id() + "/read").header("Authorization", bearer(ta)))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/notifications/unread-count").header("Authorization", bearer(ta)))
                .andExpect(jsonPath("$.count").value(1));
        mvc.perform(post("/api/notifications/read-all").header("Authorization", bearer(ta)))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/notifications/unread-count").header("Authorization", bearer(ta)))
                .andExpect(jsonPath("$.count").value(0));
    }
}
