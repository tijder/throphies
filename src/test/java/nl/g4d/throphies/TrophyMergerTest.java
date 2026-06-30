package nl.g4d.throphies;

import nl.g4d.throphies.model.Game;
import nl.g4d.throphies.model.Images;
import nl.g4d.throphies.model.Localized;
import nl.g4d.throphies.model.MergedExport;
import nl.g4d.throphies.model.MergedExport.MergedGame;
import nl.g4d.throphies.model.Trophy;
import nl.g4d.throphies.model.TrophyExport;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TrophyMergerTest {

    @Test
    void normalizesEditionsAndRomanNumerals() {
        assertEquals("red dead redemption 2", GameMatcher.normalize("Red Dead Redemption 2™"));
        assertEquals("red dead redemption 2", GameMatcher.normalize("Red Dead Redemption II"));
        // Cosmetic editions strip to the same key.
        assertEquals(GameMatcher.normalize("Sleeping Dogs"),
                GameMatcher.normalize("Sleeping Dogs: Definitive Edition"));
        // Sequels stay distinct; a remake is not merged with the original.
        assertNotEquals(GameMatcher.normalize("Portal"), GameMatcher.normalize("Portal 2"));
        assertNotEquals(GameMatcher.normalize("Resident Evil 4"),
                GameMatcher.normalize("Resident Evil 4 Remake"));
    }

    @Test
    void groupsSameGameAcrossPlatforms() {
        TrophyExport psn = export("psn", game("NPWR1", "Red Dead Redemption 2",
                trophy("p1", true), trophy("p2", false)));
        TrophyExport steam = export("steam", game("1174180", "Red Dead Redemption II",
                trophy("s1", true)));

        MergedExport merged = TrophyMerger.merge(List.of(psn, steam), Map.of(), List.of("en"), "2026-06-29T00:00:00Z");

        assertEquals(1, merged.games().size());
        MergedGame g = merged.games().get(0);
        assertEquals("red dead redemption 2", g.matchKey());
        assertEquals(2, g.sources().size());
        assertEquals(List.of("psn", "steam"), g.sources().stream().map(s -> s.platform()).toList());
        assertEquals(1, g.sources().get(0).earned()); // psn: 1 of 2 earned
        assertEquals(2, g.sources().get(0).total());
    }

    @Test
    void keepsMultipleReleasesOnTheSamePlatformAsSeparateSources() {
        // Sleeping Dogs was released twice on Steam (original + Definitive Edition).
        TrophyExport steam = export("steam",
                game("307690", "Sleeping Dogs", trophy("a", true)),
                game("388410", "Sleeping Dogs: Definitive Edition", trophy("b", true)));

        MergedExport merged = TrophyMerger.merge(List.of(steam), Map.of(), List.of("en"), "2026-06-29T00:00:00Z");

        assertEquals(1, merged.games().size());
        MergedGame g = merged.games().get(0);
        assertEquals(2, g.sources().size());
        assertTrue(g.sources().stream().allMatch(s -> s.platform().equals("steam")));
        assertEquals("Sleeping Dogs: Definitive Edition", g.title().get("en")); // longest name wins
    }

    @Test
    void carriesPerSourceImages() {
        Images art = new Images("cover.jpg", "bg.jpg", "logo.png", "header.jpg");
        TrophyExport steam = export("steam",
                new Game("8930", Localized.of("en", "Civilization V"), "PC", null, null, art, List.of(trophy("a", true))));
        TrophyExport psn = export("psn", game("NPWR1", "Civilization V")); // no images

        MergedExport merged = TrophyMerger.merge(List.of(steam, psn), Map.of(), List.of("en"), "2026-06-29T00:00:00Z");

        var sources = merged.games().get(0).sources();
        var steamSource = sources.stream().filter(s -> s.platform().equals("steam")).findFirst().orElseThrow();
        var psnSource = sources.stream().filter(s -> s.platform().equals("psn")).findFirst().orElseThrow();
        assertEquals("cover.jpg", steamSource.images().cover());
        assertNull(psnSource.images());
    }

    @Test
    void overrideForcesGrouping() {
        TrophyExport psn = export("psn", game("NPWR9", "Weird PSN Title"));
        TrophyExport steam = export("steam", game("99", "Totally Different Name"));

        Map<String, String> overrides = Map.of(
                "psn:NPWR9", "my game",
                "steam:99", "my game");
        MergedExport merged = TrophyMerger.merge(List.of(psn, steam), overrides, List.of("en"), "2026-06-29T00:00:00Z");

        assertEquals(1, merged.games().size());
        assertEquals(2, merged.games().get(0).sources().size());
    }

    // --- builders ---

    private static TrophyExport export(String platform, Game... games) {
        return new TrophyExport(platform, new TrophyExport.User("u", null), "2026-06-29T00:00:00Z",
                List.of("en"), List.of(games));
    }

    private static Game game(String id, String name, Trophy... trophies) {
        return new Game(id, Localized.of("en", name), null, null, null, null, List.of(trophies));
    }

    private static Trophy trophy(String id, boolean earned) {
        return new Trophy(id, Localized.of("en", id), null, "achievement", null, null, earned,
                earned ? "2024-01-01T00:00:00Z" : null);
    }
}
