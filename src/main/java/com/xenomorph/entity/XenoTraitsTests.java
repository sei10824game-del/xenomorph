package com.xenomorph.entity;

import com.xenomorph.XenoConfig;
import com.xenomorph.XenomorphMod;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;

import java.util.HashMap;
import java.util.List;

/** Every caste has a signature of its own, it is described in both languages, and it does what it says. */
@GameTestHolder(XenomorphMod.ID)
public class XenoTraitsTests {
    private static void need(boolean ok, String why) { if (!ok) throw new GameTestAssertException(why); }
    private static void fill(GameTestHelper h, int x0, int y0, int z0, int x1, int y1, int z1, Block b) { for (BlockPos q : BlockPos.betweenClosed(x0, y0, z0, x1, y1, z1)) h.setBlock(q.immutable(), b); }
    private static String wet(GameTestHelper h) { var m = new java.util.TreeMap<String, Integer>(); for (BlockPos q : BlockPos.betweenClosed(-6, 2, -4, 24, 12, 13)) { var b = h.getBlockState(q.immutable()); if (!b.isAir()) m.merge(b.getBlock().getDescriptionId(), 1, Integer::sum); } return m.toString(); }
    private static void clear(GameTestHelper h) { var old = new java.util.ArrayList<Entity>(); h.getLevel().getAllEntities().forEach(old::add); for (var e : old) if (e instanceof Mob || e instanceof Projectile || e instanceof XenoEggEntity || e instanceof ItemEntity) e.discard(); }
    private static void arena(GameTestHelper h) { com.xenomorph.XenoGameTests.ground(h); clear(h); fill(h, -7, 13, -5, 25, 13, 14, Blocks.STONE); fill(h, -6, 2, -4, 24, 12, 13, Blocks.AIR); fill(h, -6, -2, -4, 24, 1, 13, Blocks.DIRT); XenoConfig.LAST_STAND.set(0.0); XenoConfig.ENABLE_CEILING_AMBUSH.set(false); }
    private static XenoEntity xeno(GameTestHelper h, Caste c, double x, double z) { return xeno(h, c, x, z, false); }
    private static XenoEntity xeno(GameTestHelper h, Caste c, double x, double z, boolean will) {
        var t = XenomorphMod.XENOS.get(c).get(); XenoEntity e = (XenoEntity) (will ? h.spawn(t, new BlockPos((int) x, 2, (int) z)) : h.spawnWithNoFreeWill(t, new BlockPos((int) x, 2, (int) z))); e.setPersistenceRequired(); face(e, 1, 0); return e;
    }
    private static Mob foe(GameTestHelper h, EntityType<? extends Mob> t, int x, int z, float hp) { Mob m = h.spawnWithNoFreeWill(t, new BlockPos(x, 2, z)); m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(Math.max(20, hp)); m.setHealth(hp); m.setPersistenceRequired(); return m; }
    private static void face(LivingEntity e, double dx, double dz) { float y = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90; e.setYRot(y); e.yRotO = y; e.setYBodyRot(y); e.setYHeadRot(y); e.setXRot(0); }
    private static DamageSource claw(LivingEntity by) { return by.damageSources().mobAttack(by); }
    private static DamageSource arrow(LivingEntity by) { Arrow a = new Arrow(by.level(), by); return by.damageSources().arrow(a, by); }
    /** Health lost to one blow, past any hit cooldown. */
    private static float lost(XenoEntity x, DamageSource s, float amount) { x.invulnerableTime = 0; float a = x.getHealth(); x.hurt(s, amount); return a - x.getHealth(); }
    private static long count(GameTestHelper h, Caste c) { return all(h).stream().filter(e -> e.caste == c && e.isAlive()).count(); }
    private static List<XenoEntity> all(GameTestHelper h) { return h.getLevel().getEntitiesOfClass(XenoEntity.class, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(60)); }

    @GameTest(template = "empty", setupTicks = 40, batch = "s_table")
    public static void everyCasteIsUnique(GameTestHelper h) throws Exception {
        var seen = new HashMap<Object, Caste>();
        for (Caste c : Caste.values()) { var s = Traits.of(c); need(!s.isEmpty(), c + " has no signature"); Caste o = seen.put(java.util.Set.copyOf(s), c); need(o == null, c + " shares its signature with " + o); }
        for (String l : new String[]{"ja_jp", "en_us"}) try (var in = XenoTraitsTests.class.getResourceAsStream("/assets/xenomorph/lang/" + l + ".json")) {
            var j = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject(); var texts = new HashMap<String, Caste>();
            for (Caste c : Caste.values()) { var t = j.get("trait.xenomorph." + c.id); need(t != null && t.getAsString().length() > 12, l + ": no text for " + c); need(texts.put(t.getAsString(), c) == null, l + ": copied text for " + c); }
        }
        h.succeed();
    }

    /** The whole life of each caste, one after the other: idle, hunt, strike, bleed, kill, die, save and load. Nothing may throw. */
    @GameTest(template = "empty", setupTicks = 40, timeoutTicks = 1500, batch = "s_life")
    public static void everyCasteLives(GameTestHelper h) {
        arena(h); int step = 10; Caste[] cs = Caste.values(); XenoEntity[] x = new XenoEntity[1]; Mob[] p = new Mob[2]; int[] i = {0};
        h.onEachTick(() -> {
            int t = i[0]++ % step, n = (i[0] - 1) / step; if (n >= cs.length) return;
            if (t == 0) { clear(h); x[0] = xeno(h, cs[n], 4, 4); p[0] = foe(h, EntityType.ZOMBIE, 7, 4, 500); p[1] = foe(h, EntityType.VILLAGER, 5, 6, 1); x[0].setTarget(p[0]); }
            if (t >= 1 && t < 7) for (int k = 0; k < 40; k++) x[0].tr.tick();
            if (t == 3) for (Attack a : new Attack[]{Attack.CLAW_L, Attack.TAIL_STAB, Attack.POUNCE, Attack.CHARGE, Attack.BITE}) { if (!x[0].isAlive()) break; x[0].startAttack(a); p[0].invulnerableTime = 0; x[0].strike(p[0], 1, 90, 0.2); }
            if (t == 5 && x[0].isAlive()) { x[0].startAttack(Attack.NONE); for (DamageSource s : new DamageSource[]{claw(p[0]), arrow(p[0]), x[0].damageSources().onFire(), x[0].damageSources().freeze(), claw(p[0])}) lost(x[0], s, 1.5f); }
            if (t == 6 && x[0].isAlive()) { p[1].invulnerableTime = 0; p[1].hurt(claw(x[0]), 50); }
            if (t == 7) { var tag = new net.minecraft.nbt.CompoundTag(); x[0].addAdditionalSaveData(tag); XenoEntity y = XenomorphMod.XENOS.get(cs[n]).get().create(h.getLevel()); y.readAdditionalSaveData(tag); need(y.sig() == x[0].sig() && y.tr.trophies == x[0].tr.trophies, cs[n] + " forgets its state"); }
            if (t == 8 && x[0].isAlive()) for (int k = 0; k < 40 && x[0].isAlive(); k++) lost(x[0], k % 2 == 0 ? x[0].damageSources().explosion(null, p[0]) : claw(p[0]), 5000);
            if (t == 9) need(!x[0].isAlive() || x[0].isRemoved(), cs[n] + " cannot be killed, hp " + x[0].getHealth());
        });
        h.succeedWhen(() -> need(i[0] >= cs.length * step, "at " + i[0] / step));
    }

    @GameTest(template = "empty", setupTicks = 40, batch = "s_strike")
    public static void strikes(GameTestHelper h) {
        arena(h); Mob v = foe(h, EntityType.VILLAGER, 8, 4, 100);
        XenoEntity d = xeno(h, Caste.DRONE, 6, 4); face(v, 1, 0); need(d.tr.edge(v) > 1.6f, "no backstab from behind"); face(v, -1, 0); need(d.tr.edge(v) == 1, "backstab from the front");
        XenoEntity r = xeno(h, Caste.REAPER, 6, 5); need(r.tr.edge(v) == 1, "harvest at full health"); v.setHealth(30); need(r.tr.edge(v) > 1.5f, "no harvest"); v.setHealth(100);
        XenoEntity e = xeno(h, Caste.RAVAGER, 6, 6); float full = e.tr.edge(v); e.setHealth(30); need(e.tr.edge(v) > full + 0.3f, "wounds do not enrage it");
        XenoEntity w = xeno(h, Caste.WHITE_HYBRID, 6, 3); w.tr.hit(v, 5); need(d.tr.edge(v) == 1.25f && v.hasEffect(MobEffects.GLOWING), "prey is not marked for the hive");
        XenoEntity k = xeno(h, Caste.VAMPIRIC_QUEEN, 6, 2); k.tr.hit(v, 5); need(v.hasEffect(XenomorphMod.BLEEDING.get()), "no bleeding"); float hp = v.getHealth();
        XenoEntity b = xeno(h, Caste.SMASHER, 6, 7); b.tr.blocked(v, 20); need(v.getHealth() < hp, "shield still holds");
        XenoEntity c = xeno(h, Caste.DEACON, 6, 8); Mob z = foe(h, EntityType.ZOMBIE, 8, 8, 100); z.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD)); for (int i = 0; i < 200 && !z.getMainHandItem().isEmpty(); i++) c.tr.hit(z, 1); need(z.getMainHandItem().isEmpty(), "never disarms");
        h.succeed();
    }

    @GameTest(template = "empty", setupTicks = 40, batch = "s_defend")
    public static void defends(GameTestHelper h) {
        arena(h); Mob f = foe(h, EntityType.ZOMBIE, 9, 4, 1000), back = foe(h, EntityType.ZOMBIE, 1, 4, 1000);
        XenoEntity c = xeno(h, Caste.CRUSHER, 5, 4); need(lost(c, arrow(f), 10) == 0, "bullet went through the crest"); need(lost(c, arrow(back), 10) > 0, "its back is bulletproof too");
        XenoEntity r = xeno(h, Caste.RHINO_XENO, 5, 5); need(lost(r, arrow(back), 30) == 0 && lost(r, r.damageSources().onFire(), 5) == 0, "rhino hurt by fire or bullets"); need(lost(r, r.damageSources().freeze(), 4) > 10, "rhino does not mind the cold");
        XenoEntity a = xeno(h, Caste.ARMORED, 5, 6); a.tr.tick(); for (int i = 0; i < 5; i++) need(lost(a, claw(f), 10) == 0, "plate " + i + " failed"); need(a.sig() == 0 && lost(a, claw(f), 10) > 0, "more than five plates");
        XenoEntity b = xeno(h, Caste.XENOBORG, 5, 7); b.tr.tick(); need(lost(b, claw(f), 40) == 0 && lost(b, claw(f), 40) > 0, "energy shield " + b.sig());
        XenoEntity k = xeno(h, Caste.K_WARRIOR, 5, 8); need(lost(k, claw(f), 90) <= k.getMaxHealth() * 0.1f + 0.01f, "hard shell broken");
        XenoEntity m = xeno(h, Caste.MATRIARCH, 12, 4); float first = lost(m, claw(f), 20); for (int i = 0; i < 6; i++) lost(m, claw(f), 5); need(lost(m, claw(f), 20) < first * 0.7f, "does not adapt");
        XenoEntity g = xeno(h, Caste.CROCODILE_XENO, 5, 9); need(lost(g, claw(f), 2.5f) == 0 && lost(g, claw(f), 12) > 0, "thick hide");
        XenoEntity q = xeno(h, Caste.QUEEN, 14, 9), alone = xeno(h, Caste.CLONE_QUEEN, 20, 9), p = xeno(h, Caste.PRAETORIAN, 12, 9); float hp = p.getHealth(), qd = lost(q, claw(f), 20), ad = lost(alone, claw(f), 20); need(qd < ad * 0.8f && p.getHealth() < hp, "praetorian lets its queen bleed: " + qd + " vs " + ad);
        XenoEntity u = xeno(h, Caste.BRUTE, 18, 4); u.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 3)); need(!u.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "brute slowed");
        h.succeed();
    }

    @GameTest(template = "empty", setupTicks = 40, batch = "s_death")
    public static void deaths(GameTestHelper h) {
        arena(h); Mob f = foe(h, EntityType.IRON_GOLEM, 20, 12, 1000), axe = foe(h, EntityType.ZOMBIE, 20, 10, 1000); axe.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
        XenoEntity s = xeno(h, Caste.SYMBIOTIC, 4, 4); lost(s, claw(f), 9999); need(s.isAlive() && s.sig() == 1, "the parasite does not get up"); lost(s, claw(f), 9999); need(!s.isAlive(), "rises forever");
        XenoEntity n = xeno(h, Caste.NECROMORPH_XENO, 4, 6); lost(n, claw(f), 9999); need(n.isAlive(), "necromorph stays down"); lost(n, claw(axe), 9999); need(!n.isAlive(), "the axe does not finish it");
        XenoEntity k = xeno(h, Caste.HULK_XENO, 4, 8); k.setSecondsOnFire(5); lost(k, claw(f), 9999); need(!k.isAlive(), "burning hulk rises");
        XenoEntity t = xeno(h, Caste.TERMINATOR_XENO, 4, 10); lost(t, claw(f), 9999); need(t.isAlive() && t.sig() == 1, "no endoskeleton");
        long l = count(h, Caste.LARVA); lost(xeno(h, Caste.MULTIBURSTER, 8, 4), claw(f), 9999); need(count(h, Caste.LARVA) == l + 3, "does not split");
        lost(xeno(h, Caste.CLONE_QUEEN, 8, 8), claw(f), 9999); need(count(h, Caste.NEWBORN) == 1, "no Newborn");
        lost(xeno(h, Caste.CARRIER, 12, 4), claw(f), 9999); need(h.getLevel().getEntitiesOfClass(FacehuggerEntity.class, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(60)).size() >= 3, "carrier was empty");
        XenoEntity w = xeno(h, Caste.RED_WARRIOR, 14, 8), v = xeno(h, Caste.RED_DRONE, 14, 6); lost(v, claw(f), 9999); need(w.tr.rage() == 1, "nobody mourns the red drone");
        XenoEntity b1 = xeno(h, Caste.BURSTER, 18, 4), b2 = xeno(h, Caste.BURSTER, 20, 4); lost(b1, claw(f), 9999); need(!b2.isAlive(), "no chain reaction: " + b1.isAlive() + " " + b2.getHealth() + "/" + b2.getMaxHealth() + " " + b1.position() + " " + b2.position() + " last " + b2.getLastDamageSource() + " move " + b2.move() + " inv " + b2.invulnerableTime + " " + b1.getHealth());
        h.succeed();
    }

    @GameTest(template = "empty", setupTicks = 40, batch = "s_hive")
    public static void hiveLife(GameTestHelper h) {
        arena(h); Mob f = foe(h, EntityType.ZOMBIE, 20, 12, 1000);
        XenoEntity p = xeno(h, Caste.PREDALIEN, 4, 4); float hp = p.getMaxHealth(); foe(h, EntityType.VILLAGER, 5, 4, 1).hurt(claw(p), 50); need(p.tr.trophies == 1 && p.getMaxHealth() > hp, "no trophy");
        XenoEntity q = xeno(h, Caste.K_QUEEN, 8, 4); lost(xeno(h, Caste.DRONE, 10, 4), claw(q), 9999); need(count(h, Caste.K_DRONE) == 1, "drone not assimilated");
        XenoEntity b = xeno(h, Caste.BIODRONE, 4, 8); foe(h, EntityType.VILLAGER, 5, 8, 1).hurt(claw(b), 50); need(!h.getLevel().getEntitiesOfClass(XenoEggEntity.class, b.getBoundingBox().inflate(5)).isEmpty(), "victim did not become an egg");
        XenoEntity k = xeno(h, Caste.KING, 14, 8); Mob far = foe(h, EntityType.VILLAGER, 2, 11, 20), close = foe(h, EntityType.VILLAGER, 16, 8, 20); need(!k.canAttack(far) && k.canAttack(close), "king: far " + k.canAttack(far) + " close " + k.canAttack(close)); k.setLastHurtByMob(far); need(k.canAttack(far), "king takes a beating from a human");
        XenoEntity l = xeno(h, Caste.LARVA, 8, 10); l.tr.trophies = 1; l.tr.tick(); need(l.isRemoved() && count(h, Caste.DRONE) == 1, "larva does not moult");
        XenoEntity w = xeno(h, Caste.WORKER, 12, 11), hurt = xeno(h, Caste.WARRIOR, 13, 11); hurt.setHealth(20); for (int i = 0; i < 90; i++) { w.tickCount++; w.tr.tick(); } need(hurt.getHealth() > 20, "worker does not mend");
        XenoEntity u = xeno(h, Caste.ULTRAMORPH, 18, 4); float w0 = u.getBbWidth(); u.setTarget(f); for (int i = 0; i < 700; i++) { u.tickCount++; u.tr.tick(); } need(u.sig() >= 3 && u.getBbWidth() > w0 * 1.1f, "ultramorph does not grow: " + u.sig());
        h.succeed();
    }

    @GameTest(template = "empty", setupTicks = 40, timeoutTicks = 400, batch = "s_burrow")
    public static void burrowsUnderPrey(GameTestHelper h) {
        arena(h); Mob v = foe(h, EntityType.VILLAGER, 18, 4, 1000); XenoEntity x = xeno(h, Caste.GIANT_BURSTER, 1, 4, true); boolean[] dug = {false}; x.setTarget(v); h.onEachTick(() -> { x.setTarget(v); dug[0] |= x.tr.burrowing(); });
        h.succeedWhen(() -> need(dug[0] && !x.tr.burrowing() && x.distanceTo(v) < 6 && v.getHealth() < 1000, "dug " + dug[0] + " at " + x.distanceTo(v)));
    }
    @GameTest(template = "empty", setupTicks = 40, timeoutTicks = 400, batch = "s_wall")
    public static void smashesThroughWall(GameTestHelper h) {
        arena(h); fill(h, 7, 2, -4, 7, 9, 13, Blocks.OAK_PLANKS); fill(h, -2, 2, -4, -2, 9, 13, Blocks.OBSIDIAN); fill(h, -2, 2, -4, 20, 9, -4, Blocks.OBSIDIAN); fill(h, -2, 2, 13, 20, 9, 13, Blocks.OBSIDIAN); fill(h, 20, 2, -4, 20, 9, 13, Blocks.OBSIDIAN); fill(h, -2, 10, -4, 20, 10, 13, Blocks.OBSIDIAN);
        Mob v = foe(h, EntityType.VILLAGER, 14, 4, 1000); XenoEntity x = xeno(h, Caste.BRUTE, 2, 4, true); h.onEachTick(() -> x.setTarget(v));
        h.succeedWhen(() -> need(x.getX() > h.absolutePos(new BlockPos(8, 0, 0)).getX(), "stuck at " + h.relativePos(x.blockPosition())));
    }
    @GameTest(template = "empty", setupTicks = 40, timeoutTicks = 500, batch = "s_bat")
    public static void batTakesOff(GameTestHelper h) {
        arena(h); fill(h, -6, 13, -4, 24, 30, 13, Blocks.AIR); Mob v = foe(h, EntityType.VILLAGER, 12, 4, 1000); XenoEntity x = xeno(h, Caste.BAT, 2, 4, true); boolean[] up = {false}; h.onEachTick(() -> { x.setTarget(v); up[0] |= x.move() == XenoTactics.Move.FLY && x.getY() > v.getY() + 3; });
        h.succeedWhen(() -> need(up[0] && v.getHealth() < 1000, "flew " + up[0]));
    }
    @GameTest(template = "empty", setupTicks = 40, timeoutTicks = 200, batch = "s_homing")
    public static void spikesHomeIn(GameTestHelper h) {
        arena(h); Mob v = foe(h, EntityType.VILLAGER, 16, 4, 1000); XenoEntity x = xeno(h, Caste.SPIKER, 2, 4); x.setTarget(v); AcidSpit s = new AcidSpit(h.getLevel(), x, 5); s.setPos(x.getX() + 1, x.getY() + 1.6, x.getZ()); s.shoot(1, 0.15, 0.6, 1.2f, 0); h.getLevel().addFreshEntity(s);       // thirty degrees off
        h.succeedWhen(() -> need(v.getHealth() < 1000, "missed"));
    }
    @GameTest(template = "empty", setupTicks = 40, timeoutTicks = 300, batch = "s_tool")
    public static void infectoidArmsItself(GameTestHelper h) {
        arena(h); h.getLevel().getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING).set(true, h.getLevel().getServer()); XenoEntity x = xeno(h, Caste.INFECTOID, 4, 4, true); Mob v = foe(h, EntityType.VILLAGER, 20, 11, 1000); float bare = x.tr.edge(v); Vec3 at = h.absoluteVec(new Vec3(9, 2, 4)); h.getLevel().addFreshEntity(new ItemEntity(h.getLevel(), at.x, at.y, at.z, new ItemStack(Items.IRON_SWORD)));
        h.succeedWhen(() -> need(x.getMainHandItem().is(Items.IRON_SWORD) && x.tr.edge(v) > bare * 1.5f, "empty-handed"));
    }
    @GameTest(template = "empty", setupTicks = 40, timeoutTicks = 100, batch = "s_litter")
    public static void bellyburstersComeInThrees(GameTestHelper h) { arena(h); xeno(h, Caste.BELLYBURSTER, 4, 4); h.runAfterDelay(30, () -> { need(count(h, Caste.BELLYBURSTER) == 3, "litter of " + count(h, Caste.BELLYBURSTER)); h.succeed(); }); }
    @GameTest(template = "empty", setupTicks = 40, timeoutTicks = 300, batch = "s_blind")
    public static void boilerLosesStillPrey(GameTestHelper h) {
        arena(h); Mob v = foe(h, EntityType.VILLAGER, 16, 4, 1000); XenoEntity x = xeno(h, Caste.BOILER, 2, 4); x.setTarget(v);
        h.succeedWhen(() -> need(x.getTarget() == null && !x.canAttack(v), "still sees it"));
    }

    private static List<FacehuggerEntity> huggers(GameTestHelper h) { return h.getLevel().getEntitiesOfClass(FacehuggerEntity.class, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(60)); }
    @GameTest(template = "empty", setupTicks = 40, batch = "s_kseries")
    public static void kSeriesCastes(GameTestHelper h) {
        arena(h); Mob v = foe(h, EntityType.VILLAGER, 8, 4, 100), big = foe(h, EntityType.IRON_GOLEM, 8, 9, 1000), f = foe(h, EntityType.IRON_GOLEM, 20, 12, 1000);
        XenoEntity r = xeno(h, Caste.K_RUNNER, 6, 2), d = xeno(h, Caste.DRONE, 8, 2); face(v, -1, 0); need(r.tr.edge(v) == 1 && r.tr.edge(d) > 1.5f && r.tr.edge(xeno(h, Caste.K_DRONE, 4, 2)) == 1, "K-Runner does not hate the other strains");
        XenoEntity a = xeno(h, Caste.K_RAVAGER, 6, 5); a.startAttack(Attack.CLAW_L); v.setHealth(60); a.tr.hit(v, 1); need(v.isAlive(), "beheads the healthy"); v.setHealth(25); a.tr.hit(v, 1); need(!v.isAlive(), "does not behead"); big.setHealth(100); a.tr.hit(big, 1); need(big.isAlive(), "beheads bosses");
        lost(a, claw(f), 9999); need(a.isAlive(), "no regenesis"); lost(a, claw(f), 9999); need(!a.isAlive(), "rises forever");
        XenoEntity c = xeno(h, Caste.K_CARRIER, 14, 4); c.tr.tick(); need(c.sig() == 6 && c.ready(Attack.FACE_TOSS), "spines empty: " + c.sig()); c.setSig(0); need(!c.ready(Attack.FACE_TOSS), "tosses what it does not have"); c.setSig(3); lost(c, claw(f), 9999);
        need(huggers(h).size() == 3 && huggers(h).stream().allMatch(e -> e.variant() == 6 && XenoEntity.faction(e) == 11), "huggers freed: " + huggers(h).size());
        need(com.xenomorph.Hive.strain("k_queen") == 2 && com.xenomorph.Hive.strain("red_queen_mother") == 1 && com.xenomorph.Hive.strain("queen") == 0, "egg strains");
        h.succeed();
    }
    @GameTest(template = "empty", setupTicks = 40, timeoutTicks = 200, batch = "s_kboard")
    public static void huggersBoardTheCarrier(GameTestHelper h) {
        arena(h); XenoEntity c = xeno(h, Caste.K_CARRIER, 4, 4, true); FacehuggerEntity f = h.spawn(XenomorphMod.FACEHUGGER.get(), new BlockPos(8, 2, 4)); f.setVariant(6); boolean[] set = {false};
        h.onEachTick(() -> { if (!set[0] && c.sig() == 6) { c.setSig(2); set[0] = true; } });
        h.succeedWhen(() -> need(set[0] && f.isRemoved() && c.sig() >= 3, "aboard " + c.sig()));
    }
    @GameTest(template = "empty", setupTicks = 40, timeoutTicks = 200, batch = "s_kbrood")
    public static void kEmbryoBreedsTrue(GameTestHelper h) {
        arena(h); h.spawnWithNoFreeWill(EntityType.COW, new BlockPos(4, 2, 4)).addEffect(new net.minecraft.world.effect.MobEffectInstance(XenomorphMod.EMBRYO.get(), 4, 1));
        XenoEggEntity egg = h.spawn(XenomorphMod.EGG.get(), new BlockPos(12, 2, 8)); egg.setStrain(2); egg.hurt(egg.damageSources().generic(), 1); need(huggers(h).size() == 1 && huggers(h).get(0).variant() == 6, "wrong hatchling");
        h.succeedWhen(() -> need(h.getLevel().getEntitiesOfClass(ChestbursterEntity.class, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(60)).stream().anyMatch(b -> b.form == Caste.K_RUNNER), "no K-Runner born"));
    }

    @GameTest(template = "empty", setupTicks = 40, batch = "s_pathogen")
    public static void pathogenByHost(GameTestHelper h) {
        arena(h); Object[][] hosts = {{EntityType.VILLAGER, Caste.PATHOGEN_HUSK}, {EntityType.PILLAGER, Caste.PATHOGEN_HUSK}, {EntityType.COW, Caste.PATHOGEN_STALKER}, {EntityType.CHICKEN, Caste.PATHOGEN_POPPER}, {EntityType.SPIDER, Caste.PATHOGEN_RUNNER},
                {XenomorphMod.XENOS.get(Caste.WARRIOR).get(), Caste.PATHOGEN_DRONE}, {XenomorphMod.XENOS.get(Caste.RUNNER).get(), Caste.PATHOGEN_RUNNER}, {XenomorphMod.XENOS.get(Caste.PRAETORIAN).get(), Caste.PATHOGEN_BRUTE}};
        for (Object[] o : hosts) { var e = (LivingEntity) ((EntityType<?>) o[0]).create(h.getLevel()); need(Traits.goo(e) == o[1], o[0] + " turns into " + Traits.goo(e)); }
        XenoEntity d = xeno(h, Caste.PATHOGEN_DRONE, 4, 4), r = xeno(h, Caste.PATHOGEN_RUNNER, 12, 8), w = xeno(h, Caste.WARRIOR, 6, 4); need(XenoEntity.faction(d) == 2 && d.friendly(r) && !d.friendly(w) && d.tr.edge(w) > 1.5f, "drone does not hunt other strains");
        w.setHealth(1); w.invulnerableTime = 0; w.hurt(claw(d), 500); need(!w.isAlive() && count(h, Caste.PATHOGEN_DRONE) == 2, "the warrior stays dead: " + count(h, Caste.PATHOGEN_DRONE));
        r.setHealth(1); r.invulnerableTime = 0; r.hurt(claw(d), 500); need(count(h, Caste.PATHOGEN_RUNNER) == 0, "turns its own kind");
        XenoEntity a = xeno(h, Caste.PATHOGEN_HUSK, 16, 8); Mob v = foe(h, EntityType.IRON_GOLEM, 18, 8, 500); float one = a.tr.edge(v); xeno(h, Caste.PATHOGEN_HUSK, 16, 10); xeno(h, Caste.PATHOGEN_HUSK, 14, 10); need(a.tr.edge(v) > one + 0.1f, "no strength in numbers");
        for (Caste c : Caste.values()) if (c.attacks.contains(Attack.SUMMON)) { XenoEntity q = XenomorphMod.XENOS.get(c).get().create(h.getLevel()); for (Caste b : q.brood()) need(q.friendly(XenomorphMod.XENOS.get(b).get().create(h.getLevel())), c + " calls its enemy " + b); }
        h.succeed();
    }
    @GameTest(template = "empty", setupTicks = 40, timeoutTicks = 900, batch = "s_stalker")
    public static void stalkerCloaksAndSlipsAway(GameTestHelper h) {
        arena(h); XenoEntity x = xeno(h, Caste.PATHOGEN_STALKER, 4, 4, true); Mob v = foe(h, EntityType.IRON_GOLEM, 7, 4, 1000); int[] step = {0};
        h.onEachTick(() -> {
            if (step[0] == 0 && x.tickCount > 60 && x.isInvisible()) { step[0] = 1; need(x.tr.edge(v) > 1.5f && !x.hasEffect(net.minecraft.world.effect.MobEffects.INVISIBILITY), "no strike out of hiding"); x.setHealth(16); lost(x, claw(v), 4); need(x.hasEffect(net.minecraft.world.effect.MobEffects.INVISIBILITY) && x.tac.fleeing(), "stands and dies: " + x.hasEffect(net.minecraft.world.effect.MobEffects.INVISIBILITY) + " flees " + x.tac.fleeing() + " hp " + x.getHealth() + " " + x.move() + " " + wet(h)); }
        });
        h.succeedWhen(() -> need(step[0] == 1 && x.isAlive() && x.getHealth() > x.getMaxHealth() * 0.5f, "never cloaked or healed: " + step[0] + " hp " + x.getHealth()));
    }
    @GameTest(template = "empty", setupTicks = 40, timeoutTicks = 260, batch = "s_popper")
    public static void poppersSwarmAndBurst(GameTestHelper h) {
        arena(h); XenoEntity x = xeno(h, Caste.PATHOGEN_POPPER, 4, 4, true); Mob v = foe(h, EntityType.VILLAGER, 6, 4, 200); boolean[] lit = {false};
        h.onEachTick(() -> { if (!lit[0] && count(h, Caste.PATHOGEN_POPPER) == 3) { lit[0] = true; x.setTarget(v); lost(x, claw(v), 5.5f); } });
        h.succeedWhen(() -> need(lit[0] && !x.isAlive() && v.getHealth() < v.getMaxHealth() - 3 && count(h, Caste.PATHOGEN_POPPER) == 0, "poppers left " + count(h, Caste.PATHOGEN_POPPER) + " victim " + v.getHealth() + " lit " + lit[0] + " alive " + x.isAlive() + " hp " + x.getHealth() + " d " + x.distanceTo(v) + " " + x.attack() + " " + wet(h)));
    }
}
