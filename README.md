# OpenDuels

1v1 duels for Paper 26.3: preset kits from PeakPVP Practice, custom kits, unranked and
ranked queues, duel requests, spectating, and stats stored in H2, MySQL or MongoDB.

**Requires** [BukkitOfUtils](https://modrinth.com/plugin/6owv5fWs) 1.19.4+.
**Optional** PlaceholderAPI.

## Kits

Sword, Mace, Spear Elytra, Spear Mace, Vanilla (crystal), UHC, Axe, Diamond Pot, Bed Fight,
Bed Rush, Boxing, Bridge, Cart, Netherite SMP, NethPot, Spleef and Sumo. Every kit's
loadout, rules and icon can be changed in `modes.yml`, and any kit can be replaced in game
with `/od kit set <kit>` (your inventory becomes the kit).

Players can rearrange any preset kit with the kit editor, and build up to three (config)
custom kits of their own from an item palette, each with its own rules.

## Setting up arenas

Each arena is a region whose blocks are saved and restored after every match.

1. `/od arena create <name>`
2. Stand at two opposite corners: `/od arena set <name> pos1` and `/od arena set <name> pos2`
3. Stand at each spawn: `/od arena set <name> spawn1` and `/od arena set <name> spawn2`
4. Optional: `/od arena set <name> spectator`, `/od arena voidy <name> (y)`, `/od arena buildlimit <name> (y)`
5. Choose which kits it hosts: `/od arena types <name> flat,terrain`
6. `/od arena save <name>` to snapshot the blocks and enable it

| Map type | Kits | Extra setup |
|---|---|---|
| `flat` | Sword, Mace, Spear Elytra, Spear Mace, Diamond Pot, Boxing, Netherite SMP, NethPot | none |
| `terrain` | UHC, Axe | none |
| `vanilla` | Vanilla, Cart | none |
| `sumo` | Sumo | none (water or falling loses) |
| `spleef` | Spleef | none (snow blocks are breakable) |
| `bridge` | Bridge | `/od arena region <name> goal1 pos1` / `pos2`, same for `goal2` (goal1 is defended by the spawn1 player) |
| `bedfight` | Bed Fight | stand on each bed: `/od arena point <name> bed1`, `bed2` |
| `bedrush` | Bed Rush | `/od arena point <name> checkpoint1` to `checkpoint5`, from spawn1's end |
| `custom` | Custom kits (flat arenas work too) | none |

Run `/od arena save <name>` again after changing the arena's blocks. Copy an arena
with `/od arena clone <name> <new name> <dx> <dz>` to run more matches at once. Set the lobby with
`/od setlobby`.

## Commands

| Command | Description |
|---|---|
| `/duel <player> (kit)` | Challenge a player; without a kit, pick one from a menu |
| `/accept (player)`, `/deny (player)` | Answer a duel request |
| `/queue (kit)`, `/ranked (kit)` | Join a queue, or open the queue menu |
| `/leave` | Leave your queue, editor, spectating session or match (forfeits) |
| `/spectate <player>` | Watch a match |
| `/stats (player)` | Stats menu |
| `/leaderboard (kit) (stat)` | Leaderboard menu |
| `/kiteditor (<kit>\|save\|reset\|cancel)` | Rearrange preset kits |
| `/customkit (create (name)\|edit <slot>\|rules <slot>\|rename <slot> <name>\|delete <slot>\|palette\|save\|cancel)` | Custom kits |
| `/openduels` (`/od`) | Admin: `reload`, `setlobby`, `arena ...`, `kit set\|reset\|give <kit>`, `resetstats <player>`, `endmatch <player>` |

Permissions: `openduels.player` (all player features, default true), `openduels.admin` (op),
`openduels.admin.build` (build in the lobby in creative).

## Storage

Set `storage.type` in `config.yml` to `h2` (default, a file in the plugin folder), `mysql`
or `mongodb`. Drivers are downloaded by the server on first start.

## Placeholders

`%openduels_<placeholder>%`, where `<kit>` is a kit id such as `sword` or `netherite-potion`:

| Placeholder | Value |
|---|---|
| `wins`, `losses`, `kills`, `deaths`, `streak`, `best_streak`, `kdr`, `wlr`, `games` | Overall stats |
| `wins_<kit>`, `elo_<kit>`, `best_streak_<kit>`, ... | Stats in one kit |
| `top_<kit\|global\|custom>_<stat>_<rank>_name` / `_value` | Leaderboard entries |
| `queued`, `playing`, `queued_<kit>`, `queued_ranked_<kit>`, `playing_<kit>` | Queue and match counts |
| `state`, `in_match`, `in_queue`, `opponent`, `match_kit`, `match_arena` | The player's current state |
