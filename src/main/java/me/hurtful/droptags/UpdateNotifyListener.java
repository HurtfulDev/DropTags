package me.hurtful.droptags;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

/** Nudges admins about pending DropTags updates when they join. */
final class UpdateNotifyListener implements Listener {

    private final DropTagsPlugin plugin;

    UpdateNotifyListener(DropTagsPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (!plugin.getConfig().getBoolean("update-check.notify-on-join", true)) {
            return;
        }
        Player player = event.getPlayer();
        if (!player.hasPermission("droptags.version")) {
            return;
        }
        VersionCheck.Result result = plugin.versionCheck().cached();
        if (result == null || !result.outdated()) {
            return;
        }
        // Give the join-message spam a moment to pass first.
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline()) {
                player.sendMessage(Messages.updateNotice(result));
            }
        }, 60L);
    }
}
