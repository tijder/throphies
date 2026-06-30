package nl.g4d.throphies.steam;

import nl.g4d.throphies.model.Game;
import nl.g4d.throphies.model.Images;
import nl.g4d.throphies.model.Localized;
import nl.g4d.throphies.model.Trophy;
import nl.g4d.throphies.model.TrophyExport;
import nl.g4d.throphies.provider.AuthConfig;
import nl.g4d.throphies.provider.FetchOptions;
import nl.g4d.throphies.provider.PriorExport;
import nl.g4d.throphies.provider.TrophyProvider;
import nl.g4d.throphies.steam.SteamAchievementsHtmlParser.ParsedAchievement;
import feign.Feign;
import feign.FeignException;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Downloads Steam achievements. Two modes:
 * <ul>
 *   <li><b>cookie</b> (keyless): the {@code steamLoginSecure} session cookie. The
 *       game list comes from the Web API authenticated with the cookie's access
 *       token, and each game's achievements are scraped from the server-rendered
 *       community page — exactly what the browser shows. Works on a private profile.</li>
 *   <li><b>API key</b>: a developer key plus a SteamID64/vanity, via the official
 *       Web API.</li>
 * </ul>
 *
 * <p>Per-user state is fetched once (it is language-independent); localized texts
 * are fetched once per requested language, but only for languages not already
 * present in {@link FetchOptions#prior()}. In cookie mode the canonical-language
 * page is always scraped (it carries the unlock state); extra languages join onto
 * it by icon URL. Steam artwork is reused from {@code prior} when available.
 */
@Component
public class SteamProvider implements TrophyProvider {

    private final SteamWebApiClient client;
    private final SteamCommunityClient community;
    private final JsonMapper mapper = new JsonMapper();

    public SteamProvider() {
        this.client = Feign.builder()
                .target(SteamWebApiClient.class, "https://api.steampowered.com");
        this.community = Feign.builder()
                .target(SteamCommunityClient.class, "https://steamcommunity.com");
    }

    @Override
    public String platform() {
        return "steam";
    }

    @Override
    public TrophyExport fetch(AuthConfig auth, FetchOptions opts) {
        String cookie = auth.get("cookie");
        if (cookie != null) {
            return fetchViaCookie(cookie, auth.get("steamId"), opts);
        }
        return fetchViaApiKey(auth.require("apiKey"), auth.require("steamId"), opts);
    }

    /** Verified artwork for an app, reused from a previous run when present. */
    private Images resolveImages(long appId, PriorExport prior) {
        Images cached = prior.images(platform(), String.valueOf(appId));
        return cached != null ? cached : SteamImages.forApp(appId);
    }

    /** True for a game worth fetching: has achievement stats and was actually played. */
    private static boolean isPlayed(JsonNode g) {
        return g.path("has_community_visible_stats").asBoolean(false)
                && g.path("playtime_forever").asLong(0) > 0;
    }

    // ---- Cookie (keyless) mode ----------------------------------------------

    private TrophyExport fetchViaCookie(String cookie, String steamIdOption, FetchOptions opts) {
        // steamLoginSecure is "{steamid}||{accessToken}" (|| may be url-encoded).
        String decoded = cookie.replace("%7C", "|");
        int sep = decoded.indexOf("||");
        String token = sep > 0 ? decoded.substring(sep + 2) : decoded;
        String steamId = sep > 0 ? decoded.substring(0, sep) : steamIdOption;
        if (steamId == null || !steamId.matches("\\d{17}")) {
            throw new IllegalArgumentException("Could not determine SteamID from cookie; pass --steamid.");
        }

        List<String> languages = opts.languages();
        String canonical = opts.canonicalLanguage();
        PriorExport prior = opts.prior();

        JsonNode owned = mapper.readTree(client.getOwnedGamesWithToken(token, steamId)).path("response");
        List<Game> games = new ArrayList<>();
        int skipped = 0;
        for (JsonNode g : owned.path("games")) {
            // Only games with achievements that have actually been played: an
            // unplayed game has nothing earned and would just add a full set of
            // locked achievements (and one HTTP request) for no value.
            if (!isPlayed(g)) {
                continue;
            }
            long appId = g.path("appid").asLong();
            String appIdStr = String.valueOf(appId);
            try {
                // Canonical-language page: carries the unlock state + dates + icons.
                List<ParsedAchievement> canon = SteamAchievementsHtmlParser.parse(
                        community.achievementsPage(steamId, appId, SteamLanguages.toSteam(canonical), cookie));
                if (canon.isEmpty()) {
                    continue;
                }
                List<String> trophyIds = canon.stream().map(ParsedAchievement::id).toList();
                Set<String> present = prior.presentLanguages(platform(), appIdStr, trophyIds, languages);

                // Extra languages: only those not equal to canonical and not cached.
                // The translated page lists the same achievements in the same order,
                // so they are joined by position (see translation()).
                Map<String, List<ParsedAchievement>> fetchedByLang = new LinkedHashMap<>();
                for (String lang : languages) {
                    if (lang.equals(canonical) || present.contains(lang)) {
                        continue;
                    }
                    fetchedByLang.put(lang, SteamAchievementsHtmlParser.parse(
                            community.achievementsPage(steamId, appId, SteamLanguages.toSteam(lang), cookie)));
                }

                List<Trophy> trophies = new ArrayList<>();
                for (int i = 0; i < canon.size(); i++) {
                    ParsedAchievement pa = canon.get(i);
                    PriorExport.CachedTrophy cached = prior.trophy(platform(), appIdStr, pa.id());
                    Map<String, String> names = new LinkedHashMap<>();
                    Map<String, String> descs = new LinkedHashMap<>();
                    for (String lang : languages) {
                        if (lang.equals(canonical)) {
                            putText(names, descs, lang, pa.name(), pa.description());
                        } else if (present.contains(lang) && cached != null) {
                            putIfPresent(names, lang, cached.name());
                            putIfPresent(descs, lang, cached.description());
                        } else {
                            ParsedAchievement other = translation(fetchedByLang.get(lang), i, canon.size(), pa.iconUrl());
                            if (other != null) {
                                putText(names, descs, lang, other.name(), other.description());
                            }
                        }
                    }
                    trophies.add(new Trophy(pa.id(), Localized.ofOrNull(names), Localized.ofOrNull(descs),
                            "achievement", null, pa.iconUrl(), pa.earned(), pa.earnedAt()));
                }

                Localized gameName = Localized.of(canonical, g.path("name").asString(null));
                games.add(new Game(appIdStr, gameName, "PC", null, null, resolveImages(appId, prior), trophies));
            } catch (Exception e) {
                skipped++;
            }
        }
        if (skipped > 0) {
            System.err.println("Note: skipped " + skipped + " game(s) whose achievements page failed to load.");
        }
        return new TrophyExport(platform(), new TrophyExport.User(steamId, null),
                Instant.now().toString(), opts.languages(), games);
    }

    // ---- API key mode -------------------------------------------------------

    private TrophyExport fetchViaApiKey(String key, String steamIdOrVanity, FetchOptions opts) {
        String steamId = resolveSteamId(key, steamIdOrVanity);

        JsonNode owned = mapper.readTree(client.getOwnedGames(key, steamId)).path("response");
        List<Game> games = new ArrayList<>();
        for (JsonNode g : owned.path("games")) {
            // Skip games with no achievement stats or that were never played: like
            // the cookie mode, this avoids up to three API calls per game that can
            // only yield a locked-only (or empty) set — thousands of calls on a
            // large library.
            if (!isPlayed(g)) {
                continue;
            }
            long appId = g.path("appid").asLong();
            Game game = fetchGame(key, steamId, appId, g.path("name").asString(null), opts);
            if (game != null) {
                games.add(game);
            }
        }

        TrophyExport.User user = new TrophyExport.User(steamId, null);
        return new TrophyExport(platform(), user, Instant.now().toString(), opts.languages(), games);
    }

    /** A 17-digit numeric value is already a SteamID64; otherwise resolve it. */
    private String resolveSteamId(String key, String idOrVanity) {
        if (idOrVanity.matches("\\d{17}")) {
            return idOrVanity;
        }
        JsonNode resp = mapper.readTree(client.resolveVanityUrl(key, idOrVanity)).path("response");
        if (resp.path("success").asInt() != 1) {
            throw new IllegalArgumentException("Could not resolve Steam vanity name: " + idOrVanity);
        }
        return resp.path("steamid").asString();
    }

    /** Returns the game with achievements, or null when it has none / is private. */
    private Game fetchGame(String key, String steamId, long appId, String name, FetchOptions opts) {
        JsonNode stats;
        try {
            stats = mapper.readTree(client.getPlayerAchievements(key, steamId, appId)).path("playerstats");
        } catch (FeignException e) {
            // 400 = game has no achievements; 403 = profile/stats private. Skip.
            return null;
        }
        if (!stats.path("success").asBoolean(false)) {
            return null;
        }
        JsonNode playerAchievements = stats.path("achievements");
        if (playerAchievements.isEmpty()) {
            return null;
        }

        String appIdStr = String.valueOf(appId);
        List<String> languages = opts.languages();
        String canonical = opts.canonicalLanguage();
        PriorExport prior = opts.prior();

        List<String> trophyIds = new ArrayList<>();
        for (JsonNode a : playerAchievements) {
            trophyIds.add(a.path("apiname").asString());
        }
        Set<String> present = prior.presentLanguages(platform(), appIdStr, trophyIds, languages);

        // Localized schema (display name/description/icon) per language not cached.
        Map<String, Map<String, JsonNode>> schemaByLang = new LinkedHashMap<>();
        for (String lang : languages) {
            if (!present.contains(lang)) {
                schemaByLang.put(lang, loadSchema(key, appId, SteamLanguages.toSteam(lang)));
            }
        }
        Map<String, Double> rarity = loadRarity(appId);

        List<Trophy> trophies = new ArrayList<>();
        for (JsonNode a : playerAchievements) {
            String apiName = a.path("apiname").asString();
            boolean earned = a.path("achieved").asInt() == 1;
            long unlock = a.path("unlocktime").asLong(0);
            PriorExport.CachedTrophy cached = prior.trophy(platform(), appIdStr, apiName);

            Map<String, String> names = new LinkedHashMap<>();
            Map<String, String> descs = new LinkedHashMap<>();
            JsonNode anyDef = null;
            for (String lang : languages) {
                if (present.contains(lang) && cached != null) {
                    putIfPresent(names, lang, cached.name());
                    putIfPresent(descs, lang, cached.description());
                    continue;
                }
                Map<String, JsonNode> schema = schemaByLang.get(lang);
                JsonNode def = schema == null ? null : schema.get(apiName);
                if (def != null) {
                    anyDef = def;
                    putText(names, descs, lang, def.path("displayName").asString(null),
                            def.path("description").asString(null));
                } else if (lang.equals(canonical)) {
                    // schema unavailable: fall back to the player-achievement fields.
                    putText(names, descs, lang, a.path("name").asString(null),
                            a.path("description").asString(null));
                }
            }

            String iconUrl = anyDef != null ? anyDef.path(earned ? "icon" : "icongray").asString(null)
                    : (cached != null ? cached.iconUrl() : null);

            trophies.add(new Trophy(
                    apiName,
                    Localized.ofOrNull(names),
                    Localized.ofOrNull(descs),
                    "achievement",
                    rarity.get(apiName),
                    iconUrl,
                    earned,
                    earned && unlock > 0 ? Instant.ofEpochSecond(unlock).toString() : null
            ));
        }

        Localized gameName = Localized.of(canonical, name);
        return new Game(appIdStr, gameName, "PC", null, null, resolveImages(appId, prior), trophies);
    }

    private Map<String, JsonNode> loadSchema(String key, long appId, String steamLang) {
        Map<String, JsonNode> schema = new HashMap<>();
        try {
            JsonNode achievements = mapper.readTree(client.getSchemaForGame(key, appId, steamLang))
                    .path("game").path("availableGameStats").path("achievements");
            for (JsonNode a : achievements) {
                schema.put(a.path("name").asString(), a);
            }
        } catch (FeignException ignored) {
            // schema unavailable -> fall back to player-achievement fields
        }
        return schema;
    }

    private Map<String, Double> loadRarity(long appId) {
        Map<String, Double> rarity = new HashMap<>();
        try {
            JsonNode achievements = mapper.readTree(client.getGlobalAchievementPercentages(appId))
                    .path("achievementpercentages").path("achievements");
            for (JsonNode a : achievements) {
                rarity.put(a.path("name").asString(), a.path("percent").asDouble());
            }
        } catch (FeignException ignored) {
            // global stats unavailable -> rarity stays null
        }
        return rarity;
    }

    /**
     * The translated achievement matching canonical position {@code index}. The
     * translated page lists achievements in the same order, so position is the
     * reliable join key; icon URL is only a fallback when the counts differ, and it
     * is unreliable on its own because tiered achievements can share an icon.
     */
    static ParsedAchievement translation(List<ParsedAchievement> page, int index, int canonSize, String iconUrl) {
        if (page == null) {
            return null;
        }
        if (page.size() == canonSize) {
            return page.get(index);
        }
        if (iconUrl != null) {
            for (ParsedAchievement pa : page) {
                if (iconUrl.equals(pa.iconUrl())) {
                    return pa;
                }
            }
        }
        return null;
    }

    private static void putText(Map<String, String> names, Map<String, String> descs,
                                String lang, String name, String description) {
        if (name != null) {
            names.put(lang, name);
        }
        if (description != null) {
            descs.put(lang, description);
        }
    }

    private static void putIfPresent(Map<String, String> target, String lang, Localized source) {
        if (source != null && source.has(lang)) {
            target.put(lang, source.get(lang));
        }
    }
}
