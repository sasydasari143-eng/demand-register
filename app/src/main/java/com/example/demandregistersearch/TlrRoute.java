package com.example.demandregistersearch;

import java.net.URI;
import java.net.URLDecoder;
import java.util.Locale;

final class TlrRoute {
    private static final String HOST = "epanchayat.telangana.gov.in";

    private TlrRoute() {}

    static boolean official(String url) {
        URI uri = parse(url);
        return uri != null && "https".equalsIgnoreCase(uri.getScheme())
                && HOST.equalsIgnoreCase(uri.getHost()) && uri.getUserInfo() == null
                && (uri.getPort() == -1 || uri.getPort() == 443);
    }

    static boolean dashboard(String url) {
        return dashboard(url, "TLR");
    }

    static boolean dashboard(String url, String service) {
        if (!official(url)) return false;
        URI uri = parse(url);
        return "/DashboradC".equalsIgnoreCase(uri.getPath())
                && service.equalsIgnoreCase(parameter(uri, "servtype"));
    }

    static boolean matchesStage(String url, int stage, String district, String mandal, String village) {
        return matchesStage(url, stage, district, mandal, village, "TLR");
    }

    static boolean matchesStage(String url, int stage, String district, String mandal, String village, String service) {
        if (stage == 1) return dashboard(url, service);
        if (stage == 4) return matchesReport(url, district, mandal, village, service);
        if (!official(url) || (stage != 2 && stage != 3)) return false;
        URI uri = parse(url);
        String[] path = uri.getPath().split("/", -1);
        if (path.length != 7 || !service.equalsIgnoreCase(path[2]) || !path[3].matches("[0-9]+")) return false;
        if (stage == 2) return "DashboradM".equalsIgnoreCase(path[1]) && same(district, path[4]);
        return "DashboradG".equalsIgnoreCase(path[1]) && same(mandal, path[4])
                && same(district, parameter(uri, "dist_name"));
    }

    static boolean matchesReport(String url, String district, String mandal, String village) {
        return matchesReport(url, district, mandal, village, "TLR");
    }

    private static boolean matchesReport(String url, String district, String mandal, String village, String service) {
        if (!official(url)) return false;
        URI uri = parse(url);
        String[] path = uri.getPath().split("/", -1);
        return path.length == 7 && "DashboradP".equalsIgnoreCase(path[1])
                && service.equalsIgnoreCase(path[2]) && path[3].matches("[0-9]+")
                && same(village, path[4]) && same(district, parameter(uri, "dist_name"))
                && same(mandal, parameter(uri, "mand_name"));
    }

    static boolean same(String expected, String actual) {
        return actual != null && !key(expected).isEmpty() && key(expected).equals(key(actual));
    }

    static String key(String text) {
        return text.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{M}\\p{N}]", "");
    }

    private static String parameter(URI uri, String name) {
        String query = uri.getRawQuery();
        if (query == null) return null;
        String result = null;
        for (String entry : query.split("&")) {
            String[] pair = entry.split("=", 2);
            if (!name.equals(pair[0])) continue;
            if (result != null || pair.length != 2) return null;
            try {
                result = URLDecoder.decode(pair[1], "UTF-8");
            } catch (Exception malformed) {
                return null;
            }
        }
        return result;
    }

    private static URI parse(String url) {
        if (url == null) return null;
        try {
            return URI.create(url);
        } catch (IllegalArgumentException malformed) {
            return null;
        }
    }
}
