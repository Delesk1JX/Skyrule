package dev.delesk1jx.skyrule.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class ExamplePackTest {
    private static Path docsDirectory() {
        Path fromCommon = Path.of("..", "docs");
        return Files.isDirectory(fromCommon) ? fromCommon : Path.of("docs");
    }

    @Test
    void exampleRulesParseWithoutWarnings() throws Exception {
        Path rules = docsDirectory().resolve("examples/example-datapack/data/skyrule_examples/skyrule/rules");
        assertTrue(Files.isDirectory(rules), "missing example rules at " + rules.toAbsolutePath());
        int count = 0;
        try (Stream<Path> files = Files.list(rules)) {
            List<Path> jsonFiles = files.filter(path -> path.getFileName().toString().endsWith(".json")).sorted().toList();
            for (Path file : jsonFiles) {
                String fileName = file.getFileName().toString();
                String rulePath = fileName.substring(0, fileName.length() - ".json".length());
                ResourceLocation id = ResourceLocation.parse("skyrule_examples:" + rulePath);
                JsonElement element;
                try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                    element = JsonParser.parseReader(reader);
                }
                JsonRules.Result result = JsonRules.parse(id, element.getAsJsonObject());
                assertTrue(result.warnings().isEmpty(), fileName + " produced warnings: " + result.warnings());
                assertFalse(result.rules().isEmpty() && result.defaults().isEmpty(), fileName + " has no rules");
                count++;
            }
        }
        assertTrue(count >= 10, "expected at least 10 example rules, found " + count);
    }

    @Test
    void schemaAndTypeDeclarationsExist() throws Exception {
        Path docs = docsDirectory();
        try (Reader reader = Files.newBufferedReader(docs.resolve("skyrule-rule.schema.json"), StandardCharsets.UTF_8)) {
            JsonElement schema = JsonParser.parseReader(reader);
            assertTrue(schema.isJsonObject());
            assertTrue(schema.getAsJsonObject().has("$defs"));
        }
        String dts = Files.readString(docs.resolve("skyrule-api.d.ts"), StandardCharsets.UTF_8);
        assertTrue(dts.contains("interface SkyruleWeatherApi"));
        assertTrue(dts.contains("cancelBySource"));
        assertTrue(dts.contains("declare const Weather"));
    }
}
