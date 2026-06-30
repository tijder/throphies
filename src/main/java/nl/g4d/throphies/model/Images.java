package nl.g4d.throphies.model;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Artwork URLs for a game. Steam exposes these keyless from the app id; other
 * platforms may only fill some (or none) of them.
 *
 * @param cover      vertical box art (Steam {@code library_600x900})
 * @param background wide hero/background image (Steam {@code library_hero})
 * @param logo       transparent title logo
 * @param header     horizontal header/capsule
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record Images(String cover, String background, String logo, String header) {
}
