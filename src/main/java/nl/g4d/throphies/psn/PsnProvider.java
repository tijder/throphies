package nl.g4d.throphies.psn;

import nl.g4d.throphies.SonyAuthService;
import nl.g4d.throphies.model.Game;
import nl.g4d.throphies.model.Localized;
import nl.g4d.throphies.model.Trophy;
import nl.g4d.throphies.model.TrophyExport;
import nl.g4d.throphies.provider.AuthConfig;
import nl.g4d.throphies.provider.FetchOptions;
import nl.g4d.throphies.provider.PriorExport;
import nl.g4d.throphies.provider.TrophyProvider;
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
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Downloads PlayStation Network trophies. Auth uses an {@code npsso} cookie
 * exchanged for a Bearer token via {@link SonyAuthService}; trophies are fetched
 * from {@link SonyTrophyClient} and mapped to the unified export format.
 *
 * <p>Per-user earned state is fetched once (it is language-independent); trophy
 * definitions (names/descriptions) are fetched once per requested language, but
 * only for languages not already present in {@link FetchOptions#prior()}. Game
 * titles are localized in the canonical language only.
 */
@Component
public class PsnProvider implements TrophyProvider {

    private static final int PAGE_SIZE = 100;

    private final SonyAuthService authService;
    private final SonyTrophyClient client;
    private final JsonMapper mapper = new JsonMapper();

    public PsnProvider(SonyAuthService authService) {
        this.authService = authService;
        this.client = Feign.builder()
                .target(SonyTrophyClient.class, "https://m.np.playstation.com");
    }

    @Override
    public String platform() {
        return "psn";
    }

    @Override
    public TrophyExport fetch(AuthConfig auth, FetchOptions opts) throws Exception {
        String npsso = auth.require("npsso");
        String accountId = auth.getOrDefault("accountId", "me");
        String canonical = opts.canonicalLanguage();

        String token = authService.getAuthenticationToken(npsso);

        // If the trophy-definition endpoint ever starts refusing requests, stop
        // retrying it for the remaining titles and fall back to earned-only data.
        AtomicBoolean definitionsBlocked = new AtomicBoolean(false);
        int skipped = 0;

        List<Game> games = new ArrayList<>();
        int offset = 0;
        while (true) {
            JsonNode page = mapper.readTree(
                    client.trophyTitles(accountId, PAGE_SIZE, offset, PsnLanguages.toLocale(canonical), token));
            for (JsonNode title : page.path("trophyTitles")) {
                try {
                    games.add(fetchGame(accountId, title, token, opts, definitionsBlocked));
                } catch (Exception e) {
                    // Don't let one bad title abort the whole download.
                    skipped++;
                }
            }
            JsonNode next = page.get("nextOffset");
            if (next == null || next.isNull()) {
                break;
            }
            offset = next.asInt();
        }

        if (definitionsBlocked.get()) {
            System.err.println("Note: the trophy-definition endpoint refused requests, so per-trophy "
                    + "names/descriptions/icons may be omitted. Earned status, types, dates and rarity "
                    + "are still included.");
        }
        if (skipped > 0) {
            System.err.println("Note: skipped " + skipped + " title(s) that failed to download.");
        }

        TrophyExport.User user = new TrophyExport.User(accountId, null);
        return new TrophyExport(platform(), user, Instant.now().toString(), opts.languages(), games);
    }

    private Game fetchGame(String accountId, JsonNode title, String token, FetchOptions opts,
                           AtomicBoolean definitionsBlocked) {
        String npCommId = title.path("npCommunicationId").asString();
        String npServiceName = title.path("npServiceName").asString("trophy");
        List<String> languages = opts.languages();
        PriorExport prior = opts.prior();

        // Per-user earned state (earned flag, timestamp, rarity) — fetched once.
        JsonNode earnedNode = mapper.readTree(client.earnedTrophies(accountId, npCommId, npServiceName, token));
        List<JsonNode> earned = new ArrayList<>();
        List<String> trophyIds = new ArrayList<>();
        for (JsonNode e : earnedNode.path("trophies")) {
            earned.add(e);
            trophyIds.add(String.valueOf(e.path("trophyId").asInt()));
        }

        // Static definitions (name/description/type/icon) keyed by trophyId, fetched
        // per language — but only for languages not already cached for this game.
        Set<String> present = prior.presentLanguages(platform(), npCommId, trophyIds, languages);
        Map<String, Map<Integer, JsonNode>> defsByLang = new LinkedHashMap<>();
        for (String lang : languages) {
            if (present.contains(lang) || definitionsBlocked.get()) {
                continue;
            }
            try {
                JsonNode defNode = mapper.readTree(
                        client.trophyDefinitions(npCommId, npServiceName, PsnLanguages.toLocale(lang), token));
                Map<Integer, JsonNode> defs = new HashMap<>();
                for (JsonNode t : defNode.path("trophies")) {
                    defs.put(t.path("trophyId").asInt(), t);
                }
                defsByLang.put(lang, defs);
            } catch (FeignException ex) {
                definitionsBlocked.set(true);
            }
        }

        List<Trophy> trophies = new ArrayList<>();
        for (JsonNode e : earned) {
            int id = e.path("trophyId").asInt();
            String idStr = String.valueOf(id);
            PriorExport.CachedTrophy cached = prior.trophy(platform(), npCommId, idStr);

            Map<String, String> names = new LinkedHashMap<>();
            Map<String, String> descs = new LinkedHashMap<>();
            JsonNode anyDef = null;
            for (String lang : languages) {
                if (present.contains(lang) && cached != null) {
                    putIfPresent(names, lang, cached.name());
                    putIfPresent(descs, lang, cached.description());
                } else {
                    Map<Integer, JsonNode> defs = defsByLang.get(lang);
                    JsonNode d = defs == null ? null : defs.get(id);
                    if (d != null) {
                        anyDef = d;
                        names.put(lang, d.path("trophyName").asString(null));
                        descs.put(lang, d.path("trophyDetail").asString(null));
                    }
                }
            }

            // type/iconUrl are language-independent: from a freshly fetched
            // definition, else reused from the cache when nothing was fetched.
            String type = anyDef != null ? anyDef.path("trophyType").asString(null)
                    : (cached != null ? cached.type() : null);
            String iconUrl = anyDef != null ? anyDef.path("trophyIconUrl").asString(null)
                    : (cached != null ? cached.iconUrl() : null);

            Double rarity = null;
            JsonNode rate = e.get("trophyEarnedRate");
            if (rate != null && !rate.isNull()) {
                try {
                    rarity = Double.parseDouble(rate.asString());
                } catch (NumberFormatException ignored) {
                    // leave rarity null when unparseable
                }
            }

            trophies.add(new Trophy(
                    idStr,
                    Localized.ofOrNull(names),
                    Localized.ofOrNull(descs),
                    type,
                    rarity,
                    iconUrl,
                    e.path("earned").asBoolean(false),
                    nullableText(e.get("earnedDateTime"))
            ));
        }

        Integer progress = title.has("progress") ? title.path("progress").asInt() : null;
        Localized gameName = Localized.of(opts.canonicalLanguage(), title.path("trophyTitleName").asString(null));
        return new Game(
                npCommId,
                gameName,
                title.path("trophyTitlePlatform").asString(null),
                title.path("trophyTitleIconUrl").asString(null),
                progress,
                null, // PSN trophy API exposes no cover/background art
                trophies
        );
    }

    private static void putIfPresent(Map<String, String> target, String lang, Localized source) {
        if (source != null && source.has(lang)) {
            target.put(lang, source.get(lang));
        }
    }

    private static String nullableText(JsonNode node) {
        return (node == null || node.isNull()) ? null : node.asString();
    }
}
