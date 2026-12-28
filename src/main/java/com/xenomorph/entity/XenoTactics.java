package com.xenomorph.entity;

import com.xenomorph.HiveData;
import com.xenomorph.XenoConfig;
import com.xenomorph.XenomorphMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * How a xeno moves and thinks between its blows: crawling through gaps, swimming, flying, leaping, dodging, circling with the pack,
 * guarding, lying in ambush, learning from wounds. Runs on the server; only the current {@link Move} is synced, for the model.
 */
public final class XenoTactics {
    public enum Move { NONE, CRAWL, MAIMED, SWIM, FLY, AMBUSH, GUARD, PROWL, DODGE_L, DODGE_R, LEAP }
    static final int MELEE = 0, RANGED = 1, FIRE = 2, SHIELD = 3;

    private final XenoEntity x;
    private final RandomSource rnd;
    int[] hits = new int[4];                         // wounds suffered per kind; two of a kind make one lesson
    float strafe, forward;                           // PROWL input, read by XenoEntity.travel
    boolean hit;                                     // the running attack has connected
    BlockPos breach;                                 // wall the acid is meant for
    private int t, side, sideT, prowlT, prowlWait, engage, rest, allies, engaged, scanT, combo, struggle, sealed, stall, lastShot = -1;
    private int dodgeCool, guardCool, flyCool, ambushCool = 200, vaultCool, burnCool, fleeT, flankT, dread;
    private float edge = 1, hurtHolding, orbit;
    private boolean lastShift, rolled, stoodLast, lowRoof;
    private Vec3 fleeTo = Vec3.ZERO, lastPos = Vec3.ZERO;
    private Player killer;

    XenoTactics(XenoEntity x) { this.x = x; rnd = x.getRandom(); side = (x.getId() & 1) == 0 ? 1 : -1; }

    private static Vec3 flat(Vec3 v) { v = v.multiply(1, 0, 1); double l = v.length(); return l < 1e-4 ? Vec3.ZERO : v.scale(1 / l); }
    private static Vec3 to(LivingEntity a, LivingEntity b) { return flat(b.position().subtract(a.position())); }
    /** The prey is looking roughly at us. */
    private boolean seenBy(LivingEntity p) { return flat(p.getLookAngle()).dot(to(p, x)) > 0.35; }
    int lesson(int kind) { return Math.min(4, hits[kind] / 2); }
    boolean engaged() { return engage > 0; }
    public boolean fleeing() { return fleeT > 0; }
    public void teach(int kind, int wounds) { hits[kind] = wounds; }

    public void set(Move m) { if (x.move() == m) return; x.setMove(m); t = 0; }
    private boolean fits(Vec3 at, float w, float h) { return x.level().noCollision(x, new AABB(at.x - w / 2, at.y + 0.02, at.z - w / 2, at.x + w / 2, at.y + h, at.z + w / 2)); }
    /** Room for the standing biped / the all-fours body at the current spot. */
    boolean room(boolean biped) { float s = x.caste.scale; return fits(x.position(), 0.8f * s, 2.1f * s * (biped ? 1 : 0.55f)); }
    private boolean solid(BlockPos p) { return !x.level().getBlockState(p).getCollisionShape(x.level(), p).isEmpty(); }
    private boolean floor(Vec3 at, int drop) { BlockPos p = BlockPos.containing(at); for (int i = 1; i <= drop; i++) if (solid(p.below(i))) return true; return false; }

    // ------------------------------------------------------------------ per tick
    void tick() {
        t++; if (dodgeCool > 0) dodgeCool--; if (guardCool > 0) guardCool--; if (flyCool > 0) flyCool--; if (ambushCool > 0) ambushCool--; if (vaultCool > 0) vaultCool--; if (burnCool > 0) burnCool--;
        if (fleeT > 0 && --fleeT == 0 && x.caste.style() == Caste.Style.SKIRMISHER) flankT = 50; else if (flankT > 0) flankT--;
        if (engage > 0 && --engage == 0) rest = 20 + rnd.nextInt(30); else if (rest > 0) rest--;
        if (dread > 0 && x.tickCount % 3 == 0) dread--;
        LivingEntity p = x.getTarget(); if (p != null && !p.isAlive()) p = null;
        boolean idle = x.attack() == Attack.NONE;
        if (x.move() == Move.MAIMED) { bleed(); return; }
        if (x.isHanging()) { set(Move.NONE); return; }
        swim(p); if (x.caste.flyer()) fly(p); crawl(p);
        switch (x.move()) {
            case DODGE_L, DODGE_R -> { if (t > 10 || t > 3 && x.onGround()) set(Move.NONE); }
            case LEAP -> { if (t > 3 && x.onGround() || t > 45 || x.isInWater()) set(Move.NONE); }
            case AMBUSH -> { lurk(p); return; }
            case GUARD -> { if (p == null || t > 130 || !idle) { set(Move.NONE); guardCool = 90; } }
            case PROWL -> { prowlWait++; if (--prowlT < 0 || !idle) set(Move.NONE); }
            default -> { }
        }
        if (p == null) { prowlWait = 0; if (idle && x.move() == Move.NONE) settle(); return; }
        if (idle && (x.move() == Move.NONE || x.move() == Move.PROWL)) { if (x.tickCount % 2 == 0) watchShots(p); watchSwing(p); }
        if (x.isClimbing() && x.canHang() && p.getY() < x.getY() - 1.5) {                              // top of the wall: swing over onto the ceiling and run on
            BlockPos up = BlockPos.containing(x.getX(), x.getBoundingBox().maxY + 0.6, x.getZ());
            if (x.level().getBlockState(up).isFaceSturdy(x.level(), up, Direction.DOWN)) x.tryHang();
        }
        if (x.isOnFire() && burnCool == 0 && !x.caste.fireproof() && x.caste.ferocity() < 0.85f) { burnCool = 120; flee(p, 35); }
    }

    // ------------------------------------------------------------------ crawling
    boolean canCrawl() { return x.caste.scale <= 1.24f && x.caste.scale > 0.86f && !x.caste.aquatic(); }
    /** Open at foot height, blocked at head height. */
    private boolean gap(BlockPos p) { return !solid(p) && solid(p.above()); }
    private void crawl(LivingEntity prey) {
        Move m = x.move();
        Path way = x.getNavigation().getPath(); lowRoof = false;                                      // a standing body does not fit under a two-block ceiling: drop to all fours in time
        if (x.caste.stance == 1 && way != null && !way.isDone()) for (int i = way.getNextNodeIndex(); i < Math.min(way.getNodeCount(), way.getNextNodeIndex() + 2); i++) { BlockPos n = way.getNodePos(i); if (n.distSqr(x.blockPosition()) <= 6 && solid(n.above(2))) lowRoof = true; }
        if (!canCrawl() || m != Move.NONE && m != Move.CRAWL && m != Move.PROWL && m != Move.GUARD) return;
        boolean low = false;
        Path path = x.getNavigation().getPath();
        if (path != null && !path.isDone()) for (int i = path.getNextNodeIndex(); i < Math.min(path.getNodeCount(), path.getNextNodeIndex() + 2); i++) { BlockPos n = path.getNodePos(i); if (n.distSqr(x.blockPosition()) <= 4 && gap(n)) low = true; }
        if (!low && prey != null && x.horizontalCollision) { Vec3 d = to(x, prey); low = gap(x.blockPosition().relative(Direction.getNearest(d.x, 0, d.z))); }
        if (low) set(Move.CRAWL); else if (m == Move.CRAWL && t > 8 && room(false)) set(Move.NONE);
    }
    /** Lets the path finder route through gaps one block high; costs a little, so an open way is still preferred. */
    static final class Evaluator extends WalkNodeEvaluator {
        private boolean small;
        @Override public void prepare(PathNavigationRegion r, net.minecraft.world.entity.Mob m) {
            super.prepare(r, m); small = m instanceof XenoEntity e && e.tac != null && e.tac.canCrawl();
            if (small) entityHeight = 1;
        }
        @Override public int getNeighbors(Node[] out, Node n) {
            int k = super.getNeighbors(out, n);
            if (small) for (int i = 0; i < k; i++) { BlockPos up = new BlockPos(out[i].x, out[i].y + 1, out[i].z); if (!level.getBlockState(up).getCollisionShape(level, up).isEmpty()) out[i].costMalus = Math.max(out[i].costMalus, 1.5f); }
            return k;
        }
    }

    // ------------------------------------------------------------------ swimming
    private void swim(LivingEntity p) {
        if (x.caste.aquatic()) return;
        boolean deep = x.isInWater() && (x.getFluidHeight(FluidTags.WATER) > Math.min(1.1, x.getBbHeight() * 0.7) || !x.onGround() && x.level().getFluidState(x.blockPosition().below()).is(FluidTags.WATER));      // or afloat with no bottom to stand on
        if (x.move() != Move.SWIM) { if (deep && p != null && x.move() != Move.FLY) { set(Move.SWIM); x.getNavigation().stop(); } return; }
        if (!deep || p == null && t > 20) { set(Move.NONE); return; }
        if (p == null || x.attack() != Attack.NONE) return;
        boolean wet = p.isInWater(); double hd = Math.sqrt(x.distanceToSqr(p.getX(), x.getY(), p.getZ()));
        Vec3 aim = new Vec3(p.getX() - x.getX(), wet ? p.getY() - (hd > 3 ? 2.2 : 0.4) - x.getY() : 0.6, p.getZ() - x.getZ());       // comes at a swimmer from the dark below
        Vec3 v = aim.normalize().scale(0.16 + 0.5 * x.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED));
        if (x.horizontalCollision) v = new Vec3(v.x, 0.34, v.z);                                       // haul out over the bank
        x.setDeltaMovement(x.getDeltaMovement().lerp(v, 0.18)); turn(aim, 0.25f);
    }
    private void turn(Vec3 d, float k) { float y = Mth.rotLerp(k, x.getYRot(), (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f); x.setYRot(y); x.setYBodyRot(y); x.setYHeadRot(y); }

    // ------------------------------------------------------------------ flight
    private boolean openSky() { AABB b = x.getBoundingBox(); return x.level().noCollision(x, b.expandTowards(0, 7, 0)); }
    private void fly(LivingEntity p) {
        if (x.move() != Move.FLY) {
            if (!x.onGround() && x.getDeltaMovement().y < -0.3) x.setDeltaMovement(x.getDeltaMovement().multiply(1, 0, 1).add(0, -0.3, 0));   // glides down
            if (p != null && flyCool == 0 && x.attack() == Attack.NONE && !x.isInWater() && x.getHealth() > x.getMaxHealth() * 0.2f && openSky()) {
                set(Move.FLY); x.setNoGravity(true); x.getNavigation().stop(); stall = 0;
                orbit = (float) Mth.atan2(x.getZ() - p.getZ(), x.getX() - p.getX()); x.setDeltaMovement(0, 0.6, 0); x.playSound(SoundEvents.ENDER_DRAGON_FLAP, 2f, 0.8f);
            }
            return;
        }
        if (x.attack() != Attack.NONE) return;
        stall = x.horizontalCollision || x.verticalCollision ? stall + 1 : 0;
        if (p == null || t > 420 || stall > 25 || x.isInWater()) { land(); return; }
        if (x.tickCount % 14 == 0) x.playSound(SoundEvents.ENDER_DRAGON_FLAP, 1.2f, 0.9f);
        orbit += 0.05f * side;
        Vec3 aim = p.position().add(Math.cos(orbit) * 10, 8 + 1.5 * Math.sin(t * 0.06), Math.sin(orbit) * 10).subtract(x.position());
        x.setDeltaMovement(x.getDeltaMovement().lerp(aim.length() > 1 ? aim.normalize().scale(0.55) : aim.scale(0.4), 0.14));
        turn(x.getDeltaMovement(), 0.2f);
    }
    void land() { set(Move.NONE); x.setNoGravity(false); flyCool = 260; }

    // ------------------------------------------------------------------ leaping
    private void launch(Vec3 dir, double dist, double dy) {
        double vy = 0.44 + 0.012 * dist + Math.max(0, dy) * 0.12, v = vy, y = 0; int n = 0;
        do { y += v; v = (v - 0.08) * 0.98; n++; } while (n < 60 && (v > 0 || y > dy));
        double vh = dist * 0.09 / (1 - Math.pow(0.91, n));
        x.setDeltaMovement(dir.x * vh, vy, dir.z * vh); x.setOnGround(false); x.hasImpulse = true; x.getNavigation().stop();
        set(Move.LEAP); x.playSound(XenomorphMod.SKITTER.get(), 1f, 1.2f * x.getVoicePitch());
    }
    /** A gap or a fence between us and the prey, and no way around: clear it with a running jump. */
    private boolean vault(LivingEntity p) {
        if (vaultCool > 0 || x.caste.weight() >= 1.6f) return false;
        vaultCool = 4;
        Path path = x.getNavigation().getPath();
        if (path != null && path.canReach() && !path.isDone()) return false;
        Vec3 d = to(x, p), pos = x.position(); double s = Math.max(1, x.caste.scale);
        BlockPos ahead = BlockPos.containing(pos.add(d.scale(0.5 * s + 0.6)));
        var st = x.level().getBlockState(ahead);
        boolean fence = st.is(BlockTags.FENCES) || st.is(BlockTags.WALLS) || st.is(BlockTags.FENCE_GATES) && solid(ahead), hole = !floor(pos.add(d.scale(0.5 * s + 0.5)), 3);
        if (!fence && !hole) return false;
        for (double k = 2; k <= 6.5; k += 0.5) for (int dy = 1; dy >= -2; dy--) {
            Vec3 at = pos.add(d.x * k, 0, d.z * k); BlockPos c = BlockPos.containing(at.x, pos.y + dy + 0.1, at.z);
            if (solid(c) || !solid(c.below()) || x.level().getBlockState(c.below()).is(BlockTags.FENCES) || !fits(new Vec3(at.x, c.getY(), at.z), x.getBbWidth(), x.getBbHeight())) continue;
            launch(d, k + 0.3, dy); vaultCool = 25; return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ dodging
    boolean dodge(Vec3 threat, boolean back) {
        if (dodgeCool > 0 || !x.onGround() || x.caste.weight() >= 1.3f || threat == Vec3.ZERO) return false;
        for (int i = 0; i < 2; i++) {
            side = -side;
            Vec3 d = back ? threat : new Vec3(-threat.z * side, 0, threat.x * side), at = x.position().add(d.scale(1.8));
            if (!x.level().noCollision(x, x.getBoundingBox().move(d.scale(1.8))) || !floor(at.add(0, 0.1, 0), 3)) continue;
            x.getNavigation().stop(); x.setDeltaMovement(d.x * 0.6, 0.22, d.z * 0.6); x.setOnGround(false); x.hasImpulse = true; dodgeCool = 26;
            Vec3 f = x.fwd(); set(d.x * f.z - d.z * f.x > 0 ? Move.DODGE_L : Move.DODGE_R);
            x.playSound(XenomorphMod.SKITTER.get(), 1f, 1.5f); return true;
        }
        return false;
    }
    private void watchShots(LivingEntity p) {
        float chance = Math.min(0.8f, 0.1f + 0.2f * lesson(RANGED) + (x.caste.speed >= 0.45f ? 0.12f : 0));
        Vec3 c = x.getBoundingBox().getCenter();
        for (Projectile s : x.level().getEntitiesOfClass(Projectile.class, x.getBoundingBox().inflate(9), s -> s.getId() != lastShot && s.getDeltaMovement().lengthSqr() > 0.1 && !(s.getOwner() != null && (s.getOwner() == x || x.friendly(s.getOwner()))))) {
            Vec3 v = s.getDeltaMovement(), rel = c.subtract(s.position()); double sp = v.length(), along = rel.dot(v) / sp;
            if (along <= 0 || along / sp > 8 || rel.subtract(v.scale(along / sp)).length() > 0.6 + x.getBbWidth()) continue;
            lastShot = s.getId();
            if (rnd.nextFloat() < chance && dodge(flat(v), false)) return;
        }
    }
    private void watchSwing(LivingEntity p) {
        if (p.swinging && p.swingTime <= 1 && x.distanceToSqr(p) < 20 && seenBy(p) && rnd.nextFloat() < 0.04f + 0.11f * lesson(MELEE)) dodge(to(p, x), false);
    }

    // ------------------------------------------------------------------ steering, called by the attack goal before it chases
    /** True when the body is already being led; the goal then only looks for a blow to land. */
    boolean steer(LivingEntity p, double d) {
        switch (x.move()) {
            case SWIM, FLY, LEAP, DODGE_L, DODGE_R -> { x.getNavigation().stop(); return true; }
            case CRAWL, MAIMED -> { return false; }
            default -> { }
        }
        var nav = x.getNavigation();
        if (x.tr.errand()) return true;
        if (fleeT > 0) { if (nav.isDone() || x.tickCount % 12 < 2) nav.moveTo(fleeTo.x, fleeTo.y, fleeTo.z, 1.5); return true; }
        if (flankT > 0 && d > 4 && seenBy(p)) { Vec3 b = p.position().subtract(flat(p.getLookAngle()).scale(4.5)); if (x.tickCount % 8 < 2 && !nav.moveTo(b.x, b.y, b.z, 1.45)) flankT = 0; else return true; }
        if (fears(p, d)) { prowl(p, d, 9); return true; }
        if (waits(p, d)) { prowl(p, d, 5.2 * Math.max(1, x.caste.scale * 0.85)); return true; }
        if (x.caste.style() == Caste.Style.BULWARK) {
            if (x.move() == Move.GUARD) { if (d < x.reach() + 0.6) { set(Move.NONE); guardCool = 80; x.cooldown = 0; } }
            else if (guardCool == 0 && d > x.reach() + 1.5 && d < 13 && seenBy(p) && x.onGround() && x.hasLineOfSight(p)) set(Move.GUARD);
            return false;
        }
        if (lesson(RANGED) >= 2 && d > 6 && armedToShoot(p)) {                                      // shot at before: never run down the line of fire
            if (--sideT <= 0) { sideT = 7; side = -side; }
            Vec3 n = to(x, p), at = p.position().add(-n.z * 4 * side, 0, n.x * 4 * side);
            if (nav.moveTo(at.x, at.y, at.z, 1.4)) return true;
        }
        if (x.canHang() && d > 7 && d < 20 && x.onGround() && rnd.nextInt(50) == 0) {                 // low ceiling overhead: take the prey from above
            BlockPos b = x.blockPosition(); for (int i = 2; i <= 5; i++) if (solid(b.above(i))) { if (x.tryHang()) return true; break; }
        }
        return x.onGround() && d > 3 && vault(p);
    }
    /** Nothing better to do than stalk. */
    boolean free() { return x.move() == Move.NONE && fleeT <= 0 && flankT <= 0; }
    boolean mayStrike() { return fleeT <= 0 && switch (x.move()) { case LEAP, DODGE_L, DODGE_R, PROWL -> false; default -> true; }; }
    boolean allows(Attack a) {
        return switch (x.move()) {
            case FLY -> a == Attack.DIVE;
            case CRAWL, MAIMED -> a == Attack.CLAW_L || a == Attack.CLAW_R || a == Attack.BITE;
            case SWIM -> a == Attack.CLAW_L || a == Attack.CLAW_R || a == Attack.BITE || a == Attack.TAIL_STAB || a == Attack.DRAG_UNDER;
            default -> true; };
    }
    /** Moves that keep the body on all fours. */
    boolean flat() { return lowRoof || switch (x.move()) { case CRAWL, MAIMED, SWIM, LEAP -> true; default -> false; }; }
    float speedK() { return switch (x.move()) { case CRAWL -> 0.72f; case MAIMED -> 0.3f; case GUARD -> 0.55f; default -> 1f; }; }

    /** Circle the prey at a distance, facing it all the while. */
    private void prowl(LivingEntity p, double d, double r) {
        x.getNavigation().stop(); set(Move.PROWL); prowlT = 4;
        Vec3 f = to(x, p); turn(f, 0.4f);
        double in = Mth.clamp((d - r) * 0.5, -1, 1), sw = 1 - 0.6 * Math.abs(in), l = Math.sqrt(in * in + sw * sw);
        forward = (float) (in / l); strafe = (float) (sw * side / l);
        Vec3 go = new Vec3(f.x * forward + f.z * strafe, 0, f.z * forward - f.x * strafe);
        if (--sideT <= 0 && (x.horizontalCollision || !floor(x.position().add(go.scale(1.2)).add(0, 0.1, 0), 3))) { side = -side; sideT = 8; strafe = -strafe; if (forward < 0) forward = 0; }
        else if (sideT < -40 && rnd.nextInt(40) == 0) { side = -side; sideT = 0; }
    }
    /** Pack discipline: only so many close in at once, the rest circle until a place is free or the prey turns its back. */
    private boolean waits(LivingEntity p, double d) {
        if (x.caste.weight() >= 1.5f || x.caste.hp >= 250 || d > 13 || !x.onGround()) return false;
        if (--scanT <= 0) {
            scanT = 5; allies = engaged = 0;
            for (XenoEntity o : x.level().getEntitiesOfClass(XenoEntity.class, p.getBoundingBox().inflate(12, 6, 12), o -> o != x && o.isAlive() && o.getTarget() == p && x.friendly(o))) { allies++; if (o.tac.engaged()) engaged++; }
        }
        if (allies == 0 || engage > 0) return false;
        int room = 1 + (allies + 1) / 3 + (seenBy(p) ? 0 : 1);                                       // one more may come from behind
        if (prowlWait < 110 && (rest > 0 && seenBy(p) || engaged >= room)) return true;
        engage = 50 + rnd.nextInt(50); prowlWait = 0; scanT = 0; return false;
    }
    private boolean fears(LivingEntity p, double d) {
        if (x.caste.fireproof() || x.caste.ferocity() >= 0.85f || !(p.getMainHandItem().is(XenomorphMod.FLAMER.get()) || p.getOffhandItem().is(XenomorphMod.FLAMER.get()))) return false;
        if (d > 13 || !seenBy(p) || dread > 130 + 40 * lesson(FIRE)) { if (dread > 130) dread++; return false; }     // held off for a while, then nerve wins; a turned back ends it at once
        dread += 3; return true;
    }
    private static boolean armedToShoot(LivingEntity p) { ItemStack s = p.getMainHandItem(); return s.getItem() instanceof ProjectileWeaponItem || s.is(XenomorphMod.RIFLE.get()); }

    /** Break off to somewhere dark and out of the prey's sight. */
    void flee(LivingEntity p, int ticks) {
        Vec3 best = null; double top = -1e9, away; Vec3 from = to(p, x);
        for (int i = 0; i < 10; i++) {
            double a = Mth.atan2(from.z, from.x) + (rnd.nextDouble() - 0.5) * 3.2, r = 7 + rnd.nextDouble() * 5;
            BlockPos b = BlockPos.containing(p.getX() + Math.cos(a) * r, x.getY() + 1, p.getZ() + Math.sin(a) * r);
            for (int k = 0; k < 4 && !solid(b.below()); k++) b = b.below();
            if (solid(b) || !solid(b.below())) continue;
            Vec3 c = Vec3.atBottomCenterOf(b); away = -x.level().getMaxLocalRawBrightness(b) * 0.3 - x.distanceToSqr(c) * 0.02;
            if (x.level().clip(new ClipContext(p.getEyePosition(), c.add(0, 1, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getType() != HitResult.Type.MISS) away += 5;
            if (away > top) { top = away; best = c; }
        }
        if (best == null) return;
        fleeTo = best; fleeT = ticks; x.getNavigation().moveTo(best.x, best.y, best.z, 1.5);
    }

    // ------------------------------------------------------------------ ambush
    private boolean resinBeside() { for (Direction d : Direction.Plane.HORIZONTAL) for (int i = 0; i < 2; i++) if (com.xenomorph.Resin.is(x.level().getBlockState(x.blockPosition().relative(d).above(i)))) return true; return false; }
    /** An idle lurker beside hive resin folds itself into the wall. */
    private void settle() {
        if (ambushCool > 0 || x.caste.style() != Caste.Style.LURKER || x.owner != null || !x.onGround() || !x.getNavigation().isDone() || x.hive.errand() != HiveGoal.Errand.NONE) return;
        ambushCool = 60; if (rnd.nextInt(3) == 0 && resinBeside()) hide();
    }
    public void hide() {
        Vec3 open = Vec3.ZERO; for (Direction d : Direction.Plane.HORIZONTAL) if (!solid(x.blockPosition().relative(d))) open = open.add(d.getStepX(), 0, d.getStepZ());
        x.getNavigation().stop(); set(Move.AMBUSH); if (open.lengthSqr() > 0.1) turn(open, 1f);
    }
    private void lurk(LivingEntity p) {
        x.setDeltaMovement(0, x.getDeltaMovement().y, 0);
        if (p == null && x.tickCount % 5 == 0) for (LivingEntity e : x.level().getEntitiesOfClass(LivingEntity.class, x.getBoundingBox().inflate(6, 3, 6), e -> e != x && e.isAlive() && !x.friendly(e) && x.canAttack(e)
                && (e instanceof Player || e instanceof AbstractVillager || XenoEntity.faction(e) != 0 || e instanceof net.minecraft.world.entity.monster.Enemy)))
            if (x.distanceTo(e) < (e.isCrouching() ? 2.6 : 5.5) && x.hasLineOfSight(e)) { p = e; break; }
        if (p == null && t < 2400) return;
        set(Move.NONE); ambushCool = 500; if (p == null) return;
        x.setTarget(p); if (x.distanceTo(p) > 8) return;                                                // called away by the hive rather than sprung
        turn(to(x, p), 1f); edge = 1.6f; engage = 60; x.playSound(XenomorphMod.SCREECH.get(), 1.6f, 1.5f);
        x.startAttack(x.distanceTo(p) > 3.4 && x.caste.attacks.contains(Attack.POUNCE) ? Attack.POUNCE : x.caste.attacks.contains(Attack.DOUBLE_CLAW) ? Attack.DOUBLE_CLAW : Attack.CLAW_L);
    }

    // ------------------------------------------------------------------ wounds: guard, lessons, last stand
    /** Damage left after the guard; negative = nothing got through. Also what the xeno learns from it. */
    float absorb(DamageSource src, float amount) {
        if (x.move() == Move.AMBUSH) { set(Move.NONE); ambushCool = 400; }
        boolean pierce = src.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
        if (src.getEntity() != null && src.getEntity() == x.holding()) struggle += 2;
        if (x.holding() != null && src.getEntity() != x.holding()) hurtHolding += amount;
        int kind = src.is(DamageTypeTags.IS_FIRE) ? FIRE : src.is(DamageTypeTags.IS_PROJECTILE) ? RANGED : src.getDirectEntity() instanceof LivingEntity ? MELEE : -1;
        if (kind >= 0 && src.getEntity() != null) learn(kind);
        if (x.move() == Move.GUARD && !pierce && kind != FIRE && src.getSourcePosition() != null) {
            double dot = flat(src.getSourcePosition().subtract(x.position())).dot(x.fwd());
            if (dot > 0.35) {                                                                          // the crest is a shield
                x.playSound(SoundEvents.SHIELD_BLOCK, 1.2f, 0.6f);
                if (x.level() instanceof ServerLevel sl) { Vec3 c = x.position().add(x.fwd().scale(0.9 * x.caste.scale)); sl.sendParticles(ParticleTypes.CRIT, c.x, x.getEyeY(), c.z, 10, 0.3, 0.3, 0.3, 0.2); }
                return src.is(DamageTypeTags.IS_PROJECTILE) ? -1 : amount * 0.25f;
            }
            if (dot < -0.2) { amount *= 1.5f; set(Move.NONE); guardCool = 120; }                     // the back is not
        }
        return amount;
    }
    private void learn(int kind) {
        int was = lesson(kind); hits[kind] += x.tr.has(Traits.T.QUICK_STUDY) ? 2 : 1;                         // the cloned warrior needs to be hurt only once to learn
        if (lesson(kind) > was && x.tr.has(Traits.T.QUICK_STUDY) && x.level() instanceof ServerLevel sl) sl.sendParticles(ParticleTypes.ENCHANT, x.getX(), x.getEyeY() + 0.5, x.getZ(), 24, 0.4, 0.3, 0.4, 0.3);
        if (lesson(kind) > was) for (XenoEntity o : x.level().getEntitiesOfClass(XenoEntity.class, x.getBoundingBox().inflate(16), o -> o != x && x.friendly(o))) o.tac.hits[kind] = Math.max(o.tac.hits[kind], hits[kind] - 2);   // the hive shares what it learns
    }
    /** Called as it dies. True: legs gone but still coming. */
    boolean lastStand(DamageSource src, float blow) {
        if (stoodLast || src.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || src.is(DamageTypeTags.IS_EXPLOSION) || x.caste.hp > 160 || x.caste.aquatic() || x.caste.mutant() || x.cloneTicks > 0 || x.isHanging() || x.isInWater()
                || blow > x.getMaxHealth() * 0.6f || rnd.nextFloat() >= XenoConfig.LAST_STAND.get()) return false;
        maim(src.getEntity() instanceof Player p ? p : null); return true;
    }
    void maim(Player by) {
        stoodLast = true; killer = by; x.drop(); x.setHealth(Math.max(1, x.getMaxHealth() * 0.22f)); x.setNoGravity(false); x.getNavigation().stop(); set(Move.MAIMED);
        x.playSound(XenomorphMod.SCREECH.get(), 1.5f, 1.6f); if (x.level() instanceof ServerLevel sl) sl.sendParticles(ParticleTypes.ITEM_SLIME, x.getX(), x.getY() + 0.5, x.getZ(), 30, 0.4, 0.2, 0.4, 0.15);
    }
    void maimed() { stoodLast = true; set(Move.MAIMED); }
    private void bleed() {
        if (x.tickCount % 20 != 0 || !(x.level() instanceof ServerLevel sl)) return;
        sl.sendParticles(ParticleTypes.ITEM_SLIME, x.getX(), x.getY() + 0.1, x.getZ(), 6, 0.3, 0.05, 0.3, 0.02);
        if (x.tickCount % 40 == 0) { AreaEffectCloud c = new AreaEffectCloud(sl, x.getX(), x.getY(), x.getZ()); c.setOwner(x); c.setRadius(0.7f); c.setDuration(50); c.setParticle(ParticleTypes.ITEM_SLIME); c.addEffect(new MobEffectInstance(MobEffects.POISON, 40, 0)); sl.addFreshEntity(c); }
        float h = x.getHealth() - x.getMaxHealth() * 0.012f;
        if (h > 0) x.setHealth(h); else { if (killer != null) x.setLastHurtByPlayer(killer); x.kill(); }
    }

    // ------------------------------------------------------------------ choosing, chaining and finishing attacks
    private boolean pinnable(LivingEntity p) { return p.getBbWidth() <= 0.9f * x.caste.scale + 0.2f && p.getBbHeight() < 2.6f * x.caste.scale && !(p instanceof XenoEntity o && o.caste.weight() > x.caste.weight()); }
    private BlockPos nearestHive() {
        if (!(x.level() instanceof ServerLevel sl)) return null;
        BlockPos best = null; double b = 64 * 64; for (var h : HiveData.get(sl).hives) { double q = h.pos().distSqr(x.blockPosition()); if (q < b) { b = q; best = h.pos(); } } return best;
    }
    boolean mayAbduct(LivingEntity p) {
        Caste.Style s = x.caste.style();
        return XenoConfig.ABDUCTION.get() && (s == Caste.Style.LURKER || s == Caste.Style.PACK || x.caste == Caste.SNATCHER) && !x.caste.wild() && x.owner == null && (p instanceof Player || p instanceof AbstractVillager) && (x.caste == Caste.SNATCHER || p.getHealth() < p.getMaxHealth() * 0.4f)      // a Snatcher does not wait until the prey is weak
                && !p.hasEffect(XenomorphMod.EMBRYO.get()) && pinnable(p);
    }
    /** Situational moves any fitting body may use, on top of the caste's own list. */
    void extras(LivingEntity p, double d, List<Attack> pool) {
        double sc = Math.max(1, x.caste.scale * 0.9);
        switch (x.move()) {
            case FLY -> { if (t > 60 && x.ready(Attack.DIVE) && d < 26) pool.add(Attack.DIVE); return; }
            case SWIM -> { if (p.isInWater() && d < 3.2 * sc && x.ready(Attack.DRAG_UNDER) && pinnable(p)) add(pool, Attack.DRAG_UNDER, 8); return; }
            case CRAWL, MAIMED -> { return; }
            default -> { }
        }
        if (x.caste.aquatic()) return;
        if (d < 3 * sc && x.ready(Attack.EXECUTE) && pinnable(p) && p.getHealth() < p.getMaxHealth() * 0.5f) add(pool, Attack.EXECUTE, 3);
        if (d < 5 * sc && x.ready(Attack.SHIELD_RIP) && p.isBlocking() && lesson(SHIELD) >= 1) add(pool, Attack.SHIELD_RIP, 14);
        if (d < 3 * sc && x.ready(Attack.ABDUCT) && mayAbduct(p) && nearestHive() != null) add(pool, Attack.ABDUCT, 6);
        if (d < 4 && x.ready(Attack.ACID_GASH) && bleeds() && x.getHealth() < x.getMaxHealth() * 0.3f) { breach = null; add(pool, Attack.ACID_GASH, 3); }
        if (d > 4 && d < 12 && x.ready(Attack.WALL_KICK) && x.onGround() && x.caste.weight() < 1.2f && x.caste.attacks.contains(Attack.POUNCE) && wall() != null) add(pool, Attack.WALL_KICK, 5);
    }
    private static void add(List<Attack> pool, Attack a, int n) { for (int i = 0; i < n; i++) pool.add(a); }
    /** Queens and the mutant lineage do not waste their own blood. */
    private boolean bleeds() { return !x.caste.mutant() && !x.caste.attacks.contains(Attack.LAY); }
    /** Cooldown each of these leaves behind, or -1 when the attack is not ours. */
    static int lock(Attack a) {
        return switch (a) { case EXECUTE -> 300; case DRAG_UNDER -> 160; case SHIELD_RIP -> 120; case ABDUCT -> 900; case ACID_GASH -> 500; case DIVE -> 110; case WALL_KICK -> 90; default -> -1; };
    }

    void begin() { hit = false; rolled = false; struggle = 0; hurtHolding = 0; stall = 0; lastPos = x.position(); }
    /** The strike connected (or a shield ate it). */
    void struck(boolean ok, LivingEntity p) { if (ok) hit = true; else if (p.isBlocking()) learn(SHIELD); }
    float edge() { float e = edge; edge = 1; return e; }

    private static final java.util.Map<Attack, Attack[]> NEXT = java.util.Map.ofEntries(
            java.util.Map.entry(Attack.CLAW_L, new Attack[]{Attack.CLAW_R, Attack.CLAW_R, Attack.DOUBLE_CLAW, Attack.BITE}), java.util.Map.entry(Attack.CLAW_R, new Attack[]{Attack.CLAW_L, Attack.TAIL_STAB, Attack.TAIL_STAB, Attack.BITE}),
            java.util.Map.entry(Attack.DOUBLE_CLAW, new Attack[]{Attack.BITE, Attack.TAIL_SWEEP, Attack.CREST_RAM}), java.util.Map.entry(Attack.TAIL_STAB, new Attack[]{Attack.POUNCE, Attack.GRAB, Attack.DOUBLE_CLAW}),
            java.util.Map.entry(Attack.TAIL_SWEEP, new Attack[]{Attack.POUNCE, Attack.LEAP_SLASH, Attack.SLAM, Attack.EXECUTE}), java.util.Map.entry(Attack.POUNCE, new Attack[]{Attack.EXECUTE, Attack.BITE, Attack.DOUBLE_CLAW}),
            java.util.Map.entry(Attack.CREST_RAM, new Attack[]{Attack.DOUBLE_CLAW, Attack.GRAB, Attack.SLAM}), java.util.Map.entry(Attack.SLAM, new Attack[]{Attack.TAIL_SWEEP, Attack.STOMP, Attack.CLAW_L}),
            java.util.Map.entry(Attack.BITE, new Attack[]{Attack.CLAW_L, Attack.CLAW_R}), java.util.Map.entry(Attack.LEAP_SLASH, new Attack[]{Attack.TAIL_STAB, Attack.CLAW_L}),
            java.util.Map.entry(Attack.HORN_TOSS, new Attack[]{Attack.CHARGE, Attack.STOMP}), java.util.Map.entry(Attack.SHIELD_RIP, new Attack[]{Attack.DOUBLE_CLAW, Attack.BITE, Attack.CLAW_L}),
            java.util.Map.entry(Attack.WALL_KICK, new Attack[]{Attack.EXECUTE, Attack.DOUBLE_CLAW, Attack.CLAW_L}), java.util.Map.entry(Attack.DROP_STRIKE, new Attack[]{Attack.EXECUTE, Attack.DOUBLE_CLAW, Attack.CLAW_L}));
    /** A blow that landed flows into the next one instead of being recovered from. */
    Attack follow(Attack a) {
        int gap = switch (a) { case CLAW_L, CLAW_R -> 3; case DOUBLE_CLAW -> 9; case POUNCE, WALL_KICK, DROP_STRIKE -> 15; default -> 6; };
        if (rolled || !hit || x.holding() != null || x.attackTick < a.hit + gap) return null;
        rolled = true;
        LivingEntity p = x.getTarget(); Attack[] n = NEXT.get(a);
        if (n == null || p == null || !p.isAlive() || x.isNoAi() || x.move() == Move.MAIMED || combo >= 1 + Math.round(2.4f * x.caste.ferocity()) || rnd.nextFloat() > 0.3f + 0.5f * x.caste.ferocity()) return null;
        double d = x.distanceTo(p), sc = Math.max(1, x.caste.scale * 0.9);
        List<Attack> ok = new java.util.ArrayList<>();
        for (Attack b : n) if (b != a && x.ready(b) && allows(b) && (b == Attack.EXECUTE ? pinnable(p) && p.getHealth() < p.getMaxHealth() * 0.6f : x.caste.attacks.contains(b)) && d >= b.min && d <= (b.max < 8 ? b.max * sc : b.max)) ok.add(b);
        if (ok.isEmpty()) return null;
        combo++; return ok.get(rnd.nextInt(ok.size()));
    }
    /** The last blow of a string is over. */
    void finish(Attack a) {
        combo = 0; edge = 1; if (a == Attack.DIVE && x.move() == Move.FLY) t = 0;
        LivingEntity p = x.getTarget(); if (p == null || !p.isAlive() || x.move() != Move.NONE || x.isNoAi()) return;
        if (hit && x.caste.style() == Caste.Style.SKIRMISHER && rnd.nextFloat() < 0.65f) flee(p, 28 + rnd.nextInt(16));
        else if (hit && lesson(MELEE) >= 2 && rnd.nextFloat() < 0.35f) dodge(to(p, x), true);
    }

    /** Anything in the claws may fight its way out: sneak taps, blows, or friends hurting the captor. */
    boolean brokeFree(LivingEntity v) {
        if (v instanceof Player p) {
            boolean s = p.isShiftKeyDown(); if (s && !lastShift) struggle++; lastShift = s;
            int need = 6 + Math.round(4 * x.caste.weight());
            if (x.attackTick % 4 == 0) p.displayClientMessage(Component.translatable("xenomorph.struggle", "█".repeat(Math.min(10, struggle * 10 / need)) + "░".repeat(Math.max(0, 10 - struggle * 10 / need))), true);
            if (struggle >= need) return true;
        }
        return hurtHolding > x.getMaxHealth() * 0.2f;
    }

    /** The goal's watchdog: another second without a way to the prey. Five of those and the blood is put to work. */
    void sealedOut(LivingEntity p, double d) {
        Path path = x.getNavigation().getPath();
        if (d > 12 || path != null && path.canReach() || x.hasLineOfSight(p)) { sealed = 0; return; }
        if (x.isClimbing()) return;                                                                 // still trying the walls: neither a way out nor a dead end yet
        if (++sealed < 5 || !bleeds() || !x.ready(Attack.ACID_GASH) || !XenoConfig.ACID_BREACH.get() || x.move() != Move.NONE) return;
        var h = x.level().clip(new ClipContext(x.getEyePosition(), p.getEyePosition(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, x));
        if (h.getType() == HitResult.Type.BLOCK && h.getLocation().distanceTo(x.getEyePosition()) < 4) { sealed = 0; breach = h.getBlockPos(); x.startAttack(Attack.ACID_GASH); }
    }

    /** Direction of a climbable wall within two blocks, preferring one beside the line to the prey; null in the open. */
    Vec3 wall() {
        LivingEntity p = x.getTarget(); Vec3 f = p == null ? x.fwd() : to(x, p); Vec3 best = null; double b = 0.8;
        for (Direction d : Direction.Plane.HORIZONTAL) for (int k = 1; k <= 2; k++) {
            BlockPos c = x.blockPosition().relative(d, k); if (!solid(c.above()) || !solid(c.above(2))) continue;
            double q = Math.abs(f.x * d.getStepX() + f.z * d.getStepZ()); if (q < b) { b = q; best = new Vec3(d.getStepX() * k, 0, d.getStepZ() * k); } break;
        }
        return best;
    }

    // ------------------------------------------------------------------ the attacks themselves
    /** True when the attack was one of ours. */
    boolean run(Attack a, int n, LivingEntity p) {
        if (!(x.level() instanceof ServerLevel sl)) return false;
        Vec3 f = x.fwd(), pos = x.position(); double s = x.caste.scale;
        switch (a) {
            case EXECUTE -> {                                                                      // pinned under the claws, the lips draw back, the inner jaw does the rest
                if (!x.seize(p, a, 0.6)) return true;
                LivingEntity v = x.holding();
                x.hold(pos.add(f.scale(v instanceof Player ? 1.9 * s : 1.35 * s - (n > a.hit ? 1.5 : 0))));      // mobs lie with the head under the jaws; players at arm's length, so that their own eyes look up into them
                x.setDeltaMovement(0, x.getDeltaMovement().y, 0);
                if (n == 22 || n == 38) x.playSound(XenomorphMod.HISS.get(), 1.4f, 0.7f);
                if (n > 20 && n % 5 == 0) sl.sendParticles(ParticleTypes.FALLING_WATER, v.getX(), v.getY() + 1.1 * s, v.getZ(), 1, 0.1, 0, 0.1, 0);
                if (n == 54) { x.playSound(SoundEvents.RAVAGER_ATTACK, 1.5f, 0.6f); sl.sendParticles(ParticleTypes.DAMAGE_INDICATOR, v.getX(), v.getY() + 0.8, v.getZ(), 10, 0.2, 0.2, 0.2, 0.15); hit = true; if (!x.hurtHeld(x.caste.dmg * (float) XenoConfig.dmg() * 3f)) return true; }
                if (n == 62) x.drop();
            }
            case DRAG_UNDER -> {
                if (!x.seize(p, a, 0.8)) return true;
                LivingEntity v = x.holding();
                boolean room = !solid(x.blockPosition().below()) && n < 46;
                x.setDeltaMovement(0, room ? -0.16 : 0, 0); x.hold(pos.add(f.scale(0.7 * s)).add(0, 0.2, 0));
                if (!v.canBreatheUnderwater()) v.setAirSupply(Math.max(-10, v.getAirSupply() - 7));
                if (n % 3 == 0) sl.sendParticles(ParticleTypes.BUBBLE, v.getX(), v.getEyeY(), v.getZ(), 6, 0.3, 0.3, 0.3, 0.1);
                if (n >= 16 && n % 14 == 2 && !x.hurtHeld(x.caste.dmg * (float) XenoConfig.dmg() * 0.8f)) return true;
                if (!v.isInWater() || n >= a.duration - 4) x.drop();
            }
            case SHIELD_RIP -> {
                if (n == a.hit - 2) x.playSound(SoundEvents.TRIDENT_THROW, 1f, 0.7f);
                if (n != a.hit || p == null || x.distanceTo(p) > 5.6 * Math.max(1, s * 0.9)) return true;
                InteractionHand h = p.getMainHandItem().canPerformAction(net.minecraftforge.common.ToolActions.SHIELD_BLOCK) ? InteractionHand.MAIN_HAND : p.getOffhandItem().canPerformAction(net.minecraftforge.common.ToolActions.SHIELD_BLOCK) ? InteractionHand.OFF_HAND : null;
                if (h == null) { x.strike(p, 0.9f, 5.6 * Math.max(1, s * 0.9), 0.2); return true; }
                Vec3 pull = to(p, x); ItemStack st = p.getItemInHand(h);
                if (p instanceof Player pl) pl.disableShield(true); else p.stopUsingItem();
                p.setItemInHand(h, ItemStack.EMPTY);
                ItemEntity drop = new ItemEntity(sl, p.getX(), p.getEyeY() - 0.4, p.getZ(), st); drop.setDeltaMovement(pull.x * 0.25, 0.3, pull.z * 0.25); drop.setPickUpDelay(20); drop.setUnlimitedLifetime(); sl.addFreshEntity(drop);
                p.push(pull.x * 0.5, 0.1, pull.z * 0.5); p.hurtMarked = true; x.playSound(SoundEvents.SHIELD_BREAK, 1.4f, 0.8f); hits[SHIELD] = 0; hit = true;
            }
            case ABDUCT -> abduct(sl, a, n, p);
            case ACID_GASH -> {
                if (n == 14) x.playSound(XenomorphMod.HURT.get(), 1.2f, 0.8f);
                if (n != a.hit) return true;
                x.setHealth(Math.max(1, x.getHealth() - x.getMaxHealth() * 0.06f)); x.playSound(XenomorphMod.SIZZLE.get(), 1.6f, 0.8f);
                Vec3 at = breach != null ? Vec3.atCenterOf(breach) : pos.add(f.scale(1.4)).add(0, 0.3, 0);
                sl.sendParticles(ParticleTypes.ITEM_SLIME, at.x, at.y, at.z, 50, 0.7, 0.6, 0.7, 0.15); sl.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y, at.z, 14, 0.6, 0.5, 0.6, 0.02);
                if (breach != null) MutantAttacks.dissolve(sl, x, breach, 1.7, 14);
                else for (LivingEntity e : x.around(3.4)) { x.acidBurn(e, 5); hit = true; }
                AreaEffectCloud c = new AreaEffectCloud(sl, at.x, breach != null ? x.getY() : at.y, at.z); c.setOwner(x); c.setRadius(1.8f); c.setDuration(90); c.setRadiusPerTick(-0.01f); c.setParticle(ParticleTypes.ITEM_SLIME); c.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 1)); sl.addFreshEntity(c);
            }
            case DIVE -> dive(a, n, p);
            case WALL_KICK -> {
                if (n == 1) { Vec3 w = wall(); breach = null; if (w == null) { x.attackTick = a.duration; return true; } fleeTo = flat(w); x.setDeltaMovement(w.x * 0.3, 0.56, w.z * 0.3); x.setOnGround(false); x.hasImpulse = true; }
                else if (n > 4 && n < a.hit) x.setDeltaMovement(fleeTo.x * 0.12, 0.03, fleeTo.z * 0.12);
                else if (n == a.hit) {
                    Vec3 d = p == null ? f : to(x, p); double l = p == null ? 6 : Math.sqrt(x.distanceToSqr(p.getX(), x.getY(), p.getZ()));
                    double v = Math.min(1.35, l * 0.17); x.setDeltaMovement(d.x * v, 0.2, d.z * v); x.setOnGround(false); x.hasImpulse = true; x.playSound(XenomorphMod.ATTACK.get(), 1.2f, 1.4f * x.getVoicePitch());
                } else if (n > a.hit && !hit && p != null && x.getBoundingBox().inflate(0.5).intersects(p.getBoundingBox()) && x.strike(p, 1.5f, 4, 0.4)) p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 4));
            }
            default -> { return false; }
        }
        return true;
    }
    /** Haul weakened prey back to the hive and wall it in with resin. */
    private void abduct(ServerLevel sl, Attack a, int n, LivingEntity p) {
        if (!x.seize(p, a, 0.6)) return;
        LivingEntity v = x.holding(); BlockPos home = nearestHive();
        v.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 5, false, false)); x.hold(x.position().subtract(x.fwd().scale(0.9 * x.caste.scale)));
        if (home != null && (n == a.hit + 1 || n % 20 == 0)) x.getNavigation().moveTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5, 1.15);
        if (n % 40 == 0) { stall = x.position().distanceToSqr(lastPos) < 2 ? stall + 1 : 0; lastPos = x.position(); }
        if (n > 20 && (home == null || stall >= 2 || n >= a.duration - 4 || home.distSqr(x.blockPosition()) < 30)) {
            Vec3 off = x.position().subtract(x.fwd().scale(2.3 + 0.4 * x.caste.scale));                // set it down clear of ourselves before the resin closes
            x.drop(); x.getNavigation().stop(); x.attackTick = a.duration - 2;
            if (sl.noCollision(v, v.getBoundingBox().move(off.subtract(v.position())))) v.teleportTo(off.x, off.y, off.z);
            x.wallIn(v); fleeT = 0; x.setTarget(null);
        }
    }
    /** From the air: rear up, stoop, seize, climb, and let go. */
    private void dive(Attack a, int n, LivingEntity p) {
        if (p == null || x.isInWater()) { x.drop(); x.attackTick = a.duration; if (x.isInWater()) land(); return; }
        LivingEntity v = x.holding();
        if (v != null) {
            x.setDeltaMovement(x.fwd().x * 0.12, n < 62 ? 0.42 : 0.1, x.fwd().z * 0.12);
            x.hold(x.position().add(x.fwd().scale(0.3 * x.caste.scale)).add(0, -v.getBbHeight() * 0.55, 0));
            if (n % 7 == 0) x.playSound(SoundEvents.ENDER_DRAGON_FLAP, 1.6f, 0.9f);
            if (n >= 66 || x.verticalCollision && n > 48) { x.drop(); x.attackTick = Math.max(x.attackTick, a.duration - 6); }
            return;
        }
        if (n < a.hit) { x.setDeltaMovement(x.getDeltaMovement().scale(0.85).add(0, 0.03, 0)); turn(to(x, p), 0.4f); return; }
        if (n == a.hit) x.playSound(XenomorphMod.SCREECH.get(), 2.5f, 1.2f);
        if (n > 44) { x.setDeltaMovement(x.getDeltaMovement().multiply(0.9, 0, 0.9).add(0, 0.35, 0)); if (n > 52) x.attackTick = a.duration; return; }   // missed: pull up
        Vec3 d = p.position().add(0, p.getBbHeight() * 0.6, 0).subtract(x.position()); turn(d, 0.35f);
        x.setDeltaMovement(x.getDeltaMovement().lerp(d.normalize().scale(1.15), 0.35));
        if (!x.getBoundingBox().inflate(0.7).intersects(p.getBoundingBox())) return;
        if (x.strike(p, 1.2f, 8, pinnable(p) ? 0 : 1.6) && p.isAlive() && pinnable(p)) { x.take(p); x.attackTick = 46; } else x.attackTick = 45;
    }
}
