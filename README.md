<div align="center">

<img src="docs/icon.png" alt="Skyrule" width="192"/>

# Skyrule

<img src="https://img.shields.io/badge/Minecraft-1.20.1%20%7C%201.21.1%20%7C%2026.1.2-62B47A?style=for-the-badge" alt="Minecraft 1.20.1, 1.21.1 and 26.1.2"/> <img src="https://img.shields.io/badge/Loaders-Forge%20%C2%B7%20Fabric%20%C2%B7%20NeoForge-DF8A3A?style=for-the-badge" alt="Forge, Fabric and NeoForge"/> <a href="https://github.com/Delesk1JX/Skyrule/releases/tag/v0.3.0"><img src="https://img.shields.io/badge/Release-v0.3.0-2F80ED?style=for-the-badge" alt="Release v0.3.0"/></a> <img src="https://img.shields.io/badge/License-MIT-blue?style=for-the-badge" alt="MIT"/>

<a href="https://modrinth.com/mod/skyrule"><img src="https://img.shields.io/badge/Modrinth-00AF5C?style=for-the-badge" alt="Modrinth"/></a> <a href="https://www.curseforge.com/minecraft/mc-mods/skyrule"><img src="https://img.shields.io/badge/CurseForge-F16436?style=for-the-badge" alt="CurseForge"/></a>

<img src="https://img.shields.io/badge/English-3F3D42?style=for-the-badge" alt="English"/> <a href="README.ru.md"><img src="https://img.shields.io/badge/%D0%A0%D1%83%D1%81%D1%81%D0%BA%D0%B8%D0%B9-98938F?style=for-the-badge" alt="Русский"/></a>

<h2>Weather rules for modpacks and servers.</h2>

<h3>Skyrule decides which vanilla weather is active and when it changes. Write a JSON rule in a datapack or a short JavaScript script: rain after an advancement, a thunderstorm for five minutes after a death, permanent clear skies in a skyblock world.</h3>

</div>

> **Release 0.3.0 is out.** Download the jar for your Minecraft version and loader from [Modrinth](https://modrinth.com/mod/skyrule), [CurseForge](https://www.curseforge.com/minecraft/mc-mods/skyrule) or [GitHub Releases](https://github.com/Delesk1JX/Skyrule/releases/tag/v0.3.0). It adds every trigger to scripts, `lightning` actions, `Server.command` and a `command` action for JSON rules (off by default), and keeps cooldowns across restarts. The 0.1.0 release jars were checked on production servers with NeoForge 1.21.1 and Fabric 26.1.2. On 26.1.2 weather is server-wide, see below.

## What it does

Minecraft has three weather states: clear, rain and thunder. Skyrule puts a rule engine on top of them.

- **Default weather.** Set the weather a dimension starts with and keep it until something changes it. Without a default, the vanilla weather cycle runs as before.
- **Timed weather.** Change the weather for a set time. When the timer runs out, the previous weather or the vanilla cycle takes over. A rule can also set how long the rain and thunder levels take to fade in with `transition`.
- **Weather sequences.** Run a chain of weather steps, for example rain, then thunder, then clear. Steps can loop, play in random order, and the sequence keeps its place across restarts.
- **Actions.** Change the weather, start a sequence, cancel weather, send a message, strike lightning (with an optional visual-only mode) and run server commands. Commands are off by default and can be enabled in the server config.
- **Events and conditions.** Trigger rules on advancements, deaths, respawns, joins, sleep, dimension changes, biome changes, boss spawns and deaths, player and mob kills, block breaking, item use, sunrise, sunset, full moon, weather changes, server start, intervals or a command. Narrow them down by dimension, biome, current weather, time, player permissions or scoreboard tags, a spherical region, chance and cooldown (global, per player or per dimension).
- **Priorities.** Several rules can want different weather at once. The highest priority wins; when it expires, the next one takes over.
- **Two scopes.** Dimension rules change the real weather and affect everyone. Player rules change only what one player sees and hears; the server weather stays the same.
- **Forecast and diagnostics.** `/skyrule forecast` shows planned weather changes, `/skyrule explain` shows why a player or dimension has its current weather, and `/skyrule validate` checks rules and scripts without applying them.
- **Survives restarts.** Active weather, timers, running sequences and rule cooldowns are saved with the world.
- **No blocks, items or GUI.** Rules live in datapacks and config files; operators get commands. Command messages can be English (`en_us`) or Russian (`ru_ru`).

Skyrule does not add new weather visuals. It controls vanilla clear, rain and thunder; snow remains rain in cold biomes. Weather is global per dimension, so a player rule is visual only: it will not water someone's crops or call lightning on them alone.

## Rules

JSON rules are datapack files at `data/<namespace>/skyrule/rules/<name>.json`. They reload with `/reload`:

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

A default sky for a dimension is a load rule:

```json
{
  "trigger": "load",
  "action": {"type": "default", "dimension": "minecraft:overworld", "weather": "clear"}
}
```

Scripts are JavaScript files in `config/skyrule/scripts/`. An example is generated on first start. They run in Rhino with a small weather API and no access to Java classes:

```js
PlayerEvents.advancement("minecraft:story/enter_the_nether", event => {
    Weather.set("minecraft:overworld", "thunder", { duration: "5m", priority: 10 });
});

PlayerEvents.death(event => {
    Weather.setForPlayer(event.player, "rain", { duration: "2m", priority: 10 });
});
```

Scripts have the same triggers as JSON rules: `PlayerEvents`, `MobEvents`, `WorldEvents` and `WeatherEvents` cover blocks, items, mobs, bosses, time, weather and server start. `Weather.lightning` and `Server.command` cover the extra actions.

Full references: [JSON rules](docs/json-rules.md) and [scripts](docs/scripts.md). Ready-to-use rules are in [docs/examples/example-datapack](docs/examples/example-datapack), with a [JSON Schema](docs/skyrule-rule.schema.json) for editors and [TypeScript declarations](docs/skyrule-api.d.ts) for scripts. Changes in each release are listed in [CHANGELOG.md](CHANGELOG.md).

## Commands

`/skyrule` requires permission level 2 by default. The level can be changed in the server config.

| Command | What it does |
| --- | --- |
| `/skyrule status [dimension]` | Current weather and active rules, with source, priority and time left |
| `/skyrule weather <clear\|rain\|thunder> <duration> [dimension] [priority]` | Set dimension weather. Default priority is 100 |
| `/skyrule player <player> <clear\|rain\|thunder> <duration> [priority]` | Set personal, visual-only weather |
| `/skyrule clear [dimension]` | Cancel active dimension rules and sequences; defaults stay |
| `/skyrule clearplayer <player>` | Cancel personal weather and sequences for a player |
| `/skyrule trigger <id> [player]` | Fire a `command` trigger and report what fired |
| `/skyrule rules` | List loaded rules, defaults and load warnings |
| `/skyrule reload` | Reload data packs and scripts |
| `/skyrule forecast [dimension]` | Show planned weather changes from claims and sequences |
| `/skyrule explain [player]` | Explain the current weather, its source, next rule and suppressed rules |
| `/skyrule validate` | Check JSON rules and scripts without applying them |

Durations look like `30s`, `5m`, `2h`, `1d` or `forever`. A weather rule without a duration stays until it is replaced or cleared.

The server config has the personal weather toggle, command message language (`en_us` or `ru_ru`), strict reload mode, command actions toggle (`allowRuleCommands`, off by default), command permission level, and script instruction and call-depth limits. NeoForge stores it at `config/skyrule-server.toml`, Fabric at `config/skyrule-server.json` with the same options and defaults, and Forge 1.20.1 at `world/serverconfig/skyrule-server.toml` (Forge keeps server configs per world). With strict reload on, a reload that finds an error in a rule or script keeps the previous rules, defaults and queued script actions. When personal weather is disabled, new personal weather is refused and saved personal rules are kept but not applied.

## Supported versions

| Minecraft | Loaders | Status |
| --- | --- | --- |
| 1.21.1 | NeoForge | Works; tested in a dev client and on a production server with 0.1.0 |
| 1.21.1 | Fabric | Works and tested in a dev client and server |
| 1.20.1 | Forge | Works and tested in a dev client and server |
| 1.20.1 | Fabric | Works and tested in a dev client and server |
| 26.1.2 | NeoForge | Works and tested in a dev client and server |
| 26.1.2 | Fabric | Works; tested in a dev client and on a production server with 0.1.0 |

## Building

The repository is one Gradle build. The 1.21.1 modules need JDK 21 and the 1.20.1 modules need JDK 17 (Gradle finds both through toolchains).

- `common/` — the engine, rules, scripts and commands, with no loader code;
- `neoforge/`, `fabric/` — 1.21.1 entry points, events, mixins and config;
- `fabric-1.20.1/`, `forge-1.20.1/` — 1.20.1 entry points, events, mixins and config.

```
./gradlew build
./gradlew "-Pmc=1.20.1" build
./gradlew :neoforge:runServer
./gradlew :neoforge:runClient
./gradlew :fabric:runServer
./gradlew :fabric:runClient
./gradlew :fabric-1.20.1:runServer "-Pmc=1.20.1" "-Ploader=fabric"
./gradlew :forge-1.20.1:runServer "-Pmc=1.20.1" "-Ploader=forge"
```

The default target is 1.21.1 with both loaders. `-Pmc=1.20.1` switches to 1.20.1 with Forge and Fabric, and `-Ploader=forge` or `-Ploader=fabric` limits the build to one loader. On Windows use `gradlew.bat` and keep the quotes around `-Pmc=...`, otherwise PowerShell splits the version at the dots.

Minecraft 26.1.2 lives in its own Gradle build and needs JDK 25:

```
cd 26.1.2
./gradlew build
./gradlew :neoforge:runServer
./gradlew :fabric:runServer
```

In 26.1.2 vanilla made weather a single server-wide state, so every weather rule changes it for the whole server; the `dimension` condition still checks where a player is. Both 26.1.2 loaders use `config/skyrule-server.json`.

For release files, run `./gradlew dist` in the repository root and in `26.1.2/`. It collects one ready-to-use jar per selected target into `dist/`, all named the same way:

- `skyrule-0.3.0+1.20.1-forge.jar`
- `skyrule-0.3.0+1.20.1-fabric.jar`
- `skyrule-0.3.0+1.21.1-neoforge.jar`
- `skyrule-0.3.0+1.21.1-fabric.jar`
- `skyrule-0.3.0+26.1.2-neoforge.jar`
- `skyrule-0.3.0+26.1.2-fabric.jar`

Every file in `dist/` already contains Rhino. The `-all` jar that Gradle leaves in `forge-1.20.1/build/libs` is the same Forge build, the `dist/` copy just gets the common name.

## License

MIT. See [LICENSE](LICENSE). Bundled third-party components are listed in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
