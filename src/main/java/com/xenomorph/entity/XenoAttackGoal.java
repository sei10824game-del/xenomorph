package com.xenomorph.entity;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/** Chases the target and picks a fitting attack by distance, caste and cooldown. */
public class XenoAttackGoal extends Goal {
    private final XenoEntity x;
    private int repath, stuck, stalkT, stalkCool;
    private net.minecraft.world.phys.Vec3 lastPos = net.minecraft.world.phys.Vec3.ZERO;

    public XenoAttackGoal(XenoEntity x) { this.x = x; setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }

    @Override public boolean canUse() { LivingEntity t = x.getTarget(); return t != null && t.isAlive(); }
    @Override public boolean canContinueToUse() { return canUse() || x.attack() != Attack.NONE; }
    @Override public void stop() { x.getNavigation().stop(); }

    @Override public void tick() {
        LivingEntity t = x.getTarget();
        if (t == null || x.attack() != Attack.NONE) return;
        double d = Math.sqrt(x.distanceToSqr(t));
        x.getLookControl().setLookAt(t, 30, 30);
        // stalking: a patient hunter freezes in place while the prey stares straight at it, creeping on once the gaze breaks (or after 2 s)
        if (stalkT > 0) stalkT--;
        if (d > 7 && d < 26 && x.caste.ferocity() < 0.5f && !x.isClimbing() && x.tac.free() && x.getHealth() >= x.getMaxHealth() * 0.7f && stalkCool <= 0) {
            net.minecraft.world.phys.Vec3 look = t.getLookAngle(), to = x.getEyePosition().subtract(t.getEyePosition()).normalize();
            if (look.dot(to) > 0.92) {
                if (stalkT == 0) stalkT = 40;
                if (stalkT > 1) { x.getNavigation().stop(); x.setSprinting(false); return; }
                stalkCool = 120;                               // held long enough: charge in regardless
            }
        }
        if (stalkCool > 0) stalkCool--;
        x.hive.doubt(t, d); if (x.getTarget() == null) return;
        boolean post = x.hive.stays(t), led = !post && x.tac.steer(t, d);
        if (led) { if (!x.tac.mayStrike()) return; }
        else if (post) x.hive.post();                                   // a queen and her heaviest guards let the prey come to them
        else if (!x.isClimbing() && x.hive.lead(t)) { stuck = 0; return; }
        else if (x.isClimbing()) {                                  // on a wall: keep pressing toward the prey, don't let path recalcs pull it back down
            x.getNavigation().stop(); x.getMoveControl().setWantedPosition(t.getX(), t.getY(), t.getZ(), 1.3);
        } else if (--repath <= 0) {
            repath = 4 + x.getRandom().nextInt(4);
            double sp = d > 6 && !x.isBiped() ? 1.5 : 1.15;
            // pack tactics: with an ally on the same prey, split left/right and close in from the sides
            if (d > 5 && d < 16 && x.caste.weight() < 1.5f && !x.level().getEntitiesOfClass(XenoEntity.class, x.getBoundingBox().inflate(12), o -> o != x && o.getTarget() == t && !o.isClimbing() && x.friendly(o)).isEmpty()) {
                double dx = t.getX() - x.getX(), dz = t.getZ() - x.getZ(), len = Math.max(0.01, Math.sqrt(dx * dx + dz * dz)), side = (x.getId() & 1) == 0 ? 1 : -1, off = Math.min(5, d * 0.45);
                if (x.getNavigation().moveTo(t.getX() - dz / len * off * side, t.getY(), t.getZ() + dx / len * off * side, sp)) return;
            }
            // no path (big body, odd terrain, unreachable): steer straight at the target instead of standing still
            if (!x.getNavigation().moveTo(t, sp) || x.getNavigation().isDone() && d > x.reach())
                x.getMoveControl().setWantedPosition(t.getX(), t.getY(), t.getZ(), sp);
        }
        if (!led && !post && ++stuck >= 10) {                         // watchdog: barely moved for a second while chasing (goals tick every other tick)
            stuck = 0; x.tac.sealedOut(t, d); if (x.attack() != Attack.NONE) return;
            if (x.position().distanceToSqr(lastPos) < 0.25 && d > 3) { x.getJumpControl().jump(); x.getMoveControl().setWantedPosition(t.getX(), t.getY(), t.getZ(), 1.3); x.getNavigation().stop(); repath = 0; }
            lastPos = x.position();
        }
        if (x.cooldown > 0 || !x.hasLineOfSight(t)) return;
        double sc = Math.max(1, x.caste.scale * 0.9);
        List<Attack> pool = new ArrayList<>();
        for (Attack a : x.caste.attacks) {
            if (!x.ready(a) || !x.tac.allows(a)) continue;
            double max = a.max < 8 ? a.max * sc : a.max;
            if (d < a.min || d > max) continue;
            int w = switch (a) { case CLAW_L, CLAW_R -> 4; case DOUBLE_CLAW -> 3; case BITE -> d < 2.4 * sc ? 2 : 0;
                case GRAB -> 2; case TAIL_STAB -> 3; case TAIL_SWEEP -> x.level().getEntitiesOfClass(LivingEntity.class, x.getBoundingBox().inflate(3.5), e -> !XenoEntity.isXeno(e)).size() > 1 ? 5 : 1;
                case SCREECH -> x.getHealth() < x.getMaxHealth() * 0.7f || d > 8 ? 3 : 0;
                case LAY -> 0; case SUMMON -> 2; case DETONATE -> d < 4.5 ? 6 : 0; case SPORE -> 2; case IMPREGNATE, GRAB_SLAM, DEATH_ROLL -> 3; default -> 4; };
            if (x.getY() >= t.getY() + 3 && (a == Attack.POUNCE || a == Attack.LEAP_SLASH || a == Attack.DROP_STRIKE)) w += 8;   // high ground: drop onto the prey
            for (int i = 0; i < w; i++) pool.add(a);
        }
        x.tac.extras(t, d, pool);
        if (!pool.isEmpty()) x.startAttack(pool.get(x.getRandom().nextInt(pool.size())));
    }
}
