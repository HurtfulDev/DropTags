package me.hurtful.droptags;

import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityRemoveEvent;
import org.bukkit.event.entity.ItemMergeEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.world.EntitiesLoadEvent;

import java.util.ArrayList;
import java.util.List;

/** Keeps item labels in step with the entities they belong to. */
public final class DropListener implements Listener {

    private final DropTagsPlugin plugin;

    public DropListener(DropTagsPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onItemSpawn(ItemSpawnEvent event) {
        Item item = event.getEntity();
        // While this event fires the entity isn't registered in the world yet
        // (isValid() is false and nothing can mount it) - label one tick later.
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (item.isValid()) {
                plugin.labeler().apply(item, item.getItemStack().getAmount());
            }
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onItemMerge(ItemMergeEvent event) {
        // The two stacks are combined onto the target right after this event.
        Item target = event.getTarget();
        int combined = target.getItemStack().getAmount() + event.getEntity().getItemStack().getAmount();
        plugin.labeler().apply(target, combined);
    }

    @EventHandler
    public void onEntityRemove(EntityRemoveEvent event) {
        if (event.getCause() == EntityRemoveEvent.Cause.UNLOAD) {
            return; // labels are non-persistent and vanish with the chunk on their own
        }
        if (event.getEntity() instanceof Item item) {
            plugin.labeler().strip(item); // picked up, despawned, merged, killed...
        }
    }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        // Labels are never saved with chunks; rebuild them a tick later
        // (spawning entities during the load callback isn't safe).
        List<Item> items = new ArrayList<>();
        for (Entity entity : event.getEntities()) {
            if (entity instanceof Item item) {
                items.add(item);
            }
        }
        if (items.isEmpty()) {
            return;
        }
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            for (Item item : items) {
                if (item.isValid()) {
                    plugin.labeler().apply(item, item.getItemStack().getAmount());
                }
            }
        });
    }
}
