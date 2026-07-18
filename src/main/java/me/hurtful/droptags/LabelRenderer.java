package me.hurtful.droptags;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextReplacementConfig;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.Locale;
import java.util.regex.Pattern;

/** Builds the floating label component shown above dropped item entities. */
public final class LabelRenderer {

    private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();
    private static final Pattern LETTER_RUNS = Pattern.compile("[A-Za-z]+");

    private final DropTagsPlugin plugin;

    public LabelRenderer(DropTagsPlugin plugin) {
        this.plugin = plugin;
    }

    /**
     * Renders the label for a ground item.
     *
     * @param stack  the item stack lying on the ground
     * @param amount the amount to display (may differ from the stack's own
     *               amount while a merge is still in flight)
     */
    public Component render(ItemStack stack, int amount) {
        LabelConfig config = plugin.labelConfig();

        boolean showCount = amount > 1 || !config.showCountOnlyWhenStacked();
        String format = showCount ? config.format() : config.formatSingle();

        return MINI_MESSAGE.deserialize(format,
                        Placeholder.unparsed("count", String.valueOf(amount)),
                        Placeholder.component("name", displayName(stack)))
                .colorIfAbsent(config.color());
    }

    private Component displayName(ItemStack stack) {
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            if (meta.hasDisplayName()) {
                Component custom = meta.displayName();
                if (custom != null) {
                    return smallCaps(custom);
                }
            }
            if (meta.hasItemName()) {
                return smallCaps(meta.itemName());
            }
        }
        return Component.text(SmallCaps.convert(prettyName(stack.getType())));
    }

    /** Applies small caps to every text run in a component, keeping its styling intact. */
    private static Component smallCaps(Component component) {
        return component.replaceText(TextReplacementConfig.builder()
                .match(LETTER_RUNS)
                .replacement((match, builder) -> builder.content(SmallCaps.convert(builder.content())))
                .build());
    }

    /** DIAMOND_SWORD -> "Diamond Sword" */
    static String prettyName(Material material) {
        String[] words = material.name().toLowerCase(Locale.ROOT).split("_");
        StringBuilder pretty = new StringBuilder(material.name().length());
        for (String word : words) {
            if (word.isEmpty()) {
                continue;
            }
            if (!pretty.isEmpty()) {
                pretty.append(' ');
            }
            pretty.append(Character.toUpperCase(word.charAt(0)))
                    .append(word, 1, word.length());
        }
        return pretty.toString();
    }
}
