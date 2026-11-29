package dev.skyevents;

import net.minecraft.client.renderer.state.level.SkyRenderState;
import net.minecraft.util.Mth;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.joml.Vector4f;
import org.joml.Vector4fc;

/**
 * Applies SkyState to the sky render state (SkyRenderState, filled by SkyRenderer.extractRenderState).
 * In 26.3 skyColor is a Vector3fc and sunriseAndSunsetColor a Vector4fc (rgb + the strength of the glow in w);
 * they are replaced by new vectors, the fields themselves are not ints.
 */
public final class SkyStateReflect {
    private static volatile int calls;
    private static boolean failed;

    private static final float SUNSET_R = 0.30F, SUNSET_G = 1.00F, SUNSET_B = 0.56F;   // green sunrise / sunset
    private static final float SKY_R = 0.18F, SKY_G = 0.75F, SKY_B = 0.48F;            // green tint of the sky itself

    private SkyStateReflect() {}

    public static void apply(SkyRenderState state) {
        calls++;
        if (failed || state == null) return;
        float green = SkyState.green();
        float sunset = SkyState.sunset();
        float stars = SkyState.stars();
        if (green <= 0.001f && sunset <= 0.001f && stars <= 0.001f) return;
        try {
            Vector4fc c = state.sunriseAndSunsetColor;
            if (sunset > 0.001f && c != null) {
                float t = 0.95f * sunset;
                // w = strength of the glow: the game makes it 0 outside the real twilight; a command-started event forces it
                state.sunriseAndSunsetColor = new Vector4f(
                        Mth.lerp(t, c.x(), SUNSET_R), Mth.lerp(t, c.y(), SUNSET_G), Mth.lerp(t, c.z(), SUNSET_B),
                        Math.max(c.w(), SkyState.forcedGlow()));
            }
            Vector3fc s = state.skyColor;
            if (green > 0.001f && s != null) {
                float t = 0.2f * green;   // only a light tint: the sunrise / sunset glow is what should turn green
                state.skyColor = new Vector3f(Mth.lerp(t, s.x(), SKY_R), Mth.lerp(t, s.y(), SKY_G), Mth.lerp(t, s.z(), SKY_B));
            }
            if (stars > 0.001f && state.starBrightness > 0f) {
                state.starBrightness = Mth.lerp(0.85f * stars, state.starBrightness, 1f);
            }
        } catch (RuntimeException e) {
            failed = true;
            SkyEventsClient.LOGGER.warn("Sky tint disabled: {}", e.toString());
        }
    }

    /** Diagnostics for /skyevent status. */
    public static String status() {
        if (failed) return "hook found, but applying the tint failed (see log)";
        if (calls == 0) return "renderer hook NOT active (SkyRenderer.extractRenderState was never called)";
        return "renderer hook active (" + calls + " calls)";
    }
}
