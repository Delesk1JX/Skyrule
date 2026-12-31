package dev.delesk1jx.skyrule;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import dev.delesk1jx.skyrule.core.Claim;
import dev.delesk1jx.skyrule.core.DefaultSpec;
import dev.delesk1jx.skyrule.core.DurationParser;
import dev.delesk1jx.skyrule.core.GameEvent;
import dev.delesk1jx.skyrule.core.RegisteredRule;
import dev.delesk1jx.skyrule.core.ResourceIds;
import dev.delesk1jx.skyrule.core.RuleRegistry;
import dev.delesk1jx.skyrule.core.Scope;
import dev.delesk1jx.skyrule.core.WeatherEngine;
import dev.delesk1jx.skyrule.core.WeatherType;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

public final class SkyruleCommands {
    private static final int COMMAND_PRIORITY = 100;

    private static final SuggestionProvider<CommandSourceStack> WEATHER_SUGGESTIONS =
            (context, builder) -> SharedSuggestionProvider.suggest(new String[]{"clear", "rain", "thunder"}, builder);
    private static final SuggestionProvider<CommandSourceStack> DURATION_SUGGESTIONS =
            (context, builder) -> SharedSuggestionProvider.suggest(new String[]{"5m", "10m", "30m", "1h", "forever"}, builder);
    private static final SuggestionProvider<CommandSourceStack> DIMENSION_SUGGESTIONS =
            (context, builder) -> SharedSuggestionProvider.suggest(
                    context.getSource().getServer().levelKeys().stream().map(key -> key.location().toString()), builder);

    private SkyruleCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("skyrule")
                .requires(source -> dev.delesk1jx.skyrule.platform.Platform.get().hasCommandPermission(source, dev.delesk1jx.skyrule.platform.Platform.get().commandPermissionLevel()))
                .then(Commands.literal("status")
                        .executes(context -> status(context, defaultDimension(context.getSource())))
                        .then(Commands.argument("dimension", ResourceLocationArgument.id())
                                .suggests(DIMENSION_SUGGESTIONS)
                                .executes(context -> status(context, ResourceLocationArgument.getId(context, "dimension")))))
                .then(Commands.literal("weather")
                        .then(Commands.argument("weather", StringArgumentType.word())
                                .suggests(WEATHER_SUGGESTIONS)
                                .then(Commands.argument("duration", StringArgumentType.word())
                                        .suggests(DURATION_SUGGESTIONS)
                                        .executes(context -> setDimensionWeather(context, defaultDimension(context.getSource()),
                                                COMMAND_PRIORITY))
                                        .then(Commands.argument("dimension", ResourceLocationArgument.id())
                                                .suggests(DIMENSION_SUGGESTIONS)
                                                .executes(context -> setDimensionWeather(context,
                                                        ResourceLocationArgument.getId(context, "dimension"), COMMAND_PRIORITY))
                                                .then(Commands.argument("priority", IntegerArgumentType.integer(Claim.MIN_PRIORITY, Claim.MAX_PRIORITY))
                                                        .executes(context -> setDimensionWeather(context,
                                                                ResourceLocationArgument.getId(context, "dimension"),
                                                                IntegerArgumentType.getInteger(context, "priority"))))))))
                .then(Commands.literal("player")
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("weather", StringArgumentType.word())
                                        .suggests(WEATHER_SUGGESTIONS)
                                        .then(Commands.argument("duration", StringArgumentType.word())
                                                .suggests(DURATION_SUGGESTIONS)
                                                .executes(context -> setPlayerWeather(context, COMMAND_PRIORITY))
                                                .then(Commands.argument("priority", IntegerArgumentType.integer(Claim.MIN_PRIORITY, Claim.MAX_PRIORITY))
                                                        .executes(context -> setPlayerWeather(context,
                                                                IntegerArgumentType.getInteger(context, "priority"))))))))
                .then(Commands.literal("clear")
                        .executes(context -> clearDimension(context, defaultDimension(context.getSource())))
                        .then(Commands.argument("dimension", ResourceLocationArgument.id())
                                .suggests(DIMENSION_SUGGESTIONS)
                                .executes(context -> clearDimension(context, ResourceLocationArgument.getId(context, "dimension")))))
                .then(Commands.literal("clearplayer")
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(SkyruleCommands::clearPlayer)))
                .then(Commands.literal("trigger")
                        .then(Commands.argument("id", StringArgumentType.string())
                                .executes(context -> trigger(context, null))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(context -> trigger(context, EntityArgument.getPlayer(context, "player"))))))
                .then(Commands.literal("rules").executes(SkyruleCommands::rules))
                .then(Commands.literal("reload").executes(SkyruleCommands::reload)));
    }

    private static WeatherEngine engine() throws CommandSyntaxException {
        WeatherEngine engine = SkyruleRuntime.engine();
        if (engine == null) {
            throw new SimpleCommandExceptionType(Component.literal("Skyrule is not running yet")).create();
        }
        return engine;
    }

    private static ResourceLocation defaultDimension(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        return player != null ? player.level().dimension().location() : WeatherEngine.OVERWORLD;
    }

    private static WeatherType weather(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        String raw = StringArgumentType.getString(context, "weather");
        WeatherType type = WeatherType.parse(raw);
        if (type == null) {
            throw new SimpleCommandExceptionType(Component.literal("Unknown weather \"" + raw + "\"; use clear, rain or thunder")).create();
        }
        return type;
    }

    private static long duration(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        String raw = StringArgumentType.getString(context, "duration");
        try {
            return DurationParser.parseTicks(raw);
        } catch (IllegalArgumentException exception) {
            throw new SimpleCommandExceptionType(Component.literal(exception.getMessage())).create();
        }
    }

    private static String describeDuration(long ticks) {
        return ticks < 0L ? "until replaced" : DurationParser.formatTicks(ticks);
    }

    private static int setDimensionWeather(CommandContext<CommandSourceStack> context, ResourceLocation dimension, int priority)
            throws CommandSyntaxException {
        WeatherEngine engine = engine();
        WeatherType type = weather(context);
        long ticks = duration(context);
        engine.addClaim("command", Scope.DIMENSION, dimension, null, type, ticks, priority, false);
        context.getSource().sendSuccess(() -> Component.literal("Set weather in " + dimension + " to " + type.id()
                + " (" + describeDuration(ticks) + ", priority " + priority + ")"), false);
        return 1;
    }

    private static int setPlayerWeather(CommandContext<CommandSourceStack> context, int priority) throws CommandSyntaxException {
        WeatherEngine engine = engine();
        if (!engine.personalWeatherEnabled()) {
            throw new SimpleCommandExceptionType(Component.literal("Personal weather is disabled in the server config")).create();
        }
        ServerPlayer player = EntityArgument.getPlayer(context, "player");
        WeatherType type = weather(context);
        long ticks = duration(context);
        engine.addClaim("command", Scope.PLAYER, player.level().dimension().location(), player.getUUID(), type, ticks, priority, false);
        context.getSource().sendSuccess(() -> Component.literal("Set personal weather for " + player.getScoreboardName() + " to "
                + type.id() + " (" + describeDuration(ticks) + ", priority " + priority + ")"), false);
        return 1;
    }

    private static int clearDimension(CommandContext<CommandSourceStack> context, ResourceLocation dimension) throws CommandSyntaxException {
        WeatherEngine engine = engine();
        boolean changed = engine.cancelDimensionClaims(dimension, false);
        context.getSource().sendSuccess(() -> Component.literal(changed
                ? "Cleared active weather rules in " + dimension + ". Defaults stay in place."
                : "No active weather rules to clear in " + dimension), false);
        return changed ? 1 : 0;
    }

    private static int clearPlayer(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        WeatherEngine engine = engine();
        ServerPlayer player = EntityArgument.getPlayer(context, "player");
        boolean changed = engine.cancelPlayerClaims(player.getUUID());
        context.getSource().sendSuccess(() -> Component.literal(changed
                ? "Cleared personal weather for " + player.getScoreboardName()
                : "No personal weather to clear for " + player.getScoreboardName()), false);
        return changed ? 1 : 0;
    }

    private static int trigger(CommandContext<CommandSourceStack> context, ServerPlayer player) throws CommandSyntaxException {
        WeatherEngine engine = engine();
        String id = StringArgumentType.getString(context, "id");
        RuleRegistry.DispatchResult result = engine.dispatch(GameEvent.command(id, player, WeatherEngine.OVERWORLD));
        String target = player == null ? "" : " for " + player.getScoreboardName();
        if (result.matched() == 0) {
            context.getSource().sendFailure(Component.literal("Unknown trigger \"" + id + "\""));
            return 0;
        }
        String skipped = describeSkipped(result);
        if (result.fired() == 0) {
            context.getSource().sendFailure(Component.literal("Trigger \"" + id + "\"" + target
                    + " did not fire any rules (" + skipped + ")"));
            return 0;
        }
        String rules = result.fired() + (result.fired() == 1 ? " rule" : " rules");
        String message = "Triggered \"" + id + "\"" + target + " (" + rules + " fired"
                + (skipped.isEmpty() ? "" : "; " + skipped) + ")";
        context.getSource().sendSuccess(() -> Component.literal(message), false);
        return result.fired();
    }

    private static String describeSkipped(RuleRegistry.DispatchResult result) {
        List<String> parts = new java.util.ArrayList<>();
        if (result.conditionsFailed() > 0) {
            parts.add(result.conditionsFailed() + " conditions not met");
        }
        if (result.cooldown() > 0) {
            parts.add(result.cooldown() + " on cooldown");
        }
        if (result.disabled() > 0) {
            parts.add(result.disabled() + " disabled");
        }
        return String.join(", ", parts);
    }

    private static int status(CommandContext<CommandSourceStack> context, ResourceLocation dimension) throws CommandSyntaxException {
        WeatherEngine engine = engine();
        dev.delesk1jx.skyrule.platform.SkyrulePlatform platform = dev.delesk1jx.skyrule.platform.Platform.get();
        long now = engine.gameTime();
        StringBuilder out = new StringBuilder();
        out.append("Weather in ").append(dimension).append(": ").append(engine.currentWeather(dimension).id());
        ServerLevel level = context.getSource().getServer().getLevel(WeatherEngine.dimensionKey(dimension));
        if (level == null) {
            out.append(" (dimension is not loaded)");
        } else {
            out.append(String.format(java.util.Locale.ROOT, " (server: rain=%s, thunder=%s, levels: rain=%.2f, thunder=%.2f)",
                    platform.isRaining(level), platform.isThundering(level),
                    platform.rainLevel(level), platform.thunderLevel(level)));
        }

        List<Claim> dimensionClaims = engine.claimsFor(Scope.DIMENSION, dimension, null, now);
        out.append('\n').append("Dimension rules:");
        if (dimensionClaims.isEmpty()) {
            out.append(" none, the vanilla cycle is in charge");
        }
        for (Claim claim : dimensionClaims) {
            out.append('\n').append("  ").append(describeClaim(claim, now));
        }

        boolean shownPersonalClaims = false;
        if (level != null) {
            for (ServerPlayer player : level.players()) {
                List<Claim> playerClaims = engine.claimsFor(Scope.PLAYER, null, player.getUUID(), now);
                for (Claim claim : playerClaims) {
                    out.append('\n').append("  ").append(player.getScoreboardName()).append(": ").append(describeClaim(claim, now));
                    shownPersonalClaims = true;
                }
            }
        }
        if (shownPersonalClaims && !engine.personalWeatherEnabled()) {
            out.append('\n').append("Note: personal weather is disabled in the server config; the personal rules above are saved but not applied.");
        }

        String text = out.toString();
        context.getSource().sendSuccess(() -> Component.literal(text), false);
        return 1;
    }

    private static String describeClaim(Claim claim, long now) {
        StringBuilder out = new StringBuilder();
        out.append(claim.weather.id()).append(", priority ").append(claim.priority)
                .append(", ").append(DurationParser.formatRemaining(claim.expiresAt, now))
                .append(" left, from ").append(claim.source);
        if (claim.declarative) {
            out.append(" (default)");
        }
        return out.toString();
    }

    private static int rules(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        WeatherEngine engine = engine();
        StringBuilder out = new StringBuilder();
        out.append("Loaded rules: ").append(engine.registry().rules().size())
                .append(", defaults: ").append(engine.registry().defaults().size())
                .append(", warnings: ").append(engine.registry().warnings().size());
        for (RegisteredRule rule : engine.registry().rules()) {
            out.append('\n').append("  ").append(rule.source).append(" -> ").append(rule.trigger.id());
            if (rule.filter != null) {
                out.append(" [").append(rule.filter).append(']');
            }
            if (rule.trigger == GameEvent.Type.INTERVAL) {
                out.append(" every ").append(DurationParser.formatTicks(rule.intervalTicks));
            }
            if (rule.isDisabled()) {
                out.append(" (disabled after errors)");
            }
        }
        for (DefaultSpec spec : engine.registry().defaults()) {
            out.append('\n').append("  default ").append(spec.dimension()).append(" = ").append(spec.weather().id())
                    .append(" (from ").append(spec.source()).append(')');
        }
        for (String warning : engine.registry().warnings()) {
            out.append('\n').append("  warning: ").append(warning);
        }
        String text = out.toString();
        context.getSource().sendSuccess(() -> Component.literal(text), false);
        return 1;
    }

    private static int reload(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        engine();
        var server = context.getSource().getServer();
        server.reloadResources(server.getPackRepository().getSelectedIds()).whenComplete((ignored, throwable) -> {
            if (throwable != null) {
                Skyrule.LOGGER.error("[Skyrule] Reload failed", throwable);
            }
        });
        context.getSource().sendSuccess(() -> Component.literal("Reloading data packs and Skyrule scripts. Check /skyrule rules afterwards."), false);
        return 1;
    }
}
