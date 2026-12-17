package com.bagsgraphics.hmd.common;

/** Ghana phone numbers, stored as E.164 (+233XXXXXXXXX). */
public final class PhoneNumbers {

    private PhoneNumbers() {}

    /** Accepts 0241234567, 241234567, +233241234567 or 233 24 123 4567 (spaces and dashes ignored). */
    public static String normalizeGhana(String raw) {
        if (raw == null) {
            throw ApiException.badRequest("bad_phone", "Enter a phone number.");
        }
        String d = raw.replaceAll("[\\s()-]", "");
        if (d.startsWith("+233")) d = d.substring(4);
        else if (d.startsWith("00233")) d = d.substring(5);
        else if (d.startsWith("233") && d.length() == 12) d = d.substring(3);
        else if (d.startsWith("0")) d = d.substring(1);
        if (!d.matches("[2-5][0-9]{8}")) {
            throw ApiException.badRequest("bad_phone", "Enter a Ghana phone number, e.g. 024 123 4567.");
        }
        return "+233" + d;
    }
}
