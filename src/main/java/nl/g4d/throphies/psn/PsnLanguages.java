package nl.g4d.throphies.psn;

import java.util.Locale;
import java.util.Map;

/**
 * Maps short ISO 639-1 language codes (e.g. {@code "nl"}) to the full BCP-47
 * locales PSN expects in its {@code Accept-Language} header (e.g. {@code "nl-NL"}).
 * <p>
 * PSN ignores a bare language subtag and falls back to English, so the region is
 * required. A code that already contains a region ({@code "pt-BR"}) is passed
 * through; an unknown short code falls back to {@code lang-LANG}.
 */
final class PsnLanguages {

    private static final Map<String, String> TO_LOCALE = Map.ofEntries(
            Map.entry("en", "en-US"), Map.entry("nl", "nl-NL"), Map.entry("de", "de-DE"),
            Map.entry("fr", "fr-FR"), Map.entry("it", "it-IT"), Map.entry("es", "es-ES"),
            Map.entry("pt", "pt-PT"), Map.entry("ru", "ru-RU"), Map.entry("pl", "pl-PL"),
            Map.entry("ja", "ja-JP"), Map.entry("ko", "ko-KR"), Map.entry("zh", "zh-Hant"),
            Map.entry("sv", "sv-SE"), Map.entry("da", "da-DK"), Map.entry("fi", "fi-FI"),
            Map.entry("no", "no-NO"), Map.entry("tr", "tr-TR"), Map.entry("el", "el-GR"),
            Map.entry("pt-br", "pt-BR"));

    private PsnLanguages() {
    }

    /** PSN locale for {@code code} (e.g. "nl" -> "nl-NL"); best-effort for unknowns. */
    static String toLocale(String code) {
        if (code == null) {
            return "en-US";
        }
        String key = code.toLowerCase(Locale.ROOT);
        String mapped = TO_LOCALE.get(key);
        if (mapped != null) {
            return mapped;
        }
        // Already a full locale (has a region), or guess lang-LANG.
        return code.contains("-") ? code : key + "-" + key.toUpperCase(Locale.ROOT);
    }
}
