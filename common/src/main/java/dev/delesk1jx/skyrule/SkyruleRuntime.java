package dev.delesk1jx.skyrule;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import dev.delesk1jx.skyrule.core.DefaultSpec;
import dev.delesk1jx.skyrule.core.GameEvent;
import dev.delesk1jx.skyrule.core.JsonRules;
import dev.delesk1jx.skyrule.core.RegisteredRule;
import dev.delesk1jx.skyrule.core.RuleAction;
import dev.delesk1jx.skyrule.core.RuleRegistry;
import dev.delesk1jx.skyrule.core.WeatherEngine;
import dev.delesk1jx.skyrule.platform.Platform;
import dev.delesk1jx.skyrule.script.ScriptManager;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.jetbrains.annotations.Nullable;

public final class SkyruleRuntime {
    private static final String RULES_DIRECTORY = "skyrule/rules";

    private static MinecraftServer server;
    private static WeatherEngine engine;
    private static ScriptManager scripts;
    private static List<String> lastReloadWarnings = List.of();

    private SkyruleRuntime() {
    }

    /**
     * Called before the worlds load. Rules and scripts are read during that load, before the engine can exist.
     */
    public static void prepare(MinecraftServer minecraftServer) {
        server = minecraftServer;
        engine = null;
        scripts = new ScriptManager(minecraftServer);
        lastReloadWarnings = List.of();
    }

    /**
     * Called after the worlds are loaded. From here on the engine owns the weather.
     */
    public static void startEngine() {
        if (server == null) {
            return;
        }
        engine = new WeatherEngine(server);
        // The first data pack load happens before the engine and the worlds exist. Read the rules now
        // instead. Later /reload calls arrive through the resource reload listener.
        reloadRules(server.getResourceManager());
        engine.dispatch(GameEvent.serverStart());
    }

    /** Warnings from a reload that strict mode refused to apply. */
    public static List<String> lastReloadWarnings() {
        return lastReloadWarnings;
    }

    public static void stop() {
        server = null;
        engine = null;
        scripts = null;
    }

    @Nullable
    public static MinecraftServer server() {
        return server;
    }

    @Nullable
    public static WeatherEngine engine() {
        return engine;
    }

    @Nullable
    public static ScriptManager scripts() {
        return scripts;
    }

    /**
     * Passes a game event to the active rules. Does nothing before the engine has started.
     */
    public static void dispatch(GameEvent event) {
        WeatherEngine current = engine;
        if (current != null) {
            current.dispatch(event);
        }
    }

    /**
     * Reads data pack rules and server scripts, then swaps them into the running engine.
     */
    public static void reloadRules(ResourceManager resourceManager) {
        MinecraftServer currentServer = server;
        ScriptManager currentScripts = scripts;
        if (currentServer == null || currentScripts == null || engine == null) {
            return;
        }

        RuleRegistry staged = new RuleRegistry();
        boolean failed = false;
        FileToIdConverter converter = FileToIdConverter.json(RULES_DIRECTORY);
        Map<ResourceLocation, Resource> resources = converter.listMatchingResources(resourceManager);
        List<Map.Entry<ResourceLocation, Resource>> entries = new ArrayList<>(resources.entrySet());
        entries.sort(Map.Entry.comparingByKey());

        for (Map.Entry<ResourceLocation, Resource> entry : entries) {
            ResourceLocation ruleId = converter.fileToId(entry.getKey());
            try (Reader reader = entry.getValue().openAsReader()) {
                JsonElement element = JsonParser.parseReader(reader);
                if (!element.isJsonObject()) {
                    throw new JsonParseException("the rule file must contain a JSON object");
                }
                JsonObject object = element.getAsJsonObject();
                JsonRules.Result result = JsonRules.parse(ruleId, object);
                for (RegisteredRule rule : result.rules()) {
                    staged.addRule(rule);
                }
                for (DefaultSpec spec : result.defaults()) {
                    staged.addDefault(spec);
                }
                for (String warning : result.warnings()) {
                    staged.addWarning("Rule " + ruleId + ": " + warning);
                }
                if (hasCommandAction(result.rules()) && !Platform.get().allowRuleCommands()) {
                    staged.addWarning("Rule " + ruleId
                            + ": command actions are disabled by allowRuleCommands in the server config");
                }
            } catch (JsonParseException exception) {
                failed = true;
                staged.addWarning("Rule " + ruleId + ": " + exception.getMessage());
            } catch (Exception exception) {
                failed = true;
                staged.addWarning("Rule " + ruleId + " could not be read: " + exception.getMessage());
            }
        }

        if (!currentScripts.reload(staged)) {
            failed = true;
        }
        if (failed && Platform.get().strictReload()) {
            currentScripts.discardDeferred();
            lastReloadWarnings = List.copyOf(staged.warnings());
            for (String warning : lastReloadWarnings) {
                Skyrule.LOGGER.warn("[Skyrule] Reload rejected by strict mode, keeping previous rules: {}", warning);
            }
            return;
        }
        currentScripts.applyDeferred();
        lastReloadWarnings = List.of();
        engine.applyRules(staged);
        logSummary(staged);
    }

    public static boolean hasCommandAction(List<RegisteredRule> rules) {
        for (RegisteredRule rule : rules) {
            if (rule.actions == null) {
                continue;
            }
            for (RuleAction action : rule.actions) {
                if (action.kind == RuleAction.Kind.COMMAND) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void logSummary(RuleRegistry rules) {
        for (String warning : rules.warnings()) {
            Skyrule.LOGGER.warn("[Skyrule] {}", warning);
        }
        Skyrule.LOGGER.info("[Skyrule] Loaded {} rule(s), {} default(s), {} warning(s)",
                rules.rules().size(), rules.defaults().size(), rules.warnings().size());
    }
}
