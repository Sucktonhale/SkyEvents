package dev.skyevents;

import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;

final class SkyConditions {
    private SkyConditions() {}

    private static java.lang.reflect.Method timeMethod;
    private static boolean searched;
    private static String timeSource = "none (fallback: always night)";

    static String timeSource() {
        return timeSource;
    }

    /**
     * Time of day 0..23999 (0 = morning, 6000 = noon, 12000 = sunset, 18000 = midnight).
     * 26.x removed Level.getDayTime() (world clocks), so the time getter is looked up by name at runtime.
     * If /skyevent status says "none", send me the time-related methods of Level/ClientLevel for 26.3.
     */
    static int timeOfDay(ClientLevel level) {
        if (!searched) {
            searched = true;
            if (!findClock(level)) findNamed(level);
            SkyEventsClient.LOGGER.info("Time of day source: {}", timeSource);
        }
        try {
            long t;
            if (tickM != null) {
                Object mgr = managerM.invoke(level);
                Object dim = dimM.invoke(level);
                Object holder = defaultClockM.invoke(dim);
                if (holder instanceof java.util.Optional<?> opt) holder = opt.orElse(null);
                if (mgr == null || holder == null) return 15000;
                t = (long) tickM.invoke(mgr, holder);
            } else if (timeMethod != null) {
                t = (long) timeMethod.invoke(level);
            } else {
                return 15000;
            }
            return (int) (((t % 24000L) + 24000L) % 24000L);
        } catch (ReflectiveOperationException | RuntimeException e) {
            boolean wasClock = tickM != null;
            tickM = null;
            timeMethod = null;
            timeSource = "none (invoke failed: " + e + ")";
            if (wasClock) {
                findNamed(level);   // the world clock did not work: try the plain getters
                return timeOfDay(level);
            }
            return 15000;
        }
    }

    // 26.x: the time of day is the "default clock" of the dimension, read from the clock manager of the level.
    private static java.lang.reflect.Method managerM, dimM, defaultClockM, tickM;

    private static boolean findClock(ClientLevel level) {
        try {
            java.lang.reflect.Method mm = level.getClass().getMethod("clockManager");
            java.lang.reflect.Method dm = level.getClass().getMethod("dimensionType");
            Object mgr = mm.invoke(level);
            Object dim = dm.invoke(level);
            java.lang.reflect.Method dc = dim.getClass().getMethod("defaultClock");
            Object holder = dc.invoke(dim);
            if (holder instanceof java.util.Optional<?> opt) holder = opt.orElse(null);
            if (mgr == null || holder == null) return false;
            for (java.lang.reflect.Method m : mgr.getClass().getMethods()) {
                if (m.getParameterCount() == 1 && m.getReturnType() == long.class
                        && m.getName().toLowerCase().contains("totalticks")
                        && m.getParameterTypes()[0].isInstance(holder)) {
                    try {
                        m.setAccessible(true);
                    } catch (RuntimeException ignored) {
                        // public anyway
                    }
                    managerM = mm;
                    dimM = dm;
                    defaultClockM = dc;
                    tickM = m;
                    timeSource = "world clock: " + m.getName() + "(defaultClock)";
                    return true;
                }
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // no such clock API: use the plain getters
        }
        return false;
    }

    private static void findNamed(ClientLevel level) {
        for (String name : new String[] {"getDayTime", "dayTime", "getGameTime", "gameTime"}) {
            try {
                java.lang.reflect.Method m = level.getClass().getMethod(name);
                if (m.getReturnType() == long.class) {
                    timeMethod = m;
                    timeSource = name + "()  (may not follow /time set!)";
                    return;
                }
            } catch (NoSuchMethodException ignored) {
                // try next name
            }
        }
        SkyEventsClient.LOGGER.warn("No time method found on {}", level.getClass());
    }

    // ---- daylight check: the sky itself must agree with the clock (night events only at night, day events only by day)

    private static java.lang.reflect.Method dayM;
    private static boolean dayInvert, daySearched;
    private static String daySource = "none";

    /** true = it is day, false = night, null = cannot be told. */
    static Boolean daylight(ClientLevel level) {
        if (!daySearched) {
            daySearched = true;
            for (String n : new String[] {"isBrightOutside", "isDay", "isDaytime", "isDarkOutside", "isNight"}) {
                try {
                    java.lang.reflect.Method m = level.getClass().getMethod(n);
                    if (m.getReturnType() == boolean.class) {
                        dayM = m;
                        dayInvert = n.equals("isDarkOutside") || n.equals("isNight");
                        daySource = n + "()";
                        break;
                    }
                } catch (NoSuchMethodException ignored) {
                    // try next name
                }
            }
        }
        if (dayM == null) return null;
        try {
            boolean v = (boolean) dayM.invoke(level);
            return dayInvert ? !v : v;
        } catch (ReflectiveOperationException | RuntimeException e) {
            dayM = null;
            return null;
        }
    }

    static String daylightInfo(ClientLevel level) {
        return daySource + " = " + daylight(level);
    }

    /** Safety net against a wrong clock: a night event never runs in daylight, a daytime event never at night. */
    static boolean skyAgrees(SkyEventType type, ClientLevel level) {
        if (type == SkyEventType.WINDY_DAY) return true;   // the clock alone decides: morning -> evening, no early end
        Boolean day = daylight(level);
        if (day == null) return true;
        if (type.inWindow(18000)) return !day;
        if (type.inWindow(6000)) return day;
        return true;   // dusk / dawn events
    }

    /** Debug (/skyevent time): lists the time related methods of the level so the right clock API can be picked. */
    static java.util.List<String> dumpTime(ClientLevel level) {
        java.util.List<String> out = new java.util.ArrayList<>();
        out.add("source=" + timeSource + ", tod=" + timeOfDay(level));
        dumpObject(out, "level", level);
        try {
            java.lang.reflect.Method dm = level.getClass().getMethod("dimensionType");
            Object dim = dm.invoke(level);
            if (dim != null) dumpObject(out, "dimensionType", dim);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // no dimensionType()
        }
        for (java.lang.reflect.Method g : level.getClass().getMethods()) {
            if (g.getParameterCount() != 0 || java.lang.reflect.Modifier.isStatic(g.getModifiers())) continue;
            if (g.getReturnType().isPrimitive() || !g.getReturnType().getSimpleName().toLowerCase().contains("clock")) continue;
            try {
                Object v = g.invoke(level);
                if (v != null) dumpObject(out, g.getName() + "()", v);
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // skip
            }
        }
        return out;
    }

    private static void dumpObject(java.util.List<String> out, String label, Object o) {
        for (java.lang.reflect.Method m : o.getClass().getMethods()) {
            if (java.lang.reflect.Modifier.isStatic(m.getModifiers())) continue;
            String n = m.getName();
            String low = n.toLowerCase();
            if (!(low.contains("time") || low.contains("clock") || low.contains("day"))) continue;
            if (m.getParameterCount() > 0) {   // only the signature, nothing is called
                StringBuilder sb = new StringBuilder(label + "." + n + "(");
                Class<?>[] ps = m.getParameterTypes();
                for (int i = 0; i < ps.length; i++) sb.append(i > 0 ? ", " : "").append(ps[i].getSimpleName());
                out.add(sb.append(") -> ").append(m.getReturnType().getSimpleName()).toString());
                continue;
            }
            if (!(low.startsWith("get") || low.startsWith("is") || low.startsWith("has") || m.getReturnType().isPrimitive())) continue;
            String val;
            try {
                Object v = m.invoke(o);
                val = v == null ? "null" : (v instanceof Number || v instanceof Boolean || v instanceof String)
                        ? String.valueOf(v) : "<" + v.getClass().getSimpleName() + ">";
            } catch (ReflectiveOperationException | RuntimeException e) {
                val = "error";
            }
            out.add(label + "." + n + "() = " + val);
        }
    }

    /** Weather / biome requirements. Time of day is handled by the event's time slots (SkyEventType). */
    static boolean matches(SkyEventType type, ClientLevel level, LocalPlayer player) {
        boolean clear = level.getRainLevel(1.0F) < 0.3F;
        return switch (type) {
            case AURORA -> clear && isAuroraBiome(level, player);
            case WINDY_DAY -> true;   // weather does not interrupt the windy day
            default -> clear;
        };
    }

    /** The aurora appears only in these biomes (exact ids). */
    private static final List<String> AURORA_BIOMES = List.of(
            "minecraft:snowy_plains", "minecraft:snowy_taiga", "minecraft:ice_spikes", "minecraft:snowy_slopes",
            "minecraft:frozen_peaks", "minecraft:jagged_peaks", "minecraft:snowy_beach", "minecraft:frozen_river",
            "minecraft:frozen_ocean", "minecraft:deep_frozen_ocean");

    static boolean isAuroraBiome(ClientLevel level, LocalPlayer player) {
        Holder<Biome> biome = level.getBiome(player.blockPosition());
        for (String id : AURORA_BIOMES) {
            String path = id.substring(id.indexOf(':') + 1);
            if (biome.is(ResourceKey.create(Registries.BIOME, Identifier.fromNamespaceAndPath("minecraft", path)))) return true;
        }
        // fallback by the printed key, in case the lookup above does not match: "ResourceKey[... / minecraft:snowy_plains]"
        String key = biome.unwrapKey().map(Object::toString).orElse("");
        for (String id : AURORA_BIOMES) if (key.endsWith(" / " + id + "]")) return true;
        return false;
    }

    /** Kept for /skyevent debug. */
    static boolean isColdBiome(ClientLevel level, LocalPlayer player) {
        return isAuroraBiome(level, player);
    }

    /** 0..1, peaks at sunset (~12600) and sunrise (~23400). */
    static float twilightFactor(int tod) {
        return Math.max(bump(tod, 12600, 1500), bump(tod, 23400, 1500));
    }

    private static float bump(int t, int center, int width) {
        int d = Math.abs(t - center);
        d = Math.min(d, 24000 - d);
        float x = 1f - d / (float) width;
        return x <= 0f ? 0f : x * x * (3f - 2f * x);
    }
}
