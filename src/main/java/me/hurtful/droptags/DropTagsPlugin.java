package me.hurtful.droptags;

import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class DropTagsPlugin extends JavaPlugin {

    private static final long UPDATE_CHECK_PERIOD_TICKS = 20L * 60 * 60 * 6; // every 6 hours
    private static final long MERGE_SWEEP_PERIOD_TICKS = 10L; // every half second
    private static final long LABEL_SYNC_PERIOD_TICKS = 200L; // every ten seconds

    private LabelConfig labelConfig;
    private LabelRenderer renderer;
    private Labeler labeler;
    private VersionCheck versionCheck;
    private UpdateDownloader updateDownloader;
    private final AtomicBoolean firstUpdateCheck = new AtomicBoolean(true);

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.labelConfig = LabelConfig.load(this);
        this.renderer = new LabelRenderer(this);
        this.labeler = new Labeler(this);
        this.versionCheck = new VersionCheck(this);
        this.updateDownloader = new UpdateDownloader(this);

        getServer().getPluginManager().registerEvents(new DropListener(this), this);
        getServer().getPluginManager().registerEvents(new VisibilityListener(this), this);
        getServer().getPluginManager().registerEvents(new UpdateNotifyListener(this), this);

        PluginCommand command = getCommand("droptags");
        if (command != null) {
            DropTagsCommand handler = new DropTagsCommand(this);
            command.setExecutor(handler);
            command.setTabCompleter(handler);
        }

        // restore label-visibility choices if we were hot-loaded mid-game
        for (Player player : getServer().getOnlinePlayers()) {
            labeler.restorePreference(player);
        }

        // label whatever is already lying around once the server settles
        getServer().getScheduler().runTask(this, labeler::syncAll);

        getServer().getScheduler().runTaskTimer(this, new MergeTask(this),
                MERGE_SWEEP_PERIOD_TICKS, MERGE_SWEEP_PERIOD_TICKS);
        // self-heal: relabel anything missed, drop orphaned labels
        getServer().getScheduler().runTaskTimer(this, () -> labeler.syncAll(),
                LABEL_SYNC_PERIOD_TICKS, LABEL_SYNC_PERIOD_TICKS);
        getServer().getScheduler().runTaskTimerAsynchronously(this, this::runUpdateCheck,
                20L, UPDATE_CHECK_PERIOD_TICKS);

        warnIfJarMisnamed();
    }

    /**
     * Self-updates replace the jar's contents but cannot rename the file
     * (Bukkit's update folder matches by name; Windows locks the running
     * jar), so a version baked into the file name goes stale. Point it out
     * once so nobody trusts a lying file name.
     */
    private void warnIfJarMisnamed() {
        String fileName = pluginJar().getName();
        Matcher versionInName = Pattern.compile("\\d+(?:\\.\\d+)+").matcher(fileName);
        if (versionInName.find() && !versionInName.group().equals(getPluginMeta().getVersion())) {
            getLogger().info("This jar is named '" + fileName + "' but is actually v"
                    + getPluginMeta().getVersion() + " (self-updates keep the original file name)."
                    + " Rename it to DropTags.jar while the server is stopped and the name will stay accurate.");
        }
    }

    @Override
    public void onDisable() {
        if (labeler != null) {
            labeler.removeAll();
        }
    }

    private void runUpdateCheck() {
        VersionCheck.Result result = versionCheck.refresh();
        boolean first = firstUpdateCheck.getAndSet(false);
        if (result.outdated()) {
            getLogger().warning("DropTags v" + result.remoteLatest() + " is out on SpigotMC (running v"
                    + result.running() + "). Run /droptags update to download it, or visit"
                    + " https://www.spigotmc.org/resources/" + VersionCheck.SPIGOT_RESOURCE_ID + "/");
        } else if (first && result.aheadOfSpigot()) {
            getLogger().info("Running a development build (v" + result.running()
                    + ") - newer than the latest SpigotMC release (v" + result.remoteLatest() + ").");
        } else if (first && result.remote() == VersionCheck.Remote.CHECKED) {
            getLogger().info("DropTags is up to date (v" + result.running() + ").");
        }
    }

    public void reload() {
        reloadConfig();
        this.labelConfig = LabelConfig.load(this);
        this.labeler.syncAll();
    }

    public LabelConfig labelConfig() {
        return labelConfig;
    }

    public LabelRenderer renderer() {
        return renderer;
    }

    Labeler labeler() {
        return labeler;
    }

    VersionCheck versionCheck() {
        return versionCheck;
    }

    UpdateDownloader updateDownloader() {
        return updateDownloader;
    }

    /** The jar this plugin was loaded from (JavaPlugin#getFile is protected). */
    java.io.File pluginJar() {
        return getFile();
    }
}
