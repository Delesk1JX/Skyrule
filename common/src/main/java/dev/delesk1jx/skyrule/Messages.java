package dev.delesk1jx.skyrule;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import dev.delesk1jx.skyrule.platform.Platform;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.chat.Component;

/** Server-side translations for command feedback, loaded from assets/skyrule/lang. */
public final class Messages {
    public static final String DEFAULT_LANGUAGE = "en_us";
    private static final Map<String, Map<String, String>> CACHE = new ConcurrentHashMap<>();
    private static final Type MAP_TYPE = new TypeToken<Map<String, String>>() {
    }.getType();

    private Messages() {
    }

    public static String tr(String key, Object... args) {
        String pattern = load(currentLanguage()).get(key);
        if (pattern == null) {
            pattern = load(DEFAULT_LANGUAGE).getOrDefault(key, key);
        }
        if (args == null || args.length == 0) {
            return pattern;
        }
        try {
            return String.format(pattern, args);
        } catch (RuntimeException exception) {
            return pattern;
        }
    }

    public static Component component(String key, Object... args) {
        return Component.literal(tr(key, args));
    }

    private static String currentLanguage() {
        try {
            String language = Platform.get().language();
            if (language == null || !language.matches("[A-Za-z0-9_]+")) {
                return DEFAULT_LANGUAGE;
            }
            return language.toLowerCase(Locale.ROOT);
        } catch (Throwable ignored) {
            return DEFAULT_LANGUAGE;
        }
    }

    private static Map<String, String> load(String language) {
        return CACHE.computeIfAbsent(language, Messages::read);
    }

    private static Map<String, String> read(String language) {
        Map<String, String> map = readResource("assets/skyrule/lang/" + language + ".json");
        if (map == null && !language.equals(DEFAULT_LANGUAGE)) {
            map = readResource("assets/skyrule/lang/" + DEFAULT_LANGUAGE + ".json");
        }
        return map == null ? Map.of() : map;
    }

    private static Map<String, String> readResource(String path) {
        ClassLoader loader = Messages.class.getClassLoader();
        if (loader == null) {
            return null;
        }
        try (InputStream stream = loader.getResourceAsStream(path)) {
            if (stream == null) {
                return null;
            }
            try (InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                Map<String, String> parsed = new Gson().fromJson(reader, MAP_TYPE);
                return parsed == null ? Map.of() : parsed;
            }
        } catch (Exception exception) {
            return null;
        }
    }
}
