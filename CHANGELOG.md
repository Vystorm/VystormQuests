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
