package dev.skyevents;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

/**
 * A big textured billboard that drifts with the wind. Lifetime = path length / horizontal speed.
 * Far balloons are drawn semi-transparent and tinted towards the sky colour (light haze).
 */
final class BalloonParticle extends SingleQuadParticle {
    private static final int FADE = 100;

    private final float baseAlpha;
    private final float phase;
    private final double baseVy;

    BalloonParticle(ClientLevel level, double x, double y, double z, double vx, double vy, double vz,
                    TextureAtlasSprite sprite, float size, float baseAlpha, boolean haze, double path) {
        super(level, x, y, z, sprite);
        this.xd = vx;
        this.yd = vy;
        this.zd = vz;
        this.baseVy = vy;
        this.hasPhysics = false;
        this.gravity = 0F;
        this.friction = 1F;
        this.quadSize = size;
        this.baseAlpha = baseAlpha;
        this.phase = (float) (Math.random() * Math.PI * 2);
        double speed = Math.max(0.005, Math.sqrt(vx * vx + vz * vz));
        this.lifetime = (int) (path / speed);
        if (haze) this.setColor(0.80F, 0.87F, 0.97F);
        this.setAlpha(0F);
    }

    @Override
    public void tick() {
        this.yd = baseVy + Math.sin(this.age * 0.03 + phase) * 0.008;
        super.tick();
        float in = Math.min(1F, this.age / (float) FADE);
        float out = Math.min(1F, (this.lifetime - this.age) / (float) FADE);
        this.setAlpha(baseAlpha * Math.max(0F, Math.min(in, out)));
    }

    @Override
    public SingleQuadParticle.Layer getLayer() {
        return SingleQuadParticle.Layer.TRANSLUCENT;
    }
}
