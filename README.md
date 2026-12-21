# Cobblestead

Your Pokémon pastures become a camp that grows with your adventure. For NeoForge 1.21.1 with Cobblemon 1.8.4 and Cobbleworkers 2.0.7. FTB Teams is optional.

**Status: prototype (0.1.0).** The checklist is shown in chat; a proper screen comes later.

## How it works

1. Craft a **Camp Hall** (3 `apricorn, lantern, apricorn` / `planks, barrel, planks` / `planks, planks, planks`) and place it at your base.
2. Every Pasture within 64 blocks belongs to the camp.
3. Right-click the hall to see what the next level needs: things to build around it, supplies, and optionally advancements.
4. Right-click with a supply in hand to deliver it, in as many trips as you like. Delivered items are used up.
5. Once everything is ticked, right-click again to level up and unlock more jobs.

| Level | New jobs |
|---|---|
| 1 Campsite | Crops, berries, watering, Pickup and other basics. Also what a Pasture does without a hall |
| 2 Farm | Apricorns, honey, fishing, furnace fuel, camp medic |
| 3 Village | Mints, tumblestone, amethyst, dig site, poison arrows |
| 4 Town | Nether wart, treasure diving, brewing fuel |
| 5 City | None: the best finds for every looting job |

Looting jobs also find better things as the camp grows:

| Level | Pickup | Fishing | Dig site | Treasure diving | Honeycomb |
|---|---|---|---|---|---|
| 1 | Poké Balls, remedies, Oran Berries, apricorn seeds, small EXP candies | | | | |
| 2 | Great Balls, Super Potions, bigger candies | Plenty of cod and salmon, ink, Relic Coins, Net Balls | | | 1 to 3 |
| 3 | Ultra Balls, Hyper Potions, Revives | Lure and Dive Balls, prismarine, candies | Iron, copper, gold, coal, redstone, lapis, bones, some fossils | | 2 to 4 |
| 4 | Type gems, rarely an evolution stone | Water Gems, Nautilus Shells, rarely a Water Stone | More fossils and iron, diamonds, tumblestone, weather rocks | Relic Coins, enchanted books, prismarine, special Balls, gems, gold, emeralds | 3 to 5 |
| 5 | Strong held items, Ability Capsules, Rare Candies, more evolution stones | Rare scales, more Relic Coins | Even more fossils and diamonds, emeralds, Dragon Fangs | Better enchanted books, Dragon Scales, Prism Scales, Hearts of the Sea | 4 to 6 |

- One hall per player, or per FTB Teams party. The level belongs to the team, not the block: pick the hall up and place it elsewhere, nothing is lost.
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

Two jars aren't on a public Maven. Copy them from a modpack into `libs/`: `cobbleworkers-neoforge-2.0.7-1.8.3.jar` and `ftb-teams-neoforge-2101.1.12.jar`. Then, with Java 21:

```
./gradlew build gametestJar
sh tools/gametest.sh <NeoForge server with the mods> <empty test folder>
```

The test script starts a throwaway server, runs the in-game tests in it and stops it. The test jar is separate: never ship it.

## Licence

GPL-3.0. Cobbleworkers is a separate mod by its own authors; Cobblestead changes its job list at runtime and ships none of its code.
