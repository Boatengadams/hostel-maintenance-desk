package com.bagsgraphics.hmd.notification;

/** Sends one plain-text email. Swap the implementation with MAIL_MODE (console | smtp). */
public interface EmailSender {

    void send(String to, String subject, String body);
}
