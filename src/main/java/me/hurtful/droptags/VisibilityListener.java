package me.hurtful.droptags;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/** Keeps each player's label-visibility choice applied across sessions. */
final class VisibilityListener implements Listener {

    private final DropTagsPlugin plugin;

    VisibilityListener(DropTagsPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        plugin.labeler().restorePreference(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        plugin.labeler().forget(event.getPlayer());
    }
}
