> **Note:** This file was written specifically for Claude (Claude Code), so
> some wording may not fit other agents exactly — e.g. Claude-specific tool
> names, skills, or features. Interpret those in terms of your own equivalents.
>
> The master copy of the global rules these instructions build on lives at
> `{USER HOME}/.claude/CLAUDE.md` (e.g. `C:\Users\<user>\.claude\CLAUDE.md`).
> Read it as well; rules there apply unless this file overrides them.

# OpenDuels

A 1v1 dueling plugin for Paper 26.3 built on BukkitOfUtils (BOU). Its modes and kits
are ported from PeakPVP Practice (`C:\Development\Java\PeakPVP\Practice`).
It covers duels only: no parties, tournaments, friends, messaging or moderation.

**Branch `dev/survival-server`** is the survival-server edition, modelled on Duels
(https://github.com/dumbo-the-developer/Duels). Players play survival normally; there is no
lobby, lobby hotbar or lobby protection. `/duel <player>` opens a kit menu (presets with
NethPot/SMP/Cart first, custom kits, `current-inv-same`, `current-inv-different`), and every
player's survival state is stashed before a match, spectating or editing and restored after.

## Build

```powershell
.\gradlew.bat build          # build/libs/OpenDuels-<version>.jar
```

- The plugin compiles for **Java 11** (`options.release = 11`), BOU's language level, while
  the toolchain stays on JDK 25 because paper-api 26.x ships Java 25 class files. No records,
  switch expressions or arrow `case`s, `instanceof` patterns, text blocks, or Java 12+ APIs
  (`HexFormat`, `Stream.toList()`, `List.getFirst()`, `StringBuilder.isEmpty()`); javac's
  `--release 11` rejects them. Use Lombok `@Value @Accessors(fluent = true)` where a record
  would go. A 26.3 server itself needs Java 25; Java 11 here means class-file and language level.
- Gradle runs its daemon on a Java 25 toolchain (`gradle/gradle-daemon-jvm.properties`),
  so the build works even when `JAVA_HOME` points at a newer JDK that Gradle 9.6 cannot run on.
- Compiles against `paper-api 26.3.build.175-stable`; check another line with
  `.\gradlew.bat compileJava '-PpaperApi=<version>'`.
- BOU (`gg.drak:BukkitOfUtils:1.19.4`) is `compileOnly` and must never be shaded.
- Storage drivers (HikariCP, H2, MySQL, MongoDB) are `compileOnly` and reach the server
  through `plugin.yml` `libraries:`. Their versions live in `build.gradle`'s `libs` map and
  are expanded into `plugin.yml`; change them in one place only.
- There are no tests. To smoke-test, load the jar plus BOU 1.19.4 on a Paper 26.3 server.

## Layout (`src/main/java/gg/drak/openduels`)

| Package | Contents |
|---|---|
| `OpenDuels` | `BetterPlugin` main; builds every service in `onBaseEnabled()` |
| `config/` | BOU `SimpleConfiguration` files: `config.yml`, `messages.yml`, `modes.yml` |
| `mode/` | `Mode` (`Source`: preset kit, sender's inventory, own inventory), `Rules`, `MatchType`, `ModeRegistry` (17 preset modes, 2 inventory modes, command aliases) |
| `kit/` | `Kit` (36 + armour + off hand), `Layout`, `SettingsPreset`, `DefaultKits` (Practice loadouts), `KitService`, `CustomKit`, `KitSetting`, `GoldenHead` |
| `arena/` | `Arena`, `Cuboid`, `VoidWorlds` (void instance and edit worlds), `ArenaSnapshot` (block palette, restored over ticks), `ArenaService`, `ArenaInstances` (match copies built at runtime in the void instance world), `ArenaDrops` (tags match drops so resets remove them wherever they landed) |
| `arena/edit/` | `/duels admin edit` arena editor (`ArenaEditService`, session, tools, menus, particles) and the standalone selection wand |
| `hook/` | `HookService` and soft hooks (`McMMOHook`, `FlyingAllowedHook`, `TabHook`, `GeneralPvpHook`, `AxGravesHook`, `XMarriageHook`, `GSitHook`, `CorpseHook`, `CuriosHook`, `PehkuiHook`, `OriginsHook`) that switch other plugins off for fighters, hide duel spectators' spectator mode in TAB, or exempt kit holders from GeneralPVP's item caps |
| `match/` | `Match` (rounds, deaths, results, stats), `MatchListener` and `KitRulesListener` (per-match rules), `matches/` mode subclasses |
| `queue/`, `duel/` | Unranked/ranked queues; `/duel` requests |
| `profile/` | `Profile`, `ProfileService` (async preload), `StashService` (survival state saved to `stashes/<uuid>.yml`), `SurvivalGuard` (keeps duel items out of survival), `PlayerReset`, `PlayerScale` |
| `editor/` | Layout editor and custom kit builder |
| `storage/` | `Storage` with `SqlStorage` (H2/MySQL) and `MongoStorage`; `DataService` owns the storage thread and leaderboard cache |
| `gui/` | `Menu`/`PagedMenu` on BOU `ScreenInstance`, plus every menu |
| `command/` | `DuelsCommand` (BOU `SimplifiedCommand`) and all commands; `AdminCommand` is `/duels` with `admin <subcommand>` |
| `papi/` | `DuelsExpansion` (BOU `BetterExpansion`), loaded only when PlaceholderAPI is enabled |

## Conventions

- Every command must be declared in `plugin.yml`; BOU binds it by name when the command
  object is constructed. Construct each once, in `OpenDuels.onBaseEnabled()`.
- `SimpleConfiguration.init()` runs from the superclass constructor, before subclass
  fields exist. Config classes keep no instance fields; message defaults are a static map.
- All storage calls run on `DataService`'s single thread (`run` / `supply`), never the main thread.
- Match rules are enforced through events per match, never world gamerules: copies of every
  arena share the instance world, which copies the main world's difficulty and gamerules.
- Player-facing text is MiniMessage with `{name}` placeholders (`Text.apply` escapes values).
- Menus close through `Menu.closeThen(...)`, never `closeInventory()` inside a click.
- Saved arenas are templates. Matches only ever run in copies `ArenaInstances` builds from
  the snapshot in the instance world (`arenas.instance-world`, wiped of chunks on every start),
  side by side along X at `z = 0`. Copies are `Arena`s with `template` set; they are never in
  `ArenaService.arenas` or `arenas.yml` (`get` finds saved arenas, `getAny` copies too). Region
  lookups (`activeAt`, `arenaAt`) cover copies. A copy whose template's `signature` changed is
  torn down when idle; `ArenaService.save()` and `saveSnapshot` trigger that refresh.
- `MatchService.start` returns null while no copy is idle and a build is queued; queues retry,
  and `DuelService` waits through `ArenaInstances.await`.
- Copy blocks are restored from the snapshot after every match and between rounds, so
  matches never track individual block changes for rollback.
- `PlayerReset.reset` sets `minecraft:scale` to 1.0 (base value, plugin modifiers removed) through
  `PlayerScale`; the stash saves the base value and every modifier not carried by an equipped item
  (vanilla re-adds those itself) under `scale`, and `StashService.apply` puts them back after the
  inventory. A stash without `scale` keeps the player's current scale.
- `PehkuiHook` does the same for Pehkui's scale types (any loader; found by its API classes through
  `NeoForgeBus.find`): `save` writes every type away from its default (id, base, target, tick
  delay) to `hooks.pehkui`, `reset` sets base and target back to each type's default, and `load`
  resets then reapplies the saved ones. It never calls `resetScale()`, which also drops other
  mods' scale modifiers. Methods are found by name with primitive parameters, since Pehkui's
  Minecraft parameter types are remapped per loader.
- `OriginsHook` covers Neo Origins (CyberDay1's NeoForge port, `com.cyberday1.neoorigins`) through
  `NeoOriginsAPI` by reflection: `save` writes every layer's origin to `hooks.origins`, `reset`
  empties every layer with `clearOrigin` (revoking its powers) unless the player is fighting a
  current-inventory duel (`MatchService.fighting` + `Mode.usesInventories`), where they keep their
  own origins, and `load` sets them back, falling back to `OriginChangeService.set(..., ADMIN)`
  when another player claimed a unique origin meanwhile. `load` logs instead of throwing.
  Clearing keeps Neo Origins' "has picked" flag, so no picker opens. `StashService.apply` clamps
  restored health to `getMaxHealth()`, so restored attribute modifiers' hearts count.
- `PlayerReset.reset` keeps flight on for spectator and creative mode; Bukkit would otherwise
  let spectators fall through the void.
- `/duels admin arena create <name>` opens the arena editor for players
  (`ArenaEditService.create`); a session on a created arena that ends before its first save
  deletes the arena.
- An editor whose arena has no spectator point, spawns or region yet is teleported to an
  empty stretch (`arenas.edit-slot-width` blocks along X at `z = 0`) of the edit world
  (`arenas.edit-world`, a saved void world loaded by `ArenaService.startInstances`; it must
  never be the wiped instance world). The stretch is held on the session (`slot`) and is the
  build area until a region is set. Editors always get flight allowed and on.
- Survival state: anything that resets a player's inventory (match start, spectating, the
  editors) calls `StashService.stash` first and aborts if it returns false; anything that
  ends that activity calls `StashService.restore`. Stashes are never overwritten, are written
  before the player is touched, and are deleted only after a successful restore.
- The custom kit editor keeps the kit being built in `EditSession` (storage, armour, off hand,
  addressed by kit position) and the player's real inventory empty; `EditorService.capture`
  sweeps anything found there back into the kit. Every editor sub-menu implements
  `EditorScreen`, or moving to it counts as closing the editor (which saves and ends it).
- Kit, palette and copied-inventory items must never reach survival. New ways for a fighter
  or editor to hand items on (containers, entities, commands) are blocked in `SurvivalGuard`.
- Current-inventory modes take their loadouts from `Kit.of(...)` in `MatchService.start`,
  before stashing, and keep them on the `Match` (`kitFor(side)`); they force drop, place and
  break off whatever `modes.yml` says.
- Admin subcommands live under `/duels admin <subcommand>`, each gated by
  `openduels.commands.admin.<subcommand>` (declared in `plugin.yml`, children of
  `openduels.commands.admin.*` and `openduels.admin`). A new admin subcommand needs the node,
  a `admin.help-<subcommand>` message and a case in `AdminCommand`.
- `/duels admin kits <enable|disable|list> (kit)` writes `modes.<id>.enabled` (`modes.custom.enabled`
  for custom kits) through `ModeRegistry.setEnabled`, which rebuilds the registry, so a disabled
  mode is simply absent from every menu and completion. Requests and queue entries keep their
  `Mode`, so `DuelService.send`/`confirm` check `ModeRegistry.available`, and disabling a mode
  empties its queues. New entry points to custom kits check `customKitsEnabled()`.
- Arena types are validated against `ModeRegistry.arenaTypes()` (map types, `custom`, mode ids),
  never a hand-written list.
- A match's rules start as the mode's shared `Rules`; per-match changes (a duel's round count)
  go through `Match.setRounds`, which copies them first. Never mutate `mode.getRules()`.
- Duel requests carry their own `Rules` copy, set in `DuelSetupMenu` after the kit is picked
  and passed to `MatchService.start(..., rules)` (which keeps block and item rules off for
  current-inventory modes). `/accept` opens `DuelReviewMenu`; only its Confirm calls
  `DuelService.confirm`. A request back to the same non-custom kit auto-accepts when
  `Rules.sameAs` holds (never for `current-inv-same`), otherwise opens the review menu.
  A request's timer is paused while its target has `DuelReviewMenu` (or the settings view it
  opened) open; `DuelService`'s ticker resumes it once neither is the open inventory.
- Players' saved match settings are `SettingsPreset`s (`setting_presets` table/collection), keyed
  by kit: a mode id, or `custom:<slot>` for a custom kit. Slots 1-10 are presets; slot 0 only
  names which preset is the player's default (`defaultPointer`/`defaultPreset`, rules text
  `default-preset=<n>`). With none, the default is the server's: the kit's own rules (the
  nether star in `DuelPresetsMenu`). Shift + left click on a preset toggles it as the default.
  Presets hold the stored text and only become `Rules` over the mode's rules (`applyTo`), so hits
  to win and respawn time stay the mode's. `DuelSetupMenu` starts from the default.
  `ProfileService.deleteCustomKit` deletes that slot's presets too. Queues never read them.
- `TabHook` uses TAB internals (`TabList.blockSpectator`/`unblockSpectator`) by reflection,
  since TAB's API has no per-player spectator control; it follows `PlayerGameModeChangeEvent`.
- Hooks into other plugins are only class-loaded after `isPluginEnabled(...)`. Fighters get
  `HookService.suppress` at match start; `StashService.restore` calls `release`.
  `GeneralPvpHook` grants GeneralPVP's bypass permissions in `beforeStash` (and again in
  `suppress`, since `stash` skips `beforeStash` when a stash file exists), so they cover editors
  as well as fighters (GeneralPVP drops stacks over its caps every 5 ticks). `AxGravesHook`
  cancels AxGraves' `GravePreSpawnEvent` (registered by reflection through `registerEvent`) for
  players not FREE/QUEUED and for deaths in the instance or edit world. `XMarriageHook` cancels
  plugin-caused potion effects on fighters when xMarriage's classes are on the call stack
  (`StackWalker`), since xMarriage has no API or events for its partner/family/pregnancy perks.
  `GSitHook` (GSit or GSitPro, which share the `dev.geco.gsit` API) cancels GSit's `Pre*` sit/pose/crawl/player-sit events (by reflection, like
  AxGraves) for players not FREE/QUEUED, and its `suppress` ends any seat, pose or crawl
  through `GSitAPI` with `StopReason.PLUGIN`. `CorpseHook` covers the Corpse mod on NeoForge
  hybrids (Youer, Mohist, ...): it is found by class through the server's class loader, not
  `isPluginEnabled`, and adds listeners to `NeoForge.EVENT_BUS` by reflection (`NeoForgeBus`,
  shared by every NeoForge mod hook, which also holds their "in duels" test). For the same
  players and worlds as AxGraves, it takes the drops out of `LivingDropsEvent` at `LOW`, cancels
  any `CorpseEntity` joining a level meanwhile, and puts the drops back at `LOWEST` (after
  corelib's own `LOWEST` listener, which spawns the corpse and clears the drops). Never cancel
  `LivingDropsEvent` for this: corelib would keep its per-player death record forever. The bus
  outlives the plugin, so `HookService.shutdown` (from `onBaseDisable`) unregisters them.
  `CuriosHook` treats Curios' slots as survival state: `DuelHook.save`/`load` put them in the
  stash (`hooks.curios`, Curios' `saveInventory` NBT), `PlayerReset.reset` empties them through
  `HookService.reset` (the stash restore passes `hooks = false` and loads them itself, and a stash
  without the key leaves equipped curios alone), and current-inventory duels `capture` them in
  `MatchService.start` with the kits (`Match.setHookItems`; the challenger's for both sides in
  `current-inv-same`) and `equip` them in `Match.prepare` every round. Slot counts are saved
  too, and loads widen each slot type back to them with a transient `openduels:restore` slot
  modifier for 10 ticks, since `loadInventory` skips items past the current size. `CurioDropsEvent`
  is cancelled only for stashed players (Curios has already removed the items). New state another plugin keeps outside the vanilla inventory
  goes through the same `DuelHook` methods. OpenDonut
  softdepends OpenDuels, so OpenDuels must never softdepend OpenDonut (circular load).
