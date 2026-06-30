package nl.g4d.throphies.provider;

import java.util.List;

/**
 * Per-fetch context handed to a {@link TrophyProvider} alongside its {@link AuthConfig}.
 *
 * @param languages the languages to fetch trophy texts in; the first is the
 *                  canonical one used for match keys, titles and game names
 * @param prior     a previously written export to reuse (localized texts and Steam
 *                  artwork), so a re-run only fetches what is missing
 */
public record FetchOptions(List<String> languages, PriorExport prior) {

    public FetchOptions {
        languages = (languages == null || languages.isEmpty()) ? List.of("en") : List.copyOf(languages);
        prior = prior == null ? PriorExport.empty() : prior;
    }

    /** The canonical language: drives match keys, titles and game names. */
    public String canonicalLanguage() {
        return languages.get(0);
    }

    /** English-only, no reuse — the default when nothing is configured. */
    public static FetchOptions defaults() {
        return new FetchOptions(List.of("en"), PriorExport.empty());
    }
}
