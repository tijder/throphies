package nl.g4d.throphies;

import feign.Headers;
import feign.Param;
import feign.RequestLine;
import feign.Response;

import java.util.Map;

/**
 * Feign client for the Sony auth flow, mirroring the PowerShell
 * Get‑AuthenticationToken logic. Built manually via {@code Feign.builder()} in
 * {@link SonyAuthService} (the project does not enable Spring Cloud's
 * {@code @FeignClient} scanning), so this is a plain {@code @RequestLine}
 * interface like the other clients.
 */
public interface SonyAuthClient {

    /** ------------------------------------------------------------
     *  1️⃣ Authorization request – returns the redirect location.
     *  Each query parameter is its own {@code @Param} so Feign encodes
     *  the values individually; passing the whole query string as one
     *  param makes Feign encode the '&'/'=' separators and yields a 400.
     * ------------------------------------------------------------ */
    @RequestLine("GET /api/authz/v3/oauth/authorize?access_type=offline"
            + "&client_id=09515159-7237-4370-9b40-3806e67c0891"
            + "&response_type=code&scope={scope}&redirect_uri={redirectUri}")
    @Headers("Cookie: npsso={npsso}")
    Response authorize(
            @Param("scope") String scope,
            @Param("redirectUri") String redirectUri,
            @Param("npsso") String npsso
    );

    /** ------------------------------------------------------------
     *  2️⃣ Token exchange – POST form data, returns the raw JSON token
     *  response (parsed by {@link SonyAuthService}). The {@code form}
     *  map is url-encoded into the body by the {@code FormEncoder}.
     * ------------------------------------------------------------ */
    @RequestLine("POST /api/authz/v3/oauth/token")
    @Headers({
            "Content-Type: application/x-www-form-urlencoded",
            "Authorization: Basic MDk1MTUxNTktNzIzNy00MzcwLTliNDAtMzgwNmU2N2MwODkxOnVjUGprYTV0bnRCMktxc1A="
    })
    String getToken(Map<String, ?> form);
}