package com.xenomorph;

import com.xenomorph.entity.*;
import com.xenomorph.entity.XenoTactics.Move;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestHolder;

import java.util.EnumSet;
import java.util.Set;

/** How xenos move and fight between their attacks: every behaviour must come up on its own in the situation it was made for. */
@GameTestHolder(XenomorphMod.ID)
public class XenoTacticsTests {
    private static final java.util.Map<Integer, String> DBG = new java.util.HashMap<>();
    private static void fill(GameTestHelper h, int x0, int y0, int z0, int x1, int y1, int z1, Block b) { for (BlockPos q : BlockPos.betweenClosed(x0, y0, z0, x1, y1, z1)) h.setBlock(q.immutable(), b); }
    private static void arena(GameTestHelper h) {
        XenoGameTests.ground(h);
        var old = new java.util.ArrayList<net.minecraft.world.entity.Entity>(); h.getLevel().getAllEntities().forEach(old::add);                                  // survivors of earlier tests would join in
        for (var e : old) if (e instanceof Mob || e instanceof net.minecraft.world.entity.projectile.Projectile) e.discard();
        fill(h, -7, 25, -5, 25, 25, 14, Blocks.STONE); fill(h, -6, 2, -4, 24, 24, 13, Blocks.AIR);                              // the lid holds back gravel and lava above
        fill(h, -6, 0, -4, 24, 1, 13, Blocks.STONE); }
    /** Blows may fling the prey, but it is back on its mark as soon as nothing holds it. */
    private static void anchor(GameTestHelper h, XenoEntity x, LivingEntity p) { var at = p.position(); h.onEachTick(() -> { if (x.holding() == null && p.distanceToSqr(at) > 0.5) { p.setPos(at); p.setDeltaMovement(0, 0, 0); } }); }
    /** A victim that stands where it is put and takes a thousand points of damage. */
    private static Mob prey(GameTestHelper h, EntityType<? extends Mob> t, int x, int y, int z, float hp) {
        Mob m = h.spawnWithNoFreeWill(t, new BlockPos(x, y, z)); m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(Math.max(20, hp)); m.setHealth(hp); m.setPersistenceRequired(); return m;
    }
    private static XenoEntity xeno(GameTestHelper h, Caste c, int x, int y, int z, boolean will) {
        var t = XenomorphMod.XENOS.get(c).get(); XenoEntity e = (XenoEntity) (will ? h.spawn(t, new BlockPos(x, y, z)) : h.spawnWithNoFreeWill(t, new BlockPos(x, y, z))); e.setPersistenceRequired(); return e;
    }
    private static Set<Move> watch(GameTestHelper h, XenoEntity x, LivingEntity p) { Set<Move> seen = EnumSet.noneOf(Move.class); h.onEachTick(() -> { if (x.isAlive()) { if (p.isAlive()) x.setTarget(p); String z = x.move() + " " + x.attack(); if (!z.equals(DBG.put(x.getId(), z))) System.out.println("DBG " + x.getId() + " " + x.caste + " t=" + h.getTick() + " " + z + " at " + h.relativePos(x.blockPosition()) + " d=" + x.distanceTo(p) + " cd=" + x.cooldown + " hp=" + p.getHealth() + " prey=" + h.relativePos(p.blockPosition()) + " los=" + x.hasLineOfSight(p) + " wet=" + p.isInWater()); seen.add(x.move()); } }); return seen; }
    private static void need(boolean ok, String why) { if (!ok) throw new GameTestAssertException(why); }

    @GameTest(template = "empty", setupTicks = 40, timeoutTicks = 400, batch = "t_crawl")
    public static void crawlsThroughGap(GameTestHelper h) {
        arena(h); fill(h, 8, 2, -4, 8, 5, 13, Blocks.STONE); fill(h, 2, 6, -4, 14, 6, 13, Blocks.STONE); fill(h, 2, 2, -4, 2, 5, 13, Blocks.STONE); h.setBlock(new BlockPos(8, 2, 4), Blocks.AIR);
        XenoConfig.ENABLE_CEILING_AMBUSH.set(false);
        Mob v = prey(h, EntityType.VILLAGER, 13, 2, 4, 1000); XenoEntity d = xeno(h, Caste.DRONE, 4, 2, 7, true); var seen = watch(h, d, v);
        h.succeedWhen(() -> { need(seen.contains(Move.CRAWL) && d.getX() > h.absolutePos(new BlockPos(9, 0, 0)).getX(), "not through: " + seen + " at " + h.relativePos(d.blockPosition()) + " path=" + d.getNavigation().getPath()); XenoConfig.ENABLE_CEILING_AMBUSH.set(true); });
    }

    @GameTest(template = "empty", setupTicks = 40, timeoutTicks = 400, batch = "t_leap")
    public static void leapsAcrossGap(GameTestHelper h) {
        arena(h); fill(h, 0, 8, 0, 6, 8, 8, Blocks.STONE); fill(h, 10, 8, 0, 16, 8, 8, Blocks.STONE);
        Mob v = prey(h, EntityType.VILLAGER, 14, 9, 4, 1000); XenoEntity d = xeno(h, Caste.BIODRONE, 2, 9, 4, true); var seen = watch(h, d, v);
        h.succeedWhen(() -> need(seen.contains(Move.LEAP) && d.getX() > h.absolutePos(new BlockPos(10, 0, 0)).getX() && d.getY() >= h.absolutePos(new BlockPos(0, 9, 0)).getY() - 0.1, "still at " + h.relativePos(d.blockPosition()) + " " + seen));
    }

    @GameTest(template = "empty", setupTicks = 40, timeoutTicks = 1500, batch = "t_swim")
    public static void swimsAndDragsUnder(GameTestHelper h) {
        arena(h); fill(h, 0, 2, 0, 12, 7, 8, Blocks.GLASS); fill(h, 1, 2, 1, 11, 6, 7, Blocks.WATER); fill(h, 1, 7, 1, 11, 7, 7, Blocks.AIR);
        Mob v = prey(h, EntityType.VILLAGER, 9, 6, 4, 1000); XenoEntity d = xeno(h, Caste.DRONE, 2, 6, 4, true); var seen = watch(h, d, v); boolean[] drag = {false}; double y0 = h.absolutePos(new BlockPos(0, 6, 0)).getY();
        h.onEachTick(() -> { if (d.attack() == Attack.DRAG_UNDER && v.getY() < y0 - 1.5) drag[0] = true; else if (d.attack() != Attack.DRAG_UNDER) { v.setDeltaMovement(0, 0, 0); v.setPos(v.getX(), y0 - 0.5, v.getZ()); } });
        h.succeedWhen(() -> { need(seen.contains(Move.SWIM) && drag[0], "swim=" + seen + " drag=" + drag[0] + " d=" + d.distanceTo(v)); fill(h, 0, 2, 0, 12, 7, 8, Blocks.AIR); });
    }

    @GameTest(template = "empty", setupTicks = 40, timeoutTicks = 900, batch = "t_fly")
    public static void wingedQueenDives(GameTestHelper h) {
        arena(h); Mob v = prey(h, EntityType.VILLAGER, 12, 2, 4, 1000); XenoEntity q = xeno(h, Caste.FLYING_QUEEN, 2, 2, 4, true); var seen = watch(h, q, v); boolean[] up = {false, false}; double y0 = v.getY();
        h.onEachTick(() -> { if (q.getY() > y0 + 5) up[0] = true; if (q.attack() == Attack.DIVE && v.getY() > y0 + 4) up[1] = true; });
        h.succeedWhen(() -> { need(seen.contains(Move.FLY) && up[0] && up[1], "seen=" + seen + " high=" + up[0] + " carried=" + up[1] + " attack=" + q.attack()); q.discard(); });
    }

    @GameTest(template = "empty", setupTicks = 40, timeoutTicks = 600, batch = "t_run")
    public static void runnerHitsAndRuns(GameTestHelper h) {
        arena(h); Mob v = prey(h, EntityType.VILLAGER, 9, 2, 4, 1000); XenoEntity r = xeno(h, Caste.RUNNER, 4, 2, 4, true); watch(h, r, v); anchor(h, r, v); double[] far = {0};
        h.onEachTick(() -> { if (r.tac.fleeing()) far[0] = Math.max(far[0], r.distanceTo(v)); });
        h.succeedWhen(() -> need(far[0] > 5 && v.getHealth() < 1000, "never broke off: " + far[0] + " hp=" + v.getHealth()));
    }

    @GameTest(template = "empty", setupTicks = 40, timeoutTicks = 500, batch = "t_pack")
    public static void packCirclesItsPrey(GameTestHelper h) {
        arena(h); Mob v = prey(h, EntityType.VILLAGER, 9, 2, 4, 1000); v.setYRot(90); v.setYHeadRot(90); Set<XenoEntity> circling = new java.util.HashSet<>(), pack = new java.util.HashSet<>(); double[] arc = {0}; var mark = v.position();
        h.onEachTick(() -> { if (pack.stream().noneMatch(w -> w.holding() != null) && v.distanceToSqr(mark) > 0.5) { v.setPos(mark); v.setDeltaMovement(0, 0, 0); } });
        for (int i = 0; i < 5; i++) { XenoEntity w = xeno(h, Caste.WARRIOR, 2, 2, i * 2, true); pack.add(w); h.onEachTick(() -> { w.setTarget(v); if (w.move() == Move.PROWL) { circling.add(w); arc[0] += Math.hypot(w.getX() - w.xo, w.getZ() - w.zo); } }); }
        h.succeedWhen(() -> need(circling.size() >= 3 && arc[0] > 12 && v.getHealth() < 1000, "circling=" + circling.size() + " travelled=" + arc[0] + " hp=" + v.getHealth()));
    }

    @GameTest(template = "empty", setupTicks = 40, timeoutTicks = 1200, batch = "t_guard")
    public static void crestGuardsTheFront(GameTestHelper h) {
        arena(h); Mob v = prey(h, EntityType.VILLAGER, 12, 2, 4, 1000); v.setYRot(90); v.setYHeadRot(90); XenoEntity p = xeno(h, Caste.PRAETORIAN, 2, 2, 4, true); var seen = watch(h, p, v); float[] took = new float[2]; var p0 = p.position(); var v0 = v.position();
        h.onEachTick(() -> {
            if (took[0] == 0 && p.move() != Move.GUARD && p.attack() == Attack.NONE && p.distanceTo(v) < 6) { p.setPos(p0); v.setPos(v0); }       // too close already: back to the start line
            if (p.move() != Move.GUARD || took[0] != 0) return;
            p.setYBodyRot(-90); p.setYRot(-90); float hp = p.getHealth(); p.hurt(h.getLevel().damageSources().mobAttack(v), 20); took[0] = hp - p.getHealth();                                     // facing +x, the blow comes from +x
            p.invulnerableTime = 0; p.setHealth(p.getMaxHealth()); v.setPos(p.getX() - 4, p.getY(), p.getZ()); hp = p.getHealth(); p.hurt(h.getLevel().damageSources().mobAttack(v), 20); took[1] = hp - p.getHealth();
        });
        h.succeedWhen(() -> need(took[0] > 0 && took[1] > took[0] * 3, "front=" + took[0] + " back=" + took[1] + " " + seen));
    }

    @GameTest(template = "empty", setupTicks = 40, timeoutTicks = 400, batch = "t_dodge")
    public static void learnsToDodgeArrows(GameTestHelper h) {
        arena(h); Mob v = prey(h, EntityType.VILLAGER, 16, 2, 4, 1000); XenoEntity d = xeno(h, Caste.DRONE, 4, 2, 4, false); d.tac.teach(1, 8); var seen = watch(h, d, v);
        h.onEachTick(() -> { if (h.getTick() % 40 != 5 || !d.onGround()) return; var c = d.getBoundingBox().getCenter(); Arrow a = new Arrow(h.getLevel(), c.x + 7, c.y, c.z); a.setOwner(v); a.shoot(-1, 0.02, 0, 1.4f, 0); h.getLevel().addFreshEntity(a); });
        h.succeedWhen(() -> need(seen.contains(Move.DODGE_L) || seen.contains(Move.DODGE_R), "took every arrow, hp=" + d.getHealth()));
    }

    @GameTest(template = "empty", setupTicks = 40, timeoutTicks = 200, batch = "t_fire")
    public static void shiesFromTheFlamethrower(GameTestHelper h) {
        arena(h); Mob z = prey(h, EntityType.HUSK, 10, 2, 4, 1000); z.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(XenomorphMod.FLAMER.get())); XenoEntity d = xeno(h, Caste.DRONE, 4, 2, 4, true); var seen = watch(h, d, z);
        h.onEachTick(() -> z.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, d.getEyePosition()));
        h.succeedWhen(() -> need(seen.contains(Move.PROWL), "walked into the flames: " + seen));
    }

    @GameTest(template = "empty", setupTicks = 40, timeoutTicks = 200, batch = "t_ambush")
    public static void springsFromTheResin(GameTestHelper h) {
        arena(h); h.setBlock(new BlockPos(2, 2, 4), XenomorphMod.RESIN.get()); h.setBlock(new BlockPos(2, 3, 4), XenomorphMod.RESIN.get());
        XenoEntity d = xeno(h, Caste.LURKER, 3, 2, 4, true); d.tac.hide(); Mob[] v = new Mob[1]; double x0 = d.getX();
        h.runAfterDelay(30, () -> { if (d.move() != Move.AMBUSH || Math.abs(d.getX() - x0) > 0.3) throw new AssertionError("did not keep still: " + d.move()); v[0] = prey(h, EntityType.VILLAGER, 7, 2, 4, 1000); });
        h.succeedWhen(() -> need(v[0] != null && v[0].getHealth() < 1000, "never sprang: " + d.move() + " " + d.attack()));
    }

    @GameTest(template = "empty", setupTicks = 40, timeoutTicks = 200, batch = "t_execute")
    public static void pinsAndExecutes(GameTestHelper h) {
        arena(h); Mob v = prey(h, EntityType.VILLAGER, 6, 2, 4, 1000), w = prey(h, EntityType.VILLAGER, 6, 2, 9, 1000); XenoEntity d = xeno(h, Caste.WARRIOR, 5, 2, 4, false), e = xeno(h, Caste.WARRIOR, 5, 2, 9, false);
        h.onEachTick(() -> { d.setTarget(v); e.setTarget(w); });
        h.runAfterDelay(5, () -> { d.startAttack(Attack.EXECUTE); e.startAttack(Attack.EXECUTE); });
        h.runAfterDelay(35, () -> { if (v.getPose() != Pose.SLEEPING || w.getPose() != Pose.SLEEPING) throw new AssertionError("victims not pinned: " + v.getPose()); e.hurt(h.getLevel().damageSources().generic(), 20); });   // a friend hurts the second captor
        h.runAfterDelay(40, () -> { if (w.getPose() == Pose.SLEEPING || w.getHealth() < 1000 - 2.6f * Caste.WARRIOR.dmg) throw new AssertionError("rescue failed: " + w.getLastDamageSource() + " " + w.getPose() + " hp=" + w.getHealth() + " captor " + e.attack() + " tick " + e.attackTick + " hp=" + e.getHealth()); });
        h.runAfterDelay(90, () -> { if (v.getHealth() > 1000 - 2.9f * Caste.WARRIOR.dmg || v.getPose() == Pose.SLEEPING) throw new AssertionError("no execution: hp=" + v.getHealth() + " " + v.getPose()); h.succeed(); });
    }

    @GameTest(template = "empty", setupTicks = 40, timeoutTicks = 100, batch = "t_shield")
    public static void tailRipsShield(GameTestHelper h) {
        arena(h); Mob z = prey(h, EntityType.HUSK, 7, 2, 4, 1000); z.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD)); XenoEntity d = xeno(h, Caste.WARRIOR, 5, 2, 4, false); watch(h, d, z);
        h.runAfterDelay(5, () -> d.startAttack(Attack.SHIELD_RIP));
        h.runAfterDelay(30, () -> { if (!z.getOffhandItem().isEmpty() || h.getLevel().getEntitiesOfClass(ItemEntity.class, z.getBoundingBox().inflate(6), i -> i.getItem().is(Items.SHIELD)).isEmpty()) throw new AssertionError("shield still up"); h.succeed(); });
    }

    @GameTest(template = "empty", setupTicks = 40, timeoutTicks = 500, batch = "t_abduct")
    public static void haulsPreyToTheHive(GameTestHelper h) {
        arena(h); var data = HiveData.get(h.getLevel()); var home = new HiveData.Entry(h.absolutePos(new BlockPos(20, 2, 4)), "classic"); data.hives.add(home);
        Mob v = prey(h, EntityType.VILLAGER, 3, 2, 4, 4); XenoEntity d = xeno(h, Caste.DRONE, 2, 2, 4, true); boolean[] on = {false};
        h.onEachTick(() -> { if (!on[0]) d.setTarget(v); if (d.attack() == Attack.ABDUCT) on[0] = true; });
        h.runAfterDelay(5, () -> d.startAttack(Attack.ABDUCT));
        h.succeedWhen(() -> { need(on[0] && v.isAlive() && v.hasEffect(XenomorphMod.EMBRYO.get()) && v.getX() > h.absolutePos(new BlockPos(9, 0, 0)).getX(), "victim at " + h.relativePos(v.blockPosition()) + " alive=" + v.isAlive() + " attack=" + d.attack()); data.hives.remove(home); });
    }

    @GameTest(template = "empty", setupTicks = 40, timeoutTicks = 1500, batch = "t_acid")
    public static void bleedsThroughAWall(GameTestHelper h) {
        arena(h); fill(h, 2, 2, 1, 8, 6, 7, Blocks.STONE); fill(h, 3, 2, 2, 7, 5, 6, Blocks.AIR); XenoConfig.ENABLE_CEILING_AMBUSH.set(false);
        Mob v = prey(h, EntityType.VILLAGER, 11, 2, 4, 1000); XenoEntity d = xeno(h, Caste.DRONE, 5, 2, 4, true); var seen = watch(h, d, v); anchor(h, d, v);
        h.succeedWhen(() -> { need(d.getX() > h.absolutePos(new BlockPos(9, 0, 0)).getX() || v.getHealth() < 1000, "still walled in at " + h.relativePos(d.blockPosition()) + " attack=" + d.attack() + " " + seen); XenoConfig.ENABLE_CEILING_AMBUSH.set(true); });
    }

    @GameTest(template = "empty", setupTicks = 40, timeoutTicks = 700, batch = "t_last")
    public static void crawlsOnWithoutLegs(GameTestHelper h) {
        arena(h); XenoConfig.LAST_STAND.set(1.0); Mob v = prey(h, EntityType.VILLAGER, 9, 2, 4, 1000); XenoEntity d = xeno(h, Caste.WARRIOR, 5, 2, 4, true); boolean[] low = {false};
        h.runAfterDelay(5, () -> { d.setHealth(3); d.hurt(h.getLevel().damageSources().mobAttack(v), 12); XenoConfig.LAST_STAND.set(0.2); if (!d.isAlive() || d.move() != Move.MAIMED) throw new AssertionError("simply died: " + d.move()); low[0] = d.getBbHeight() < 1.1f; });
        h.succeedWhen(() -> need(low[0] && !d.isAlive(), "low=" + low[0] + " hp=" + d.getHealth()));         // and bleeds out in the end
    }

    @GameTest(template = "empty", setupTicks = 40, timeoutTicks = 900, batch = "t_combo")
    public static void chainsBlows(GameTestHelper h) {
        arena(h); Mob v = prey(h, EntityType.VILLAGER, 6, 2, 4, 1000); XenoEntity d = xeno(h, Caste.RED_WARRIOR, 4, 2, 4, true); watch(h, d, v); anchor(h, d, v); Attack[] last = {Attack.NONE}; int[] n = {0};
        h.onEachTick(() -> { if (last[0] != Attack.NONE && d.attack() != Attack.NONE && d.attack() != last[0]) n[0]++; last[0] = d.attack(); });
        h.succeedWhen(() -> need(n[0] >= 2, "chains=" + n[0]));
    }

    @GameTest(template = "empty", setupTicks = 40, timeoutTicks = 300, batch = "t_ledge")
    public static void climbsBackOntoTheLedge(GameTestHelper h) {
        arena(h); fill(h, -16, 0, -4, -7, 6, 13, Blocks.AIR); Mob v = prey(h, EntityType.VILLAGER, 6, 2, 4, 1000); XenoEntity d = xeno(h, Caste.RED_WARRIOR, -10, 0, 4, true); watch(h, d, v); anchor(h, d, v);
        h.succeedWhen(() -> need(v.getHealth() < 1000, "stuck at " + d.position().subtract(v.position())));
    }

    @GameTest(template = "empty", setupTicks = 40, timeoutTicks = 200, batch = "t_kick")
    public static void kicksOffTheWall(GameTestHelper h) {
        arena(h); fill(h, 0, 2, 2, 12, 7, 2, Blocks.STONE); Mob v = prey(h, EntityType.VILLAGER, 10, 2, 5, 1000); XenoEntity d = xeno(h, Caste.STALKER, 4, 2, 4, false); watch(h, d, v); double[] top = {0}; double y0 = d.getY();
        h.runAfterDelay(5, () -> d.startAttack(Attack.WALL_KICK)); h.onEachTick(() -> top[0] = Math.max(top[0], d.getY() - y0));
        h.succeedWhen(() -> need(v.getHealth() < 1000 && top[0] > 1, "missed: rose " + top[0] + " d=" + d.distanceTo(v)));
    }

    /** No caste hangs in, or breaks on, any of the situational attacks. */
    @GameTest(template = "empty", setupTicks = 40, timeoutTicks = 700, batch = "t_all")
    public static void everyCasteEverySituation(GameTestHelper h) {
        arena(h); Mob v = prey(h, EntityType.VILLAGER, 4, 2, 4, 20); v.setInvulnerable(true); var home = v.position(); Attack[] all = {Attack.EXECUTE, Attack.DRAG_UNDER, Attack.SHIELD_RIP, Attack.ABDUCT, Attack.ACID_GASH, Attack.DIVE, Attack.WALL_KICK};
        for (Caste c : Caste.values()) {
            XenoEntity x = xeno(h, c, 3, 2, 4, false); x.setInvulnerable(true); x.setNoAi(true); int at = 5;
            for (Attack a : all) {
                h.runAfterDelay(at, () -> { v.setPos(home); x.setPos(v.getX() - 1.5, v.getY(), v.getZ()); x.setTarget(v); x.startAttack(a); });
                at += (a == Attack.ABDUCT ? 60 : a.duration) + 6;
                h.runAfterDelay(at - 2, () -> { if (x.attack() != Attack.NONE) throw new AssertionError(c + " stuck in " + x.attack() + " after " + a + " tick " + x.attackTick); });
            }
            h.runAfterDelay(at + 5, x::discard);
        }
        h.runAfterDelay(450, () -> { v.discard(); h.succeed(); });
    }
}
