package nl.g4d.throphies.provider;

import nl.g4d.throphies.model.Localized;
import nl.g4d.throphies.provider.PriorExport.CachedGame;
import nl.g4d.throphies.provider.PriorExport.CachedTrophy;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PriorExportTest {

    @Test
    void presentLanguagesNeedsEveryTrophyToHaveTheLanguage() {
        CachedTrophy t1 = new CachedTrophy(Localized.of(Map.of("en", "A", "nl", "A-nl")), null, "achievement", "icon1");
        CachedGame game = new CachedGame(Localized.of("en", "Game"), Map.of("1", t1), null);
        PriorExport prior = PriorExport.of(Map.of("steam:10", game));

        // Both en and nl are present for the only trophy; de is missing.
        assertEquals(Set.of("en", "nl"),
                prior.presentLanguages("steam", "10", List.of("1"), List.of("en", "nl", "de")));

        // A newly added trophy id ("2") is uncached -> no language is fully present.
        assertTrue(prior.presentLanguages("steam", "10", List.of("1", "2"), List.of("en", "nl")).isEmpty());

        // Unknown game -> nothing present.
        assertTrue(prior.presentLanguages("steam", "999", List.of("1"), List.of("en")).isEmpty());
    }

    @Test
    void loadsLocalizedTextsImagesAndTypeFromMergedShape(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("all.json");
        Files.writeString(file, """
                {
                  "exportedAt": "2026-06-29T00:00:00Z",
                  "languages": ["en", "nl"],
                  "games": [
                    {
                      "title": { "en": "Game" },
                      "matchKey": "game",
                      "sources": [
                        {
                          "platform": "steam",
                          "id": "10",
                          "name": { "en": "Game" },
                          "images": { "cover": "c.jpg", "header": "h.jpg" },
                          "trophies": [
                            { "id": "1", "name": { "en": "A", "nl": "A-nl" },
                              "description": { "en": "d" }, "type": "achievement",
                              "iconUrl": "icon1", "earned": true }
                          ]
                        }
                      ]
                    }
                  ]
                }
                """);

        PriorExport prior = PriorExport.load(file);

        assertEquals(Set.of("en", "nl"),
                prior.presentLanguages("steam", "10", List.of("1"), List.of("en", "nl", "de")));
        assertEquals("c.jpg", prior.images("steam", "10").cover());
        CachedTrophy cached = prior.trophy("steam", "10", "1");
        assertNotNull(cached);
        assertEquals("achievement", cached.type());
        assertEquals("icon1", cached.iconUrl());
        assertEquals("A-nl", cached.name().get("nl"));
    }

    @Test
    void ignoresOldPlainStringFormat(@TempDir Path dir) throws Exception {
        // Pre-multilang output: name/description are plain strings with no language tag.
        Path file = dir.resolve("psn.json");
        Files.writeString(file, """
                {
                  "platform": "psn",
                  "games": [
                    { "id": "NPWR1", "name": "God of War",
                      "trophies": [ { "id": "1", "name": "The Journey Begins", "type": "bronze" } ] }
                  ]
                }
                """);

        PriorExport prior = PriorExport.load(file);

        // The game/trophy are indexed, but no language counts as present (unknown lang).
        assertTrue(prior.presentLanguages("psn", "NPWR1", List.of("1"), List.of("en")).isEmpty());
        CachedTrophy cached = prior.trophy("psn", "NPWR1", "1");
        assertNotNull(cached);
        assertNull(cached.name()); // plain string ignored
        assertEquals("bronze", cached.type()); // language-independent field still read
    }

    @Test
    void missingFileYieldsEmptyCache() {
        assertTrue(PriorExport.load(Path.of("/does/not/exist-throphies.json")).isEmpty());
        assertTrue(PriorExport.empty().isEmpty());
    }
}
