> **Note:** This file was written specifically for Claude (Claude Code), so
> some wording may not fit other agents exactly — e.g. Claude-specific tool
> names, skills, or features. Interpret those in terms of your own equivalents.
>
> The master copy of the global rules these instructions build on lives at
> `{USER HOME}/.claude/CLAUDE.md` (e.g. `C:\Users\<user>\.claude\CLAUDE.md`).
> Read it as well; rules there apply unless this file overrides them.

# OpenDuels

A 1v1 dueling plugin for Paper 26.3 built on BukkitOfUtils (BOU). Its modes and kits
are ported from PeakPVP Practice (`C:\Users\nitra\OneDrive\Development\Java\PeakPVP\Practice`).
It covers duels only: no parties, tournaments, friends, messaging or moderation.

## Build

```powershell
.\gradlew.bat build          # build/libs/OpenDuels-<version>.jar
```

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
| `mode/` | `Mode`, `Rules`, `MatchType`, `ModeRegistry` (the 17 built-in modes and their defaults) |
| `kit/` | `Kit` (36 + armour + off hand), `Layout`, `DefaultKits` (Practice loadouts), `KitService`, `CustomKit`, `GoldenHead` |
| `arena/` | `Arena`, `Cuboid`, `ArenaSnapshot` (block palette, restored over ticks), `ArenaService` |
| `match/` | `Match` (rounds, deaths, results, stats), `MatchListener` (per-match rules), `matches/` mode subclasses |
| `queue/`, `duel/` | Unranked/ranked queues; `/duel` requests |
| `profile/` | `Profile`, `ProfileService` (async preload), `LobbyService` (hotbar, protection), `PlayerReset` |
| `editor/` | Layout editor and custom kit builder |
| `storage/` | `Storage` with `SqlStorage` (H2/MySQL) and `MongoStorage`; `DataService` owns the storage thread and leaderboard cache |
| `gui/` | `Menu`/`PagedMenu` on BOU `ScreenInstance`, plus every menu |
| `command/` | `DuelsCommand` (BOU `SimplifiedCommand`) and all commands |
| `papi/` | `DuelsExpansion` (BOU `BetterExpansion`), loaded only when PlaceholderAPI is enabled |

## Conventions

- Every command must be declared in `plugin.yml`; BOU binds it by name when the command
  object is constructed. Construct each once, in `OpenDuels.onBaseEnabled()`.
- `SimpleConfiguration.init()` runs from the superclass constructor, before subclass
  fields exist. Config classes keep no instance fields; message defaults are a static map.
- All storage calls run on `DataService`'s single thread (`run` / `supply`), never the main thread.
- Match rules are enforced through events per match, never world gamerules: arenas share worlds.
- Player-facing text is MiniMessage with `{name}` placeholders (`Text.apply` escapes values).
- Menus close through `Menu.closeThen(...)`, never `closeInventory()` inside a click.
- Arena blocks are restored from the snapshot after every match and between rounds, so
  matches never track individual block changes for rollback.
