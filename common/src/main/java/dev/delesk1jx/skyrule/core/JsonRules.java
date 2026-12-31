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
        checkKeys(root, "rule", Set.of("trigger", "conditions", "actions", "action"));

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

        for (RuleAction action : actions) {
            if (action.kind == RuleAction.Kind.DEFAULT) {
                throw error("\"default\" actions are only allowed with the load trigger");
            }
            if (trigger.type == TriggerType.TICK && action.scope == Scope.PLAYER && action.kind != RuleAction.Kind.MESSAGE) {
                throw error("player-scoped actions need a player event; the tick trigger has none");
            }
        }

        List<String> warnings = new ArrayList<>();
        if (trigger.type == TriggerType.TICK) {
            if (conditions.dimensions.size() > 1) {
                throw error("a tick rule can only use one dimension in \"conditions.dimension\"; put the rest in the actions");
            }
            if (conditions.biome != null) {
                warnings.add("conditions.biome needs a player event and will never match the tick trigger");
            }
            if (conditions.permission >= 0) {
                warnings.add("conditions.permission needs a player event and will never match the tick trigger");
            }
            if (conditions.tag != null) {
                warnings.add("conditions.tag needs a player event and will never match the tick trigger");
            }
        }

        long cooldown = 0L;
        long parsedCooldown = parseCooldown(root);
        if (parsedCooldown > 0L) {
            cooldown = parsedCooldown;
        }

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
                cooldown,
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

    private static long parseCooldown(JsonObject root) {
        if (!root.has("conditions")) {
            return 0L;
        }
        JsonElement conditions = root.get("conditions");
        if (!conditions.isJsonObject()) {
            return 0L;
        }
        JsonElement cooldown = conditions.getAsJsonObject().get("cooldown");
        if (cooldown == null) {
            return 0L;
        }
        String text = asString(cooldown, "conditions.cooldown");
        long ticks = DurationParser.parseTicks(text);
        if (ticks <= 0L) {
            throw error("conditions.cooldown must be longer than zero");
        }
        return ticks;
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
        TICK(GameEvent.Type.INTERVAL, "tick");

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

        if (id != null || object.has("every")) {
            throw error("the " + typeName + " trigger takes no \"id\" or \"every\"");
        }
        return new Trigger(type, null, 0);
    }

    private static Conditions parseConditions(JsonObject object) {
        checkKeys(object, "conditions", Set.of("dimension", "biome", "weather", "time", "permission", "tag", "chance", "cooldown"));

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

        return new Conditions(dimensions, biome, biomeTag, weather, timeMin, timeMax, permission, tag, chance);
    }

    private static RuleAction parseAction(JsonObject object, TriggerType trigger) {
        String type = requiredString(object, "type", "action");
        return switch (type) {
            case "weather" -> parseWeatherAction(object);
            case "default" -> parseDefaultAction(object);
            case "cancel" -> parseCancelAction(object);
            case "message" -> parseMessageAction(object);
            default -> throw error("unknown action type \"" + type + "\"");
        };
    }

    private static RuleAction parseWeatherAction(JsonObject object) {
        checkKeys(object, "weather action", Set.of("type", "weather", "scope", "dimension", "duration", "priority"));
        WeatherType weather = requiredWeather(object, "weather");
        Scope scope = parseScope(object);
        ResourceLocation dimension = optionalDimension(object);
        if (scope == Scope.PLAYER && dimension != null) {
            throw error("a player-scoped weather action cannot set \"dimension\"");
        }
        long duration = -1L;
        if (object.has("duration")) {
            String rawDuration = requiredString(object, "duration", "weather action");
            String trimmed = rawDuration.trim();
            if (trimmed.equalsIgnoreCase("forever") || trimmed.equalsIgnoreCase("infinite")) {
                duration = -1L;
            } else {
                duration = parseDuration(rawDuration, "duration");
                if (duration <= 0L) {
                    throw error("duration must be longer than zero; omit it or use \"forever\" to keep the weather until replaced");
                }
            }
        }
        int priority = object.has("priority") ? asInt(object.get("priority"), "priority") : 0;
        checkPriority(priority);
        return new RuleAction(RuleAction.Kind.WEATHER, weather, scope, dimension, duration, priority, "");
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
