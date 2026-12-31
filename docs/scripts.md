# Scripts

Scripts are `.js` files in `config/skyrule/scripts/`. The folder and a commented `example.js` are created on first start.

Run `/reload` or `/skyrule reload` after editing. Scripts load in file name order. Top-level code runs when the file loads. Each file has its own global scope, so helper functions in one file do not clash with another. `/skyrule validate` checks every script without registering handlers or changing the weather.

Scripts run on the server only, on the server thread. Editor declarations for the global API are in [skyrule-api.d.ts](skyrule-api.d.ts).

## Weather API

Weather values are `"clear"`, `"rain"` or `"thunder"`. Dimension ids are strings like `"minecraft:overworld"` or `"overworld"`.

```js
Weather.default("minecraft:overworld", "clear");

PlayerEvents.advancement("minecraft:story/enter_the_nether", event => {
    Weather.set("minecraft:overworld", "thunder", { duration: "5m", priority: 10 });
});
```

### `Weather.set(dimension, weather, options?)`

Adds a dimension claim. `options` is optional:

- `duration`: seconds as a number, or a string like `"30s"`, `"5m"`, `"2h"`. Omit it or use `"forever"` to keep the claim until it is replaced or cleared.
- `priority`: whole number from −1,000,000 to 1,000,000. Default `0`.
- `id`: optional stable name, up to 128 characters. `Weather.cancelById(id)` removes the claim, and setting the same `id` again for the same target replaces it.
- `transition`: optional fade time for the rain and thunder levels, as seconds or a string like `"30s"`, or `"instant"`. Omitted uses the default speed (about 5 seconds).

The claim belongs to the handler that called it. When that handler calls `set` again for the same dimension, its previous claim is replaced.

### `Weather.setForPlayer(player, weather, options?)`

Adds a personal, visual-only claim. `player` is `event.player` or an online player's name. The player sees and hears the chosen weather; the server weather, crops, mobs and lightning stay tied to the dimension weather. If personal weather is disabled in the server config, the call throws an error.

```js
PlayerEvents.death(event => {
    Weather.setForPlayer(event.player, "rain", { duration: "2m" });
});
```

### `Weather.default(dimension, weather)`

Registers a default weather for the dimension. Call it at the top level. Defaults are rebuilt on every reload; without one, the vanilla cycle runs. If several defaults target the same dimension, the last one loaded wins.

### `Weather.cancelAll(dimension)`

Removes every non-default claim and sequence in the dimension, including claims from other scripts, JSON rules and commands. Defaults stay.

### `Weather.cancelPlayer(player)`

Removes every personal claim and personal sequence from the player.

### Reading the current weather

```js
Weather.get(dimension);           // "clear", "rain" or "thunder"
Weather.getForPlayer(player);     // what that player sees, including personal weather
Weather.isRaining(dimension);     // true for rain and thunder
Weather.isThundering(dimension);
Weather.getRemaining(dimension);  // seconds left on the winning claim: 0 for vanilla, -1 for forever
Weather.getClaims(dimension);     // active dimension claims, highest priority first
```

Each item returned by `getClaims` has `source`, `weather`, `priority`, `remaining` (seconds, or −1 for forever), `id` (or `null`) and `declarative` (true for defaults).

### `Weather.cancelBySource(source)` and `Weather.cancelById(id)`

`cancelBySource(source)` removes non-default claims and sequences created by that rule or script source, for example `"script:storm.js#1"` for a handler or `"skyrule_examples:command_sequence"` for a JSON rule. `cancelById(id)` removes every claim with the given `options.id`. Both return the number of removed claims and sequences. When called at the top level while a reload is running, the cancellation is queued and the return value is `0`.

### `Weather.lightning(player, options?)` and `Weather.lightningAt(dimension, x, y, z, options?)`

Strikes lightning at an online player, or at fixed coordinates in a dimension. `options` is optional:

- `damage`: `true` by default. Set `false` for a visual-only bolt with no damage, fire or mob transformations.

```js
PlayerEvents.death(event => {
    Weather.lightning(event.player, { damage: false });
});

WeatherEvents.command("thunder_strike", event => {
    Weather.lightningAt("minecraft:overworld", 0, 80, 0);
});
```

Coordinates must be finite numbers between -30,000,000 and 30,000,000.

## Player events

```js
PlayerEvents.advancement([advancementId], handler)
PlayerEvents.death(handler)
PlayerEvents.respawn(handler)
PlayerEvents.join(handler)
PlayerEvents.sleep(handler)
PlayerEvents.dimensionChange(handler)
PlayerEvents.biomeChange(handler)
PlayerEvents.blockBreak([blockId], handler)
PlayerEvents.itemUse([itemId], handler)
```

`advancement`, `blockBreak` and `itemUse` accept either a handler for every event or a filter id and a handler. The other methods take only a handler.

## Mob events

```js
MobEvents.bossSpawn([entityTypeId], handler)
MobEvents.bossDeath([entityTypeId], handler)
MobEvents.playerKill([victimName], handler)
MobEvents.mobKill([entityTypeId], handler)
```

Each method accepts either a handler for every event or a filter and a handler. Built-in bosses are `minecraft:wither`, `minecraft:ender_dragon`, `minecraft:elder_guardian` and `minecraft:warden`. `bossSpawn` and `bossDeath` fire for those boss types. `playerKill` fires when a player kills another player, and its filter is the victim's player name. `mobKill` fires when a player kills a non-player living entity and its filter is the victim's entity type id.

## World events

```js
WorldEvents.sunrise(handler)
WorldEvents.sunset(handler)
WorldEvents.fullMoon(handler)
WorldEvents.serverStart(handler)
```

- `sunrise`, `sunset` and `fullMoon` follow the Overworld clock. A full moon day is a day number divisible by 8.
- `serverStart` runs once after the server loads rules and scripts. It is not fired again by `/reload`.
- These events have no player.

## Event object

Every handler receives one object:

| Field | Meaning |
| --- | --- |
| `type` | Trigger name, for example `"death"`, `"block_break"`, `"mob_kill"`, `"weather_start"` or `"sunrise"` |
| `dimension` | Dimension id the event belongs to |
| `player` | The player object: the player who acted, or the killer for `bossDeath`, `playerKill` and `mobKill`. `null` when there is no player |
| `id` | Filter id: advancement, block, item, entity type, victim player name, weather (`rain` or `thunder`) or command id. The target dimension or biome id for dimension and biome changes. Empty when the event has no id |
| `from`, `to` | Old and new dimension or biome id for dimension and biome changes. Empty otherwise |
| `source` | Damage type id for deaths, `bossDeath`, `playerKill` and `mobKill`. Empty otherwise |

`WeatherEvents.weatherStart([weather], handler)` and `WeatherEvents.weatherEnd([weather], handler)` take an optional `"rain"` or `"thunder"` filter. They watch the effective weather like the JSON triggers: on 1.20.1 and 1.21.1 only dimensions with sky light, on 26.1.2 the single server-wide weather state in the Overworld. `weather_end` fires when weather becomes clear, or with the old weather when it changes from rain to thunder or back; `weather_start` fires when rain or thunder begins, including the new weather after that change.

`player` has these fields:

| Field | Meaning |
| --- | --- |
| `name` | Player name |
| `uuid` | UUID as a string |
| `dimension` | Current dimension id |
| `biome` | Current biome id |
| `x`, `y`, `z` | Position |
| `tags` | Array of scoreboard tags |

Example: a personal rain cloud after a fall:

```js
PlayerEvents.death(event => {
    if (event.source !== "fall") return;
    Weather.setForPlayer(event.player, "rain", { duration: "2m", priority: 10 });
});
```

## Interval and command events

```js
WeatherEvents.interval("10m", event => {
    const roll = Math.random();
    const weather = roll < 0.5 ? "clear" : roll < 0.85 ? "rain" : "thunder";
    Weather.set("minecraft:overworld", weather, { duration: "5m", priority: 5 });
});

WeatherEvents.command("storm", event => {
    const dimension = event.player ? event.player.dimension : "minecraft:overworld";
    Weather.set(dimension, "thunder", { duration: "3m", priority: 50 });
});
```

- `interval` fires every time the server's game time is divisible by the duration. `event.player` is `null`. An interval is not saved as a timer; it follows game time.
- `command` fires from `/skyrule trigger <id> [player]`. Without a player, `event.player` is `null`.

## Server commands

```js
Server.command(command)
Server.commandAs(player, command)
```

`Server.command` runs a command from the server source at permission level 2 in the event dimension. `Server.commandAs` runs as the given player from that player's position and permissions. Both ignore the command result and accept an optional leading `/`. Calling them at the top level queues the command like other load-time actions and discards it if a strict reload fails.

Commands are off by default: set `allowRuleCommands = true` in the server config. While the option is off, `Server.command` and `Server.commandAs` throw an error. JSON rules with a `command` action are skipped and get a load warning while the option is off.

```js
PlayerEvents.join(event => {
    Server.commandAs(event.player, "title @s actionbar \"The sky watches.\"");
});

WeatherEvents.command("announce_storm", event => {
    Server.command("say A storm is coming.");
});
```

## Limits and errors

Skyrule runs scripts in Rhino's interpreted mode with no access to Java classes, `Packages`, `java`, file loading or process control. `console.log`, `console.info`, `console.warn` and `console.error` write to the server log with the file name.

The server config sets the script limits. On NeoForge the file is `config/skyrule-server.toml` (`scripts.handlerInstructionLimit`, `scripts.loadInstructionLimit`, `scripts.maxCallDepth`). Fabric uses `config/skyrule-server.json` with the same fields as `scriptHandlerInstructionLimit`, `scriptLoadInstructionLimit` and `scriptMaxCallDepth`. Forge 1.20.1 keeps its TOML at `world/serverconfig/skyrule-server.toml`.

- handler instruction limit: instructions one handler call may run (default 5,000,000);
- load instruction limit: instructions one file may run while loading (default 20,000,000);
- maximum call depth: maximum nested calls (default 256).

A file that throws or runs out of instructions while loading is skipped as a whole and reported in `/skyrule rules`. A handler that throws is logged; after five errors the handler is disabled until the next reload. A handler that hits the instruction limit stops without taking the server down.

Top-level calls to `Weather.set`, `Weather.setForPlayer`, `Weather.cancelAll`, `Weather.cancelPlayer`, `Weather.cancelBySource` or `Weather.cancelById` are collected while the scripts load and applied once all scripts have loaded. They are not rolled back if the rest of the same file fails. With `strictReload = true` in the server config, a reload with any rule or script error keeps the previous handlers, rules and defaults and discards these queued calls. Use `Weather.default` for load-time setup.

`/reload` replaces every handler. Claims and sequences that handlers already created stay in the world until they expire or are cleared with `/skyrule clear`, `/skyrule clearplayer`, `Weather.cancelAll`, `Weather.cancelPlayer`, `Weather.cancelBySource` or `Weather.cancelById`.

Every JSON trigger has a script event. Handler declarations and their event fields match [the JSON rules guide](json-rules.md): advancement, death, respawn, join, sleep, dimension and biome changes, blocks, items, mobs and bosses, sunrise, sunset, full moon, weather start and end, server start, intervals and commands.
