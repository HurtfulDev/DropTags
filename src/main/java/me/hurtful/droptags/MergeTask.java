package me.hurtful.droptags;

import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.inventory.ItemStack;

import java.util.HashSet;
import java.util.Set;

/**
 * Vanilla only merges drops that practically touch; this sweep combines
 * matching stacks across a configurable radius. Runs on the main thread
 * every few ticks and only touches plain drops that are unnamed or ours.
 */
final class MergeTask implements Runnable {

    private final DropTagsPlugin plugin;

    MergeTask(DropTagsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public void run() {
        LabelConfig config = plugin.labelConfig();
        if (!config.enabled() || !config.mergeEnabled()) {
            return;
        }
        double radius = config.mergeRadius();
        Set<Item> consumed = new HashSet<>();
        for (World world : plugin.getServer().getWorlds()) {
            if (config.isBlacklisted(world)) {
                continue;
            }
            for (Item item : world.getEntitiesByClass(Item.class)) {
                if (!consumed.contains(item) && isMergeCandidate(item)) {
                    absorbNearby(item, radius, consumed);
                }
            }
        }
    }

    private void absorbNearby(Item start, double radius, Set<Item> consumed) {
        Item survivor = start;
        for (Entity entity : start.getNearbyEntities(radius, radius, radius)) {
            if (!(entity instanceof Item other) || other == survivor
                    || consumed.contains(other) || !isMergeCandidate(other)) {
                continue;
            }
            ItemStack survivorStack = survivor.getItemStack();
            ItemStack otherStack = other.getItemStack();
            if (!survivorStack.isSimilar(otherStack)) {
                continue;
            }
            int combined = survivorStack.getAmount() + otherStack.getAmount();
            if (combined > survivorStack.getMaxStackSize()) {
                continue;
            }

            // The bigger pile stays put, like vanilla.
            Item winner = otherStack.getAmount() > survivorStack.getAmount() ? other : survivor;
            Item loser = winner == survivor ? other : survivor;

            ItemStack winnerStack = winner.getItemStack();
            winnerStack.setAmount(combined);
            winner.setItemStack(winnerStack);
            // Keep the older despawn clock and the longer pickup delay honest.
            winner.setTicksLived(Math.max(1, Math.max(winner.getTicksLived(), loser.getTicksLived())));
            winner.setPickupDelay(Math.max(winner.getPickupDelay(), loser.getPickupDelay()));

            consumed.add(loser);
            loser.remove();
            plugin.labeler().apply(winner, combined);
            survivor = winner;
        }
    }

    private boolean isMergeCandidate(Item item) {
        if (!item.isValid() || item.isInvulnerable()) {
            return false;
        }
        ItemStack stack = item.getItemStack();
        if (stack.getType().isAir() || stack.getAmount() >= stack.getMaxStackSize()) {
            return false;
        }
        if (plugin.labelConfig().isBlacklisted(stack.getType())) {
            return false;
        }
        return !plugin.labeler().isForeignNamed(item);
    }
}
