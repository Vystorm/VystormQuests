# Vystorm Quests

Give players village contracts, rotating work and multi-step quest lines. The journal lives in the Vystorm Core menu hub and opens as a chest for players using the chest interface.

## Installation

Install **Vystorm Core 0.88.0 or newer** and **VystormQuests** in the server’s plugins directory and restart. The compatibility target is Paper 1.20.6 through 26.x, with the shared Bukkit API used for sign interactions. Use the Java version required by your server. Vault and an economy provider are optional for money rewards.

## Playing

Open **Quest journal** in the Core hub or run `/quests`. Select a quest to see its objectives and accept it. The journal tracks your first accepted quest automatically. You can switch tracking to another quest, stop tracking, or abandon an active quest after confirming. Completing all objectives awards the configured reward. The nine starter contracts include village deliveries, reopening a workshop, daily fishing and farming, and a weekly patrol.

An administrator can create a **quest board** by writing `[quests]` on the first line of the front of a sign. Right-click the sign, select an accepted collection or delivery quest, then choose **Turn in** beside the objective. Partial deliveries count. Each delivery uses only the required number of matching items from the player’s storage slots. Material-based deliveries also accept named or enchanted items of that material.

While the server has no quest board at all, **Turn in** appears in the journal itself, so the starter delivery never gets stuck on a fresh server. As soon as one board exists, deliveries are handed in at a board again. Known boards are listed in `plugins/VystormQuests/boards.yml`; boards made with older versions are added when their chunk loads or a player right-clicks them.

## Rotations and progress

The default journal holds five active quests. Two daily slots and one weekly slot reset at 04:00 UTC. Weekly rotations start on Monday. One daily reroll changes the offers while preserving accepted quests and the slot limit. Unfinished quests carry over. A completed chain prerequisite stays unlocked after abandoning its successor. Finished work that comes back says when: a repeatable quest on cooldown shows "Again in 42 min", a finished daily or weekly quest "Done · new in 18 h 0 min" (until the next reset).

Use `config.yml` to change the limits, reset time, IANA time zone, personal or server-wide rotation, daily reroll, tracked action bar and nearby party sharing. With sharing enabled, an observed action also advances matching accepted objectives of online party members within 32 blocks. Board deliveries use the inventory of the player handing in the items.

## Editing quests

Select **Edit quests** in the journal or open `/quests admin` for Core’s config editor, or edit `plugins/VystormQuests/quests.yml` and run `/quests reload`. Fresh installs put the nine starters in individual files. Existing catalogs keep their definitions in place. Each file under `quests/<quest-id>.yml` can also define one quest directly. Invalid definitions are logged by file or quest ID and healthy quests stay available. Keep quest IDs stable when editing. The following entry goes under `quests` in the YAML file.

```yaml
  village_stores:
    title: Village stores
    kind: repeatable
    cooldown-seconds: 3600
    objectives:
      supply:
        type: deliver
        target: WHEAT
        amount: 16
    reward:
      experience: 20
      money: 5
      items:
        EMERALD: 1
      commands:
        - 'say {player} supplied the village'
```

| Objective | Target and unit |
| --- | --- |
| `break`, `mine`, `place` | Bukkit material, one block |
| `kill` | Entity type, or a SpawnDirector/Core mob selector such as `level:5` or `tier:ELITE` |
| `craft` | Result material, one successful crafting action per result click |
| `smelt` | Result material, items withdrawn by the player |
| `fish`, `breed`, `harvest` | Caught item material, offspring entity type, or mature crop/harvested block material |
| `collect`, `deliver` | Item material, counted and consumed at a board |
| `travel` | World name or `*`, distance in blocks excluding teleports |
| `visit` | Exact `world:x:y:z` block or Core region key entered |
| `talk`, `interact` | Right-clicked entity type, or block material for interact |
| `custom`, provider objective | Value signalled through the Core quest API |
| `vystormquests:work-deliver` | Work place and item, e.g. `mill/WHEAT`, `miller/WHEAT` or `snap:t1/p3/WHEAT`: right-click the input chest with the item (Core 0.88.2, WorldForge town) |
| `vystormquests:work-help` | Work place, e.g. `mill`, `miner` or `snap:t1/p3`; the amount is seconds spent at its station |

Use `*` for any target on observed objectives. Quest kinds are `once`, `daily`, `weekly` and `repeatable`. Add `prerequisite: village_stores` for a local chain or use a fully qualified external quest ID. For translatable titles, use `'@language-key'` and add the key to the language files. Reward commands run as console. Item rewards wait in the Core reward pouch until the player has room.

Core saves journals under `plugins/vystorm_core/quests/`. Include this directory, the Core quests reward pouch, player data and the Quests configuration in backups. Money owed persists while the economy is unavailable. An interrupted Vault transaction leaves a `money-in-flight` entry for reconciliation with the economy ledger before clearing it while the server is stopped. Core provides the `quests` placeholder namespace with `active` and `tracked` values.

## Permissions and console

| Permission or command | Purpose |
| --- | --- |
| `vystormquests.play` | Open the journal and use boards. Granted by default. |
| `vystormquests.admin` | Create boards, use the config editor, and reload. Defaults to operators. |
| `/quests status` | Print the number of registered quests. This is also the default console action. |
| `/quests reload` | Apply file changes from console or in game. |

## Building

Use JDK 25 and `./gradlew build --no-daemon -q -PvystormCoreJar=/path/to/Vystorm_Core.jar`. The build includes tests and `compat1206`. Set `-Ppaper1206Libraries=/path/to/libraries` to select the Paper 1.20.6 library tree. The distributable jar is in `build/libs`. Licensed under GPL-3.0.

## Stages and recovery

Save this example as `quests/river_route.yml` and reload. Stage order supplies the default next stage. Explicit `next: ''` ends a branch. All edges point forward. Keep stage IDs stable across edits and raise the definition version.

```yaml
title: River route
version: 2
stages:
  road:
    text: Reach the river
    marker: North ford
    objectives:
      walk: {type: travel, target: world, amount: 40}
    choices: [dock, quarry]
    reward: {experience: 4}
  dock:
    text: Fish at the dock
    next: ''
    hidden: true
    seconds: 600
    on-timeout: reset
    conditions: {level: 2, from: '19:00', until: '05:00'}
    objectives:
      catch: {type: fish, target: COD, amount: 2}
  quarry:
    text: Supply the quarry
    objectives:
      stone: {type: mine, target: STONE, amount: 10}
reward: {experience: 12}
```

A stage's `require` accepts `all`, `any` or a positive objective count. To branch on the completing objective, use `outcomes: {catch: dock}` with the stage's objective key. Conditions also accept `permission`, `region` and `previous-quest`. Time windows use the configured time zone. Expiration uses elapsed wall time, including time offline. Set `on-timeout: fail` to end the attempt. The journal shows a parked quest and retains its progress if its current stage or provider disappears. Restoring the ID resumes it.

Back up both the player YAML and its sibling `.redo` file. A redo file holds the newest committed state until checkpoint. A committed reward has one entitlement per run and stage. Built-in external operations left `in-flight` require checking the recipient or provider records after a crash. With the server stopped, edit the authoritative redo image if present, otherwise the player YAML. Remove a confirmed paid award row, or set it to `pending` after confirming it never ran. For Vault, return an unpaid in-flight amount to pending money before clearing the in-flight field.
