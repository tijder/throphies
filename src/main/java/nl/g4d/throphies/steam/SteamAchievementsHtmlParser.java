package nl.g4d.throphies.steam;

import java.time.Year;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses a Steam community achievements page (server-rendered HTML) into
 * {@link ParsedAchievement} records. The page exposes one {@code achieveRow}
 * block per achievement with its icon, name, description and — when earned — an
 * {@code achieveUnlockTime} containing a timestamp such as
 * {@code "Unlocked 11 Feb, 2018 @ 8:14am"}.
 *
 * <p>The icon URL is language-independent, so it serves as the join key when the
 * same page is fetched in several languages to build localized names/descriptions.
 */
final class SteamAchievementsHtmlParser {

    /**
     * One achievement as scraped from the page. {@code earned}/{@code earnedAt}
     * and {@code iconUrl} are language-independent; {@code name}/{@code description}
     * are in whatever language the page was fetched.
     */
    record ParsedAchievement(String id, String iconUrl, String name, String description,
                             boolean earned, String earnedAt) {
    }

    private static final Pattern ICON = Pattern.compile("achieveImgHolder.*?<img[^>]+src=\"([^\"]+)\"", Pattern.DOTALL);
    private static final Pattern NAME = Pattern.compile("<h3[^>]*>(.*?)</h3>", Pattern.DOTALL);
    private static final Pattern DESC = Pattern.compile("<h5[^>]*>(.*?)</h5>", Pattern.DOTALL);
    private static final Pattern UNLOCK = Pattern.compile("achieveUnlockTime[^>]*>(.*?)</div>", Pattern.DOTALL);
    private static final Pattern UNLOCK_DATE = Pattern.compile(
            "(\\d{1,2})\\s+([A-Za-z]{3,}),?\\s*(\\d{4})?\\s*@\\s*(\\d{1,2}):(\\d{2})(am|pm)",
            Pattern.CASE_INSENSITIVE);

    private static final Map<String, Integer> MONTHS = Map.ofEntries(
            Map.entry("jan", 1), Map.entry("feb", 2), Map.entry("mar", 3), Map.entry("apr", 4),
            Map.entry("may", 5), Map.entry("jun", 6), Map.entry("jul", 7), Map.entry("aug", 8),
            Map.entry("sep", 9), Map.entry("oct", 10), Map.entry("nov", 11), Map.entry("dec", 12));

    private SteamAchievementsHtmlParser() {
    }

    static List<ParsedAchievement> parse(String html) {
        List<ParsedAchievement> achievements = new ArrayList<>();
        String[] blocks = html.split("class=\"achieveRow");
        for (int i = 1; i < blocks.length; i++) {
            String block = blocks[i];
            String name = firstGroup(NAME, block);
            if (name == null) {
                continue;
            }
            String unlockBlock = firstGroup(UNLOCK, block);
            boolean earned = unlockBlock != null;
            achievements.add(new ParsedAchievement(
                    String.valueOf(i),
                    firstGroup(ICON, block),
                    clean(name),
                    clean(firstGroup(DESC, block)),
                    earned,
                    earned ? parseUnlockDate(unlockBlock) : null
            ));
        }
        return achievements;
    }

    private static String firstGroup(Pattern p, String s) {
        Matcher m = p.matcher(s);
        return m.find() ? m.group(1) : null;
    }

    /**
     * "Unlocked 11 Feb, 2018 @ 8:14am" -> "2018-02-11T08:14:00".
     * <p>
     * Note: unlike the PSN and Steam Web-API paths (which emit UTC instants ending
     * in {@code Z}), this timestamp is <b>zoneless</b> — the community page renders
     * the time in the account's own timezone, which the page does not expose, so it
     * cannot be converted to UTC. The year is omitted by Steam for current-year
     * unlocks and defaults to the current year accordingly.
     */
    private static String parseUnlockDate(String text) {
        Matcher m = UNLOCK_DATE.matcher(text);
        if (!m.find()) {
            return null;
        }
        Integer month = MONTHS.get(m.group(2).substring(0, 3).toLowerCase());
        if (month == null) {
            return null;
        }
        int day = Integer.parseInt(m.group(1));
        int year = m.group(3) != null ? Integer.parseInt(m.group(3)) : Year.now().getValue();
        int hour = Integer.parseInt(m.group(4)) % 12;
        if (m.group(6).equalsIgnoreCase("pm")) {
            hour += 12;
        }
        int minute = Integer.parseInt(m.group(5));
        return String.format("%04d-%02d-%02dT%02d:%02d:00", year, month, day, hour, minute);
    }

    /** Strip HTML tags and unescape the entities Steam emits. */
    private static String clean(String s) {
        if (s == null) {
            return null;
        }
        String text = s.replaceAll("<[^>]+>", "").trim();
        text = text.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
                .replace("&quot;", "\"").replace("&#39;", "'").replace("&#036;", "$");
        return text.isEmpty() ? null : text;
    }
}
