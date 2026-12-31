// Skyrule scripts live in config/skyrule/scripts.
// Uncomment a rule and run /reload, then check /skyrule rules.

// Default weather for a dimension. Remove this line to let the vanilla cycle run again.
// Weather.default("minecraft:overworld", "clear");

// A five minute thunderstorm after entering the Nether.
// PlayerEvents.advancement("minecraft:story/enter_the_nether", event => {
//     Weather.set("minecraft:overworld", "thunder", { duration: "5m", priority: 10 });
// });

// A personal rain cloud for whoever dies. Only that player sees it; the world weather stays the same.
// PlayerEvents.death(event => {
//     Weather.setForPlayer(event.player, "rain", { duration: "2m", priority: 10 });
// });

// Clear the sky when someone enters the End.
// PlayerEvents.dimensionChange(event => {
//     if (event.to !== "minecraft:the_end") return;
//     Weather.set("minecraft:the_end", "clear", { priority: 20 });
// });

// A manual trigger: /skyrule trigger storm
// WeatherEvents.command("storm", event => {
//     Weather.set(event.player ? event.player.dimension : "minecraft:overworld", "thunder", {
//         duration: "3m",
//         priority: 50,
//         id: "summer_storm"
//     });
// });

// Cancel a named effect and read the current weather.
// WeatherEvents.command("calm", event => {
//     console.log("Removed", Weather.cancelById("summer_storm"), "claims");
//     console.log("Overworld is", Weather.get("minecraft:overworld"));
//     console.log("Claims:", JSON.stringify(Weather.getClaims("minecraft:overworld")));
// });

// Every ten minutes, change the overworld weather at random.
// WeatherEvents.interval("10m", event => {
//     const roll = Math.random();
//     const weather = roll < 0.5 ? "clear" : roll < 0.85 ? "rain" : "thunder";
//     Weather.set("minecraft:overworld", weather, { duration: "5m", priority: 5 });
// });

// A harmless lightning flash at whoever kills a zombie.
// MobEvents.mobKill("minecraft:zombie", event => {
//     Weather.lightning(event.player, { damage: false });
// });

// Server commands need allowRuleCommands = true in the server config.
// WeatherEvents.command("announce_storm", event => {
//     Server.command("say A storm is coming.");
// });

// When the sun rises, clear the overworld for one minute.
// WorldEvents.sunrise(event => {
//     Weather.set("minecraft:overworld", "clear", { duration: "1m", priority: 15 });
// });
