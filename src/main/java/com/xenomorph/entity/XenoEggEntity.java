package com.xenomorph.entity;

import com.xenomorph.XenomorphMod;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.NetworkHooks;

/** Ovomorph: opens when prey approaches and releases a facehugger. */
public class XenoEggEntity extends Entity {
    private static final EntityDataAccessor<Integer> OPEN = SynchedEntityData.defineId(XenoEggEntity.class, EntityDataSerializers.INT); // 0 closed .. 40 fully open
    private static final EntityDataAccessor<Integer> STRAIN = SynchedEntityData.defineId(XenoEggEntity.class, EntityDataSerializers.INT);   // 0 black, 1 red, 2 K-Series
    private boolean hugger = true;
    private int idle;
    public int openO;

    public XenoEggEntity(EntityType<?> t, Level l) { super(t, l); }
    @Override protected void defineSynchedData() { entityData.define(OPEN, 0); entityData.define(STRAIN, 0); }
    public int strain() { return entityData.get(STRAIN); }
    public void setStrain(int s) { entityData.set(STRAIN, s); }
    private void spawnHugger(ServerLevel sl, double y) {
        FacehuggerEntity f = XenomorphMod.FACEHUGGER.get().create(sl);
        if (f == null) return;
        if (strain() == 1) f.setVariant(random.nextInt(4) == 0 ? 2 : 1);
        else if (strain() == 2) f.setVariant(6);
        else if (random.nextInt(14) == 0) f.setVariant(random.nextBoolean() ? 4 : 5);   // rare octo / flying hatchlings
        f.moveTo(getX(), getY() + y, getZ(), random.nextFloat() * 360, 0); f.setDeltaMovement(0, 0.35, 0); sl.addFreshEntity(f);
    }
    public int open() { return entityData.get(OPEN); }

    @Override public void tick() {
        super.tick();
        openO = open();
        if (!isNoGravity()) { setDeltaMovement(getDeltaMovement().add(0, -0.04, 0)); move(net.minecraft.world.entity.MoverType.SELF, getDeltaMovement()); setDeltaMovement(getDeltaMovement().multiply(0.6, 0.98, 0.6)); }
        if (level().isClientSide) return;
        boolean prey = !level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(4.5, 2, 4.5), e -> !XenoEntity.isXeno(e) && e.isAlive() && !e.isSpectator()
                && !(e instanceof net.minecraft.world.entity.player.Player p && p.isCreative())).isEmpty();
        int o = open();
        if (prey) {
            idle = 0;
            if (o < 40) entityData.set(OPEN, o + 2);
            if (hugger && level() instanceof ServerLevel ps) {              // the egg stirs: wet creak when it starts, mist and drool while the petals part
                if (o == 0) playSound(SoundEvents.SLIME_SQUISH_SMALL, 0.8f, 0.5f);
                if (o > 0 && o % 8 == 0) ps.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD, getX(), getY() + 1.0, getZ(), 2, 0.12, 0.05, 0.12, 0.01);
                if (o >= 24 && o % 4 == 0) ps.sendParticles(net.minecraft.core.particles.ParticleTypes.FALLING_WATER, getX(), getY() + 1.1, getZ(), 1, 0.15, 0, 0.15, 0);
            }
        }
        else if (++idle > 100 && o > 0 && hugger) entityData.set(OPEN, o - 1);
        if (o >= 40 && hugger && prey && level() instanceof ServerLevel sl) {
            spawnHugger(sl, 1.0);
            hugger = false; playSound(SoundEvents.SLIME_SQUISH, 1f, 0.5f);
            sl.sendParticles(net.minecraft.core.particles.ParticleTypes.ITEM_SLIME, getX(), getY() + 1.0, getZ(), 14, 0.25, 0.2, 0.25, 0.08);
            playSound(XenomorphMod.HISS.get(), 0.9f, 0.8f);
        }
    }
    @Override public boolean isPickable() { return true; }
    @Override public boolean hurt(DamageSource s, float a) {
        if (level().isClientSide || isRemoved()) return false;
        playSound(SoundEvents.SLIME_SQUISH, 1f, 0.7f);
        if (hugger && level() instanceof ServerLevel sl) {
            spawnHugger(sl, 0.8);
        }
        Traits.eggLost(this, s);
        discard();
        return true;
    }
    @Override protected void readAdditionalSaveData(CompoundTag t) { hugger = !t.contains("Hugger") || t.getBoolean("Hugger"); setStrain(t.contains("Strain") ? t.getInt("Strain") : t.getBoolean("Red") ? 1 : 0); }
    @Override protected void addAdditionalSaveData(CompoundTag t) { t.putBoolean("Hugger", hugger); t.putInt("Strain", strain()); }
    @Override public Packet<ClientGamePacketListener> getAddEntityPacket() { return NetworkHooks.getEntitySpawningPacket(this); }
}
