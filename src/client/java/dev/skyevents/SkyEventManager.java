package dev.skyevents;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;

public final class SkyEventManager {
    /** At most this many events run at the same time (a command-started event ignores the limit). */
    static final int MAX_SIMULTANEOUS = 2;

    private static final RandomSource RNG = RandomSource.create();
    private static final List<ActiveEvent> ACTIVE = new ArrayList<>();
    /** Events that won their roll but wait for a free place (max 2 at once). */
    private static final List<SkyEventType> QUEUE = new ArrayList<>();
    /** true = the next start of this event's time slot has not been rolled yet. */
    private static final EnumMap<SkyEventType, Boolean> ARMED = new EnumMap<>(SkyEventType.class);
    private static ClientLevel lastLevel;
    private static int checkTimer;
    private static int lastTod = -1;

    private SkyEventManager() {}

    public static void tick(Minecraft mc) {
        ClientLevel level = mc.level;
        LocalPlayer player = mc.player;
        if (level == null || player == null) {
            reset();
            return;
        }
        if (level != lastLevel) {
            reset();
            lastLevel = level;
        }
        if (mc.isPaused()) return;
        if (level.dimension() != Level.OVERWORLD) {
            ACTIVE.clear();
            QUEUE.clear();
            ARMED.clear();
            SkyState.set(0f, 0f, 0f, 0f);
            return;
        }

        int tod = SkyConditions.timeOfDay(level);
        if (++checkTimer >= 20) {
            checkTimer = 0;
            check(level, player, tod);
        }

        float green = 0f, sunset = 0f, glow = 0f, stars = 0f;
        for (Iterator<ActiveEvent> it = ACTIVE.iterator(); it.hasNext(); ) {
            ActiveEvent ev = it.next();
            ev.tick(level, player, RNG, tod);
            if (ev.type == SkyEventType.GREEN_TWILIGHT) {
                green = Math.max(green, ev.strength * (ev.forced ? 1f : SkyConditions.twilightFactor(tod)));
                sunset = Math.max(sunset, ev.strength);                      // the game itself fades the glow in and out
                if (ev.forced) glow = Math.max(glow, 0.85f * ev.strength);   // so a command-started event is visible at noon too
            }
            if (ev.type == SkyEventType.BRIGHT_STARS) stars = ev.strength;
            if (ev.finished()) {
                SkyEventsClient.LOGGER.info("[end] {} after {} ticks", ev.type.id, ev.age);
                it.remove();
            }
        }
        SkyState.set(green, sunset, glow, stars);
    }

    /** Runs once per second. */
    private static void check(ClientLevel level, LocalPlayer player, int tod) {
        // the time was changed (/time set, sleeping): a slot we jumped into is rolled even if we are not at its very start
        int delta = lastTod < 0 ? 0 : ((tod - lastTod + 36000) % 24000) - 12000;
        boolean jumped = Math.abs(delta) > 60;
        lastTod = tod;

        for (ActiveEvent ev : ACTIVE) {
            ev.ok = ev.forced || SkyConditions.matches(ev.type, level, player);
        }

        List<SkyEventType> order = new ArrayList<>(List.of(SkyEventType.values()));
        Collections.shuffle(order, new java.util.Random(RNG.nextLong()));   // random queue order

        for (SkyEventType type : order) {
            int off = type.offset(tod);   // the roll depends on the clock only; sky / weather / biome are checked when the event starts

            // first look at this event (joined the world): it may roll only if we are right at the start of a slot
            Boolean armed = ARMED.get(type);
            if (armed == null) armed = off < 0 || off < SkyEventType.START_GRACE;

            if (off < 0) {
                ARMED.put(type, true);   // outside the slot: wait for the next start
                continue;
            }
            if (!armed || (off >= SkyEventType.START_GRACE && !jumped)) {
                if (armed) {
                    SkyEventsClient.LOGGER.info("[miss] {}: the start of the slot (first {} ticks) was missed, tod={}, no roll this time",
                            type.id, SkyEventType.START_GRACE, tod);
                }
                ARMED.put(type, false);  // inside a slot that was already rolled (or joined in the middle of it)
                continue;
            }

            ARMED.put(type, false);      // one roll per slot
            if (isActive(type) || QUEUE.contains(type)) continue;
            boolean win = RNG.nextFloat() < SkyConfig.chance(type);
            SkyEventsClient.LOGGER.info("[roll] {}: tod={}, chance={}% -> {}", type.id, tod,
                    Math.round(SkyConfig.chance(type) * 100), win ? "WON (queued)" : "lost");
            if (!win) continue;
            QUEUE.add(type);
        }

        // an event whose slot is over is dropped; free places are given out in queue order
        QUEUE.removeIf(t -> !t.inWindow(tod));
        for (Iterator<SkyEventType> it = QUEUE.iterator(); it.hasNext(); ) {
            SkyEventType t = it.next();
            if (!t.ignoresLimit && limitedCount() >= MAX_SIMULTANEOUS) continue;   // the windy day never waits
            // wait WITHOUT holding a place until weather / biome / sky allow it (e.g. the aurora needs a cold biome)
            if (!SkyConditions.matches(t, level, player) || !SkyConditions.skyAgrees(t, level)) continue;
            it.remove();
            int left = t.remaining(tod);
            if (left < 600) {   // too little of the slot is left to show anything
                SkyEventsClient.LOGGER.info("[drop] {}: only {} ticks of the slot are left", t.id, left);
                continue;
            }
            int len = Math.min(range(t.minDuration, t.maxDuration), left);   // never longer than the slot
            SkyEventsClient.LOGGER.info("[start] {} for {} ticks (tod={})", t.id, len, tod);
            ACTIVE.add(new ActiveEvent(t, false, len));
        }
    }

    /** Running events that count towards MAX_SIMULTANEOUS. */
    private static int limitedCount() {
        int n = 0;
        for (ActiveEvent ev : ACTIVE) if (!ev.type.ignoresLimit) n++;
        return n;
    }

    private static int range(int min, int max) {
        return min + RNG.nextInt(Math.max(1, max - min + 1));
    }

    public static boolean isActive(SkyEventType type) {
        for (ActiveEvent ev : ACTIVE) if (ev.type == type && !ev.stopped) return true;
        return false;
    }

    public static void forceStart(SkyEventType type) {
        for (ActiveEvent ev : ACTIVE) if (ev.type == type) ev.stop();
        QUEUE.remove(type);
        ACTIVE.add(new ActiveEvent(type, true, type.forcedDuration()));
    }

    public static void stopAll() {
        QUEUE.clear();
        for (ActiveEvent ev : ACTIVE) ev.stop();
    }

    /** For /skyevent debug: why an event does or does not run right now. */
    static List<String> debugLines(ClientLevel level) {
        int tod = SkyConditions.timeOfDay(level);
        List<String> out = new ArrayList<>();
        out.add("tod=" + tod + " (compare with /time query daytime), daylight=" + SkyConditions.daylightInfo(level) + ", places used " + limitedCount() + "/" + MAX_SIMULTANEOUS
                + ", queue=" + QUEUE.stream().map(t -> t.id).toList());
        var player = Minecraft.getInstance().player;
        if (player != null) {
            out.add("biome=" + level.getBiome(player.blockPosition()).unwrapKey().map(Object::toString).orElse("?")
                    + ", cold=" + SkyConditions.isColdBiome(level, player) + ", rain=" + level.getRainLevel(1.0F));
        }
        for (SkyEventType t : SkyEventType.values()) {
            StringBuilder sb = new StringBuilder(t.id).append(": chance ").append(Math.round(SkyConfig.chance(t) * 100)).append("%")
                    .append(", slot offset ").append(t.offset(tod))
                    .append(", sky agrees ").append(SkyConditions.skyAgrees(t, level))
                    .append(", conditions ok ").append(player != null && SkyConditions.matches(t, level, player))
                    .append(", roll armed ").append(ARMED.get(t));
            for (ActiveEvent ev : ACTIVE) {
                if (ev.type == t) {
                    sb.append(" | ACTIVE age ").append(ev.age).append("/").append(ev.duration)
                            .append(", strength ").append(Math.round(ev.strength * 100) / 100f)
                            .append(", weather ok ").append(ev.ok).append(", in slot ").append(ev.inSlot);
                }
            }
            out.add(sb.toString());
        }
        return out;
    }

    public static List<String> activeIds() {
        return ACTIVE.stream().map(ev -> ev.type.id).toList();
    }

    private static void reset() {
        ACTIVE.clear();
        QUEUE.clear();
        ARMED.clear();
        lastLevel = null;
        checkTimer = 0;
        lastTod = -1;
        SkyState.set(0f, 0f, 0f, 0f);
    }
}
