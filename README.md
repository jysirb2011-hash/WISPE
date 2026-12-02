# Wisp SMP for Fabric 1.21.11

A **server-side Fabric mod** that remakes the WispSMP plugin (by Echovant) with every feature I could rebuild.
Vanilla clients can join: items are vanilla items with custom data, and menus are ordinary chest menus.

> **Status: written but NOT compiled or run.** I had no Minecraft/Fabric libraries or network when writing it, so
> I could only syntax-check it. Expect a handful of compile errors against the 1.21.11 API; the likely spots are
> listed at the bottom, and each is a one-line fix in one place. Check the log on first start.

## Build
Needs **JDK 21**. Uses Fabric Loom 1.14, official Mojang mappings, Fabric API 0.141.x.

```
gradle wrapper --gradle-version 9.2.1     # once, to create gradlew (or just open the folder in IntelliJ)
./gradlew build                           # jar ends up in build/libs/wispsmp-fabric-1.0.0.jar
```

## Install
1. Put the jar and **Fabric API** in your server's `mods/`.
2. **Portal Wand worlds (optional):** copy the original plugin's `portal-worlds.zip` (or just the original WispSMP jar)
   into `config/wispsmp/`. On first start the mod unpacks the five worlds into `<world>/dimensions/wisp/`.
3. Start the server (restart once after the first run: the void and Infinite dimensions are loaded from the mod's data).
4. Settings live in `config/wispsmp.json` (same sections and defaults as the plugin's config.yml).

## Commands (admin unless noted)
`/items` GUI of everything, `/division` `/thing <1|2>` `/swords <iron|diamond|netherite>` `/snorlax [player] [amount]`
`/dilation [cooldown <s>]` `/finder` `/wisppotion <resistance|luck>` `/restrictor give|clear|list|timer|global|ritual`
`/scaling [give|reset|reload]` `/port` `/tpbutton` `/levbutton` `/silhouette` `/index` `/portalwand`
`/bookofknowledge` `/secondgenbook` `/infinite [enter|ticket|leave*|roster*]` `/ritual [seconds|remove|reset-rares]`
`/pedestal summon|remove` `/lives on|off|ban|spectator` `/revive <name>` `/heartlock <p>` `/hearts <name> [n]` `/revivaleye`
`/wisp trust add|remove|list*` `/wisp worldtp <world>` `/wisp free <player>` `/wisp reload`. (* = everyone; `/wispbook` is used by the book's pages.)

## Features
| Feature | How it works here |
|---|---|
| **Division** (fishing rod) | Mark by hit / shoot / right-click / wind charge, then cast: swap places. No mark: swap with whoever you cast at (range 20). |
| **Thing 1 / 2** | Right-click: teleport to your partner (10 s cooldown). Link-saves (1 heart + regen/absorption/fire res), shared potion effects, double-death window. |
| **Swords** | Iron Guard Resistance IV, Diamond Gale Speed III, Netherite Fury Strength II while held. |
| **Snorlax** | Snowball freezes what it hits until it takes damage. |
| **Dilation** | Growing/holding/shrinking black ring, slows everyone inside, caster takes no damage (except /kill). |
| **Player Finder** | Compass: right-click cycles players, sneak = nearest. |
| **Restrictor** (+ pedestal) | Holds one item; hit a player and they can't use it. Cooldowns/timers per config. Pedestal ritual ends in a huge blast + a global restriction. |
| **Dragon Egg "Scaling"** | 21 stats, 200 points, exact costs decoded from the plugin; One Shot and Armor Break. Chest GUI. |
| **Port** + void dimension | Hit or step on a placed Port: banished to `wisp:void` (adventure mode). 3 h cooldown. |
| **TP / Levitation Buttons** | Place and press: hits the nearest other player within 32 blocks. |
| **Silhouette** | Invisibility while it has durability (72000, -1/s); any hit drains it. |
| **Index** | Right-click a player: chest menu of their inventory, take one thing for 5 min. Hit: scramble inventory. |
| **Lives** | 3 lives, hearts in name tags/tab, spectator or ban at 0, Eye of Revival, revival pedestals (the plugin's real blueprint), natural + spread spawning. |
| **Book o' Knowledge / Second Gen** | Clickable pages: all summons at the plugin's XP costs, Fractured/Lumber/Burrow, Origin, Gateway (with rings), Siphon, Randomizer, Kynara, SCRAM, 2x XP. |
| **The Infinite** | One Way Ticket (allium) into three endless layers, portals between them, layer 2 hurts on the ground by day. |
| **Command Block Ritual** | `/ritual`: spinning block, + shaped blast, then a command block with the random outcomes. |
| **Portal Wand** | The plugin's five worlds, then a random hop. |
| **Trust list** | `/wisp trust`: skipped by your items. |

## Differences from the plugin (what a server-side Fabric mod can't do)
- **Silhouette** hides your body but armor/held items stay visible (the plugin hid them with packets).
- **Dilation** slows people with potion effects; it can't change a single player's real tick rate.
- **Crafting-grid restrictor loading** is replaced by *sneak + right-click with the item in your offhand* (unload the same way).
- **The Infinite** uses vanilla flat terrain (plains / pale garden / flower forest) instead of the plugin's custom generators.
- **Portal worlds** need the original zip (not redistributed here).
- Red ritual sky, TAB/PlaceholderAPI hooks, and blocking commands inside the void are not implemented.
- Some details were inferred rather than read from the plugin: Siphon (recalls and buffs your summons), the Randomizer's
  "permanent" rolls, potion durations, the Snorlax freeze length (30 s failsafe), Fractured's break check (keep looking at the block).

## If it doesn't compile (most likely spots)
| Symptom | Fix (one place each) |
|---|---|
| `Perm.java`: `Permissions` / `permissions()` not found | use `Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(source)` |
| `Gui.java`: `ChestMenu` constructor / `sendAllDataToRemote` | check `ChestMenu(MenuType, int, Inventory, Container, int)`; `sendAllDataToRemote` may be `broadcastFullState()` |
| `WispMod.java`: `ServerChunkEvents.CHUNK_LOAD` lambda arity | older Fabric API passes only `(world, chunk)`; drop `newlyGenerated` and the new-chunk pedestals |
| `Finder.java`: `LodestoneTracker` / `GlobalPos.of` | constructor shape changed: check `LodestoneTracker(Optional<GlobalPos>, boolean)` |
| `Restrictor.java`: `ItemContainerContents.stream()` | use `nonEmptyItemsCopy()` / `copyOne()` |
| `Ids.java`: `getStringOr` / `getIntOr` | `CompoundTag` getters returning `Optional` in your mapping set: use `.getString(k).orElse(...)` |
| `Items.BLACK_BUNDLE` etc. missing | rename to the item constant that exists in 1.21.11 |
| Anything using `Identifier` / `ResourceLocation` | the mod avoids these (dimension names come from `ResourceKey.toString()`) |

All gameplay effects (effects, sounds, particles, teleports, items, attributes) go through vanilla **commands**
(`Fx.cmd`), so a wrong command string only breaks that one effect instead of failing to load.

## Build without installing anything (GitHub)
1. Make a free GitHub account and a new empty repository.
2. Upload everything in this folder (the `.github` folder included) to it.
3. Open the repository's **Actions** tab, click the latest "Build mod" run, and download the **wispsmp-fabric-jar** artifact.
   If the run fails, the log shows the compile errors: send them to me and I'll fix the code.
