# Cobblestead

Your Pokémon pastures become a camp that grows with your adventure. For NeoForge 1.21.1.

**Status: prototype (0.1.0).**

## Required mods

Install Cobblestead and the required mods on both the server and every client. If a required mod is missing, the game stops at startup and names it.

| Mod | Version | Needed? | Why |
|---|---|---|---|
| NeoForge | 21.1.219 or newer, for Minecraft 1.21.1 | **Required** | Mod loader |
| [Cobblemon](https://modrinth.com/mod/cobblemon) | 1.8.x (tested with 1.8.4) | **Required** | Pokémon and Pastures. It needs Kotlin for Forge |
| Cobbleworkers | 2.x (tested with 2.0.7) | **Required** | The jobs that camp levels unlock and improve |
| FTB Teams | 2101.1.0 or newer (tested with 2101.1.12) | Optional | A party shares one camp. Without it, each player has their own |

The built-in levels need nothing else. A modpack can also ask for advancements from any other mod, such as trainer wins from Radical Cobblemon Trainers. If that mod is missing, the requirement is skipped, so nobody gets stuck.

## How it works

1. Craft a **Camp Hall** (3 `apricorn, lantern, apricorn` / `planks, barrel, planks` / `planks, planks, planks`) and place it at your base.
2. Every Pasture within 64 blocks belongs to the camp.
3. Right-click the hall to open its screen: what the next level needs (things to build around it, supplies, and optionally advancements) and what it brings. *Hand in supplies* takes what's needed from your inventory.
4. Right-click with a supply in hand to deliver it, in as many trips as you like. Delivered items are used up.
5. Once everything is ticked, right-click again to level up and unlock more jobs.

| Level | New jobs |
|---|---|
| 1 Campsite | Crops, berries, watering, Pickup and other basics. Also what a Pasture does without a hall |
| 2 Farm | Apricorns, honey, fishing, furnace fuel, camp medic |
| 3 Village | Mints, tumblestone, amethyst, dig site, poison arrows |
| 4 Town | Nether wart, treasure diving, brewing fuel |
| 5 City | None: the best finds for every looting job |

Looting jobs also find better things as the camp grows. New finds come on top of the earlier ones, which never get rarer:

| Level | Pickup | Fishing | Dig site | Treasure diving | Honeycomb |
|---|---|---|---|---|---|
| 1 | Poké Balls, remedies, Oran Berries, apricorn seeds, small EXP candies | | | | |
| 2 | Great Balls, Super Potions, bigger candies | Plenty of cod and salmon, ink, Relic Coins, Net Balls | | | 1 to 3 |
| 3 | Ultra Balls, Hyper Potions, Revives | Lure and Dive Balls, prismarine, candies | Iron, copper, gold, coal, redstone, lapis, bones, some fossils | | 2 to 4 |
| 4 | Type gems, rarely an evolution stone | Water Gems, Nautilus Shells, rarely a Water Stone | More fossils and iron, diamonds, tumblestone, weather rocks | Relic Coins, enchanted books, prismarine, special Balls, gems, gold, emeralds | 3 to 5 |
| 5 | Strong held items, Ability Capsules, Rare Candies, more evolution stones | Rare scales, more Relic Coins | Even more fossils and diamonds, emeralds, Dragon Fangs | Better enchanted books, Dragon Scales, Prism Scales, Hearts of the Sea | 4 to 6 |

- One hall per player, or per FTB Teams party. Any member's advancements count for the whole party, even while that member is offline. The level belongs to the team, not the block: pick the hall up and place it elsewhere, nothing is lost.
- Everyone in a party keeps the camp level they reached together: after leaving, their next hall starts at that level. When a party ends, its hall goes to the player who founded the camp. When players team up, the party's camp takes the highest level any of them reached.
- The hall's level is all that matters for loot: the same worker finds better things as the camp grows.
- A level never goes down, even if you tear the buildings down.
- Jobs a camp level doesn't mention are never locked, so jobs from other datapacks keep working.

Commands: `/cobblestead here` (level where you stand), `/cobblestead level <player> [level]` (operators: read or set a camp's level).

## Settings

`config/cobblestead-server.toml` (or the world's `serverconfig/`): `campRadius` (8 to 128 blocks, 64 by default) and `lockJobs` (whether levels lock jobs at all).

## For modpacks

Levels are data files: `data/<namespace>/cobblestead/camp_levels/<name>.json`. A file at the same path as one of ours replaces it.

```json
{
  "level": 2,
  "name": "Farm",
  "advancements": [{ "id": "rctmod:trainers/defeat_leader_brock", "name": "Beat Brock" }],
  "buildings": [{ "block": "#minecraft:crops", "count": 32, "name": "Crops" }],
  "supplies": [{ "item": "minecraft:bread", "count": 16 }],
  "unlocks": ["cobbleworkers:apricorn_harvester"]
}
```

`#` means a tag. A building can also ask for block states: `"properties": { "lit": "true" }`. Every part except `level` and `name` is optional. Each level reached gives the advancement `cobblestead:camp/level_<n>`, which quests can check.

`improves` is an optional text shown with the level, for things it makes better.

Loot tables can use the condition `{ "condition": "cobblestead:camp_level", "level": 3 }`: true when the camp has reached that level. A worker counts for its Pasture's camp. The looting jobs use `cobblestead:pickup`, `fishing`, `dig_site`, `diving` and `honey`, which a datapack can replace.

## Performance

- The hall has no block entity and never ticks.
- Workers read their camp's level from memory: no world access and no file reading. The list is rebuilt only when a camp changes.
- Buildings are counted only when someone uses the hall, and only in loaded chunks.
- `CampTests.speed` measures both and fails when they get slow.

## Building

Copy three jars from a modpack into `libs/`: `cobbleworkers-neoforge-2.0.7-1.8.3.jar`, `ftb-teams-neoforge-2101.1.12.jar` and `architectury-13.0.12-neoforge.jar`. Then, with Java 21:

```
./gradlew build gametestJar
sh tools/gametest.sh <NeoForge server with the mods> <empty test folder>
```

The test script starts a throwaway server, runs the in-game tests in it and stops it. The test jar is separate: never ship it.

## Licence

Cobblestead is open source under the [GNU GPL v3](LICENSE) (`GPL-3.0-only`), a copyleft licence. You may use, change and share it, and put it in any modpack. If you share a changed version, or a mod that includes our code, it must be open source under the same licence.

Modpacks that only include the mod file don't have to change their own licence.

Minecraft and some mods, such as FTB Teams, are not open source. An [extra permission](LICENSE-EXCEPTION.md) makes it clear that you may still share Cobblestead, or a changed version of it, to work with them. Code based on Cobblestead itself must stay under the GPL.

Cobbleworkers is a separate mod by its own authors, under the MPL 2.0. Cobblestead ships none of its code, only changed copies of five of its job files (`data/cobbleworkers/jobs/`), which stay under the [MPL 2.0](https://www.mozilla.org/MPL/2.0/).
