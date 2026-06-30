package nl.g4d.throphies.provider;

import nl.g4d.throphies.model.TrophyExport;

/**
 * A platform-specific trophy/achievement source. Each implementation knows how
 * to authenticate against one platform and return the user's trophies mapped to
 * the unified {@link TrophyExport} format.
 */
public interface TrophyProvider {

    /** Lower-case platform key, e.g. "psn", "steam", "ubisoft", "gog". */
    String platform();

    /**
     * Authenticates with the given config and downloads all trophies for the
     * user, in the languages requested by {@code opts} and reusing anything
     * already present in {@code opts.prior()}.
     *
     * @throws Exception when authentication or download fails
     */
    TrophyExport fetch(AuthConfig auth, FetchOptions opts) throws Exception;
}
