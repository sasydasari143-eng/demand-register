package com.example.demandregistersearch;

import java.net.URI;
import java.util.Locale;

final class EpanchayatNavHelper {
    private EpanchayatNavHelper() {}

    static boolean requiresSecondaryLogin(String label) {
        if (label == null) return false;
        String key = label.trim().toLowerCase(Locale.ROOT);
        return key.contains("house tax new")
                || key.contains("egramswaraj")
                || key.contains("gp monitoring new");
    }

    static boolean matchesSearch(String text, String query) {
        if (query == null || query.trim().isEmpty()) return true;
        if (text == null) return false;
        return text.toLowerCase(Locale.ROOT).contains(query.trim().toLowerCase(Locale.ROOT));
    }

    static String resolveSafeUrl(String baseUrl, String href) {
        if (href == null) return "";
        String trimmed = href.trim();
        if (trimmed.isEmpty() || "#".equals(trimmed)
                || trimmed.toLowerCase(Locale.ROOT).startsWith("javascript:")) {
            return "";
        }
        try {
            URI resolved = (baseUrl != null && !baseUrl.isEmpty())
                    ? URI.create(baseUrl).resolve(trimmed)
                    : URI.create(trimmed);
            String result = resolved.toString();
            return JalasiriRoute.allowed(result) ? result : "";
        } catch (IllegalArgumentException malformed) {
            return "";
        }
    }
}
