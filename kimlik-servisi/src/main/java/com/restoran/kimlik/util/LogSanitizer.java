package com.restoran.kimlik.util;

/** Kullanıcı girdisini günlüğe yazmadan önce satır sonu/kontrol karakterlerinden arındırır ve kısaltır. */
public final class LogSanitizer {

    private static final int MAX_LENGTH = 50;

    private LogSanitizer() {
    }

    public static String clean(String value) {
        if (value == null) {
            return "";
        }
        String cleaned = value.replaceAll("[\\p{Cc}\\p{Cf}\\u2028\\u2029']", "_");
        return cleaned.length() > MAX_LENGTH ? cleaned.substring(0, MAX_LENGTH) + "…" : cleaned;
    }
}
