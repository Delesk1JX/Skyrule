package dev.delesk1jx.skyrule.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonPrimitive;
import dev.delesk1jx.skyrule.SkyruleRuntime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * Reads rule files from data packs. Everything here is plain data: no Java or script access.
 */
public final class JsonRules {
    private static final int MIN_INTERVAL_TICKS = 1;
    private static final int DAY_TIME = 24000;

    private JsonRules() {
    }

    public record Result(List<RegisteredRule> rules, List<DefaultSpec> defaults, List<String> warnings) {
    }

    public static Result parse(ResourceLocation source, JsonObject root) {
        checkKeys(root, "rule", Set.of("$schema", "trigger", "conditions", "actions", "action"));

        Trigger trigger = parseTrigger(root.get("trigger"));
        Conditions conditions = root.has("conditions") ? parseConditions(root.getAsJsonObject("conditions")) : Conditions.NONE;

        List<JsonElement> actionElements = new ArrayList<>();
        if (root.has("actions")) {
            if (root.has("action")) {
                throw error("\"action\" and \"actions\" cannot be used together");
            }
            JsonElement actionsElement = root.get("actions");
            if (!actionsElement.isJsonArray() || actionsElement.getAsJsonArray().isEmpty()) {
                throw error("\"actions\" must be a non-empty array");
            }
            for (JsonElement element : actionsElement.getAsJsonArray()) {
                actionElements.add(element);
            }
        } else if (root.has("action")) {
            actionElements.add(root.get("action"));
        } else {
            throw error("missing \"actions\"");
        }

        List<RuleAction> actions = new ArrayList<>();
        for (JsonElement element : actionElements) {
            if (!element.isJsonObject()) {
                throw error("every action must be an object");
            }
            actions.add(parseAction(element.getAsJsonObject(), trigger.type));
        }

        List<RegisteredRule> rules = new ArrayList<>();
        List<DefaultSpec> defaults = new ArrayList<>();

        if (trigger.type == TriggerType.LOAD) {
            if (conditions != Conditions.NONE) {
                throw error("\"conditions\" cannot be used with the load trigger");
            }
            int index = 1;
            for (RuleAction action : actions) {
                if (action.kind != RuleAction.Kind.DEFAULT) {
                    throw error("the load trigger only accepts \"default\" actions");
                }
                defaults.add(action.asDefault(source + "#default" + index, WeatherEngine.OVERWORLD));
                index++;
            }
            return new Result(rules, defaults, List.of());
        }

        boolean triggerWithoutPlayer = triggerHasNoPlayer(trigger.type);
        List<String> warnings = new ArrayList<>();
        for (RuleAction action : actions) {
            if (action.kind == RuleAction.Kind.DEFAULT) {
                throw error("\"default\" actions are only allowed with the load trigger");
            }
            if (triggerWithoutPlayer && action.scope == Scope.PLAYER && action.kind != RuleAction.Kind.MESSAGE) {
                throw error("player-scoped actions need a player event; the " + trigger.type.id + " trigger has none");
            }
            if (action.kind == RuleAction.Kind.LIGHTNING && !action.hasPosition() && triggerWithoutPlayer) {
                warnings.add("the lightning action needs \"x\", \"y\" and \"z\" because the " + trigger.type.id
                        + " trigger has no player");
            }
            if (action.kind == RuleAction.Kind.COMMAND && action.asPlayer && triggerWithoutPlayer) {
                warnings.add("a command action with \"as_player\": true needs a player event and will be skipped for the "
                        + trigger.type.id + " trigger");
            }
        }

        if (trigger.type == TriggerType.TICK && conditions.dimensions.size() > 1) {
            throw error("a tick rule can only use one dimension in \"conditions.dimension\"; put the rest in the actions");
        }
        if (triggerWithoutPlayer) {
            addPlayerConditionWarnings(conditions, trigger.type.id, warnings);
        }

        CooldownConfig cooldown = parseCooldown(root);

        String filter = trigger.id;
        if (trigger.type == TriggerType.TICK) {
            filter = null;
        }

        List<RuleAction> finalActions = List.copyOf(actions);
        RegisteredRule rule = new RegisteredRule(
                source.toString(),
                trigger.type.eventType,
                filter,
                trigger.intervalTicks,
                conditions,
                cooldown.ticks(),
                cooldown.scope(),
                (event, registered) -> {
                    WeatherEngine engine = SkyruleRuntime.engine();
                    if (engine == null) {
                        return;
                    }
                    for (RuleAction action : finalActions) {
                        action.execute(registered.source, event, engine);
                    }
                },
                finalActions
        );
        rules.add(rule);
        return new Result(rules, defaults, warnings);
    }

    private static boolean triggerHasNoPlayer(TriggerType type) {
        return switch (type) {
            case TICK, BOSS_SPAWN, SUNRISE, SUNSET, FULL_MOON, WEATHER_START, WEATHER_END, SERVER_START -> true;
            default -> false;
        };
    }

    private static void addPlayerConditionWarnings(Conditions conditions, String triggerId, List<String> warnings) {
        if (conditions.biome != null) {
            warnings.add("conditions.biome needs a player event and will never match the " + triggerId + " trigger");
        }
        if (conditions.permission >= 0) {
            warnings.add("conditions.permission needs a player event and will never match the " + triggerId + " trigger");
        }
        if (conditions.tag != null) {
            warnings.add("conditions.tag needs a player event and will never match the " + triggerId + " trigger");
        }
        if (conditions.region != null) {
            warnings.add("conditions.region needs a player event and will never match the " + triggerId + " trigger");
        }
    }

    private record CooldownConfig(long ticks, CooldownScope scope) {
    }

    private static CooldownConfig parseCooldown(JsonObject root) {
        if (!root.has("conditions")) {
            return new CooldownConfig(0L, CooldownScope.GLOBAL);
        }
        JsonElement conditions = root.get("conditions");
        if (!conditions.isJsonObject()) {
            return new CooldownConfig(0L, CooldownScope.GLOBAL);
        }
        JsonObject object = conditions.getAsJsonObject();
        CooldownScope scope = CooldownScope.GLOBAL;
        if (object.has("cooldown_scope")) {
            String text = asString(object.get("cooldown_scope"), "conditions.cooldown_scope");
            scope = CooldownScope.parse(text);
            if (scope == null) {
                throw error("conditions.cooldown_scope must be global, player or dimension");
            }
        }
        if (!object.has("cooldown")) {
            if (object.has("cooldown_scope")) {
                throw error("conditions.cooldown_scope needs conditions.cooldown");
            }
            return new CooldownConfig(0L, scope);
        }
        long ticks = parseDuration(requiredString(object, "cooldown", "conditions"), "conditions.cooldown");
        if (ticks <= 0L) {
            throw error("conditions.cooldown must be longer than zero");
        }
        return new CooldownConfig(ticks, scope);
    }

    private enum TriggerType {
        LOAD(null, "load"),
        ADVANCEMENT(GameEvent.Type.ADVANCEMENT, "advancement"),
        DEATH(GameEvent.Type.DEATH, "death"),
        RESPAWN(GameEvent.Type.RESPAWN, "respawn"),
        JOIN(GameEvent.Type.JOIN, "join"),
        SLEEP(GameEvent.Type.SLEEP, "sleep"),
        DIMENSION_CHANGE(GameEvent.Type.DIMENSION_CHANGE, "dimension_change"),
        BIOME_CHANGE(GameEvent.Type.BIOME_CHANGE, "biome_change"),
        COMMAND(GameEvent.Type.COMMAND, "command"),
        TICK(GameEvent.Type.INTERVAL, "tick"),
        BOSS_SPAWN(GameEvent.Type.BOSS_SPAWN, "boss_spawn"),
        BOSS_DEATH(GameEvent.Type.BOSS_DEATH, "boss_death"),
        PLAYER_KILL(GameEvent.Type.PLAYER_KILL, "player_kill"),
        MOB_KILL(GameEvent.Type.MOB_KILL, "mob_kill"),
        BLOCK_BREAK(GameEvent.Type.BLOCK_BREAK, "block_break"),
        ITEM_USE(GameEvent.Type.ITEM_USE, "item_use"),
        SUNRISE(GameEvent.Type.SUNRISE, "sunrise"),
        SUNSET(GameEvent.Type.SUNSET, "sunset"),
        FULL_MOON(GameEvent.Type.FULL_MOON, "full_moon"),
        WEATHER_START(GameEvent.Type.WEATHER_START, "weather_start"),
        WEATHER_END(GameEvent.Type.WEATHER_END, "weather_end"),
        SERVER_START(GameEvent.Type.SERVER_START, "server_start");

        @Nullable
        final GameEvent.Type eventType;
        final String id;

        TriggerType(@Nullable GameEvent.Type eventType, String id) {
            this.eventType = eventType;
            this.id = id;
        }

        static TriggerType parse(String value) {
            for (TriggerType type : values()) {
                if (type.id.equals(value)) {
                    return type;
                }
            }
            return null;
        }
    }

    private record Trigger(TriggerType type, @Nullable String id, int intervalTicks) {
    }

    private static Trigger parseTrigger(JsonElement element) {
        if (element == null) {
            throw error("missing \"trigger\"");
        }
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            String name = element.getAsString();
            TriggerType type = TriggerType.parse(name);
            if (type == null) {
                throw error("unknown trigger \"" + name + "\"");
            }
            if (type == TriggerType.COMMAND) {
                throw error("the command trigger needs an id: {\"type\": \"command\", \"id\": \"...\"}");
            }
            if (type == TriggerType.TICK) {
                throw error("the tick trigger needs an interval: {\"type\": \"tick\", \"every\": \"5m\"}");
            }
            return new Trigger(type, null, 0);
        }
        if (!element.isJsonObject()) {
            throw error("\"trigger\" must be a string or an object");
        }

        JsonObject object = element.getAsJsonObject();
        checkKeys(object, "trigger", Set.of("type", "id", "every"));
        String typeName = requiredString(object, "type", "trigger");
        TriggerType type = TriggerType.parse(typeName);
        if (type == null) {
            throw error("unknown trigger \"" + typeName + "\"");
        }

        String id = object.has("id") ? requiredString(object, "id", "trigger") : null;
        if (type == TriggerType.LOAD) {
            if (object.has("id") || object.has("every")) {
                throw error("the load trigger takes no \"id\" or \"every\"");
            }
            return new Trigger(type, null, 0);
        }
        if (type == TriggerType.ADVANCEMENT) {
            if (object.has("every")) {
                throw error("the advancement trigger takes no \"every\"");
            }
            if (id != null) {
                ResourceLocation parsed = ResourceIds.tryParse(id);
                if (parsed == null) {
                    throw error("invalid advancement id \"" + id + "\"");
                }
                id = parsed.toString();
            }
            return new Trigger(type, id, 0);
        }
        if (type == TriggerType.COMMAND) {
            if (id == null || id.isBlank()) {
                throw error("the command trigger needs a non-empty \"id\"");
            }
            if (id.contains(" ")) {
                throw error("the command trigger id cannot contain spaces");
            }
            if (object.has("every")) {
                throw error("the command trigger takes no \"every\"");
            }
            return new Trigger(type, id, 0);
        }
        if (type == TriggerType.TICK) {
            if (id != null) {
                throw error("the tick trigger takes no \"id\"");
            }
            if (!object.has("every")) {
                throw error("the tick trigger needs \"every\", for example \"30s\"");
            }
            long ticks = parseDuration(requiredString(object, "every", "trigger"), "trigger.every");
            if (ticks < MIN_INTERVAL_TICKS) {
                throw error("trigger.every must be at least one tick");
            }
            if (ticks > Integer.MAX_VALUE) {
                throw error("trigger.every is too long");
            }
            return new Trigger(type, null, (int) ticks);
        }

        if (object.has("every")) {
            throw error("the " + typeName + " trigger takes no \"every\"");
        }
        if (type == TriggerType.BOSS_SPAWN || type == TriggerType.BOSS_DEATH || type == TriggerType.MOB_KILL
                || type == TriggerType.BLOCK_BREAK || type == TriggerType.ITEM_USE) {
            return new Trigger(type, normalizeResourceId(id, typeName), 0);
        }
        if (type == TriggerType.PLAYER_KILL) {
            if (id != null) {
                if (id.isBlank()) {
                    throw error("the player_kill trigger id cannot be empty");
                }
                id = id.trim();
            }
            return new Trigger(type, id, 0);
        }
        if (type == TriggerType.WEATHER_START || type == TriggerType.WEATHER_END) {
            if (id != null) {
                WeatherType weather = WeatherType.parse(id);
                if (weather == null || weather == WeatherType.CLEAR) {
                    throw error("the " + typeName + " trigger id must be \"rain\" or \"thunder\"");
                }
                id = weather.id();
            }
            return new Trigger(type, id, 0);
        }

        if (id != null) {
            throw error("the " + typeName + " trigger takes no \"id\"");
        }
        return new Trigger(type, null, 0);
    }

    @Nullable
    private static String normalizeResourceId(@Nullable String id, String trigger) {
        if (id == null) {
            return null;
        }
        ResourceLocation parsed = ResourceIds.tryParse(id);
        if (parsed == null) {
            throw error("invalid " + trigger + " trigger id \"" + id + "\"");
        }
        return parsed.toString();
    }

    private static Conditions parseConditions(JsonObject object) {
        checkKeys(object, "conditions", Set.of("dimension", "biome", "weather", "time", "permission", "tag", "chance",
                "cooldown", "cooldown_scope", "region"));

        Set<ResourceLocation> dimensions = new LinkedHashSet<>();
        if (object.has("dimension")) {
            for (String value : stringOrArray(object.get("dimension"), "conditions.dimension")) {
                ResourceLocation id = ResourceIds.tryParse(value);
                if (id == null) {
                    throw error("invalid dimension \"" + value + "\"");
                }
                dimensions.add(id);
            }
        }

        ResourceLocation biome = null;
        boolean biomeTag = false;
        if (object.has("biome")) {
            String value = requiredString(object, "biome", "conditions");
            biomeTag = value.startsWith("#");
            String raw = biomeTag ? value.substring(1) : value;
            biome = ResourceIds.tryParse(raw);
            if (biome == null) {
                throw error("invalid biome \"" + value + "\"");
            }
        }

        Set<WeatherType> weather = new LinkedHashSet<>();
        if (object.has("weather")) {
            for (String value : stringOrArray(object.get("weather"), "conditions.weather")) {
                WeatherType type = WeatherType.parse(value);
                if (type == null) {
                    throw error("unknown weather \"" + value + "\"");
                }
                weather.add(type);
            }
        }

        int timeMin = -1;
        int timeMax = -1;
        if (object.has("time")) {
            JsonElement time = object.get("time");
            if (time.isJsonPrimitive() && time.getAsJsonPrimitive().isString()) {
                switch (time.getAsString()) {
                    case "day" -> {
                        timeMin = 0;
                        timeMax = 12000;
                    }
                    case "night" -> {
                        timeMin = 13000;
                        timeMax = 23000;
                    }
                    default -> throw error("conditions.time must be \"day\", \"night\" or {\"min\": ..., \"max\": ...}");
                }
            } else if (time.isJsonObject()) {
                JsonObject range = time.getAsJsonObject();
                checkKeys(range, "conditions.time", Set.of("min", "max"));
                timeMin = requiredInt(range, "min", "conditions.time");
                timeMax = requiredInt(range, "max", "conditions.time");
                if (timeMin < 0 || timeMax >= DAY_TIME || timeMin > timeMax) {
                    throw error("conditions.time must satisfy 0 <= min <= max < 24000");
                }
            } else {
                throw error("conditions.time must be \"day\", \"night\" or {\"min\": ..., \"max\": ...}");
            }
        }

        int permission = -1;
        if (object.has("permission")) {
            permission = asInt(object.get("permission"), "conditions.permission");
            if (permission < 0 || permission > 4) {
                throw error("conditions.permission must be between 0 and 4");
            }
        }

        String tag = object.has("tag") ? requiredString(object, "tag", "conditions") : null;

        Region region = null;
        if (object.has("region")) {
            JsonElement element = object.get("region");
            if (!element.isJsonObject()) {
                throw error("conditions.region must be an object like {\"center\": [x, y, z], \"radius\": 150}");
            }
            JsonObject regionObject = element.getAsJsonObject();
            checkKeys(regionObject, "conditions.region", Set.of("center", "radius"));
            JsonElement center = regionObject.get("center");
            if (center == null || !center.isJsonArray() || center.getAsJsonArray().size() != 3) {
                throw error("conditions.region.center must be an array of three numbers");
            }
            JsonArray centerArray = center.getAsJsonArray();
            double x = asDouble(centerArray.get(0), "conditions.region.center");
            double y = asDouble(centerArray.get(1), "conditions.region.center");
            double z = asDouble(centerArray.get(2), "conditions.region.center");
            if (!regionObject.has("radius")) {
                throw error("conditions.region needs \"radius\"");
            }
            double radius = asDouble(regionObject.get("radius"), "conditions.region.radius");
            if (!(radius > 0.0) || Double.isInfinite(radius)) {
                throw error("conditions.region.radius must be greater than zero");
            }
            region = new Region(x, y, z, radius);
        }

        if (object.has("cooldown_scope")) {
            String scopeText = requiredString(object, "cooldown_scope", "conditions");
            if (CooldownScope.parse(scopeText) == null) {
                throw error("conditions.cooldown_scope must be global, player or dimension");
            }
            if (!object.has("cooldown")) {
                throw error("conditions.cooldown_scope needs conditions.cooldown");
            }
        }

        double chance = 1.0;
        if (object.has("chance")) {
            chance = asDouble(object.get("chance"), "conditions.chance");
            if (chance < 0.0 || chance > 1.0) {
                throw error("conditions.chance must be between 0 and 1");
            }
        }

        if (object.has("cooldown")) {
            long cooldown = parseDuration(requiredString(object, "cooldown", "conditions"), "conditions.cooldown");
            if (cooldown <= 0L) {
                throw error("conditions.cooldown must be longer than zero");
            }
        }

        return new Conditions(dimensions, biome, biomeTag, weather, timeMin, timeMax, permission, tag, region, chance);
    }

    private static RuleAction parseAction(JsonObject object, TriggerType trigger) {
        String type = requiredString(object, "type", "action");
        return switch (type) {
            case "weather" -> parseWeatherAction(object);
            case "default" -> parseDefaultAction(object);
            case "cancel" -> parseCancelAction(object);
            case "message" -> parseMessageAction(object);
            case "sequence" -> parseSequenceAction(object);
            case "command" -> parseCommandAction(object);
            case "lightning" -> parseLightningAction(object);
            default -> throw error("unknown action type \"" + type + "\"");
        };
    }

    private static RuleAction parseCommandAction(JsonObject object) {
        checkKeys(object, "command action", Set.of("type", "command", "as_player"));
        String command = requiredString(object, "command", "command action").trim();
        while (command.startsWith("/")) {
            command = command.substring(1).trim();
        }
        if (command.isEmpty()) {
            throw error("command action needs a non-empty \"command\"");
        }
        if (command.length() > 16000) {
            throw error("command action \"command\" is too long");
        }
        boolean asPlayer = optionalBoolean(object, "as_player", "command action", false);
        return RuleAction.command(command, asPlayer);
    }

    private static RuleAction parseLightningAction(JsonObject object) {
        checkKeys(object, "lightning action", Set.of("type", "x", "y", "z", "damage"));
        boolean hasX = object.has("x");
        boolean hasY = object.has("y");
        boolean hasZ = object.has("z");
        if (hasX != hasY || hasY != hasZ) {
            throw error("lightning action needs all three of \"x\", \"y\" and \"z\", or none of them");
        }
        Double x = null;
        Double y = null;
        Double z = null;
        if (hasX) {
            x = coordinate(object.get("x"), "lightning action.x");
            y = coordinate(object.get("y"), "lightning action.y");
            z = coordinate(object.get("z"), "lightning action.z");
        }
        boolean damage = optionalBoolean(object, "damage", "lightning action", true);
        return RuleAction.lightning(x, y, z, damage);
    }

    private static double coordinate(JsonElement element, String field) {
        double value = asDouble(element, field);
        if (!Double.isFinite(value) || Math.abs(value) > 30_000_000.0) {
            throw error(field + " must be a finite coordinate between -30000000 and 30000000");
        }
        return value;
    }

    private static RuleAction parseWeatherAction(JsonObject object) {
        checkKeys(object, "weather action", Set.of("type", "weather", "scope", "dimension", "duration", "priority", "id", "transition"));
        WeatherType weather = requiredWeather(object, "weather");
        Scope scope = parseScope(object);
        ResourceLocation dimension = optionalDimension(object);
        if (scope == Scope.PLAYER && dimension != null) {
            throw error("a player-scoped weather action cannot set \"dimension\"");
        }
        long duration = parseWeatherDuration(object, -1L);
        int priority = object.has("priority") ? asInt(object.get("priority"), "priority") : 0;
        checkPriority(priority);
        String id = parseEffectId(object);
        long transition = parseTransition(object);
        return new RuleAction(RuleAction.Kind.WEATHER, weather, scope, dimension, duration, priority, "", id, null,
                false, false, transition);
    }

    private static long parseTransition(JsonObject object) {
        if (!object.has("transition")) {
            return 0L;
        }
        String raw = requiredString(object, "transition", "weather action").trim();
        if (raw.equalsIgnoreCase("instant")) {
            return 1L;
        }
        long ticks = parseDuration(raw, "transition");
        if (ticks <= 0L) {
            throw error("transition must be longer than zero; use \"instant\" or \"1t\" for an instant change");
        }
        return ticks;
    }

    private static long parseWeatherDuration(JsonObject object, long fallback) {
        if (!object.has("duration")) {
            return fallback;
        }
        String rawDuration = requiredString(object, "duration", "action");
        String trimmed = rawDuration.trim();
        if (trimmed.equalsIgnoreCase("forever") || trimmed.equalsIgnoreCase("infinite")) {
            return -1L;
        }
        long duration = parseDuration(rawDuration, "duration");
        if (duration <= 0L) {
            throw error("duration must be longer than zero; omit it or use \"forever\" to keep the weather until replaced");
        }
        return duration;
    }

    @Nullable
    private static String parseEffectId(JsonObject object) {
        if (!object.has("id")) {
            return null;
        }
        String id = requiredString(object, "id", "action").trim();
        if (id.isEmpty()) {
            throw error("action \"id\" cannot be empty");
        }
        return id;
    }

    private static RuleAction parseSequenceAction(JsonObject object) {
        checkKeys(object, "sequence action", Set.of("type", "steps", "scope", "dimension", "priority", "loop", "random"));
        Scope scope = parseScope(object);
        ResourceLocation dimension = optionalDimension(object);
        if (scope == Scope.PLAYER && dimension != null) {
            throw error("a player-scoped sequence action cannot set \"dimension\"");
        }
        int priority = object.has("priority") ? asInt(object.get("priority"), "priority") : 0;
        checkPriority(priority);
        boolean loop = optionalBoolean(object, "loop", "sequence action", false);
        boolean random = optionalBoolean(object, "random", "sequence action", false);
        JsonElement stepsElement = object.get("steps");
        if (stepsElement == null || !stepsElement.isJsonArray() || stepsElement.getAsJsonArray().isEmpty()) {
            throw error("a sequence action needs a non-empty \"steps\" array");
        }
        List<SequenceStep> steps = new ArrayList<>();
        for (JsonElement element : stepsElement.getAsJsonArray()) {
            if (!element.isJsonObject()) {
                throw error("every sequence step must be an object");
            }
            JsonObject step = element.getAsJsonObject();
            checkKeys(step, "sequence step", Set.of("weather", "duration"));
            WeatherType weather = requiredWeather(step, "weather");
            long duration = parseWeatherDuration(step, -1L);
            steps.add(new SequenceStep(weather, duration));
        }
        return new RuleAction(RuleAction.Kind.SEQUENCE, null, scope, dimension, -1L, priority, "", null, steps,
                loop, random);
    }

    private static boolean optionalBoolean(JsonObject object, String key, String where, boolean fallback) {
        if (!object.has(key)) {
            return fallback;
        }
        JsonElement element = object.get(key);
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isBoolean()) {
            throw error(where + "." + key + " must be true or false");
        }
        return element.getAsBoolean();
    }

    private static RuleAction parseDefaultAction(JsonObject object) {
        checkKeys(object, "default action", Set.of("type", "weather", "dimension"));
        WeatherType weather = requiredWeather(object, "weather");
        if (!object.has("dimension")) {
            throw error("a default action needs \"dimension\"");
        }
        ResourceLocation dimension = optionalDimension(object);
        return new RuleAction(RuleAction.Kind.DEFAULT, weather, Scope.DIMENSION, dimension, -1L, Claim.DEFAULT_PRIORITY, "");
    }

    private static RuleAction parseCancelAction(JsonObject object) {
        checkKeys(object, "cancel action", Set.of("type", "scope", "dimension"));
        Scope scope = parseScope(object);
        ResourceLocation dimension = optionalDimension(object);
        if (scope == Scope.PLAYER && dimension != null) {
            throw error("a player-scoped cancel action cannot set \"dimension\"");
        }
        return new RuleAction(RuleAction.Kind.CANCEL, null, scope, dimension, -1L, 0, "");
    }

    private static RuleAction parseMessageAction(JsonObject object) {
        checkKeys(object, "message action", Set.of("type", "text"));
        String text = requiredString(object, "text", "message action");
        if (text.isBlank()) {
            throw error("message action needs non-empty \"text\"");
        }
        return new RuleAction(RuleAction.Kind.MESSAGE, null, Scope.DIMENSION, null, -1L, 0, text);
    }

    private static Scope parseScope(JsonObject object) {
        if (!object.has("scope")) {
            return Scope.DIMENSION;
        }
        String value = requiredString(object, "scope", "action");
        Scope scope = Scope.parse(value);
        if (scope == null) {
            throw error("unknown scope \"" + value + "\"; use \"dimension\" or \"player\"");
        }
        return scope;
    }

    @Nullable
    private static ResourceLocation optionalDimension(JsonObject object) {
        if (!object.has("dimension")) {
            return null;
        }
        String value = requiredString(object, "dimension", "action");
        ResourceLocation dimension = ResourceIds.tryParse(value);
        if (dimension == null) {
            throw error("invalid dimension \"" + value + "\"");
        }
        return dimension;
    }

    private static WeatherType requiredWeather(JsonObject object, String key) {
        String value = requiredString(object, key, "action");
        WeatherType weather = WeatherType.parse(value);
        if (weather == null) {
            throw error("unknown weather \"" + value + "\"; use clear, rain or thunder");
        }
        return weather;
    }

    private static void checkPriority(int priority) {
        if (priority < Claim.MIN_PRIORITY || priority > Claim.MAX_PRIORITY) {
            throw error("priority must be between " + Claim.MIN_PRIORITY + " and " + Claim.MAX_PRIORITY);
        }
    }

    private static long parseDuration(String value, String field) {
        try {
            return DurationParser.parseTicks(value);
        } catch (IllegalArgumentException exception) {
            throw error(field + ": " + exception.getMessage());
        }
    }

    private static List<String> stringOrArray(JsonElement element, String field) {
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            return List.of(element.getAsString());
        }
        if (element.isJsonArray()) {
            JsonArray array = element.getAsJsonArray();
            if (array.isEmpty()) {
                throw error(field + " cannot be empty");
            }
            List<String> values = new ArrayList<>();
            for (JsonElement item : array) {
                values.add(asString(item, field));
            }
            return values;
        }
        throw error(field + " must be a string or an array of strings");
    }

    private static String requiredString(JsonObject object, String key, String where) {
        if (!object.has(key)) {
            throw error(where + " needs \"" + key + "\"");
        }
        return asString(object.get(key), where + "." + key);
    }

    private static int requiredInt(JsonObject object, String key, String where) {
        if (!object.has(key)) {
            throw error(where + " needs \"" + key + "\"");
        }
        return asInt(object.get(key), where + "." + key);
    }

    private static String asString(JsonElement element, String field) {
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw error(field + " must be a string");
        }
        return element.getAsString();
    }

    private static int asInt(JsonElement element, String field) {
        if (!element.isJsonPrimitive()) {
            throw error(field + " must be a whole number");
        }
        JsonPrimitive primitive = element.getAsJsonPrimitive();
        if (!primitive.isNumber()) {
            throw error(field + " must be a whole number");
        }
        double value = primitive.getAsDouble();
        if (value != Math.rint(value) || value < Integer.MIN_VALUE || value > Integer.MAX_VALUE) {
            throw error(field + " must be a whole number");
        }
        return (int) value;
    }

    private static double asDouble(JsonElement element, String field) {
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw error(field + " must be a number");
        }
        return element.getAsDouble();
    }

    private static void checkKeys(JsonObject object, String where, Set<String> allowed) {
        Set<String> keys = new HashSet<>();
        for (String key : object.keySet()) {
            if (!allowed.contains(key)) {
                throw error(where + " has unknown field \"" + key + "\"");
            }
            keys.add(key);
        }
    }

    private static JsonParseException error(String message) {
        return new JsonParseException(message);
    }
}
