# OpenDuels

1v1 duels for survival servers on Paper 26.3. Players play survival as normal and challenge
each other with `/duel <player>`. They fight in an arena with a preset kit (from PeakPVP
Practice), one of their custom kits, or copies of their own inventories, then go back to
where they were with everything they had. Unranked and ranked queues, spectating, and stats
stored in H2, MySQL or MongoDB work too.

This is the `dev/survival-server` branch. There is no lobby and no lobby hotbar.

**Requires** [BukkitOfUtils](https://modrinth.com/plugin/6owv5fWs) 1.19.4+.
**Optional** PlaceholderAPI.

## Survival state

Before a duel, a spectating session or the kit editor, OpenDuels saves the player's
inventory, armour, location, game mode, health, food, experience and effects to
`stashes/<uuid>.yml`, and puts all of it back afterwards. The file is written before the
player is touched and deleted only once everything is back, so a crash mid-duel loses
nothing: the player gets it back the next time they join. Quitting mid-duel forfeits and
restores on the spot.

Kit items, palette items and copied inventories never reach survival. While dueling,
spectating or editing:

- only the commands in `survival.allowed-commands` work (`openduels.admin.bypass-commands` skips this)
- containers, item frames and armour stands are off limits
- players outside a match cannot pick up items, open containers or use blocks inside an arena region (`openduels.admin.build` skips this)

Build arenas in their own world.

## Duel kits

`/duel <player>` opens a menu with, in order:

- **NethPot**, **SMP** and **Cart** (also accepted as `neth_pot`, `smp`, `kart`)
- every other preset kit
- **Custom Kits**: one of the challenger's custom kits
- **Current Inventory (Same)** (`current_inv_same`): both players get a copy of the challenger's inventory
- **Current Inventory (Different)** (`current_inv_different`): each player gets a copy of their own inventory

Current-inventory duels use copies: nothing can be dropped, placed or broken, and both
players get their real inventories back afterwards, so no one gains or loses items. They
use `flat` arenas by default (`map-type` in `modes.yml`) and are never ranked or queued.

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

The two current-inventory modes use `flat` arenas unless `modes.yml` says otherwise.

Run `/od arena save <name>` again after changing the arena's blocks. Copy an arena
with `/od arena clone <name> <new name> <dx> <dz>` to run more matches at once.

## Commands

| Command | Description |
|---|---|
| `/duel <player> (kit\|custom)` | Challenge a player; without a kit, pick one from a menu |
| `/accept (player)`, `/deny (player)` | Answer a duel request |
| `/queue (kit)`, `/ranked (kit)` | Join a queue, or open the queue menu |
| `/leave` | Leave your queue, editor, spectating session or match (forfeits) |
| `/spectate <player>` | Watch a match |
| `/stats (player)` | Stats menu |
| `/leaderboard (kit) (stat)` | Leaderboard menu |
| `/kiteditor (<kit>\|save\|reset\|cancel)` | Rearrange preset kits |
| `/customkit (create (name)\|edit <slot>\|rules <slot>\|rename <slot> <name>\|delete <slot>\|palette\|save\|cancel)` | Custom kits |
| `/openduels` (`/od`) | Admin: `reload`, `arena ...`, `kit set\|reset\|give <kit>` (give adds to your inventory), `resetstats <player>`, `endmatch <player>` |

Permissions: `openduels.player` (all player features, default true), `openduels.admin` (op),
`openduels.admin.build` (use arena regions outside a match), `openduels.admin.bypass-commands`
(any command while dueling, spectating or editing).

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
