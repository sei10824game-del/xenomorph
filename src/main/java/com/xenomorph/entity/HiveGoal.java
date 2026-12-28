package com.xenomorph.entity;

import com.xenomorph.HiveData;
import com.xenomorph.HiveData.Route;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * Life with a hive to come from: the brood knows its stair by heart, climbs out on an errand (a hunt by night, a raid), finds its way home when it is over
 * and leads a chase through the stair that ordinary path finding would lose. What is too big for the stair, and every queen, stays with the throne.
 */
public final class HiveGoal extends Goal {
    public enum Errand { NONE, HUNT, RAID, RETURN }
    /** Largest body, in units of a drone, that passes the stair on all fours: as dug today / as dug by older versions. */
    private static final float WIDE = 2.0f, NARROW = 1.55f;
    private final XenoEntity x;
    private Errand errand = Errand.NONE; private LivingEntity quarry, struck; private int out, bag, rushes, strayed, still, tries, legT; private long rest; private Vec3 mark = Vec3.ZERO, leg;

    HiveGoal(XenoEntity x) { this.x = x; setFlags(EnumSet.of(Flag.MOVE)); }

    public Errand errand() { return errand; }
    private Route route() { return x.home != null && x.level() instanceof ServerLevel sl ? HiveData.get(sl).route(x.home) : null; }
    /** Bound to the throne: queens, swimmers and whatever would get stuck on the stair and plug it. */
    public boolean guard(Route r) { return r == null || x.caste.attacks.contains(Attack.LAY) || !fits(r); }
    /** At home, idle and fit to be sent out. */
    public boolean ready() { Route r = route(); return r != null && !guard(r) && errand == Errand.NONE && x.getTarget() == null && !x.isNoAi() && x.owner == null && x.cloneTicks == 0 && x.move() != XenoTactics.Move.MAIMED && x.getHealth() > x.getMaxHealth() * 0.5f && r.inside(x.position()); }
    public void send(Errand e, LivingEntity prey) {
        errand = e; quarry = prey; struck = null; rushes = 0; leg = null; out = bag = still = tries = legT = 0; rest = 0; mark = x.position(); if (x.isHanging()) x.unhang();
        if (x.move() == XenoTactics.Move.AMBUSH) x.tac.set(XenoTactics.Move.NONE);
    }
    /** A kill: a hunting party goes home with real prey, or once it has torn up enough vermin. */
    void killed(LivingEntity e) {
        if (errand != Errand.HUNT || e instanceof net.minecraft.world.entity.monster.Enemy && !(e instanceof XenoEntity) && ++bag < 3) return;
        recall();
    }
    private void recall() {
        for (XenoEntity o : x.level().getEntitiesOfClass(XenoEntity.class, x.getBoundingBox().inflate(64), o -> o.hive != null && x.home.equals(o.home) && o.hive.errand == Errand.HUNT)) o.hive.send(Errand.RETURN, null);
    }

    // ------------------------------------------------------------------ stance and post, asked every tick by the entity
    /** On the stair everything runs on all fours, or it would scrape the roof. */
    boolean low() { if (x.caste.scale <= 1.2f) return false; Route r = route(); return r != null && r.holds(x.position()); }
    /** Across country they go up whatever is in the way, as they do after prey. */
    boolean scales() { if (errand == Errand.NONE) return false; Route r = route(); return r != null && !r.holds(x.position()) && !r.inside(x.position()); }
    /** A guard does not leave the throne for prey beyond it. */
    boolean stays(LivingEntity t) { Route r = route(); return r != null && guard(r) && near(r, x.position(), 15) && !near(r, t.position(), 12); }
    private static boolean near(Route r, Vec3 p, double d) { return Math.hypot(p.x - r.core().getX(), p.z - r.core().getZ()) < d && Math.abs(p.y - r.core().getY() + 2) < 7.5 && !(r.holds(p) && r.along(p) > r.from() + 2); }
    void post() { Route r = route(); if (r != null && !near(r, x.position(), 7) && x.getNavigation().isDone()) x.getNavigation().moveTo(r.core().getX() + .5, r.core().getY() - 4, r.core().getZ() + .5, 1); else if (r == null || near(r, x.position(), 7)) x.getNavigation().stop(); }
    private double best; private int vain; private LivingEntity after;
    /** Called while chasing: a quarter of a minute without a blow, without seeing the prey and without getting any nearer (a minute if it is in sight), and it is let go. */
    void doubt(LivingEntity t, double d) {
        if (x.home == null) return;
        if (t != after || x.attack() != Attack.NONE || d < best - 1) { after = t; best = d; vain = 0; } else if ((vain += x.hasLineOfSight(t) ? 1 : 4) > 600) { vain = 0; after = null; x.giveUp(t); }
    }
    /** The hive around a place, if it has a stair: the prey may well sit in somebody else's. */
    private Route lodge(Vec3 p) {
        if (!(x.level() instanceof ServerLevel sl)) return null; var data = HiveData.get(sl);
        for (var h : data.hives) if (Math.abs(h.pos().getX() - p.x) < 80 && Math.abs(h.pos().getZ() - p.z) < 80) { Route r = data.route(h.pos()); if (r != null && under(r, p)) return r; } return null;
    }
    private boolean fits(Route r) { return !x.caste.aquatic() && x.caste.scale <= (r.wide() ? WIDE : NARROW); }
    /** The prey is on the other side of a stair: take it instead of searching for a way. */
    boolean lead(LivingEntity t) {
        if (x.owner != null || x.hasLineOfSight(t)) return false;
        Vec3 p = x.position(), q = t.position(); Route me = lodge(p), it = lodge(q); if (me == null && it == null || me != null && me.equals(it)) return false;
        if (me != null) { if (!fits(me) || me.core().equals(x.home) && guard(me)) return false; climb(me, true, 1.35); return true; }
        return fits(it) && p.distanceTo(it.at(it.to() + 3)) < 60 && enter(it, 1.35);
    }
    private boolean enter(Route r, double speed) { if (r.holds(x.position()) || march(r.at(r.to() + 2), speed, 2.5)) climb(r, false, speed); return true; }
    private boolean under(Route r, Vec3 p) { return r.holds(p) || r.inside(p) && p.y < ground(p) - 3; }

    // ------------------------------------------------------------------ the goal: only while no prey is in sight
    @Override public boolean canUse() {
        if (x.home == null || x.owner != null || x.getTarget() != null || x.attack() != Attack.NONE || x.remembers()) return false;
        if (errand != Errand.NONE) return true;
        if (x.tickCount % 20 > 1 || x.level().getGameTime() < rest) return false;                                                 // goals are only asked every other tick
        Route r = route(); if (r == null) return false;
        Vec3 p = x.position(); if (p.distanceToSqr(Vec3.atCenterOf(x.home)) > 160 * 160) { x.home = null; return false; }          // too far away ever to come back
        if (!guard(r)) x.clearRestriction(); else { x.restrictTo(x.home.below(4), 8); if (near(r, p, 15)) return false; }
        strayed = r.holds(p) || !under(r, p) ? strayed + 1 : 0;                                                                     // the chase ended somewhere out there
        if (strayed < 8) return false;
        send(Errand.RETURN, null); return true;
    }
    @Override public boolean canContinueToUse() { return errand != Errand.NONE && x.home != null && x.getTarget() == null && x.attack() == Attack.NONE && !x.remembers(); }
    @Override public void stop() { x.getNavigation().stop(); }
    @Override public boolean requiresUpdateEveryTick() { return true; }

    @Override public void tick() {
        Route r = route(); if (r == null || !(x.level() instanceof ServerLevel sl)) { errand = Errand.NONE; return; }
        Vec3 p = x.position();
        if (++out % 40 == 0) {                                                                                                       // no headway: try another angle, in the end give the errand up
            still = p.distanceTo(mark) < 1.5 ? still + 1 : 0; mark = p; if (still > 0) { tries++; legT = 0; x.getJumpControl().jump(); }
            if (still > 12) { boolean back = errand == Errand.RETURN; if (back && slip(r, sl)) return; send(back ? Errand.NONE : Errand.RETURN, null); rest = sl.getGameTime() + (back ? 400 : 0); return; }
            if (errand == Errand.RETURN && out > 1800 && slip(r, sl)) return;
        }
        if (errand == Errand.RETURN) {
            if (r.holds(p)) climb(r, false, 1.1);
            else if (under(r, p)) { if (near(r, p, 5) || !near(r, p, 15) && r.inside(p) || !go(r.at(0), 1.1) && still > 1) send(Errand.NONE, null); }
            else enter(r, 1.1);
            return;
        }
        if (errand == Errand.HUNT && sl.isDay() || errand == Errand.RAID && (out > 6000 || quarry == null || !quarry.isAlive() || quarry.level() != sl)) { send(Errand.RETURN, null); return; }
        if (struck != null && (!struck.isAlive() || x.friendly(struck))) { recall(); return; }                                       // it died of its wounds, or hangs in the resin with an embryo
        if (r.holds(p) || under(r, p)) { climb(r, true, errand == Errand.RAID ? 1.25 : 1.1); return; }
        if (quarry != null && quarry.isAlive() && quarry.level() == sl && (errand == Errand.RAID || quarry.position().distanceTo(p) < 80)) {
            Route den = lodge(quarry.position()), here = lodge(p); if (den != null && !den.equals(r)) { if (!fits(den)) { send(Errand.RETURN, null); return; } if (!den.equals(here)) { enter(den, 1.25); return; } if (p.distanceTo(quarry.position()) > 14) { climb(den, false, 1.25); if (r.holds(p)) return; } }
            if (march(quarry.position(), 1.25, 26)) { if (++rushes > 6) { send(Errand.RETURN, null); return; } x.raid(quarry, 300);                                     // at it, and again if it is lost from sight, but not for ever
                if (errand == Errand.HUNT) { struck = quarry; quarry = null; } }
            return;
        }
        long h = Mth.getSeed(x.home.getX(), (int) (sl.getGameTime() / 600), x.home.getZ());                                          // nothing scented: the party quarters the country, half a minute per place
        double a = (h & 1023) / 1023. * Math.PI * 2 + x.getId() % 5 * 0.12, far = 18 + (h >> 12 & 255) / 255. * 28; Vec3 m = r.at(r.to() + 3);
        march(m.add(Math.cos(a) * far, 0, Math.sin(a) * far), 1, 4);
    }

    /** Lost in a cave or behind a cliff: it comes home by ways of its own, as long as nobody is there to see it. */
    // ponytail: a jump home instead of a path through unknown caves; a real search only if somebody ever notices
    private boolean slip(Route r, ServerLevel sl) {
        Vec3 h = r.at(0); if (sl.hasNearbyAlivePlayer(x.getX(), x.getY(), x.getZ(), 48) || sl.hasNearbyAlivePlayer(h.x, h.y, h.z, 32) || !sl.isPositionEntityTicking(x.home)) return false;
        slips++; x.moveTo(h.x, h.y, h.z, x.getYRot(), 0); x.setDeltaMovement(Vec3.ZERO); send(Errand.NONE, null); return true;
    }
    /** How often it had to. */
    public int slips;

    // ------------------------------------------------------------------ moving
    private double ground(Vec3 p) { return x.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(p.x), Mth.floor(p.z)); }
    private boolean go(Vec3 to, double speed) { return !x.getNavigation().isDone() && --legT > 0 || x.getNavigation().moveTo(to.x, to.y, to.z, speed) && (legT = 30) > 0; }
    /** Through the hive and along the middle of the stair, up or down. It is straight and clear, so no path has to be searched for. */
    private void climb(Route r, boolean up, double speed) {
        Vec3 p = x.position(); double s = r.along(p);
        if (up && !r.holds(p) && s < r.from() + 1) { if (!go(r.at(r.from()), speed) || p.distanceTo(r.at(r.from())) < 2.2) steer(r.at(r.from() + 1.5), speed); return; }
        double n = r.aside(p) > 1.1 ? .4 : 2;                                                                                        // the foot of the stair is narrower than the stair: back to the middle first
        steer(r.at(up ? Math.max(s, r.from()) + n : s - n), speed);
    }
    private int steered = -9;
    /** Is the body being led along the stair right now? */
    boolean steers() { return x.tickCount - steered < 3; }
    private void steer(Vec3 to, double speed) { steered = x.tickCount; x.getNavigation().stop(); x.getMoveControl().setWantedPosition(to.x, to.y, to.z, speed); x.getLookControl().setLookAt(to.x, to.y + x.getEyeHeight(), to.z); }
    /** Across country in legs of about twenty blocks (a longer path would not be found); true once within `close`. */
    private boolean march(Vec3 to, double speed, double close) {
        Vec3 p = x.position(), d = new Vec3(to.x - p.x, 0, to.z - p.z); double far = d.length(); if (far < close) return true;
        if (--legT > 0 && (!x.getNavigation().isDone() || leg != null && Math.hypot(leg.x - p.x, leg.z - p.z) > 2.5)) { if (x.getNavigation().isDone()) x.getMoveControl().setWantedPosition(leg.x, leg.y, leg.z, speed); return false; }      // where the path ends they press on, and up whatever is in the way
        double turn = tries == 0 || still == 0 ? 0 : ((tries & 1) == 0 ? 1 : -1) * Math.min(2.2, 0.5 + 0.3 * still); d = d.normalize().yRot((float) turn);
        for (double n = Math.min(turn == 0 ? 20 : 9, far); n > 2; n *= 0.6) {
            BlockPos q = BlockPos.containing(p.x + d.x * n, p.y, p.z + d.z * n); if (!((ServerLevel) x.level()).isPositionEntityTicking(q)) continue;                                                      // not out of the world that moves
            double y = n == far ? to.y : ground(Vec3.atCenterOf(q)); leg = new Vec3(q.getX() + .5, y, q.getZ() + .5);
            x.getNavigation().moveTo(leg.x, y, leg.z, speed); legT = 50; return false;
        }
        legT = 20; return false;
    }
}
