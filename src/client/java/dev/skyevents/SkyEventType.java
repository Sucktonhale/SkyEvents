package dev.skyevents;

import java.util.List;
import java.util.function.Supplier;

/**
 * Every event has one or more time slots (time of day in ticks: 0 = morning, 6000 = noon, 12000 = sunset,
 * 13000 = start of the night, 18000 = midnight, 23000 = end of the night; 24000 ticks = one Minecraft day).
 * At the very beginning of a slot the event is rolled ONCE with the chance from the settings menu.
 * If it wins, it runs for a limited time (minDuration..maxDuration ticks, never longer than the slot).
 * At most SkyEventManager.MAX_SIMULTANEOUS events run at once; the others wait in a queue.
 */
public enum SkyEventType {
    METEOR_SHOWER("meteor_shower", new int[][] {{13000, 23000}}, 10000, 10000, 100, 200, 50, false, SkyEffects.MeteorShower::new),
    BRIGHT_STARS("bright_stars", new int[][] {{13000, 23000}}, 4000, 6000, 200, 200, 50, false, SkyEffects.Stars::new),
    SKY_LANTERNS("sky_lanterns", new int[][] {{13000, 23000}}, 3000, 5000, 100, 200, 50, false, SkyEffects.SkyLanterns::new),
    /**
     * Windy day: starts at the beginning of the morning slot and lasts until the evening. Default chance 5% per day,
     * i.e. about once in 20 days. Balloons drift across the sky. Does not use up one of the 2 event places.
     */
    WINDY_DAY("windy_day", new int[][] {{0, 12000}}, 13000, 13000, 300, 300, 5, true, SkyEffects.WindyDay::new),
    /** Twilight tint: evening and dawn. */
    GREEN_TWILIGHT("green_twilight", new int[][] {{11500, 14000}, {21800, 24000}}, 2000, 3000, 200, 300, 50, false, SkyEffects.Noop::new),
    /** Daytime event: starts in the morning, lasts the whole day. */
    BREEZE("breeze", new int[][] {{0, 12000}}, 4000, 8000, 200, 200, 50, false, SkyEffects.Breeze::new),
    AURORA("aurora", new int[][] {{13000, 23000}}, 4000, 6000, 200, 300, 50, false, SkyEffects.Aurora::new);

    /** Length of a command-started event (/skyevent start), ticks. */
    public static final int FORCED_DURATION = 2400;
    /** The roll happens only during the first ticks of a slot (30 s), the check runs once per second. */
    public static final int START_GRACE = 600;

    public final String id;
    public final int minDuration, maxDuration, fadeIn, fadeOut;
    /** Default chance in percent (the settings menu changes it). */
    public final int defaultPercent;
    /** true = this event does not count towards SkyEventManager.MAX_SIMULTANEOUS. */
    public final boolean ignoresLimit;
    private final int[][] windows;
    private final Supplier<SkyEffect> factory;

    SkyEventType(String id, int[][] windows, int minDuration, int maxDuration, int fadeIn, int fadeOut,
                 int defaultPercent, boolean ignoresLimit, Supplier<SkyEffect> factory) {
        this.id = id;
        this.windows = windows;
        this.minDuration = minDuration;
        this.maxDuration = maxDuration;
        this.fadeIn = fadeIn;
        this.fadeOut = fadeOut;
        this.defaultPercent = defaultPercent;
        this.ignoresLimit = ignoresLimit;
        this.factory = factory;
    }

    /** Ticks since the start of the slot that contains {@code tod}, or -1 if tod is outside all slots. */
    public int offset(int tod) {
        for (int[] w : windows) {
            int len = ((w[1] - w[0]) % 24000 + 24000) % 24000;
            if (len == 0) len = 24000;
            int off = ((tod - w[0]) % 24000 + 24000) % 24000;
            if (off < len) return off;
        }
        return -1;
    }

    /** How long an event started with /skyevent start runs (the windy day lasts the whole day). */
    public int forcedDuration() {
        return this == WINDY_DAY ? 12000 : FORCED_DURATION;
    }

    /** Ticks left until the end of the slot that contains tod (0 if tod is outside every slot). */
    public int remaining(int tod) {
        for (int[] w : windows) {
            int len = ((w[1] - w[0]) % 24000 + 24000) % 24000;
            if (len == 0) len = 24000;
            int off = ((tod - w[0]) % 24000 + 24000) % 24000;
            if (off < len) return len - off;
        }
        return 0;
    }

    public boolean inWindow(int tod) {
        return offset(tod) >= 0;
    }

    public SkyEffect createEffect() {
        return factory.get();
    }

    public static SkyEventType byId(String id) {
        for (SkyEventType t : values()) if (t.id.equals(id)) return t;
        return null;
    }

    public static List<String> ids() {
        return java.util.Arrays.stream(values()).map(t -> t.id).toList();
    }
}
