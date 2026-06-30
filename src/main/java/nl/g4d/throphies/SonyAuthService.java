package nl.g4d.throphies;

import feign.Feign;
import feign.Request;
import feign.Response;
import feign.form.FormEncoder;
import feign.slf4j.Slf4jLogger;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.Collection;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Component
public class SonyAuthService {

    private final SonyAuthClient client;
    private final JsonMapper mapper = new JsonMapper();

    public SonyAuthService() {
        this.client = Feign.builder()
                .logger(new Slf4jLogger(SonyAuthClient.class))
                // BASIC, not FULL: FULL logs the npsso cookie and the access token.
                .logLevel(feign.Logger.Level.BASIC)
                // Encode the token-exchange form body (Map -> x-www-form-urlencoded).
                .encoder(new FormEncoder())
                // Do NOT follow the 302: the authorization code lives in the
                // redirect's Location header (which points at a custom-scheme
                // URI). Following it would discard that header.
                .options(new Request.Options(10, TimeUnit.SECONDS, 60, TimeUnit.SECONDS, false))
                .target(SonyAuthClient.class, "https://ca.account.sony.com");
    }

    private static final String SCOPE = "psn:mobile.v2.core psn:clientapp";
    private static final String REDIRECT_URI = "com.scee.psxandroid.scecompcall://redirect";

    /** Main method that replicates the PowerShell logic. */
    public String getAuthenticationToken(String npsso) throws Exception {
        // 1️⃣ Authorization request – we only need the redirect location
        Response authResponse = client.authorize(SCOPE, REDIRECT_URI, npsso);

        // The Sony endpoint returns a 302 with a Location header containing "?code=v3..."
        // A missing header (null) means the npsso was not accepted.
        Collection<String> locationHeader = findHeader(authResponse, "Location");
        if (locationHeader == null || locationHeader.isEmpty()) {
            throw new IllegalStateException("Error: Check npsso");
        }
        List<String> locations = locationHeader.stream().toList();

        String location = locations.get(0);
        String query = location.substring(location.indexOf('?') + 1);
        Map<String, String> params = UriComponentsBuilder.fromUriString("?" + query).build().getQueryParams().toSingleValueMap();

        String code = params.get("code");
        if (code == null || !code.startsWith("v3")) {
            throw new IllegalStateException("Error: Check npsso");
        }

        // 2️⃣ Token exchange
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("code", code);
        form.put("redirect_uri", REDIRECT_URI);
        form.put("grant_type", "authorization_code");
        form.put("token_format", "jwt");

        JsonNode tokenResp = mapper.readTree(client.getToken(form));
        JsonNode accessToken = tokenResp.get("access_token");
        if (accessToken == null || accessToken.isNull()) {
            throw new IllegalStateException("Error: Unable to obtain Authentication Token");
        }

        return accessToken.asString(); // JWT string
    }

    /** Case-insensitive header lookup; HTTP header names are not case-sensitive. */
    private static Collection<String> findHeader(Response response, String name) {
        return response.headers().entrySet().stream()
                .filter(e -> e.getKey().equalsIgnoreCase(name))
                .map(Map.Entry::getValue)
                .findFirst()
                .orElse(null);
    }
}