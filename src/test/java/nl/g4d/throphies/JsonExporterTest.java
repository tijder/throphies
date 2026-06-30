package nl.g4d.throphies;

import nl.g4d.throphies.model.Game;
import nl.g4d.throphies.model.Localized;
import nl.g4d.throphies.model.Trophy;
import nl.g4d.throphies.model.TrophyExport;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;

class JsonExporterTest {

    private final JsonExporter exporter = new JsonExporter();

    @Test
    void serialisesUnifiedFormat() {
        Trophy trophy = new Trophy("1",
                Localized.of(Map.of("en", "The Journey Begins", "nl", "De reis begint")),
                Localized.of("en", "Start the game"),
                "bronze", 42.3, "https://icon", true, "2024-01-02T18:33:00Z");
        Game game = new Game("NPWR12345_00", Localized.of("en", "God of War"), "PS4", "https://game-icon", 87,
                null, List.of(trophy));
        TrophyExport export = new TrophyExport("psn",
                new TrophyExport.User("me", "Test User"), "2026-06-29T12:00:00Z", List.of("en", "nl"), List.of(game));

        String json = exporter.toJson(export);

        assertTrue(json.contains("\"platform\" : \"psn\""), json);
        // Localized field renders as a {lang: text} object.
        assertTrue(json.contains("\"The Journey Begins\""), json);
        assertTrue(json.contains("\"nl\" : \"De reis begint\""), json);
        assertTrue(json.contains("\"earnedAt\" : \"2024-01-02T18:33:00Z\""), json);
    }

    @Test
    void omitsNullFields() {
        // earnedAt/rarity/iconUrl are null -> should be absent, not serialised as null.
        Trophy trophy = new Trophy("2", Localized.of("en", "Locked"), Localized.of("en", "Hidden"), "gold",
                null, null, false, null);
        Game game = new Game("g", Localized.of("en", "Game"), null, null, null, null, List.of(trophy));
        TrophyExport export = new TrophyExport("steam",
                new TrophyExport.User("123", null), "2026-06-29T12:00:00Z", List.of("en"), List.of(game));

        String json = exporter.toJson(export);

        assertTrue(!json.contains("earnedAt"), json);
        assertTrue(!json.contains("rarity"), json);
    }
}
