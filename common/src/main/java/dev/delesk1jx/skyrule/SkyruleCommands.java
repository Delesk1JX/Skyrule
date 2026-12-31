package dev.delesk1jx.skyrule;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import dev.delesk1jx.skyrule.core.Claim;
import dev.delesk1jx.skyrule.core.DurationParser;
import dev.delesk1jx.skyrule.core.ForecastEntry;
import dev.delesk1jx.skyrule.core.GameEvent;
import dev.delesk1jx.skyrule.core.RegisteredRule;
import dev.delesk1jx.skyrule.core.ResourceIds;
import dev.delesk1jx.skyrule.core.RuleRegistry;
import dev.delesk1jx.skyrule.core.Scope;
import dev.delesk1jx.skyrule.core.WeatherEngine;
import dev.delesk1jx.skyrule.core.WeatherType;
import dev.delesk1jx.skyrule.platform.SkyrulePlatform;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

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
                .requires(source -> dev.delesk1jx.skyrule.platform.Platform.get()
                        .hasCommandPermission(source, dev.delesk1jx.skyrule.platform.Platform.get().commandPermissionLevel()))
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
                .then(Commands.literal("reload").executes(SkyruleCommands::reload))
                .then(Commands.literal("forecast")
                        .executes(context -> forecast(context, defaultDimension(context.getSource())))
                        .then(Commands.argument("dimension", ResourceLocationArgument.id())
                                .suggests(DIMENSION_SUGGESTIONS)
                                .executes(context -> forecast(context, ResourceLocationArgument.getId(context, "dimension")))))
                .then(Commands.literal("explain")
                        .executes(context -> explain(context, null))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(context -> explain(context, EntityArgument.getPlayer(context, "player")))))
                .then(Commands.literal("validate").executes(SkyruleCommands::validate)));
    }

    private static WeatherEngine engine() throws CommandSyntaxException {
        WeatherEngine engine = SkyruleRuntime.engine();
        if (engine == null) {
            throw failure("skyrule.error.not_running");
        }
        return engine;
    }

    private static CommandSyntaxException failure(String key, Object... args) {
        return new SimpleCommandExceptionType(Messages.component(key, args)).create();
    }

    private static ResourceLocation defaultDimension(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        return player != null ? player.level().dimension().location() : WeatherEngine.OVERWORLD;
    }

    private static WeatherType weather(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        String raw = StringArgumentType.getString(context, "weather");
        WeatherType type = WeatherType.parse(raw);
        if (type == null) {
            throw failure("skyrule.error.unknown_weather", raw);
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
        return ticks < 0L ? Messages.tr("skyrule.time.until_replaced") : DurationParser.formatTicks(ticks);
    }

    private static String weatherName(WeatherType type) {
        return Messages.tr("skyrule.weather." + type.id());
    }

    private static String remaining(Claim claim, long now) {
        if (claim.expiresAt < 0L) {
            return Messages.tr("skyrule.time.forever");
        }
        return DurationParser.formatTicks(Math.max(0L, claim.expiresAt - now));
    }

    private static int setDimensionWeather(CommandContext<CommandSourceStack> context, ResourceLocation dimension, int priority)
            throws CommandSyntaxException {
        WeatherEngine engine = engine();
        WeatherType type = weather(context);
        long ticks = duration(context);
        engine.addClaim("command", Scope.DIMENSION, dimension, null, type, ticks, priority, false);
        context.getSource().sendSuccess(() -> Messages.component("skyrule.message.weather_set", dimension,
                weatherName(type), describeDuration(ticks), priority), false);
        return 1;
    }

    private static int setPlayerWeather(CommandContext<CommandSourceStack> context, int priority) throws CommandSyntaxException {
        WeatherEngine engine = engine();
        if (!engine.personalWeatherEnabled()) {
            throw failure("skyrule.error.personal_disabled");
        }
        ServerPlayer player = EntityArgument.getPlayer(context, "player");
        WeatherType type = weather(context);
        long ticks = duration(context);
        engine.addClaim("command", Scope.PLAYER, player.level().dimension().location(), player.getUUID(), type, ticks, priority, false);
        context.getSource().sendSuccess(() -> Messages.component("skyrule.message.player_weather_set",
                player.getScoreboardName(), weatherName(type), describeDuration(ticks), priority), false);
        return 1;
    }

    private static int clearDimension(CommandContext<CommandSourceStack> context, ResourceLocation dimension) throws CommandSyntaxException {
        WeatherEngine engine = engine();
        boolean changed = engine.cancelDimensionClaims(dimension, false);
        context.getSource().sendSuccess(() -> Messages.component(changed
                ? "skyrule.message.clear_dimension_changed" : "skyrule.message.clear_dimension_none", dimension), false);
        return changed ? 1 : 0;
    }

    private static int clearPlayer(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        WeatherEngine engine = engine();
        ServerPlayer player = EntityArgument.getPlayer(context, "player");
        boolean changed = engine.cancelPlayerClaims(player.getUUID());
        context.getSource().sendSuccess(() -> Messages.component(changed
                ? "skyrule.message.clear_player_changed" : "skyrule.message.clear_player_none",
                player.getScoreboardName()), false);
        return changed ? 1 : 0;
    }

    private static int trigger(CommandContext<CommandSourceStack> context, @Nullable ServerPlayer player) throws CommandSyntaxException {
        WeatherEngine engine = engine();
        String id = StringArgumentType.getString(context, "id");
        RuleRegistry.DispatchResult result = engine.dispatch(GameEvent.command(id, player, WeatherEngine.OVERWORLD));
        String target = player == null ? "" : Messages.tr("skyrule.target.for_player", player.getScoreboardName());
        if (result.matched() == 0) {
            context.getSource().sendFailure(Messages.component("skyrule.message.trigger_unknown", id));
            return 0;
        }
        String skipped = describeSkipped(result);
        if (result.fired() == 0) {
            context.getSource().sendFailure(Messages.component("skyrule.message.trigger_none", id, target, skipped));
            return 0;
        }
        String suffix = skipped.isEmpty() ? "" : "; " + skipped;
        context.getSource().sendSuccess(() -> Messages.component("skyrule.message.trigger_fired", id, target,
                result.fired(), suffix), false);
        return result.fired();
    }

    private static String describeSkipped(RuleRegistry.DispatchResult result) {
        List<String> parts = new ArrayList<>();
        if (result.conditionsFailed() > 0) {
            parts.add(Messages.tr("skyrule.skip.conditions", result.conditionsFailed()));
        }
        if (result.cooldown() > 0) {
            parts.add(Messages.tr("skyrule.skip.cooldown", result.cooldown()));
        }
        if (result.disabled() > 0) {
            parts.add(Messages.tr("skyrule.skip.disabled", result.disabled()));
        }
        return String.join(", ", parts);
    }

    private static String describeClaim(Claim claim, long now) {
        StringBuilder out = new StringBuilder();
        out.append(weatherName(claim.weather)).append(", ")
                .append(Messages.tr("skyrule.claim.priority", claim.priority)).append(", ")
                .append(Messages.tr("skyrule.claim.left", remaining(claim, now))).append(", ")
                .append(Messages.tr("skyrule.claim.from", claim.source));
        if (claim.id != null) {
            out.append(Messages.tr("skyrule.claim.id", claim.id));
        }
        if (claim.declarative) {
            out.append(Messages.tr("skyrule.claim.default"));
        }
        return out.toString();
    }

    private static int status(CommandContext<CommandSourceStack> context, ResourceLocation dimension) throws CommandSyntaxException {
        WeatherEngine engine = engine();
        SkyrulePlatform platform = dev.delesk1jx.skyrule.platform.Platform.get();
        long now = engine.gameTime();
        StringBuilder out = new StringBuilder();
        WeatherType current = engine.currentWeather(dimension);
        ServerLevel level = context.getSource().getServer().getLevel(WeatherEngine.dimensionKey(dimension));
        String state;
        if (level == null) {
            state = Messages.tr("skyrule.status.not_loaded");
        } else {
            state = Messages.tr("skyrule.status.server_state", platform.isRaining(level), platform.isThundering(level),
                    String.format(Locale.ROOT, "%.2f", platform.rainLevel(level)),
                    String.format(Locale.ROOT, "%.2f", platform.thunderLevel(level)));
        }
        out.append(Messages.tr("skyrule.status.weather", dimension, weatherName(current), state));

        List<Claim> dimensionClaims = engine.claimsFor(Scope.DIMENSION, dimension, null, now);
        out.append('\n').append(dimensionClaims.isEmpty()
                ? Messages.tr("skyrule.status.dimension_rules_none")
                : Messages.tr("skyrule.status.dimension_rules"));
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
            out.append('\n').append(Messages.tr("skyrule.status.personal_disabled"));
        }

        String text = out.toString();
        context.getSource().sendSuccess(() -> Component.literal(text), false);
        return 1;
    }

    private static int rules(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        WeatherEngine engine = engine();
        StringBuilder out = new StringBuilder();
        out.append(Messages.tr("skyrule.rules.header", engine.registry().rules().size(),
                engine.registry().defaults().size(), engine.registry().warnings().size()));
        for (RegisteredRule rule : engine.registry().rules()) {
            out.append('\n').append("  ").append(rule.source).append(" -> ").append(rule.trigger.id());
            if (rule.filter != null) {
                out.append(" [").append(rule.filter).append("]");
            }
            if (rule.trigger == GameEvent.Type.INTERVAL) {
                out.append(Messages.tr("skyrule.rules.rule_interval", DurationParser.formatTicks(rule.intervalTicks)));
            }
            if (rule.isDisabled()) {
                out.append(Messages.tr("skyrule.rules.rule_disabled"));
            }
        }
        for (var spec : engine.registry().defaults()) {
            out.append('\n').append(Messages.tr("skyrule.rules.default", spec.dimension(),
                    weatherName(spec.weather()), spec.source()));
        }
        for (String warning : engine.registry().warnings()) {
            out.append('\n').append(Messages.tr("skyrule.rules.warning", warning));
        }
        if (!SkyruleRuntime.lastReloadWarnings().isEmpty()) {
            out.append('\n').append(Messages.tr("skyrule.rules.rejected_header"));
            for (String warning : SkyruleRuntime.lastReloadWarnings()) {
                out.append('\n').append(Messages.tr("skyrule.rules.rejected", warning));
            }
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
        context.getSource().sendSuccess(() -> Messages.component("skyrule.message.reload_started"), false);
        return 1;
    }

    private static int forecast(CommandContext<CommandSourceStack> context, ResourceLocation dimension) throws CommandSyntaxException {
        WeatherEngine engine = engine();
        long now = engine.gameTime();
        List<ForecastEntry> entries = engine.forecast(dimension, 12);
        StringBuilder out = new StringBuilder(Messages.tr("skyrule.forecast.header", dimension));
        for (ForecastEntry entry : entries) {
            String when = entry.time() <= now
                    ? Messages.tr("skyrule.forecast.now")
                    : Messages.tr("skyrule.forecast.in", DurationParser.formatTicks(entry.time() - now));
            String what;
            if (entry.vanilla()) {
                what = Messages.tr("skyrule.forecast.vanilla");
            } else {
                String approximate = entry.approximate() ? Messages.tr("skyrule.forecast.approx") : "";
                what = Messages.tr("skyrule.forecast.source", weatherName(entry.weather()), entry.priority(),
                        entry.source(), approximate);
            }
            out.append('\n').append(Messages.tr("skyrule.forecast.line", when, what));
        }
        out.append('\n').append(Messages.tr("skyrule.forecast.footer"));
        String text = out.toString();
        context.getSource().sendSuccess(() -> Component.literal(text), false);
        return 1;
    }

    private static int explain(CommandContext<CommandSourceStack> context, @Nullable ServerPlayer target) throws CommandSyntaxException {
        WeatherEngine engine = engine();
        long now = engine.gameTime();
        ResourceLocation dimension;
        StringBuilder out = new StringBuilder();
        List<Claim> personalClaims = List.of();
        Claim personalWinner = null;
        if (target != null) {
            dimension = target.level().dimension().location();
            out.append(Messages.tr("skyrule.explain.header_player", target.getScoreboardName(), dimension,
                    weatherName(engine.weatherForPlayer(target))));
            personalClaims = engine.claimsFor(Scope.PLAYER, null, target.getUUID(), now);
            if (engine.personalWeatherEnabled() && !personalClaims.isEmpty()) {
                personalWinner = personalClaims.get(0);
            }
        } else {
            ServerPlayer sender = context.getSource().getPlayer();
            dimension = sender != null ? sender.level().dimension().location() : WeatherEngine.OVERWORLD;
            out.append(Messages.tr("skyrule.explain.header_dimension", dimension,
                    weatherName(engine.currentWeather(dimension))));
        }
        List<Claim> dimensionClaims = engine.claimsFor(Scope.DIMENSION, dimension, null, now);
        Claim active;
        if (personalWinner != null) {
            active = personalWinner;
        } else if (!dimensionClaims.isEmpty()) {
            active = dimensionClaims.get(0);
        } else {
            active = null;
        }
        if (active != null) {
            out.append('\n').append(Messages.tr("skyrule.explain.active", describeClaim(active, now)));
        } else {
            out.append('\n').append(Messages.tr("skyrule.explain.vanilla"));
        }

        if (target != null) {
            out.append('\n').append(Messages.tr("skyrule.explain.personal_rules"));
            if (personalClaims.isEmpty()) {
                out.append('\n').append(Messages.tr("skyrule.explain.none"));
            } else {
                for (Claim claim : personalClaims) {
                    out.append('\n').append("  ").append(describeClaim(claim, now));
                }
                if (!engine.personalWeatherEnabled()) {
                    out.append('\n').append(Messages.tr("skyrule.explain.personal_disabled"));
                }
            }
        }
        out.append('\n').append(Messages.tr("skyrule.explain.dimension_rules"));
        if (dimensionClaims.isEmpty()) {
            out.append('\n').append(Messages.tr("skyrule.explain.none"));
        } else {
            for (Claim claim : dimensionClaims) {
                out.append('\n').append("  ").append(describeClaim(claim, now));
            }
        }

        if (active != null) {
            boolean shownNext = false;
            if (active == personalWinner) {
                if (personalClaims.size() > 1) {
                    Claim next = personalClaims.get(1);
                    out.append('\n').append(Messages.tr("skyrule.explain.next_rule", weatherName(next.weather),
                            next.priority, next.source));
                    shownNext = true;
                } else if (!dimensionClaims.isEmpty()) {
                    Claim next = dimensionClaims.get(0);
                    out.append('\n').append(Messages.tr("skyrule.explain.next_rule", weatherName(next.weather),
                            next.priority, next.source));
                    shownNext = true;
                }
            } else {
                List<ForecastEntry> forecast = engine.forecast(dimension, 1);
                if (forecast.size() > 1) {
                    ForecastEntry next = forecast.get(1);
                    if (next.vanilla()) {
                        out.append('\n').append(Messages.tr("skyrule.explain.next_vanilla"));
                    } else {
                        out.append('\n').append(Messages.tr("skyrule.explain.next_rule", weatherName(next.weather()),
                                next.priority(), next.source()));
                    }
                    shownNext = true;
                }
            }
            if (!shownNext) {
                out.append('\n').append(Messages.tr("skyrule.explain.next_vanilla"));
            }
        }
        int suppressed = active == null ? 0 : (active == personalWinner
                ? personalClaims.size() - 1 : dimensionClaims.size() - 1);
        out.append('\n').append(Messages.tr("skyrule.explain.suppressed", suppressed));
        String text = out.toString();
        context.getSource().sendSuccess(() -> Component.literal(text), false);
        return 1;
    }

    private static int validate(CommandContext<CommandSourceStack> context) {
        MinecraftServer server = context.getSource().getServer();
        SkyruleValidator.Result result = SkyruleValidator.validate(server);
        StringBuilder out = new StringBuilder(Messages.tr("skyrule.validate.header"));
        out.append('\n').append(Messages.tr("skyrule.validate.rules", result.rules(), result.defaults()));
        out.append('\n').append(Messages.tr("skyrule.validate.scripts", result.scripts(), result.handlers()));
        out.append('\n').append(Messages.tr("skyrule.validate.warnings", result.warnings().size()));
        for (String warning : result.warnings()) {
            out.append('\n').append(Messages.tr("skyrule.validate.warning", warning));
        }
        out.append('\n').append(Messages.tr("skyrule.validate.errors", result.errors().size()));
        for (String error : result.errors()) {
            out.append('\n').append(Messages.tr("skyrule.validate.error", error));
        }
        out.append('\n').append(Messages.tr(result.ok() ? "skyrule.validate.ok" : "skyrule.validate.failed"));
        String text = out.toString();
        context.getSource().sendSuccess(() -> Component.literal(text), false);
        return result.ok() ? 1 : 0;
    }
}
