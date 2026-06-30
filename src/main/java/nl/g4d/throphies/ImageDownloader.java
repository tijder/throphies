package nl.g4d.throphies;

import nl.g4d.throphies.model.Images;
import nl.g4d.throphies.model.MergedExport;
import nl.g4d.throphies.model.MergedExport.MergedGame.Source;
import nl.g4d.throphies.model.Trophy;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Downloads the artwork referenced by a {@link MergedExport} into a local mirror
 * directory. Game art goes to {@code <dir>/<platform>/<sourceId>/<file>} and each
 * trophy icon to {@code <dir>/<platform>/<sourceId>/trophies/<file>}. Existing,
 * non-empty files are skipped, so re-runs only fetch what's new.
 */
final class ImageDownloader {

    /** Higher than CPU count because downloads are I/O-bound. */
    private static final int PARALLELISM = 32;

    private ImageDownloader() {
    }

    record Result(int downloaded, int skipped, int failed) {
    }

    static Result download(MergedExport merged, Path dir) {
        // Unique target path -> source url (dedup; same path never fetched twice).
        Map<Path, String> jobs = new LinkedHashMap<>();
        for (var game : merged.games()) {
            for (Source source : game.sources()) {
                String base = source.platform() + "/" + safe(source.id()) + "/";
                put(jobs, dir, base, source.iconUrl());
                Images img = source.images();
                if (img != null) {
                    put(jobs, dir, base, img.cover());
                    put(jobs, dir, base, img.background());
                    put(jobs, dir, base, img.logo());
                    put(jobs, dir, base, img.header());
                }
                if (source.trophies() != null) {
                    String trophyBase = base + "trophies/";
                    for (Trophy trophy : source.trophies()) {
                        put(jobs, dir, trophyBase, trophy.iconUrl());
                    }
                }
            }
        }

        AtomicInteger downloaded = new AtomicInteger();
        AtomicInteger skipped = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();
        ForkJoinPool pool = new ForkJoinPool(PARALLELISM);
        try {
            pool.submit(() -> jobs.entrySet().parallelStream().forEach(e -> {
                Path target = e.getKey();
                try {
                    if (Files.exists(target) && Files.size(target) > 0) {
                        skipped.incrementAndGet();
                        return;
                    }
                    Files.createDirectories(target.getParent());
                    if (fetch(e.getValue(), target)) {
                        downloaded.incrementAndGet();
                    } else {
                        failed.incrementAndGet();
                    }
                } catch (Exception ex) {
                    failed.incrementAndGet();
                }
            })).join();
        } finally {
            pool.shutdown();
        }
        return new Result(downloaded.get(), skipped.get(), failed.get());
    }

    private static void put(Map<Path, String> jobs, Path dir, String base, String url) {
        if (url == null || url.isBlank()) {
            return;
        }
        jobs.putIfAbsent(dir.resolve(base + basename(url)), url);
    }

    /** Last path segment of the URL (query stripped); falls back to a hash. */
    private static String basename(String url) {
        String u = url;
        int q = u.indexOf('?');
        if (q >= 0) {
            u = u.substring(0, q);
        }
        int slash = u.lastIndexOf('/');
        String name = slash >= 0 ? u.substring(slash + 1) : u;
        return name.isBlank() ? Integer.toHexString(url.hashCode()) : name;
    }

    private static String safe(String id) {
        return id == null ? "unknown" : id.replaceAll("[^A-Za-z0-9_.-]", "_");
    }

    private static boolean fetch(String url, Path target) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) URI.create(url).toURL().openConnection();
        conn.setInstanceFollowRedirects(true);
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(20000);
        conn.setRequestProperty("User-Agent", "Mozilla/5.0");
        try {
            if (conn.getResponseCode() != 200) {
                return false;
            }
            try (InputStream in = conn.getInputStream()) {
                Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } finally {
            conn.disconnect();
        }
    }
}
