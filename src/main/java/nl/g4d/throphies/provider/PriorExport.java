package nl.g4d.throphies.provider;

import nl.g4d.throphies.model.Images;
import nl.g4d.throphies.model.Localized;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A previously written export, loaded so a re-run can reuse work instead of
 * re-fetching it:
 * <ul>
 *   <li><b>localized texts</b> — for a (game, language) already present, the trophy
 *       names/descriptions are reused and that language is not requested again;</li>
 *   <li><b>Steam artwork</b> — already-verified image URLs are reused rather than
 *       re-checked over the network.</li>
 * </ul>
 *
 * <p>Both export shapes are understood: the per-platform {@code games[].trophies[]}
 * and the merged {@code games[].sources[].trophies[]}. Entries are keyed by
 * {@code "platform:gameId"}. Texts in the old plain-string (non-localized) format
 * are ignored — they carry no language tag, so that game simply re-fetches once.
 */
public final class PriorExport {

    /** One cached game: its (canonical) name, trophies by id, and Steam artwork. */
    public record CachedGame(Localized name, Map<String, CachedTrophy> trophiesById, Images images) {
    }

    /**
     * One cached trophy's reusable fields: localized texts plus the
     * language-independent {@code type}/{@code iconUrl} (so a full-cache re-run,
     * which fetches no definitions, can still fill them).
     */
    public record CachedTrophy(Localized name, Localized description, String type, String iconUrl) {
    }

    private final Map<String, CachedGame> games;

    private PriorExport(Map<String, CachedGame> games) {
        this.games = games;
    }

    public static PriorExport empty() {
        return new PriorExport(Map.of());
    }

    /** Test/seam factory from already-built cached games (keyed "platform:gameId"). */
    public static PriorExport of(Map<String, CachedGame> games) {
        return new PriorExport(new HashMap<>(games));
    }

    /** Loads {@code file} if it exists; any parse error yields an empty cache. */
    public static PriorExport load(Path file) {
        if (file == null || !Files.exists(file)) {
            return empty();
        }
        try {
            JsonNode root = new JsonMapper().readTree(Files.readString(file));
            Map<String, CachedGame> games = new HashMap<>();
            String exportPlatform = root.path("platform").asString(null);
            for (JsonNode game : root.path("games")) {
                JsonNode sources = game.get("sources");
                if (sources != null && sources.isArray()) {
                    for (JsonNode src : sources) {
                        add(games, src.path("platform").asString(null), src, src.get("images"));
                    }
                } else if (exportPlatform != null) {
                    add(games, exportPlatform, game, game.get("images"));
                }
            }
            return new PriorExport(games);
        } catch (Exception e) {
            return empty();
        }
    }

    private static void add(Map<String, CachedGame> games, String platform, JsonNode node, JsonNode imagesNode) {
        if (platform == null) {
            return;
        }
        String id = node.path("id").asString(null);
        if (id == null) {
            return;
        }
        Map<String, CachedTrophy> trophies = new HashMap<>();
        for (JsonNode t : node.path("trophies")) {
            String tid = t.path("id").asString(null);
            if (tid != null) {
                trophies.put(tid, new CachedTrophy(localized(t.get("name")), localized(t.get("description")),
                        text(t, "type"), text(t, "iconUrl")));
            }
        }
        games.put(platform + ":" + id, new CachedGame(localized(node.get("name")), trophies, images(imagesNode)));
    }

    /** True when this cache holds nothing. */
    public boolean isEmpty() {
        return games.isEmpty();
    }

    /** Number of cached games (for progress messages). */
    public int size() {
        return games.size();
    }

    /**
     * The languages already fully present for a game: a language counts only when
     * <em>every</em> currently-known trophy id has a cached name in it, so a newly
     * added trophy forces that language to be re-fetched.
     */
    public Set<String> presentLanguages(String platform, String id, Collection<String> trophyIds, List<String> requested) {
        CachedGame g = games.get(platform + ":" + id);
        if (g == null || g.trophiesById().isEmpty() || trophyIds.isEmpty()) {
            return Set.of();
        }
        Set<String> present = new LinkedHashSet<>();
        for (String lang : requested) {
            boolean all = true;
            for (String tid : trophyIds) {
                CachedTrophy ct = g.trophiesById().get(tid);
                if (ct == null || ct.name() == null || !ct.name().has(lang)) {
                    all = false;
                    break;
                }
            }
            if (all) {
                present.add(lang);
            }
        }
        return present;
    }

    /** Cached texts for one trophy, or null if not cached. */
    public CachedTrophy trophy(String platform, String id, String trophyId) {
        CachedGame g = games.get(platform + ":" + id);
        return g == null ? null : g.trophiesById().get(trophyId);
    }

    /** Cached (canonical) game name, or null. */
    public Localized gameName(String platform, String id) {
        CachedGame g = games.get(platform + ":" + id);
        return g == null ? null : g.name();
    }

    /** Cached Steam artwork for a game, or null. */
    public Images images(String platform, String id) {
        CachedGame g = games.get(platform + ":" + id);
        return g == null ? null : g.images();
    }

    private static Localized localized(JsonNode node) {
        if (node == null || node.isNull() || !node.isObject()) {
            return null; // missing, or old plain-string format (unknown language)
        }
        Map<String, String> m = new HashMap<>();
        node.properties().forEach(e -> {
            JsonNode v = e.getValue();
            if (v != null && !v.isNull() && v.isValueNode()) {
                m.put(e.getKey(), v.asString());
            }
        });
        return Localized.ofOrNull(m);
    }

    private static Images images(JsonNode img) {
        if (img == null || img.isNull() || img.isEmpty()) {
            return null;
        }
        return new Images(text(img, "cover"), text(img, "background"), text(img, "logo"), text(img, "header"));
    }

    private static String text(JsonNode node, String field) {
        JsonNode v = node.get(field);
        return (v == null || v.isNull()) ? null : v.asString();
    }
}
