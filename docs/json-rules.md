# JSON rules

JSON rules are data pack files. No code runs from a data pack.

Put a file at `data/<namespace>/skyrule/rules/<name>.json` in any data pack, then run `/reload`. The rule id is the file id: `data/skyrule_test/skyrule/rules/storm_after_nether.json` is `skyrule_test:storm_after_nether`.

Every file is checked on load. Unknown fields, wrong types and impossible combinations are errors. A broken file is skipped; the rest still load. `/skyrule rules` lists the loaded rules and the errors.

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
| `biome_change` | none | A player enters another biome (checked every half second) |
| `command` | required `id` | `/skyrule trigger <id> [player]` |
| `tick` | required `every` | Every interval of game time |

Examples:

```json
{"type": "advancement", "id": "minecraft:story/enter_the_nether"}
{"type": "advancement"}
{"type": "command", "id": "blood_moon"}
{"type": "tick", "every": "10m"}
```

`"advancement"`, `"death"` and the other plain names work as trigger strings. `command` and `tick` need their options, so they need the object form.

`biome_change` fires only when the biome changes inside the same dimension. Changing dimension brings a new biome too, but that is reported as `dimension_change` alone.

Durations are game time and look like `30s`, `5m`, `2h`, `1d` or `20t` (ticks). Plain numbers in `every` are seconds.

### Which dimension a rule sees

Conditions and actions without an explicit `dimension` use the event's dimension:

- for player events it is the player's current dimension;
- for `tick` it is the single dimension in `conditions.dimension`, or the Overworld if there is none;
- for `command` with a player it is that player's dimension; without a player it is the single dimension in `conditions.dimension`, or the Overworld.

This matters for advancements: `minecraft:story/enter_the_nether` is earned in the Nether, so a rule that changes the Overworld must say `"dimension": "minecraft:overworld"` on the action (or use `player` scope). `conditions.dimension` checks where the player is, not where the weather changes.

A `tick` rule can name at most one dimension in `conditions.dimension`; actions can still target any dimension. It also has no player, so `biome`, `permission` and `tag` never match it; the loader lists a warning for such rules.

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
| `chance` | 0.0–1.0 | A random roll passes |
| `cooldown` | duration string | Enough game time passed since this rule last fired |

The three player-only conditions need a player event. They also fail when a `command` trigger runs without a player. `tick` has no player, so the loader warns that such a rule can never fire.

`weather` uses the dimension's current state: the winning Skyrule claim if there is one, otherwise the server's rain and thunder flags. A cooldown is kept in memory and starts counting when the rule fires; it resets on restart and on rule reload.

Example:

```json
"conditions": {
  "dimension": "minecraft:overworld",
  "biome": "#minecraft:is_forest",
  "weather": ["clear", "rain"],
  "time": "night",
  "chance": 0.25,
  "cooldown": "10m"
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

A player-scoped action needs a player event. On `command` it needs `/skyrule trigger <id> <player>`. The rule's previous claim for the same target is replaced when it fires again.

### `default`

```json
{"type": "default", "dimension": "minecraft:overworld", "weather": "clear"}
```

Only allowed under `"trigger": "load"`. Both fields are required. The default is a claim with the lowest possible priority, so any `weather` action beats it. Without a default, the vanilla weather cycle keeps running. If several defaults target the same dimension, the last one loaded wins; scripts load after JSON rules.

### `cancel`

```json
{"type": "cancel", "scope": "dimension", "dimension": "minecraft:overworld"}
```

- `scope: "dimension"` removes every non-default claim in the dimension (or in the event dimension if `dimension` is omitted): other rules' claims, command claims and script claims. Defaults stay.
- `scope: "player"` removes every personal claim from the event player. It cannot take `dimension`.

### `message`

```json
{"type": "message", "text": "The sky answers."}
```

Sends plain text to the event player, or to every player in the event dimension when there is no player. No commands and no formatting codes are interpreted.

## Full example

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
