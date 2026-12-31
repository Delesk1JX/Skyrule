package dev.delesk1jx.skyrule;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MessagesTest {
    private static final Type MAP_TYPE = new TypeToken<Map<String, String>>() {
    }.getType();

    private static Map<String, String> load(String language) throws Exception {
        try (InputStream stream = MessagesTest.class.getClassLoader()
                .getResourceAsStream("assets/skyrule/lang/" + language + ".json")) {
            assertNotNull(stream, language);
            try (InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                return new Gson().fromJson(reader, MAP_TYPE);
            }
        }
    }

    @Test
    void translationsHaveTheSameKeys() throws Exception {
        Map<String, String> english = load("en_us");
        Map<String, String> russian = load("ru_ru");
        assertFalse(english.isEmpty());
        assertEquals(english.keySet(), russian.keySet());
        for (String key : english.keySet()) {
            assertFalse(english.get(key).isBlank(), key);
            assertFalse(russian.get(key).isBlank(), key);
        }
        assertTrue(russian.values().stream().anyMatch(value -> value.chars().anyMatch(c -> c >= 0x0400 && c <= 0x04FF)));
    }

    @Test
    void formatsEnglishMessagesWithoutAPlatform() {
        assertEquals("clear", Messages.tr("skyrule.weather.clear"));
        assertEquals("Set weather in minecraft:overworld to rain (5m, priority 10)",
                Messages.tr("skyrule.message.weather_set", "minecraft:overworld", "rain", "5m", 10));
        assertEquals("Forecast for minecraft:overworld:", Messages.tr("skyrule.forecast.header", "minecraft:overworld"));
    }
}
