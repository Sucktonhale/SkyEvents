package dev.skyevents;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Per-event chance in percent (0..100, step 2), stored in config/skyevents.json.
 * The chance that the event happens in its time slot (rolled once at the start of the slot):
 * 0 = never, 50 = every second night/day on average, 100 = always.
 */
final class SkyConfig {
    private SkyConfig() {}

    static final int DEFAULT = 50, MIN = 0, MAX = 100, STEP = 1;
    private static final int VERSION = 3;   // 1 = old 0..500 scale, 2 = 0..100 frequency multiplier, 3 = chance

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Map<SkyEventType, Integer> PERCENT = new EnumMap<>(SkyEventType.class);

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("skyevents.json");
    }

    static int percent(SkyEventType type) {
        return PERCENT.getOrDefault(type, type.defaultPercent);
    }

    /** 0..1 */
    static float chance(SkyEventType type) {
        return percent(type) / 100f;
    }

    static void set(SkyEventType type, int percent) {
        PERCENT.put(type, Math.max(MIN, Math.min(MAX, percent)));
    }

    static void resetAll() {
        PERCENT.clear();
    }

    static void load() {
        PERCENT.clear();
        Path f = file();
        if (!Files.exists(f)) return;
        try {
            JsonObject root = JsonParser.parseString(Files.readString(f)).getAsJsonObject();
            // files from older versions stored a frequency, not a chance: start from the defaults
            if (!root.has("version") || root.get("version").getAsInt() < VERSION) return;
            for (SkyEventType t : SkyEventType.values()) {
                if (root.has(t.id)) set(t, root.get(t.id).getAsInt() / STEP * STEP);
            }
        } catch (IOException | RuntimeException e) {
            SkyEventsClient.LOGGER.warn("Could not read {}: {}", f, e.toString());
        }
    }

    static void save() {
        JsonObject root = new JsonObject();
        root.addProperty("version", VERSION);
        for (SkyEventType t : SkyEventType.values()) root.addProperty(t.id, percent(t));
        try {
            Files.writeString(file(), GSON.toJson(root));
        } catch (IOException e) {
            SkyEventsClient.LOGGER.warn("Could not write {}: {}", file(), e.toString());
        }
    }
}
