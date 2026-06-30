package nl.g4d.throphies.steam;

import nl.g4d.throphies.steam.SteamAchievementsHtmlParser.ParsedAchievement;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Covers the cross-language join used by the Steam cookie mode. Regression guard:
 * tiered achievements can share one icon URL, so the join must not key on the icon
 * when the pages line up — it joins by position instead.
 */
class SteamProviderJoinTest {

    private static ParsedAchievement pa(String id, String icon, String name) {
        return new ParsedAchievement(id, icon, name, null, false, null);
    }

    @Test
    void joinsByPositionWhenCountsMatchEvenWithSharedIcons() {
        List<ParsedAchievement> nl = List.of(
                pa("1", "shared-icon", "NL-A"),
                pa("2", "shared-icon", "NL-B")); // same icon for both -> icon is ambiguous

        assertEquals("NL-A", SteamProvider.translation(nl, 0, 2, "shared-icon").name());
        assertEquals("NL-B", SteamProvider.translation(nl, 1, 2, "shared-icon").name());
    }

    @Test
    void fallsBackToIconWhenCountsDiffer() {
        List<ParsedAchievement> nl = List.of(
                pa("1", "iconA", "NL-A"),
                pa("2", "iconB", "NL-B"));

        // Canon had 3 but this page has 2 -> position is unreliable, match by icon.
        assertEquals("NL-B", SteamProvider.translation(nl, 0, 3, "iconB").name());
        assertNull(SteamProvider.translation(nl, 0, 3, "iconZ")); // no icon match
    }

    @Test
    void nullPageYieldsNull() {
        assertNull(SteamProvider.translation(null, 0, 2, "iconA"));
    }
}
