package dev.activemaces.update;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.activemaces.ActiveMacesPlugin;
import dev.activemaces.config.ActiveMacesConfig;
import dev.activemaces.config.ConfigEnums.RestartMode;
import dev.activemaces.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.management.ManagementFactory;
import java.net.URI;
import java.net.URL;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.stream.Stream;

/**
 * GitHub-release self-update engine.
 *
 * <p>Checks the latest release, downloads and cryptographically verifies the release jar, validates
 * its plugin.yml, stages it, then replaces the currently loaded plugin jar and restarts the server.
 * With zero players online the restart is immediate after the empty-confirm / countdown windows;
 * with players online the engine waits for the next confirmed zero-player window (optionally only
 * inside a maintenance window).</p>
 */
public final class UpdateService {

    private static final String USER_AGENT = "ActiveMaces-UpdateEngine/1.1 (Paper; +https://github.com/chiragwastaken/ActiveMaces)";
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    public static final class StagedUpdate {
        public final String version;
        public final String tag;
        public final String assetName;
        public final String downloadUrl;
        public final String sha256;
        public final String releaseUrl;
        public final long stagedAt;
        public final Path jarPath;

        StagedUpdate(String version, String tag, String assetName, String downloadUrl, String sha256,
                     String releaseUrl, long stagedAt, Path jarPath) {
            this.version = version;
            this.tag = tag;
            this.assetName = assetName;
            this.downloadUrl = downloadUrl;
            this.sha256 = sha256;
            this.releaseUrl = releaseUrl;
            this.stagedAt = stagedAt;
            this.jarPath = jarPath;
        }
    }

    private static final class ReleaseInfo {
        String version;
        String tag;
        String assetName;
        String downloadUrl;
        String sha256;
        long size;
        String releaseUrl;
        String notes;
    }

    private static final class RestartLaunch {
        final String exe;
        final List<String> args;
        final String shellCommand; // non-null for user-configured shell commands on POSIX

        RestartLaunch(String exe, List<String> args, String shellCommand) {
            this.exe = exe;
            this.args = args == null ? List.of() : new ArrayList<>(args);
            this.shellCommand = shellCommand;
        }
    }

    private final ActiveMacesPlugin plugin;
    private final Path updateDir;
    private final Path pendingDir;
    private final Path backupDir;
    private final Path markerFile;
    private final Path receiptFile;
    private final Path applyLogFile;
    private final Path consoleLogFile;
    private final Path consoleErrFile;
    private final HttpClient http;
    private final ExecutorService executor;
    private final AtomicBoolean checking = new AtomicBoolean(false);
    private final AtomicBoolean downloading = new AtomicBoolean(false);
    private final AtomicBoolean applyInProgress = new AtomicBoolean(false);

    private volatile StagedUpdate staged;
    private volatile String latestVersion = "";
    private volatile String latestTag = "";
    private volatile String latestReleaseUrl = "";
    private volatile String latestDownloadUrl = "";
    private volatile String lastError = "";
    private volatile String statusMessage = "Idle";
    private volatile long lastCheckAt;
    private volatile long emptySince;
    private volatile long countdownStartedAt;
    private volatile long forceApplyAt;
    private volatile long applyBlockedUntil;
    private volatile boolean manualApplyRequested;
    private volatile boolean restartPending;
    private volatile BukkitTask checkTask;
    private volatile BukkitTask monitorTask;

    public UpdateService(ActiveMacesPlugin plugin) {
        this.plugin = plugin;
        this.updateDir = plugin.getDataFolder().toPath().resolve("update");
        this.pendingDir = updateDir.resolve("pending");
        this.backupDir = updateDir.resolve("backups");
        this.markerFile = updateDir.resolve("pending-update.yml");
        this.receiptFile = updateDir.resolve("install-receipt.yml");
        this.applyLogFile = updateDir.resolve("apply-update.log");
        this.consoleLogFile = updateDir.resolve("console.log");
        this.consoleErrFile = updateDir.resolve("console-error.log");
        this.executor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "ActiveMaces-Updater");
            thread.setDaemon(true);
            return thread;
        });
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    // ------------------------------------------------------------------
    // Lifecycle
    // ------------------------------------------------------------------

    public void initialize() {
        try {
            Files.createDirectories(pendingDir);
            Files.createDirectories(backupDir);
        } catch (IOException exception) {
            plugin.getLogger().warning("Could not create update directories: " + exception.getMessage());
        }
        auditInstallReceipt();
        loadPendingFromDisk();
        startMonitorTask();
        scheduleCheckTask();
        plugin.getLogger().info("Auto-update engine ready — current v" + currentVersion()
                + (staged == null ? ", no staged update." : ", resuming staged v" + staged.version + "."));
    }

    public void shutdown() {
        if (checkTask != null) {
            checkTask.cancel();
            checkTask = null;
        }
        if (monitorTask != null) {
            monitorTask.cancel();
            monitorTask = null;
        }
        executor.shutdownNow();
    }

    /** Called after config reloads / GUI edits so interval changes take effect immediately. */
    public void onConfigChanged() {
        scheduleCheckTask();
        refreshGuiLater();
    }

    private void startMonitorTask() {
        if (monitorTask != null) monitorTask.cancel();
        monitorTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickMonitor, 20L, 20L);
    }

    private void scheduleCheckTask() {
        if (checkTask != null) {
            checkTask.cancel();
            checkTask = null;
        }
        ActiveMacesConfig.AutoUpdate cfg = plugin.config().get().autoUpdate;
        if (!cfg.enabled) return;
        long delayTicks = Math.max(1L, cfg.initialDelaySeconds * 20L);
        long periodTicks = Math.max(1L, cfg.checkIntervalMinutes) * 60L * 20L;
        checkTask = Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, () -> checkNow(null, false), delayTicks, periodTicks);
    }

    private void auditInstallReceipt() {
        if (!Files.isRegularFile(receiptFile)) return;
        try {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.load(receiptFile.toFile());
            String from = yaml.getString("from", "?");
            String to = yaml.getString("to", "?");
            audit("UPDATE_APPLIED", "SYSTEM", null, "Plugin jar replaced and server restarted: v" + from + " -> v" + to + " (now running v" + currentVersion() + ")");
            plugin.getLogger().info("Previous auto-update completed: v" + from + " -> v" + to + " (running v" + currentVersion() + ").");
        } catch (Exception exception) {
            plugin.getLogger().warning("Could not read install receipt: " + exception.getMessage());
        }
        try {
            Files.deleteIfExists(receiptFile);
        } catch (IOException ignored) {
        }
    }

    private void loadPendingFromDisk() {
        if (Files.isRegularFile(markerFile)) {
            try {
                YamlConfiguration yaml = new YamlConfiguration();
                yaml.load(markerFile.toFile());
                String version = VersionUtil.normalize(yaml.getString("version", ""));
                String tag = yaml.getString("tag", version);
                String asset = yaml.getString("asset-name", "");
                String url = yaml.getString("download-url", "");
                String sha = yaml.getString("sha256", "");
                String releaseUrl = yaml.getString("release-url", "");
                long stagedAt = yaml.getLong("staged-at", System.currentTimeMillis());
                Path jar = pendingDir.resolve(fileName(version));
                if (version.isBlank() || !Files.isRegularFile(jar) || !VersionUtil.isNewer(version, currentVersion())) {
                    clearStagedFiles();
                    statusMessage = "Idle";
                    return;
                }
                if (sha != null && !sha.isBlank() && !sha.equalsIgnoreCase(sha256(jar))) {
                    throw new IOException("Staged jar SHA-256 hash no longer matches the marker");
                }
                validatePluginJar(jar, version);
                staged = new StagedUpdate(version, tag, asset, url, sha, releaseUrl, stagedAt, jar);
                latestVersion = version;
                latestTag = tag;
                latestReleaseUrl = releaseUrl;
                latestDownloadUrl = url;
                lastCheckAt = stagedAt;
                statusMessage = "Update v" + version + " staged — waiting for install";
                plugin.getLogger().info("Resuming staged update v" + version + " from " + jar.getFileName() + ".");
                return;
            } catch (Exception exception) {
                plugin.getLogger().warning("Could not read staged update marker: " + exception.getMessage());
            }
        }
        clearStagedFiles();
    }

    // ------------------------------------------------------------------
    // Public state used by commands, GUI and PlaceholderAPI
    // ------------------------------------------------------------------

    public String currentVersion() {
        try {
            return plugin.getPluginMeta().getVersion();
        } catch (Throwable ignored) {
            return plugin.getDescription().getVersion();
        }
    }

    public StagedUpdate staged() {
        return staged;
    }

    public boolean hasStagedUpdate() {
        return staged != null;
    }

    public boolean isUpdateAvailable() {
        return !latestVersion.isBlank() && VersionUtil.isNewer(latestVersion, currentVersion()) && staged == null;
    }

    public String latestVersion() {
        return latestVersion;
    }

    public String latestTag() {
        return latestTag;
    }

    public String latestReleaseUrl() {
        return latestReleaseUrl;
    }

    public String lastError() {
        return lastError;
    }

    public String statusMessage() {
        return statusMessage;
    }

    public long lastCheckAt() {
        return lastCheckAt;
    }

    public boolean isChecking() {
        return checking.get();
    }

    public boolean isDownloading() {
        return downloading.get();
    }

    public boolean isRestartPending() {
        return restartPending;
    }

    public boolean isManualApplyRequested() {
        return manualApplyRequested;
    }

    public long forceApplyAt() {
        return forceApplyAt;
    }

    public String autoDetectedLaunchDescription() {
        RestartLaunch launch = detectLaunch();
        if (launch == null) return "not detected (supervisor restart recommended)";
        return launch.exe + " " + String.join(" ", launch.args);
    }

    public List<String> statusLines() {
        ActiveMacesConfig.AutoUpdate cfg = plugin.config().get().autoUpdate;
        List<String> lines = new ArrayList<>();
        lines.add("<gray>Running version: <white>v" + currentVersion() + "</white>");
        lines.add("<gray>Feed: <white>" + Text.safe(cfg.feedUrl.isBlank() ? "github.com/" + cfg.repository : cfg.feedUrl) + "</white>");
        lines.add("<gray>Latest known: " + (latestVersion.isBlank() ? "<dark_gray>not checked yet</dark_gray>" : "<white>v" + latestVersion + "</white> " + (VersionUtil.isNewer(latestVersion, currentVersion()) ? "<yellow>(newer)</yellow>" : "<green>(current)</green>")));
        lines.add("<gray>Last check: <white>" + (lastCheckAt == 0 ? "never" : Text.dateTime(lastCheckAt)) + "</white>" + (checking.get() ? " <yellow>(checking…)</yellow>" : "") + (downloading.get() ? " <yellow>(downloading…)</yellow>" : ""));
        if (staged != null) {
            lines.add("<green>Staged update: <white>v" + staged.version + "</white> <dark_gray>(" + staged.jarPath.getFileName() + ")</dark_gray></green>");
            if (restartPending) lines.add("<red>Restart in progress…</red>");
            else if (forceApplyAt > 0) lines.add("<red>Forced restart in <white>" + Math.max(0, (forceApplyAt - System.currentTimeMillis()) / 1000) + "s</white></red>");
            else if (countdownStartedAt > 0) lines.add("<yellow>Empty-server countdown active — restarting soon.</yellow>");
            else lines.add(manualApplyRequested ? "<yellow>Manual apply queued — waiting for 0 players.</yellow>" : "<yellow>Waiting for 0 players online (empty window).</yellow>");
        } else {
            lines.add("<gray>Staged update: <dark_gray>none</dark_gray>");
        }
        lines.add("<gray>Auto update: " + (cfg.enabled ? "<green>enabled</green>" : "<red>disabled</red>") + " <dark_gray>|</dark_gray> <gray>Auto install: " + (cfg.autoInstall ? "<green>on</green>" : "<red>off</red>") + " <dark_gray>|</dark_gray> <gray>Mode: <white>" + cfg.restartMode.label + "</white></gray>");
        lines.add("<gray>Empty confirm: <white>" + cfg.emptyConfirmSeconds + "s</white> <dark_gray>|</dark_gray> <gray>Restart delay: <white>" + cfg.restartDelaySeconds + "s</white> <dark_gray>|</dark_gray> <gray>Poll: <white>" + cfg.emptyPollSeconds + "s</white>");
        if (cfg.maintenanceWindowEnabled) {
            lines.add("<gray>Maintenance window: <white>" + cfg.maintenanceWindowStart + " – " + cfg.maintenanceWindowEnd + "</white> (only when 0 players)</gray>");
        }
        if (lastError != null && !lastError.isBlank()) lines.add("<red>Last error: " + Text.safe(lastError) + "</red>");
        return lines;
    }

    // ------------------------------------------------------------------
    // Release check and download
    // ------------------------------------------------------------------

    /** Schedules an asynchronous release check. Safe to call from the main thread. */
    public void checkNow(CommandSender feedback, boolean manual) {
        ActiveMacesConfig.AutoUpdate cfg = plugin.config().get().autoUpdate;
        if (!cfg.enabled && !manual) return;
        if (!checking.compareAndSet(false, true)) {
            if (manual) send(feedback, "<yellow>An update check is already running.</yellow>");
            return;
        }
        statusMessage = "Checking for updates…";
        executor.submit(() -> {
            try {
                ReleaseInfo info = fetchLatest(cfg);
                lastCheckAt = System.currentTimeMillis();
                latestVersion = info.version;
                latestTag = info.tag;
                latestReleaseUrl = info.releaseUrl;
                latestDownloadUrl = info.downloadUrl;
                lastError = "";

                int cmp = VersionUtil.compare(info.version, currentVersion());
                if (cmp <= 0) {
                    if (staged != null && VersionUtil.compare(staged.version, currentVersion()) <= 0) clearStaged(true);
                    statusMessage = "Up to date (v" + currentVersion() + ")";
                    plugin.getLogger().info("Update check: running v" + currentVersion() + ", latest release v" + info.version + " — up to date.");
                    if (manual) send(feedback, "<green>ActiveMaces is up to date</green> <gray>(running v" + currentVersion() + ", latest release v" + info.version + ").</gray>");
                    return;
                }

                if (staged != null && staged.version.equals(info.version) && Files.isRegularFile(staged.jarPath)) {
                    statusMessage = "Update v" + info.version + " is already staged";
                    if (manual) send(feedback, "<yellow>Update v" + info.version + " is already downloaded and staged.</yellow>");
                    return;
                }

                if (!cfg.enabled) {
                    statusMessage = "Update v" + info.version + " available (auto update disabled)";
                    if (manual) send(feedback, "<yellow>Update v" + info.version + " is available.</yellow> <gray>Enable Auto Update to download it.</gray>");
                    return;
                }

                plugin.getLogger().info("Update available: v" + currentVersion() + " -> v" + info.version + " (" + info.assetName + "). Downloading…");
                if (manual) send(feedback, "<gray>Update <white>v" + info.version + "</white> found — downloading and verifying…</gray>");
                statusMessage = "Downloading v" + info.version + "…";
                downloadAndStage(info, cfg);
                waitForEmptyOrAuto();
                String tail = cfg.autoInstall && cfg.restartMode != RestartMode.DISABLED
                        ? " <gray>It will install automatically at the next empty-server window.</gray>"
                        : " <gray>Automatic installation is off; apply it from the Update menu or with <white>/am update apply</white>.</gray>";
                if (manual) send(feedback, "<green>Update <white>v" + info.version + "</white> downloaded, verified and staged.</green>" + tail);
                plugin.getLogger().info("Update v" + info.version + " staged successfully.");
            } catch (Exception exception) {
                lastCheckAt = System.currentTimeMillis();
                String message = exception.getMessage() == null ? exception.getClass().getSimpleName() : exception.getMessage();
                lastError = message;
                statusMessage = "Update check failed: " + message;
                plugin.getLogger().warning("Update check failed: " + message);
                if (manual) send(feedback, "<red>Update check failed: " + Text.safe(message) + "</red>");
            } finally {
                checking.set(false);
                refreshGuiLater();
            }
        });
    }

    private ReleaseInfo fetchLatest(ActiveMacesConfig.AutoUpdate cfg) throws Exception {
        String url;
        if (cfg.feedUrl != null && !cfg.feedUrl.isBlank()) {
            url = cfg.feedUrl.trim();
            if (!(url.startsWith("https://") || url.startsWith("http://"))) {
                throw new IOException("feed-url must start with http:// or https://");
            }
        } else {
            String repo = cfg.repository == null ? "" : cfg.repository.trim();
            if (!repo.matches("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")) {
                throw new IOException("auto-update.repository must be in owner/repo form");
            }
            url = "https://api.github.com/repos/" + repo + "/releases/latest";
        }
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(20))
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", USER_AGENT)
                .GET().build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() == 404) throw new IOException("No published GitHub release was found");
        if (response.statusCode() == 403) throw new IOException("GitHub API refused the request (HTTP 403 — rate limit or access)");
        if (response.statusCode() != 200) throw new IOException("Release feed returned HTTP " + response.statusCode());

        JsonObject root = JsonParser.parseString(response.body()).getAsJsonObject();
        if (root.has("draft") && root.get("draft").getAsBoolean()) throw new IOException("Latest feed entry is a draft release");
        if (root.has("prerelease") && root.get("prerelease").getAsBoolean()) throw new IOException("Latest feed entry is a pre-release; publish a stable release to roll it out");
        if (!root.has("tag_name")) throw new IOException("Release JSON has no tag_name");
        String tag = root.get("tag_name").getAsString();
        String version = VersionUtil.normalize(tag);
        if (version.isBlank()) throw new IOException("Release tag '" + tag + "' is not a numeric version");
        if (!root.has("assets") || !root.get("assets").isJsonArray()) throw new IOException("Release has no assets");
        JsonArray assets = root.getAsJsonArray("assets");
        JsonObject chosen = null;
        for (JsonElement element : assets) {
            if (!element.isJsonObject()) continue;
            JsonObject asset = element.getAsJsonObject();
            String name = asset.has("name") ? asset.get("name").getAsString() : "";
            String lower = name.toLowerCase(Locale.ROOT);
            if (!lower.endsWith(".jar") || lower.contains("sources") || lower.contains("javadoc")) continue;
            if (chosen == null || (lower.contains("activemaces") && !chosen.get("name").getAsString().toLowerCase(Locale.ROOT).contains("activemaces"))) {
                chosen = asset;
            }
        }
        if (chosen == null || !chosen.has("browser_download_url")) throw new IOException("Release v" + version + " has no downloadable .jar asset");

        ReleaseInfo info = new ReleaseInfo();
        info.version = version;
        info.tag = tag;
        info.assetName = chosen.has("name") ? chosen.get("name").getAsString() : "ActiveMaces-" + version + ".jar";
        info.downloadUrl = chosen.get("browser_download_url").getAsString();
        info.size = chosen.has("size") ? chosen.get("size").getAsLong() : -1L;
        String digest = chosen.has("digest") && !chosen.get("digest").isJsonNull() ? chosen.get("digest").getAsString() : "";
        if (digest.toLowerCase(Locale.ROOT).startsWith("sha256:")) digest = digest.substring("sha256:".length());
        info.sha256 = digest.trim();
        info.releaseUrl = root.has("html_url") ? root.get("html_url").getAsString() : "";
        info.notes = root.has("body") && !root.get("body").isJsonNull() ? root.get("body").getAsString() : "";
        return info;
    }

    private void downloadAndStage(ReleaseInfo info, ActiveMacesConfig.AutoUpdate cfg) throws Exception {
        if (!downloading.compareAndSet(false, true)) throw new IOException("Another update download is already running");
        Path temp = pendingDir.resolve(fileName(info.version) + ".jar.tmp");
        try {
            Files.createDirectories(pendingDir);
            Files.deleteIfExists(temp);
            HttpRequest request = HttpRequest.newBuilder(URI.create(info.downloadUrl))
                    .timeout(Duration.ofSeconds(120))
                    .header("User-Agent", USER_AGENT)
                    .GET().build();
            HttpResponse<Path> response = http.send(request, HttpResponse.BodyHandlers.ofFile(temp,
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING));
            if (response.statusCode() != 200) throw new IOException("Update jar download returned HTTP " + response.statusCode());
            long actualSize = Files.size(temp);
            if (info.size > 0 && actualSize != info.size) {
                throw new IOException("Downloaded jar size mismatch (expected " + info.size + " bytes, got " + actualSize + ")");
            }
            if (actualSize < 10_000) throw new IOException("Downloaded jar is unexpectedly small (" + actualSize + " bytes)");
            String actualSha = sha256(temp);
            if (info.sha256 != null && !info.sha256.isBlank() && !info.sha256.equalsIgnoreCase(actualSha)) {
                throw new IOException("SHA-256 mismatch for downloaded update jar");
            }
            validatePluginJar(temp, info.version);
            Path finalJar = pendingDir.resolve(fileName(info.version));
            Files.move(temp, finalJar, StandardCopyOption.REPLACE_EXISTING);

            // Remove any older staged jars before publishing the new staged update.
            try (Stream<Path> stream = Files.list(pendingDir)) {
                stream.filter(Files::isRegularFile).filter(path -> !path.equals(finalJar)).forEach(path -> {
                    try {
                        Files.deleteIfExists(path);
                    } catch (IOException ignored) {
                    }
                });
            }

            StagedUpdate next = new StagedUpdate(info.version, info.tag, info.assetName, info.downloadUrl,
                    actualSha, info.releaseUrl, System.currentTimeMillis(), finalJar);
            staged = next;
            manualApplyRequested = false;
            forceApplyAt = 0L;
            applyBlockedUntil = 0L;
            emptySince = 0L;
            countdownStartedAt = 0L;
            saveMarker(next);
            statusMessage = "Update v" + info.version + " staged";
            audit("UPDATE_STAGED", "SYSTEM", null, "v" + info.version + " downloaded from " + info.downloadUrl
                    + " (" + info.assetName + ", " + actualSize + " bytes, sha256=" + actualSha + ") and staged for self-install");
            refreshGuiLater();
        } finally {
            downloading.set(false);
            try {
                Files.deleteIfExists(temp);
            } catch (IOException ignored) {
            }
        }
    }

    private void validatePluginJar(Path jar, String expectedVersion) throws IOException {
        try (JarFile jarFile = new JarFile(jar.toFile())) {
            JarEntry entry = jarFile.getJarEntry("plugin.yml");
            if (entry == null) throw new IOException("Update jar has no plugin.yml");
            YamlConfiguration yaml = new YamlConfiguration();
            try (InputStream input = jarFile.getInputStream(entry);
                 InputStreamReader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
                yaml.load(reader);
            } catch (Exception exception) {
                throw new IOException("Update jar plugin.yml is invalid: " + exception.getMessage());
            }
            String name = yaml.getString("name", "");
            String main = yaml.getString("main", "");
            String version = VersionUtil.normalize(yaml.getString("version", ""));
            if (!name.equalsIgnoreCase("ActiveMaces")) throw new IOException("Update jar is not ActiveMaces (plugin.yml name=" + name + ")");
            if (main.isBlank()) throw new IOException("Update jar plugin.yml has no main class");
            if (jarFile.getJarEntry(main.replace('.', '/') + ".class") == null) {
                throw new IOException("Update jar is missing its main class " + main);
            }
            if (!version.equals(VersionUtil.normalize(expectedVersion))) {
                throw new IOException("Update jar version v" + version + " does not match release v" + VersionUtil.normalize(expectedVersion));
            }
        }
    }

    // ------------------------------------------------------------------
    // Empty-server restart scheduler
    // ------------------------------------------------------------------

    private void waitForEmptyOrAuto() {
        emptySince = 0L;
        countdownStartedAt = 0L;
        forceApplyAt = 0L;
    }

    private void tickMonitor() {
        if (restartPending) return;
        long now = System.currentTimeMillis();
        StagedUpdate current = staged;
        if (current == null) {
            emptySince = 0L;
            countdownStartedAt = 0L;
            forceApplyAt = 0L;
            return;
        }
        ActiveMacesConfig.AutoUpdate cfg = plugin.config().get().autoUpdate;
        if (now < applyBlockedUntil && forceApplyAt == 0L) return;

        if (forceApplyAt > 0L) {
            if (cfg.restartMode == RestartMode.DISABLED) {
                forceApplyAt = 0L;
                return;
            }
            if (now >= forceApplyAt) {
                forceApplyAt = 0L;
                initiateApply(true, "forced admin apply");
            }
            return;
        }

        boolean autoEligible = cfg.enabled && cfg.autoInstall && cfg.restartMode != RestartMode.DISABLED;
        boolean eligible = manualApplyRequested ? cfg.restartMode != RestartMode.DISABLED : autoEligible;
        if (!eligible) {
            emptySince = 0L;
            countdownStartedAt = 0L;
            return;
        }

        int online = Bukkit.getOnlinePlayers().size();
        if (online > 0) {
            if (countdownStartedAt != 0L) {
                countdownStartedAt = 0L;
                emptySince = 0L;
                plugin.getLogger().info("Auto-update restart cancelled: a player joined. Waiting for the next empty-server window.");
                broadcast(cfgPrefix() + "<yellow>Automatic update restart cancelled because a player joined. It will retry when the server is empty again.</yellow>");
                audit("UPDATE_RESTART_DEFERRED", "SYSTEM", null, "v" + current.version + " restart cancelled because a player joined; waiting for the next empty-server window");
                refreshGuiLater();
            }
            emptySince = 0L;
            return;
        }

        if (emptySince == 0L) {
            emptySince = now;
            plugin.getLogger().info("Auto-update v" + current.version + " is staged and the server is empty; confirming empty window for "
                    + cfg.emptyConfirmSeconds + "s.");
            audit("UPDATE_EMPTY_WINDOW", "SYSTEM", null, "Server empty; confirming update v" + current.version + " for " + cfg.emptyConfirmSeconds + "s before restart");
        }
        if (!manualApplyRequested && cfg.maintenanceWindowEnabled && !insideMaintenanceWindow(cfg, now)) {
            countdownStartedAt = 0L;
            return;
        }
        if (now - emptySince < cfg.emptyConfirmSeconds * 1000L) return;

        if (countdownStartedAt == 0L) {
            countdownStartedAt = now;
            plugin.getLogger().info("Empty-server window confirmed. Auto-updating to v" + current.version + " and restarting in " + cfg.restartDelaySeconds + "s.");
            audit("UPDATE_RESTART_SCHEDULED", "SYSTEM", null, "Empty window confirmed; restarting in " + cfg.restartDelaySeconds + "s to install v" + current.version);
            refreshGuiLater();
        }
        if (now - countdownStartedAt >= cfg.restartDelaySeconds * 1000L) {
            initiateApply(false, manualApplyRequested ? "manual apply at empty-server window" : "empty-server window");
        }
    }

    public static boolean insideMaintenanceWindow(ActiveMacesConfig.AutoUpdate cfg, long epochMillis) {
        try {
            LocalTime start = LocalTime.parse(cfg.maintenanceWindowStart.trim(), TIME);
            LocalTime end = LocalTime.parse(cfg.maintenanceWindowEnd.trim(), TIME);
            LocalTime now = Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).toLocalTime();
            int s = start.getHour() * 60 + start.getMinute();
            int e = end.getHour() * 60 + end.getMinute();
            int n = now.getHour() * 60 + now.getMinute();
            if (s == e) return true;
            if (s < e) return n >= s && n < e;
            return n >= s || n < e; // overnight window
        } catch (Exception exception) {
            return true;
        }
    }

    /** Starts a 5-second forced restart countdown using the staged jar, even with players online. */
    public boolean requestApply(CommandSender sender, boolean force) {
        StagedUpdate current = staged;
        if (current == null) {
            send(sender, "<red>There is no staged update to install.</red>");
            return false;
        }
        ActiveMacesConfig.AutoUpdate cfg = plugin.config().get().autoUpdate;
        if (cfg.restartMode == RestartMode.DISABLED) {
            send(sender, "<red>Restart mode is DISABLED. Choose AUTO, SUPERVISOR or COMMAND in the Update menu first.</red>");
            return false;
        }
        if (restartPending) {
            send(sender, "<yellow>An update restart is already in progress.</yellow>");
            return false;
        }
        applyBlockedUntil = 0L;
        if (!force) {
            manualApplyRequested = true;
            emptySince = 0L;
            countdownStartedAt = 0L;
            forceApplyAt = 0L;
            int online = Bukkit.getOnlinePlayers().size();
            audit("UPDATE_MANUAL_APPLY_QUEUED", actorName(sender), null, "Queued manual install of v" + current.version + " (players online=" + online + ")");
            send(sender, online == 0
                    ? "<green>Update v" + current.version + " queued — installing and restarting after the empty-server confirmation.</green>"
                    : "<yellow>Update v" + current.version + " queued — it will install automatically when the server becomes empty for "
                    + cfg.emptyConfirmSeconds + "s (+" + cfg.restartDelaySeconds + "s countdown). Use <white>--force</white> to restart now.</yellow>");
            refreshGuiLater();
            return true;
        }
        forceApplyAt = System.currentTimeMillis() + 5000L;
        manualApplyRequested = true;
        String actor = actorName(sender);
        audit("UPDATE_FORCE_APPLY", actor, null, "Forced restart scheduled in 5s to install v" + current.version);
        broadcast(cfgPrefix() + "<red><bold>UPDATE RESTART</bold></red> <gray>» Installing ActiveMaces</gray> <white>v" + Text.safe(current.version)
                + "</white> <gray>— restarting in</gray> <yellow>5s</yellow><gray>.</gray>");
        plugin.getLogger().warning("Forced update restart requested by " + actor + " — installing v" + current.version + " in 5 seconds.");
        refreshGuiLater();
        return true;
    }

    public boolean cancelStaged(CommandSender sender) {
        if (staged == null) {
            send(sender, "<yellow>There is no staged update to cancel.</yellow>");
            return false;
        }
        String version = staged.version;
        forceApplyAt = 0L;
        manualApplyRequested = false;
        clearStaged(true);
        audit("UPDATE_STAGED_CANCELLED", actorName(sender), null, "Cancelled staged update v" + version);
        send(sender, "<green>Cancelled staged update v" + version + " and removed its pending download.</green>");
        refreshGuiLater();
        return true;
    }

    private void clearStaged(boolean deleteFiles) {
        staged = null;
        emptySince = 0L;
        countdownStartedAt = 0L;
        forceApplyAt = 0L;
        applyBlockedUntil = 0L;
        manualApplyRequested = false;
        statusMessage = "Idle";
        if (deleteFiles) clearStagedFiles();
        refreshGuiLater();
    }

    private void clearStagedFiles() {
        try {
            Files.deleteIfExists(markerFile);
        } catch (IOException ignored) {
        }
        try (Stream<Path> stream = Files.list(pendingDir)) {
            stream.filter(Files::isRegularFile).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                }
            });
        } catch (Exception ignored) {
        }
    }

    // ------------------------------------------------------------------
    // Self-replacement and restart helpers
    // ------------------------------------------------------------------

    private void initiateApply(boolean forced, String reason) {
        StagedUpdate current = staged;
        if (current == null) return;
        if (!applyInProgress.compareAndSet(false, true)) return;
        ActiveMacesConfig.AutoUpdate cfg = plugin.config().get().autoUpdate;
        try {
            Path target = resolveInstalledJar();
            if (target == null || !Files.isRegularFile(target)) {
                failApply(current, "Could not locate the installed plugins/ActiveMaces.jar (running from classes directory?)");
                return;
            }
            if (!Files.isRegularFile(current.jarPath)) {
                failApply(current, "Staged update jar is missing: " + current.jarPath.getFileName());
                return;
            }

            RestartLaunch launch = null;
            if (cfg.restartMode == RestartMode.COMMAND) {
                launch = createLaunch(cfg.restartCommand);
                if (launch == null) {
                    failApply(current, "restart-mode is COMMAND but restart-command is empty or could not be parsed");
                    return;
                }
            } else if (cfg.restartMode == RestartMode.AUTO) {
                if (cfg.restartCommand != null && !cfg.restartCommand.isBlank()) launch = createLaunch(cfg.restartCommand);
                else launch = detectLaunch();
                if (launch == null) {
                    plugin.getLogger().warning("Auto-update could not auto-detect a launch command; the jar will be replaced and the server stopped for the supervisor/panel to start it.");
                }
            }

            Path backup = backupDir.resolve("ActiveMaces-" + safe(currentVersion()) + "-"
                    + DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneId.systemDefault()).format(Instant.now()) + ".jar");
            writeReceipt(currentVersion(), current.version, reason);
            audit("UPDATE_INSTALLING", "SYSTEM", null, "Installing v" + current.version + " over v" + currentVersion() + " (" + reason
                    + ", mode=" + cfg.restartMode.name() + ", target=" + target.getFileName() + ")");

            boolean swapped = false;
            if (!isWindows()) {
                swapped = tryReplaceInProcess(target, current.jarPath, backup, cfg.keepOldJarBackup);
            }

            if (swapped) {
                try {
                    Files.deleteIfExists(current.jarPath);
                    Files.deleteIfExists(markerFile);
                } catch (IOException ignored) {
                }
                audit("UPDATE_INSTALLED", "SYSTEM", null, "Replaced " + target.getFileName() + " with v" + current.version
                        + (cfg.keepOldJarBackup ? " (backup: " + backup.getFileName() + ")" : "") + "; restarting (" + reason + ")");
                plugin.getLogger().info("Plugin jar replaced in-process: " + target + " -> v" + current.version
                        + (cfg.keepOldJarBackup ? " (old jar backed up to " + backup + ")" : ""));
                if (cfg.restartMode != RestartMode.SUPERVISOR && launch != null) {
                    if (!spawnRestartOnlyHelper(launch, target, cfg.restartMode == RestartMode.AUTO)) {
                        plugin.getLogger().warning("Could not start relaunch helper; the server will stop and rely on its supervisor to restart.");
                    }
                } else if (cfg.restartMode == RestartMode.SUPERVISOR) {
                    plugin.getLogger().info("Restart mode SUPERVISOR: stopping cleanly for the panel/systemd to start v" + current.version + ".");
                } else if (launch == null) {
                    plugin.getLogger().warning("No relaunch command available: stopping cleanly; start the server again to load v" + current.version + ".");
                }
            } else {
                boolean relaunch = cfg.restartMode != RestartMode.SUPERVISOR && launch != null;
                if (!spawnApplyHelper(launch, relaunch, target, current, markerFile, backup, cfg.keepOldJarBackup)) {
                    failApply(current, "Could not start the external update helper process");
                    return;
                }
                audit("UPDATE_INSTALL_SCHEDULED", "SYSTEM", null, "External helper scheduled to replace " + target.getFileName() + " with v"
                        + current.version + (relaunch ? " and relaunch the server" : " and stop for supervisor restart")
                        + (cfg.keepOldJarBackup ? " (backup: " + backup.getFileName() + ")" : "") + "; reason=" + reason);
                plugin.getLogger().info("External update helper started (relaunch=" + relaunch + "). It will replace " + target
                        + " with v" + current.version + " as soon as this JVM exits.");
            }

            restartPending = true;
            statusMessage = "Restarting to install v" + current.version;
            plugin.getLogger().info("Shutting down now to apply ActiveMaces v" + current.version + " (" + reason + ").");
            // One tick later so the helper process and log lines are fully flushed before shutdown hooks run.
            Bukkit.getScheduler().runTask(plugin, Bukkit::shutdown);
        } catch (Throwable throwable) {
            failApply(current, throwable.getClass().getSimpleName() + ": " + (throwable.getMessage() == null ? "unknown" : throwable.getMessage()));
        }
    }

    private void failApply(StagedUpdate current, String message) {
        lastError = message;
        statusMessage = "Update install failed: " + message;
        applyInProgress.set(false);
        restartPending = false;
        forceApplyAt = 0L;
        applyBlockedUntil = System.currentTimeMillis() + 5L * 60_000L;
        emptySince = 0L;
        countdownStartedAt = 0L;
        manualApplyRequested = false;
        plugin.getLogger().severe("Auto-update install failed: " + message + " (automatic retries paused for 5 minutes)");
        try {
            Files.deleteIfExists(receiptFile);
        } catch (IOException ignored) {
        }
        audit("UPDATE_FAILED", "SYSTEM", null, "Install of v" + current.version + " failed: " + message);
        broadcast(cfgPrefix() + "<red><bold>UPDATE FAILED</bold></red> <gray>» " + Text.safe(message) + "</gray>");
        refreshGuiLater();
    }

    private boolean tryReplaceInProcess(Path target, Path pendingJar, Path backup, boolean keepBackup) {
        try {
            if (keepBackup) {
                Files.createDirectories(backup.getParent());
                Files.copy(target, backup, StandardCopyOption.REPLACE_EXISTING);
            }
            Files.copy(pendingJar, target, StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (Exception exception) {
            plugin.getLogger().warning("In-process jar replacement unavailable (" + exception.getMessage() + "); using external helper.");
            return false;
        }
    }

    private Path resolveInstalledJar() {
        try {
            Path pluginsDir = plugin.getDataFolder().toPath().toAbsolutePath().normalize().getParent();
            URL location = getClass().getProtectionDomain().getCodeSource().getLocation();
            if (location != null && "file".equalsIgnoreCase(location.getProtocol())) {
                Path candidate = Paths.get(location.toURI()).toAbsolutePath().normalize();
                if (Files.isRegularFile(candidate) && candidate.getParent() != null && candidate.getParent().equals(pluginsDir)) {
                    return candidate;
                }
            }
            if (pluginsDir == null || !Files.isDirectory(pluginsDir)) return null;
            Path preferred = pluginsDir.resolve("ActiveMaces.jar");
            if (isActiveMacesJar(preferred)) return preferred;
            try (Stream<Path> stream = Files.list(pluginsDir)) {
                Optional<Path> match = stream.filter(Files::isRegularFile)
                        .filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar"))
                        .filter(this::isActiveMacesJar)
                        .sorted(Comparator.comparing(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).contains("activemaces") ? 0 : 1))
                        .findFirst();
                return match.orElse(null);
            }
        } catch (Exception exception) {
            plugin.getLogger().warning("Could not resolve installed plugin jar: " + exception.getMessage());
            return null;
        }
    }

    private boolean isActiveMacesJar(Path path) {
        if (path == null || !Files.isRegularFile(path)) return false;
        try (JarFile jar = new JarFile(path.toFile())) {
            JarEntry entry = jar.getJarEntry("plugin.yml");
            if (entry == null) return false;
            YamlConfiguration yaml = new YamlConfiguration();
            try (InputStream input = jar.getInputStream(entry)) {
                yaml.load(new InputStreamReader(input, StandardCharsets.UTF_8));
            }
            return "ActiveMaces".equalsIgnoreCase(yaml.getString("name", ""));
        } catch (Exception ignored) {
            return false;
        }
    }

    private RestartLaunch detectLaunch() {
        try {
            ProcessHandle.Info info = ProcessHandle.current().info();
            Optional<String> command = info.command();
            Optional<String[]> arguments = info.arguments();
            if (command.isPresent() && arguments.isPresent()) {
                List<String> args = new ArrayList<>(Arrays.asList(arguments.get()));
                // Defensive: some platforms expose argv including argv[0]. Only strip it when it is
                // clearly the executable (same basename and not a JVM option).
                if (!args.isEmpty() && !args.get(0).startsWith("-")) {
                    String first = args.get(0).replace('\\', '/');
                    String commandName = command.get().replace('\\', '/');
                    String firstBase = first.contains("/") ? first.substring(first.lastIndexOf('/') + 1) : first;
                    String commandBase = commandName.contains("/") ? commandName.substring(commandName.lastIndexOf('/') + 1) : commandName;
                    if (first.equalsIgnoreCase(commandName) || firstBase.equalsIgnoreCase(commandBase)) args.remove(0);
                }
                if (!args.isEmpty()) {
                    return new RestartLaunch(command.get(), args, null);
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            Path javaExe = Paths.get(System.getProperty("java.home"), "bin", isWindows() ? "java.exe" : "java");
            if (!Files.isRegularFile(javaExe)) return null;
            List<String> args = new ArrayList<>(ManagementFactory.getRuntimeMXBean().getInputArguments());
            String sunCommand = System.getProperty("sun.java.command", "").trim();
            if (sunCommand.isEmpty()) return null;
            List<String> sunTokens = parseCommandLine(sunCommand);
            if (sunTokens.isEmpty()) return null;
            String first = sunTokens.get(0);
            if (first.toLowerCase(Locale.ROOT).endsWith(".jar")) {
                args.add("-jar");
                args.addAll(sunTokens);
                return new RestartLaunch(javaExe.toString(), args, null);
            }
            return null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Parses an admin-configured restart command for both POSIX (sh -c) and Windows (exe + args). */
    private RestartLaunch createLaunch(String rawCommand) {
        if (rawCommand == null || rawCommand.isBlank()) return null;
        String command = rawCommand.trim();
        List<String> tokens = parseCommandLine(command);
        if (tokens.isEmpty()) return null;
        String exe = tokens.get(0);
        List<String> args = new ArrayList<>(tokens.subList(1, tokens.size()));
        if (isWindows()) {
            String lower = exe.toLowerCase(Locale.ROOT);
            if (lower.endsWith(".bat") || lower.endsWith(".cmd")) {
                List<String> cmdArgs = new ArrayList<>();
                cmdArgs.add("/c");
                cmdArgs.add(exe);
                cmdArgs.addAll(args);
                exe = "cmd.exe";
                args = cmdArgs;
            }
        }
        return new RestartLaunch(exe, args, command);
    }

    private static List<String> parseCommandLine(String command) {
        List<String> tokens = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        boolean hasToken = false;
        for (int i = 0; i < command.length(); i++) {
            char c = command.charAt(i);
            if (c == '"') {
                inQuotes = !inQuotes;
                hasToken = true;
            } else if (Character.isWhitespace(c) && !inQuotes) {
                if (hasToken) {
                    tokens.add(current.toString());
                    current.setLength(0);
                    hasToken = false;
                }
            } else {
                current.append(c);
                hasToken = true;
            }
        }
        if (hasToken) tokens.add(current.toString());
        return tokens;
    }

    // ------------------------------------------------------------------
    // Helper script generation
    // ------------------------------------------------------------------

    private boolean spawnRestartOnlyHelper(RestartLaunch launch, Path target, boolean warnOnFailure) {
        try {
            Path workDir = Paths.get(System.getProperty("user.dir", ".")).toAbsolutePath().normalize();
            if (isWindows()) {
                Path script = updateDir.resolve("restart-after-exit.ps1");
                Files.writeString(script, windowsRestartScript(null, null, null, null, false, launch, workDir), StandardCharsets.UTF_8);
                spawnWindowsPowerShell(script, workDir);
            } else {
                Path script = updateDir.resolve("restart-after-exit.sh");
                Files.writeString(script, posixRestartScript(null, null, null, null, false, launch, workDir), StandardCharsets.UTF_8);
                spawnPosixShell(script, workDir);
            }
            return true;
        } catch (Exception exception) {
            plugin.getLogger().warning("Could not start restart helper: " + exception.getMessage());
            return false;
        }
    }

    private boolean spawnApplyHelper(RestartLaunch launch, boolean relaunch, Path target, StagedUpdate current,
                                     Path marker, Path backup, boolean keepBackup) {
        try {
            Path workDir = Paths.get(System.getProperty("user.dir", ".")).toAbsolutePath().normalize();
            if (isWindows()) {
                Path script = updateDir.resolve("apply-update.ps1");
                Files.writeString(script, windowsRestartScript(target, current.jarPath, marker, backup, keepBackup, relaunch ? launch : null, workDir), StandardCharsets.UTF_8);
                spawnWindowsPowerShell(script, workDir);
            } else {
                Path script = updateDir.resolve("apply-update.sh");
                Files.writeString(script, posixRestartScript(target, current.jarPath, marker, backup, keepBackup, relaunch ? launch : null, workDir), StandardCharsets.UTF_8);
                spawnPosixShell(script, workDir);
            }
            return true;
        } catch (Exception exception) {
            plugin.getLogger().warning("Could not start update helper: " + exception.getMessage());
            return false;
        }
    }

    private void spawnWindowsPowerShell(Path script, Path workDir) throws IOException {
        String systemRoot = System.getenv("SystemRoot");
        Path powershell = systemRoot == null ? null : Paths.get(systemRoot, "System32", "WindowsPowerShell", "v1.0", "powershell.exe");
        String executable = powershell != null && Files.isRegularFile(powershell) ? powershell.toString() : "powershell.exe";
        ProcessBuilder builder = new ProcessBuilder(executable, "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-File", script.toString());
        builder.directory(workDir.toFile());
        builder.redirectErrorStream(true);
        builder.redirectOutput(ProcessBuilder.Redirect.appendTo(applyLogFile.toFile()));
        builder.start();
    }

    private void spawnPosixShell(Path script, Path workDir) throws IOException {
        ProcessBuilder builder = new ProcessBuilder("/bin/sh", script.toString());
        builder.directory(workDir.toFile());
        builder.redirectErrorStream(true);
        builder.redirectOutput(ProcessBuilder.Redirect.appendTo(applyLogFile.toFile()));
        builder.start();
    }

    private String posixRestartScript(Path target, Path pending, Path marker, Path backup, boolean keepBackup,
                                      RestartLaunch launch, Path workDir) {
        long pid = ProcessHandle.current().pid();
        StringBuilder s = new StringBuilder();
        s.append("#!/bin/sh\n");
        s.append("# ActiveMaces auto-update helper (POSIX). Generated automatically.\n");
        s.append("SERVER_PID=").append(pid).append("\n");
        s.append("while kill -0 \"$SERVER_PID\" 2>/dev/null; do sleep 1; done\n");
        s.append("sleep 1\n");
        if (target != null) {
            s.append("TARGET=").append(shQuote(target.toString())).append("\n");
            s.append("NEW=").append(shQuote(pending.toString())).append("\n");
            s.append("BACKUP=").append(shQuote(backup.toString())).append("\n");
            s.append("MARKER=").append(shQuote(marker.toString())).append("\n");
            s.append("mkdir -p \"$(dirname \"$BACKUP\")\" >/dev/null 2>&1\n");
            s.append("if [ ").append(keepBackup ? "1" : "0").append(" = \"1\" ] && [ -f \"$TARGET\" ]; then cp -f \"$TARGET\" \"$BACKUP\" >/dev/null 2>&1 || true; fi\n");
            s.append("if cp -f \"$NEW\" \"$TARGET\"; then\n");
            s.append("  rm -f \"$NEW\" \"$MARKER\"\n");
            s.append("  echo \"[$(date '+%Y-%m-%d %H:%M:%S')] ActiveMaces jar replaced successfully: $TARGET\"\n");
            s.append("else\n");
            s.append("  echo \"[$(date '+%Y-%m-%d %H:%M:%S')] ActiveMaces update FAILED: could not replace $TARGET\"\n");
            s.append("fi\n");
        }
        s.append("rm -f \"$0\" >/dev/null 2>&1\n");
        if (launch != null) {
            s.append("cd ").append(shQuote(workDir.toString())).append(" || exit 0\n");
            if (launch.shellCommand != null) {
                s.append("nohup sh -c ").append(shQuote(launch.shellCommand)).append(" >> ").append(shQuote(consoleLogFile.toString())).append(" 2>&1 &\n");
            } else {
                s.append("nohup ").append(shQuote(launch.exe));
                for (String arg : launch.args) s.append(" ").append(shQuote(arg));
                s.append(" >> ").append(shQuote(consoleLogFile.toString())).append(" 2>&1 &\n");
            }
        }
        s.append("exit 0\n");
        return s.toString();
    }

    private String windowsRestartScript(Path target, Path pending, Path marker, Path backup, boolean keepBackup,
                                        RestartLaunch launch, Path workDir) {
        long pid = ProcessHandle.current().pid();
        StringBuilder s = new StringBuilder();
        s.append("# ActiveMaces auto-update helper (Windows PowerShell). Generated automatically.\r\n");
        s.append("$ErrorActionPreference = 'SilentlyContinue'\r\n");
        s.append("$serverPid = ").append(pid).append("\r\n");
        s.append("$deadline = (Get-Date).AddSeconds(240)\r\n");
        s.append("while ((Get-Process -Id $serverPid -ErrorAction SilentlyContinue) -and ((Get-Date) -lt $deadline)) { Start-Sleep -Milliseconds 500 }\r\n");
        s.append("if (Get-Process -Id $serverPid -ErrorAction SilentlyContinue) { exit 1 }\r\n");
        s.append("Start-Sleep -Milliseconds 800\r\n");
        if (target != null) {
            s.append("$target = ").append(psQuote(target.toString())).append("\r\n");
            s.append("$newJar = ").append(psQuote(pending.toString())).append("\r\n");
            s.append("$backup = ").append(psQuote(backup.toString())).append("\r\n");
            s.append("$marker = ").append(psQuote(marker.toString())).append("\r\n");
            if (keepBackup) {
                s.append("if (Test-Path -LiteralPath $target) {\r\n");
                s.append("  New-Item -ItemType Directory -Force -Path (Split-Path -Parent $backup) | Out-Null\r\n");
                s.append("  Move-Item -LiteralPath $target -Destination $backup -Force\r\n");
                s.append("  if (Test-Path -LiteralPath $target) { Remove-Item -LiteralPath $target -Force }\r\n");
                s.append("}\r\n");
            } else {
                s.append("if (Test-Path -LiteralPath $target) { Remove-Item -LiteralPath $target -Force }\r\n");
            }
            s.append("Copy-Item -LiteralPath $newJar -Destination $target -Force\r\n");
            s.append("if (Test-Path -LiteralPath $target) {\r\n");
            s.append("  Remove-Item -LiteralPath $newJar -Force\r\n");
            s.append("  Remove-Item -LiteralPath $marker -Force\r\n");
            s.append("  Add-Content -LiteralPath ").append(psQuote(applyLogFile.toString())).append(" -Value ((Get-Date -Format 'yyyy-MM-dd HH:mm:ss') + ' ActiveMaces jar replaced: ' + $target)\r\n");
            s.append("} else {\r\n");
            s.append("  Add-Content -LiteralPath ").append(psQuote(applyLogFile.toString())).append(" -Value ((Get-Date -Format 'yyyy-MM-dd HH:mm:ss') + ' ActiveMaces update FAILED: could not replace ' + $target)\r\n");
            s.append("}\r\n");
        }
        s.append("Remove-Item -LiteralPath $PSCommandPath -Force\r\n");
        if (launch != null) {
            if (target != null) {
                s.append("if (Test-Path -LiteralPath ").append(psQuote(target.toString())).append(") {\r\n");
            } else {
                s.append("if ($true) {\r\n");
            }
            s.append("  Start-Process -FilePath ").append(psQuote(launch.exe));
            if (!launch.args.isEmpty()) {
                s.append(" -ArgumentList @(");
                for (int i = 0; i < launch.args.size(); i++) {
                    if (i > 0) s.append(", ");
                    s.append(psQuote(launch.args.get(i)));
                }
                s.append(")");
            }
            s.append(" -WorkingDirectory ").append(psQuote(workDir.toString()));
            s.append(" -RedirectStandardOutput ").append(psQuote(consoleLogFile.toString()));
            s.append(" -RedirectStandardError ").append(psQuote(consoleErrFile.toString()));
            s.append(" -WindowStyle Hidden\r\n");
            s.append("}\r\n");
        }
        s.append("exit 0\r\n");
        return s.toString();
    }

    private static String shQuote(String value) {
        return "'" + (value == null ? "" : value.replace("'", "'\\''")) + "'";
    }

    private static String psQuote(String value) {
        return "'" + (value == null ? "" : value.replace("'", "''")) + "'";
    }

    // ------------------------------------------------------------------
    // Persistence, hashing and small helpers
    // ------------------------------------------------------------------

    private void saveMarker(StagedUpdate update) {
        try {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.set("version", update.version);
            yaml.set("tag", update.tag);
            yaml.set("asset-name", update.assetName);
            yaml.set("download-url", update.downloadUrl);
            yaml.set("sha256", update.sha256);
            yaml.set("release-url", update.releaseUrl);
            yaml.set("staged-at", update.stagedAt);
            yaml.set("jar-file", update.jarPath.getFileName().toString());
            yaml.save(markerFile.toFile());
        } catch (Exception exception) {
            plugin.getLogger().warning("Could not write update marker: " + exception.getMessage());
        }
    }

    private void writeReceipt(String fromVersion, String toVersion, String reason) {
        try {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.set("from", fromVersion);
            yaml.set("to", toVersion);
            yaml.set("reason", reason);
            yaml.set("at", System.currentTimeMillis());
            yaml.save(receiptFile.toFile());
        } catch (Exception exception) {
            plugin.getLogger().warning("Could not write install receipt: " + exception.getMessage());
        }
    }

    private static String fileName(String version) {
        String safe = version == null ? "unknown" : version.replaceAll("[^A-Za-z0-9._-]", "_");
        return "ActiveMaces-" + safe + ".jar";
    }

    private static String safe(String version) {
        return version == null ? "unknown" : version.replaceAll("[^A-Za-z0-9._-]", "_");
    }

    private static String sha256(Path file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream input = Files.newInputStream(file)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) > 0) digest.update(buffer, 0, read);
        }
        StringBuilder hex = new StringBuilder();
        for (byte b : digest.digest()) hex.append(String.format("%02x", b));
        return hex.toString();
    }

    private String cfgPrefix() {
        return plugin.config().get().prefix;
    }

    private static String actorName(CommandSender sender) {
        if (sender instanceof Player player) return player.getName();
        if (sender == null) return "SYSTEM";
        return sender.getName();
    }

    private void audit(String type, String actor, String maceUuid, String details) {
        try {
            plugin.database().addAudit(type, actor, maceUuid, details);
        } catch (Throwable ignored) {
        }
    }

    private void broadcast(String miniMessage) {
        Runnable task = () -> {
            if (!plugin.isEnabled()) return;
            for (Player player : Bukkit.getOnlinePlayers()) player.sendMessage(Text.parse(miniMessage));
        };
        if (Bukkit.isPrimaryThread()) task.run();
        else Bukkit.getScheduler().runTask(plugin, task);
    }

    public void send(CommandSender sender, String miniMessage) {
        if (sender == null) return;
        Runnable task = () -> {
            if (sender instanceof Player player && !player.isOnline()) return;
            sender.sendMessage(Text.parse(cfgPrefix() + miniMessage));
        };
        if (Bukkit.isPrimaryThread()) task.run();
        else if (plugin.isEnabled()) Bukkit.getScheduler().runTask(plugin, task);
    }

    private void refreshGuiLater() {
        if (!plugin.isEnabled()) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (plugin.guiManager() != null) plugin.guiManager().refreshOpenMenus();
        });
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    }

    /** Writes text with truncation for optional diagnostics. */
    public static String truncate(String value, int max) {
        if (value == null) return "";
        return value.length() <= max ? value : value.substring(0, Math.max(0, max - 1)) + "…";
    }
}
