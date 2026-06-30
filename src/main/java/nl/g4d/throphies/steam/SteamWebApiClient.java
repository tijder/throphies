package nl.g4d.throphies.steam;

import feign.Param;
import feign.RequestLine;

/**
 * Feign client for the official Steam Web API ({@code https://api.steampowered.com}).
 * Methods return raw JSON, parsed by {@link SteamProvider}. Requires a Steam Web
 * API key (https://steamcommunity.com/dev/apikey) and a public profile.
 */
public interface SteamWebApiClient {

    /** Resolve a vanity profile name to a 64-bit SteamID. */
    @RequestLine("GET /ISteamUser/ResolveVanityURL/v1/?key={key}&vanityurl={vanity}")
    String resolveVanityUrl(@Param("key") String key, @Param("vanity") String vanity);

    /** All games owned by the user (needs include_appinfo for names). */
    @RequestLine("GET /IPlayerService/GetOwnedGames/v1/?key={key}&steamid={steamId}"
            + "&include_appinfo=1&include_played_free_games=1&format=json")
    String getOwnedGames(@Param("key") String key, @Param("steamId") String steamId);

    /**
     * All games owned by the user, authenticated with a session access token
     * instead of a developer key. {@code IPlayerService} accepts the token
     * extracted from the {@code steamLoginSecure} cookie and returns the owner's
     * own library even when the profile is private.
     */
    @RequestLine("GET /IPlayerService/GetOwnedGames/v1/?access_token={token}&steamid={steamId}"
            + "&include_appinfo=1&include_played_free_games=1&format=json")
    String getOwnedGamesWithToken(@Param("token") String token, @Param("steamId") String steamId);

    /** Static achievement schema (display name, description, icon) for a game, in language {@code lang}. */
    @RequestLine("GET /ISteamUserStats/GetSchemaForGame/v2/?key={key}&appid={appId}&l={lang}")
    String getSchemaForGame(@Param("key") String key, @Param("appId") long appId, @Param("lang") String lang);

    /** Per-user achievement state (achieved flag + unlock time) for a game. */
    @RequestLine("GET /ISteamUserStats/GetPlayerAchievements/v1/?key={key}&steamid={steamId}&appid={appId}&l=english")
    String getPlayerAchievements(@Param("key") String key, @Param("steamId") String steamId, @Param("appId") long appId);

    /** Global earned-rate percentages per achievement (used for rarity). */
    @RequestLine("GET /ISteamUserStats/GetGlobalAchievementPercentagesForApp/v2/?gameid={appId}")
    String getGlobalAchievementPercentages(@Param("appId") long appId);
}
