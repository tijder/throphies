package nl.g4d.throphies.steam;

import nl.g4d.throphies.steam.SteamAchievementsHtmlParser.ParsedAchievement;
import org.junit.jupiter.api.Test;

import java.time.Year;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SteamAchievementsHtmlParserTest {

    private static final String EARNED = """
            <div class="achieveRow ">
              <div class="achieveImgHolder">
                <img src="https://cdn.example/icon1.jpg">
              </div>
              <div class="achieveTxtHolder">
                <h3>First Blood</h3>
                <h5>Kill an enemy</h5>
                <div class="achieveUnlockTime">Unlocked 11 Feb, 2018 @ 8:14am</div>
              </div>
            </div>
            """;

    private static final String LOCKED = """
            <div class="achieveRow ">
              <div class="achieveImgHolder">
                <img src="https://cdn.example/icon2.jpg">
              </div>
              <div class="achieveTxtHolder">
                <h3>Hidden &amp; Locked</h3>
                <h5>Do something &lt;secret&gt;</h5>
              </div>
            </div>
            """;

    @Test
    void parsesEarnedAndLockedAchievements() {
        List<ParsedAchievement> achievements = SteamAchievementsHtmlParser.parse("<html>" + EARNED + LOCKED + "</html>");

        assertEquals(2, achievements.size());

        ParsedAchievement earned = achievements.get(0);
        assertEquals("First Blood", earned.name());
        assertEquals("Kill an enemy", earned.description());
        assertEquals("https://cdn.example/icon1.jpg", earned.iconUrl());
        assertTrue(earned.earned());
        assertEquals("2018-02-11T08:14:00", earned.earnedAt());

        ParsedAchievement locked = achievements.get(1);
        assertEquals("Hidden & Locked", locked.name());          // entities unescaped
        assertEquals("Do something <secret>", locked.description());
        assertEquals("https://cdn.example/icon2.jpg", locked.iconUrl());
        assertFalse(locked.earned());
        assertNull(locked.earnedAt());
    }

    @Test
    void convertsPmAndDefaultsMissingYearToCurrent() {
        String html = """
                <div class="achieveRow ">
                  <div class="achieveImgHolder"><img src="https://cdn.example/i.jpg"></div>
                  <h3>Late Game</h3>
                  <h5>desc</h5>
                  <div class="achieveUnlockTime">Unlocked 5 Mar @ 3:07pm</div>
                </div>
                """;

        ParsedAchievement a = SteamAchievementsHtmlParser.parse(html).get(0);

        assertTrue(a.earned());
        // 3:07pm -> 15:07, year defaults to the current year.
        assertEquals(Year.now().getValue() + "-03-05T15:07:00", a.earnedAt());
    }

    @Test
    void handlesMidnightAndNoonBoundaries() {
        String html = """
                <div class="achieveRow "><h3>Midnight</h3><h5>d</h5>
                  <div class="achieveUnlockTime">Unlocked 1 Jan, 2020 @ 12:00am</div></div>
                <div class="achieveRow "><h3>Noon</h3><h5>d</h5>
                  <div class="achieveUnlockTime">Unlocked 1 Jan, 2020 @ 12:30pm</div></div>
                """;

        List<ParsedAchievement> achievements = SteamAchievementsHtmlParser.parse(html);

        assertEquals("2020-01-01T00:00:00", achievements.get(0).earnedAt()); // 12:00am -> 00:00
        assertEquals("2020-01-01T12:30:00", achievements.get(1).earnedAt()); // 12:30pm -> 12:30
    }

    @Test
    void ignoresBlocksWithoutAName() {
        // Leading content before the first achieveRow and rows without an <h3> are skipped.
        List<ParsedAchievement> achievements = SteamAchievementsHtmlParser.parse(
                "<div>header</div><div class=\"achieveRow \"><h5>no name</h5></div>");

        assertTrue(achievements.isEmpty());
    }
}
