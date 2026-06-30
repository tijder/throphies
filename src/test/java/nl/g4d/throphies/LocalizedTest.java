package nl.g4d.throphies;

import nl.g4d.throphies.model.Localized;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LocalizedTest {

    @Test
    void canonicalFollowsPreferredOrderThenFallsBack() {
        Localized l = Localized.of(Map.of("nl", "Nederlands", "de", "Deutsch"));

        assertEquals("Nederlands", l.canonical(List.of("en", "nl", "de"))); // first present wins
        assertNotNull(l.canonical(List.of("en")));                           // none preferred -> any
        assertNull(Localized.of(Map.of()).canonical(List.of("en")));        // empty -> null
    }

    @Test
    void ofOrNullDropsNullsAndEmpties() {
        assertNull(Localized.ofOrNull(null));
        assertNull(Localized.ofOrNull(Map.of()));

        Map<String, String> m = new HashMap<>();
        m.put("en", "x");
        m.put("nl", null);
        Localized l = Localized.ofOrNull(m);

        assertNotNull(l);
        assertTrue(l.has("en"));
        assertFalse(l.has("nl")); // null entry dropped
        assertNull(Localized.ofOrNull(java.util.Collections.singletonMap("en", null)));
    }

    @Test
    void singleLanguageFactoryIsNullSafe() {
        assertNull(Localized.of("en", null));
        assertNull(Localized.of(null, "x"));
        assertEquals("x", Localized.of("en", "x").get("en"));
    }
}
