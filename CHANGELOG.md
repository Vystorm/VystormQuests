## 0.6.0 - 2026-12-27

- New languages: Dutch, Polish, Indonesian, Japanese, Korean, Turkish, Vietnamese and Greek. All texts are translated, 16 languages in total. Players get the language of their Minecraft client automatically or pick one with `/language`. Vystorm Core 0.92.0 has the same languages for its own menus and the language selection.
- Deliveries can be turned in from the quest journal while the server has no quest board.
- Permissions for playing and for admins have descriptions.

## 0.5.1 - 2026-12-26

- A wrong `time-zone` or `reset-time` in config.yml no longer stops the plugin from starting. It falls back to UTC or 04:00 and writes a warning with the wrong value to the console.
- A quest stage with an unreadable `from`/`until` time is no longer thrown out: only that time window is ignored (the stage is open all day), with a warning naming the value.
- `/quests` now has tab completion and help, and shows only the subcommands a player may use (`open`, `status`, and for admins `reload` and `admin`). Command descriptions come in all eight languages.
- Right-clicking blocks is cheaper: only signs are checked for quest boards.

## 0.5.0 - 2026-12-20

- Quest journal: the hub tab is now called "Quests" (it was cut to "Quest jo…" on screen menus), in all seven languages.
- Each quest row shows its kind and status in one line, for example "Daily · Active", instead of two separate cells; the kind is no longer cut to "Repe…" next to a long quest name. The kind words are shorter in several languages (English "Once" and "Repeat").
- A paused quest whose definition is missing says "Paused – missing" in the list instead of a long sentence that did not fit.

## 0.4.0 - 2026-12-17

- Requires Vystorm Core 0.88.0 or newer. Inside: the code is split into smaller parts by feature, the way Vystorm Core is. Apart from the points above, commands, permissions, configs and saved data stay the same.
- Everything is on by default again (with Vystorm Core 0.85.0 or newer): a new install starts with all features on, exactly as shipped, and there is no "click to set it up" line any more. Switch off what you do not want in `/vadmin features VystormQuests` or in the setup wizard (`/vadmin setup VystormQuests`), which is now optional. Noisy chat messages are off by default. A server that installed this plugin with Core 0.84.0 and never changed it gets its features switched on once when Core 0.85.0 starts; anything you chose yourself stays as it is.
- Quests at work places: bring wheat to the mill, help at the mill, bakery or mine of a WorldForge town. Four built-in daily quests appear as soon as such a building stands, and the objective types `vystormquests:work-deliver` and `vystormquests:work-help` are free for your own quests. Right-click the input chest with the goods, or stand at the work place. Switch `work-places` (default on, Core 0.88.2 or newer).
- New ranking `vystormquests:completed` (finished quests, offline players included, counted from this version on) for Vystorm Boards and placeholders. Switch `rankings` (default on).
- With Vystorm Core 0.88.2 `mine` objectives no longer count ores and stone a player placed himself, and trees felled by CustomTrees and fields harvested with Vystorm Farms count once per block.

## 0.3.0 - 2026-12-16

- Runs on Folia: the journal reminders and the quest board signs are handled on the thread of each player or sign, so the plugin can be used on Folia servers as well as on Paper, Purpur and Spigot.
- Requires Vystorm Core 0.88.0 or newer.
- The journal says when finished work comes back: "Again in 1 h 0 min" for a repeatable quest on cooldown instead of "On cooldown", and "Done · new in …" for a finished daily or weekly quest until the next reset. Seven languages.

## 0.2.0 - 2026-12-09

- New installs start with all gameplay features off. They switch on when you run the setup wizard: Vystorm Core shows admins a "Click to set it up" line when they join, or type `/vadmin setup VystormQuests` (from the console `/vadmin setup VystormQuests all`). Existing servers keep their current settings.
- New switch `quests.enabled` (Quests and contracts): off offers no quest and leaves `[quests]` signs as plain signs; the journal stays open. Configs from 0.1.0 without the key keep quests on. `/quests status` says when quests are switched off.
- Requires Vystorm Core 0.84.0 or newer.

## 0.1.0 - 2026-12-06 (first release, experimental)

- With Vystorm Core 0.82 (capability `hud-dock`) the tracked quest and up to two other accepted quests can be pinned as a tile on the right of the HUD (pin or X at the top right of the journal tab). Each quest shows title, current stage and the first open objective with a progress bar; the tile takes one to three slots by quest count and redraws only when a quest changes. Older Cores keep today's action bar line.

- Added a quest journal in the Core menu hub, tracked objectives, village boards and item deliveries.
- Added nine starter quests, personal or shared rotations, daily rerolls, repeatable contracts and quest chains.
- Added configurable party progress, an in-game configuration editor and seven languages.
- Added staged quests, journal choices, timed objectives and isolated YAML files. Players keep their journal entries when a definition disappears.
- Requires Vystorm Core 0.80.0 or newer.
