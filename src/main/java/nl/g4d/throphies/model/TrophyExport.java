package nl.g4d.throphies.model;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/**
 * Top-level unified export document, identical in shape across all platforms.
 *
 * @param platform   "psn" | "steam" | "ubisoft" | "gog"
 * @param user       the user the trophies belong to
 * @param exportedAt ISO-8601 timestamp of when this export was generated
 * @param languages  language codes the trophy texts were fetched in (e.g. ["en","nl"])
 * @param games      the user's games with trophies
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TrophyExport(
        String platform,
        User user,
        String exportedAt,
        List<String> languages,
        List<Game> games
) {
    /**
     * @param id   platform account id
     * @param name display name, may be null
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record User(String id, String name) {
    }
}
