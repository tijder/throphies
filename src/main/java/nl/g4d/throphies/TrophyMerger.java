package nl.g4d.throphies;

import nl.g4d.throphies.model.Game;
import nl.g4d.throphies.model.Localized;
import nl.g4d.throphies.model.MergedExport;
import nl.g4d.throphies.model.MergedExport.MergedGame;
import nl.g4d.throphies.model.MergedExport.MergedGame.Source;
import nl.g4d.throphies.model.Trophy;
import nl.g4d.throphies.model.TrophyExport;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Merges per-provider {@link TrophyExport}s into a single {@link MergedExport},
 * grouping games by their normalized title (or an explicit override).
 *
 * <p>A group's {@code sources} is a flat list, so the same platform can appear
 * more than once — e.g. "Sleeping Dogs" and "Sleeping Dogs: Definitive Edition"
 * both as Steam sources under one merged game.
 */
public final class TrophyMerger {

    private TrophyMerger() {
    }

    /**
     * @param exports    per-provider exports to combine
     * @param overrides  optional map of {@code "platform:gameId" -> forced match key}
     * @param languages  language codes present in the exports; the first is canonical
     *                   and drives match keys, titles and sorting
     * @param exportedAt ISO-8601 timestamp to stamp on the result
     */
    public static MergedExport merge(List<TrophyExport> exports, Map<String, String> overrides,
                                     List<String> languages, String exportedAt) {
        record Entry(String platform, Game game) {
        }

        // Preserve first-seen order while grouping by match key.
        Map<String, List<Entry>> groups = new LinkedHashMap<>();
        for (TrophyExport export : exports) {
            for (Game game : export.games()) {
                String override = overrides.get(export.platform() + ":" + game.id());
                String canonicalName = game.name() == null ? null : game.name().canonical(languages);
                String key = override != null ? override : GameMatcher.normalize(canonicalName);
                groups.computeIfAbsent(key, k -> new ArrayList<>()).add(new Entry(export.platform(), game));
            }
        }

        List<MergedGame> games = new ArrayList<>();
        for (Map.Entry<String, List<Entry>> group : groups.entrySet()) {
            List<Source> sources = new ArrayList<>();
            // Per language, the longest source name (most descriptive) becomes the title.
            Map<String, String> titleByLang = new LinkedHashMap<>();
            for (Entry e : group.getValue()) {
                Game g = e.game();
                List<Trophy> trophies = g.trophies() != null ? g.trophies() : List.of();
                int earned = (int) trophies.stream().filter(Trophy::earned).count();
                sources.add(new Source(e.platform(), g.id(), g.name(), g.iconUrl(), g.images(),
                        g.progress(), earned, trophies.size(), g.trophies()));
                if (g.name() != null) {
                    g.name().values().forEach((lang, text) -> {
                        String cur = titleByLang.get(lang);
                        if (text != null && (cur == null || text.length() > cur.length())) {
                            titleByLang.put(lang, text);
                        }
                    });
                }
            }
            sources.sort(Comparator.comparing(Source::platform)
                    .thenComparing(s -> canonicalName(s.name(), languages)));
            games.add(new MergedGame(Localized.ofOrNull(titleByLang), group.getKey(), sources));
        }

        games.sort(Comparator.comparing(g -> canonicalName(g.title(), languages).toLowerCase(Locale.ROOT)));
        return new MergedExport(exportedAt, languages, games);
    }

    /** The canonical text of a localized value (empty string when absent), for sorting. */
    private static String canonicalName(Localized value, List<String> languages) {
        String c = value == null ? null : value.canonical(languages);
        return c == null ? "" : c;
    }
}
