package dev.skyevents;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.RandomSource;

final class ActiveEvent {
    final SkyEventType type;
    final SkyEffect effect;
    final boolean forced;   // started by command: ignores time slot, biome and weather
    final int duration;     // ticks the event may run (wall time, a pause for rain is included)
    int age;
    float strength;         // 0..1, smooth fade in/out
    boolean ok = true;      // weather / biome still match (the event pauses and fades while they do not)
    boolean inSlot = true;  // still within its duration and (unless forced) inside its time slot
    boolean stopped;

    ActiveEvent(SkyEventType type, boolean forced, int duration) {
        this.type = type;
        this.effect = type.createEffect();
        this.forced = forced;
        this.duration = duration;
        this.effect.begin(duration);
        this.effect.setForced(forced);
    }

    boolean running() {
        return ok && inSlot && !stopped;
    }

    void tick(ClientLevel level, LocalPlayer player, RandomSource random, int tod) {
        age++;
        inSlot = age < duration && (forced || (type.inWindow(tod) && SkyConditions.skyAgrees(type, level)));
        if (running()) strength = Math.min(1f, strength + 1f / type.fadeIn);
        else strength = Math.max(0f, strength - 1f / type.fadeOut);
        effect.tick(level, player, random, strength);
    }

    void stop() {
        stopped = true;
    }

    /** Over: the duration or the slot ended (or stop was requested), everything has faded out. A pause for rain does not end the event. */
    boolean finished() {
        return (stopped || !inSlot) && strength <= 0f && effect.isDone();
    }
}
