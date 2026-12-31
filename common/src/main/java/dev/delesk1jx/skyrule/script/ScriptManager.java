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
    public void reload(RuleRegistry registry) {
        this.scripts.clear();
        try {
            boolean freshFolder = Files.notExists(this.scriptsDir);
            Files.createDirectories(this.scriptsDir);
            if (freshFolder) {
                this.writeExampleIfMissing();
            }
        } catch (IOException exception) {
            registry.addWarning("Could not create the scripts folder " + this.scriptsDir + ": " + exception.getMessage());
            return;
        }

        List<Path> files = new ArrayList<>();
        try (Stream<Path> stream = Files.list(this.scriptsDir)) {
            stream.filter(path -> Files.isRegularFile(path) && path.getFileName().toString().endsWith(".js"))
                    .sorted(Comparator.comparing(path -> path.getFileName().toString()))
                    .forEach(files::add);
        } catch (IOException exception) {
            registry.addWarning("Could not list scripts in " + this.scriptsDir + ": " + exception.getMessage());
            return;
        }

        for (Path file : files) {
            this.loadScript(file, registry);
        }
        if (!this.scripts.isEmpty()) {
            Skyrule.LOGGER.info("[Skyrule] Loaded {} script(s)", this.scripts.size());
        }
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

    private void loadScript(Path file, RuleRegistry registry) {
        String fileName = file.getFileName().toString();
        RuleRegistry staged = new RuleRegistry();
        Context cx = this.contextFactory.enterContext();
        ScriptFile script = null;
        try {
            this.setupContext(cx);
            Scriptable scope = cx.initStandardObjects();
            for (String name : REMOVED_GLOBALS) {
                scope.delete(name);
            }
            script = new ScriptFile(fileName, scope);
            this.bind(script, scope, staged, cx);

            ScriptLimit limit = new ScriptLimit(Platform.get().scriptLoadInstructionLimit());
            cx.putThreadLocal(LIMIT_KEY, limit);
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                cx.evaluateReader(scope, reader, fileName, 1, null);
            }
            script.currentSource = script.loadSource;

            this.scripts.add(script);
            for (RegisteredRule rule : staged.rules()) {
                registry.addRule(rule);
            }
            for (DefaultSpec spec : staged.defaults()) {
                registry.addDefault(spec);
            }
        } catch (Throwable throwable) {
            if (isFatal(throwable)) {
                throw (Error) unwrapFatal(throwable);
            }
            registry.addWarning("Script " + fileName + " failed to load: " + describe(throwable));
        } finally {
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
                WeatherEngine engine = engine("Weather.set");
                engine.addClaim(script.currentSource, Scope.DIMENSION, dimension, null, type, options.duration, options.priority, false);
                return Undefined.instance;
            }
        });
        put(weather, "setForPlayer", (BaseFunction) new BaseFunction() {
            @Override
            public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                ServerPlayer player = playerArg(args, 0, "Weather.setForPlayer");
                WeatherType type = weatherArg(args, 1, "Weather.setForPlayer");
                Options options = options(args, 2);
                WeatherEngine engine = engine("Weather.setForPlayer");
                if (!engine.personalWeatherEnabled()) {
                    throw error("Weather.setForPlayer: personal weather is disabled in the server config");
                }
                engine.addClaim(script.currentSource, Scope.PLAYER, player.level().dimension().location(), player.getUUID(),
                        type, options.duration, options.priority, false);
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
                engine("Weather.cancelAll").cancelDimensionClaims(dimension, false);
                return Undefined.instance;
            }
        });
        put(weather, "cancelPlayer", (BaseFunction) new BaseFunction() {
            @Override
            public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                ServerPlayer player = playerArg(args, 0, "Weather.cancelPlayer");
                engine("Weather.cancelPlayer").cancelPlayerClaims(player.getUUID());
                return Undefined.instance;
            }
        });
        put(scope, "Weather", weather);

        Scriptable playerEvents = cx.newObject(scope);
        addPlayerEvent(playerEvents, "advancement", GameEvent.Type.ADVANCEMENT, script, registry, true);
        addPlayerEvent(playerEvents, "death", GameEvent.Type.DEATH, script, registry, false);
        addPlayerEvent(playerEvents, "respawn", GameEvent.Type.RESPAWN, script, registry, false);
        addPlayerEvent(playerEvents, "join", GameEvent.Type.JOIN, script, registry, false);
        addPlayerEvent(playerEvents, "sleep", GameEvent.Type.SLEEP, script, registry, false);
        addPlayerEvent(playerEvents, "dimensionChange", GameEvent.Type.DIMENSION_CHANGE, script, registry, false);
        addPlayerEvent(playerEvents, "biomeChange", GameEvent.Type.BIOME_CHANGE, script, registry, false);
        put(scope, "PlayerEvents", playerEvents);

        Scriptable weatherEvents = cx.newObject(scope);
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
    }

    private void addPlayerEvent(Scriptable target, String name, GameEvent.Type type, ScriptFile script,
                                RuleRegistry registry, boolean acceptsFilter) {
        put(target, name, (BaseFunction) new BaseFunction() {
            @Override
            public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                String filter = null;
                Function function;
                if (args.length == 1 && args[0] instanceof Function fn) {
                    function = fn;
                } else if (acceptsFilter && args.length == 2 && args[0] instanceof CharSequence id && args[1] instanceof Function fn) {
                    ResourceLocation parsed = ResourceIds.tryParse(id.toString());
                    if (parsed == null) {
                        throw error("PlayerEvents." + name + " got an invalid advancement id \"" + id + "\"");
                    }
                    filter = parsed.toString();
                    function = fn;
                } else {
                    throw error(acceptsFilter
                            ? "PlayerEvents." + name + " expects (handler) or (advancementId, handler)"
                            : "PlayerEvents." + name + " expects (handler)");
                }
                addScriptRule(registry, script, type, filter, 0, function);
                return Undefined.instance;
            }
        });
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
        try {
            this.setupContext(cx);
            ScriptLimit limit = new ScriptLimit(Platform.get().scriptHandlerInstructionLimit());
            cx.putThreadLocal(LIMIT_KEY, limit);
            script.currentSource = rule.source;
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
            cx.removeThreadLocal(LIMIT_KEY);
            Context.exit();
        }
    }

    private Scriptable buildEventObject(Context cx, Scriptable scope, GameEvent event) {
        Scriptable object = cx.newObject(scope);
        put(object, "type", event.type.id());
        put(object, "id", event.id);
        put(object, "from", event.from);
        put(object, "to", event.to);
        put(object, "source", event.detail);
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
            return new Options(-1L, 0);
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
        return new Options(duration, priority);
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

    private record Options(long duration, int priority) {
    }

    private static final class ScriptFile {
        final String fileName;
        final Scriptable scope;
        final String loadSource;
        String currentSource;
        int counter;

        ScriptFile(String fileName, Scriptable scope) {
            this.fileName = fileName;
            this.scope = scope;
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
