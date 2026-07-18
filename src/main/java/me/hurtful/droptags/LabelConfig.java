package me.hurtful.droptags;

import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/** Immutable snapshot of config.yml, rebuilt on /droptags reload. */
public record LabelConfig(boolean enabled,
                          String format,
                          String formatSingle,
                          boolean showCountOnlyWhenStacked,
                          TextColor color,
                          boolean mergeEnabled,
                          double mergeRadius,
                          Set<String> blacklistedWorlds,
                          Set<Material> blacklistedMaterials) {

    public static final String DEFAULT_FORMAT =
            "<gradient:#ffd75e:#ffab2e><name></gradient> <dark_gray>[<white>x<count></white>]</dark_gray>";
    public static final String DEFAULT_FORMAT_SINGLE =
            "<gradient:#ffd75e:#ffab2e><name></gradient>";

    public static LabelConfig load(DropTagsPlugin plugin) {
        FileConfiguration config = plugin.getConfig();

        boolean enabled = config.getBoolean("enabled", true);

        String format = config.getString("format", DEFAULT_FORMAT);
        if (format == null || format.isBlank()) {
            format = DEFAULT_FORMAT;
        }

        String formatSingle = config.getString("format-single", DEFAULT_FORMAT_SINGLE);
        if (formatSingle == null || formatSingle.isBlank()) {
            formatSingle = DEFAULT_FORMAT_SINGLE;
        }

        boolean showCountOnlyWhenStacked = config.getBoolean("show-count-only-when-stacked", true);
        TextColor color = parseColor(plugin, config.getString("color", "white"));

        Set<String> worlds = config.getStringList("blacklisted-worlds").stream()
                .map(name -> name.toLowerCase(Locale.ROOT))
                .collect(Collectors.toUnmodifiableSet());

        Set<Material> materials = EnumSet.noneOf(Material.class);
        for (String entry : config.getStringList("blacklisted-materials")) {
            Material material = Material.matchMaterial(entry);
            if (material != null) {
                materials.add(material);
            } else {
                plugin.getLogger().warning("Ignoring unknown material in blacklisted-materials: " + entry);
            }
        }

        boolean mergeEnabled = config.getBoolean("merge.enabled", true);
        double mergeRadius = Math.min(16.0, Math.max(0.5, config.getDouble("merge.radius", 2.5)));

        return new LabelConfig(enabled, format, formatSingle, showCountOnlyWhenStacked, color,
                mergeEnabled, mergeRadius, worlds, Collections.unmodifiableSet(materials));
    }

    private static TextColor parseColor(DropTagsPlugin plugin, String raw) {
        if (raw == null || raw.isBlank()) {
            return NamedTextColor.WHITE;
        }
        String value = raw.trim().toLowerCase(Locale.ROOT).replace(' ', '_');
        TextColor color = value.startsWith("#")
                ? TextColor.fromHexString(value)
                : NamedTextColor.NAMES.value(value);
        if (color == null) {
            plugin.getLogger().warning("Unknown color '" + raw + "' in config.yml, falling back to white.");
            return NamedTextColor.WHITE;
        }
        return color;
    }

    public boolean isBlacklisted(World world) {
        return blacklistedWorlds.contains(world.getName().toLowerCase(Locale.ROOT));
    }

    public boolean isBlacklisted(Material material) {
        return blacklistedMaterials.contains(material);
    }
}
