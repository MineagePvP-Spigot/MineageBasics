# MineageBasics 1.0.0

MineageBasics 1.0.0 for Minecraft 1.8.8, built with Java 8.

## December 15, 2026 fixes

- Commands matching multiple warmup rules share one timer, honor the longest wait and cancel on movement or damage when requested by any active warmup rule. Repeating either command cannot start an overlapping warmup.
- Blank language files and conflicting dotted and nested YAML keys now report a reload error while keeping the active settings. An explicit empty mapping in lang.yml still selects the built-in defaults.
- Active cooldowns and protected loot durations round up to whole seconds. Inspecting command settings no longer recurses through group inheritance.
- Fixed repeated searches on the same movement grid and replaced repeated list searches with a breadth-first traversal. Reduced allocation during movement checks and avoided unnecessary queue scans on completion and reload.
- Fixed recognition of Officer and Recruit on Turkish servers in the Mineage and Factions 2.7 adapters.

## Configuration and messages

- Added `plugins/MineageBasics/lang.yml` for version, reload, and Safe Promote messages. Feedback supports color codes and a configurable prefix with one separating space. Version output, player-not-found messages, and command usage use their own formatting.
- `/mineagebasics reload` applies language edits. An invalid config or language reload reports the problem and keeps the active settings. At startup, malformed `lang.yml` uses the bundled messages and preserves the file for editing.
- Updated config migration to schema v5. The upgrade adds missing defaults and fixes the old stock Safe Promote aliases while preserving customized rules, comments, formatting, and line endings. Safe in-place upgrades save an exact backup. Files with layouts that cannot be edited safely use the upgraded settings in memory.
- Added validation for invalid YAML, setting types, command aliases, and warmup or cooldown durations. Cooldown writes are atomic, active cooldowns persist through restarts, and invalid cooldown data is preserved for repair.

## Commands and integrations

- Implemented `/mineagebasics version` and its `/mineagebasics v` alias. Fixed the existing `/safepromote` and `/sp` shortcuts.
- Safe Promote now checks for an exact or unambiguous online player, confirms the target group, and reports the outcome. It accepts an optional leading slash in configured actions and stops subsequent actions when a command cannot dispatch.
- Fixed command warmups, rule ordering, cooldown handling, and reconnect or reload behavior. Delayed commands recheck permissions, applicable settings, and the player's current Vault group before running.
- Vault checks follow active provider registrations. Commands respect failed withdrawals and refund charges for failed actions when applicable.
- Reworked `/wild` to use one bounded search per player. Searches check the world border, safe terrain, and nearby factions. The destination and nearby claims are checked again before teleport, including after charging. Nether searches find destinations below protected roof levels. Successful teleports commit the fee and cooldown once.
- Fixed automatic and manual Factions adapter selection, including MineageFactions. Territory-restricted actions respect the availability of the required Factions hook.

## Gameplay protections

- Added `Border-Falling-Entities`, disabled by default. It blocks direct placement of falling blocks across or outside the vanilla world border and falling-block landings outside it. Players with `fbasics.antiglitch.border-falling-entities` can bypass the direct placement check.
- Improved ender pearl collision checks and handling of redirected destinations. Fixed cooldowns for actual wooden door and trapdoor openings and updated the MVdW cooldown placeholder to reflect the active timer.
- Fixed AntiPhase state on reload and reconnect, Faction Map handling of cross-world movement, and dismount checks around valid teleports. Nether roof checks use the final destination, and ordinary horse breeding beside walls remains available.
- Reworked AntiLooter to protect actual death drops and respect keep-inventory. Ownership survives partial or canceled pickups and is cleaned up after full pickups, merges, or expiry. Hopper handling respects protected drops.
- Fixed crop protection to evaluate actual placements and the pre-placement neighborhood. Updated dispenser and dropper handling for malformed items and later event replacements while preserving normal last-item dispensing. Book limits check the final edited book, and mcMMO piston protection uses the Minecraft 1.8 API.

## Public build

- Bundled the MIT-licensed minimal-json library for cooldown storage. The existing `userdata.json` format and malformed-file protection are preserved.
- Added build instructions and a checksum-verified helper for the legacy compile dependencies. The release includes the corresponding source and license notices.
