package com.xenomorph;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.common.Tags;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.function.IntBinaryOperator;

/** Digs what a hive is made of: domed cells, level galleries, and one short ramp to daylight. All floors lie four blocks below the core. */
final class HiveDig {
    static final int[][] DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    /** Distance of a side cell from the core, its radius, and the longest ramp a new hive may have / an old deep one may need. */
    static final int OUT = 18, CELL = 6, RAMP = 40, DEEP = 70, WIDE = 2, HIGH = 5;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    private final ServerLevel sl; private final BlockPos core; private final IntBinaryOperator ground; private final Random r;
    private final BlockState resin;

    HiveDig(ServerLevel sl, BlockPos core, int strain, IntBinaryOperator surface, Random r) {
        this.sl = sl; this.core = core; this.r = r; resin = Resin.of(XenomorphMod.RESIN, strain);
        Map<Long, Integer> memo = new HashMap<>();
        ground = (x, z) -> memo.computeIfAbsent(BlockPos.asLong(x, 0, z), k -> surface.applyAsInt(x, z));
    }
    private BlockState rib(Direction.Axis a) { return Resin.of(XenomorphMod.RESIN_RIB, resin.getValue(Resin.STRAIN)).setValue(RotatedPillarBlock.AXIS, a); }
    private BlockState web() { return Resin.of(XenomorphMod.RESIN_WEB, resin.getValue(Resin.STRAIN)); }
    private void put(BlockPos p, BlockState s) { var o = sl.getBlockState(p); if (o != s && o.getDestroySpeed(sl, p) >= 0 && !o.hasBlockEntity()) sl.setBlock(p, s, o.getFluidState().isEmpty() ? 2 : 3); }   // never bedrock, never a chest; what flowed here has to notice that it is cut off

    // ------------------------------------------------------------------ reading the land
    /** Height of the bare terrain the world generator made: first free y, nothing built or grown on top counts. Asked every four blocks only (each answer costs milliseconds), which is also the grid the generator itself blends between. */
    static IntBinaryOperator terrain(ServerLevel sl) {
        var cs = sl.getChunkSource(); Map<Long, Integer> memo = new HashMap<>();
        IntBinaryOperator at = (gx, gz) -> memo.computeIfAbsent(BlockPos.asLong(gx, 0, gz), k -> cs.getGenerator().getBaseHeight(gx << 2, gz << 2, Heightmap.Types.OCEAN_FLOOR_WG, sl, cs.randomState()));
        return (x, z) -> {
            int gx = x >> 2, gz = z >> 2; double fx = (x & 3) / 4., fz = (z & 3) / 4.;
            return (int) Math.round(Mth.lerp2(fx, fz, at.applyAsInt(gx, gz), fx == 0 ? 0 : at.applyAsInt(gx + 1, gz), fz == 0 ? 0 : at.applyAsInt(gx, gz + 1), fx == 0 || fz == 0 ? 0 : at.applyAsInt(gx + 1, gz + 1)));
        };
    }
    /** First free y above the ground as it is now. Trees, towers and old resin are not ground: a ramp once climbed them into the sky. */
    static IntBinaryOperator ground(ServerLevel sl) {
        return (x, z) -> {
            var c = sl.getChunk(x >> 4, z >> 4); int y = c.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15);
            for (var p = new BlockPos.MutableBlockPos(x, y, z); y > sl.getMinBuildHeight(); y--) { var s = c.getBlockState(p.setY(y)); if (soil(s) && wild(s)) break; }
            return y + 1;
        };
    }
    private static boolean soil(BlockState s) { return s.isSolid() && !s.is(BlockTags.LEAVES) && !s.is(BlockTags.LOGS) && !Resin.is(s); }
    /** Rock, soil, water, plants, resin or air: nobody built this. */
    private static boolean wild(BlockState s) {
        return !s.hasBlockEntity() && (s.isAir() || s.canBeReplaced() || Resin.is(s) || s.is(BlockTags.OVERWORLD_CARVER_REPLACEABLES) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.DIRT) || s.is(Tags.Blocks.STONE) || s.is(Tags.Blocks.ORES)
                || s.is(Tags.Blocks.GRAVEL) || s.is(Tags.Blocks.SAND) || s.is(Tags.Blocks.SANDSTONE) || s.is(Blocks.CLAY) || s.is(BlockTags.ICE) || s.is(BlockTags.CORAL_BLOCKS) || s.is(Blocks.SMOOTH_BASALT) || s.is(Blocks.DRIPSTONE_BLOCK) || s.is(Blocks.POINTED_DRIPSTONE) || s.is(Blocks.OBSIDIAN) || s.is(Blocks.MAGMA_BLOCK));
    }

    private int fy(int i, int from) { return core.getY() - 4 + i - from; }
    /** Step at which a ramp starting at step from comes out on dry ground, or -1: too far, under water, or over a cliff. */
    int reach(int d, int from, int max) {
        for (int i = from + 4; i <= max; i++) {
            int x = core.getX() + DIRS[d][0] * i, z = core.getZ() + DIRS[d][1] * i, g = ground.applyAsInt(x, z), y = fy(i, from);
            if (y >= g) return y - g > 2 || wet(d, from, i) ? -1 : i;
        }
        return -1;
    }
    private boolean wet(BlockPos q) { return !sl.getFluidState(q).isEmpty(); }
    /** Water or lava so near the mouth that it would run down the stair. */
    private boolean wet(int d, int from, int to) {
        int dx = DIRS[d][0], dz = DIRS[d][1];
        for (int i = to - 3; i <= to + 7; i++) for (int w = -WIDE - 4; w <= WIDE + 4; w++) for (int h = -1; h <= HIGH + 1; h++) if (wet(new BlockPos(core.getX() + dx * i + Math.abs(dz) * w, fy(to, from) + h, core.getZ() + dz * i + Math.abs(dx) * w))) return true;
        return false;
    }
    /** Does water stand or run on the stair? */
    boolean flooded(int d, int from, int to) { int n = 0; for (int i = from; i <= to; i++) if (wet(new BlockPos(core.getX() + DIRS[d][0] * i, fy(i, from), core.getZ() + DIRS[d][1] * i))) n++; return n > 1; }
    /** A flooded stair: if the mouth is dry the leak in its walls is closed; otherwise it is walled up and another one dug on a dry side that is still free (taken: bits). Returns {direction, first, last}, or null if the hive is shut in now. */
    int[] drain(int d, int from, int to, int taken) {
        if (!untouched(d, from, to)) return new int[]{d, from, to};
        if (!wet(d, from, to)) { ramp(d, from, to); return new int[]{d, from, to}; }
        int dx = DIRS[d][0], dz = DIRS[d][1];
        for (int i = from; i <= to; i++) for (int w = -WIDE; w <= WIDE; w++) for (int h = 0; h < HIGH; h++) { BlockPos q = new BlockPos(core.getX() + dx * i + Math.abs(dz) * w, fy(i, from) + h, core.getZ() + dz * i + Math.abs(dx) * w); if (i > to - 8 && i < to - 3) put(q, resin); else if (i <= to - 8 && wet(q)) put(q, AIR); }
        int b = best(from, RAMP, taken); if (b < 0) return null;
        int out = reach(b, from, RAMP); ramp(b, from, out); return new int[]{b, from, out};
    }
    /** Direction with the shortest way out; somebody's tower or a tree on the spot is only a last resort. -1 if there is none. */
    int best(int from, int max) { return best(from, max, 0); }
    private int best(int from, int max, int taken) {
        int b = -1, len = 999;
        for (int d = 0; d < 4; d++) if ((taken >> d & 1) == 0) {
            int i = reach(d, from, max); if (i < 0) continue;
            int x = core.getX() + DIRS[d][0] * i, z = core.getZ() + DIRS[d][1] * i;
            if (sl.getChunk(x >> 4, z >> 4).getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15) > ground.applyAsInt(x, z) + 3) i += 24;
            if (i < len) { len = i; b = d; }
        }
        return b;
    }

    // ------------------------------------------------------------------ digging
    /** The stair is 5 wide and 5 high (a Praetorian or Palatine passes on all fours), a level gallery 3 by 4. A way from step from to step to: a stair (rise 1) or a level gallery (rise 0). Rock around it is overgrown with resin and ribs; nothing is ever placed in the open air. */
    void way(int d, int from, int to, int rise) {
        int dx = DIRS[d][0], dz = DIRS[d][1], px = Math.abs(dz), pz = Math.abs(dx);
        BlockState stair = Resin.of(XenomorphMod.RESIN_STAIRS, resin.getValue(Resin.STRAIN)).setValue(StairBlock.FACING, Direction.fromDelta(dx, 0, dz));
        int W = rise == 1 ? WIDE : 1, H = rise == 1 ? HIGH : 4;
        for (int i = from; i <= to; i++) {
            BlockPos c = new BlockPos(core.getX() + dx * i, fy(rise == 1 ? i : from, from), core.getZ() + dz * i);
            for (int w = -W; w <= W; w++) {
                put(c.offset(px * w, -1, pz * w), rise == 1 ? stair : resin);
                for (int h = 0; h < H; h++) put(c.offset(px * w, h, pz * w), AIR);
            }
            for (int w = -W - 1; w <= W + 1; w++) for (int h = -1; h <= H; h++) {
                boolean side = Math.abs(w) == W + 1;
                if (!side && h != H) continue;                                     // the passage itself
                BlockPos q = c.offset(px * w, h, pz * w); BlockState st = sl.getBlockState(q);
                boolean wet = !st.getFluidState().isEmpty() || !st.isSolid() && (wet(q.above()) || wet(q.offset(px * Integer.signum(w), 0, pz * Integer.signum(w))));      // or it will be in a moment
                if (q.getY() >= ground.applyAsInt(q.getX(), q.getZ()) && !wet) continue;
                if (wet || st.getBlock() instanceof FallingBlock) put(q, resin);   // loose or wet rock would fill the passage
                else if (i % 4 == 2 && (!side || h >= 0 && h < H)) {
                    put(q, rib(side ? Direction.Axis.Y : dx != 0 ? Direction.Axis.Z : Direction.Axis.X));
                    BlockPos o = side ? q.offset(px * Integer.signum(w), 0, pz * Integer.signum(w)) : q.above();   // what shows between the ribs is resin too
                    if (o.getY() < ground.applyAsInt(o.getX(), o.getZ())) put(o, resin);
                }
                else if (!side && !st.isSolid() || st.isSolid() && (i % 4 != 0 || r.nextInt(5) < 2)) put(q, resin);
            }
        }
    }

    /** The ramp to daylight and its maw: a stair that ends where the ground begins. */
    void ramp(int d, int from, int to) {
        way(d, from, to, 1);
        int dx = DIRS[d][0], dz = DIRS[d][1], px = Math.abs(dz), pz = Math.abs(dx);
        for (int i = Math.max(from - 2, 5); i < from; i++) for (int w = -WIDE; w <= WIDE; w++) for (int h = 0; h < HIGH; h++) { BlockPos q = new BlockPos(core.getX() + dx * i + px * w, fy(from, from) + h, core.getZ() + dz * i + pz * w); if (wild(sl.getBlockState(q))) put(q, AIR); }      // the rim of the vault makes no sill before the first step
        BlockPos m = new BlockPos(core.getX() + dx * to, fy(to, from), core.getZ() + dz * to);
        for (int i = 1; i <= 3; i++) for (int w = -WIDE; w <= WIDE; w++) for (int h = 0; h < HIGH; h++) { BlockPos q = m.offset(dx * i + px * w, h, dz * i + pz * w); if (wild(sl.getBlockState(q))) put(q, AIR); }   // a clear step out
        for (int i = 1; i <= 8; i++) {                                                  // where the land falls away the lip goes down with it, a step at a time: they have to get back in
            int y = m.getY() - Math.max(0, i - 2); boolean gap = false;
            for (int w = -WIDE; w <= WIDE; w++) for (int h = 1; h <= 9; h++) { BlockPos q = new BlockPos(m.getX() + dx * i + px * w, y - h, m.getZ() + dz * i + pz * w); if (q.getY() < ground.applyAsInt(q.getX(), q.getZ()) || !wild(sl.getBlockState(q))) break; put(q, resin); gap = true; }
            if (!gap) break;
        }
        int[][] tusk = {{4, 0}, {4, 1}, {4, 2}, {4, 3}, {4, 4}, {3, 4}, {3, 5}, {2, 5}, {2, 6}, {1, 6}, {0, 6}};            // face to face and solid at the bends, or the arch seems to float
        for (int k = -1; k <= 1; k++) for (int side = -1; side <= 1; side += 2) {      // three pairs of ribs bend over the opening, the outer ones shorter
            for (int n = 0; n < (k == 0 ? 11 : k < 0 ? 9 : 5); n++) {
                BlockPos q = m.offset(dx * k * 2 + px * side * tusk[n][0], tusk[n][1], dz * k * 2 + pz * side * tusk[n][0]);
                put(q, n < 4 ? rib(Direction.Axis.Y) : n < 9 ? resin : rib(dx != 0 ? Direction.Axis.Z : Direction.Axis.X));
                if (n == 0) for (int y = 1; y < 5 && !soil(sl.getBlockState(q.below(y))); y++) put(q.below(y), resin);
            }
            if (k == 0) for (int y = 3; y > 1; y--) put(m.offset(px * side * 3, y, pz * side * 3), web());
        }
        for (int i = 0; i < 110; i++) {                                                 // the ground around it is stained with resin
            int x = m.getX() + (int) Math.round(r.nextGaussian() * 2.6), z = m.getZ() + (int) Math.round(r.nextGaussian() * 2.6);
            BlockPos q = new BlockPos(x, ground.applyAsInt(x, z) - 1, z);
            if (Math.abs(q.getY() - m.getY()) < 5 && soil(sl.getBlockState(q)) && wild(sl.getBlockState(q))) put(q, resin);
        }
    }

    /** A domed cell with a level floor and wavering walls: a resin shell, and ribs that arch from the floor to the crown. Unless it is sealed, caves it cuts into stay open. */
    void room(BlockPos c, double rad, int high, boolean sealed) {
        double a1 = r.nextDouble() * 6.28, a2 = r.nextDouble() * 6.28; int n = (int) rad + 3;
        java.util.function.DoubleUnaryOperator wall = a -> rad * (1 + .08 * Math.sin(3 * a + a1) + .05 * Math.sin(5 * a + a2));
        for (int dx = -n; dx <= n; dx++) for (int dz = -n; dz <= n; dz++) for (int dy = -6; dy <= high + 2; dy++) {
            double h = Math.hypot(dx, dz) / wall.applyAsDouble(Math.atan2(dz, dx)), v = dy < -1 ? (dy + 1) / 7. : (dy + 1.) / (high + 1), k = Math.sqrt(h * h + v * v);
            BlockPos q = c.offset(dx, dy, dz);
            if (k <= 1 && dy >= -4) put(q, AIR);
            else if (k <= 1 + 1.7 / rad && (sealed || dy < -4 || !sl.getBlockState(q).isAir())) put(q, resin);
        }
        for (int i = 0; i < 8; i++) for (int s = 0; s <= 60; s++) {
            double a = Math.PI / 8 + i * Math.PI / 4, f = -.44 + s / 60. * 2.01, up = Math.sin(f), out = wall.applyAsDouble(a) * Math.cos(f) - .7;
            BlockPos q = c.offset((int) Math.round(Math.cos(a) * out), (int) Math.round(-1 + up * (up < 0 ? 7 : high + 1)), (int) Math.round(Math.sin(a) * out));
            if (out > 0 && sl.isEmptyBlock(q)) put(q, rib(up < .8 ? Direction.Axis.Y : Math.abs(Math.cos(a)) > .7 ? Direction.Axis.X : Direction.Axis.Z));
        }
    }
    /** Strands and stalactites from the roof of a cell. */
    void hang(BlockPos c, int rad, int n) {
        for (int i = 0; i < n; i++) {
            BlockPos q = c.offset(r.nextInt(rad * 2 + 1) - rad, 0, r.nextInt(rad * 2 + 1) - rad);
            for (int y = 0; y < 9 && sl.isEmptyBlock(q); y++) q = q.above();
            if (!soil(sl.getBlockState(q)) && !Resin.is(sl.getBlockState(q))) continue;
            int hard = r.nextInt(3), len = hard + 1 + r.nextInt(3);
            for (int k = 1; k <= len && sl.isEmptyBlock(q.below(k)) && sl.isEmptyBlock(q.below(k + 2)); k++) put(q.below(k), k <= hard ? rib(Direction.Axis.Y) : web());
        }
    }

    /** Digs one side cell and the gallery to it. Only through untouched rock with a roof above it; null if there is no room in that direction. */
    BlockPos cell(int d) {
        BlockPos c = core.offset(DIRS[d][0] * OUT, 0, DIRS[d][1] * OUT);
        for (int x = -7; x <= 7; x += 7) for (int z = -7; z <= 7; z += 7) if (ground.applyAsInt(c.getX() + x, c.getZ() + z) < core.getY() + 9) return null;
        for (BlockPos q : BlockPos.betweenClosed(c.offset(-8, -6, -8), c.offset(8, 6, 8))) if (!wild(sl.getBlockState(q))) return null;
        int from = 4; while (from < 10 && sl.isEmptyBlock(core.offset(DIRS[d][0] * from, -3, DIRS[d][1] * from))) from++;
        for (int i = from; i < OUT; i++) for (int w = -2; w <= 2; w++) for (int h = -5; h <= 0; h++) if (!wild(sl.getBlockState(core.offset(DIRS[d][0] * i + Math.abs(DIRS[d][1]) * w, h, DIRS[d][1] * i + Math.abs(DIRS[d][0]) * w)))) return null;
        room(c, CELL, 4, true); way(d, from, OUT - CELL, 0); hang(c, CELL - 1, 12);
        return c;
    }

    // ------------------------------------------------------------------ the way out of hives dug before it was written down
    /** {direction, first step, last step} of the stair that leads out, read from the steps still standing (a few may be missing); null if there is none. */
    int[] find() {
        int[] best = null;
        for (int d = 0; d < 4; d++) for (int from : new int[]{8, 4}) {
            int last = -1; for (int i = from; i <= DEEP + 8 && i - Math.max(last, from) < 5; i++) if (sl.getBlockState(new BlockPos(core.getX() + DIRS[d][0] * i, fy(i, from) - 1, core.getZ() + DIRS[d][1] * i)).is(XenomorphMod.RESIN_STAIRS.get())) last = i;
            if (last > from + 3 && (best == null || last - from > best[2] - best[1])) best = new int[]{d, from, last};
        }
        return best;
    }
    /** Is the stair as wide and high as they are dug today? If not it is widened, unless somebody has built into the rock around it. */
    boolean widen(int d, int from, int to) {
        int dx = DIRS[d][0], dz = DIRS[d][1], px = Math.abs(dz), pz = Math.abs(dx); boolean wide = true;
        for (int i = from; i <= to; i++) for (int w = -WIDE; w <= WIDE; w++) for (int h = 0; h < HIGH; h++) if (!sl.isEmptyBlock(new BlockPos(core.getX() + dx * i + px * w, fy(i, from) + h, core.getZ() + dz * i + pz * w))) wide = false;
        if (wide) return true;
        if (!untouched(d, from, to)) return false;
        ramp(d, from, to); return true;
    }
    /** Has nobody built into the stair or the rock around it? */
    private boolean untouched(int d, int from, int to) {
        int dx = DIRS[d][0], dz = DIRS[d][1], px = Math.abs(dz), pz = Math.abs(dx);
        for (int i = from; i <= to + 3; i++) for (int w = -WIDE - 2; w <= WIDE + 2; w++) for (int h = -2; h <= HIGH + 1; h++) if (!wild(sl.getBlockState(new BlockPos(core.getX() + dx * i + px * w, fy(Math.min(i, to), from) + h, core.getZ() + dz * i + pz * w)))) return false;
        return true;
    }

    // ------------------------------------------------------------------ cleaning up after older versions
    /**
     * Older hives climbed on at 45 degrees for up to 150 blocks, resin tube and all, over valleys and up the side of towers.
     * Keeps each old ramp up to the first place it meets the open air, takes the rest down and closes the holes it bored. Returns the directions (bits) that still lead out.
     */
    int trim(IntBinaryOperator terrain) {
        int open = 0;
        for (int d = 0; d < 4; d++) {
            int dx = DIRS[d][0], dz = DIRS[d][1], px = Math.abs(dz), pz = Math.abs(dx), end = 4;
            if (!dug(d, 7) && !dug(d, 9)) continue;
            while (end < 150 && fy(end, 4) < terrain.applyAsInt(core.getX() + dx * end, core.getZ() + dz * end)) end++;
            int gx = core.getX() + dx * end, gz = core.getZ() + dz * end;
            int wet = 0; for (int i = 0; i < 4; i++) for (int w = -3; w <= 3; w += 6) for (int h = 0; h < 4; h++) if (!sl.getFluidState(new BlockPos(gx + dx * i + px * w, fy(end, 4) + h, gz + dz * i + pz * w)).isEmpty()) wet++;
            boolean dry = end < 150 && wet < 8;                                       // the tube itself keeps the sea out, so look beside it
            if (!dry) end -= 6;                                                       // it came out under water: that end is plugged with rock
            for (int i = Math.max(4, end - 6); i < 150; i++) {
                boolean mine = dug(d, i); int g = terrain.applyAsInt(core.getX() + dx * i, core.getZ() + dz * i);
                for (int w = -3; w <= 3; w++) {
                    int x = core.getX() + dx * i + px * w, z = core.getZ() + dz * i + pz * w;
                    for (int h = -1; h <= 6; h++) {
                        BlockPos q = new BlockPos(x, fy(i, 4) + h, z); BlockState st = sl.getBlockState(q);
                        boolean hole = mine && st.isAir() && Math.abs(w) <= 1 && h >= 0 && h < 4;
                        if (!Resin.is(st) && !hole || i <= end && q.getY() < g) continue;   // up to the way out only what stuck out of the ground goes
                        boolean sea = !dry && q.getY() < sl.getSeaLevel();
                        put(q, q.getY() < g ? (q.getY() >= g - 3 ? Blocks.DIRT : Blocks.STONE).defaultBlockState() : sea ? Blocks.WATER.defaultBlockState() : AIR);
                    }
                }
            }
            if (dry) { ramp(d, 4, end); open |= 1 << d; }
        }
        return open;
    }
    private boolean dug(int d, int i) { return sl.getBlockState(new BlockPos(core.getX() + DIRS[d][0] * i, fy(i, 4) - 1, core.getZ() + DIRS[d][1] * i)).is(XenomorphMod.RESIN_STAIRS.get()); }
}
