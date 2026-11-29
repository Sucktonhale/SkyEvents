package dev.skyevents;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Particle based sky effects. Far away particles are spawned with addAlwaysVisibleParticle,
 * otherwise the game skips particles that are further than ~32 blocks.
 */
final class SkyEffects {
    private SkyEffects() {}

    private static final double TAU = Math.PI * 2.0;

    private static void sky(ClientLevel l, ParticleOptions o, double x, double y, double z, double vx, double vy, double vz) {
        l.addAlwaysVisibleParticle(o, x, y, z, vx, vy, vz);
    }

    private static int rgb(int a, int b, float t) {
        int r = (int) Mth.lerp(t, (a >> 16) & 255, (b >> 16) & 255);
        int g = (int) Mth.lerp(t, (a >> 8) & 255, (b >> 8) & 255);
        int bl = (int) Mth.lerp(t, a & 255, b & 255);
        return (r << 16) | (g << 8) | bl;
    }

    // ------------------------------------------------------------------ meteors

    /**
     * Meteors fly high above the player in STRAIGHT lines, each group in its own random direction. Their position is
     * stored relative to the player (and the tail is anchored to the sky as well), so they can never be reached or
     * passed, whatever the player does - like the supernovae. Groups of 2-4, two groups every 5-6 seconds all night.
     */
    static final class MeteorShower implements SkyEffect {
        private static final class Meteor {
            double ox, oy, oz, vx, vy, vz;   // offset from the player and the velocity (blocks / blocks per tick)
            double x, y, z;                  // current world position (recomputed every tick)
            int age, life, delay, variant;
            boolean fireball;
            SkyParticles.SkyPuff head;       // the picture (meteor1/2/3.png)
        }

        private static final int GROUPS_PER_LAUNCH = 2;              // groups launched at the same moment
        private static final int LAUNCH_MIN = 100, LAUNCH_MAX = 120; // ticks between launches (5-6 seconds)
        private static final int TRAIL_LIFE = 30;                    // ticks until a piece of the tail is gone
        private static final float TRAIL_HALF = 0.6F, FIREBALL_TRAIL_HALF = 1.0F;
        /** Half width of the head picture in blocks, per variant: meteor1, meteor2, meteor3 (fireball). */
        private static final float[] HEAD_SIZE = {2.5F, 1.4F, 2.0F};

        private final List<Meteor> meteors = new ArrayList<>();
        private int launchTimer;

        @Override
        public void tick(ClientLevel level, LocalPlayer p, RandomSource r, float intensity) {
            if (intensity > 0.3f && --launchTimer <= 0) {
                launchTimer = LAUNCH_MIN + r.nextInt(LAUNCH_MAX - LAUNCH_MIN + 1);
                for (int g = 0; g < GROUPS_PER_LAUNCH; g++) spawnGroup(r);
            }

            for (Iterator<Meteor> it = meteors.iterator(); it.hasNext(); ) {
                Meteor m = it.next();
                if (m.delay > 0) {   // members of a group start one after another
                    m.delay--;
                    continue;
                }
                m.ox += m.vx;
                m.oy += m.vy;
                m.oz += m.vz;
                m.x = p.getX() + m.ox;
                m.y = p.getY() + m.oy;
                m.z = p.getZ() + m.oz;
                if (m.head == null && m.age == 0) {
                    m.head = SkyParticles.meteor(level, m.variant, m.x, m.y, m.z, HEAD_SIZE[m.variant]);
                    if (m.head != null) m.head.setFade(0f);
                }
                m.age++;

                float vis = Math.min(1f, Math.min(m.age / 6f, (m.life - m.age) / 14f));
                if (m.head != null) {
                    m.head.moveTo(m.x, m.y, m.z);
                    m.head.setFade(vis);
                    m.head.keepAlive();
                }
                SkyParticles.meteorTrail(level, m.x, m.y, m.z, m.fireball ? FIREBALL_TRAIL_HALF : TRAIL_HALF, TRAIL_LIFE, 0.9f * vis);

                if (m.age >= m.life) {
                    if (m.fireball) {
                        for (int i = 0; i < 10; i++) {
                            sky(level, ParticleTypes.FLAME, m.x, m.y, m.z,
                                    (r.nextDouble() - 0.5) * 0.4, (r.nextDouble() - 0.5) * 0.4, (r.nextDouble() - 0.5) * 0.4);
                        }
                    }
                    if (m.head != null) m.head.remove();
                    it.remove();
                }
            }
        }

        /**
         * 2-4 meteors that fly the same straight way, side by side, one after another. The middle of the flight is
         * within 30 blocks of the point straight above the player, 75-105 blocks up.
         */
        private void spawnGroup(RandomSource r) {
            double ang = r.nextDouble() * TAU, rad = r.nextDouble() * 30;
            double midX = Math.cos(ang) * rad, midZ = Math.sin(ang) * rad;
            double midY = 75 + r.nextDouble() * 30;

            double heading = r.nextDouble() * TAU;                // any direction, but a straight line
            double hx = Math.cos(heading), hz = Math.sin(heading);
            double speed = 0.8 + r.nextDouble() * 0.4;            // blocks per tick
            double fall = -(0.05 + r.nextDouble() * 0.12);        // slight downward slope

            int n = 2 + r.nextInt(3);
            for (int i = 0; i < n; i++) {
                Meteor m = new Meteor();
                double side = (i - (n - 1) / 2.0) * (6 + r.nextDouble() * 4);   // across the flight direction
                double sp = speed * (0.9 + r.nextDouble() * 0.2);
                m.life = 60 + r.nextInt(40);
                m.vx = hx * sp;
                m.vz = hz * sp;
                m.vy = sp * fall;
                // start so that the middle of the flight is near the mid point
                m.ox = midX - hz * side - m.vx * m.life * 0.5 + (r.nextDouble() - 0.5) * 3;
                m.oz = midZ + hx * side - m.vz * m.life * 0.5 + (r.nextDouble() - 0.5) * 3;
                m.oy = midY - m.vy * m.life * 0.5 + (r.nextDouble() - 0.5) * 6;
                m.delay = i * (6 + r.nextInt(10)) + r.nextInt(6);
                m.fireball = r.nextInt(10) == 0;
                m.variant = m.fireball ? 2 : r.nextInt(2);   // ordinary: meteor1 / meteor2, fireball: meteor3
                meteors.add(m);
            }
        }

        @Override
        public boolean isDone() {
            return meteors.isEmpty();
        }
    }

    // ------------------------------------------------------------------ aurora

    /**
     * The aurora: a row of thin vertical strips (one pixel wide, with gaps between them)
     * (each one a different picture from the 15 you drew, never two identical neighbours) on the sky dome in the north, like the supernovae (recomputed from the player's position every tick, so it cannot
     * be reached). Neighbouring strips are tied into groups of 3-4 that breathe together: they grow and shrink
     * (the bottom edge stays) and at the same time fade in and out of a light haze, which makes the curtain shimmer.
     */
    static final class Aurora implements SkyEffect {
        // Every strip is a square quad that is mostly transparent: the cost is the number of screen pixels the quads cover
        // (overdraw), not the number of particles. Fewer and smaller quads = much less GPU work.
        private static final int STRIPS = 44;
        private static final int VARIANTS = 15;            // aurora_strip1..15.png
        private static final double DIST = 85;             // blocks
        private static final float HEIGHT = 14F;           // half height of a strip at full size, blocks
        private static final float STRIP_ALPHA = 0.85F;    // opacity of a strip at full strength
        private static final double SPREAD = 0.78;         // half width of the curtain, radians
        private static final float[] HAZE = {0.75F, 0.90F, 0.95F};   // colour the strips fade towards inside the haze

        private final SkyParticles.SkyPuff[] strips = new SkyParticles.SkyPuff[STRIPS];
        private final int[] group = new int[STRIPS];
        private final int[] variant = new int[STRIPS];
        private double[] phase;                            // per group
        private double base = Double.NaN, curve;
        private int t;

        private void init(RandomSource r) {
            base = -Math.PI / 2 + (r.nextDouble() - 0.5) * 1.4;   // roughly north (-Z)
            curve = 0.4 + r.nextDouble() * 0.6;
            int g = 0, left = 0;
            double[] ph = new double[STRIPS];
            for (int i = 0; i < STRIPS; i++) {
                if (left == 0) {                                  // a new group of 3-4 neighbours (they breathe together)
                    left = 3 + r.nextInt(2);
                    g++;
                    ph[g] = r.nextDouble() * TAU;
                }
                group[i] = g;
                left--;
                // every strip has its own picture, and a picture never stands next to the same one
                // (it also differs from the strip before the previous one, so the curtain does not look repetitive)
                int prev1 = i > 0 ? variant[i - 1] : -1, prev2 = i > 1 ? variant[i - 2] : -1;
                int v;
                do {
                    v = r.nextInt(VARIANTS);
                } while (v == prev1 || v == prev2);
                variant[i] = v;
            }
            phase = ph;
        }

        @Override
        public void tick(ClientLevel level, LocalPlayer p, RandomSource r, float intensity) {
            if (phase == null) init(r);
            t++;

            for (int i = 0; i < STRIPS; i++) {
                double u = i / (STRIPS - 1.0) * 2.0 - 1.0;                        // -1..1 along the curtain
                double ph = phase[group[i]];
                double breathe = 0.5 + 0.5 * Math.sin(t * 0.035 + ph);            // 0..1, the same for the whole group
                double hazeK = 0.5 + 0.5 * Math.sin(t * 0.022 + ph * 1.7);        // 0 = inside the haze, 1 = clear

                double az = base + u * SPREAD + Math.sin(t * 0.012 + i * 0.08) * 0.03;   // slow wave along the curtain
                double d = DIST - curve * (1 - u * u) * 8;
                double el = Math.toRadians(22);                                           // bottom edge of the curtain
                double half = HEIGHT * (0.55 + 0.45 * breathe);                           // grows and shrinks
                double c = Math.cos(el);
                double x = p.getX() + Math.cos(az) * c * d;
                double y = p.getY() + 1.6 + Math.sin(el) * d + half;                      // the bottom edge stays where it is
                double z = p.getZ() + Math.sin(az) * c * d;

                SkyParticles.SkyPuff s = strips[i];
                if (s == null || !s.isAlive()) {
                    if (intensity <= 0.02f) continue;
                    s = SkyParticles.auroraStrip(level, variant[i], x, y, z, (float) half);
                    strips[i] = s;
                    if (s == null) continue;
                    s.setFade(0f);
                }
                s.moveTo(x, y, z);
                s.setHalf((float) half);
                float haze = (float) (1.0 - hazeK) * 0.5F;                                // how far the colour goes into the haze
                s.tint(Mth.lerp(haze, 1f, HAZE[0]), Mth.lerp(haze, 1f, HAZE[1]), Mth.lerp(haze, 1f, HAZE[2]));
                s.setFade((float) (STRIP_ALPHA * intensity * (0.35 + 0.65 * hazeK)));
                s.keepAlive();
            }
        }
    }

    // ------------------------------------------------------------------ lanterns

    static final class SkyLanterns implements SkyEffect {
        private static final class Lantern {
            double x, y, z, phase, rise;
            int age, life;
            SkyParticles.SkyPuff puff;   // the picture (lantern.png)
        }

        private static final int GROUP_MIN = 10, GROUP_MAX = 15;   // lanterns per group
        private static final float SIZE = 1.1F;                      // half width of the picture in blocks

        private final List<Lantern> lanterns = new ArrayList<>();
        private double windX, windZ;
        private boolean windInit;
        private int groupTimer;

        @Override
        public void tick(ClientLevel level, LocalPlayer p, RandomSource r, float intensity) {
            if (!windInit) {
                windInit = true;
                double w = r.nextDouble() * TAU;
                windX = Math.cos(w) * 0.03;
                windZ = Math.sin(w) * 0.03;
            }

            // a new group of 10-15 lanterns every 40-50 s for as long as the event runs
            if (intensity > 0.2f && --groupTimer <= 0) {
                groupTimer = 800 + r.nextInt(201);
                spawnGroup(level, p, r);
            }

            for (Iterator<Lantern> it = lanterns.iterator(); it.hasNext(); ) {
                Lantern l = it.next();
                l.age++;
                l.y += l.rise;
                l.x += windX + Math.sin(l.age * 0.03 + l.phase) * 0.012;
                l.z += windZ + Math.cos(l.age * 0.027 + l.phase) * 0.012;

                if (l.age >= l.life) {
                    if (l.puff != null) l.puff.remove();
                    it.remove();
                    continue;
                }
                if (l.puff != null) {
                    l.puff.moveTo(l.x, l.y, l.z);
                    l.puff.setFade(Math.min(l.age / 30f, (l.life - l.age) / 40f));   // fade in / fade out
                    l.puff.keepAlive();
                }
            }
        }

        /** 10-15 lanterns released at once close to each other. */
        private void spawnGroup(ClientLevel level, LocalPlayer p, RandomSource r) {
            double a = r.nextDouble() * TAU;
            double d = 30 + r.nextDouble() * 30;
            double cx = p.getX() + Math.cos(a) * d;
            double cz = p.getZ() + Math.sin(a) * d;
            int n = GROUP_MIN + r.nextInt(GROUP_MAX - GROUP_MIN + 1);
            for (int i = 0; i < n; i++) {
                Lantern l = new Lantern();
                l.x = cx + (r.nextDouble() - 0.5) * 10;
                l.z = cz + (r.nextDouble() - 0.5) * 10;
                double ground = level.getHeight(Heightmap.Types.WORLD_SURFACE, (int) Math.floor(l.x), (int) Math.floor(l.z));
                l.y = Mth.clamp(ground, p.getY() - 24, p.getY() + 24) + 1 + r.nextDouble() * 4;
                l.phase = r.nextDouble() * TAU;
                l.rise = 0.05 + r.nextDouble() * 0.04;
                l.life = 1200 + r.nextInt(1200);
                l.puff = SkyParticles.lantern(level, l.x, l.y, l.z, SIZE * (0.85F + r.nextFloat() * 0.3F));
                if (l.puff != null) l.puff.setFade(0f);
                lanterns.add(l);
            }
        }

        @Override
        public boolean isDone() {
            return lanterns.isEmpty();
        }
    }

    // ------------------------------------------------------------------ breeze

    static final class Breeze implements SkyEffect {
        private double wind = Double.NaN;
        private int t;

        @Override
        public void tick(ClientLevel level, LocalPlayer p, RandomSource r, float intensity) {
            if (Double.isNaN(wind)) wind = r.nextDouble() * TAU;
            if (intensity <= 0.02f) return;
            t++;
            wind += (r.nextDouble() - 0.5) * 0.02;
            double wx = Math.cos(wind), wz = Math.sin(wind);

            int n = (int) (intensity * 2.0) + (r.nextFloat() < intensity * 0.6f ? 1 : 0);
            for (int i = 0; i < n; i++) {
                double a = r.nextDouble() * TAU;
                double d = 3 + r.nextDouble() * 18;
                double x = p.getX() + Math.cos(a) * d;
                double z = p.getZ() + Math.sin(a) * d;
                double y = p.getY() + 0.3 + r.nextDouble() * 7;
                double gust = 0.5 + 0.5 * Math.sin(t * 0.02 + d * 0.1);   // gust waves
                double v = 0.06 + 0.10 * gust;
                level.addParticle(ParticleTypes.CLOUD, x, y, z, wx * v, (r.nextDouble() - 0.5) * 0.01, wz * v);
            }
            if (t % 40 == 0 && r.nextInt(3) == 0) {
                double a = r.nextDouble() * TAU;
                double d = 5 + r.nextDouble() * 12;
                level.addParticle(ParticleTypes.SMALL_GUST, p.getX() + Math.cos(a) * d, p.getY() + 1 + r.nextDouble() * 3,
                        p.getZ() + Math.sin(a) * d, 0, 0, 0);
            }
        }
    }

    // ------------------------------------------------------------------ stars

    /**
     * "Supernovae": the real stars get brighter (renderer mixin) and star sprites (hypernova.png) flare up
     * and fade in the sky: each one appears, pulses for a few seconds and goes out.
     */
    static final class Stars implements SkyEffect {
        private static final class Nova {
            double az, el, dist, phase;
            float size;
            int age, life;
            SkyParticles.SkyPuff puff;
        }

        private static final int MAX_NOVAE = 12;   // visible at the same time at full intensity

        private final List<Nova> novae = new ArrayList<>();
        private int t;

        @Override
        public void tick(ClientLevel level, LocalPlayer p, RandomSource r, float intensity) {
            int limit = Math.round(MAX_NOVAE * intensity);
            if (intensity > 0.05f && novae.size() < Math.max(1, limit) && ++t % 15 == 0 && r.nextInt(3) == 0) {
                Nova n = new Nova();
                n.az = r.nextDouble() * TAU;
                n.el = Math.toRadians(15 + r.nextDouble() * 65);
                n.dist = 70 + r.nextDouble() * 30;
                n.phase = r.nextDouble() * TAU;
                n.size = 2.5F + r.nextFloat() * 2.5F;   // half width of the sprite, blocks
                n.life = 160 + r.nextInt(200);
                n.puff = SkyParticles.supernova(level, p.getX(), p.getY(), p.getZ(), n.size);
                if (n.puff != null) n.puff.setFade(0f);
                novae.add(n);
            }

            for (Iterator<Nova> it = novae.iterator(); it.hasNext(); ) {
                Nova n = it.next();
                if (++n.age >= n.life) {
                    if (n.puff != null) n.puff.remove();
                    it.remove();
                    continue;
                }
                if (n.puff == null) continue;
                // the sky "moves with" the player, so the sprites stay at a fixed direction and never get closer
                double c = Math.cos(n.el);
                n.puff.moveTo(p.getX() + Math.cos(n.az) * c * n.dist,
                        p.getY() + 1.6 + Math.sin(n.el) * n.dist,
                        p.getZ() + Math.sin(n.az) * c * n.dist);
                float a = Math.min(Math.min(n.age / 30f, (n.life - n.age) / 40f), 1f);
                n.puff.setFade(a);
                n.puff.setHalf(n.size * (0.55F + 0.45F * a) * (0.9F + 0.1F * (float) Math.sin(n.age * 0.2 + n.phase)));
                n.puff.keepAlive();
            }
        }

        @Override
        public boolean isDone() {
            return novae.isEmpty();
        }
    }

    // ------------------------------------------------------------------ windy day

    /**
     * Balloons drifting with the wind: up to 4 groups of 1-3 small balloons, and one big hot air balloon at a time,
     * 200 blocks away at the start, passing 100-140 blocks from the player, 50-100 blocks above him (semi-transparent and tinted like the sky = light haze).
     */
    static final class WindyDay implements SkyEffect {
        private static final class Balloon {
            double x, y, z, vx, vy, vz, phase;
            int age, life, group;
            float half;      // base size of the picture; it grows with the distance so far balloons stay visible
            boolean big;
            SkyParticles.SkyPuff puff;
        }

        private static final int MAX_GROUPS = 5, FADE = 100;
        private static final double SMALL_SPEED = 0.18, BIG_SPEED = 0.09;     // blocks per tick
        private static final double SPAWN_DIST = 200;                          // balloons appear this far from the player (horizontally)
        private static final double MIN_UP = 50, MAX_UP = 100;                 // ...and this much above the player's height
        private static final double SMALL_SIDE = 80;                           // small groups pass the player at 0-80 blocks sideways
        private static final double BIG_SIDE_MIN = 100, BIG_SIDE_MAX = 140;    // the big one passes at 100-140 blocks sideways
        private static final float SMALL_HALF = 1.8F, BIG_HALF = 6.5F;       // half width of the picture near the player, blocks
        private static final float FAR_SCALE = 2.0F;                           // the picture is this many times bigger at 200 blocks
        // haze: the farther a balloon is, the more see-through and the more tinted like the sky it gets (all balloons)
        private static final float HAZE_START = 40F, HAZE_END = 200F;          // distance (blocks) where the haze begins / is full
        private static final float HAZE_ALPHA = 0.5F;                          // opacity in full haze
        private static final float HAZE_R = 0.80F, HAZE_G = 0.87F, HAZE_B = 0.97F;   // colour of full haze

        private final List<Balloon> balloons = new ArrayList<>();
        private double windX = Double.NaN, windZ;
        private int smallTimer, bigTimer = 100, gustTimer, nextGroup;   // timers in ticks
        private boolean started;

        @Override
        public void tick(ClientLevel level, LocalPlayer p, RandomSource r, float intensity) {
            if (Double.isNaN(windX)) {
                double a = r.nextDouble() * TAU;
                windX = Math.cos(a);
                windZ = Math.sin(a);
            }

            if (intensity > 0.3f) {
                if (!started) {   // the sky is already populated when the windy day begins
                    started = true;
                    for (int i = 0; i < MAX_GROUPS; i++) spawnGroup(level, p, r, r.nextDouble() * 0.5);
                    spawnBig(level, p, r, r.nextDouble() * 0.4);
                    smallTimer = 60;
                }
                if (activeGroups() < MAX_GROUPS && --smallTimer <= 0) {
                    spawnGroup(level, p, r, 0);
                    smallTimer = 60 + r.nextInt(100);
                }
                if (!bigActive() && --bigTimer <= 0) {
                    spawnBig(level, p, r, 0);
                    bigTimer = 300 + r.nextInt(500);
                }
                if (++gustTimer >= 8) {   // a few gusts around the player
                    gustTimer = 0;
                    double gx = p.getX() + (r.nextDouble() - 0.5) * 24;
                    double gz = p.getZ() + (r.nextDouble() - 0.5) * 24;
                    level.addParticle(ParticleTypes.SMALL_GUST, gx, p.getY() + 1 + r.nextDouble() * 5, gz, 0, 0, 0);
                }
            }

            boolean ending = started && intensity < 0.3f;   // the day is over: the balloons fade out
            for (Iterator<Balloon> it = balloons.iterator(); it.hasNext(); ) {
                Balloon b = it.next();
                if (ending && b.life > b.age + FADE) b.life = b.age + FADE;
                b.age++;
                b.x += b.vx;
                b.y += b.vy + Math.sin(b.age * 0.03 + b.phase) * 0.008;   // gentle bobbing
                b.z += b.vz;
                if (b.age >= b.life) {
                    if (b.puff != null) b.puff.remove();
                    it.remove();
                    continue;
                }
                if (b.puff != null) {
                    double dx = b.x - p.getX(), dy = b.y - p.getY(), dz = b.z - p.getZ();
                    float haze = Mth.clamp((float) (Math.sqrt(dx * dx + dy * dy + dz * dz) - HAZE_START) / (HAZE_END - HAZE_START), 0f, 1f);
                    b.puff.moveTo(b.x, b.y, b.z);
                    b.puff.setHalf(b.half * (1f + (FAR_SCALE - 1f) * Mth.clamp(((float) Math.sqrt(dx * dx + dz * dz) - 50f) / 150f, 0f, 1f)));
                    b.puff.tint(Mth.lerp(haze, 1f, HAZE_R), Mth.lerp(haze, 1f, HAZE_G), Mth.lerp(haze, 1f, HAZE_B));
                    b.puff.setFade(Mth.lerp(haze, 1f, HAZE_ALPHA)
                            * Math.min(1f, Math.min(b.age / (float) FADE, (b.life - b.age) / (float) FADE)));
                    b.puff.keepAlive();
                }
            }
        }

        private int activeGroups() {
            java.util.HashSet<Integer> ids = new java.util.HashSet<>();
            for (Balloon b : balloons) if (!b.big) ids.add(b.group);
            return ids.size();
        }

        private boolean bigActive() {
            for (Balloon b : balloons) if (b.big) return true;
            return false;
        }

        /**
         * 1-3 small balloons that fly together. They appear 200 blocks from the player, 50-100 blocks above him,
         * and drift with the wind past the player's sky. progress 0..1 = how far along its path the group already is.
         */
        private void spawnGroup(ClientLevel level, LocalPlayer p, RandomSource r, double progress) {
            double lateral = (r.nextDouble() * 2 - 1) * SMALL_SIDE;
            double half = Math.sqrt(SPAWN_DIST * SPAWN_DIST - lateral * lateral);   // flight from 200 blocks away to 200 blocks away
            double along = -half + progress * 2 * half;
            double cx = p.getX() + windX * along - windZ * lateral;
            double cz = p.getZ() + windZ * along + windX * lateral;
            double cy = p.getY() + MIN_UP + 3 + r.nextDouble() * (MAX_UP - MIN_UP - 6);
            int id = nextGroup++;
            int count = 1 + r.nextInt(3);
            for (int i = 0; i < count; i++) {
                Balloon b = new Balloon();
                double speed = SMALL_SPEED * (0.92 + r.nextDouble() * 0.16);
                b.x = cx + (r.nextDouble() - 0.5) * 10;
                b.y = cy + (r.nextDouble() - 0.5) * 6;
                b.z = cz + (r.nextDouble() - 0.5) * 10;
                b.vx = windX * speed;
                b.vz = windZ * speed;
                b.vy = 0.0;
                b.phase = r.nextDouble() * TAU;
                b.life = (int) (2 * half * (1 - progress) / speed);
                b.group = id;
                b.half = SMALL_HALF * (0.9F + r.nextFloat() * 0.25F);
                b.puff = SkyParticles.balloon(level, r.nextInt(4), b.x, b.y, b.z, b.half);
                if (b.puff != null) b.puff.setFade(0f);
                balloons.add(b);
            }
        }

        /** One big hot air balloon: appears 200 blocks away, 50-100 blocks up, passes 100-140 blocks from the player. */
        private void spawnBig(ClientLevel level, LocalPlayer p, RandomSource r, double progress) {
            double lateral = (BIG_SIDE_MIN + r.nextDouble() * (BIG_SIDE_MAX - BIG_SIDE_MIN)) * (r.nextBoolean() ? 1 : -1);
            double half = Math.sqrt(SPAWN_DIST * SPAWN_DIST - lateral * lateral);
            double along = -half + progress * 2 * half;
            Balloon b = new Balloon();
            b.x = p.getX() + windX * along - windZ * lateral;
            b.z = p.getZ() + windZ * along + windX * lateral;
            b.y = p.getY() + MIN_UP + r.nextDouble() * (MAX_UP - MIN_UP);
            b.vx = windX * BIG_SPEED;
            b.vz = windZ * BIG_SPEED;
            b.vy = 0.0;
            b.phase = r.nextDouble() * TAU;
            b.life = (int) (2 * half * (1 - progress) / BIG_SPEED);
            b.big = true;
            b.half = BIG_HALF;
            b.puff = SkyParticles.hotAirBalloon(level, r.nextInt(2), b.x, b.y, b.z, b.half);
            if (b.puff != null) b.puff.setFade(0f);
            balloons.add(b);
        }

        @Override
        public boolean isDone() {
            return balloons.isEmpty();
        }
    }

    // ------------------------------------------------------------------ green twilight

    /**
     * A green glow low over the horizon: in the west at dusk (the sun sets towards -X), in the east at dawn.
     * Made of big soft sprites, so it works even if the sky renderer hook (SkyState tint) does not.
     */
    // NOT USED any more (it only imitated the twilight with green circles). SkyEventType.GREEN_TWILIGHT uses Noop:
    // the event only sets SkyState, which the sky renderer hook turns into a green sunrise/sunset.
    static final class GreenTwilight implements SkyEffect {
        private static final int COLUMNS = 9;                       // glow quads side by side
        private static final double DIST = 90;                      // blocks
        private static final double SPREAD = Math.toRadians(16);    // angle between two quads
        private static final double[] ROW_EL = {Math.toRadians(2), Math.toRadians(8), Math.toRadians(15)};   // three rows: low ... higher
        private static final float HALF = 22F;                      // half width of one glow, blocks
        private static final float ALPHA = 0.40F;                   // opacity of one glow at full strength

        private final SkyParticles.SkyPuff[] glow = new SkyParticles.SkyPuff[COLUMNS * ROW_EL.length];
        private boolean forced;

        @Override
        public void setForced(boolean forced) {
            this.forced = forced;
        }

        @Override
        public void tick(ClientLevel level, LocalPlayer p, RandomSource r, float intensity) {
            int tod = SkyConditions.timeOfDay(level);
            // started by the command: shown at full strength at any time of day (so it can be tested)
            float amp = intensity * (forced ? 1f : SkyConditions.twilightFactor(tod));
            double sunAz = tod < 18000 ? Math.PI : 0.0;   // dusk: west (-X), dawn: east (+X)

            for (int row = 0; row < ROW_EL.length; row++) {
                for (int c = 0; c < COLUMNS; c++) {
                    int idx = row * COLUMNS + c;
                    double az = sunAz + (c - (COLUMNS - 1) / 2.0) * SPREAD;
                    double x = p.getX() + Math.cos(az) * DIST;
                    double y = p.getY() + 1.6 + Math.sin(ROW_EL[row]) * DIST + 6;
                    double z = p.getZ() + Math.sin(az) * DIST;
                    SkyParticles.SkyPuff g = glow[idx];
                    if (g == null || !g.isAlive()) {
                        if (amp <= 0.02f) continue;
                        g = SkyParticles.skyGlow(level, x, y, z, HALF);
                        glow[idx] = g;
                        if (g == null) continue;
                        g.tint(0.25F, 1.0F, 0.55F);
                        g.setFade(0f);
                    }
                    g.moveTo(x, y, z);
                    g.setFade(ALPHA * amp);
                    g.keepAlive();
                }
            }
        }
    }

    static final class Noop implements SkyEffect {
        @Override
        public void tick(ClientLevel level, LocalPlayer p, RandomSource r, float intensity) {}
    }
}
