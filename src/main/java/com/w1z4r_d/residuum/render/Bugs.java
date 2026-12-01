package com.w1z4r_d.residuum.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.w1z4r_d.residuum.ResiduumConfig;
import it.unimi.dsi.fastutil.doubles.DoubleArrayList;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Little bugs where plants grow thick or trees stand, never out on open grassland: ants, two dark pixels, now and then
 * two or three of them in a file on a trail, and ladybugs, a dark pixel and a red one, on their own near flowers and
 * leaves. They come out on the ground and crawl over the faces of whole blocks, up a trunk or a wall too, turning
 * smoothly as they go, by day and by night. Where the ground ends or a wall rises they either follow the edge or go
 * on over it onto the next face; never onto the underside of anything. They stop now and then, and run from feet.
 * A little smaller than a pixel and in muted colours, so they are there to find rather than to catch the eye.
 */
public final class Bugs {
    /** How far round the player they come out, and how far above or below the player the ground there may be. */
    private static final int REACH = 14, HEIGHT = 6;
    /** None comes out closer than this, so none pops up at the player's feet. */
    private static final double NEAR = 4;
    /** Spots tried a tick for ants and for ladybugs, and the most of each out at once. */
    private static final float ANT_TRIES = 0.12f, LADYBUG_TRIES = 0.04f;
    private static final int MAX_ANTS = 12, MAX_LADYBUGS = 5;
    /**
     * How much growth round a spot it takes: a log counts 2; a flower, fern, bush, leaf or leaf litter 1. Ladybugs want
     * flowers, bushes or leaves, not bare trunks.
     */
    private static final int HABITAT = 5, LADYBUG_HABITAT = 3;
    /** Below this base temperature a biome is too cold for them. */
    private static final float COLD = 0.15f;
    /** Pixels a tick: an ant, a ladybug, anything running from a foot; how near a foot scares one, and for how long. */
    private static final float ANT_SPEED = 0.14f, LADYBUG_SPEED = 0.06f, RUN_SPEED = 0.5f;
    private static final double SCARE = 0.8;
    private static final int RUN_TICKS = 30;
    /** How often one goes on over an edge (onto the side below, up the wall ahead) rather than along it. */
    private static final float OVER_EDGE = 0.3f, UP_WALL = 0.5f;
    /** How many of the leader's steps there are between one ant of a file and the next: about three pixels. */
    private static final int FILE_GAP = 22;
    /** Colours, muted against grass and bark, and the size of each of their two pixels, a little under the blocks'. */
    private static final int ANT_RGB = 0x2B211A, HEAD_RGB = 0x221A15, LADYBUG_RGB = 0x9C3122;
    private static final double PX = 1 / 16.0, SIZE = 0.75 / 16, LIFT = 0.002;
    private static final int STATE = 7;
    private static final Random RANDOM = new Random();
    private static final FloatArrayList quads = new FloatArrayList();

    private static final class Bug {
        final boolean ladybug;
        final long born;
        final int life;
        /** Where it is, on which face of a block (its outward side), facing which way along it; and the same last tick. */
        double x, y, z, tx, ty, tz, lastX, lastY, lastZ, lastTx, lastTy, lastTz;
        Direction face = Direction.UP, lastFace = Direction.UP;
        /** How fast it turns and goes, both easing rather than jumping. */
        float turn, speed;
        int pause;
        long runUntil;
        /** In a file: the ant it follows, and how many places behind it; the leader keeps the way it went. */
        Bug leader;
        int place;
        boolean out = true;
        final DoubleArrayList trail = new DoubleArrayList();

        Bug(boolean ladybug, double x, double y, double z, long born, int life) {
            this.ladybug = ladybug;
            this.x = x;
            this.y = y;
            this.z = z;
            this.born = born;
            this.life = life;
            double a = RANDOM.nextDouble() * Math.PI * 2;
            tx = Math.cos(a);
            tz = Math.sin(a);
            keep();
        }

        void keep() {
            lastX = x;
            lastY = y;
            lastZ = z;
            lastTx = tx;
            lastTy = ty;
            lastTz = tz;
            lastFace = face;
        }

        /** The block it is on. */
        BlockPos support() {
            return BlockPos.containing(x - face.getStepX() * 0.01, y - face.getStepY() * 0.01, z - face.getStepZ() * 0.01);
        }
    }

    private static final List<Bug> bugs = new ArrayList<>();
    private static Level level;

    private Bugs() {
    }

    public static void tick(Minecraft mc) {
        ClientLevel now = mc.level;
        Player player = mc.player;
        if (now != level) {
            bugs.clear();
            level = now;
        }
        if (now == null || player == null || mc.isPaused()) {
            return;
        }
        ResiduumConfig cfg = ResiduumConfig.get();
        if (!cfg.enabled || !cfg.bugs.enabled) {
            bugs.clear();
            return;
        }
        long time = now.getGameTime();
        double far = (REACH + 6) * (REACH + 6);
        // Gone too: an ant whose file broke up before it came out
        bugs.removeIf(b -> time - b.born > b.life || !b.out && b.leader == null
                || b.out && player.distanceToSqr(b.x, b.y, b.z) > far);
        long ladybugs = bugs.stream().filter(b -> b.ladybug).count();
        if (RANDOM.nextFloat() < ANT_TRIES && bugs.size() - ladybugs < MAX_ANTS) {
            spawn(now, player, time, false);
        }
        if (RANDOM.nextFloat() < LADYBUG_TRIES && ladybugs < MAX_LADYBUGS) {
            spawn(now, player, time, true);
        }
        if (bugs.isEmpty()) {
            return;
        }
        List<LivingEntity> walkers = now.getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(REACH + 2, HEIGHT, REACH + 2), e -> !e.isSpectator() && e.onGround());
        for (Bug b : bugs) {
            b.keep();
            if (b.leader != null && !bugs.contains(b.leader)) {
                b.leader = null; // the file broke up: each goes its own way from where it is
            }
            if (b.out) {
                for (LivingEntity e : walkers) {
                    double dx = b.x - e.getX(), dz = b.z - e.getZ();
                    if (dx * dx + dz * dz < SCARE * SCARE && Math.abs(e.getY() - b.y) < 0.6) {
                        b.runUntil = time + RUN_TICKS;
                        b.pause = 0;
                        b.leader = null;
                        face(b, dx, 0, dz); // away from the foot, along whatever it is on
                    }
                }
            }
            if (b.leader != null) {
                follow(b);
            } else if (b.out) {
                crawl(now, b, time);
            }
        }
    }

    /** One comes out on a spot round the player in a wood or among flowers, off cold or bare ground. */
    private static void spawn(ClientLevel level, Player player, long time, boolean ladybug) {
        double angle = RANDOM.nextDouble() * Math.PI * 2, distance = NEAR + RANDOM.nextDouble() * (REACH - NEAR);
        int x = (int) Math.floor(player.getX() + Math.cos(angle) * distance);
        int z = (int) Math.floor(player.getZ() + Math.sin(angle) * distance);
        // The ground, under the trees too
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
        BlockPos ground = new BlockPos(x, y, z);
        if (Math.abs(y + 1 - player.getY()) > HEIGHT || !solid(level, ground) || !free(level, ground.above())
                || !soil(level.getBlockState(ground)) || level.getBiome(ground).value().getBaseTemperature() < COLD
                || !wild(level, ground, ladybug)) {
            return;
        }
        Bug first = new Bug(ladybug, x + 0.2 + RANDOM.nextDouble() * 0.6, y + 1, z + 0.2 + RANDOM.nextDouble() * 0.6,
                time, 600 + RANDOM.nextInt(600));
        bugs.add(first);
        // Now and then two or three ants in a file, coming out one after another on the first one's trail
        int file = !ladybug && RANDOM.nextFloat() < 0.3f ? 1 + RANDOM.nextInt(2) : 0;
        for (int k = 1; k <= file; k++) {
            Bug ant = new Bug(false, first.x, first.y, first.z, time, first.life + k * 20);
            ant.leader = first;
            ant.place = k;
            ant.out = false;
            bugs.add(ant);
        }
    }

    /** Ground they come out on. Not by the dirt tag alone: from 26.3 it no longer holds grass blocks. */
    private static boolean soil(BlockState s) {
        return s.is(BlockTags.DIRT) || s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.PODZOL) || s.is(Blocks.MOSS_BLOCK)
                || s.is(Blocks.DIRT_PATH) || s.is(Blocks.COARSE_DIRT) || s.is(Blocks.ROOTED_DIRT);
    }

    /** Whether enough grows round a spot: trees or thick plants for ants, flowers, bushes or leaves for ladybugs. */
    private static boolean wild(Level level, BlockPos ground, boolean ladybug) {
        int score = 0;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                for (int dy = 1; dy <= 3; dy++) {
                    BlockState s = level.getBlockState(p.set(ground.getX() + dx, ground.getY() + dy, ground.getZ() + dz));
                    score += s.is(BlockTags.LOGS) ? (ladybug ? 0 : 2) : s.is(BlockTags.FLOWERS) || s.is(BlockTags.LEAVES)
                            || s.is(Blocks.FERN) || s.is(Blocks.LARGE_FERN) || s.is(Blocks.BUSH)
                            || s.is(Blocks.SWEET_BERRY_BUSH) || s.is(Blocks.FIREFLY_BUSH) || s.is(Blocks.LEAF_LITTER) ? 1 : 0;
                    if (score >= (ladybug ? LADYBUG_HABITAT : HABITAT)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** A whole block, to crawl on. */
    private static boolean solid(Level level, BlockPos pos) {
        return level.getBlockState(pos).isCollisionShapeFullBlock(level, pos);
    }

    /** Room to crawl in front of a face: nothing whole there, no water or lava, no snow. */
    private static boolean free(Level level, BlockPos pos) {
        BlockState s = level.getBlockState(pos);
        return !s.isCollisionShapeFullBlock(level, pos) && s.getFluidState().isEmpty() && !s.is(Blocks.SNOW);
    }

    /** Turns a bug to face (dx, dy, dz) as far as it can along the face it is on. */
    private static void face(Bug b, double dx, double dy, double dz) {
        Direction n = b.face;
        double along = dx * n.getStepX() + dy * n.getStepY() + dz * n.getStepZ();
        double x = dx - along * n.getStepX(), y = dy - along * n.getStepY(), z = dz - along * n.getStepZ();
        double len = Math.sqrt(x * x + y * y + z * z);
        if (len > 1e-6) {
            b.tx = x / len;
            b.ty = y / len;
            b.tz = z / len;
        }
    }

    /** Turns its way round the face's outward side by a radians. */
    private static void rotate(Bug b, double a) {
        double nx = b.face.getStepX(), ny = b.face.getStepY(), nz = b.face.getStepZ();
        double cx = ny * b.tz - nz * b.ty, cy = nz * b.tx - nx * b.tz, cz = nx * b.ty - ny * b.tx;
        double c = Math.cos(a), s = Math.sin(a);
        face(b, b.tx * c + cx * s, b.ty * c + cy * s, b.tz * c + cz * s);
    }

    /** On its own: on at a pace that eases up and down, turning by a turn that drifts, stopping now and then. */
    private static void crawl(Level level, Bug b, long time) {
        boolean running = time < b.runUntil;
        float target = running ? RUN_SPEED : b.pause > 0 ? 0 : b.ladybug ? LADYBUG_SPEED : ANT_SPEED;
        if (b.pause > 0 && !running) {
            b.pause--;
        }
        b.speed += (target - b.speed) * 0.2f;
        b.turn = b.turn * 0.92f + (RANDOM.nextFloat() - 0.5f) * (b.ladybug ? 0.05f : 0.035f);
        if (b.speed < 0.005f) {
            return;
        }
        rotate(b, b.turn);
        step(level, b, b.speed * PX);
        b.trail.add(b.x);
        b.trail.add(b.y);
        b.trail.add(b.z);
        b.trail.add(b.face.ordinal());
        b.trail.add(b.tx);
        b.trail.add(b.ty);
        b.trail.add(b.tz);
        if (b.trail.size() > STATE * (FILE_GAP * 3 + 40)) {
            b.trail.removeElements(0, STATE * 40);
        }
        if (!running && RANDOM.nextFloat() < (b.ladybug ? 0.015f : 0.006f)) {
            b.pause = 10 + RANDOM.nextInt(b.ladybug ? 80 : 30);
        }
    }

    /**
     * Moves a bug along its face. Where it would cross an edge of the block it is on: a wall rising there, it climbs it
     * or follows its foot; the next block's face level with this one, it goes on; the face falling away, it goes over
     * onto the side below or follows the edge; with no way on, it turns about.
     */
    private static void step(Level level, Bug b, double step) {
        double nx = b.x + b.tx * step, ny = b.y + b.ty * step, nz = b.z + b.tz * step;
        BlockPos s = b.support();
        Direction e = null;
        for (Direction d : Direction.values()) {
            if (d.getAxis() == b.face.getAxis()) {
                continue;
            }
            double c = d.getAxis().choose(nx, ny, nz), lo = d.getAxis().choose(s.getX(), s.getY(), s.getZ());
            if (d.getAxisDirection() == Direction.AxisDirection.POSITIVE ? c >= lo + 1 : c < lo) {
                e = d;
                break;
            }
        }
        if (e == null) {
            b.x = nx;
            b.y = ny;
            b.z = nz;
            return;
        }
        Direction n = b.face;
        BlockPos front = s.relative(n);
        double across = b.tx * e.getStepX() + b.ty * e.getStepY() + b.tz * e.getStepZ();
        if (solid(level, front.relative(e))) {
            if (e.getOpposite() != Direction.DOWN && RANDOM.nextFloat() < UP_WALL) {
                // Up the wall ahead: on along the edge as it was, the rest of its way now up the wall
                edge(b, e, across, n);
                b.face = e.getOpposite();
            } else {
                along(b, n, e);
            }
        } else if (solid(level, s.relative(e)) && free(level, s.relative(e).relative(n))) {
            b.x = nx;
            b.y = ny;
            b.z = nz;
        } else if (e != Direction.DOWN && free(level, s.relative(e)) && RANDOM.nextFloat() < OVER_EDGE) {
            // Over the edge onto the side of the same block, going on down (or round) it
            edge(b, e, across, n.getOpposite());
            b.face = e;
        } else {
            along(b, n, e);
        }
    }

    /** Keeps a bug on the edge toward e of the block it is on, its way across the edge turned to go toward `to`. */
    private static void edge(Bug b, Direction e, double across, Direction to) {
        double plane = e.getAxis().choose(b.support().getX(), b.support().getY(), b.support().getZ())
                + (e.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0);
        switch (e.getAxis()) {
            case X -> b.x = plane;
            case Y -> b.y = plane;
            case Z -> b.z = plane;
        }
        double tx = b.tx - across * e.getStepX() + across * to.getStepX();
        double ty = b.ty - across * e.getStepY() + across * to.getStepY();
        double tz = b.tz - across * e.getStepZ() + across * to.getStepZ();
        double len = Math.sqrt(tx * tx + ty * ty + tz * tz);
        b.tx = tx / len;
        b.ty = ty / len;
        b.tz = tz / len;
    }

    /** Turns a bug to go along the edge toward e instead of over it, whichever way along was nearer its own. */
    private static void along(Bug b, Direction n, Direction e) {
        double lx = n.getStepY() * e.getStepZ() - n.getStepZ() * e.getStepY();
        double ly = n.getStepZ() * e.getStepX() - n.getStepX() * e.getStepZ();
        double lz = n.getStepX() * e.getStepY() - n.getStepY() * e.getStepX();
        double dot = lx * b.tx + ly * b.ty + lz * b.tz;
        double sign = Math.abs(dot) < 0.1 ? (RANDOM.nextBoolean() ? 1 : -1) : Math.signum(dot);
        // A little in from the edge, so it does not cross it again at once
        face(b, lx * sign - e.getStepX() * 0.15, ly * sign - e.getStepY() * 0.15, lz * sign - e.getStepZ() * 0.15);
        b.turn = 0;
    }

    /** In a file: where the leader was its place behind, once the leader has gone that far, facing the way it went. */
    private static void follow(Bug b) {
        DoubleArrayList trail = b.leader.trail;
        int at = trail.size() / STATE - 1 - b.place * FILE_GAP;
        if (at < 0) {
            return; // still coming out
        }
        int i = at * STATE;
        b.x = trail.getDouble(i);
        b.y = trail.getDouble(i + 1);
        b.z = trail.getDouble(i + 2);
        b.face = Direction.values()[(int) trail.getDouble(i + 3)];
        b.tx = trail.getDouble(i + 4);
        b.ty = trail.getDouble(i + 5);
        b.tz = trail.getDouble(i + 6);
        if (!b.out) {
            b.out = true;
            b.keep(); // just come out: nothing to draw it moving from
        }
    }

    static void render(PoseStack poseStack, SubmitNodeCollector collector, Level level, Vec3 cam) {
        quads.clear();
        float t = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
        for (Bug b : bugs) {
            if (!b.out || !View.sees(b.x, b.y, b.z, 1)) {
                continue;
            }
            // Smoothly between where it was last tick and where it is, unless it came onto another face
            double f = b.lastFace == b.face ? t : 1;
            double x = b.lastX + (b.x - b.lastX) * f, y = b.lastY + (b.y - b.lastY) * f, z = b.lastZ + (b.z - b.lastZ) * f;
            double tx = b.lastTx + (b.tx - b.lastTx) * f, ty = b.lastTy + (b.ty - b.lastTy) * f, tz = b.lastTz + (b.tz - b.lastTz) * f;
            double len = Math.sqrt(tx * tx + ty * ty + tz * tz);
            if (len < 1e-6) {
                continue;
            }
            tx /= len;
            ty /= len;
            tz /= len;
            Direction n = b.face;
            int light = OverlayRenderer.packedLight(level, BlockPos.containing(x + n.getStepX() * 0.5,
                    y + n.getStepY() * 0.5, z + n.getStepZ() * 0.5));
            double ox = x + n.getStepX() * LIFT - cam.x, oy = y + n.getStepY() * LIFT - cam.y, oz = z + n.getStepZ() * LIFT - cam.z;
            double h = SIZE / 2;
            // The head half a pixel ahead of its middle, the rest half a pixel behind
            pixel(ox + tx * h, oy + ty * h, oz + tz * h, tx, ty, tz, n, b.ladybug ? HEAD_RGB : ANT_RGB, light);
            pixel(ox - tx * h, oy - ty * h, oz - tz * h, tx, ty, tz, n, b.ladybug ? LADYBUG_RGB : ANT_RGB, light);
        }
        OverlayRenderer.submitDecal(collector, poseStack, "white", quads);
    }

    /** One pixel lying on a face looking along n, its middle at x, y, z (from the camera), turned to face t. */
    private static void pixel(double x, double y, double z, double tx, double ty, double tz, Direction n, int rgb, int light) {
        double h = SIZE / 2;
        // Along its way, and across it: t crossed with the face's outward side, so the quad faces out
        double ax = tx * h, ay = ty * h, az = tz * h;
        double cx = (ty * n.getStepZ() - tz * n.getStepY()) * h, cy = (tz * n.getStepX() - tx * n.getStepZ()) * h,
                cz = (tx * n.getStepY() - ty * n.getStepX()) * h;
        int color = OverlayRenderer.argb(1, rgb, 1);
        corner(x - ax + cx, y - ay + cy, z - az + cz, color);
        corner(x + ax + cx, y + ay + cy, z + az + cz, color);
        corner(x + ax - cx, y + ay - cy, z + az - cz, color);
        corner(x - ax - cx, y - ay - cy, z - az - cz, color);
        quads.add(n.getStepX());
        quads.add(n.getStepY());
        quads.add(n.getStepZ());
        quads.add(Float.intBitsToFloat(light));
    }

    private static void corner(double x, double y, double z, int color) {
        quads.add((float) x);
        quads.add((float) y);
        quads.add((float) z);
        quads.add(0.5f);
        quads.add(0.5f);
        quads.add(Float.intBitsToFloat(color));
    }
}
