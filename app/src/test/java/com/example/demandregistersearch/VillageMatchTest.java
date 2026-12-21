package com.example.demandregistersearch;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.LinkedHashMap;
import java.util.Map;

public class VillageMatchTest {
    @Test public void usesMandalCandidatesAndRechecksSavedChoice() throws Exception {
        Map<String,String> names = new LinkedHashMap<>();
        names.put("1706002", "CHINTAL LAKSHMAPUR");
        names.put("1706024", "MAKTHA LAKSHMAPUR");
        assertEquals("1706024", VillageMatch.resolve(names, "M. Lakshmapur", ""));
        assertEquals("1706024", VillageMatch.resolve(names, "ఎం లక్ష్మాపూర్", ""));
        assertEquals(2, VillageMatch.candidates(names, "Laxmapur").size());
        names.put("3", "M. Lakshmapur");
        try {
            VillageMatch.resolve(names, "M. Lakshmapur", "");
            fail("An exact name must not hide another candidate");
        } catch (VillageMatch.Ambiguous expected) {
            assertEquals(2, expected.options.size());
        }
        String saved = VillageMatch.token("3", "M. Lakshmapur");
        assertEquals("3", VillageMatch.resolve(names, "M. Lakshmapur", saved));
        names.put("3", "Other");
        assertEquals("1706024", VillageMatch.resolve(names, "M. Lakshmapur", saved));
        names.clear();
        names.put("1", "Makthalakshmapur");
        assertEquals("1", VillageMatch.resolve(names, "Lakshmapur", ""));
        names.clear();
        names.put("1", "Lakshmapur");
        assertEquals("1", VillageMatch.resolve(names, "M. Lakshmapur", ""));
        assertFalse(VillageMatch.matches("M. Lakshmapur", "Chintal Lakshmapur"));
        assertFalse(VillageMatch.matches("Rampur", "Srirampur"));
    }
}
