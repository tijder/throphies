package nl.g4d.throphies.provider;

import java.util.Map;

/**
 * Loosely-typed bag of auth/config values handed to a {@link TrophyProvider}.
 * <p>
 * The CLI fills this from command-line arguments, falling back to environment
 * variables, so secrets need not appear in shell history. Each provider reads
 * the keys it understands (e.g. PSN reads {@code npsso}, Steam reads
 * {@code apiKey} and {@code steamId}).
 */
public record AuthConfig(Map<String, String> values) {

    /** Returns the value for {@code key}, or {@code null} if absent/blank. */
    public String get(String key) {
        String v = values.get(key);
        return (v == null || v.isBlank()) ? null : v;
    }

    /** Returns the value for {@code key} or throws if missing. */
    public String require(String key) {
        String v = get(key);
        if (v == null) {
            throw new IllegalArgumentException("Missing required auth value: " + key);
        }
        return v;
    }

    /** Returns the value for {@code key}, or {@code fallback} if absent. */
    public String getOrDefault(String key, String fallback) {
        String v = get(key);
        return v == null ? fallback : v;
    }
}
