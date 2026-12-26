package com.xenomorph.entity;

import com.xenomorph.XenomorphMod;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

public class AcidSpit extends ThrowableProjectile {
    private float dmg = 4;
    public boolean splash, plasma;

    public AcidSpit(EntityType<? extends AcidSpit> t, Level l) { super(t, l); }
    public AcidSpit(Level l, LivingEntity owner, float dmg) { super(XenomorphMod.SPIT.get(), owner, l); this.dmg = dmg; }

    @Override protected void defineSynchedData() {}
    @Override protected float getGravity() { return 0.03f; }

    @Override public void tick() {
        super.tick();
        if (level().isClientSide) level().addParticle(plasma ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.ITEM_SLIME, getX(), getY(), getZ(), 0, 0, 0);
        if (tickCount > 80) discard();
        if (!level().isClientSide && tickCount > 2 && getOwner() instanceof XenoEntity o && o.tr.has(Traits.T.HOMING) && o.getTarget() != null && o.getTarget().isAlive()) {       // heat-seeking spikes bend toward the prey
            var v = getDeltaMovement(); setDeltaMovement(v.normalize().lerp(o.getTarget().getEyePosition().subtract(position()).normalize(), 0.24).normalize().scale(v.length())); hasImpulse = true;
        }
    }
    @Override protected void onHitEntity(EntityHitResult r) {
        if (r.getEntity() instanceof LivingEntity e && (getOwner() instanceof XenoEntity o ? !o.friendly(e) : getOwner() instanceof HunterEntity ? !(e instanceof HunterEntity) : !XenoEntity.isXeno(e))) {
            if (plasma) { e.hurt(damageSources().indirectMagic(this, getOwner()), dmg); return; }
            if (e instanceof XenoEntity k && k.caste.kSeries()) return;     // acid immunity
            int suit = com.xenomorph.XenoArmor.pieces(e);
            if (suit >= 4) return;
            e.hurt(damageSources().indirectMagic(this, getOwner()), dmg * (4 - suit) / 4f);
            if (suit < 2) e.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 0));
            if (suit > 0) return;
            for (EquipmentSlot s : EquipmentSlot.values()) {
                if (s.getType() != EquipmentSlot.Type.ARMOR || e.getItemBySlot(s).isEmpty()) continue;
                e.getItemBySlot(s).hurtAndBreak(6, e, x -> x.broadcastBreakEvent(s));
            }
        }
    }
    @Override protected void onHit(HitResult r) {
        super.onHit(r);
        if (!level().isClientSide) {
            ((net.minecraft.server.level.ServerLevel) level()).sendParticles(ParticleTypes.ITEM_SLIME, getX(), getY(), getZ(), 14, 0.2, 0.2, 0.2, 0.1);
            playSound(net.minecraft.sounds.SoundEvents.LAVA_EXTINGUISH, 0.8f, 1.5f);
            if (splash) {
                for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(3, 1.5, 3), e -> !(getOwner() instanceof XenoEntity o ? o.friendly(e) : XenoEntity.isXeno(e)))) {
                    e.hurt(damageSources().indirectMagic(this, getOwner()), dmg * 0.7f);
                    e.addEffect(new MobEffectInstance(MobEffects.POISON, 80, 0));
                }
                net.minecraft.world.entity.AreaEffectCloud c = new net.minecraft.world.entity.AreaEffectCloud(level(), getX(), getY(), getZ());
                c.setRadius(2.2f); c.setDuration(80); c.setParticle(ParticleTypes.ITEM_SLIME); c.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 0));
                level().addFreshEntity(c);
            } else if (!plasma && getOwner() instanceof XenoEntity o && o.tr.has(Traits.T.ACID_POOL)) {                                   // every shot leaves a corrosive pool behind
                var c = new net.minecraft.world.entity.AreaEffectCloud(level(), getX(), getY(), getZ()); c.setOwner(o); c.setRadius(1.6f); c.setDuration(150); c.setWaitTime(4); c.setParticle(ParticleTypes.ITEM_SLIME);
                c.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 1)); c.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 0)); level().addFreshEntity(c);
            }
            discard();
        }
    }
}
