package nl.g4d.throphies.steam;

import java.util.Locale;
import java.util.Map;

/**
 * Maps ISO 639-1 language codes (e.g. {@code "nl"}) to the API language names
 * Steam expects in its {@code l=} parameter (e.g. {@code "dutch"}). Unknown codes
 * are passed through unchanged, so a caller may also supply a Steam name directly.
 */
final class SteamLanguages {

    private static final Map<String, String> TO_STEAM = Map.ofEntries(
            Map.entry("en", "english"), Map.entry("nl", "dutch"), Map.entry("de", "german"),
            Map.entry("fr", "french"), Map.entry("it", "italian"), Map.entry("es", "spanish"),
            Map.entry("pt", "portuguese"), Map.entry("ru", "russian"), Map.entry("pl", "polish"),
            Map.entry("ja", "japanese"), Map.entry("ko", "koreana"), Map.entry("zh", "schinese"),
            Map.entry("sv", "swedish"), Map.entry("da", "danish"), Map.entry("fi", "finnish"),
            Map.entry("no", "norwegian"), Map.entry("cs", "czech"), Map.entry("hu", "hungarian"),
            Map.entry("el", "greek"), Map.entry("tr", "turkish"), Map.entry("th", "thai"),
            Map.entry("uk", "ukrainian"), Map.entry("vi", "vietnamese"), Map.entry("ro", "romanian"),
            Map.entry("bg", "bulgarian"));

    private SteamLanguages() {
    }

    /** Steam API language name for {@code code}; the input itself if not recognized. */
    static String toSteam(String code) {
        if (code == null) {
            return "english";
        }
        return TO_STEAM.getOrDefault(code.toLowerCase(Locale.ROOT), code);
    }
}
