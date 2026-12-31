package dev.delesk1jx.skyrule.script;

import dev.delesk1jx.skyrule.Skyrule;
import dev.delesk1jx.skyrule.SkyruleRuntime;
import dev.delesk1jx.skyrule.platform.Platform;
import dev.delesk1jx.skyrule.core.Claim;
import dev.delesk1jx.skyrule.core.Conditions;
import dev.delesk1jx.skyrule.core.DefaultSpec;
import dev.delesk1jx.skyrule.core.DurationParser;
import dev.delesk1jx.skyrule.core.GameEvent;
import dev.delesk1jx.skyrule.core.RegisteredRule;
import dev.delesk1jx.skyrule.core.ResourceIds;
import dev.delesk1jx.skyrule.core.RuleRegistry;
import dev.delesk1jx.skyrule.core.Scope;
import dev.delesk1jx.skyrule.core.WeatherEngine;
import dev.delesk1jx.skyrule.core.WeatherType;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;
import org.mozilla.javascript.BaseFunction;
import org.mozilla.javascript.ClassShutter;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.ContextFactory;
import org.mozilla.javascript.Function;
import org.mozilla.javascript.RhinoException;
import org.mozilla.javascript.ScriptRuntime;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.ScriptableObject;
import org.mozilla.javascript.Undefined;
import org.mozilla.javascript.WrappedException;

/**
 * Loads server-side scripts and invokes their event handlers. Scripts only see the API objects built here;
 * Java classes, files and the network are not reachable from JavaScript.
 */
public final class ScriptManager {
    private static final Object LIMIT_KEY = new Object();
    private static final int OBSERVER_THRESHOLD = 10_000;
    private static final String[] REMOVED_GLOBALS = {
            "Packages", "java", "javax", "org", "com", "edu", "net", "JavaAdapter", "JavaImporter",
            "load", "loadWithNewGlobal", "quit", "exit", "spawn", "sync", "print", "arguments"
    };

    private final MinecraftServer server;
    private final Path scriptsDir;
    private final SandboxContextFactory contextFactory = new SandboxContextFactory();
    private final List<ScriptFile> scripts = new ArrayList<>();
    private final List<Runnable> deferredOps = new ArrayList<>();
    private boolean loading;
    private boolean dryRun;

    public record ScriptValidation(int validScripts, int handlers, List<String> errors) {
    }

    public ScriptManager(MinecraftServer server) {
        this.server = server;
        this.scriptsDir = Platform.get().configDirectory().resolve("skyrule").resolve("scripts");
    }

    public Path scriptsDir() {
        return this.scriptsDir;
    }

    /**
     * Reloads every script into the given registry. A script that fails while loading leaves no handlers behind.
     */
    /** Loads every script into the given registry. Returns false when at least one script failed to load. */
    public boolean reload(RuleRegistry registry) {
        this.scripts.clear();
        this.deferredOps.clear();
        this.loading = false;
        try {
            boolean freshFolder = Files.notExists(this.scriptsDir);
            Files.createDirectories(this.scriptsDir);
            if (freshFolder) {
                this.writeExampleIfMissing();
            }
        } catch (IOException exception) {
            registry.addWarning("Could not create the scripts folder " + this.scriptsDir + ": " + exception.getMessage());
            return false;
        }

        List<Path> files = this.listScripts(registry);
        if (files == null) {
            return false;
        }

        boolean ok = true;
        for (Path file : files) {
            if (!this.loadScript(file, registry, false)) {
                ok = false;
            }
        }
        if (!this.scripts.isEmpty()) {
            Skyrule.LOGGER.info("[Skyrule] Loaded {} script(s)", this.scripts.size());
        }
        return ok;
    }

    private List<Path> listScripts(RuleRegistry registry) {
        List<Path> files = new ArrayList<>();
        try (Stream<Path> stream = Files.list(this.scriptsDir)) {
            stream.filter(path -> Files.isRegularFile(path) && path.getFileName().toString().endsWith(".js"))
                    .sorted(Comparator.comparing(path -> path.getFileName().toString()))
                    .forEach(files::add);
        } catch (IOException exception) {
            if (registry != null) {
                registry.addWarning("Could not list scripts in " + this.scriptsDir + ": " + exception.getMessage());
            }
            return null;
        }
        return files;
    }

    /** Checks every script without registering handlers or changing the weather. */
    public ScriptValidation validate() {
        List<String> errors = new ArrayList<>();
        if (!Files.isDirectory(this.scriptsDir)) {
            return new ScriptValidation(0, 0, errors);
        }
        List<Path> files = this.listScripts(null);
        if (files == null) {
            errors.add("Could not read the scripts folder " + this.scriptsDir);
            return new ScriptValidation(0, 0, errors);
        }
        int valid = 0;
        int handlers = 0;
        for (Path file : files) {
            RuleRegistry scratch = new RuleRegistry();
            if (this.loadScript(file, scratch, true)) {
                valid++;
                handlers += scratch.rules().size();
            } else {
                errors.addAll(scratch.warnings());
            }
        }
        return new ScriptValidation(valid, handlers, errors);
    }

    /** Applies top-level weather calls collected while scripts were loading. */
    public void applyDeferred() {
        List<Runnable> ops = new ArrayList<>(this.deferredOps);
        this.deferredOps.clear();
        for (Runnable op : ops) {
            try {
                op.run();
            } catch (RuntimeException exception) {
                Skyrule.LOGGER.error("[Skyrule] Deferred script action failed: {}", exception.toString());
            }
        }
    }

    public void discardDeferred() {
        this.deferredOps.clear();
    }

    private void writeExampleIfMissing() throws IOException {
        Path example = this.scriptsDir.resolve("example.js");
        if (Files.exists(example)) {
            return;
        }
        try (InputStream in = ScriptManager.class.getResourceAsStream("/skyrule-example.js")) {
            if (in != null) {
                Files.copy(in, example, StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }

    private boolean loadScript(Path file, RuleRegistry registry, boolean validateOnly) {
        String fileName = file.getFileName().toString();
        RuleRegistry staged = new RuleRegistry();
        Context cx = this.contextFactory.enterContext();
        boolean previousLoading = this.loading;
        boolean previousDryRun = this.dryRun;
        try {
            this.setupContext(cx);
            Scriptable scope = cx.initStandardObjects();
            for (String name : REMOVED_GLOBALS) {
                scope.delete(name);
            }
            ScriptFile script = new ScriptFile(fileName, scope, validateOnly);
            this.bind(script, scope, staged, cx);

            ScriptLimit limit = new ScriptLimit(Platform.get().scriptLoadInstructionLimit());
            cx.putThreadLocal(LIMIT_KEY, limit);
            this.loading = !validateOnly;
            this.dryRun = validateOnly;
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                cx.evaluateReader(scope, reader, fileName, 1, null);
            } finally {
                this.loading = false;
            }
            script.currentSource = script.loadSource;

            if (!validateOnly) {
                this.scripts.add(script);
            }
            for (RegisteredRule rule : staged.rules()) {
                registry.addRule(rule);
            }
            for (DefaultSpec spec : staged.defaults()) {
                registry.addDefault(spec);
            }
            return true;
        } catch (Throwable throwable) {
            if (isFatal(throwable)) {
                throw (Error) unwrapFatal(throwable);
            }
            registry.addWarning("Script " + fileName + " failed to load: " + describe(throwable));
            return false;
        } finally {
            this.loading = previousLoading;
            this.dryRun = previousDryRun;
            cx.removeThreadLocal(LIMIT_KEY);
            Context.exit();
        }
    }

    private void setupContext(Context cx) {
        cx.setLanguageVersion(Context.VERSION_ES6);
        cx.setInterpretedMode(true);
        cx.setInstructionObserverThreshold(OBSERVER_THRESHOLD);
        cx.setClassShutter((ClassShutter) className -> false);
        cx.setMaximumInterpreterStackDepth(Platform.get().scriptMaxCallDepth());
    }

    private void bind(ScriptFile script, Scriptable scope, RuleRegistry registry, Context cx) {
        Scriptable weather = cx.newObject(scope);
        put(weather, "set", (BaseFunction) new BaseFunction() {
            @Override
            public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                WeatherType type = weatherArg(args, 1, "Weather.set");
                ResourceLocation dimension = dimensionArg(args, 0, "Weather.set");
                Options options = options(args, 2);
                String source = script.currentSource;
                runOrDefer(script, "Weather.set", engine ->
                        engine.addClaim(source, Scope.DIMENSION, dimension, null, type, options.duration,
                                options.priority, false, options.id, options.transitionTicks));
                return Undefined.instance;
            }
        });
        put(weather, "setForPlayer", (BaseFunction) new BaseFunction() {
            @Override
            public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                ServerPlayer player = playerArg(args, 0, "Weather.setForPlayer");
                WeatherType type = weatherArg(args, 1, "Weather.setForPlayer");
                Options options = options(args, 2);
                if (!script.dryRun && !Platform.get().personalWeather()) {
                    throw error("Weather.setForPlayer: personal weather is disabled in the server config");
                }
                String source = script.currentSource;
                ResourceLocation dimension = player.level().dimension().location();
                UUID uuid = player.getUUID();
                runOrDefer(script, "Weather.setForPlayer", engine ->
                        engine.addClaim(source, Scope.PLAYER, dimension, uuid, type, options.duration,
                                options.priority, false, options.id, options.transitionTicks));
                return Undefined.instance;
            }
        });
        put(weather, "default", (BaseFunction) new BaseFunction() {
            @Override
            public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                ResourceLocation dimension = dimensionArg(args, 0, "Weather.default");
                WeatherType type = weatherArg(args, 1, "Weather.default");
                registry.addDefault(new DefaultSpec(script.currentSource, dimension, type));
                return Undefined.instance;
            }
        });
        put(weather, "cancelAll", (BaseFunction) new BaseFunction() {
            @Override
            public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                ResourceLocation dimension = dimensionArg(args, 0, "Weather.cancelAll");
                runOrDefer(script, "Weather.cancelAll", engine -> engine.cancelDimensionClaims(dimension, false));
                return Undefined.instance;
            }
        });
        put(weather, "cancelPlayer", (BaseFunction) new BaseFunction() {
            @Override
            public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                ServerPlayer player = playerArg(args, 0, "Weather.cancelPlayer");
                UUID uuid = player.getUUID();
                runOrDefer(script, "Weather.cancelPlayer", engine -> engine.cancelPlayerClaims(uuid));
                return Undefined.instance;
            }
        });
        put(weather, "get", (BaseFunction) new BaseFunction() {
            @Override
            public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                ResourceLocation dimension = dimensionArg(args, 0, "Weather.get");
                WeatherEngine engine = SkyruleRuntime.engine();
                return engine == null ? WeatherType.CLEAR.id() : engine.currentWeather(dimension).id();
            }
        });
        put(weather, "getForPlayer", (BaseFunction) new BaseFunction() {
            @Override
            public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                ServerPlayer player = playerArg(args, 0, "Weather.getForPlayer");
                WeatherEngine engine = SkyruleRuntime.engine();
                return engine == null ? WeatherType.CLEAR.id() : engine.weatherForPlayer(player).id();
            }
        });
        put(weather, "isRaining", (BaseFunction) new BaseFunction() {
            @Override
            public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                ResourceLocation dimension = dimensionArg(args, 0, "Weather.isRaining");
                WeatherEngine engine = SkyruleRuntime.engine();
                return engine != null && engine.currentWeather(dimension).raining();
            }
        });
        put(weather, "isThundering", (BaseFunction) new BaseFunction() {
            @Override
            public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                ResourceLocation dimension = dimensionArg(args, 0, "Weather.isThundering");
                WeatherEngine engine = SkyruleRuntime.engine();
                return engine != null && engine.currentWeather(dimension).thundering();
            }
        });
        put(weather, "getRemaining", (BaseFunction) new BaseFunction() {
            @Override
            public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                ResourceLocation dimension = dimensionArg(args, 0, "Weather.getRemaining");
                WeatherEngine engine = SkyruleRuntime.engine();
                if (engine == null) {
                    return 0;
                }
                Claim winner = engine.winner(Scope.DIMENSION, dimension, null);
                if (winner == null) {
                    return 0;
                }
                if (winner.expiresAt < 0L) {
                    return -1;
                }
                return secondsLeft(winner.expiresAt, engine.gameTime());
            }
        });
        put(weather, "getClaims", (BaseFunction) new BaseFunction() {
            @Override
            public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                ResourceLocation dimension = dimensionArg(args, 0, "Weather.getClaims");
                WeatherEngine engine = SkyruleRuntime.engine();
                if (engine == null) {
                    return cx.newArray(scope, 0);
                }
                long now = engine.gameTime();
                List<Claim> claims = engine.claimsFor(Scope.DIMENSION, dimension, null, now);
                Object[] items = new Object[claims.size()];
                for (int i = 0; i < claims.size(); i++) {
                    Claim claim = claims.get(i);
                    Scriptable object = cx.newObject(scope);
                    ScriptManager.put(object, "source", claim.source);
                    ScriptManager.put(object, "weather", claim.weather.id());
                    ScriptManager.put(object, "priority", claim.priority);
                    ScriptManager.put(object, "remaining", claim.expiresAt < 0L ? -1 : secondsLeft(claim.expiresAt, now));
                    ScriptManager.put(object, "id", claim.id);
                    ScriptManager.put(object, "declarative", claim.declarative);
                    items[i] = object;
                }
                return cx.newArray(scope, items);
            }
        });
        put(weather, "cancelBySource", (BaseFunction) new BaseFunction() {
            @Override
            public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                if (args.length < 1) {
                    throw error("Weather.cancelBySource needs a source");
                }
                String source = stringArg(args[0], "Weather.cancelBySource source").trim();
                if (source.isEmpty()) {
                    throw error("Weather.cancelBySource source must not be empty");
                }
                if (script.dryRun) {
                    return 0;
                }
                if (loading) {
                    deferredOps.add(() -> {
                        WeatherEngine current = SkyruleRuntime.engine();
                        if (current != null) {
                            current.cancelClaimsBySource(source);
                        }
                    });
                    return 0;
                }
                return engine("Weather.cancelBySource").cancelClaimsBySource(source);
            }
        });
        put(weather, "cancelById", (BaseFunction) new BaseFunction() {
            @Override
            public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                if (args.length < 1) {
                    throw error("Weather.cancelById needs an id");
                }
                String id = stringArg(args[0], "Weather.cancelById id").trim();
                if (id.isEmpty()) {
                    throw error("Weather.cancelById id must not be empty");
                }
                if (script.dryRun) {
                    return 0;
                }
                if (loading) {
                    deferredOps.add(() -> {
                        WeatherEngine current = SkyruleRuntime.engine();
                        if (current != null) {
                            current.cancelClaimsById(id);
                        }
                    });
                    return 0;
                }
                return engine("Weather.cancelById").cancelClaimsById(id);
            }
        });
        put(weather, "lightning", (BaseFunction) new BaseFunction() {
            @Override
            public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                if (args.length < 1 || args.length > 2) {
                    throw error("Weather.lightning(player, options?) needs a player and optional options");
                }
                ServerPlayer player = playerArg(args, 0, "Weather.lightning");
                boolean damage = lightningDamage(args, 1, "Weather.lightning");
                ResourceLocation dimension = player.level().dimension().location();
                double x = player.getX();
                double y = player.getY();
                double z = player.getZ();
                runOrDefer(script, "Weather.lightning", engine -> engine.strikeLightning(dimension, x, y, z, damage));
                return Undefined.instance;
            }
        });
        put(weather, "lightningAt", (BaseFunction) new BaseFunction() {
            @Override
            public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                if (args.length < 4 || args.length > 5) {
                    throw error("Weather.lightningAt(dimension, x, y, z, options?) needs a dimension, three coordinates and optional options");
                }
                ResourceLocation dimension = dimensionArg(args, 0, "Weather.lightningAt");
                double x = coordinateArg(args[1], "Weather.lightningAt x");
                double y = coordinateArg(args[2], "Weather.lightningAt y");
                double z = coordinateArg(args[3], "Weather.lightningAt z");
                boolean damage = lightningDamage(args, 4, "Weather.lightningAt");
                runOrDefer(script, "Weather.lightningAt", engine -> engine.strikeLightning(dimension, x, y, z, damage));
                return Undefined.instance;
            }
        });
        put(scope, "Weather", weather);

        Scriptable playerEvents = cx.newObject(scope);
        addEvent(playerEvents, "PlayerEvents", "advancement", GameEvent.Type.ADVANCEMENT, FilterKind.RESOURCE_ID, script, registry);
        addEvent(playerEvents, "PlayerEvents", "death", GameEvent.Type.DEATH, FilterKind.NONE, script, registry);
        addEvent(playerEvents, "PlayerEvents", "respawn", GameEvent.Type.RESPAWN, FilterKind.NONE, script, registry);
        addEvent(playerEvents, "PlayerEvents", "join", GameEvent.Type.JOIN, FilterKind.NONE, script, registry);
        addEvent(playerEvents, "PlayerEvents", "sleep", GameEvent.Type.SLEEP, FilterKind.NONE, script, registry);
        addEvent(playerEvents, "PlayerEvents", "dimensionChange", GameEvent.Type.DIMENSION_CHANGE, FilterKind.NONE, script, registry);
        addEvent(playerEvents, "PlayerEvents", "biomeChange", GameEvent.Type.BIOME_CHANGE, FilterKind.NONE, script, registry);
        addEvent(playerEvents, "PlayerEvents", "blockBreak", GameEvent.Type.BLOCK_BREAK, FilterKind.RESOURCE_ID, script, registry);
        addEvent(playerEvents, "PlayerEvents", "itemUse", GameEvent.Type.ITEM_USE, FilterKind.RESOURCE_ID, script, registry);
        put(scope, "PlayerEvents", playerEvents);

        Scriptable mobEvents = cx.newObject(scope);
        addEvent(mobEvents, "MobEvents", "bossSpawn", GameEvent.Type.BOSS_SPAWN, FilterKind.RESOURCE_ID, script, registry);
        addEvent(mobEvents, "MobEvents", "bossDeath", GameEvent.Type.BOSS_DEATH, FilterKind.RESOURCE_ID, script, registry);
        addEvent(mobEvents, "MobEvents", "playerKill", GameEvent.Type.PLAYER_KILL, FilterKind.PLAYER_NAME, script, registry);
        addEvent(mobEvents, "MobEvents", "mobKill", GameEvent.Type.MOB_KILL, FilterKind.RESOURCE_ID, script, registry);
        put(scope, "MobEvents", mobEvents);

        Scriptable worldEvents = cx.newObject(scope);
        addEvent(worldEvents, "WorldEvents", "sunrise", GameEvent.Type.SUNRISE, FilterKind.NONE, script, registry);
        addEvent(worldEvents, "WorldEvents", "sunset", GameEvent.Type.SUNSET, FilterKind.NONE, script, registry);
        addEvent(worldEvents, "WorldEvents", "fullMoon", GameEvent.Type.FULL_MOON, FilterKind.NONE, script, registry);
        addEvent(worldEvents, "WorldEvents", "serverStart", GameEvent.Type.SERVER_START, FilterKind.NONE, script, registry);
        put(scope, "WorldEvents", worldEvents);

        Scriptable weatherEvents = cx.newObject(scope);
        addEvent(weatherEvents, "WeatherEvents", "weatherStart", GameEvent.Type.WEATHER_START, FilterKind.WEATHER, script, registry);
        addEvent(weatherEvents, "WeatherEvents", "weatherEnd", GameEvent.Type.WEATHER_END, FilterKind.WEATHER, script, registry);
        put(weatherEvents, "interval", (BaseFunction) new BaseFunction() {
            @Override
            public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                if (args.length != 2 || !(args[1] instanceof Function function)) {
                    throw error("WeatherEvents.interval(duration, handler) needs a duration and a function");
                }
                long ticks = durationArg(args[0], "WeatherEvents.interval");
                if (ticks < 1L || ticks > Integer.MAX_VALUE) {
                    throw error("WeatherEvents.interval duration must be at least one tick and fit in an integer");
                }
                addScriptRule(registry, script, GameEvent.Type.INTERVAL, null, (int) ticks, function);
                return Undefined.instance;
            }
        });
        put(weatherEvents, "command", (BaseFunction) new BaseFunction() {
            @Override
            public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                if (args.length != 2 || !(args[1] instanceof Function function)) {
                    throw error("WeatherEvents.command(id, handler) needs an id and a function");
                }
                String id = stringArg(args[0], "WeatherEvents.command id");
                if (id.isBlank() || id.contains(" ")) {
                    throw error("WeatherEvents.command id must be non-empty and contain no spaces");
                }
                addScriptRule(registry, script, GameEvent.Type.COMMAND, id, 0, function);
                return Undefined.instance;
            }
        });
        put(scope, "WeatherEvents", weatherEvents);

        Scriptable console = cx.newObject(scope);
        put(console, "log", consoleFunction(script, "info"));
        put(console, "info", consoleFunction(script, "info"));
        put(console, "warn", consoleFunction(script, "warn"));
        put(console, "error", consoleFunction(script, "error"));
        put(scope, "console", console);

        Scriptable server = cx.newObject(scope);
        put(server, "command", (BaseFunction) new BaseFunction() {
            @Override
            public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                if (args.length != 1) {
                    throw error("Server.command(command) needs a command string");
                }
                String command = commandArg(args[0], "Server.command command");
                runCommandOrDefer(script, "Server.command", null, false, command);
                return Undefined.instance;
            }
        });
        put(server, "commandAs", (BaseFunction) new BaseFunction() {
            @Override
            public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                if (args.length != 2) {
                    throw error("Server.commandAs(player, command) needs a player and a command string");
                }
                ServerPlayer player = playerArg(args, 0, "Server.commandAs");
                String command = commandArg(args[1], "Server.commandAs command");
                runCommandOrDefer(script, "Server.commandAs", player, true, command);
                return Undefined.instance;
            }
        });
        put(scope, "Server", server);
    }

    private void addEvent(Scriptable target, String objectName, String method, GameEvent.Type type, FilterKind filterKind,
                          ScriptFile script, RuleRegistry registry) {
        String where = objectName + "." + method;
        put(target, method, (BaseFunction) new BaseFunction() {
            @Override
            public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                String filter = null;
                Function function;
                if (args.length == 1 && args[0] instanceof Function fn) {
                    function = fn;
                } else if (filterKind != FilterKind.NONE && args.length == 2 && args[0] instanceof CharSequence id
                        && args[1] instanceof Function fn) {
                    filter = parseEventFilter(id.toString(), filterKind, where);
                    function = fn;
                } else {
                    throw error(filterKind == FilterKind.NONE
                            ? where + " expects (handler)"
                            : where + " expects (handler) or (" + filterKind.hint + ", handler)");
                }
                addScriptRule(registry, script, type, filter, 0, function);
                return Undefined.instance;
            }
        });
    }

    private static String parseEventFilter(String raw, FilterKind kind, String where) {
        String value = raw.trim();
        if (kind == FilterKind.RESOURCE_ID) {
            ResourceLocation parsed = ResourceIds.tryParse(value);
            if (parsed == null) {
                throw error(where + " got an invalid id \"" + raw + "\"");
            }
            return parsed.toString();
        }
        if (kind == FilterKind.PLAYER_NAME) {
            if (value.isEmpty()) {
                throw error(where + " got an empty player name");
            }
            return value;
        }
        if (kind == FilterKind.WEATHER) {
            WeatherType weather = WeatherType.parse(value);
            if (weather == null || weather == WeatherType.CLEAR) {
                throw error(where + " weather must be \"rain\" or \"thunder\"");
            }
            return weather.id();
        }
        return null;
    }

    private enum FilterKind {
        NONE(null),
        RESOURCE_ID("id"),
        PLAYER_NAME("playerName"),
        WEATHER("weather");

        final String hint;

        FilterKind(String hint) {
            this.hint = hint;
        }
    }

    private void addScriptRule(RuleRegistry registry, ScriptFile script, GameEvent.Type type, @Nullable String filter,
                               int intervalTicks, Function function) {
        String source = script.nextSource();
        RegisteredRule rule = new RegisteredRule(source, type, filter, intervalTicks, Conditions.NONE, 0L,
                (event, registered) -> this.invokeHandler(script, function, registered, event), null);
        registry.addRule(rule);
    }

    private void invokeHandler(ScriptFile script, Function function, RegisteredRule rule, GameEvent event) {
        Context cx = this.contextFactory.enterContext();
        String previousSource = script.currentSource;
        GameEvent previousEvent = script.currentEvent;
        boolean previousLoading = this.loading;
        boolean previousDryRun = this.dryRun;
        this.loading = false;
        this.dryRun = false;
        try {
            this.setupContext(cx);
            ScriptLimit limit = new ScriptLimit(Platform.get().scriptHandlerInstructionLimit());
            cx.putThreadLocal(LIMIT_KEY, limit);
            script.currentSource = rule.source;
            script.currentEvent = event;
            Scriptable eventObject = this.buildEventObject(cx, script.scope, event);
            function.call(cx, script.scope, script.scope, new Object[]{eventObject});
        } catch (Throwable throwable) {
            if (isFatal(throwable)) {
                throw (Error) unwrapFatal(throwable);
            }
            Skyrule.LOGGER.error("[Skyrule] Script {} failed in {}: {}", script.fileName, rule.source, describe(throwable));
            rule.noteError();
        } finally {
            script.currentSource = previousSource;
            script.currentEvent = previousEvent;
            this.loading = previousLoading;
            this.dryRun = previousDryRun;
            cx.removeThreadLocal(LIMIT_KEY);
            Context.exit();
        }
    }

    private void runCommandOrDefer(ScriptFile script, String where, @Nullable ServerPlayer player, boolean asPlayer,
                                   String command) {
        if (script.dryRun) {
            return;
        }
        if (!Platform.get().allowRuleCommands()) {
            throw error(where + ": command actions are disabled by allowRuleCommands in the server config");
        }
        GameEvent event = script.currentEvent;
        if (this.loading) {
            this.deferredOps.add(() -> {
                WeatherEngine current = SkyruleRuntime.engine();
                if (current == null) {
                    return;
                }
                ResourceLocation dimension = player != null ? player.level().dimension().location()
                        : event != null ? event.dimension : WeatherEngine.OVERWORLD;
                current.runCommand(player, dimension, command, asPlayer);
            });
            return;
        }
        ResourceLocation dimension = player != null ? player.level().dimension().location()
                : event != null ? event.dimension : WeatherEngine.OVERWORLD;
        engine(where).runCommand(player, dimension, command, asPlayer);
    }

    private void runOrDefer(ScriptFile script, String where, Consumer<WeatherEngine> action) {
        if (script.dryRun) {
            return;
        }
        if (this.loading) {
            this.deferredOps.add(() -> {
                WeatherEngine current = SkyruleRuntime.engine();
                if (current != null) {
                    action.accept(current);
                }
            });
            return;
        }
        action.accept(engine(where));
    }

    private static int secondsLeft(long expiresAt, long now) {
        return (int) Math.max(0L, (expiresAt - now + 19L) / 20L);
    }

    private Scriptable buildEventObject(Context cx, Scriptable scope, GameEvent event) {
        Scriptable object = cx.newObject(scope);
        put(object, "type", event.type.id());
        put(object, "id", event.id);
        put(object, "from", event.from);
        put(object, "to", event.to);
        put(object, "source", event.detail);
        put(object, "dimension", event.dimension.toString());
        put(object, "player", event.player == null ? null : this.playerObject(cx, scope, event.player));
        return object;
    }

    private Scriptable playerObject(Context cx, Scriptable scope, ServerPlayer player) {
        Scriptable object = cx.newObject(scope);
        put(object, "name", player.getScoreboardName());
        put(object, "uuid", player.getUUID().toString());
        put(object, "dimension", player.level().dimension().location().toString());
        put(object, "biome", player.serverLevel().getBiome(player.blockPosition()).unwrapKey()
                .map(key -> key.location().toString()).orElse(""));
        put(object, "x", player.getX());
        put(object, "y", player.getY());
        put(object, "z", player.getZ());
        String[] tags = player.getTags().toArray(new String[0]);
        Object[] jsTags = new Object[tags.length];
        System.arraycopy(tags, 0, jsTags, 0, tags.length);
        put(object, "tags", cx.newArray(scope, jsTags));
        return object;
    }

    private BaseFunction consoleFunction(ScriptFile script, String level) {
        return new BaseFunction() {
            @Override
            public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                StringBuilder message = new StringBuilder();
                for (int i = 0; i < args.length; i++) {
                    if (i > 0) {
                        message.append(' ');
                    }
                    message.append(Context.toString(args[i]));
                }
                switch (level) {
                    case "warn" -> Skyrule.LOGGER.warn("[Skyrule] [{}] {}", script.fileName, message);
                    case "error" -> Skyrule.LOGGER.error("[Skyrule] [{}] {}", script.fileName, message);
                    default -> Skyrule.LOGGER.info("[Skyrule] [{}] {}", script.fileName, message);
                }
                return Undefined.instance;
            }
        };
    }

    // ---------------------------------------------------------------------
    // Argument helpers
    // ---------------------------------------------------------------------

    private static void put(Scriptable target, String name, Object value) {
        ScriptableObject.putProperty(target, name, value);
    }

    private static WeatherEngine engine(String where) {
        WeatherEngine engine = SkyruleRuntime.engine();
        if (engine == null) {
            throw error(where + ": the server is not ready");
        }
        return engine;
    }

    private static String stringArg(Object value, String what) {
        if (value instanceof CharSequence text) {
            return text.toString();
        }
        throw error(what + " must be a string");
    }

    private static ResourceLocation dimensionArg(Object[] args, int index, String where) {
        if (index >= args.length) {
            throw error(where + " needs a dimension id");
        }
        ResourceLocation id = ResourceIds.tryParse(stringArg(args[index], where + " dimension"));
        if (id == null) {
            throw error(where + " got an invalid dimension id \"" + args[index] + "\"");
        }
        return id;
    }

    private static WeatherType weatherArg(Object[] args, int index, String where) {
        if (index >= args.length) {
            throw error(where + " needs a weather type: clear, rain or thunder");
        }
        WeatherType type = WeatherType.parse(stringArg(args[index], where + " weather"));
        if (type == null) {
            throw error(where + " got an unknown weather type \"" + args[index] + "\"; use clear, rain or thunder");
        }
        return type;
    }

    private ServerPlayer playerArg(Object[] args, int index, String where) {
        if (index >= args.length) {
            throw error(where + " needs a player");
        }
        ServerPlayer player = this.resolvePlayer(args[index]);
        if (player == null) {
            throw error(where + ": player is not online");
        }
        return player;
    }

    @Nullable
    private ServerPlayer resolvePlayer(Object value) {
        if (value instanceof CharSequence name) {
            return this.server.getPlayerList().getPlayerByName(name.toString());
        }
        if (value instanceof Scriptable object) {
            Object uuid = ScriptableObject.getProperty(object, "uuid");
            if (uuid instanceof CharSequence text) {
                try {
                    ServerPlayer byId = this.server.getPlayerList().getPlayer(UUID.fromString(text.toString()));
                    if (byId != null) {
                        return byId;
                    }
                } catch (IllegalArgumentException ignored) {
                    // fall through to the name
                }
            }
            Object name = ScriptableObject.getProperty(object, "name");
            if (name instanceof CharSequence text) {
                return this.server.getPlayerList().getPlayerByName(text.toString());
            }
        }
        return null;
    }

    private static String commandArg(Object value, String where) {
        String command = stringArg(value, where).trim();
        while (command.startsWith("/")) {
            command = command.substring(1).trim();
        }
        if (command.isEmpty()) {
            throw error(where + " must not be empty");
        }
        if (command.length() > 16000) {
            throw error(where + " is too long");
        }
        return command;
    }

    private static double coordinateArg(Object value, String where) {
        if (!(value instanceof Number number)) {
            throw error(where + " must be a number");
        }
        double coordinate = number.doubleValue();
        if (!Double.isFinite(coordinate) || Math.abs(coordinate) > 30_000_000.0) {
            throw error(where + " must be a finite coordinate between -30000000 and 30000000");
        }
        return coordinate;
    }

    private static boolean lightningDamage(Object[] args, int index, String where) {
        if (index >= args.length || args[index] == null || args[index] == Undefined.instance) {
            return true;
        }
        if (!(args[index] instanceof Scriptable object) || args[index] instanceof Function) {
            throw error(where + " options must be an object like { damage: false }");
        }
        Object raw = ScriptableObject.getProperty(object, "damage");
        if (raw == Scriptable.NOT_FOUND || raw == null || raw == Undefined.instance) {
            return true;
        }
        if (!(raw instanceof Boolean value)) {
            throw error(where + " damage must be true or false");
        }
        return value;
    }

    private static long durationArg(Object value, String where) {
        if (value instanceof Number number) {
            double seconds = number.doubleValue();
            if (!(seconds > 0.0) || Double.isInfinite(seconds) || seconds > 31_536_000.0) {
                throw error(where + ": duration must be a positive number of seconds");
            }
            return Math.max(1L, Math.round(seconds * 20.0));
        }
        if (value instanceof CharSequence text) {
            try {
                return DurationParser.parseTicks(text.toString());
            } catch (IllegalArgumentException exception) {
                throw error(where + ": " + exception.getMessage());
            }
        }
        throw error(where + ": duration must be a number of seconds or a string like \"5m\"");
    }

    private static Options options(Object[] args, int index) {
        if (index >= args.length || args[index] == null || args[index] == Undefined.instance) {
            return new Options(-1L, 0, null, 0L);
        }
        if (!(args[index] instanceof Scriptable object) || args[index] instanceof Function) {
            throw error("options must be an object like { duration: \"5m\", priority: 10 }");
        }

        long duration = -1L;
        Object rawDuration = ScriptableObject.getProperty(object, "duration");
        if (rawDuration != Scriptable.NOT_FOUND && rawDuration != null && rawDuration != Undefined.instance) {
            duration = durationArg(rawDuration, "duration");
            if (duration <= 0L) {
                duration = -1L;
            }
        }

        int priority = 0;
        Object rawPriority = ScriptableObject.getProperty(object, "priority");
        if (rawPriority != Scriptable.NOT_FOUND && rawPriority != null && rawPriority != Undefined.instance) {
            if (!(rawPriority instanceof Number number)) {
                throw error("priority must be a whole number");
            }
            double value = number.doubleValue();
            if (value != Math.rint(value) || value < Claim.MIN_PRIORITY || value > Claim.MAX_PRIORITY) {
                throw error("priority must be a whole number between " + Claim.MIN_PRIORITY + " and " + Claim.MAX_PRIORITY);
            }
            priority = (int) value;
        }

        String id = null;
        Object rawId = ScriptableObject.getProperty(object, "id");
        if (rawId != Scriptable.NOT_FOUND && rawId != null && rawId != Undefined.instance) {
            if (!(rawId instanceof CharSequence text)) {
                throw error("id must be a string");
            }
            id = text.toString().trim();
            if (id.isEmpty()) {
                throw error("id must not be empty");
            }
            if (id.length() > 128) {
                throw error("id must be at most 128 characters");
            }
        }

        long transitionTicks = 0L;
        Object rawTransition = ScriptableObject.getProperty(object, "transition");
        if (rawTransition != Scriptable.NOT_FOUND && rawTransition != null && rawTransition != Undefined.instance) {
            transitionTicks = transitionArg(rawTransition, "transition");
        }
        return new Options(duration, priority, id, transitionTicks);
    }

    private static long transitionArg(Object value, String where) {
        if (value instanceof Number number) {
            double seconds = number.doubleValue();
            if (!(seconds >= 0.0) || Double.isInfinite(seconds) || seconds > 31_536_000.0) {
                throw error(where + ": transition must be zero or a positive number of seconds");
            }
            return Math.max(1L, Math.round(seconds * 20.0));
        }
        if (value instanceof CharSequence text) {
            String trimmed = text.toString().trim();
            if (trimmed.equalsIgnoreCase("instant")) {
                return 1L;
            }
            try {
                long ticks = DurationParser.parseTicks(trimmed);
                if (ticks <= 0L) {
                    throw error(where + ": transition must be longer than zero; use \"instant\" for an instant change");
                }
                return ticks;
            } catch (IllegalArgumentException exception) {
                throw error(where + ": " + exception.getMessage());
            }
        }
        throw error(where + ": transition must be a number of seconds or a string like \"30s\"");
    }

    private static RhinoException error(String message) {
        return ScriptRuntime.constructError("Error", message);
    }

    private static String describe(Throwable throwable) {
        if (isLimit(throwable)) {
            return "stopped: instruction limit exceeded";
        }
        if (throwable instanceof StackOverflowError) {
            return "stopped: recursion is too deep";
        }
        Throwable current = throwable;
        while (current instanceof WrappedException && current.getCause() != null) {
            current = current.getCause();
        }
        if (current instanceof RhinoException rhino) {
            String source = rhino.sourceName();
            if (source != null && !source.isBlank()) {
                return source + ":" + rhino.lineNumber() + ": " + rhino.details();
            }
            return rhino.details();
        }
        return current.toString();
    }

    private static boolean isLimit(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            if (current instanceof ScriptLimitExceeded) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private static boolean isFatal(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            if (current instanceof VirtualMachineError && !(current instanceof StackOverflowError) && !(current instanceof ScriptLimitExceeded)) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private static Throwable unwrapFatal(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            if (current instanceof VirtualMachineError && !(current instanceof StackOverflowError) && !(current instanceof ScriptLimitExceeded)) {
                return current;
            }
            current = current.getCause();
        }
        return throwable;
    }

    private record Options(long duration, int priority, @Nullable String id, long transitionTicks) {
    }

    private static final class ScriptFile {
        final String fileName;
        final Scriptable scope;
        final boolean dryRun;
        final String loadSource;
        String currentSource;
        @Nullable
        GameEvent currentEvent;
        int counter;

        ScriptFile(String fileName, Scriptable scope, boolean dryRun) {
            this.fileName = fileName;
            this.scope = scope;
            this.dryRun = dryRun;
            this.loadSource = "script:" + fileName + "#load";
            this.currentSource = this.loadSource;
        }

        String nextSource() {
            this.counter++;
            return "script:" + this.fileName + "#" + this.counter;
        }
    }

    private static final class ScriptLimit {
        long used;
        final long max;

        ScriptLimit(long max) {
            this.max = max;
        }

        void add(int instructions) {
            if (this.max <= 0L) {
                return;
            }
            this.used += instructions;
            if (this.used > this.max) {
                throw new ScriptLimitExceeded();
            }
        }
    }

    private static final class ScriptLimitExceeded extends Error {
        ScriptLimitExceeded() {
            super("Skyrule script instruction limit exceeded", null, false, false);
        }
    }

    private static final class SandboxContextFactory extends ContextFactory {
        @Override
        protected boolean hasFeature(Context cx, int featureIndex) {
            if (featureIndex == Context.FEATURE_ENHANCED_JAVA_ACCESS) {
                return false;
            }
            return super.hasFeature(cx, featureIndex);
        }

        @Override
        protected void observeInstructionCount(Context cx, int instructionCount) {
            Object limit = cx.getThreadLocal(LIMIT_KEY);
            if (limit instanceof ScriptLimit scriptLimit) {
                scriptLimit.add(instructionCount);
            }
        }
    }
}
