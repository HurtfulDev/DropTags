package me.hurtful.droptags;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Arrays;
import java.util.Locale;

/**
 * Finds the latest published DropTags release. Two sources, in order:
 * <ul>
 *   <li><b>GitHub Releases</b> - real-time and canonical (Spigot's API can
 *       lag a fresh update by up to an hour), and release assets download
 *       directly without Cloudflare in the way;</li>
 *   <li><b>SpigotMC's legacy update API</b> - automatic fallback when the
 *       GitHub lookup is disabled or unreachable.</li>
 * </ul>
 * Lookups block, so always call {@link #refresh()} off the main thread.
 */
final class VersionCheck {

    /**
     * This plugin's SpigotMC resource id:
     * https://www.spigotmc.org/resources/137156/
     * Hardcoded on purpose: the id is part of the plugin, not something
     * server owners should be able to repoint. Setting it to 0 disables
     * the lookup entirely.
     */
    static final int SPIGOT_RESOURCE_ID = 137156;

    /**
     * GitHub repository ("owner/name", e.g. "hurtful/DropTags") whose
     * latest release is treated as the canonical newest version. Empty
     * disables the GitHub source and the checker uses Spigot alone.
     */
    static final String GITHUB_REPO = "HurtfulDev/DropTags";

    enum Remote { DISABLED, FAILED, CHECKED }

    record Result(String running, Remote remote, String remoteLatest, String downloadUrl) {

        /** A release newer than what is running has been published. */
        boolean outdated() {
            return remote == Remote.CHECKED && remoteLatest != null && compare(remoteLatest, running) > 0;
        }

        /** The running build is newer than anything published. */
        boolean aheadOfSpigot() {
            return remote == Remote.CHECKED && remoteLatest != null && compare(running, remoteLatest) > 0;
        }
    }

    private record GithubRelease(String version, String jarUrl) {
    }

    private static final Duration TIMEOUT = Duration.ofSeconds(8);

    private final DropTagsPlugin plugin;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
    private volatile Result cached;

    VersionCheck(DropTagsPlugin plugin) {
        this.plugin = plugin;
    }

    /** Last completed check, or null if none has finished yet. */
    Result cached() {
        return cached;
    }

    /** Runs a (blocking) check and caches the result. Call async. */
    Result refresh() {
        String running = plugin.getPluginMeta().getVersion();

        boolean enabled = plugin.getConfig().getBoolean("update-check.enabled", true);
        boolean anySource = SPIGOT_RESOURCE_ID > 0 || !GITHUB_REPO.isEmpty();

        Remote remote;
        String remoteLatest = null;
        String downloadUrl = null;
        if (!enabled || !anySource) {
            remote = Remote.DISABLED;
        } else {
            GithubRelease github = GITHUB_REPO.isEmpty() ? null : fetchGithubLatest();
            if (github != null) {
                remoteLatest = github.version();
                downloadUrl = github.jarUrl();
            } else if (SPIGOT_RESOURCE_ID > 0) {
                remoteLatest = fetchSpigotLatest();
            }
            remote = remoteLatest == null ? Remote.FAILED : Remote.CHECKED;
        }

        Result result = new Result(running, remote, remoteLatest, downloadUrl);
        this.cached = result;
        return result;
    }

    /** Latest GitHub release: version (leading "v" stripped) + direct jar asset URL. */
    private GithubRelease fetchGithubLatest() {
        try {
            HttpRequest request = HttpRequest.newBuilder(
                            URI.create("https://api.github.com/repos/" + GITHUB_REPO + "/releases/latest"))
                    .timeout(TIMEOUT)
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "DropTags/" + plugin.getPluginMeta().getVersion() + " update check")
                    .GET()
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                return null;
            }
            JsonObject release = JsonParser.parseString(response.body()).getAsJsonObject();
            JsonElement tag = release.get("tag_name");
            if (tag == null || tag.isJsonNull()) {
                return null;
            }
            String version = tag.getAsString().trim();
            if (version.regionMatches(true, 0, "v", 0, 1)) {
                version = version.substring(1);
            }
            if (version.isEmpty() || version.length() > 32) {
                return null;
            }

            String jarUrl = null;
            JsonElement assets = release.get("assets");
            if (assets != null && assets.isJsonArray()) {
                for (JsonElement element : assets.getAsJsonArray()) {
                    JsonObject asset = element.getAsJsonObject();
                    JsonElement name = asset.get("name");
                    JsonElement url = asset.get("browser_download_url");
                    if (name != null && url != null
                            && name.getAsString().toLowerCase(Locale.ROOT).endsWith(".jar")) {
                        jarUrl = url.getAsString();
                        break;
                    }
                }
            }
            return new GithubRelease(version, jarUrl);
        } catch (IOException ex) {
            return null;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return null;
        } catch (RuntimeException ex) {
            return null; // malformed JSON
        }
    }

    /** Asks SpigotMC for the latest release's version name, or null on any failure. */
    private String fetchSpigotLatest() {
        try {
            HttpRequest request = HttpRequest.newBuilder(
                            URI.create("https://api.spigotmc.org/legacy/update.php?resource=" + SPIGOT_RESOURCE_ID))
                    .timeout(TIMEOUT)
                    .header("User-Agent", "DropTags/" + plugin.getPluginMeta().getVersion() + " update check")
                    .GET()
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                return null;
            }
            String body = response.body().trim();
            if (body.isEmpty() || body.length() > 32 || body.indexOf('<') >= 0) {
                return null; // error page or nonsense, not a version
            }
            return body;
        } catch (IOException ex) {
            return null;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return null;
        }
    }

    /** Compares dotted numeric versions; "1.10" beats "1.9", missing segments count as 0. */
    static int compare(String a, String b) {
        long[] left = segments(a);
        long[] right = segments(b);
        for (int i = 0; i < Math.max(left.length, right.length); i++) {
            long x = i < left.length ? left[i] : 0;
            long y = i < right.length ? right[i] : 0;
            if (x != y) {
                return Long.compare(x, y);
            }
        }
        return 0;
    }

    private static long[] segments(String version) {
        return Arrays.stream(version.split("[^0-9]+"))
                .filter(part -> !part.isEmpty())
                .mapToLong(Long::parseLong)
                .toArray();
    }
}
