package com.example.demandregistersearch;

import java.io.IOException;
import java.text.Normalizer;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Only use with the village list of an already verified mandal. */
final class VillageMatch {
    private VillageMatch() {}

    private static String words(String name) {
        return Normalizer.normalize(name, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT)
                .replace("లక్ష్మాపూర్", "lakshmapur").replace("లక్ష్మాపుర్", "lakshmapur")
                .replace("మక్తా", "maktha").replace("మక్త", "maktha").replace("ఎం", "m")
                .replace("laxm", "lakshm").replace("makhta", "maktha").replace("makta", "maktha")
                .replaceAll("[^\\p{L}\\p{M}\\p{N}]+", " ").trim();
    }

    private static String[] parts(String value) {
        int space = value.indexOf(' ');
        if (space > 0) return new String[]{value.substring(0, space), value.substring(space + 1).replace(" ", "")};
        if (value.startsWith("maktha") && value.length() > 6)
            return new String[]{"maktha", value.substring(6)};
        return new String[]{"", value};
    }

    static boolean matches(String profile, String official) {
        String left = words(profile), right = words(official);
        if (left.isEmpty() || right.isEmpty()) return false;
        if (left.replace(" ", "").equals(right.replace(" ", ""))) return true;
        String[] a = parts(left), b = parts(right);
        if (!a[1].equals(b[1])) return expanded(a, right) || expanded(b, left);
        return a[0].isEmpty() || b[0].isEmpty() || a[0].equals(b[0])
                || (a[0].length() == 1 && b[0].startsWith(a[0]))
                || (b[0].length() == 1 && a[0].startsWith(b[0]));
    }

    private static boolean expanded(String[] abbreviated, String other) {
        return abbreviated[0].length() == 1 && abbreviated[1].length() >= 4
                && !other.contains(" ") && other.startsWith(abbreviated[0])
                && other.endsWith(abbreviated[1]) && other.length() > abbreviated[1].length();
    }

    static Map<String,String> candidates(Map<String,String> options, String profile) {
        Map<String,String> result = new LinkedHashMap<>();
        for (Map.Entry<String,String> entry : options.entrySet())
            if (matches(profile, entry.getValue())) result.put(entry.getKey(), entry.getValue());
        return result;
    }

    static String token(String id, String name) { return id + "\n" + name; }

    // Registration villages may have a different official name from their GP.
    static String registrationVillage(Map<String,String> villages, String profile, String saved) {
        for (Map.Entry<String,String> village : villages.entrySet()) {
            if (token(village.getKey(), village.getValue()).equals(saved)) return village.getKey();
        }
        Map<String,String> matches = candidates(villages, profile);
        return matches.size() == 1 ? matches.keySet().iterator().next() : null;
    }

    static String resolve(Map<String,String> options, String profile, String saved) throws IOException {
        Map<String,String> matches = candidates(options, profile);
        if (matches.isEmpty()) throw new IOException("ఈ మండలంలో సరిపోలిన గ్రామం లేదు: " + profile);
        if (matches.size() == 1) return matches.keySet().iterator().next();
        for (Map.Entry<String,String> entry : matches.entrySet())
            if (token(entry.getKey(), entry.getValue()).equals(saved)) return entry.getKey();
        throw new Ambiguous(matches);
    }

    static final class Ambiguous extends IOException {
        private static final long serialVersionUID = 1L;
        final Map<String,String> options;
        Ambiguous(Map<String,String> options) {
            super("ఒకటి కంటే ఎక్కువ గ్రామాలు సరిపోలాయి. సరైన గ్రామాన్ని ఎంచుకోండి.");
            this.options = options;
        }
    }
}
