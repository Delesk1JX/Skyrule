# Skyrule

## Summaries

> Set weather rules, trigger storms on events, script the sky in JSON or JavaScript.

## Description

Skyrule gives modpacks and servers control over the weather. Keep a dimension clear, bring in a thunderstorm for five minutes, or make rain start when someone dies, earns an advancement, or walks through a portal.

## What it does

- **Default weather.** Set the sky a dimension starts with. Without a default, the vanilla weather cycle runs as before.
- **Timed weather.** Change the weather for a set time. When the timer ends, the previous weather or the vanilla cycle takes over. A rule can set its own fade time for rain and thunder.
- **Weather sequences.** Run a chain of weather steps such as rain, then thunder, then clear. Sequences can loop or shuffle, survive restarts, and are shown in the forecast.
- **Actions.** Change the weather, start a sequence, cancel weather, send a message, strike lightning (with a visual-only option), and run server commands. Rule commands are off by default and can be enabled in the server config.
- **Events and conditions.** Trigger rules on advancements, deaths, respawns, joins, sleep, dimension changes, biome changes, boss spawns and deaths, player and mob kills, block breaking, item use, sunrise, sunset, full moon, weather changes, server start, intervals, or a command. Every trigger works in both JSON rules and scripts. Narrow them with dimension, biome, time, weather, permissions, scoreboard tags, a spherical region, chance, and cooldown (global, per player, or per dimension). Cooldowns survive restarts.
- **Priorities.** Several rules can ask for different weather at once. The highest priority wins; when it expires, the next one takes over.
- **Personal weather.** A player rule changes only what that player sees and hears. The server weather stays the same.
- **Forecast and diagnostics.** `/skyrule forecast` shows planned weather changes, `/skyrule explain` shows why a player or dimension has its current weather, and `/skyrule validate` checks rules and scripts without applying them.
- **Commands in English or Russian.** Server-side command messages switch between `en_us` and `ru_ru` in the config; strict reload keeps the old rules when a reload has errors; cooldowns and running sequences survive restarts.
- **No blocks, items, or GUI.** Rules live in datapacks and config files; operators get commands. The mod works on a server without installing it on clients.

## Rules

JSON rules go in a datapack at `data/<namespace>/skyrule/rules/<name>.json`. The full reference is in the [JSON rules guide](https://github.com/Delesk1JX/Skyrule/blob/main/docs/json-rules.md).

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

Scripts go in `config/skyrule/scripts/` and use JavaScript with a small weather API:

```js
PlayerEvents.advancement("minecraft:story/enter_the_nether", event => {
    Weather.set("minecraft:overworld", "thunder", { duration: "5m", priority: 10 });
});
```

The [scripts guide](https://github.com/Delesk1JX/Skyrule/blob/main/docs/scripts.md) covers the API, limits, and examples.

## Commands

`/skyrule` requires operator permissions by default.

| Command | What it does |
| --- | --- |
| `/skyrule status [dimension]` | Current weather and active rules with priority and time left |
| `/skyrule weather <clear\|rain\|thunder> <duration> [dimension] [priority]` | Set weather |
| `/skyrule player <player> <clear\|rain\|thunder> <duration> [priority]` | Set personal, visual-only weather |
| `/skyrule clear [dimension]` | Cancel active rules and sequences; defaults stay |
| `/skyrule clearplayer <player>` | Cancel personal weather and sequences |
| `/skyrule trigger <id> [player]` | Fire a `command` trigger and report what fired |
| `/skyrule rules` | List loaded rules and load warnings |
| `/skyrule reload` | Reload datapacks and scripts |
| `/skyrule forecast [dimension]` | Show planned weather changes |
| `/skyrule explain [player]` | Explain the current weather and active rules |
| `/skyrule validate` | Check rules and scripts without applying them |