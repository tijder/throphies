package nl.g4d.throphies.model;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/**
 * A cross-provider export where the same game on multiple platforms is grouped
 * into one entry. Trophies are kept per-platform (the sets genuinely differ);
 * grouping happens at the game level via a normalized match key.
 *
 * @param exportedAt ISO-8601 generation timestamp
 * @param languages  language codes the trophy texts were fetched in (e.g. ["en","nl"])
 * @param games      merged games, each with one source per platform it appears on
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record MergedExport(String exportedAt, List<String> languages, List<MergedGame> games) {

    /**
     * @param title    canonical display title, localized per requested language
     * @param matchKey normalized key used to group sources
     * @param sources  per-platform occurrences of this game
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record MergedGame(Localized title, String matchKey, List<Source> sources) {

        /**
         * One platform's view of a game.
         *
         * @param platform "psn" | "steam" | ...
         * @param id       platform-specific game id
         * @param name     platform-specific game name, localized per requested language
         * @param iconUrl  title icon, may be null
         * @param images   artwork (cover/background/...) for this source, may be null
         * @param progress completion percentage if known, else null
         * @param earned   number of earned trophies
         * @param total    number of trophies
         * @param trophies the platform's trophies
         */
        @JsonInclude(JsonInclude.Include.NON_NULL)
        public record Source(
                String platform,
                String id,
                Localized name,
                String iconUrl,
                Images images,
                Integer progress,
                int earned,
                int total,
                List<Trophy> trophies
        ) {
        }
    }
}
