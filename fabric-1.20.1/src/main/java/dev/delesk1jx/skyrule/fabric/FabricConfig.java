package dev.delesk1jx.skyrule.fabric;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.delesk1jx.skyrule.Skyrule;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Server settings for the Fabric build, stored as JSON in config/skyrule-server.json.
 */
public final class FabricConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Values values = new Values();

    private FabricConfig() {
    }

    public static void load() {
        Path file = FabricLoader.getInstance().getConfigDir().resolve("skyrule-server.json");
        try {
            if (Files.exists(file)) {
                Values loaded = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), Values.class);
                if (loaded != null) {
                    values = loaded;
                }
            }
            values.sanitize();
            Files.createDirectories(file.getParent());
            Files.writeString(file, GSON.toJson(values) + System.lineSeparator(), StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException exception) {
            Skyrule.LOGGER.warn("[Skyrule] Could not read or write {}: {}", file, exception.getMessage());
            values = new Values();
        }
    }

    public static Values values() {
        return values;
    }

    /**
     * The JSON shape. Gson fills missing fields with these defaults.
     */
    public static final class Values {
        public boolean personalWeather = true;
        public String language = "en_us";
        public boolean strictReload = false;
        public boolean allowRuleCommands = false;
        public int commandPermissionLevel = 2;
        public int scriptHandlerInstructionLimit = 5_000_000;
        public int scriptLoadInstructionLimit = 20_000_000;
        public int scriptMaxCallDepth = 256;

        void sanitize() {
            if (this.language == null || !this.language.matches("[A-Za-z0-9_]+")) {
                this.language = "en_us";
            } else {
                this.language = this.language.toLowerCase(java.util.Locale.ROOT);
            }
            this.commandPermissionLevel = Math.max(0, Math.min(4, this.commandPermissionLevel));
            this.scriptHandlerInstructionLimit = Math.max(0, Math.min(1_000_000_000, this.scriptHandlerInstructionLimit));
            this.scriptLoadInstructionLimit = Math.max(0, Math.min(1_000_000_000, this.scriptLoadInstructionLimit));
            this.scriptMaxCallDepth = Math.max(16, Math.min(4096, this.scriptMaxCallDepth));
        }
    }
}
