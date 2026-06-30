package nl.g4d.throphies.psn;

import feign.Headers;
import feign.Param;
import feign.RequestLine;

/**
 * Feign client for the PlayStation trophy API. Methods return raw JSON which the
 * {@link PsnProvider} parses, so no Feign decoder configuration is required
 * (mirroring the manual style of {@link nl.g4d.throphies.SonyAuthClient}).
 *
 * <p>Base url: {@code https://m.np.playstation.com}. All calls need a Bearer
 * access token obtained from {@link nl.g4d.throphies.SonyAuthService}.
 */
public interface SonyTrophyClient {

    /** Paginated list of the user's trophy titles (games), localized via Accept-Language. */
    @RequestLine("GET /api/trophy/v1/users/{accountId}/trophyTitles?limit={limit}&offset={offset}")
    @Headers({"Authorization: Bearer {token}", "Accept-Language: {lang}"})
    String trophyTitles(@Param("accountId") String accountId,
                        @Param("limit") int limit,
                        @Param("offset") int offset,
                        @Param("lang") String lang,
                        @Param("token") String token);

    /**
     * Static trophy definitions (name/description/type/icon) for a title.
     * <p>
     * The path segment is {@code npCommunicationIds} (plural); the singular
     * {@code npCommunication} is not a valid route and Sony's edge returns a
     * 403 "Access Denied" for it rather than a 404.
     */
    @RequestLine("GET /api/trophy/v1/npCommunicationIds/{npCommId}/trophyGroups/all/trophies?npServiceName={npServiceName}")
    @Headers({"Authorization: Bearer {token}", "Accept-Language: {lang}"})
    String trophyDefinitions(@Param("npCommId") String npCommId,
                             @Param("npServiceName") String npServiceName,
                             @Param("lang") String lang,
                             @Param("token") String token);

    /** Per-user earned state (earned flag, timestamp, rarity) for a title. */
    @RequestLine("GET /api/trophy/v1/users/{accountId}/npCommunicationIds/{npCommId}/trophyGroups/all/trophies?npServiceName={npServiceName}")
    @Headers("Authorization: Bearer {token}")
    String earnedTrophies(@Param("accountId") String accountId,
                          @Param("npCommId") String npCommId,
                          @Param("npServiceName") String npServiceName,
                          @Param("token") String token);
}
