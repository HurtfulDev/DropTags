package me.hurtful.droptags;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;

/** Shared MiniMessage helpers so every DropTags message has one voice. */
final class Messages {

    static final MiniMessage MINI = MiniMessage.miniMessage();
    static final String GRADIENT_OPEN = "<gradient:#ffd75e:#ffab2e>";

    private Messages() {
    }

    static String sc(String text) {
        return SmallCaps.convert(text);
    }

    static Component prefixed(String body) {
        return MINI.deserialize(GRADIENT_OPEN + sc("DropTags") + "</gradient> <dark_gray>»</dark_gray> " + body);
    }

    static Component noPermission() {
        return prefixed("<red>" + sc("you don't have permission for that") + "</red>");
    }

    /** Running something newer than the published release - unreleased territory. */
    static Component devBuildNotice(VersionCheck.Result result) {
        return prefixed("<yellow>" + sc("development build") + "</yellow> <gray>"
                + sc("you're ahead of the latest spigot release") + " <white>" + sc("v") + result.remoteLatest()
                + "</white>, " + sc("proceed with caution") + "</gray>");
    }

    /** "a newer release is out on spigot" with click-to-update and page links. */
    static Component updateNotice(VersionCheck.Result result) {
        return prefixed("<red>" + sc("outdated!") + "</red> <gray><white>" + sc("v") + result.remoteLatest()
                + "</white> " + sc("is out on spigot") + " <dark_gray>-</dark_gray> "
                + "<click:run_command:'/droptags update'><hover:show_text:'" + sc("download it into the update folder")
                + "'><aqua><underlined>" + sc("update now") + "</underlined></aqua></hover></click>"
                + " <dark_gray>|</dark_gray> " + pageLink() + "</gray>");
    }

    private static String pageLink() {
        String url = "https://www.spigotmc.org/resources/" + VersionCheck.SPIGOT_RESOURCE_ID + "/";
        return "<click:open_url:'" + url + "'><hover:show_text:'" + sc("open the spigot page")
                + "'><aqua><underlined>" + sc("page") + "</underlined></aqua></hover></click>";
    }
}
