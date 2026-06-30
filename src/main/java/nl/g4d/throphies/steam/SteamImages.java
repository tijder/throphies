package nl.g4d.throphies.steam;

import nl.g4d.throphies.model.Images;

import java.net.HttpURLConnection;
import java.net.URI;
import java.util.stream.IntStream;

/**
 * Resolves Steam artwork URLs for an app id from Steam's public CDN (no API key).
 * <p>
 * Not every title has every asset — older or indie games often lack the modern
 * {@code library_*} cover/hero/logo and only have a header/capsule. To avoid
 * emitting dead URLs, each candidate is verified with a HEAD request and only
 * included when it actually exists. The four checks run in parallel so this adds
 * little latency per game.
 */
final class SteamImages {

    private static final String BASE = "https://cdn.cloudflare.steamstatic.com/steam/apps/";

    private SteamImages() {
    }

    /** Returns the verified artwork for {@code appId}, or null if none exists. */
    static Images forApp(long appId) {
        String base = BASE + appId + "/";
        // index 0=cover, 1=background, 2=logo, 3=header
        String[] candidates = {
                base + "library_600x900.jpg",
                base + "library_hero.jpg",
                base + "logo.png",
                base + "header.jpg"
        };
        String[] valid = new String[candidates.length];
        IntStream.range(0, candidates.length).parallel().forEach(i -> {
            if (exists(candidates[i])) {
                valid[i] = candidates[i];
            }
        });

        if (valid[0] == null && valid[1] == null && valid[2] == null && valid[3] == null) {
            return null;
        }
        return new Images(valid[0], valid[1], valid[2], valid[3]);
    }

    /** True when a HEAD request for {@code url} returns 200. */
    private static boolean exists(String url) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) URI.create(url).toURL().openConnection();
            conn.setRequestMethod("HEAD");
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0");
            return conn.getResponseCode() == 200;
        } catch (Exception e) {
            return false;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }
}
