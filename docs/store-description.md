# Skyrule

## Store summaries

Modrinth summary (231 characters, limit is 256):

> Server-side weather rules for Minecraft. Keep a dimension clear, start a thunderstorm on a death or advancement, or set timed weather with JSON datapack rules or JavaScript. Forge, Fabric and NeoForge for 1.20.1, 1.21.1 and 26.1.2.

CurseForge summary (197 characters):

> Server-side weather rules for Minecraft. Set default or timed weather and trigger changes on advancements, deaths, sleep and more with JSON datapack rules or JavaScript. Forge, Fabric and NeoForge.

## Description

Skyrule gives modpacks and servers control over the weather. Keep a dimension clear, bring in a thunderstorm for five minutes, or make rain start when someone dies, earns an advancement, or walks through a portal.

## What it does

- **Default weather.** Set the sky a dimension starts with. Without a default, the vanilla weather cycle runs as before.
- **Timed weather.** Change the weather for a set time. When the timer ends, the previous weather or the vanilla cycle takes over.
- **Events and conditions.** Trigger rules on advancements, deaths, respawns, joins, sleep, dimension changes, biome changes, intervals, or a command. Narrow them with dimension, biome, time, weather, permissions, scoreboard tags, chance, and cooldown.
- **Priorities.** Several rules can ask for different weather at once. The highest priority wins; when it expires, the next one takes over.
- **Personal weather.** A player rule changes only what that player sees and hears. The server weather stays the same.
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
| `/skyrule clear [dimension]` | Cancel active rules; defaults stay |
| `/skyrule clearplayer <player>` | Cancel personal weather |
| `/skyrule trigger <id> [player]` | Fire a `command` trigger |
| `/skyrule rules` | List loaded rules and load warnings |
| `/skyrule reload` | Reload datapacks and scripts |

## Supported versions

| Minecraft | Loaders |
| --- | --- |
| 1.20.1 | Forge, Fabric |
| 1.21.1 | NeoForge, Fabric |
| 26.1.2 | NeoForge, Fabric |

Minecraft 26.1.2 made weather a single server-wide state. On 26.1.2 every weather rule changes the weather for the whole server; the `dimension` condition still checks where a player is.

## Installation

Drop the jar for your Minecraft version and loader into the `mods` folder. On Fabric, install Fabric API as well. The mod is server-side: clients do not need it.

## Links

- Source and issues: https://github.com/Delesk1JX/Skyrule
- License: MIT
