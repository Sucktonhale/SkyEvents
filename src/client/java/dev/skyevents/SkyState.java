package dev.skyevents;

/** Values read by the sky renderer mixin. */
public final class SkyState {
    private static volatile float green;      // how green the sky colour gets (0..1)
    private static volatile float sunset;     // how green the sunrise/sunset glow gets (0..1)
    private static volatile float forcedGlow; // >0: draw the glow even outside the real twilight (command-started event)
    private static volatile float stars;

    private SkyState() {}

    static void set(float greenSky, float greenSunset, float glowBoost, float starBoost) {
        green = greenSky;
        sunset = greenSunset;
        forcedGlow = glowBoost;
        stars = starBoost;
    }

    public static float green() { return green; }
    public static float sunset() { return sunset; }
    public static float forcedGlow() { return forcedGlow; }
    public static float stars() { return stars; }
}
