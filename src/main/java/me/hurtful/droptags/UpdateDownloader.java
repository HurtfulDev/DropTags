package me.hurtful.droptags;

import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

/**
 * Fetches the latest published jar into Bukkit's update folder, where the
 * server swaps it in on the next restart. Downloads go through spiget.org
 * (the community mirror) because SpigotMC itself sits behind Cloudflare
 * and refuses non-browser downloads. Every download is verified to be a
 * real DropTags jar of the expected version before it is staged.
 */
final class UpdateDownloader {

    enum Status { DOWNLOADED, ALREADY_STAGED, MIRROR_BEHIND, FAILED }

    record Result(Status status, String version) {
    }

    private static final Duration TIMEOUT = Duration.ofSeconds(30);
    private static final long MAX_BYTES = 8L * 1024 * 1024;
    private static final String DOWNLOAD_URL =
            "https://api.spiget.org/v2/resources/" + VersionCheck.SPIGOT_RESOURCE_ID + "/versions/latest/download";

    private final DropTagsPlugin plugin;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(TIMEOUT)
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    UpdateDownloader(DropTagsPlugin plugin) {
        this.plugin = plugin;
    }

    /** Blocking - call async. Downloads from the check's direct URL (GitHub) or the Spiget mirror. */
    Result download(VersionCheck.Result check) {
        String latestVersion = check.remoteLatest();
        File updateDir = new File(plugin.getDataFolder().getParentFile(), Bukkit.getUpdateFolder());
        File target = new File(updateDir, plugin.pluginJar().getName());

        String staged = readDropTagsVersion(target);
        if (staged != null && VersionCheck.compare(staged, latestVersion) >= 0) {
            return new Result(Status.ALREADY_STAGED, staged);
        }
        if (!updateDir.isDirectory() && !updateDir.mkdirs()) {
            return new Result(Status.FAILED, null);
        }

        String url = check.downloadUrl() != null ? check.downloadUrl() : DOWNLOAD_URL;
        File temp = new File(updateDir, target.getName() + ".part");
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(TIMEOUT)
                    .header("User-Agent", "DropTags/" + plugin.getPluginMeta().getVersion() + " self-updater")
                    .GET()
                    .build();
            HttpResponse<InputStream> response = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
            if (response.statusCode() != 200) {
                return new Result(Status.FAILED, null);
            }
            try (InputStream in = response.body(); OutputStream out = Files.newOutputStream(temp.toPath())) {
                byte[] buffer = new byte[8192];
                long total = 0;
                int read;
                while ((read = in.read(buffer)) != -1) {
                    total += read;
                    if (total > MAX_BYTES) {
                        throw new IOException("download exceeded the size cap");
                    }
                    out.write(buffer, 0, read);
                }
            }

            String downloaded = readDropTagsVersion(temp);
            if (downloaded == null) {
                Files.deleteIfExists(temp.toPath());
                return new Result(Status.FAILED, null); // not a DropTags jar (error page, corrupt file...)
            }
            if (VersionCheck.compare(downloaded, latestVersion) < 0) {
                Files.deleteIfExists(temp.toPath());
                return new Result(Status.MIRROR_BEHIND, downloaded);
            }
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            plugin.getLogger().info("Downloaded DropTags v" + downloaded + " to " + target.getPath()
                    + " - it will be applied on the next restart.");
            return new Result(Status.DOWNLOADED, downloaded);
        } catch (IOException ex) {
            cleanup(temp);
            plugin.getLogger().warning("Update download failed: " + ex.getMessage());
            return new Result(Status.FAILED, null);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            cleanup(temp);
            return new Result(Status.FAILED, null);
        }
    }

    private static void cleanup(File temp) {
        try {
            Files.deleteIfExists(temp.toPath());
        } catch (IOException ignored) {
        }
    }

    /** Version inside the jar's plugin.yml, or null if absent or not DropTags. */
    private String readDropTagsVersion(File file) {
        if (!file.isFile()) {
            return null;
        }
        try (JarFile jar = new JarFile(file)) {
            JarEntry entry = jar.getJarEntry("plugin.yml");
            if (entry == null) {
                return null;
            }
            try (InputStreamReader reader = new InputStreamReader(jar.getInputStream(entry), StandardCharsets.UTF_8)) {
                YamlConfiguration description = YamlConfiguration.loadConfiguration(reader);
                if (!plugin.getName().equals(description.getString("name"))) {
                    return null;
                }
                return description.getString("version");
            }
        } catch (IOException ex) {
            return null;
        }
    }
}
