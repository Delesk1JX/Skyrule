# JSON rules

JSON rules are data pack files. No code runs from a data pack.

Put a file at `data/<namespace>/skyrule/rules/<name>.json` in any data pack, then run `/reload`. The rule id is the file id: `data/skyrule_test/skyrule/rules/storm_after_nether.json` is `skyrule_test:storm_after_nether`.

Every file is checked on load. Unknown fields, wrong types and impossible combinations are errors. A broken file is skipped; the rest still load. `/skyrule rules` lists the loaded rules and the errors, and `/skyrule validate` checks the current files without applying them. With `strictReload = true` in the server config, a reload with any error keeps the previous rules and defaults.

## Shape

```json
{
  "trigger": {"type": "advancement", "id": "minecraft:story/enter_the_nether"},
  "conditions": {"chance": 0.5},
  "actions": [
    {"type": "message", "text": "The sky answers."},
    {"type": "weather", "dimension": "minecraft:overworld", "weather": "thunder", "duration": "5m", "priority": 10}
  ]
}
```

- `trigger` is required. It is either a name or an object with `type` and trigger options.
- `conditions` is optional. Without it the rule always passes.
- Use `action` for one action or `actions` for a non-empty list. Using both is an error.
- `$schema` is ignored, so a rule can point editors at [skyrule-rule.schema.json](skyrule-rule.schema.json).

## Triggers

| Trigger | Options | Fires when |
| --- | --- | --- |
| `load` | none | The rules load. Only `default` actions are allowed, and conditions cannot be used |
| `advancement` | optional `id` | A player earns an advancement. With `id`, only that advancement |
| `death` | none | A player dies |
| `respawn` | none | A player respawns |
| `join` | none | A player joins the server |
| `sleep` | none | A player starts sleeping in a bed |
| `dimension_change` | none | A player changes dimension |
| `biome_change` | none | A player enters another biome (checked every half second, only while biome_change rules exist) |
| `command` | required `id` | `/skyrule trigger <id> [player]` |
| `tick` | required `every` | Every interval of game time |
| `boss_spawn` | optional `id` | A boss entity is spawned fresh (not loaded with a chunk) |
| `boss_death` | optional `id` | A boss entity dies. The player is the killer when there is one |
| `player_kill` | optional victim player name `id` | A player kills another player. The player is the killer |
| `mob_kill` | optional victim entity type `id` | A player kills a non-player living entity. The player is the killer |
| `block_break` | optional block `id` | A player breaks a block. The player is the breaker |
| `item_use` | optional item `id` | A player uses an item in the main hand. The player is the user |
| `sunrise` | none | The Overworld day time passes into a new day |
| `sunset` | none | The Overworld day time passes 12000 |
| `full_moon` | none | Night falls (day time passes 13000) on a full moon day |
| `weather_start` | optional `id`: `rain` or `thunder` | A dimension's weather changes from clear to rain or thunder |
| `weather_end` | optional `id`: `rain` or `thunder` | A dimension's weather changes back to clear |
| `server_start` | none | The server has started and the rules are loaded. Not fired again by `/reload` |

Examples:

```json
{"type": "advancement", "id": "minecraft:story/enter_the_nether"}
{"type": "advancement"}
{"type": "command", "id": "blood_moon"}
{"type": "tick", "every": "10m"}
{"type": "boss_death", "id": "minecraft:wither"}
{"type": "weather_start", "id": "rain"}
```

`"advancement"`, `"death"` and the other plain names work as trigger strings. `command` and `tick` need their options, so they need the object form.

Built-in bosses are `minecraft:wither`, `minecraft:ender_dragon`, `minecraft:elder_guardian` and `minecraft:warden`.

`biome_change` fires only when the biome changes inside the same dimension. Changing dimension brings a new biome too, but that is reported as `dimension_change` alone.

`boss_death`, `player_kill` and `mob_kill` put the damage type id in the event `source` (the `source` field of a script event). For `player_kill` the event `id` is the victim's player name; for `mob_kill` and `boss_death` it is the victim's entity type id.

`sunrise`, `sunset` and `full_moon` follow the Overworld clock. A full moon day is a day number divisible by 8.

`weather_start` and `weather_end` watch the effective weather: the winning Skyrule claim or the vanilla state when no claim exists. On 1.20.1 and 1.21.1 they only watch dimensions with sky light (the Overworld and custom sky dimensions); nether and end weather is not tracked. On 26.1.2 they watch the single server-wide weather state in the Overworld. Changing from rain to thunder fires `weather_end` for `rain` and then `weather_start` for `thunder`. If weather keeps changing without a 20 second quiet gap for more than 6 events, weather events for that dimension are paused for 10 seconds and a warning is logged, so a rule cannot loop forever.

Durations are game time and look like `30s`, `5m`, `2h`, `1d` or `20t` (ticks). Plain numbers in `every` are seconds.

### Which dimension a rule sees

Conditions and actions without an explicit `dimension` use the event's dimension:

- for player events it is the player's current dimension;
- for `tick` it is the single dimension in `conditions.dimension`, or the Overworld if there is none;
- for `command` with a player it is that player's dimension; without a player it is the single dimension in `conditions.dimension`, or the Overworld;
- for `sunrise`, `sunset` and `full_moon` it is the Overworld;
- for `weather_start` and `weather_end` it is the dimension whose weather changed;
- for `server_start` it is the Overworld;
- for entity events it is the entity's current dimension.

This matters for advancements: `minecraft:story/enter_the_nether` is earned in the Nether, so a rule that changes the Overworld must say `"dimension": "minecraft:overworld"` on the action (or use `player` scope). `conditions.dimension` checks where the player is, not where the weather changes.

A `tick` rule can name at most one dimension in `conditions.dimension`; actions can still target any dimension. Triggers without a player (`tick`, `boss_spawn`, `sunrise`, `sunset`, `full_moon`, `weather_start`, `weather_end`, `server_start`) cannot use player-only conditions and reject player-scoped actions. The loader lists a warning for each player-only condition on such a trigger.

## Conditions

All fields in `conditions` are optional and combine with AND.

| Field | Value | Passes when |
| --- | --- | --- |
| `dimension` | id or list of ids | The event dimension is in the list |
| `biome` | biome id, or `#tag` | The player's biome matches. Player events only |
| `weather` | `clear`, `rain`, `thunder` or a list | The dimension has one of these weather states |
| `time` | `day`, `night` or `{"min": 0, "max": 23999}` | Day time is inside the range. `day` is 0–12000, `night` is 13000–23000 |
| `permission` | 0–4 | The player has at least this permission level. Player events only |
| `tag` | string | The player has this scoreboard tag. Player events only |
| `region` | `{"center": [x, y, z], "radius": 150}` | The player is inside the sphere. Player events only |
| `chance` | 0.0–1.0 | A random roll passes |
| `cooldown` | duration string | Enough game time passed since this rule last fired |
| `cooldown_scope` | `global`, `player` or `dimension` | Which fired state the cooldown remembers. Defaults to `global` |

`biome`, `permission`, `tag` and `region` need a player event. They also fail when a `command` trigger runs without a player. Triggers without a player reject player-scoped actions and warn about these conditions.

`weather` uses the dimension's current state: the winning Skyrule claim if there is one, otherwise the server's rain and thunder flags. A cooldown starts counting when the rule fires and is saved with the world, so it survives restarts and reloads for a rule with the same id. While the server is stopped the cooldown does not advance, because it uses game time. Removing a rule from the data pack clears its saved cooldowns on the next reload. `cooldown_scope: "player"` remembers one cooldown per player (or one shared state when the event has no player); `"dimension"` remembers one per event dimension. `cooldown_scope` needs `cooldown`.

Example:

```json
"conditions": {
  "dimension": "minecraft:overworld",
  "biome": "#minecraft:is_forest",
  "region": {"center": [100, 64, 200], "radius": 150},
  "weather": ["clear", "rain"],
  "time": "night",
  "chance": 0.25,
  "cooldown": "10m",
  "cooldown_scope": "player"
}
```

## Actions

### `weather`

```json
{"type": "weather", "weather": "thunder", "scope": "dimension", "dimension": "minecraft:overworld", "duration": "5m", "priority": 10}
```

| Field | Default | Notes |
| --- | --- | --- |
| `weather` | required | `clear`, `rain` or `thunder` |
| `scope` | `dimension` | `dimension` changes the real weather; `player` changes only what the event player sees |
| `dimension` | event dimension | Cannot be used with `scope: "player"` |
| `duration` | omitted | Omitted or `forever` keeps the claim until it is replaced or cleared. Otherwise a duration string |
| `priority` | `0` | −1,000,000 to 1,000,000 |
| `id` | none | Optional stable effect id. Scripts can cancel it with `Weather.cancelById(id)` and setting the same id again replaces the old claim |
| `transition` | omitted | How long the rain and thunder levels fade to this weather, for example `"30s"`. `"instant"` or `"1t"` changes immediately; omitted uses the default speed (about 5 seconds) |

A player-scoped action needs a player event. On `command` it needs `/skyrule trigger <id> <player>`. The rule's previous claim for the same target is replaced when it fires again. A default action from the same source does not replace a timed action and the other way around.

### `sequence`

Starts a chain of weather steps. Each step becomes the rule's claim for the same target and priority in turn; the sequence state is saved with the world, so it continues after a restart.

```json
{
  "type": "sequence",
  "priority": 20,
  "loop": false,
  "random": false,
  "steps": [
    {"weather": "rain", "duration": "30s"},
    {"weather": "thunder", "duration": "2m"},
    {"weather": "clear"}
  ]
}
```

| Field | Default | Notes |
| --- | --- | --- |
| `steps` | required | Non-empty list. A step has `weather` and optional `duration` |
| `scope` | `dimension` | `dimension` or `player`; a player-scoped sequence needs a player event |
| `dimension` | event dimension | Cannot be used with `scope: "player"` |
| `priority` | `0` | Used for every step |
| `loop` | `false` | Start over after the last step |
| `random` | `false` | Shuffle the step order each cycle |

A step without a duration (or with `forever`) stays until it is replaced or cleared; the sequence does not move past that step. Firing the rule again restarts the sequence and replaces its current step. `random` picks a shuffled order for the current cycle; `/skyrule forecast` marks orders of later cycles as approximate. A player-scoped sequence pauses while personal weather is disabled.

### `default`

```json
{"type": "default", "dimension": "minecraft:overworld", "weather": "clear"}
```

Only allowed under `"trigger": "load"`. Both fields are required. The default is a claim with the lowest possible priority, so any `weather` action beats it. Without a default, the vanilla weather cycle keeps running. If several defaults target the same dimension, the last one loaded wins; scripts load after JSON rules.

### `cancel`

```json
{"type": "cancel", "scope": "dimension", "dimension": "minecraft:overworld"}
```

- `scope: "dimension"` removes every non-default claim and sequence in the dimension (or in the event dimension if `dimension` is omitted): other rules' claims, command claims and script claims. Defaults stay.
- `scope: "player"` removes every personal claim and personal sequence from the event player. It cannot take `dimension`.

### `message`

```json
{"type": "message", "text": "The sky answers."}
```

Sends plain text to the event player, or to every player in the event dimension when there is no player. No commands and no formatting codes are interpreted.

### `command`

```json
{"type": "command", "command": "say The storm has come.", "as_player": false}
```

Runs a server command and ignores its result. Commands are off by default: set `allowRuleCommands = true` in the server config. While the option is off, command actions are skipped and the loader adds a warning to the rule. A leading `/` is optional.

| Field | Default | Notes |
| --- | --- | --- |
| `command` | required | Command text without or with a leading `/`, up to 16000 characters |
| `as_player` | `false` | `false` runs from the server source at permission level 2 in the event dimension, so operator commands work even when the rule was triggered by a non-operator. `true` runs from the event player's own command source; it needs a player and is skipped when there is none |

Do not use `as_player: true` with a trigger that has no player (`tick`, `boss_spawn`, `sunrise`, `sunset`, `full_moon`, `weather_start`, `weather_end`, `server_start`). The loader warns about such rules. On a `command` rule, `as_player: true` only works when `/skyrule trigger <id> <player>` is run with a player.

### `lightning`

```json
{"type": "lightning", "x": 100.5, "y": 64, "z": -20.5, "damage": false}
```

Strikes lightning in the event dimension.

| Field | Default | Notes |
| --- | --- | --- |
| `x`, `y`, `z` | event player position | All three or none. Coordinates must be finite numbers between -30,000,000 and 30,000,000 |
| `damage` | `true` | `false` makes the bolt visual only: no damage, fire or mob transformations |

Without coordinates the bolt hits the event player. If a trigger has no player and the action has no coordinates, the loader warns about it and the action does nothing when the rule fires. On a `command` rule without coordinates, a player has to be passed to `/skyrule trigger` for the bolt to have a target.

## Full examples

Default clear skies in the Overworld, then a thunderstorm for five minutes when someone enters the Nether:

```json
{
  "trigger": "load",
  "action": {"type": "default", "dimension": "minecraft:overworld", "weather": "clear"}
}
```

```json
{
  "trigger": {"type": "advancement", "id": "minecraft:story/enter_the_nether"},
  "action": {
    "type": "weather",
    "dimension": "minecraft:overworld",
    "weather": "thunder",
    "duration": "5m",
    "priority": 10
  }
}
```

More rules, including sequences and the newer triggers, are in [examples/example-datapack](examples/example-datapack).
