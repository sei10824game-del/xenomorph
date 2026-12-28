package com.xenomorph;

import com.xenomorph.entity.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestHolder;

import java.util.Random;
import java.util.function.IntBinaryOperator;

/** The hive itself: its ramps, side cells, nodes and queens. */
@GameTestHolder(XenomorphMod.ID)
public class XenoHiveTests {
    private static void rock(ServerLevel sl, BlockPos a, BlockPos b) { for (BlockPos q : BlockPos.betweenClosed(a, b)) sl.setBlock(q, Blocks.STONE.defaultBlockState(), 2); }
    private static void check(boolean ok, String what) { if (!ok) throw new net.minecraft.gametest.framework.GameTestAssertException(what); }

    /** The ramp as versions up to 1.0 dug it: 45 degrees for as long as anything stood in the column, tube and maw in mid-air. */
    public static void oldRamp(ServerLevel sl, BlockPos core, int dx, int dz, int last) {
        int px = Math.abs(dz), pz = Math.abs(dx); var resin = XenomorphMod.RESIN.get().defaultBlockState();
        var stair = XenomorphMod.RESIN_STAIRS.get().defaultBlockState().setValue(StairBlock.FACING, Direction.fromDelta(dx, 0, dz));
        for (int i = 4; i <= last; i++) for (int w = -1; w <= 1; w++) {
            BlockPos c = core.offset(dx * i + px * w, i - 8, dz * i + pz * w);
            sl.setBlock(c.below(), stair, 2); for (int h = 0; h < 4; h++) sl.setBlock(c.above(h), Blocks.AIR.defaultBlockState(), 2);
            if (!sl.getBlockState(c.above(4)).isSolid()) sl.setBlock(c.above(4), resin, 2);
        }
        BlockPos m = core.offset(dx * (last - 3), last - 11, dz * (last - 3));
        for (int w = -2; w <= 2; w++) for (int h = 0; h < 6; h++) if (Math.abs(w) == 2 || h == 5) sl.setBlock(m.offset(px * w, h, pz * w), resin, 2);
    }

    /** A ramp of an older version runs out of its hill, on through the sky and through the next mountain: only the part inside the first hill may stay. */
    @GameTest(template = "empty", setupTicks = 40, timeoutTicks = 100, batch = "b_oldRamp")
    public static void runawayRampComesDown(GameTestHelper h) {
        var sl = h.getLevel(); BlockPos core = h.absolutePos(new BlockPos(4, 2, 4)).above(6);
        IntBinaryOperator land = (x, z) -> { int d = x - core.getX(); return core.getY() + (d <= 26 ? 11 : d >= 44 && d <= 50 ? 60 : -12); };
        rock(sl, core.offset(3, -6, -4), core.offset(26, 10, 4)); rock(sl, core.offset(44, 30, -4), core.offset(50, 59, 4));
        oldRamp(sl, core, 1, 0, 90);
        check(sl.getBlockState(core.offset(70, 61, 0)).is(XenomorphMod.RESIN_STAIRS.get()), "the test did not build the old ramp");
        int open = new HiveDig(sl, core, 0, land, new Random(1)).trim(land);
        check(open == 1, "the ramp to +x should still lead out: " + open);
        for (int i = 4; i <= 19; i++) for (int y = 0; y < 4; y++) check(sl.isEmptyBlock(core.offset(i, i - 8 + y, 0)), "way out blocked at step " + i + " height " + y);
        for (BlockPos q : BlockPos.betweenClosed(core.offset(0, -8, -5), core.offset(96, 92, 5))) {
            int g = land.applyAsInt(q.getX(), q.getZ());
            if (Resin.is(sl.getBlockState(q)) && q.getY() >= g) check(q.getY() < g + 6 && Math.abs(q.getX() - core.getX() - 19) <= 3, "resin left in the sky at " + q.subtract(core));
        }
        for (int y = -1; y < 4; y++) check(sl.getBlockState(core.offset(47, 39 + y, 0)).is(Blocks.STONE), "the hole through the far mountain was not closed");
        h.succeed();
    }

    /** An old ramp that came out on the sea bed is plugged, and the sea closes over it. */
    @GameTest(template = "empty", setupTicks = 40, timeoutTicks = 100, batch = "b_seaRamp")
    public static void sunkenRampIsPlugged(GameTestHelper h) {
        var sl = h.getLevel(); int sea = sl.getSeaLevel(); var at = h.absolutePos(new BlockPos(4, 2, 4)); BlockPos core = new BlockPos(at.getX(), sea - 24, at.getZ());
        IntBinaryOperator land = (x, z) -> core.getY() + 11;
        rock(sl, core.offset(3, -6, -5), core.offset(40, 10, 5)); for (BlockPos q : BlockPos.betweenClosed(core.offset(3, 11, -5), core.offset(40, 23, 5))) sl.setBlock(q, Blocks.WATER.defaultBlockState(), 2);
        oldRamp(sl, core, 1, 0, 60);
        try {
            check(new HiveDig(sl, core, 0, land, new Random(1)).trim(land) == 0, "a way out under water");
            check(sl.getBlockState(core.offset(22, 15, 0)).is(Blocks.WATER), "no sea where the tube was: " + sl.getBlockState(core.offset(22, 15, 0)));
            check(sl.getBlockState(core.offset(17, 10, 0)).isSolid() && sl.isEmptyBlock(core.offset(10, 3, 0)), "the ramp is not plugged at its end");
        } finally { for (BlockPos q : BlockPos.betweenClosed(core.offset(3, -8, -5), core.offset(62, 62, 5))) if (!sl.isEmptyBlock(q)) sl.setBlock(q, Blocks.AIR.defaultBlockState(), 2); }
        h.succeed();
    }

    /** Side cells: a nursery through solid rock, connected to the throne; never through anything somebody built. */
    @GameTest(template = "empty", setupTicks = 40, timeoutTicks = 100, batch = "b_cells")
    public static void hiveGrowsCells(GameTestHelper h) {
        var sl = h.getLevel(); BlockPos core = h.absolutePos(new BlockPos(4, 2, 4)).above(40); var hive = new HiveData.Entry(core, "k_queen");
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) sl.setChunkForced((core.getX() >> 4) + x, (core.getZ() >> 4) + z, true);      // what stands in a chunk that has only just been made cannot be counted yet
        h.runAfterDelay(30, () -> {
        rock(sl, core.offset(-27, -7, -9), core.offset(27, 11, 27));
        sl.setBlock(core.offset(-20, 0, 2), Blocks.OAK_PLANKS.defaultBlockState(), 2);
        java.util.function.Supplier<HiveDig> dig = () -> new HiveDig(sl, core, 2, (x, z) -> core.getY() + 12, new Random(3));
        check(!Hive.chamber(sl, hive, dig.get(), 1, 0), "dug a cell through somebody's cellar"); check(sl.getBlockState(core.offset(-20, 0, 2)).is(Blocks.OAK_PLANKS), "planks gone");
        check(Hive.chamber(sl, hive, dig.get(), 0, 0), "no cell in solid rock");
        for (int i = 5; i < 18; i++) for (int y = 0; y < 3; y++) check(sl.getBlockState(core.offset(i, y - 4, 0)).getCollisionShape(sl, core).isEmpty(), "gallery blocked at step " + i);
        var eggs = sl.getEntitiesOfClass(XenoEggEntity.class, new AABB(core.offset(18, 0, 0)).inflate(8));
        check(eggs.size() >= 8, "nursery holds only " + eggs.size() + " eggs"); check(eggs.stream().allMatch(e -> e.strain() == 2), "wrong eggs in a K-Series hive");
        check(sl.getBlockState(core.offset(18, -5, 0)).getValue(Resin.STRAIN) == 2, "K-Series cell built of ordinary resin");
        eggs.forEach(net.minecraft.world.entity.Entity::discard);
        var sick = new HiveData.Entry(core, "pathogen_queen"); check(Hive.chamber(sl, sick, new HiveDig(sl, core, 3, (x, z) -> core.getY() + 12, new Random(3)), 2, 0), "no pathogen cell");
        check(sl.getEntitiesOfClass(XenoEggEntity.class, new AABB(core).inflate(30)).isEmpty(), "the pathogen lays eggs");
        var vermin = sl.getEntitiesOfClass(XenoEntity.class, new AABB(core).inflate(30)); check(!vermin.isEmpty() && vermin.stream().allMatch(e -> e.caste == Caste.PATHOGEN_POPPER), "no poppers in the pathogen nursery: " + vermin.size()); vermin.forEach(net.minecraft.world.entity.Entity::discard);
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) sl.setChunkForced((core.getX() >> 4) + x, (core.getZ() >> 4) + z, false);
        h.succeed(); });
    }

    /** A node mends xenos and takes the cloak off everything else. */
    @GameTest(template = "empty", setupTicks = 40, timeoutTicks = 160, batch = "b_node")
    public static void nodeHealsAndUncloaks(GameTestHelper h) {
        h.setBlock(new BlockPos(4, 2, 4), XenomorphMod.HIVE_NODE.get());
        var x = (XenoEntity) h.spawnWithNoFreeWill(XenomorphMod.XENOS.get(Caste.K_DRONE).get(), new BlockPos(6, 2, 4)); x.setHealth(5);
        var pig = h.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(2, 2, 2)); pig.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 2000));
        h.succeedWhen(() -> { check(x.getHealth() >= 9, "not healed: " + x.getHealth()); check(!pig.hasEffect(MobEffects.INVISIBILITY), "still cloaked"); });
    }

    /** The queen falls: her brood rages, one of them takes her place; when all are dead the hive is silent. */
    @GameTest(template = "empty", setupTicks = 40, timeoutTicks = 100, batch = "b_succession")
    public static void hiveOutlivesItsQueen(GameTestHelper h) {
        var sl = h.getLevel(); var data = HiveData.get(sl); var hive = new HiveData.Entry(h.absolutePos(new BlockPos(4, 3, 4)), "queen"); data.hives.add(hive);
        java.util.function.Supplier<java.util.List<XenoEntity>> brood = () -> sl.getEntitiesOfClass(XenoEntity.class, new AABB(hive.pos()).inflate(12), XenoEntity::isAlive);
        var old = new java.util.ArrayList<net.minecraft.world.entity.Entity>(); sl.getAllEntities().forEach(old::add); old.stream().filter(XenoEntity::isXeno).forEach(net.minecraft.world.entity.Entity::discard);   // survivors of earlier tests are no part of this brood
        try {
            var queen = (XenoEntity) h.spawnWithNoFreeWill(XenomorphMod.XENOS.get(Caste.QUEEN).get(), new BlockPos(4, 2, 4));
            for (int i = 0; i < 3; i++) h.spawnWithNoFreeWill(XenomorphMod.XENOS.get(i == 1 ? Caste.WARRIOR : Caste.DRONE).get(), new BlockPos(2 + 2 * i, 2, 6));
            Hive.pass(sl, hive, brood.get()); check(data.life(hive.pos()).orphan == 0, "orphaned with a living queen");
            queen.kill(); check(brood.get().stream().allMatch(x -> x.hasEffect(MobEffects.MOVEMENT_SPEED)), "the brood does not care"); queen.discard();
            Hive.pass(sl, hive, brood.get()); check(brood.get().stream().noneMatch(x -> x.caste == Caste.QUEEN), "crowned too soon");
            Hive.pass(sl, hive, brood.get()); check(brood.get().stream().filter(x -> x.caste == Caste.QUEEN).count() == 1 && brood.get().size() == 3, "no successor");
            check(!data.silent(hive.pos()), "silent while they live");
            for (var x : brood.get()) for (int i = 0; i < 9 && x.isAlive(); i++) x.kill();
            check(data.silent(hive.pos()), "not silent after the last death");
        } finally { data.hives.remove(hive); brood.get().forEach(net.minecraft.world.entity.Entity::discard); }
        h.succeed();
    }
}
