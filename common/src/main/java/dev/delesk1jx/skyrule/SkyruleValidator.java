package dev.delesk1jx.skyrule;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import dev.delesk1jx.skyrule.core.JsonRules;
import dev.delesk1jx.skyrule.platform.Platform;
import dev.delesk1jx.skyrule.script.ScriptManager;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.resources.FileToIdConverter;

/** Reads the current data pack rules and scripts without registering or applying anything. */
public final class SkyruleValidator {
    public record Result(int rules, int defaults, int scripts, int handlers, List<String> warnings,
                         List<String> errors) {
        public boolean ok() {
            return this.errors.isEmpty();
        }
    }

    private SkyruleValidator() {
    }

    public static Result validate(MinecraftServer server) {
        List<String> warnings = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        int ruleCount = 0;
        int defaultCount = 0;
        if (server != null) {
            FileToIdConverter converter = FileToIdConverter.json("skyrule/rules");
            Map<ResourceLocation, Resource> resources = converter.listMatchingResources(server.getResourceManager());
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
                    ruleCount += result.rules().size();
                    defaultCount += result.defaults().size();
                    for (String warning : result.warnings()) {
                        warnings.add("Rule " + ruleId + ": " + warning);
                    }
                    if (SkyruleRuntime.hasCommandAction(result.rules()) && !Platform.get().allowRuleCommands()) {
                        warnings.add("Rule " + ruleId
                                + ": command actions are disabled by allowRuleCommands in the server config");
                    }
                } catch (JsonParseException exception) {
                    errors.add("Rule " + ruleId + ": " + exception.getMessage());
                } catch (Exception exception) {
                    errors.add("Rule " + ruleId + " could not be read: " + exception.getMessage());
                }
            }
        }

        ScriptManager scripts = SkyruleRuntime.scripts();
        ScriptManager.ScriptValidation scriptResult = scripts == null
                ? new ScriptManager.ScriptValidation(0, 0, List.of())
                : scripts.validate();
        errors.addAll(scriptResult.errors());
        return new Result(ruleCount, defaultCount, scriptResult.validScripts(), scriptResult.handlers(),
                List.copyOf(warnings), List.copyOf(errors));
    }
}
