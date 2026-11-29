# Sky Events (Fabric, Minecraft 26.3)

Client-side mod. Copy `src/main` into a fresh Fabric 26.3 template (https://fabricmc.net/develop),
keep the template's build.gradle / gradle.properties.

Test command: `/skyevent start <meteor_shower|aurora|green_twilight|sky_lanterns|breeze|bright_stars|ufo>`, `/skyevent stop`, `/skyevent list`.
Tuning: SkyEventType (durations, cooldowns, chances), SkyEventManager.OVERLAP_CHANCE (rare overlaps).

`/skyevent status` shows whether the sky renderer hook (green twilight, bright stars) works on your build.
If it says NOT active, fix the signature in `mixin/SkyRendererMixin.java` (and field names in `SkyStateReflect`) against the 26.3 sources.
The other four events (meteors, aurora, lanterns, breeze) are pure particles and do not depend on the hook.

UFO: very rare night event (a huge saucer on the horizon). Rarity: SkyEventType.UFO (startChance 0.0025/s, cooldown 60000-150000 ticks).
