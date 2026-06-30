package nl.g4d.throphies.model;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/**
 * A game/title with its trophies in the unified export format.
 *
 * @param id        platform-specific title id (PSN npCommunicationId, Steam appid, ...)
 * @param name      title name, localized per requested language (game titles are
 *                  fetched in the canonical language only, so usually one entry)
 * @param platform  sub-platform label (e.g. "PS4", "PS5", "PC"), may be null
 * @param iconUrl   title icon, may be null
 * @param progress  overall completion percentage (0-100) if known, else null
 * @param images    artwork (cover/background/...), may be null
 * @param trophies  the trophies belonging to this title
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record Game(
        String id,
        Localized name,
        String platform,
        String iconUrl,
        Integer progress,
        Images images,
        List<Trophy> trophies
) {
}
