package dev.skyevents;

import net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry;
import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * Picture based sky objects (lanterns, meteors): one camera-facing textured quad per object.
 * Textures: assets/skyevents/textures/particle/*.png, sprite lists: assets/skyevents/particles/*.json.
 *
 * The objects are driven by the effects (SkyEffects): they call moveTo() every tick and keepAlive(),
 * so if an effect stops being ticked (event removed, dimension change) the quad disappears by itself.
 */
final class SkyParticles {
    private SkyParticles() {}

    private static SpriteSet lanternSprites, meteorSprites, supernovaSprites, balloonSprites, hotAirSprites, trailSprites, glowSprites, stripSprites;

    static void register() {
        ParticleProviderRegistry reg = ParticleProviderRegistry.getInstance();

        SimpleParticleType lantern = type("lantern");
        reg.register(lantern, sprites -> {
            lanternSprites = sprites;
            return (options, level, x, y, z, vx, vy, vz, random) -> new SkyPuff(level, x, y, z, sprites.get(0, 1), 1.0F);
        });

        SimpleParticleType supernova = type("supernova");
        reg.register(supernova, sprites -> {
            supernovaSprites = sprites;
            return (options, level, x, y, z, vx, vy, vz, random) -> new SkyPuff(level, x, y, z, sprites.get(0, 1), 1.0F);
        });

        SimpleParticleType balloon = type("balloon");
        reg.register(balloon, sprites -> {
            balloonSprites = sprites;
            return (options, level, x, y, z, vx, vy, vz, random) -> new SkyPuff(level, x, y, z, sprites.get(0, 14), 1.0F);
        });

        SimpleParticleType hotAir = type("hot_air_balloon");
        reg.register(hotAir, sprites -> {
            hotAirSprites = sprites;
            return (options, level, x, y, z, vx, vy, vz, random) -> new SkyPuff(level, x, y, z, sprites.get(0, 1), 1.0F);
        });

        SimpleParticleType trail = type("meteor_trail");
        reg.register(trail, sprites -> {
            trailSprites = sprites;
            return (options, level, x, y, z, vx, vy, vz, random) -> new SkyPuff(level, x, y, z, sprites.get(0, 1), 1.0F);
        });

        SimpleParticleType glow = type("sky_glow");
        reg.register(glow, sprites -> {
            glowSprites = sprites;
            return (options, level, x, y, z, vx, vy, vz, random) -> new SkyPuff(level, x, y, z, sprites.get(0, 1), 1.0F);
        });

        SimpleParticleType strip = type("aurora_strip");
        reg.register(strip, sprites -> {
            stripSprites = sprites;
            return (options, level, x, y, z, vx, vy, vz, random) -> new SkyPuff(level, x, y, z, sprites.get(0, 3), 1.0F);
        });

        SimpleParticleType meteor = type("meteor");
        reg.register(meteor, sprites -> {
            meteorSprites = sprites;
            return (options, level, x, y, z, vx, vy, vz, random) -> new SkyPuff(level, x, y, z, sprites.get(0, 2), 1.0F);
        });
    }

    private static SimpleParticleType type(String name) {
        return Registry.register(BuiltInRegistries.PARTICLE_TYPE,
                Identifier.fromNamespaceAndPath(SkyEventsClient.MOD_ID, name), FabricParticleTypes.simple());
    }

    /** half = half of the quad width in blocks (vanilla particles use the same convention). */
    static SkyPuff lantern(ClientLevel level, double x, double y, double z, float half) {
        return spawn(level, lanternSprites, 0, 1, x, y, z, half);
    }

    /** hypernova.png: a star sprite hanging in the sky (the "Supernovae" event). */
    static SkyPuff supernova(ClientLevel level, double x, double y, double z, float half) {
        return spawn(level, supernovaSprites, 0, 1, x, y, z, half);
    }

    /** variant: 0 = meteor1.png, 1 = meteor2.png, 2 = meteor3.png */
    static SkyPuff meteor(ClientLevel level, int variant, double x, double y, double z, float half) {
        return spawn(level, meteorSprites, variant, 2, x, y, z, half);
    }

    /**
     * One piece of a meteor tail: a glowing dot that stays where it was born and fades out by itself:
     * smaller, dimmer and redder with every tick, so the whole tail gets dimmer towards its end.
     */
    static SkyPuff meteorTrail(ClientLevel level, double x, double y, double z, float half, int life, float alpha) {
        SkyPuff p = spawn(level, trailSprites, 0, 1, x, y, z, half);
        if (p != null) {
            p.asTrail(life, alpha, half);
            p.anchorToSky();
        }
        return p;
    }

    /** A big soft glow (sky_glow.png), tinted in code: the horizon glow of the green twilight. */
    static SkyPuff skyGlow(ClientLevel level, double x, double y, double z, float half) {
        return spawn(level, glowSprites, 0, 1, x, y, z, half);
    }

    /** One thin vertical strip of the aurora. variant 0..14 = aurora_strip1..15.png. */
    static SkyPuff auroraStrip(ClientLevel level, int variant, double x, double y, double z, float half) {
        return spawn(level, stripSprites, variant, 14, x, y, z, half);
    }

    /** Small balloon. variant: 0 = red, 1 = green, 2 = blue, 3 = yellow. */
    static SkyPuff balloon(ClientLevel level, int variant, double x, double y, double z, float half) {
        return spawn(level, balloonSprites, variant, 3, x, y, z, half);
    }

    /** Hot air balloon. variant: 0 = red/yellow, 1 = blue/green. */
    static SkyPuff hotAirBalloon(ClientLevel level, int variant, double x, double y, double z, float half) {
        return spawn(level, hotAirSprites, variant, 1, x, y, z, half);
    }

    private static SkyPuff spawn(ClientLevel level, SpriteSet set, int index, int max,
                                 double x, double y, double z, float half) {
        if (set == null) return null;   // resources not loaded yet
        SkyPuff p = new SkyPuff(level, x, y, z, set.get(index, max), half);
        // ParticleEngine.add() skips the ~32 block distance limit of addParticle()
        Minecraft.getInstance().particleEngine.add(p);
        return p;
    }

    static final class SkyPuff extends SingleQuadParticle {
        SkyPuff(ClientLevel level, double x, double y, double z, TextureAtlasSprite sprite, float half) {
            super(level, x, y, z, sprite);
            this.quadSize = half;
            this.hasPhysics = false;
            this.gravity = 0.0F;
            this.lifetime = 5;
        }

        private int trailLife;
        private float trailAlpha, trailHalf;
        private boolean anchored;
        private double anchorX, anchorY, anchorZ;

        /**
         * The quad moves together with the player, so it stays at the same place of the sky dome and can never be
         * reached or passed (like the stars).
         */
        void anchorToSky() {
            var player = Minecraft.getInstance().player;
            if (player == null) return;
            anchored = true;
            anchorX = player.getX();
            anchorY = player.getY();
            anchorZ = player.getZ();
        }

        /** Turns the quad into a self-fading tail piece (see meteorTrail). */
        void asTrail(int life, float alpha, float half) {
            this.trailLife = life;
            this.lifetime = life;
            this.trailAlpha = alpha;
            this.trailHalf = half;
            this.alpha = alpha;
        }

        /** Teleports the quad; the previous position is kept for smooth interpolation between ticks. */
        void moveTo(double nx, double ny, double nz) {
            this.xo = this.x;
            this.yo = this.y;
            this.zo = this.z;
            this.setPos(nx, ny, nz);
        }

        /** Must be called every tick by the owner, otherwise the quad dies after ~5 ticks. */
        void keepAlive() {
            this.lifetime = this.age + 5;
        }

        /** Changes the size (half of the quad width, blocks). */
        void setHalf(float half) {
            this.quadSize = half;
        }

        /** Colour multiplier (1,1,1 = the picture as it is); used for the haze on far balloons. */
        void tint(float r, float g, float b) {
            this.rCol = r;
            this.gCol = g;
            this.bCol = b;
        }

        void setFade(float a) {
            this.alpha = Mth.clamp(a, 0.0F, 1.0F);
        }

        @Override
        public void tick() {
            if (this.age++ >= this.lifetime) {
                this.remove();
                return;
            }
            if (this.anchored) {
                var player = Minecraft.getInstance().player;
                if (player != null) {
                    double dx = player.getX() - anchorX, dy = player.getY() - anchorY, dz = player.getZ() - anchorZ;
                    anchorX = player.getX();
                    anchorY = player.getY();
                    anchorZ = player.getZ();
                    this.moveTo(this.x + dx, this.y + dy, this.z + dz);
                }
            }
            if (this.trailLife > 0) {
                float k = 1.0F - this.age / (float) this.trailLife;   // 1 = just born (near the head), 0 = end of the tail
                this.alpha = this.trailAlpha * k * k;
                this.quadSize = this.trailHalf * (0.35F + 0.65F * k);
                this.gCol = 0.95F - 0.55F * (1.0F - k);   // yellow-white near the head, deep orange further back
                this.bCol = 0.65F - 0.55F * (1.0F - k);
            }
        }

        @Override
        public Layer getLayer() {
            return Layer.TRANSLUCENT;
        }

        /**
         * Full bright, so the pictures glow at night. No @Override on purpose: the method name differs between
         * versions, so both names are provided; whichever one the game has overrides, the other is just unused.
         */
        public int getLightColor(float partialTick) {
            return 0xF000F0;
        }

        public int getLightCoords(float partialTick) {
            return 0xF000F0;
        }

        /** No @Override on purpose: keeps large quads visible when their center leaves the screen. */
        public boolean shouldCull() {
            return false;
        }
    }
}
