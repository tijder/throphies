package nl.g4d.throphies.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A localized text value: one string per language code (e.g. {@code {"en": "...",
 * "nl": "..."}}). Serialised directly as that map thanks to {@link JsonValue}, so
 * a trophy name renders as {@code "name": { "en": "...", "nl": "..." }}.
 *
 * <p>Always a map, even for a single language (deliberate, for a uniform shape).
 * Use {@link #ofOrNull} when building so an empty value collapses to {@code null}
 * and is omitted from the output rather than emitted as {@code {}}.
 */
public record Localized(@JsonValue Map<String, String> values) {

    public Localized {
        values = values == null ? Map.of() : values;
    }

    /** Jackson factory for round-tripping a {@code {lang: text}} object. */
    @JsonCreator
    public static Localized of(Map<String, String> values) {
        return new Localized(values == null ? Map.of() : new LinkedHashMap<>(values));
    }

    /** Single-language convenience: {@code {lang: text}}, or null if either is null. */
    public static Localized of(String lang, String text) {
        return (lang == null || text == null) ? null : new Localized(Map.of(lang, text));
    }

    /** Builds a {@code Localized}, dropping null entries; returns null if nothing remains. */
    public static Localized ofOrNull(Map<String, String> values) {
        if (values == null || values.isEmpty()) {
            return null;
        }
        Map<String, String> clean = new LinkedHashMap<>();
        values.forEach((k, v) -> {
            if (v != null) {
                clean.put(k, v);
            }
        });
        return clean.isEmpty() ? null : new Localized(clean);
    }

    /** Text for {@code lang}, or null if absent. */
    public String get(String lang) {
        return values.get(lang);
    }

    /** True when a non-null text exists for {@code lang}. */
    public boolean has(String lang) {
        return values.get(lang) != null;
    }

    /**
     * First text following the preferred-language {@code order}, falling back to
     * any present value, or null when empty. Used to pick a single canonical
     * string (for match keys, titles, sorting).
     */
    public String canonical(List<String> order) {
        if (order != null) {
            for (String lang : order) {
                String v = values.get(lang);
                if (v != null) {
                    return v;
                }
            }
        }
        return values.values().stream().findFirst().orElse(null);
    }
}
