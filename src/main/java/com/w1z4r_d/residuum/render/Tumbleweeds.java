package com.w1z4r_d.residuum.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.w1z4r_d.residuum.ResiduumConfig;
import com.w1z4r_d.residuum.compat.Compat;
import com.w1z4r_d.residuum.glass.GlassTracker;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Tumbleweeds blowing across deserts and badlands now and then, never nearer the player than MIN_DISTANCE. Each works
 * out its whole way when it turns up, LIFE seconds of it, as a ball the wind pushes over the ground: it hops as it rolls,
 * falls off edges and bounces where it lands, and knocks back off anything standing in its way, never rolling up onto
 * it. Once it is held still (against a wall, a cactus) or reaches water it stays there and is gone STUCK seconds later;
 * otherwise it fades out over the last FADE_OUT seconds of its way. It fades in over FADE_IN. A hit breaks it up (see
 * hit). Nothing in the world but this client knows of it.
 */
public final class Tumbleweeds {
    /** The steps its way is worked out in, a game tick each. */
    private static final double STEP_SECONDS = 0.05;
    private static final double LIFE = 15, FADE_IN = 2.5, FADE_OUT = 5, STUCK = 5;
    private static final double MIN_DISTANCE = 16, MAX_DISTANCE = 48;
    private static final int MAX_ALIVE = 2;
    /** Ticks between new tumbleweeds on average, at the default frequency. */
    private static final double MEAN_TICKS = 20 * 20;
    private static final double SIZE_MIN = 0.6, SIZE_MAX = 1.3;
    /** How fast it rolls at night, in blocks a second; by day the wind is weaker and it rolls DAY_SPEED as fast. */
    private static final double SPEED_MIN = 2.5, SPEED_MAX = 4, DAY_SPEED = 0.67;
    /** How high a hop goes at most: under a slab, so it never hops up onto anything. */
    private static final double MAX_HOP = 0.4;
    /** Its way as path values a step: x, y, z of the bottom of its ball, and its turn as a quaternion. */
    private static final int STRIDE = 7;
    /**
     * Blocks a second squared it falls at; how quickly the wind brings it up to its speed, a share a second, rolling on
     * the ground and in the air, where nothing holds it back but the wind has less to push on.
     */
    private static final double GRAVITY = 20, WIND_GRIP = 1.6, AIR_GRIP = 0.4;
    /** How much rolling over the ground holds it back, a share of its speed a second. */
    private static final double ROLL_DRAG = 0.5;
    /** How much of its speed it keeps bouncing back off a wall, and the little hop the knock gives it. */
    private static final double WALL_BOUNCE = 0.3, WALL_HOP = 3, WALL_SLIDE = 0.85;
    /** Running into a wall slower than this, in blocks a second, it only stops: no knock, no hop. */
    private static final double KNOCK = 1;
    /** How much of its speed it keeps bouncing up off the ground, when it lands faster than LAND_BOUNCE. */
    private static final double GROUND_BOUNCE = 0.35, LAND_BOUNCE = 3;
    /** Held to within STILL blocks over a second, it has stopped for good. */
    private static final double STILL = 0.2;
    private static final int STILL_STEPS = 20;
    /** How far it may fall at most; a deeper drop and it is gone, as if into the void. */
    private static final int MAX_FALL = 40;
    /** A hit reaches it a little outside its twigs, as they stick out. */
    private static final double HIT_MARGIN = 1.15;
    private static final int BREAK_BITS = 14;
    /**
     * Puffs of the ground's dust it kicks up, of strength 1 to 3: kicking off for a hop, knocking into a wall, landing
     * from higher than a hop; landing faster than DUSTY_LANDING blocks a second. DUST_BITS bits of dust per strength.
     */
    private static final int KICK = 1, KNOCKED = 2, LANDED = 3, DUST_BITS = 3;
    private static final double DUSTY_LANDING = 2;
    /** Its shadow on the ground, as a mob's: SHADOW dark right under it, fading out by SHADOW_REACH blocks above it. */
    private static final float SHADOW = 0.45f;
    private static final double SHADOW_REACH = 2;

    /**
     * One tumbleweed: its way as x, y, z of the bottom of its ball and its turn (see STRIDE), every STEP_SECONDS,
     * how many of those steps it moves, when it is gone (seconds of its life), when it turned up (game ticks), its size,
     * the direction the wind blows it in, whether it is a ball of pale dry grass rather than of dead bush twigs, and the
     * puffs of dust it kicks up on its way, each the step it is at times four plus its strength.
     */
    private record Weed(double[] path, int rolling, double end, long born, float size, float dx, float dz, int seed,
                        boolean dry, int[] puffs) {
    }

    private static final List<Weed> weeds = new ArrayList<>();
    private static final Random random = new Random();
    /** Quads of the two kinds: dead bush twigs, and pale dry grass. */
    private static final FloatArrayList twigQuads = new FloatArrayList(), grassQuads = new FloatArrayList();
    private static final FloatArrayList shadowQuads = new FloatArrayList();
    private static FloatArrayList quads = twigQuads;
    private static Level level;

    private Tumbleweeds() {
    }

    public static void tick(Minecraft mc) {
        if (mc.level != level) {
            weeds.clear();
            level = mc.level;
        }
        ResiduumConfig cfg = ResiduumConfig.get();
        if (level == null || mc.player == null || !cfg.enabled || !cfg.tumbleweeds.enabled) {
            weeds.clear();
            return;
        }
        long now = level.getGameTime();
        weeds.removeIf(w -> (now - w.born) / 20.0 > w.end);
        // Its way is worked out a tick a step, so the puffs of this tick are those of the step it is at
        for (Weed w : weeds) {
            for (int puff : w.puffs) {
                if (puff >>> 2 == now - w.born) {
                    dust(w, puff >>> 2, puff & 3);
                }
            }
        }
        if (weeds.size() < MAX_ALIVE && random.nextDouble() < cfg.tumbleweeds.frequency / MEAN_TICKS) {
            Weed w = spawn(mc.player.position(), now, cfg);
            if (w != null) {
                weeds.add(w);
            }
        }
    }

    /** A tumbleweed somewhere round the player, out on open desert ground; null when the spot picked is not that. */
    private static Weed spawn(Vec3 player, long now, ResiduumConfig cfg) {
        double reach = Math.min(MAX_DISTANCE, GlassTracker.viewRadius(cfg) - 4);
        if (reach < MIN_DISTANCE) {
            return null;
        }
        double angle = random.nextDouble() * Math.PI * 2, distance = MIN_DISTANCE + random.nextDouble() * (reach - MIN_DISTANCE);
        int x = Mth.floor(player.x + Math.cos(angle) * distance), z = Mth.floor(player.z + Math.sin(angle) * distance);
        BlockPos at = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z);
        if (!level.isLoaded(at) || !level.canSeeSky(at) || !GlassTracker.desert(level, at) || !level.getFluidState(at).isEmpty()
                || !level.getFluidState(at.below()).isEmpty() || top(at.below()) <= 0) {
            return null;
        }
        // Downwind: the wind turns slowly over the day, each tumbleweed a little to either side of it
        double wind = Math.sin(now / 9000.0) * Math.PI * 2 + (random.nextDouble() - 0.5) * 0.8;
        float dx = (float) Math.cos(wind), dz = (float) Math.sin(wind);
        double speed = (SPEED_MIN + random.nextDouble() * (SPEED_MAX - SPEED_MIN)) * (level.isDarkOutside() ? 1 : DAY_SPEED);
        float size = (float) (SIZE_MIN + random.nextDouble() * (SIZE_MAX - SIZE_MIN));
        int seed = random.nextInt();
        int steps = (int) Math.round(LIFE / STEP_SECONDS);
        double[] path = new double[(steps + 1) * STRIDE];
        IntArrayList puffs = new IntArrayList();
        int rolling = roll(path, puffs, x + 0.5, at.getY() - 1 + top(at.below()), z + 0.5, dx, dz, speed, size, seed);
        double end = rolling < steps ? rolling * STEP_SECONDS + STUCK : LIFE;
        return new Weed(path, rolling, end, now, size, dx, dz, seed, random.nextBoolean(), puffs.toIntArray());
    }

    /**
     * Works out a tumbleweed's way into path from the bottom of its ball at x, y, z, the wind blowing along dx, dz at
     * speed, and the puffs of dust it kicks up on it into puffs (see Weed); returns how many steps of it it moves before
     * it stops for good.
     * <p>
     * The wind comes in gusts: its strength wanders between a near lull and gusts half as strong again, its way a
     * little to either side. On the ground the wind rolls the weed along against the drag of rolling, so it slows in a
     * lull and runs on in a gust; it is a lumpy ball, not a round one, so it bobs up as a lump comes round under it,
     * higher the faster it goes, and now and then a gust lifts it. Landing, it bounces a little, loses some of its way and
     * is thrown off it to one side; running into a wall it loses what drove it into the wall and slides along it.
     * It turns as it rolls, about the level line across the way it goes, and in the air spins on as it was, wobbling.
     */
    private static int roll(double[] path, IntArrayList puffs, double x, double y, double z, double dx, double dz,
                            double speed, double size, int seed) {
        Random rnd = new Random(seed);
        int steps = path.length / STRIDE - 1;
        double r = size / 2, maxHopSpeed = Math.sqrt(2 * GRAVITY * MAX_HOP);
        double vx = dx * speed * 0.3, vy = 0, vz = dz * speed * 0.3;
        // Its turn as a quaternion (x, y, z, w), starting at a turn of its own, and how fast it spins about which way
        Quaternionf turn = new Quaternionf().rotationXYZ(rnd.nextFloat() * 6.3f, rnd.nextFloat() * 6.3f, rnd.nextFloat() * 6.3f);
        Vector3f spin = new Vector3f();
        double lump = rnd.nextDouble() * Math.PI * 2, lumpEvery = Math.PI * 2 / (2 + rnd.nextInt(3));
        double nextLump = lumpEvery * (0.5 + rnd.nextDouble());
        double stillX = x, stillZ = z;
        double[] gust = noise(rnd, 64), veer = noise(rnd, 64);
        boolean grounded = true;
        put(path, 0, x, y, z, turn);
        for (int i = 1; i <= steps; i++) {
            double t = i * STEP_SECONDS;
            double strength = Math.clamp(0.55 + 0.6 * sample(gust, t * 0.35) + 0.3 * sample(gust, t * 1.3 + 17), 0.12, 1.5);
            double angle = 0.35 * sample(veer, t * 0.2);
            double wx = (dx * Math.cos(angle) - dz * Math.sin(angle)) * speed * strength;
            double wz = (dz * Math.cos(angle) + dx * Math.sin(angle)) * speed * strength;
            if (grounded) {
                // The wind against the drag of rolling over the ground
                vx += ((wx - vx) * WIND_GRIP - vx * ROLL_DRAG) * STEP_SECONDS;
                vz += ((wz - vz) * WIND_GRIP - vz * ROLL_DRAG) * STEP_SECONDS;
            } else {
                vx += (wx - vx) * AIR_GRIP * STEP_SECONDS;
                vz += (wz - vz) * AIR_GRIP * STEP_SECONDS;
            }
            vy -= GRAVITY * STEP_SECONDS;
            // Along each way on its own; a wall takes what drives it in and gives a little back, it slides on along it
            double nx = x + vx * STEP_SECONDS;
            if (wall(nx + Math.signum(vx) * r, y, z, size)) {
                knock(puffs, i, grounded, vx);
                vy = grounded && Math.abs(vx) > KNOCK ? Math.max(vy, Math.min(WALL_HOP, maxHopSpeed)) : vy;
                vx = -vx * WALL_BOUNCE;
                vz *= WALL_SLIDE;
                nx = x;
            }
            x = nx;
            double nz = z + vz * STEP_SECONDS;
            if (wall(x, y, nz + Math.signum(vz) * r, size)) {
                knock(puffs, i, grounded, vz);
                vy = grounded && Math.abs(vz) > KNOCK ? Math.max(vy, Math.min(WALL_HOP, maxHopSpeed)) : vy;
                vz = -vz * WALL_BOUNCE;
                vx *= WALL_SLIDE;
                nz = z;
            }
            z = nz;
            double ground = ground(x, y, z);
            if (Double.isNaN(ground)) {
                return i - 1; // over a drop too deep, or at the edge of the world this client has: it stops there
            }
            y += vy * STEP_SECONDS;
            boolean flying = !grounded;
            grounded = y <= ground;
            double flat = Math.hypot(vx, vz);
            if (grounded) {
                y = ground;
                if (flying) {
                    double impact = -vy;
                    if (impact > DUSTY_LANDING) {
                        puffs.add(i << 2 | LANDED);
                    }
                    // Landing on a lump: a little bounce, some of its way lost, and thrown off to one side
                    double off = (rnd.nextDouble() - 0.5) * Math.min(0.6, impact * 0.08);
                    double keep = 1 - Math.min(0.3, impact * 0.04);
                    double c = Math.cos(off), sn = Math.sin(off);
                    double ox = vx;
                    vx = (vx * c - vz * sn) * keep;
                    vz = (vz * c + ox * sn) * keep;
                    vy = impact > LAND_BOUNCE ? Math.min(impact * GROUND_BOUNCE, maxHopSpeed) : 0;
                    grounded = vy == 0;
                } else {
                    vy = 0;
                }
            }
            if (grounded) {
                // Rolling: it turns as fast as it goes, about the level line across its way
                spin.set((float) vz, 0, (float) -vx).div((float) r);
                lump += flat / r * STEP_SECONDS;
                if (lump >= nextLump && flat > 0.6) {
                    // A lump comes round under it: up it bobs, the more the faster it goes
                    vy = Math.min(maxHopSpeed, flat * (0.35 + rnd.nextDouble() * 0.45));
                    grounded = false;
                    puffs.add(i << 2 | KICK);
                    nextLump = lump + lumpEvery * (0.6 + rnd.nextDouble() * 0.8);
                } else if (strength > 1.25 && rnd.nextDouble() < 0.02) {
                    vy = maxHopSpeed * (0.6 + rnd.nextDouble() * 0.4); // a gust lifts it
                    grounded = false;
                }
            } else {
                // In the air it spins on as it was, slowing a little, wobbling as a lumpy thing does
                spin.mul(0.985f).add((rnd.nextFloat() - 0.5f) * 0.4f, (rnd.nextFloat() - 0.5f) * 0.4f, (rnd.nextFloat() - 0.5f) * 0.4f);
            }
            float a = spin.length() * (float) STEP_SECONDS;
            if (a > 1e-5f) {
                new Quaternionf().rotationAxis(a, spin.x / spin.length(), spin.y / spin.length(), spin.z / spin.length())
                        .mul(turn, turn).normalize();
            }
            put(path, i, x, y, z, turn);
            if (!level.getFluidState(BlockPos.containing(x, y + r, z)).isEmpty()) {
                return i; // in water: it soaks up and stays
            }
            if (i % STILL_STEPS == 0) {
                if (grounded && Math.hypot(x - stillX, z - stillZ) < STILL) {
                    return i;
                }
                stillX = x;
                stillZ = z;
            }
        }
        return steps;
    }

    /** Running into a wall fast enough knocks up a puff of dust. */
    private static void knock(IntArrayList puffs, int i, boolean grounded, double v) {
        if (grounded && Math.abs(v) > KNOCK) {
            puffs.add(i << 2 | KNOCKED);
        }
    }

    /** Smooth noise along time, -1..1: n values a second apart, wrapping round. */
    private static double[] noise(Random rnd, int n) {
        double[] v = new double[n];
        for (int k = 0; k < n; k++) {
            v[k] = rnd.nextDouble() * 2 - 1;
        }
        return v;
    }

    private static double sample(double[] v, double t) {
        int i = (int) Math.floor(t);
        double f = t - i, s = f * f * (3 - 2 * f);
        double a = v[Math.floorMod(i, v.length)], b = v[Math.floorMod(i + 1, v.length)];
        return a + (b - a) * s;
    }

    private static void put(double[] path, int i, double x, double y, double z, Quaternionf turn) {
        path[i * STRIDE] = x;
        path[i * STRIDE + 1] = y;
        path[i * STRIDE + 2] = z;
        path[i * STRIDE + 3] = turn.x;
        path[i * STRIDE + 4] = turn.y;
        path[i * STRIDE + 5] = turn.z;
        path[i * STRIDE + 6] = turn.w;
    }

    /**
     * Whether something stands up at x, z where a ball of size resting at height y would run into it. A chunk not loaded
     * stops it too: its blocks are not known, and would read as air.
     */
    private static boolean wall(double x, double y, double z, double size) {
        if (!level.isLoaded(BlockPos.containing(x, y, z))) {
            return true;
        }
        for (double h : new double[] {y + 0.05, y + size / 2, y + size - 0.05}) {
            BlockPos p = BlockPos.containing(x, h, z);
            VoxelShape shape = level.getBlockState(p).getCollisionShape(level, p);
            if (!shape.isEmpty() && p.getY() + shape.max(Direction.Axis.Y) > y + 0.05
                    && p.getY() + shape.min(Direction.Axis.Y) < y + size) {
                return true;
            }
        }
        return false;
    }

    /** The height of the ground under x, z at height y or below; NaN when there is none within MAX_FALL. */
    private static double ground(double x, double y, double z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(Mth.floor(x), Mth.floor(y + 0.05), Mth.floor(z));
        if (!level.isLoaded(p)) {
            return Double.NaN;
        }
        for (int i = 0; i < MAX_FALL; i++, p.move(Direction.DOWN)) {
            double top = top(p);
            if (top > 0 && p.getY() + top <= y + 0.05) {
                return p.getY() + top;
            }
        }
        return Double.NaN;
    }

    /** How high the block at p is solid, 0 when you walk through it. */
    private static double top(BlockPos p) {
        VoxelShape shape = level.getBlockState(p).getCollisionShape(level, p);
        return shape.isEmpty() ? 0 : shape.max(Direction.Axis.Y);
    }

    /** A puff of the dust of the ground under w where it is at step, as it lands or kicks off; bigger the stronger. */
    private static void dust(Weed w, int step, int strength) {
        double t = step * STEP_SECONDS;
        // None while it is too faint to see yet, or nearly gone
        if (Math.min(t / FADE_IN, (w.end - t) / FADE_OUT) < 0.3) {
            return;
        }
        double x = w.path[step * STRIDE], y = w.path[step * STRIDE + 1], z = w.path[step * STRIDE + 2], r = w.size / 2;
        BlockState ground = level.getBlockState(BlockPos.containing(x, y - 0.05, z));
        if (ground.isAir()) {
            return;
        }
        BlockParticleOption bit = new BlockParticleOption(ParticleTypes.BLOCK, ground);
        for (int k = 0; k < strength * DUST_BITS; k++) {
            double a = random.nextDouble() * Math.PI * 2;
            level.addParticle(bit, x + Math.cos(a) * r * 0.7, y + 0.05, z + Math.sin(a) * r * 0.7, Math.cos(a) * 0.06,
                    0.08 + random.nextDouble() * 0.08, Math.sin(a) * 0.06);
        }
    }

    /**
     * Its shadow on the ground under a ball of radius r with its bottom at x, bottom, z, as a mob's: laid on the top of
     * every block under it, fainter the further below it is, none more than SHADOW_REACH blocks down.
     */
    private static void shadow(double x, double bottom, double z, double r, double alpha, Vec3 cam) {
        for (int bx = Mth.floor(x - r); bx <= Mth.floor(x + r); bx++) {
            for (int bz = Mth.floor(z - r); bz <= Mth.floor(z + r); bz++) {
                double ground = ground(bx + 0.5, bottom, bz + 0.5);
                if (Double.isNaN(ground) || bottom - ground > SHADOW_REACH) {
                    continue;
                }
                int color = OverlayRenderer.argb((float) (SHADOW * alpha * (1 - (bottom - ground) / SHADOW_REACH)), 0xFFFFFF, 1);
                // The part of the shadow over this block, wound to face up
                double x0 = Math.max(bx, x - r), x1 = Math.min(bx + 1, x + r), z0 = Math.max(bz, z - r), z1 = Math.min(bz + 1, z + r);
                float y = (float) (ground - cam.y);
                quads = shadowQuads;
                for (int c = 0; c < 4; c++) {
                    double cx = c == 1 || c == 2 ? x1 : x0, cz = c < 2 ? z1 : z0;
                    corner((float) (cx - cam.x), y, (float) (cz - cam.z), (float) ((cx - x + r) / (2 * r)),
                            (float) ((cz - z + r) / (2 * r)), color);
                }
                shadowQuads.add(0f);
                shadowQuads.add(1f);
                shadowQuads.add(0f);
                shadowQuads.add(Float.intBitsToFloat(OverlayRenderer.packedLight(level, BlockPos.containing(bx + 0.5, ground + 0.05, bz + 0.5))));
            }
        }
    }

    /** Game time now, between ticks too. */
    private static double now(Level world) {
        return world.getGameTime() + Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
    }

    /**
     * Where w is at game time now, into out: the x, y, z of its middle, nothing, and how much of it shows; and its turn
     * into turn, if one is given.
     */
    private static void place(Weed w, double now, double[] out, Quaternionf turn) {
        double t = (now - w.born) / 20.0;
        // Where along its way it is, between two of its points
        double along = Math.min(t / STEP_SECONDS, w.rolling);
        int i = Math.min((int) along, Math.max(0, w.rolling - 1));
        double f = w.rolling == 0 ? 0 : along - i;
        double[] p = w.path;
        int j = w.rolling == 0 ? 0 : i + 1;
        out[0] = Mth.lerp(f, p[i * STRIDE], p[j * STRIDE]);
        out[1] = Mth.lerp(f, p[i * STRIDE + 1], p[j * STRIDE + 1]) + w.size / 2;
        out[2] = Mth.lerp(f, p[i * STRIDE + 2], p[j * STRIDE + 2]);
        out[4] = Math.min(Math.min(1, t / FADE_IN), Math.min(1, (w.end - t) / FADE_OUT));
        if (turn != null) {
            int a = i * STRIDE + 3, b = j * STRIDE + 3;
            turn.set((float) p[a], (float) p[a + 1], (float) p[a + 2], (float) p[a + 3])
                    .slerp(new Quaternionf((float) p[b], (float) p[b + 1], (float) p[b + 2], (float) p[b + 3]), (float) f);
        }
    }

    /**
     * The player swung at whatever is under the crosshair: a tumbleweed in reach and nearer than that breaks up in a puff
     * of twigs. True when one did, so the swing goes at the air rather than on to the block or mob behind it.
     */
    public static boolean hit(Minecraft mc) {
        if (weeds.isEmpty() || mc.player == null || mc.level != level) {
            return false;
        }
        Vec3 eye = mc.player.getEyePosition(), look = mc.player.getViewVector(1.0f);
        double reach = mc.hitResult != null && mc.hitResult.getType() != HitResult.Type.MISS
                ? mc.hitResult.getLocation().distanceTo(eye) : mc.player.blockInteractionRange();
        double now = now(level);
        double[] at = new double[5];
        Weed nearest = null;
        double best = reach;
        for (Weed w : weeds) {
            place(w, now, at, null);
            if (at[4] <= 0.2) {
                continue; // too faint yet, or nearly gone, to be there to hit
            }
            // Where the line of the swing passes nearest its middle, and whether that is within its twigs
            double ox = at[0] - eye.x, oy = at[1] - eye.y, oz = at[2] - eye.z;
            double along = ox * look.x + oy * look.y + oz * look.z;
            double miss = ox * ox + oy * oy + oz * oz - along * along;
            double r = w.size / 2 * HIT_MARGIN;
            if (along > 0 && along < best && miss <= r * r) {
                best = along;
                nearest = w;
            }
        }
        if (nearest == null) {
            return false;
        }
        place(nearest, now, at, null);
        weeds.remove(nearest);
        BlockParticleOption twigs = new BlockParticleOption(ParticleTypes.BLOCK,
                (nearest.dry ? Blocks.SHORT_DRY_GRASS : Blocks.DEAD_BUSH).defaultBlockState());
        for (int k = 0; k < BREAK_BITS; k++) {
            double r = nearest.size / 2;
            level.addParticle(twigs, at[0] + (random.nextDouble() - 0.5) * r * 2, at[1] + (random.nextDouble() - 0.5) * r * 2,
                    at[2] + (random.nextDouble() - 0.5) * r * 2, 0, 0, 0);
        }
        level.playLocalSound(at[0], at[1], at[2], SoundEvents.GRASS_BREAK, SoundSource.BLOCKS, 0.8f,
                0.9f + random.nextFloat() * 0.3f, false);
        return true;
    }

    static void render(PoseStack poseStack, SubmitNodeCollector collector, Level world, Vec3 cam, ResiduumConfig cfg) {
        twigQuads.clear();
        grassQuads.clear();
        shadowQuads.clear();
        if (weeds.isEmpty() || world != level) {
            return;
        }
        double now = now(world);
        double[] at = new double[5];
        Matrix3f turn = new Matrix3f();
        Quaternionf q = new Quaternionf();
        Vector3f a = new Vector3f(), b = new Vector3f(), n = new Vector3f();
        for (Weed w : weeds) {
            place(w, now, at, q);
            double x = at[0], y = at[1], z = at[2], alpha = at[4];
            double radius = w.size / 2;
            if (alpha <= 0 || !View.sees(x, y, z, w.size)) {
                continue;
            }
            shadow(x, y - radius, z, radius * 0.9, alpha, cam);
            quads = w.dry ? grassQuads : twigQuads;
            turn.set(q);
            int light = OverlayRenderer.packedLight(world, BlockPos.containing(x, y, z));
            int color = OverlayRenderer.argb((float) alpha, 0xFFFFFF, 1);
            // Three squares crossed at right angles: a ball of twigs from any side
            for (int k = 0; k < 3; k++) {
                turn.getColumn((k + 1) % 3, a).mul((float) radius);
                turn.getColumn((k + 2) % 3, b).mul((float) radius);
                turn.getColumn(k, n);
                float cx = (float) (x - cam.x), cy = (float) (y - cam.y), cz = (float) (z - cam.z);
                corner(cx - a.x - b.x, cy - a.y - b.y, cz - a.z - b.z, 0, 1, color);
                corner(cx + a.x - b.x, cy + a.y - b.y, cz + a.z - b.z, 1, 1, color);
                corner(cx + a.x + b.x, cy + a.y + b.y, cz + a.z + b.z, 1, 0, color);
                corner(cx - a.x + b.x, cy - a.y + b.y, cz - a.z + b.z, 0, 0, color);
                quads.add(n.x);
                quads.add(n.y);
                quads.add(n.z);
                quads.add(Float.intBitsToFloat(light));
            }
        }
        // Lit by the world's lightmap like a mob, and solid enough to hide what is behind it
        OverlayRenderer.submitLit(collector, poseStack, "tumbleweed", twigQuads);
        OverlayRenderer.submitLit(collector, poseStack, "tumbleweed_dry", grassQuads);
        if (!shadowQuads.isEmpty()) {
            Compat.submitDecal(collector, poseStack, "minecraft", "textures/misc/shadow.png",
                    (pose, consumer) -> OverlayRenderer.emit(shadowQuads, pose, consumer));
        }
    }

    private static void corner(float x, float y, float z, float u, float v, int color) {
        quads.add(x);
        quads.add(y);
        quads.add(z);
        quads.add(u);
        quads.add(v);
        quads.add(Float.intBitsToFloat(color));
    }
}
