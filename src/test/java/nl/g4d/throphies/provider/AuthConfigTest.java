package nl.g4d.throphies.provider;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthConfigTest {

    @Test
    void blankAndMissingValuesAreTreatedAsAbsent() {
        Map<String, String> values = new HashMap<>();
        values.put("present", "x");
        values.put("blank", "   ");
        AuthConfig auth = new AuthConfig(values);

        assertEquals("x", auth.get("present"));
        assertNull(auth.get("blank"));
        assertNull(auth.get("missing"));
    }

    @Test
    void requireThrowsOnAbsentOrBlank() {
        AuthConfig auth = new AuthConfig(Map.of("blank", " "));

        IllegalArgumentException blank = assertThrows(IllegalArgumentException.class, () -> auth.require("blank"));
        assertTrue(blank.getMessage().contains("blank"), blank.getMessage());
        assertThrows(IllegalArgumentException.class, () -> auth.require("missing"));
    }

    @Test
    void getOrDefaultFallsBackWhenAbsent() {
        AuthConfig auth = new AuthConfig(Map.of("a", "1"));

        assertEquals("1", auth.getOrDefault("a", "fallback"));
        assertEquals("fallback", auth.getOrDefault("b", "fallback"));
    }
}
