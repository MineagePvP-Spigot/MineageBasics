# MineageBasics

Factions utilities and gameplay protections based on FBasics.

## Supports
* Build target: Java 8 and Spigot 1.8.8.

## Features

* Patches many issues found on factions servers
  * Glitching through walls with horses, and boats
  * Promoting players via Buycraft and Enjin with a safety catch
  * Teleporting through walls with enderpearls or to the top of the nether
  * Duplicating crops by placing doors and other materials next to them
  * Duplicating ores with mcMMO
  * Duplicating consumables by blowing up inventory blocks
  * Any V-Clip or Phase hack through solid walls
* Supports Factions for checking territories with commands, wilderness and enderpearls
  * _Most mainstream Faction builds are supported:_
  * Factions 2.8 (MassiveCore 2.8)
  * Factions 2.7 (MassiveCore 2.7)
  * Factions 2.6 (MassiveCore 7.4)
  * FactionsUUID 1.6 by @drtshock
  * Saber-Factions 1.0.0 by DebuffPvP uses the FactionsUUID 1.6 adapter in AUTO mode.
  * FactionsUUID 1.8 by @externo6
* Advanced command editing
  * RegEx support
  * Enhanced aliasing with full argument support
  * Warmups with options to deny on movement and damage
  * Cooldowns that are saved on reboots
  * Blocking commands within faction territory
  * Add command fees
  * Separate permission group command modifiers with Vault support
  * Add your own permissions
* Wilderness command with full factions support

## Building from source

Run `./prepare-dependencies.sh` to retrieve and verify the six legacy compile-time dependencies from the original public FBasics repository. Then run `mvn clean package` with a Java 8 JDK. The packaged plugin is `FBasics/target/MineageBasics.jar`.

The MineageFactions adapter compiles against the public Factions 2.7 and MassiveCore 2.7 APIs. MineageBasics selects the adapter for the installed runtime plugin. The Factions, MassiveCore, Vault, and MVdWPlaceholderAPI build dependencies are provided separately from the release JAR.

Keep the existing `plugins/MineageBasics` folder when upgrading. With `update-config` enabled, MineageBasics adds missing top-level settings and updates the old stock Safe Promote aliases. For a standard block-style config, it edits the affected lines and saves the original as `config-*.yml.backup`. It applies upgrades in memory when the current YAML layout cannot be preserved safely. The active cooldown database stays in `userdata.json`. Failed reloads identify the invalid setting and retain the active settings.

MineageBasics creates `plugins/MineageBasics/lang.yml` for version, reload, and Safe Promote messages. The `Prefix` appears once with a single space on regular language messages. Version output, Safe Promote player-not-found output, and command usage use their own text and colors. Run `/mineagebasics reload` to apply edits.

## Commands

| **Command**          | **Description**                                    |
| -------------------- | -------------------------------------------------- |
| /mineagebasics reload      | Reloads the plugin                                 |
| /mineagebasics safepromote | Checks the player's previous group before promoting |
| /mineagebasics version     | View the current version                           |
| /mineagebasics wilderness  | Teleport to a random location in the wilderness    |

## Permissions

| **Permission**                              | **Description**                       | **Default** |
| ------------------------------------------- | ------------------------------------- | ----------- |
| fbasics.antiglitch.border-falling-entities  | Bypass direct border placement restrictions | operator |
| fbasics.antiglitch.phase                    | Bypass phase protection               | operator    |
| fbasics.antiglitch.faction-map              | Bypass faction map protection         | operator    |
| fbasics.antiglitch.dismount-clipping        | Bypass dismount clipping protection   | operator    |
| fbasics.antiglitch.nether-roof              | Bypass nether roof protection         | operator    |
| fbasics.antiglitch.inventory-dupe           | Bypass inventory dupe protection      | operator    |
| fbasics.antiglitch.crop-dupe                | Bypass crop dupe protection           | operator    |
| fbasics.antiglitch.book-limit               | Bypass book limit protection          | operator    |
| fbasics.antiglitch.enderpearls-cooldown     | Bypass the enderpearl cooldown        | operator    |
| fbasics.antiglitch.enderpearls-within-block | Bypass enderpearl block protection    | operator    |
| fbasics.antiglitch.enderpearls-factions     | Bypass enderpearl factions protection | operator    |
| fbasics.antilooter                          | Bypass loot protection                | operator    |
| fbasics.commands.cooldowns                  | Bypass command cooldowns              | operator    |
| fbasics.commands.warmups                    | Bypass command warmups                | operator    |
| fbasics.commands.warmups-move               | Bypass command warmup move cancel     | operator    |
| fbasics.commands.warmups-damage             | Bypass command warmup damage cancel   | operator    |
| fbasics.commands.prices                     | Bypass command fees                   | operator    |
| fbasics.commands.factions                   | Bypass command faction limitations    | operator    |
| fbasics.reload                              | Reload the plugin                     | operator    |
| fbasics.safepromote                         | Use the safepromote command           | operator    |
| fbasics.wilderness                          | Use the wilderness command            | everyone    |

The mcMMO piston protection applies globally because piston events have no associated player.

## Placeholders

| MVdWPlaceholderAPI placeholder | Description |
| --- | --- |
| `{fbasics_enderpearl_cooldown}` | Remaining ender pearl cooldown in seconds with one decimal place, such as `4.2`. Displays `Inactive` when no cooldown or player data is active. |

| Config placeholder | Where to use it | Description |
| --- | --- | --- |
| `{limit}` | `antiglitch-book-limit-message` | Maximum number of book pages. |
| `{time}` | Cooldown, warmup, and loot protection messages | The relevant wait or protection duration. |
| `{command}` | Command cooldown, warmup, and faction restriction messages | The command affected by the restriction or delay. |
| `{amount}` | `commands-paid-message` | The amount charged. In the bundled `${amount}` text, the dollar sign is literal. |
| `{x}`, `{y}`, `{z}`, `{world}` | `wilderness-success-message` | The destination's block coordinates and world. |
| `{attempts}` | `wilderness-attempts-message` | The configured teleport attempt limit. |
| `{name}`, `{old_group}`, `{new_group}` | Safe Promote command lists | The matched player name, expected old group, and requested new group. |

| Language placeholder | Where to use it | Description |
| --- | --- | --- |
| `{version}` | `version.message` | The installed plugin version. |
| `{reason}` | `reload.failed` | The configuration error reported by the failed reload. |
| `{name}`, `{old-group}` | Safe Promote feedback | The entered player name or the expected previous group. |
| `{action}`, `{number}`, `{count}` | Safe Promote command feedback | The promotion or fallback action, the one-based position of a failed command, and the number of commands dispatched. |

## License

MineageBasics is distributed under [GPL version 2](LICENSE). See [NOTICE.md](NOTICE.md) for upstream credit and bundled dependency source.
