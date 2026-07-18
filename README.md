<div align="center">
  <img src="branding/icon-1024.png" width="128" alt="DropTags icon">
  <h1>DropTags</h1>
  <p><b>Clean floating labels for dropped items — small caps name, stack count, smart merging. Zero setup.</b></p>
  <p><a href="https://www.spigotmc.org/resources/137156/">SpigotMC page</a></p>
</div>

---

Ever stared at a pile of pixels on the floor wondering what it is and how many? DropTags puts a clean floating tag above every dropped item — the item's name in small caps plus the stack count, styled with a subtle gold gradient out of the box:

<p align="center"><b>ᴅɪᴀᴍᴏɴᴅ ꜱᴡᴏʀᴅ [x2] · ʙʟᴜᴇ ᴛᴇʀʀᴀᴄᴏᴛᴛᴀ [x14] · ᴇɴᴅᴇʀ ᴘᴇᴀʀʟ</b></p>

## Features

- **Instant labels** — every drop is tagged the moment it hits the ground, and counts update live as stacks combine.
- **Looks good with zero config** — small caps + gold gradient by default, or restyle the whole label with MiniMessage.
- **Smart stacking** — vanilla only merges drops that practically touch; DropTags pulls identical drops within a configurable radius into one labeled pile. Never above the real max stack size, and despawn timers and pickup delays stay honest.
- **Per-player toggle** — `/dt toggle` hides labels just for you, remembered across sessions. No packet libraries.
- **Respects renames** — anvil-renamed and custom items show their actual name with styling intact.
- **Plays nice** — drops named by other plugins (shop displays, crate items...) are left completely alone, plus world and material blacklists.
- **Self-cleaning** — labels are never written to disk and are removed the instant an item is picked up, merged, or despawns.
- **Self-updating** — checks GitHub Releases (with the Spigot API as fallback) and `/dt update` downloads the new jar straight into the server's update folder.

## Commands & Permissions

| Command | What it does | Permission | Default |
|---|---|---|---|
| `/dt help` | Permission-aware help menu | `droptags.help` | everyone |
| `/dt toggle` | Hide or show labels just for you | `droptags.toggle` | everyone |
| `/dt version` | Running version + update check | `droptags.version` | op |
| `/dt update` | Download the latest release, ready on next restart | `droptags.update` | op |
| `/dt reload` | Reload the config and restyle every label live | `droptags.reload` | op |

`/droptags` and `/dt` both work.

## Configuration

```yaml
# The label shown above a dropped stack of 2 or more items.
format: "<gradient:#ffd75e:#ffab2e><name></gradient> <dark_gray>[<white>x<count></white>]</dark_gray>"

# The label for single items.
format-single: "<gradient:#ffd75e:#ffab2e><name></gradient>"

show-count-only-when-stacked: true
color: white
blacklisted-worlds: []
blacklisted-materials: []

merge:
  enabled: true
  radius: 2.5

update-check:
  enabled: true
  notify-on-join: true
```

Full commented config: [`src/main/resources/config.yml`](src/main/resources/config.yml)

## Requirements

- **Paper 1.21+** (or a Paper fork like Purpur). Plain Spigot is not supported — the plugin uses Paper's text and display APIs.
- Java 21 or newer.

## Building

Standard Maven project:

```
mvn clean package
```

The jar lands in `target/DropTags-<version>.jar`.
