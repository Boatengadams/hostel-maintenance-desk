package com.bagsgraphics.hmd.common;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/** FR14: ready-to-send WhatsApp messages as wa.me links (opened on the user's own phone; no API). */
public final class WhatsAppLinks {

    private WhatsAppLinks() {}

    /** @param e164 phone like +233241234567 */
    public static String link(String e164, String message) {
        String digits = e164 == null ? "" : e164.replaceAll("[^0-9]", "");
        String text = message.length() > 1000 ? message.substring(0, 1000) : message;
        return "https://wa.me/" + digits + "?text=" + URLEncoder.encode(text, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
