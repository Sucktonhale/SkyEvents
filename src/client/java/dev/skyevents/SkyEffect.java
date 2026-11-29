package dev.skyevents;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.RandomSource;

public interface SkyEffect {
    /** Called every client tick while the event exists. intensity is 0..1 (fade in / fade out). */
    void tick(ClientLevel level, LocalPlayer player, RandomSource random, float intensity);

    /** Called once when the event starts: how many ticks it will run at most. */
    default void begin(int durationTicks) {}

    /** True if the event was started by the /skyevent command (it ignores the time of day, weather and biome). */
    default void setForced(boolean forced) {}

    /** The event is removed only when this returns true (lets lanterns finish flying). */
    default boolean isDone() {
        return true;
    }
}
