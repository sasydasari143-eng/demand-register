package com.example.demandregistersearch;

import java.net.URI;

final class JalasiriRoute {
    private static final String EPANCHAYAT_HOST = "epanchayat.telangana.gov.in";
    private static final String GPM_HOST = "tgprepanchayat.telangana.gov.in";

    private JalasiriRoute() {}

    static boolean allowed(String url) {
        if (url == null) return false;
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException malformed) {
            return false;
        }
        if (!"https".equalsIgnoreCase(uri.getScheme())) return false;
        if (uri.getUserInfo() != null) return false;
        int port = uri.getPort();
        if (port != -1 && port != 443) return false;
        String host = uri.getHost();
        return EPANCHAYAT_HOST.equalsIgnoreCase(host) || GPM_HOST.equalsIgnoreCase(host);
    }

    static boolean isGpmHost(String url) {
        if (!allowed(url)) return false;
        return GPM_HOST.equalsIgnoreCase(URI.create(url).getHost());
    }
}
