package nl.g4d.throphies;

import nl.g4d.throphies.model.MergedExport;
import nl.g4d.throphies.model.TrophyExport;
import nl.g4d.throphies.provider.AuthConfig;
import nl.g4d.throphies.provider.FetchOptions;
import nl.g4d.throphies.provider.PriorExport;
import nl.g4d.throphies.provider.TrophyProvider;
import nl.g4d.throphies.psn.PsnProvider;
import nl.g4d.throphies.steam.SteamProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.shell.core.command.Command;
import org.springframework.shell.core.command.CommandContext;
import org.springframework.shell.core.command.CommandOption;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * CLI commands for downloading trophies per platform, defined with Spring
 * Shell's programmatic {@link Command} API.
 * <p>
 * The annotation-based {@code @Command} model is avoided on purpose: it is
 * discovered via runtime classpath scanning and bakes {@code java.lang.reflect.Method}
 * values into bean definitions, neither of which works in a GraalVM native
 * image. Programmatic {@code Command} beans are picked up via
 * {@code getBeansOfType(Command.class)} and compile cleanly to native.
 * <p>
 * Secrets may be passed as options or, when omitted, read from environment
 * variables so they don't end up in shell history. Trophy texts can be fetched
 * in several languages at once ({@code --langs en,nl}); when the {@code --out}
 * file already exists, languages and Steam artwork already present in it are
 * reused, so a re-run only fetches what is missing (use {@code --refresh true}
 * to ignore the cache).
 */
@Configuration
public class TrophyCommands {

    private static final String GROUP = "Trophies";

    @Bean
    Command psnCommand(PsnProvider psnProvider, JsonExporter exporter) {
        return Command.builder()
                .name("psn")
                .group(GROUP)
                .description("Download all PlayStation Network trophies for a user")
                .help("Usage: psn --npsso <token> [--account-id me] [--langs en,nl] [--out psn.json]. "
                        + "If --npsso is omitted the PSN_NPSSO environment variable is used.")
                .options(
                        option("npsso", "PSN npsso cookie value (or env PSN_NPSSO)", null),
                        option("account-id", "PSN account id", "me"),
                        langsOption(),
                        refreshOption(),
                        option("out", "Output file; prints to stdout when omitted", null)
                )
                .execute(ctx -> {
                    Map<String, String> values = new HashMap<>();
                    values.put("npsso", resolve(value(ctx, "npsso"), "PSN_NPSSO"));
                    values.put("accountId", value(ctx, "account-id"));
                    run(psnProvider, exporter, values, value(ctx, "out"), buildOptions(ctx), ctx);
                });
    }

    @Bean
    Command steamCommand(SteamProvider steamProvider, JsonExporter exporter) {
        return Command.builder()
                .name("steam")
                .group(GROUP)
                .description("Download all Steam achievements for a user")
                .help("Two modes: keyless with --cookie <steamLoginSecure> (works on a private "
                        + "profile, no API key), or --api-key <key> --steamid <id|vanity>. Omitted "
                        + "secrets fall back to STEAM_COOKIE / STEAM_API_KEY / STEAM_STEAMID. "
                        + "--langs en,nl fetches several languages at once.")
                .options(
                        option("cookie", "steamLoginSecure cookie value (or env STEAM_COOKIE) — keyless mode", null),
                        option("api-key", "Steam Web API key (or env STEAM_API_KEY)", null),
                        option("steamid", "SteamID64 or vanity name (or env STEAM_STEAMID)", null),
                        langsOption(),
                        refreshOption(),
                        option("out", "Output file; prints to stdout when omitted", null)
                )
                .execute(ctx -> {
                    Map<String, String> values = new HashMap<>();
                    values.put("cookie", resolve(value(ctx, "cookie"), "STEAM_COOKIE"));
                    values.put("apiKey", resolve(value(ctx, "api-key"), "STEAM_API_KEY"));
                    values.put("steamId", resolve(value(ctx, "steamid"), "STEAM_STEAMID"));
                    run(steamProvider, exporter, values, value(ctx, "out"), buildOptions(ctx), ctx);
                });
    }

    @Bean
    Command allCommand(PsnProvider psnProvider, SteamProvider steamProvider, JsonExporter exporter) {
        return Command.builder()
                .name("all")
                .group(GROUP)
                .description("Download from every provider with credentials and merge matching games")
                .help("Fetches each provider you have credentials for (PSN via --npsso; Steam via "
                        + "--steam-cookie, or --steam-api-key + --steamid) and writes one merged "
                        + "document grouping the same game across platforms. --aliases <file> maps "
                        + "'platform:gameId' to a forced match key. --langs en,nl fetches several "
                        + "languages; an existing --out is reused so only missing data is fetched.")
                .options(
                        option("npsso", "PSN npsso cookie (or env PSN_NPSSO)", null),
                        option("steam-cookie", "steamLoginSecure cookie (or env STEAM_COOKIE)", null),
                        option("steam-api-key", "Steam Web API key (or env STEAM_API_KEY)", null),
                        option("steamid", "SteamID64 or vanity (or env STEAM_STEAMID)", null),
                        option("aliases", "JSON file mapping 'platform:gameId' -> match key", null),
                        option("download-images", "Directory to mirror all game images into (skips existing)", null),
                        langsOption(),
                        refreshOption(),
                        option("out", "Output file; prints to stdout when omitted", null)
                )
                .execute(ctx -> {
                    runAll(psnProvider, steamProvider, exporter, ctx);
                });
    }

    private void runAll(PsnProvider psn, SteamProvider steam, JsonExporter exporter, CommandContext ctx) {
        FetchOptions opts = buildOptions(ctx);
        if (!opts.prior().isEmpty()) {
            System.err.println("Reusing cached texts/images for " + opts.prior().size()
                    + " games from " + value(ctx, "out") + ".");
        }

        List<TrophyExport> exports = new ArrayList<>();

        String npsso = resolve(value(ctx, "npsso"), "PSN_NPSSO");
        if (npsso != null) {
            Map<String, String> m = new HashMap<>();
            m.put("npsso", npsso);
            m.put("accountId", "me");
            fetchInto(exports, psn, m, opts);
        }

        String steamCookie = resolve(value(ctx, "steam-cookie"), "STEAM_COOKIE");
        String steamKey = resolve(value(ctx, "steam-api-key"), "STEAM_API_KEY");
        if (steamCookie != null || steamKey != null) {
            Map<String, String> m = new HashMap<>();
            m.put("cookie", steamCookie);
            m.put("apiKey", steamKey);
            m.put("steamId", resolve(value(ctx, "steamid"), "STEAM_STEAMID"));
            fetchInto(exports, steam, m, opts);
        }

        if (exports.isEmpty()) {
            throw new RuntimeException("No provider credentials given. Provide e.g. --npsso and/or --steam-cookie.");
        }

        MergedExport merged = TrophyMerger.merge(exports, loadAliases(value(ctx, "aliases")),
                opts.languages(), Instant.now().toString());

        String out = value(ctx, "out");
        if (out == null || out.isBlank()) {
            ctx.outputWriter().println(exporter.toJson(merged));
        } else {
            Path path = Path.of(out);
            try {
                exporter.write(merged, path);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            long multi = merged.games().stream().filter(g -> g.sources().size() > 1).count();
            ctx.outputWriter().println("Wrote " + merged.games().size() + " merged games ("
                    + multi + " multi-source) to " + path.toAbsolutePath());
        }

        String imageDir = value(ctx, "download-images");
        if (imageDir != null && !imageDir.isBlank()) {
            ImageDownloader.Result r = ImageDownloader.download(merged, Path.of(imageDir));
            System.err.println("Images: downloaded " + r.downloaded() + ", skipped " + r.skipped()
                    + " (already present), failed " + r.failed() + " -> "
                    + Path.of(imageDir).toAbsolutePath());
        }
    }

    /** Fetches one provider; a failure is reported but doesn't abort the others. */
    private static void fetchInto(List<TrophyExport> exports, TrophyProvider provider,
                                  Map<String, String> values, FetchOptions opts) {
        try {
            exports.add(provider.fetch(new AuthConfig(values), opts));
        } catch (Exception e) {
            System.err.println("Skipped " + provider.platform() + ": " + describe(e));
        }
    }

    /** A non-null, human-readable description of a throwable (message or type). */
    private static String describe(Throwable t) {
        return t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName();
    }

    /** Builds the per-fetch options: requested languages and the reuse cache. */
    private static FetchOptions buildOptions(CommandContext ctx) {
        List<String> languages = parseLanguages(resolve(value(ctx, "langs"), "THROPHIES_LANGS"));
        PriorExport prior = refreshRequested(ctx) ? PriorExport.empty() : PriorExport.load(outPath(ctx));
        return new FetchOptions(languages, prior);
    }

    /** Parses a comma-separated language list (lower-cased, de-duplicated); defaults to "en". */
    private static List<String> parseLanguages(String csv) {
        if (csv == null || csv.isBlank()) {
            return List.of("en");
        }
        List<String> languages = new ArrayList<>();
        for (String part : csv.split(",")) {
            String lang = part.trim().toLowerCase(Locale.ROOT);
            if (!lang.isEmpty() && !languages.contains(lang)) {
                languages.add(lang);
            }
        }
        return languages.isEmpty() ? List.of("en") : languages;
    }

    /** True when --refresh was given a truthy value (anything but "false"). */
    private static boolean refreshRequested(CommandContext ctx) {
        String v = value(ctx, "refresh");
        return v != null && !v.equalsIgnoreCase("false");
    }

    private static Path outPath(CommandContext ctx) {
        String out = value(ctx, "out");
        return (out == null || out.isBlank()) ? null : Path.of(out);
    }

    /** Loads the optional alias override file ("platform:gameId" -> match key). */
    @SuppressWarnings("unchecked")
    private static Map<String, String> loadAliases(String path) {
        if (path == null || path.isBlank()) {
            return Map.of();
        }
        try {
            return new JsonMapper().readValue(Files.readString(Path.of(path)), Map.class);
        } catch (Exception e) {
            System.err.println("Could not read aliases file: " + describe(e));
            return Map.of();
        }
    }

    private static CommandOption option(String longName, String description, String defaultValue) {
        return CommandOption.with()
                .longName(longName)
                .description(description)
                .defaultValue(defaultValue)
                .type(String.class)
                .build();
    }

    private static CommandOption langsOption() {
        return option("langs", "Comma-separated language codes for trophy texts, e.g. en,nl "
                + "(or env THROPHIES_LANGS); first is canonical", null);
    }

    private static CommandOption refreshOption() {
        return option("refresh", "Ignore cached texts/images in --out and re-fetch everything", null);
    }

    /** Reads an option's parsed value, falling back to its default. */
    private static String value(CommandContext ctx, String longName) {
        CommandOption opt = ctx.getOptionByLongName(longName);
        if (opt == null) {
            return null;
        }
        return opt.value() != null ? opt.value() : opt.defaultValue();
    }

    /** Returns the explicit value, falling back to an environment variable. */
    private static String resolve(String explicit, String envVar) {
        if (explicit != null && !explicit.isBlank()) {
            return explicit;
        }
        return System.getenv(envVar);
    }

    /** Fetches the export and writes it to a file or stdout. */
    private static void run(TrophyProvider provider, JsonExporter exporter, Map<String, String> values,
                            String out, FetchOptions opts, CommandContext ctx) {
        if (!opts.prior().isEmpty()) {
            System.err.println("Reusing cached texts/images for " + opts.prior().size()
                    + " games from " + out + ".");
        }
        try {
            TrophyExport export = provider.fetch(new AuthConfig(values), opts);
            if (out == null || out.isBlank()) {
                ctx.outputWriter().println(exporter.toJson(export));
            } else {
                Path path = Path.of(out);
                exporter.write(export, path);
                ctx.outputWriter().println(
                        "Wrote " + export.games().size() + " games to " + path.toAbsolutePath());
            }
        } catch (Exception e) {
            // Surface as a failed command (non-zero exit) with a clear message.
            throw new RuntimeException(provider.platform() + " download failed: " + describe(e), e);
        }
    }
}
