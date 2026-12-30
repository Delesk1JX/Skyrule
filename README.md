<div align="center">

# Skyrule

<img src="https://img.shields.io/badge/Minecraft-1.21.1%20first-62B47A?style=for-the-badge" alt="Minecraft 1.21.1 first"/> <img src="https://img.shields.io/badge/Loaders-NeoForge%20first%20%C2%B7%20Fabric%20%C2%B7%20Forge-DF8A3A?style=for-the-badge" alt="NeoForge first, Fabric and Forge planned"/> <img src="https://img.shields.io/badge/License-MIT-blue?style=for-the-badge" alt="MIT"/>

<img src="https://img.shields.io/badge/English-3F3D42?style=for-the-badge" alt="English"/> <a href="README.ru.md"><img src="https://img.shields.io/badge/%D0%A0%D1%83%D1%81%D1%81%D0%BA%D0%B8%D0%B9-98938F?style=for-the-badge" alt="Русский"/></a>

<h2>Weather rules for modpacks and servers.</h2>

<h3>Skyrule decides which vanilla weather is active and when it changes. Write a JSON rule in a datapack or a short JavaScript script: rain after an advancement, a thunderstorm for five minutes after a death, permanent clear skies in a skyblock world.</h3>

</div>

> **Status: early development.** There are no releases yet. The first build targets NeoForge 1.21.1. Fabric and Forge ports, including 1.20.1 and 26.1.2, are planned after it.

## What it does

Minecraft has three weather states: clear, rain and thunder. Skyrule puts a small rule engine on top of them.

- **Default weather.** Set the weather a dimension starts with and keep it until something changes it. Without a default, the vanilla weather cycle runs as before.
- **Timed weather.** Change the weather for a set time. When the timer runs out, the previous weather or the vanilla cycle takes over.
- **Events and conditions.** Trigger rules on advancements, deaths, respawns, joins, sleep, dimension changes, biome changes, intervals, time of day, or a command. Narrow them down by dimension, biome, current weather, player permissions or tags, chance and cooldown.
- **Priorities.** Several rules can want different weather at once. The highest priority wins; when it expires, the next one takes over.
- **Two scopes.** Dimension rules change the real weather and affect everyone. Player rules change only what one player sees and hears; the server weather stays the same.
- **Survives restarts.** Active weather and timers are saved with the world.
- **No blocks, items or GUI.** Rules live in datapacks and config files; operators get commands.

Skyrule does not add new weather visuals. It controls vanilla clear, rain and thunder; snow remains rain in cold biomes. Weather is global per dimension, so a player rule is visual only: it will not water someone's crops or call lightning on them alone.

## Rules

Simple rules are JSON files in a datapack and reload with `/reload`. Scripts are JavaScript files in the mod's config folder, run on Rhino with a small weather API and no access to Java classes. Both use the same engine.

Planned syntax, not final:

```js
PlayerEvents.advancement(event => {
    if (event.id !== "minecraft:story/enter_the_nether") return;

    Weather.set("minecraft:overworld", "thunder", {
        duration: "5m",
        priority: 10
    });
});
```

## Supported versions

| Minecraft | Loaders | Status |
| --- | --- | --- |
| 1.21.1 | NeoForge | In development |
| 1.21.1 | Fabric | Planned |
| 1.20.1 | Forge, Fabric | Planned |
| 26.1.2 | NeoForge, Fabric | Planned |

## Building

Requires JDK 21. Run from the repository root:

```
./gradlew build
```

On Windows use `gradlew.bat build`. The jar lands in `build/libs`.

## License

MIT. See [LICENSE](LICENSE).
