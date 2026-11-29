package dev.skyevents.mixin;

import dev.skyevents.SkyStateReflect;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * SkyRenderer.extractRenderState(ClientLevel, float, Camera, SkyRenderState) fills the SkyRenderState
 * (skyColor, sunriseAndSunsetColor, starBrightness). We patch it at the end, so the real sunrise / sunset turns green.
 */
@Mixin(SkyRenderer.class)
public abstract class SkyRendererMixin {
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void skyevents$tint(ClientLevel level, float partialTick, Camera camera, SkyRenderState state, CallbackInfo ci) {
        SkyStateReflect.apply(state);
    }
}
