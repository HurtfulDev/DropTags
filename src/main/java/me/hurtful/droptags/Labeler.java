package me.hurtful.droptags;

import net.kyori.adventure.text.Component;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Owns the floating labels: TextDisplay entities riding each drop. A
 * display (unlike an entity's custom name, which is broadcast identically
 * to everyone) can be hidden per player through Paper's hideEntity API,
 * which is what makes /droptags toggle personal without a packet library.
 * Labels are never persisted - unloaded chunks simply drop them and they
 * are rebuilt on entity load, so nothing can ever orphan on disk.
 */
final class Labeler {

    private final DropTagsPlugin plugin;
    private final NamespacedKey labelKey;
    private final NamespacedKey hiddenKey;
    /** Key the old name-based versions stamped onto labeled items. */
    private final NamespacedKey legacyKey;
    private final Set<UUID> hiddenPlayers = new HashSet<>();

    Labeler(DropTagsPlugin plugin) {
        this.plugin = plugin;
        this.labelKey = new NamespacedKey(plugin, "label");
        this.hiddenKey = new NamespacedKey(plugin, "hidden");
        this.legacyKey = new NamespacedKey(plugin, "labeled");
    }

    // ---- labels ---------------------------------------------------------

    boolean isLabel(Entity entity) {
        return entity instanceof TextDisplay display
                && display.getPersistentDataContainer().has(labelKey, PersistentDataType.BYTE);
    }

    TextDisplay findLabel(Item item) {
        for (Entity passenger : item.getPassengers()) {
            if (isLabel(passenger)) {
                return (TextDisplay) passenger;
            }
        }
        return null;
    }

    /** Another plugin named this drop (display items etc.) - leave it alone. */
    boolean isForeignNamed(Item item) {
        if (item.customName() == null) {
            return false;
        }
        if (item.getPersistentDataContainer().has(legacyKey, PersistentDataType.BYTE)) {
            // Leftover name from the old name-based DropTags - reclaim it.
            item.customName(null);
            item.setCustomNameVisible(false);
            item.getPersistentDataContainer().remove(legacyKey);
            return false;
        }
        return true;
    }

    private boolean isEligible(Item item) {
        LabelConfig config = plugin.labelConfig();
        return config.enabled()
                && item.isValid()
                && !item.getItemStack().getType().isAir()
                && !isForeignNamed(item)
                && !config.isBlacklisted(item.getWorld())
                && !config.isBlacklisted(item.getItemStack().getType());
    }

    /** Creates or updates the item's label; no-op for ineligible drops. */
    void apply(Item item, int amount) {
        if (!isEligible(item)) {
            return;
        }
        Component text = plugin.renderer().render(item.getItemStack(), amount);
        TextDisplay existing = findLabel(item);
        if (existing != null) {
            existing.text(text);
            return;
        }
        TextDisplay display = item.getWorld().spawn(item.getLocation(), TextDisplay.class, spawned -> {
            spawned.text(text);
            spawned.setBillboard(Display.Billboard.CENTER);
            spawned.setPersistent(false);
            spawned.setTransformation(new Transformation(
                    new Vector3f(0.0f, 0.3f, 0.0f),
                    new AxisAngle4f(), new Vector3f(1.0f, 1.0f, 1.0f), new AxisAngle4f()));
            spawned.getPersistentDataContainer().set(labelKey, PersistentDataType.BYTE, (byte) 1);
        });
        if (!item.addPassenger(display)) {
            display.remove();
            return;
        }
        for (UUID id : hiddenPlayers) {
            Player player = plugin.getServer().getPlayer(id);
            if (player != null) {
                player.hideEntity(plugin, display);
            }
        }
    }

    /** Removes the item's label if it has one. */
    void strip(Item item) {
        TextDisplay display = findLabel(item);
        if (display != null) {
            display.remove();
        }
    }

    /** Reconciles every loaded drop with the current config; drops orphaned labels. */
    void syncAll() {
        for (World world : plugin.getServer().getWorlds()) {
            for (TextDisplay display : world.getEntitiesByClass(TextDisplay.class)) {
                if (isLabel(display)
                        && !(display.getVehicle() instanceof Item vehicle && vehicle.isValid())) {
                    display.remove();
                }
            }
            for (Item item : world.getEntitiesByClass(Item.class)) {
                if (isEligible(item)) {
                    apply(item, item.getItemStack().getAmount());
                } else {
                    strip(item);
                }
            }
        }
    }

    /** Removes every label we own (plugin shutdown). */
    void removeAll() {
        for (World world : plugin.getServer().getWorlds()) {
            for (TextDisplay display : world.getEntitiesByClass(TextDisplay.class)) {
                if (isLabel(display)) {
                    display.remove();
                }
            }
        }
    }

    // ---- per-player visibility -------------------------------------------

    boolean isHiddenFor(Player player) {
        return hiddenPlayers.contains(player.getUniqueId());
    }

    /** Hides or shows every label for this player and remembers the choice. */
    void setHidden(Player player, boolean hide) {
        if (hide) {
            hiddenPlayers.add(player.getUniqueId());
            player.getPersistentDataContainer().set(hiddenKey, PersistentDataType.BYTE, (byte) 1);
        } else {
            hiddenPlayers.remove(player.getUniqueId());
            player.getPersistentDataContainer().remove(hiddenKey);
        }
        forEachLabel(display -> {
            if (hide) {
                player.hideEntity(plugin, display);
            } else {
                player.showEntity(plugin, display);
            }
        });
    }

    /** Re-applies a joining player's saved choice (it lives in their player data). */
    void restorePreference(Player player) {
        if (player.getPersistentDataContainer().has(hiddenKey, PersistentDataType.BYTE)) {
            hiddenPlayers.add(player.getUniqueId());
            forEachLabel(display -> player.hideEntity(plugin, display));
        } else {
            hiddenPlayers.remove(player.getUniqueId());
        }
    }

    void forget(Player player) {
        hiddenPlayers.remove(player.getUniqueId());
    }

    private void forEachLabel(Consumer<TextDisplay> action) {
        for (World world : plugin.getServer().getWorlds()) {
            for (TextDisplay display : world.getEntitiesByClass(TextDisplay.class)) {
                if (isLabel(display)) {
                    action.accept(display);
                }
            }
        }
    }
}
