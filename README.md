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
with `/duels admin kit set <kit>` (your inventory becomes the kit). `/duels admin kits
disable <kit>` hides a kit from every menu and command until `/duels admin kits enable <kit>`;
`custom` as the kit turns custom kits off or on.

Players can rearrange any preset kit with the kit editor, and build custom kits of their
own: amounts, enchantments, potion durations, an icon, a name and match settings. The custom
kit editor shows the whole kit (armour, off hand, inventory and hotbar) in one menu. Click
an empty slot to pick an item from the browser, right click an item to enchant or change
it, and shift click it or drop it on the trash can to delete it. Everyone gets three slots (`custom-kits.max-per-player`); the permission
`openduels.customkit.slots.<n>` raises that to `n`, up to `custom-kits.slots` (6). Kits can be
shared with a five-minute code (`/customkit share <slot>`, `/customkit import <code>`).

## Setting up arenas

Each arena is a region whose blocks are saved as a template. Matches never run in the arena
you built: OpenDuels pastes copies of it at runtime into a void world of its own
(`arenas.instance-world`, default `openduels_arenas`, wiped on every start), so one arena can
host several matches at once and editing it never disturbs a running match. Each enabled arena
keeps `arenas.spare-instances` (1) copies ready, up to `arenas.max-instances` (64) in total.
Copies are restored after each match and replaced when the arena is saved again. Copies hold
blocks only, not chest contents or entities such as armour stands.

`/duels admin arena create <name>` creates the arena and opens the in-game editor (below) where
you stand. Leaving the editor before saving discards the new arena. From the console, or by
command, the steps are:

1. `/duels admin arena create <name>`
2. Stand at two opposite corners: `/duels admin arena set <name> pos1` and `/duels admin arena set <name> pos2`
3. Stand at each spawn: `/duels admin arena set <name> spawn1` and `/duels admin arena set <name> spawn2`
4. Optional: `/duels admin arena set <name> spectator`, `/duels admin arena voidy <name> (y)`, `/duels admin arena buildlimit <name> (y)`
5. Choose which kits it hosts: `/duels admin arena types <name> add flat` (a map type below, a
   kit id such as `netherite-potion`, or `custom`; `remove` and `list` work the same way)
6. `/duels admin arena save <name>` to snapshot the blocks and enable it

| Map type | Kits | Extra setup |
|---|---|---|
| `flat` | Sword, Mace, Spear Elytra, Spear Mace, Diamond Pot, Boxing, Netherite SMP, NethPot | none |
| `terrain` | UHC, Axe | none |
| `vanilla` | Vanilla, Cart | none |
| `sumo` | Sumo | none (water or falling loses) |
| `spleef` | Spleef | none (snow blocks are breakable) |
| `bridge` | Bridge | `/duels admin arena region <name> goal1 pos1` / `pos2`, same for `goal2` (goal1 is defended by the spawn1 player) |
| `bedfight` | Bed Fight | stand on each bed: `/duels admin arena point <name> bed1`, `bed2` |
| `bedrush` | Bed Rush | `/duels admin arena point <name> checkpoint1` to `checkpoint5`, from spawn1's end |
| `custom` | Custom kits (flat arenas work too) | none |

The two current-inventory modes use `flat` arenas unless `modes.yml` says otherwise.

Or do all of this in game with `/duels admin edit <name>`: a selection wand, a point setter,
particle outlines and a menu for regions, points, types, heights and saving. `/duels admin wand`
gives the selection wand on its own.

Run `/duels admin arena save <name>` again after changing the arena's blocks; the match copies
are rebuilt from it. `/duels admin arena clone <name> <new name> <dx> <dz>` copies an arena to
a new one you can then change.

## Commands

| Command | Description |
|---|---|
| `/duel <player> (<kit> (rounds)\|<rounds>)` | Challenge a player; without a kit, pick one from a menu. A setup menu then sets the rounds (best of 1-15) and match settings before sending |
| `/accept (player)`, `/deny (player)` | Answer a duel request; `/accept` (or [ACCEPT] in chat) opens a menu to view the match settings, then confirm or deny. Challenging someone back to the kit they challenged you to accepts it, or opens that menu when the settings differ |
| `/queue (kit)`, `/ranked (kit)` | Join a queue, or open the queue menu |
| `/leave` | Leave your queue, editor, spectating session or match (forfeits) |
| `/spectate <player>` | Watch a match |
| `/stats (player)` | Stats menu |
| `/leaderboard (kit) (stat)` | Leaderboard menu |
| `/kiteditor (<kit>\|save\|reset\|cancel)` | Rearrange preset kits |
| `/customkit (create (name)\|edit <slot>\|rules <slot>\|rename <slot> <name>\|delete <slot>\|share <slot>\|import <code>\|save\|cancel)` | Custom kits |
| `/duels` (`/openduels`, `/od`) | Help |
| `/duels admin <subcommand>` | `reload`, `arena ...`, `kit set\|reset\|give <kit>` (give adds to your inventory), `resetstats <player>`, `endmatch <player>`, `edit <arena>`, `wand` |

Permissions: `openduels.player` (all player features, default true), `openduels.admin` (op,
includes everything below), `openduels.commands.admin.<subcommand>` for each admin subcommand
(`openduels.commands.admin.*` for all),
`openduels.admin.build` (use arena regions outside a match), `openduels.admin.bypass-commands`
(any command while dueling, spectating or editing).

## Integrations

Optional; each one is used only when the plugin is installed.

- **mcMMO**: fighters gain no XP and cannot use abilities, sub-skills, Rupture, party
  teleports or death penalties. Running super abilities end when the match starts.
- **FlyingAllowed**: cannot turn flight on for fighters, and fighters cannot start flying.
- **TAB**: duel spectators and fighters waiting to respawn do not show as spectators
  (greyed out, at the bottom) in other players' tab lists. TAB's own global spectator fix
  is not needed for this.
- **OpenDonut**: switches its own god mode, staff fly, combat tag, `/togglepvp` and double
  jump off for players in a duel, so OpenDuels needs no hook for it.
- **PlaceholderAPI**: see Placeholders below.

Fighters always play at normal walk and fly speed; their own speeds come back afterwards.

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
