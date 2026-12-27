package com.xenomorph.entity;

import com.xenomorph.XenomorphMod;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Wolf;

/** Implanted embryo: when the timer ends, a chestburster erupts and the host dies. */
public class EmbryoEffect extends MobEffect {
    private final boolean red, praeto;
    public EmbryoEffect(boolean red, boolean praeto) { super(MobEffectCategory.HARMFUL, red ? 0xd01010 : praeto ? 0x6070a0 : 0x8a1f1f); this.red = red; this.praeto = praeto; }

    @Override public boolean isDurationEffectTick(int duration, int amp) { return duration == 1 || (duration <= 600 && duration % 20 == 0); }

    @Override public void applyEffectTick(LivingEntity host, int amp) {
        if (!(host.level() instanceof ServerLevel sl)) return;
        var inst = host.getEffect(this);
        if (inst != null && inst.getDuration() > 1) {          // last 30 s: the chest writhes, heart pounds, vision swims; worse as the moment nears
            float k = 1 - inst.getDuration() / 600f;
            host.playSound(SoundEvents.WARDEN_HEARTBEAT, 0.6f + 0.6f * k, 0.9f + 0.4f * k);
            sl.sendParticles(ParticleTypes.DAMAGE_INDICATOR, host.getX(), host.getY() + host.getBbHeight() * 0.7, host.getZ(), 1 + (int) (4 * k), 0.15, 0.1, 0.15, 0.02);
            if (k > 0.5f) sl.sendParticles(ParticleTypes.ITEM_SLIME, host.getX(), host.getY() + host.getBbHeight() * 0.7, host.getZ(), 2, 0.2, 0.1, 0.2, 0.01);
            if (host instanceof net.minecraft.world.entity.player.Player) host.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.CONFUSION, 80, 0, false, false));
            if (k > 0.8f) host.hurt(host.damageSources().magic(), 0.5f);
            return;
        }
        ChestbursterEntity b = XenomorphMod.BURSTER.get().create(sl);
        if (b != null) {
            b.form = amp > 0 && !red && !praeto ? kForm(host) : praeto ? Caste.STALKER : red ? (host.getMaxHealth() >= 40 ? Caste.RED_QUEEN_MOTHER : host.getRandom().nextBoolean() ? Caste.RED_WARRIOR : Caste.RED_DRONE) : host instanceof HunterEntity h ? (h.kind == HunterEntity.Kind.PREDATOR ? (host.getRandom().nextInt(4) == 0 ? Caste.BERSERKER : Caste.PREDALIEN) : (host.getRandom().nextInt(4) == 0 ? Caste.ULTRAMORPH : Caste.DEACON)) : hostForm(host);
            b.moveTo(host.getX(), host.getY() + host.getBbHeight() * 0.6, host.getZ(), host.getYRot(), 0);
            sl.addFreshEntity(b);
        }
        sl.sendParticles(ParticleTypes.DAMAGE_INDICATOR, host.getX(), host.getY() + host.getBbHeight() * 0.7, host.getZ(), 30, 0.3, 0.3, 0.3, 0.2);
        sl.sendParticles(ParticleTypes.ITEM_SLIME, host.getX(), host.getY() + host.getBbHeight() * 0.7, host.getZ(), 30, 0.3, 0.3, 0.3, 0.2);
        host.playSound(SoundEvents.RAVAGER_ROAR, 1.5f, 1.8f);
        host.kill();
    }

    /** K-Series embryo (amplifier 1 of the ordinary one): the lab strain knows only its own few castes. */
    static Caste kForm(LivingEntity h) { return h instanceof net.minecraft.world.entity.animal.Animal ? Caste.K_RUNNER : h.getMaxHealth() >= 60 ? Caste.K_RAVAGER : h.getRandom().nextInt(6) == 0 ? Caste.K_CARRIER : Caste.K_DRONE; }

    /** DNA reflex: the burster inherits traits of the host species. */
    static Caste hostForm(LivingEntity h) {
        var r0 = h.getRandom();                                                                                 // species reflex: the host's body plan shapes the newborn
        if (h instanceof net.minecraft.world.entity.monster.piglin.PiglinBrute) return Caste.ABOMINATION;
        if (h instanceof net.minecraft.world.entity.animal.Panda) return Caste.GORILLA_XENO;
        if (h instanceof net.minecraft.world.entity.monster.Ravager) return Caste.RHINO_XENO;
        if (h instanceof net.minecraft.world.entity.animal.Turtle) return Caste.CROCODILE_XENO;
        if (h instanceof net.minecraft.world.entity.monster.CaveSpider) return Caste.SCORPION_XENO;
        if (h instanceof net.minecraft.world.entity.monster.Silverfish || h instanceof net.minecraft.world.entity.monster.Endermite) return Caste.SNAKE_XENO;
        if (h instanceof net.minecraft.world.entity.monster.Spider) return Caste.MANTIS_XENO;
        if (h instanceof net.minecraft.world.entity.animal.frog.Frog) return Caste.SAURIAN_XENO;
        if (h instanceof net.minecraft.world.entity.animal.Fox) return Caste.LIONWORM_XENO;
        if (h instanceof net.minecraft.world.entity.monster.Strider) return Caste.JOCKEY_XENO;
        if (h instanceof net.minecraft.world.entity.animal.Dolphin) return Caste.DOLPHIN_XENO;
        if (h instanceof net.minecraft.world.entity.monster.Guardian) return Caste.SHARK_XENO;
        if (h instanceof net.minecraft.world.entity.animal.Squid) return Caste.BELUGA_XENO;
        if (h instanceof net.minecraft.world.entity.animal.AbstractFish) return h instanceof net.minecraft.world.entity.animal.Pufferfish ? Caste.MULTIBURSTER : Caste.SWIMMER_XENO;
        if (h instanceof net.minecraft.world.entity.animal.Chicken || h instanceof net.minecraft.world.entity.animal.Rabbit) return Caste.LARVA;
        if (h instanceof net.minecraft.world.entity.animal.horse.Llama) return Caste.BODYBURSTER;
        if (h instanceof net.minecraft.world.entity.animal.IronGolem) return r0.nextBoolean() ? Caste.TERMINATOR_XENO : Caste.GIANT_BURSTER;
        if (h instanceof net.minecraft.world.entity.monster.ZombieVillager) return Caste.NECROMORPH_XENO;
        if (h instanceof net.minecraft.world.entity.monster.Phantom) return Caste.PHANTOM_XENO;
        if (h instanceof net.minecraft.world.entity.monster.Vindicator || h instanceof net.minecraft.world.entity.monster.Pillager) return r0.nextBoolean() ? Caste.TARKATAN_XENO : Caste.XENOBORG;
        if (h instanceof net.minecraft.world.entity.npc.Villager && r0.nextInt(5) == 0) return Caste.EARTH_XENO;                   // human hosts occasionally breed the sleek "Earth" strain
        if (h.getMaxHealth() >= 20 && r0.nextInt(24) == 0) return Caste.QUEEN_BURSTER;
        var rr = h.getRandom();                                                                                 // mutant lineage: the host's mutant counterpart, one birth in six
        if (rr.nextInt(6) == 0) {
            if (h instanceof net.minecraft.world.entity.monster.Husk) return Caste.HUSK_XENO;
            if (h instanceof net.minecraft.world.entity.monster.Zombie z && !(h instanceof net.minecraft.world.entity.monster.ZombieVillager)) return h.level().getBiome(h.blockPosition()).value().coldEnoughToSnow(h.blockPosition()) ? Caste.FROZEN_XENO : h.level().getBiome(h.blockPosition()).is(net.minecraft.tags.BiomeTags.IS_JUNGLE) ? Caste.JUNGLE_XENO : Caste.HULK_XENO;
            if (h instanceof net.minecraft.world.entity.monster.WitherSkeleton) return Caste.WITHER_XENO;
            if (h instanceof net.minecraft.world.entity.monster.AbstractSkeleton) return Caste.BONE_XENO;
            if (h instanceof net.minecraft.world.entity.monster.Creeper) return Caste.BLAST_XENO;
            if (h instanceof net.minecraft.world.entity.monster.EnderMan) return Caste.VOID_XENO;
            if (h instanceof net.minecraft.world.entity.animal.SnowGolem) return Caste.FROST_XENO;
            if (h instanceof net.minecraft.world.entity.monster.Blaze) return Caste.BLAZE_XENO;
            if (h instanceof net.minecraft.world.entity.monster.Shulker) return Caste.SHULKER_XENO;
            if (h instanceof net.minecraft.world.entity.monster.hoglin.Hoglin) return Caste.HOG_XENO;
        }
        if (h instanceof net.minecraft.world.entity.animal.Cow) return Caste.BULL_ALIEN;
        if (h instanceof net.minecraft.world.entity.animal.Ocelot || h instanceof net.minecraft.world.entity.animal.Cat) return Caste.PANTHER;
        if (h instanceof net.minecraft.world.entity.animal.goat.Goat) return Caste.GOAT;
        if (h instanceof net.minecraft.world.entity.ambient.Bat) return Caste.BAT;
        if (h instanceof net.minecraft.world.entity.animal.PolarBear) return Caste.WINTERBEAST;
        if (h instanceof Wolf) return h.getRandom().nextInt(8) == 0 ? Caste.DOG_QUEEN : Caste.RUNNER;   // a dog-born queen is rare
        if (h instanceof net.minecraft.world.entity.animal.horse.AbstractHorse || h instanceof net.minecraft.world.entity.animal.Pig || h instanceof net.minecraft.world.entity.animal.Sheep) return Caste.RUNNER;
        return h.getMaxHealth() >= 60 ? Caste.PRAETORIAN : Caste.DRONE;
    }
}
