package nl.g4d.throphies.model;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * A single trophy / achievement in the unified export format.
 *
 * @param id          platform-specific identifier (PSN trophy id, Steam apiname, ...)
 * @param name        display name, localized per requested language
 * @param description display description, localized per requested language
 * @param type        bronze/silver/gold/platinum for PSN, "achievement" for the rest
 * @param rarity      earned-rate percentage (0-100) if the platform exposes it, else null
 * @param iconUrl     icon for the (earned) trophy, may be null
 * @param earned      whether the user has unlocked it
 * @param earnedAt    ISO-8601 unlock timestamp, null when not earned / unknown
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record Trophy(
        String id,
        Localized name,
        Localized description,
        String type,
        Double rarity,
        String iconUrl,
        boolean earned,
        String earnedAt
) {
}
