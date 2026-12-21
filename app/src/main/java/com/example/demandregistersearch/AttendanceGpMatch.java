package com.example.demandregistersearch;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class AttendanceGpMatch {
    private AttendanceGpMatch() {}

    static String normalize(String name) {
        return Normalizer.normalize(name, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L}\\p{M}\\p{N}]", "");
    }

    private static String base(String name) {
        return normalize(name.trim().replaceFirst("(?iu)(?:\\s*\\([a-z]\\)|[\\s\\-–—]+[a-z])$", ""));
    }

    static List<String> candidates(String profile, List<String> names) {
        List<String> matches = new ArrayList<>();
        String expected = base(profile);
        if (expected.isEmpty()) return matches;
        for (String name : names) {
            if (expected.equals(base(name)) || VillageMatch.matches(profile, name)) matches.add(name);
        }
        return matches;
    }
}
