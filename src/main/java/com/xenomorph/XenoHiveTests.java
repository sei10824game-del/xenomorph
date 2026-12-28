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
            if (Resin.is(sl.getBlockState(q)) && q.getY() >= g) check(q.getY() < g + 7 && Math.abs(q.getX() - core.getX() - 19) <= 3, "resin left in the sky at " + q.subtract(core));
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
        XenoGameTests.ground(h); h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, new AABB(h.absolutePos(new BlockPos(4, 2, 4))).inflate(48)).forEach(net.minecraft.world.entity.Entity::discard);        // no strays to fight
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

    private static String where(XenoEntity x, HiveData.Route r) { return x.caste + String.format("@%.1f/%.1f/%.1f ", r.along(x.position()), r.aside(x.position()), x.getY() - r.core().getY() + 4) + x.hive.errand() + " " + x.move() + " " + x.attack() + (x.getTarget() == null ? "" : ">" + x.getTarget().getType().toShortString()) + (x.isAlive() ? "" : " dead"); }
    /** A throne in solid rock whose stair comes out on a wide stone plain under the open sky (high up: the tests themselves run deep underground), and a brood that belongs to it. Everything wild is kept away. */
    private record Den(ServerLevel sl, HiveData.Entry hive, HiveData.Route way, java.util.List<XenoEntity> brood) {
        static Den dig(GameTestHelper h, Caste... who) {
            var sl = h.getLevel(); var at = h.absolutePos(new BlockPos(4, 2, 4)); var core = new BlockPos(at.getX(), 200, at.getZ()); var data = HiveData.get(sl); boolean trip = who.length > 0; int plain = trip ? 86 : 40, side = trip ? 42 : 26; if (trip) force(sl, core, true);
            IntBinaryOperator land = (x, z) -> core.getY() + 11;
            rock(sl, core.offset(-10, -7, -10), core.offset(24, 10, 10)); rock(sl, core.offset(-10, 8, -side), core.offset(plain, 10, side));
            var dig = new HiveDig(sl, core, 0, land, new Random(3)); dig.room(core, 8, 6, false); int out = dig.reach(0, 8, 40); dig.ramp(0, 8, out);
            var entry = new HiveData.Entry(core, "queen"); data.hives.add(entry); data.markTunneled(core); var l = data.life(core); l.way = 1; l.from = 8; l.to = out; l.wide = true; l.hunt = Long.MAX_VALUE;
            var den = new Den(sl, entry, data.route(core), new java.util.ArrayList<>());
            for (int i = 0; i < who.length; i++) { var x = XenomorphMod.XENOS.get(who[i]).get().create(sl); x.moveTo(core.getX() + (i % 3) * 2 - 1.5, core.getY() - 4, core.getZ() + (i / 3) * 2 - 1.5, 0, 0); x.setPersistenceRequired(); x.home = core; sl.addFreshEntity(x); den.brood.add(x); }
            h.onEachTick(() -> sl.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, new AABB(core).inflate(100), m -> !den.brood.contains(m) && !m.getTags().contains("bait")).forEach(net.minecraft.world.entity.Entity::discard));
            return den;
        }
        private static void force(ServerLevel sl, BlockPos c, boolean on) { for (int x = -4; x <= 8; x++) for (int z = -5; z <= 5; z++) sl.setChunkForced((c.getX() >> 4) + x, (c.getZ() >> 4) + z, on); }
        net.minecraft.world.entity.npc.Villager bait(double step) { var v = EntityType.VILLAGER.create(sl); var p = way.at(step); v.moveTo(p.x, p.y, p.z, 0, 0); v.setNoAi(true); v.addTag("bait"); sl.addFreshEntity(v); return v; }
        boolean out(XenoEntity x) { return way.along(x.position()) > way.to() + 2; }
        long away() { return brood.stream().filter(this::out).count(); }
        boolean home() { return brood.stream().allMatch(x -> (way.inside(x.position()) || way.holds(x.position())) && x.hive.errand() == HiveGoal.Errand.NONE); }
        String all() { return brood.stream().map(x -> where(x, way)).toList().toString(); }
        void close() { brood.forEach(net.minecraft.world.entity.Entity::discard); var d = HiveData.get(sl); d.hives.remove(hive); force(sl, hive.pos(), false); sl.setDayTime(1000); }
    }

    /** By night half the brood climbs out, takes what it finds and goes home with it; with nothing to find it is back by morning. The queen stays. */
    @GameTest(template = "empty", setupTicks = 40, timeoutTicks = 4000, batch = "b_nightHunt")
    public static void huntsByNightAndComesHome(GameTestHelper h) {
        var sl = h.getLevel(); sl.setDayTime(16000); var den = Den.dig(h, Caste.QUEEN, Caste.DRONE, Caste.WARRIOR, Caste.DRONE, Caste.WARRIOR); var life = HiveData.get(sl).life(den.hive.pos()); int[] stage = {0}; boolean[] left = {false}; var prey = new net.minecraft.world.entity.LivingEntity[1];
        h.onEachTick(() -> { if (den.out(den.brood.get(0))) left[0] = true; if (sl.getDayTime() % 24000 > 21000 && stage[0] < 3) sl.setDayTime(16000);
            switch (stage[0]) {
                case 0 -> { if (h.getTick() < 20) return; prey[0] = den.bait(den.way.to() + 22); life.hunt = 0; if (Hive.hunt(sl, den.hive) >= 2) stage[0] = 1; life.hunt = Long.MAX_VALUE; }
                case 1 -> { if (!prey[0].isAlive() || den.brood.get(1).friendly(prey[0])) stage[0] = 2; }
                case 2 -> { if (!den.home()) return; life.hunt = 0; if (Hive.hunt(sl, den.hive) >= 2) stage[0] = 3; life.hunt = Long.MAX_VALUE; }
                case 3 -> { check(den.brood.stream().allMatch(x -> x.hive.slips == 0), "somebody jumped home " + den.all()); if (den.away() >= 2) { stage[0] = 4; sl.setDayTime(24000 * 5 + 1000); } }
                case 4 -> { if (den.home()) stage[0] = 5; }
                default -> { } } });
        h.succeedWhen(() -> { check(stage[0] == 5, "stage " + stage[0] + " " + den.all()); check(!left[0], "the queen left her throne"); den.close(); });
    }

    /** A raid is no apparition: nobody is conjured up outside, the raiders come up their own stair and cross the country to the prey. */
    @GameTest(template = "empty", setupTicks = 40, timeoutTicks = 1500, batch = "b_raidMarch")
    public static void raidMarchesFromTheHive(GameTestHelper h) {
        var sl = h.getLevel(); sl.setDayTime(3000); var den = Den.dig(h, Caste.QUEEN, Caste.DRONE, Caste.WARRIOR, Caste.DRONE, Caste.WARRIOR); var prey = new net.minecraft.world.entity.LivingEntity[1]; var climbed = new java.util.HashSet<net.minecraft.world.entity.Entity>();
        h.onEachTick(() -> { for (var x : den.brood) if (den.way.holds(x.position())) climbed.add(x); });
        h.runAfterDelay(20, () -> { prey[0] = den.bait(den.way.to() + 40); int n = Hive.raidOne(sl, den.hive, new Random(5), true); check(n >= 3, "only " + n + " set out; hive ticks " + sl.isPositionEntityTicking(den.hive.pos()) + " prey ticks " + sl.isPositionEntityTicking(prey[0].blockPosition()) + " ready " + den.brood.stream().filter(x -> x.hive.ready()).count() + " of " + den.all());
            check(sl.getEntitiesOfClass(XenoEntity.class, new AABB(prey[0].blockPosition()).inflate(36)).isEmpty(), "raiders out of thin air"); });
        h.succeedWhen(() -> { check(prey[0] != null && prey[0].getHealth() < prey[0].getMaxHealth(), "nobody has reached the prey: " + den.all()); check(prey[0].getLastHurtByMob() == null || climbed.contains(prey[0].getLastHurtByMob()), "it did not come up the stair"); check(!den.out(den.brood.get(0)), "the queen joined in"); den.close(); });
    }

    /** Water that breaks into the stair is shut out; if it comes in by the mouth the hive digs itself another way on a dry side. */
    @GameTest(template = "empty", setupTicks = 40, timeoutTicks = 100, batch = "b_floodedStair")
    public static void floodedStairIsDrained(GameTestHelper h) {
        var den = Den.dig(h); var sl = den.sl; var core = den.hive.pos(); int to = den.way.to(); var dig = new HiveDig(sl, core, 0, (x, z) -> core.getY() + 11, new Random(1)); var water = Blocks.WATER.defaultBlockState();
        Runnable flood = () -> { for (int i = 9; i < to - 5; i++) sl.setBlock(BlockPos.containing(den.way.at(i)), water, 2); };
        check(!dig.flooded(0, 8, to), "a dry stair is called flooded"); flood.run(); sl.setBlock(BlockPos.containing(den.way.at(14)).offset(0, 1, 3), water, 2); check(dig.flooded(0, 8, to), "the flood goes unnoticed");
        int[] w = dig.drain(0, 8, to, 1); check(w != null && w[0] == 0 && w[2] == to && !dig.flooded(0, 8, to), "still wet: " + java.util.Arrays.toString(w)); check(Resin.is(sl.getBlockState(BlockPos.containing(den.way.at(14)).offset(0, 1, 3))), "the leak is open");
        flood.run(); for (int i = 3; i < 7; i++) sl.setBlock(BlockPos.containing(den.way.at(to + i)), water, 2);
        w = dig.drain(0, 8, to, 1); check(w != null && w[0] != 0 && !dig.flooded(w[0], w[1], w[2]) && !dig.flooded(0, 8, to - 8), "no dry way: " + java.util.Arrays.toString(w)); check(Resin.is(sl.getBlockState(BlockPos.containing(den.way.at(to - 5)))), "the old way is not walled up");
        den.close(); h.succeed();
    }

    /** Where the stair is outlives a restart, and is read from the steps in hives that were dug before it was written down. */
    @GameTest(template = "empty", setupTicks = 40, timeoutTicks = 100, batch = "b_routeKept")
    public static void routeIsKept(GameTestHelper h) {
        var den = Den.dig(h); var sl = den.sl; var core = den.hive.pos(); var again = HiveData.load(HiveData.get(sl).save(new net.minecraft.nbt.CompoundTag()));
        check(den.way.equals(again.route(core)), "saved " + den.way + " read " + again.route(core));
        int[] w = new HiveDig(sl, core, 0, (x, z) -> core.getY() + 11, new Random(1)).find(); check(w != null && w[0] == 0 && w[1] == 8 && w[2] == den.way.to(), "read from the steps: " + java.util.Arrays.toString(w));
        den.close(); h.succeed();
    }

    /** From the side of the stair down to the throne, and from the throne out into the open: nobody gets stuck on the way, however broad. */
    @GameTest(template = "empty", setupTicks = 40, timeoutTicks = 900, batch = "b_stairWalk")
    public static void broodWalksTheStair(GameTestHelper h) {
        h.getLevel().setDayTime(18000); var den = Den.dig(h); var sl = den.sl; var r = den.way; int out = r.to(); var core = r.core(); var all = den.brood; var up = new java.util.HashSet<XenoEntity>(); var down = new java.util.HashSet<XenoEntity>();
        Caste[] who = {Caste.WARRIOR, Caste.RUNNER, Caste.PRAETORIAN, Caste.RAVAGER, Caste.PALATINE, Caste.DRONE, Caste.WARDEN, Caste.CRUSHER};
        for (int i = 0; i < who.length; i++) { var x = XenomorphMod.XENOS.get(who[i]).get().create(sl); var p = r.at(10 + i * (out - 12) / 8.); x.moveTo(p.x, p.y + .6, p.z + ((i & 1) == 0 ? 1.9 : -1.9) * (x.getBbWidth() > 1 ? .7 : 1), 0, 0); x.setPersistenceRequired(); x.home = core; sl.addFreshEntity(x); x.hive.send(HiveGoal.Errand.RETURN, null); all.add(x); }
        h.onEachTick(() -> { for (var x : all) if (r.inside(x.position()) && (down.add(x) || !up.contains(x) && x.hive.errand() != HiveGoal.Errand.HUNT)) x.hive.send(HiveGoal.Errand.HUNT, null); else if (down.contains(x) && r.along(x.position()) > r.to() + 2 && x.hive.slips == 0) up.add(x); });
        h.succeedWhen(() -> { check(down.size() == all.size(), "still on the stair: " + all.stream().filter(x -> !down.contains(x)).map(x -> where(x, r)).toList()); check(up.size() == all.size(), "still inside: " + all.stream().filter(x -> !up.contains(x)).map(x -> where(x, r)).toList());
            den.close(); });
    }
}
