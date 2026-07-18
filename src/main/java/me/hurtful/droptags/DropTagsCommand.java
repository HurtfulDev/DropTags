package me.hurtful.droptags;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;

/** Handles /droptags and /dt: help menu, version check, config reload. */
public final class DropTagsCommand implements TabExecutor {

    private record SubCommand(String name, String description, String permission) {
    }

    private static final List<SubCommand> SUB_COMMANDS = List.of(
            new SubCommand("help", "show this menu", "droptags.help"),
            new SubCommand("toggle", "hide or show labels for you", "droptags.toggle"),
            new SubCommand("version", "check for updates", "droptags.version"),
            new SubCommand("update", "download the latest release", "droptags.update"),
            new SubCommand("reload", "reload the config", "droptags.reload"));

    private final DropTagsPlugin plugin;

    public DropTagsCommand(DropTagsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length == 0 ? "help" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "help" -> help(sender, label);
            case "toggle" -> toggle(sender);
            case "version" -> version(sender);
            case "update" -> update(sender);
            case "reload" -> reload(sender);
            default -> {
                sender.sendMessage(Messages.prefixed("<red>" + Messages.sc("unknown subcommand") + "</red>"));
                help(sender, label);
            }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        String prefix = args[0].toLowerCase(Locale.ROOT);
        return SUB_COMMANDS.stream()
                .filter(entry -> sender.hasPermission(entry.permission()))
                .map(SubCommand::name)
                .filter(name -> name.startsWith(prefix))
                .toList();
    }

    private void help(CommandSender sender, String label) {
        if (!sender.hasPermission("droptags.help")) {
            sender.sendMessage(Messages.noPermission());
            return;
        }
        StringBuilder menu = new StringBuilder();
        menu.append(Messages.GRADIENT_OPEN).append(Messages.sc("DropTags v"))
                .append(plugin.getPluginMeta().getVersion()).append("</gradient>")
                .append(" <dark_gray>•</dark_gray> <gray>").append(Messages.sc("floating item labels")).append("</gray>");
        for (SubCommand entry : SUB_COMMANDS) {
            if (!sender.hasPermission(entry.permission())) {
                continue;
            }
            String syntax = "/" + label + " " + entry.name();
            menu.append("<newline> <click:suggest_command:'").append(syntax).append("'>")
                    .append("<hover:show_text:'").append(Messages.sc("click to use")).append("'>")
                    .append("<white>").append(syntax).append("</white></hover></click>")
                    .append(" <dark_gray>-</dark_gray> <gray>").append(Messages.sc(entry.description())).append("</gray>");
        }
        sender.sendMessage(Messages.MINI.deserialize(menu.toString()));
    }

    private void version(CommandSender sender) {
        if (!sender.hasPermission("droptags.version")) {
            sender.sendMessage(Messages.noPermission());
            return;
        }
        // The Spigot lookup is an HTTP call, so off the main thread.
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            VersionCheck.Result result = plugin.versionCheck().refresh();

            sender.sendMessage(Messages.prefixed(Messages.sc("running version") + " <white>"
                    + Messages.sc("v") + result.running() + "</white>"));

            switch (result.remote()) {
                case CHECKED -> {
                    if (result.outdated()) {
                        sender.sendMessage(Messages.updateNotice(result));
                    } else if (result.aheadOfSpigot()) {
                        sender.sendMessage(Messages.devBuildNotice(result));
                    } else {
                        sender.sendMessage(Messages.prefixed("<green>" + Messages.sc("up to date") + "</green>"));
                    }
                }
                case FAILED -> sender.sendMessage(Messages.prefixed("<gray>"
                        + Messages.sc("couldn't reach spigot, try again later") + "</gray>"));
                case DISABLED -> sender.sendMessage(Messages.prefixed("<gray>"
                        + Messages.sc("update checking is off") + "</gray>"));
            }
        });
    }

    private void toggle(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Messages.prefixed("<red>" + Messages.sc("only players can toggle their labels") + "</red>"));
            return;
        }
        if (!player.hasPermission("droptags.toggle")) {
            player.sendMessage(Messages.noPermission());
            return;
        }
        boolean hide = !plugin.labeler().isHiddenFor(player);
        plugin.labeler().setHidden(player, hide);
        player.sendMessage(hide
                ? Messages.prefixed("<red>" + Messages.sc("labels hidden for you") + "</red>")
                : Messages.prefixed("<green>" + Messages.sc("labels visible again") + "</green>"));
    }

    private void update(CommandSender sender) {
        if (!sender.hasPermission("droptags.update")) {
            sender.sendMessage(Messages.noPermission());
            return;
        }
        // Version lookup + jar download are network calls, so off the main thread.
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            VersionCheck.Result result = plugin.versionCheck().refresh();
            if (result.remote() != VersionCheck.Remote.CHECKED) {
                sender.sendMessage(Messages.prefixed("<gray>" + Messages.sc(
                        result.remote() == VersionCheck.Remote.DISABLED
                                ? "update checking is off"
                                : "couldn't reach spigot, try again later") + "</gray>"));
                return;
            }
            if (!result.outdated()) {
                sender.sendMessage(Messages.prefixed("<green>" + Messages.sc("nothing to update, you're on") + " <white>"
                        + Messages.sc("v") + result.running() + "</white></green>"));
                return;
            }
            sender.sendMessage(Messages.prefixed("<gray>" + Messages.sc("downloading") + " <white>"
                    + Messages.sc("v") + result.remoteLatest() + "</white>...</gray>"));
            UpdateDownloader.Result download = plugin.updateDownloader().download(result);
            switch (download.status()) {
                case DOWNLOADED -> sender.sendMessage(Messages.prefixed("<green>" + Messages.sc("downloaded") + " <white>"
                        + Messages.sc("v") + download.version() + "</white>, "
                        + Messages.sc("restart the server to apply it") + "</green>"));
                case ALREADY_STAGED -> sender.sendMessage(Messages.prefixed("<green><white>" + Messages.sc("v")
                        + download.version() + "</white> " + Messages.sc("is already downloaded, restart the server to apply it")
                        + "</green>"));
                case MIRROR_BEHIND -> sender.sendMessage(Messages.prefixed("<gray>"
                        + Messages.sc("the download mirror hasn't caught up to") + " <white>" + Messages.sc("v")
                        + result.remoteLatest() + "</white> " + Messages.sc("yet, try again in a few minutes") + "</gray>"));
                case FAILED -> sender.sendMessage(Messages.prefixed("<red>" + Messages.sc("download failed") + "</red> <gray>"
                        + Messages.sc("grab it from the spigot page instead") + "</gray>"));
            }
        });
    }

    private void reload(CommandSender sender) {
        if (!sender.hasPermission("droptags.reload")) {
            sender.sendMessage(Messages.noPermission());
            return;
        }
        plugin.reload();
        sender.sendMessage(Messages.prefixed("<green>" + Messages.sc("config reloaded") + "</green>"));
    }
}
