package nl.g4d.throphies.steam;

import feign.Headers;
import feign.Param;
import feign.RequestLine;

/**
 * Feign client for the Steam community website ({@code https://steamcommunity.com}).
 * Used by the cookie (keyless) mode: the per-game achievements page is server-side
 * rendered HTML containing every achievement (name, description, icon, and unlock
 * time when earned), which is exactly what the browser shows. Sending the
 * {@code steamLoginSecure} cookie unlocks a private profile's own data.
 *
 * <p>Feign follows the 302 from the {@code /profiles/{id}/stats/{appid}} URL to
 * the game's friendly-name URL automatically.
 */
public interface SteamCommunityClient {

    /** Server-rendered achievements page for one game, in Steam language {@code lang}. */
    @RequestLine("GET /profiles/{steamId}/stats/{appId}/?tab=achievements&l={lang}")
    @Headers({
            "Cookie: steamLoginSecure={cookie}",
            "User-Agent: Mozilla/5.0 (X11; Linux x86_64) Gecko/20100101 Firefox/152.0"
    })
    String achievementsPage(@Param("steamId") String steamId,
                            @Param("appId") long appId,
                            @Param("lang") String lang,
                            @Param("cookie") String cookie);
}
