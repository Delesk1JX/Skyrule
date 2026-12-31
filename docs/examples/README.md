# Skyrule examples

## Example datapack

`example-datapack/` contains ready-to-use rules for the `skyrule_examples` namespace:

| Rule | What it does |
| --- | --- |
| `default_clear` | Keeps the Overworld clear by default |
| `nether_storm` | Sends a message and a five minute thunderstorm when someone enters the Nether |
| `death_rain_cloud` | Gives the player who died two minutes of personal rain |
| `spawn_region_storm` | Gives players entering within 200 blocks of `[0, 64, 0]` two minutes of personal thunder |
| `sleep_clear` | Clears the Overworld for ten minutes after someone sleeps |
| `command_sequence` | `/skyrule trigger storm_front` runs rain → thunder → rain → clear as a sequence |
| `boss_death_clear` | Clears the Overworld for ten minutes when a boss dies |
| `full_moon_thunder` | Starts a three minute thunderstorm on a full moon night |
| `clock_clear` | Using a clock clears the Overworld for five minutes (per-player one minute cooldown) |
| `log_break_rain` | Breaking an oak log starts one minute of rain (per-player ten second cooldown) |
| `weather_start_message` | Broadcasts "Rain begins." when rain starts |
| `boss_spawn_rain` | Starts two minutes of rain when a Wither spawns |
| `zombie_kill_message` | Has a 25% chance to tell the killer "One less zombie." |
| `zombie_kill_lightning` | Has a 25% chance (30 second per-player cooldown) to flash harmless lightning on the killer and say "Thunder answers." |

To use it:

1. Copy `example-datapack/` into `<world>/datapacks/`.
2. Set `pack_format` in `pack.mcmeta` for your Minecraft version:
   - 1.20.1: `15`
   - 1.21.1: `48` (the file in this folder)
   - 26.1.2: replace `"pack_format": 48` with `"min_format": [101, 0], "max_format": [101, 1]`
3. Run `/reload` (or restart the server) and enable the pack if it is not enabled yet:
   `/datapack enable "file/example-datapack"`.
4. Check that it loaded with `/skyrule validate` and `/skyrule rules`, then try
   `/skyrule trigger storm_front` and `/skyrule forecast`.

The rules are examples: change the dimensions, ids, durations and priorities to
fit your world.

## Editor support

- JSON rules: `skyrule-rule.schema.json` is a JSON Schema for one rule file. Add
  `"$schema": "https://raw.githubusercontent.com/Delesk1JX/Skyrule/main/docs/skyrule-rule.schema.json"`
  at the top of a rule, or map `**/skyrule/rules/*.json` to it in VS Code with
  `json.schemas`. Skyrule ignores the `$schema` field.
- Scripts: `skyrule-api.d.ts` declares the global `Weather`, `PlayerEvents`,
  `MobEvents`, `WorldEvents`, `WeatherEvents`, `Server` and `console` objects for editors and TypeScript checks.

See [the JSON rules guide](../json-rules.md) and [the scripts guide](../scripts.md)
for the full reference.
