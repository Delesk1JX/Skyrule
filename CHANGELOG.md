# Changelog

All notable changes to Skyrule are listed here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses [Semantic Versioning](https://semver.org/).

## [0.3.0] - 2027-01-01

### Added

- Script event API for every JSON trigger: `PlayerEvents.blockBreak` and `PlayerEvents.itemUse`, `MobEvents` (`bossSpawn`, `bossDeath`, `playerKill`, `mobKill`), `WorldEvents` (`sunrise`, `sunset`, `fullMoon`, `serverStart`) and `WeatherEvents.weatherStart` and `WeatherEvents.weatherEnd`.
- Script event objects now include `dimension`.
- `command` JSON action: runs a server command from the server source at permission level 2, or as the event player with `as_player: true`. Off by default and gated by the new `allowRuleCommands` server config option.
- `lightning` JSON action: strikes lightning at the event player or at fixed `x`, `y`, `z` coordinates, with `damage: false` for a visual-only bolt.
- Script actions `Server.command`, `Server.commandAs`, `Weather.lightning` and `Weather.lightningAt`.
- Rule cooldowns are saved with the world and survive restarts and reloads for the same rule source. Cooldowns of rules removed from the data pack are cleared on the next reload.
- Example rule for the lightning action in the example datapack.
- Tests for command and lightning actions and for cooldown save and restore.

### Changed

- `/skyrule validate` and rule loading warn when a command action is present while `allowRuleCommands` is off.
- Loader warnings for a `lightning` action without coordinates on a playerless trigger, and for `as_player: true` on a playerless trigger.
- JSON Schema, TypeScript declarations, README, store description and documentation updated for the new events, actions and persisted cooldowns.

## [0.2.0] - 2026-12-31

### Added

- Weather sequences: a `sequence` action runs weather steps in order, can loop and can shuffle steps. A sequence keeps its place across restarts.
- Triggers: `boss_spawn`, `boss_death`, `player_kill`, `mob_kill`, `block_break`, `item_use`, `sunrise`, `sunset`, `full_moon`, `weather_start`, `weather_end` and `server_start`.
- `region` condition: a sphere around a point with `x`, `y`, `z` and `radius`, checked against the event player.
- Cooldown scopes: `cooldown_scope` with `global`, `player` or `dimension`.
- Commands `/skyrule forecast`, `/skyrule explain` and `/skyrule validate`.
- Extended script API: `Weather.get`, `Weather.getForPlayer`, `Weather.isRaining`, `Weather.isThundering`, `Weather.getRemaining`, `Weather.getClaims`, `Weather.cancelBySource` and `Weather.cancelById`.
- Stable effect ids: an optional `id` on weather actions and in script options. Setting the same id on the same target replaces the old claim, and the id is shown in command output.
- Per-claim `transition`: fade time for rain and thunder levels in JSON rules and scripts, as a duration, seconds or `instant`.
- Script validation: `/skyrule validate` dry-runs scripts and rules, and `SkyruleValidator` reports errors and warnings without applying anything.
- Server-side command translations in English (`en_us`) and Russian (`ru_ru`), selected by the new `language` config option.
- `strictReload` config option: when a reload has rule or script errors, the previous rules, defaults and queued script actions stay active.
- Example datapack with 13 ready-to-use rules in `docs/examples/example-datapack`.
- JSON Schema for rule files in `docs/skyrule-rule.schema.json` and TypeScript declarations for scripts in `docs/skyrule-api.d.ts`.
- Tests for new triggers, sequence actions, regions, cooldown scopes, script messages and the example datapack.

### Changed

- `WeatherEngine` is split into coordinators and helpers: `ClaimManager`, `SequenceManager`, `WeatherSynchronizer`, `PlayerWeatherManager`, `BiomeTracker` and `WorldEventTracker`.
- Claims are indexed by dimension and by player; `ClaimManager` exposes pure helpers for winner selection and replacement.
- Rules are grouped by trigger type, and biome checks only run when the loaded rules contain a `biome_change` rule.
- `weather_start` and `weather_end` watch the effective weather. On 1.20.1 and 1.21.1 they only watch dimensions with sky light; on 26.1.2 they watch the single server-wide weather state in the Overworld.
- A guard pauses `weather_start` and `weather_end` for 10 seconds and logs a warning when weather keeps changing without a 20 second quiet gap for more than 6 events.
- `RuleRegistry.dispatch` returns a `DispatchResult` with counts of matched, fired, condition-failed, cooldown and disabled rules, used by `/skyrule trigger` and `/skyrule status`.
- `/skyrule trigger` reports unknown triggers, skipped rules and the number of fired rules.
- Weather actions and script options accept `transition`; claims store the value and apply it while fading rain and thunder levels.
- JSON weather actions accept `id`, and rules ignore a `$schema` key.
- JSON weather durations accept `forever` and `infinite`.
- Player-only conditions on a `tick` or playerless trigger produce load warnings, and player-scoped actions are rejected for triggers without a player.
- All documentation, store description and version numbers updated for 0.2.0.

### Fixed

- Declarative defaults and top-level script actions no longer replace each other when they have the same source and target.
- A default weather rule and `Weather.set` with a matching `id` keep separate replacement rules for declarative and timed claims.

## [0.1.1] - 2026-12-31

### Fixed

- Personal weather sync: players returning from personal weather to normal weather no longer receive a duplicate full weather packet, and personal claims are skipped while personal weather is disabled.
- JSON `forever` and `infinite` durations now work for weather actions instead of failing validation.
- `/skyrule trigger` now reports unknown triggers, rules skipped by conditions, cooldowns or disabled state, and the number of rules that fired.
- `/skyrule player` refuses to set personal weather when personal weather is disabled in the server config.
- `/skyrule status` notes when personal weather is disabled and saved personal rules are not being applied.
- `Weather.setForPlayer` throws a script error when personal weather is disabled.
- A default and a timed claim from the same source no longer replace each other.
- Tick rules with player-only conditions (`biome`, `permission`, `tag`) now produce a load warning.

## [0.1.0] - 2026-12-31

### Added

- First release. Skyrule controls vanilla clear, rain and thunder weather through JSON rules in datapacks and JavaScript scripts in `config/skyrule/scripts/`.
- Builds for Minecraft 1.20.1 (Forge, Fabric), 1.21.1 (NeoForge, Fabric) and 26.1.2 (NeoForge, Fabric), with Rhino 1.9.3 bundled in every jar.
- Rules: default weather, timed weather, dimension and personal scopes, priorities, durations (`30s`, `5m`, `2h`, `1d`, `forever`).
- Triggers: advancements, deaths, respawns, joins, sleep, dimension changes, biome changes, tick intervals and commands.
- Conditions: dimension, biome, current weather, time, permission level, scoreboard tags, chance and cooldown.
- Commands: `/skyrule status`, `weather`, `player`, `clear`, `clearplayer`, `trigger`, `rules` and `reload`.
- Script API with `Weather`, `PlayerEvents` and event triggers, a generated example script, instruction and call-depth limits.
- Active claims and timers are saved with the world and restored after restart.
- Server config for personal weather, command permission level and script limits on all loaders.
- Server-side mod with no blocks, items or GUI.

[0.3.0]: https://github.com/Delesk1JX/Skyrule/releases/tag/v0.3.0
[0.2.0]: https://github.com/Delesk1JX/Skyrule/releases/tag/v0.2.0
[0.1.1]: https://github.com/Delesk1JX/Skyrule/releases/tag/v0.1.1
[0.1.0]: https://github.com/Delesk1JX/Skyrule/releases/tag/v0.1.0
