package nl.g4d.throphies;

import java.util.Locale;
import java.util.Map;

/**
 * Computes a normalized match key for a game title so the same game can be
 * grouped across providers (and across re-releases on the same platform).
 *
 * <p>Cosmetic edition suffixes are stripped so e.g. "Sleeping Dogs" and
 * "Sleeping Dogs: Definitive Edition" collapse to the same key, while genuine
 * sequels stay distinct (Roman numerals are normalized to digits, so "II" and
 * "2" match but "Portal" and "Portal 2" do not). The word "Remake" is left
 * intact on purpose, so a remake is not merged with the original.
 *
 * <p>Caveat: a standalone letter that happens to be a Roman numeral is always
 * converted, so "Mega Man X" normalizes to "mega man 10" even though the "X" is
 * a name, not a numeral. This is rare and intentionally not special-cased — the
 * single-letter numerals it gets right ("Civilization V", "Final Fantasy X")
 * outnumber the exceptions, which can be corrected with an alias override.
 */
public final class GameMatcher {

    private static final Map<String, String> ROMAN = Map.ofEntries(
            Map.entry("ii", "2"), Map.entry("iii", "3"), Map.entry("iv", "4"),
            Map.entry("v", "5"), Map.entry("vi", "6"), Map.entry("vii", "7"),
            Map.entry("viii", "8"), Map.entry("ix", "9"), Map.entry("x", "10"),
            Map.entry("xi", "11"), Map.entry("xii", "12"), Map.entry("xiii", "13"));

    private static final String EDITION_QUALIFIERS =
            "game of the year|goty|definitive|complete|deluxe|ultimate|enhanced|gold|"
                    + "legendary|standard|special|anniversary|collector'?s|premium|royal|reloaded";

    private GameMatcher() {
    }

    /** Returns the normalized grouping key for {@code name} (never null). */
    public static String normalize(String name) {
        if (name == null) {
            return "";
        }
        String s = name.toLowerCase(Locale.ROOT).replace('’', '\'');
        s = s.replaceAll("[™®©]", " ");          // ™ ® ©
        s = s.replace("&", " and ");
        s = s.replaceAll("\\b(?:" + EDITION_QUALIFIERS + ")\\s+edition\\b", " ");
        s = s.replaceAll("\\bgoty\\b", " ");
        s = s.replaceAll("\\bremaster(?:ed)?\\b", " ");
        s = s.replaceAll("\\bdirector'?s\\s+cut\\b", " ");
        s = s.replaceAll("[^a-z0-9]+", " ").trim();

        // Normalize standalone Roman numerals to digits, token by token.
        if (s.isEmpty()) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        for (String token : s.split(" ")) {
            out.append(ROMAN.getOrDefault(token, token)).append(' ');
        }
        return out.toString().trim();
    }
}
