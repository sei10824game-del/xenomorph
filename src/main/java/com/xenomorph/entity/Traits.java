package com.xenomorph.entity;

import com.xenomorph.XenoConfig;
import com.xenomorph.XenomorphMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** What each caste alone can do. Every caste owns a different set of traits (see TABLE); XenoEntity calls in from tick, strike, hurt, kill and death. Texts: lang keys trait.xenomorph.&lt;caste&gt;. */
public final class Traits {
    public enum T {
        // hunting
        BACKSTAB, CAMO, SHIMMER, DARK_VEIL, PHASE, BLUR, SILENT, BLOOD_SCENT, ECHO, BLIND, GAZE, TELEPATHY, SONAR, SONIC, DEAFEN, FEAR, CHEST_BEAT,
        // striking
        MOMENTUM, SHRED, WOUNDED_FURY, NEUROTOXIN, VENOM, STING, PARALYZE, STUN, SHIELD_BREAKER, BLEED, MAUL, CONSTRICT, DISARM, BLOOD_FRENZY, HARVEST, BIG_GAME, FAST_IMPLANT, GORE, GOO, WITHER_TOUCH, DESICCATE, FROSTBITE, DRAIN, LIFESTEAL, MARK, SHIFT, BEHEAD, HIVE_WAR,
        // moving
        SPRING, CHAIN_CHARGE, WRECKER, UNSTOPPABLE, RELENTLESS, BURROW, KEEP_RANGE, SKITTISH, FLIGHT, AMPHIBIOUS, AQUA_POWER, WALL_SPIT,
        // enduring
        FRONT_PLATE, GUNPROOF, BULLETPROOF, THICK_HIDE, HEAT_HIDE, FIRE_WEAK, FREEZE_WEAK, BLUNT_WEAK, FRAIL, ADAPT, HARDSHELL, PLATES, FOSSIL, ENERGY_SHIELD, CUNNING, PARRY, COUNTER, WING_GUST, SHOCKWAVE, THORNS, SPLINTER, ACID_NOVA, CRYO_BLOOD, POTENT_BLOOD, MILD_BLOOD, STATIC, NIGHT_POWER, PHOTOSYNTHESIS,
        // hive
        MEND, RESIN_HEAL, RESIN_ROOT, PACK_BOND, BODYGUARD, OATH, BROOD_RAGE, ROYAL_JELLY, HIVE_MIGHT, RALLY, PACK_HOWL, LEADER, SQUAD, DOMINION, VENGEANCE, MARTYR, QUICK_STUDY, BLOODLUST, TROPHY, COOLDOWN_RESET, ASSIMILATE, OVOMORPH, ALOOF, CURIOUS, SCAVENGER, LITTER, MOLT, GROW,
        // dying
        BROODPOUCH, LAUNCH_SPINES, SYMBIONT, SPORE_BURST, BIG_BLAST, CHAIN_BURST, ACID_GROWTH, FUSE, SPLIT, LIVE_BIRTH, PARASITE_REVIVE, RISE, REASSEMBLE, ENDOSKELETON,
        // leaving a mark on the ground
        ACID_POOL, HOMING, BLIGHT_TRAIL, HEAT_AURA, RADIATION, QUAKE,
        // mutant lineage, implemented in XenoEntity itself
        BLINK, SHIELD_LAYERS, SHELL, ENRAGE, BLAST_FED, ICE_BODY, PHEROMONE
    }
    private static final EnumMap<Caste, EnumSet<T>> TABLE = new EnumMap<>(Caste.class);
    private static void put(Caste c, T first, T... rest) { TABLE.put(c, EnumSet.of(first, rest)); }
    static {
        put(Caste.DRONE, T.BACKSTAB, T.MEND);                        put(Caste.WARRIOR, T.RESIN_HEAL, T.PACK_BOND);              put(Caste.PRAETORIAN, T.BODYGUARD);
        put(Caste.QUEEN, T.BROOD_RAGE);                              put(Caste.RUNNER, T.MOMENTUM, T.BLUR);                      put(Caste.CRUSHER, T.FRONT_PLATE, T.WRECKER);
        put(Caste.SPITTER, T.ACID_POOL, T.KEEP_RANGE);               put(Caste.RAVAGER, T.SHRED, T.WOUNDED_FURY);                put(Caste.LURKER, T.CAMO, T.BACKSTAB);
        put(Caste.SENTINEL, T.NEUROTOXIN);                           put(Caste.CARRIER, T.BROODPOUCH);                           put(Caste.PREDALIEN, T.TROPHY, T.HEAT_HIDE);
        put(Caste.NEOMORPH, T.SPORE_BURST, T.BLOOD_FRENZY);          put(Caste.NEWBORN, T.CURIOUS);                              put(Caste.DEACON, T.DISARM, T.MILD_BLOOD);
        put(Caste.BOILER, T.BLIND, T.BIG_BLAST, T.FRAIL);            put(Caste.PROTOMORPH, T.BLOOD_SCENT, T.FAST_IMPLANT);       put(Caste.STALKER, T.GAZE);
        put(Caste.MATRIARCH, T.ADAPT, T.ROYAL_JELLY);                put(Caste.EMPRESS, T.HIVE_MIGHT);                           put(Caste.QUEEN_MOTHER, T.TELEPATHY);
        put(Caste.KING, T.ALOOF, T.WRECKER);                         put(Caste.CHARGER, T.CHAIN_CHARGE, T.MOMENTUM);             put(Caste.BRUTE, T.UNSTOPPABLE, T.WRECKER);
        put(Caste.PATHOGEN_RUNNER, T.GOO, T.SHRED);                  put(Caste.PATHOGEN_BLIGHT, T.GOO, T.BLIGHT_TRAIL);          put(Caste.PATHOGEN_BRUTE, T.STUN);
        put(Caste.PATHOGEN_DRONE, T.GOO, T.HIVE_WAR);                put(Caste.PATHOGEN_STALKER, T.SHIMMER, T.MAUL);             put(Caste.PATHOGEN_POPPER, T.LITTER, T.FUSE, T.CHAIN_BURST); put(Caste.PATHOGEN_HUSK, T.GOO, T.PACK_BOND);
        put(Caste.PATHOGEN_QUEEN, T.GUNPROOF, T.THORNS);             put(Caste.BURSTER, T.CHAIN_BURST, T.ACID_GROWTH);           put(Caste.PROWLER, T.MAUL);
        put(Caste.BULL_ALIEN, T.MOMENTUM, T.STING, T.FIRE_WEAK);     put(Caste.ARACHNID, T.SPRING, T.BACKSTAB);                  put(Caste.BERSERKER, T.UNSTOPPABLE, T.WOUNDED_FURY);
        put(Caste.RED_DRONE, T.BLOODLUST);                           put(Caste.RED_WARRIOR, T.VENGEANCE);                        put(Caste.RED_QUEEN_MOTHER, T.MARTYR, T.PHEROMONE);
        put(Caste.TRUE_KING, T.DOMINION, T.PHEROMONE);               put(Caste.CLONE_XENOMORPH, T.CUNNING);                      put(Caste.WHITE_HYBRID, T.MARK);
        put(Caste.WHITE_KING, T.RALLY);                              put(Caste.K_WARRIOR, T.HARDSHELL);                          put(Caste.K_FATALIS, T.UNSTOPPABLE, T.COOLDOWN_RESET);
        put(Caste.K_DRONE, T.POTENT_BLOOD);                          put(Caste.K_PRAETORIAN, T.SHOCKWAVE);                       put(Caste.K_QUEEN, T.ASSIMILATE);
        put(Caste.K_RUNNER, T.MOMENTUM, T.HIVE_WAR, T.BLOOD_SCENT);  put(Caste.K_RAVAGER, T.BEHEAD, T.RISE);                     put(Caste.K_CARRIER, T.LAUNCH_SPINES);
        put(Caste.CLONE_WARRIOR, T.QUICK_STUDY);                     put(Caste.CLONE_PRAETORIAN, T.POTENT_BLOOD, T.ACID_POOL);   put(Caste.CLONE_QUEEN, T.LIVE_BIRTH);
        put(Caste.WORKER, T.RESIN_ROOT, T.MEND);                     put(Caste.PALATINE, T.OATH);                                put(Caste.SMASHER, T.SHIELD_BREAKER, T.STUN);
        put(Caste.SPIKER, T.HOMING, T.GUNPROOF, T.BLUNT_WEAK);       put(Caste.WARDEN, T.ACID_NOVA);                             put(Caste.EXPLODER, T.FUSE);
        put(Caste.HARBINGER, T.RELENTLESS, T.MAUL);                  put(Caste.PREDALIEN_QUEEN, T.BIG_GAME, T.TROPHY);           put(Caste.SNATCHER, T.BLUR);
        put(Caste.PANTHER, T.SYMBIONT, T.SILENT);                    put(Caste.GOAT, T.SPRING, T.STUN);                          put(Caste.BAT, T.FLIGHT, T.ECHO);
        put(Caste.WINTERBEAST, T.FROSTBITE, T.FIRE_WEAK);            put(Caste.DOG_QUEEN, T.PACK_HOWL);                          put(Caste.REAPER, T.HARVEST);
        put(Caste.FLYING_QUEEN, T.WING_GUST, T.FLIGHT);              put(Caste.VAMPIRIC_QUEEN, T.LIFESTEAL, T.BLEED, T.NIGHT_POWER, T.FLIGHT); put(Caste.IRRADIATED, T.RADIATION, T.CRYO_BLOOD);
        put(Caste.SCORCHED, T.HEAT_AURA);                            put(Caste.TITAN, T.QUAKE, T.HARDSHELL);                     put(Caste.WRAITH, T.PHASE, T.WRECKER, T.FRAIL);
        put(Caste.ARMORED, T.PLATES);                                put(Caste.TUSKED, T.BLEED, T.MOMENTUM);                     put(Caste.IMP, T.MOLT, T.BACKSTAB);
        put(Caste.ALPHA, T.LEADER);                                  put(Caste.CRAWLER, T.WALL_SPIT, T.ACID_POOL);               put(Caste.BIOMORPH, T.DRAIN, T.RADIATION);
        put(Caste.SIREN, T.DEAFEN, T.KEEP_RANGE);                    put(Caste.SEVEN, T.SQUAD);                                  put(Caste.THRASHER, T.FEAR);
        put(Caste.ULTRAMORPH, T.GROW);                               put(Caste.BIODRONE, T.OVOMORPH);                            put(Caste.INFECTOID, T.SCAVENGER);
        put(Caste.SYMBIOTIC, T.PARASITE_REVIVE);                     put(Caste.BELLYBURSTER, T.LITTER, T.PACK_BOND);             put(Caste.BLOODBURSTER, T.BLEED, T.BLOOD_SCENT);
        put(Caste.GOREBURSTER, T.GORE);                              put(Caste.HULK_XENO, T.RISE);                               put(Caste.BONE_XENO, T.SPLINTER);
        put(Caste.BLAST_XENO, T.BLAST_FED, T.STATIC);                put(Caste.VOID_XENO, T.BLINK);                              put(Caste.FROST_XENO, T.ICE_BODY, T.FROSTBITE);
        put(Caste.WITHER_XENO, T.WITHER_TOUCH);                      put(Caste.BLAZE_XENO, T.SHIELD_LAYERS);                     put(Caste.SHULKER_XENO, T.SHELL);
        put(Caste.HUSK_XENO, T.DESICCATE);                           put(Caste.HOG_XENO, T.ENRAGE);                              put(Caste.FROZEN_XENO, T.CRYO_BLOOD, T.FROSTBITE);
        put(Caste.CHIMERA_QUEEN, T.SHIFT);                           put(Caste.JUNGLE_XENO, T.PHOTOSYNTHESIS);                   put(Caste.GORILLA_XENO, T.CHEST_BEAT);
        put(Caste.RHINO_XENO, T.BULLETPROOF, T.FREEZE_WEAK);         put(Caste.CROCODILE_XENO, T.THICK_HIDE, T.AQUA_POWER);      put(Caste.SCORPION_XENO, T.PARALYZE, T.THORNS);
        put(Caste.SNAKE_XENO, T.CONSTRICT, T.VENOM);                 put(Caste.MANTIS_XENO, T.CAMO, T.BLEED, T.FRAIL);           put(Caste.SAURIAN_XENO, T.COUNTER);
        put(Caste.LIONWORM_XENO, T.BURROW, T.BLOOD_SCENT);           put(Caste.JOCKEY_XENO, T.FOSSIL);                           put(Caste.DOLPHIN_XENO, T.SONAR);
        put(Caste.SHARK_XENO, T.BLOOD_FRENZY, T.BLOOD_SCENT);        put(Caste.BELUGA_XENO, T.SONIC);                            put(Caste.SWIMMER_XENO, T.AMPHIBIOUS);
        put(Caste.GIANT_BURSTER, T.BURROW);                          put(Caste.MULTIBURSTER, T.SPLIT);                           put(Caste.BODYBURSTER, T.SPLIT, T.BIG_BLAST);
        put(Caste.QUEEN_BURSTER, T.MOLT);                            put(Caste.ABOMINATION, T.SPRING, T.GUNPROOF);               put(Caste.LARVA, T.MOLT, T.SKITTISH);
        put(Caste.EARTH_XENO, T.ECHO, T.BACKSTAB);                   put(Caste.NECROMORPH_XENO, T.REASSEMBLE);                   put(Caste.TERMINATOR_XENO, T.ENDOSKELETON);
        put(Caste.XENOBORG, T.ENERGY_SHIELD, T.HOMING);              put(Caste.TARKATAN_XENO, T.PARRY);                          put(Caste.PHANTOM_XENO, T.DARK_VEIL, T.PHASE);
        put(Caste.GODZILLAMORPH, T.QUAKE, T.THICK_HIDE);
    }
    public static Set<T> of(Caste c) { return TABLE.getOrDefault(c, EnumSet.noneOf(T.class)); }

    private final XenoEntity x;
    private final RandomSource rnd;
    private final EnumMap<T, Integer> cool = new EnumMap<>(T.class);
    public int trophies, age;                                  // kept in the save
    private int rage, rageT, still, bump, chase, recoil, recoilT, dig, coil, maul, fuse, lull, quiet, hiveN, beat;
    private boolean spent, litter, oath, rearm;
    private double run;                                        // running speed of the last moment, blocks per tick
    private String lastKind = ""; private int adapted;
    private LivingEntity grip; private int blindTo = -1; private Vec3 blindAt = Vec3.ZERO, spot = Vec3.ZERO;

    Traits(XenoEntity x) { this.x = x; rnd = x.getRandom(); }

    public boolean has(T k) { return x.caste != null && XenoConfig.SIGNATURES.get() && of(x.caste).contains(k); }
    /** Has the trait and it is off cooldown; starts the cooldown. */
    private boolean use(T k, int ticks) { if (!has(k) || x.tickCount < cool.getOrDefault(k, 0)) return false; cool.put(k, x.tickCount + ticks); return true; }
    private boolean every(int n) { return (x.tickCount + x.getId()) % n == 0; }

    // ------------------------------------------------------------------ helpers
    private ServerLevel sl() { return (ServerLevel) x.level(); }
    private void fx(ParticleOptions p, int n, double spread) { sl().sendParticles(p, x.getX(), x.getY() + x.getBbHeight() * 0.6, x.getZ(), n, spread * x.getBbWidth(), 0.35 * x.getBbHeight(), spread * x.getBbWidth(), 0.03); }
    private void on(LivingEntity e, ParticleOptions p, int n) { sl().sendParticles(p, e.getX(), e.getY() + e.getBbHeight() * 0.6, e.getZ(), n, 0.25, 0.3, 0.25, 0.05); }
    private void ring(ParticleOptions p, double r) { for (int i = 0; i < 28; i++) { double a = i * Math.PI / 14; sl().sendParticles(p, x.getX() + Math.cos(a) * r, x.getY() + 0.3, x.getZ() + Math.sin(a) * r, 1, 0, 0.05, 0, 0.01); } }
    private void say(SoundEvent s, float v, float p) { x.playSound(s, v, p); }
    private static void eff(LivingEntity e, MobEffect m, int ticks, int amp) { e.addEffect(new MobEffectInstance(m, ticks, amp)); }
    private void self(MobEffect m, int ticks, int amp) { x.addEffect(new MobEffectInstance(m, ticks, amp, false, false)); }
    /** Extra damage on top of the blow that just landed (the hit cooldown would swallow it otherwise). */
    private void extra(LivingEntity e, float dmg) { if (!e.isAlive()) return; e.invulnerableTime = 0; e.hurt(x.damageSources().indirectMagic(x, x), dmg); }
    private void burn(LivingEntity e, float dmg) { e.invulnerableTime = 0; x.acidBurn(e, dmg); }
    private static Vec3 flat(Vec3 v) { v = v.multiply(1, 0, 1); return v.lengthSqr() < 1e-6 ? Vec3.ZERO : v.normalize(); }
    private Vec3 to(LivingEntity e) { return flat(e.position().subtract(x.position())); }
    private void shove(LivingEntity e, double k, double up) { Vec3 d = to(e); e.push(d.x * k, up, d.z * k); e.hurtMarked = true; }
    private static boolean melee(DamageSource s) { return s.getDirectEntity() instanceof LivingEntity && !s.is(DamageTypeTags.IS_PROJECTILE) && !s.is(DamageTypeTags.IS_EXPLOSION); }
    /** Whoever this xeno would fight: no bystanders, no creative players, no wildlife unless it is the current prey. */
    private List<LivingEntity> foes(double r) {
        return x.level().getEntitiesOfClass(LivingEntity.class, x.getBoundingBox().inflate(r), e -> e != x && e.isAlive() && !x.friendly(e) && e.distanceTo(x) <= r + e.getBbWidth() && !(e instanceof Player p && (p.isCreative() || p.isSpectator()))
                && (e == x.getTarget() || x.canAttack(e) && (e instanceof Player || e instanceof AbstractVillager || e instanceof IronGolem || e instanceof Enemy || XenoEntity.faction(e) != 0)));
    }
    private List<XenoEntity> kin(double r) { return x.level().getEntitiesOfClass(XenoEntity.class, x.getBoundingBox().inflate(r), o -> o != x && o.isAlive() && x.friendly(o)); }
    private static boolean wounded(LivingEntity e, float k) { return e.getHealth() < e.getMaxHealth() * k || e.hasEffect(XenomorphMod.BLEEDING.get()); }
    private static void bleed(LivingEntity e, int ticks) { var b = e.getEffect(XenomorphMod.BLEEDING.get()); eff(e, XenomorphMod.BLEEDING.get(), ticks, b == null ? 0 : Math.min(2, b.getAmplifier() + 1)); }
    private void cloud(Vec3 at, float r, int ticks, ParticleOptions p, MobEffectInstance... fx) {
        var c = new AreaEffectCloud(sl(), at.x, at.y, at.z); c.setOwner(x); c.setRadius(r); c.setDuration(ticks); c.setWaitTime(4); c.setParticle(p); for (var f : fx) c.addEffect(f); sl().addFreshEntity(c);
    }
    private static MobEffectInstance mei(MobEffect m, int t, int a) { return new MobEffectInstance(m, t, a); }
    private XenoEntity spawn(Caste c, Vec3 at) {
        XenoEntity m = XenomorphMod.XENOS.get(c).get().create(sl()); if (m == null) return null;
        m.moveTo(at.x, at.y, at.z, rnd.nextFloat() * 360, 0); m.owner = x.owner; if (x.isPersistenceRequired()) m.setPersistenceRequired(); m.tr.litter = true; sl().addFreshEntity(m); return m;
    }
    /** Facehuggers a K-Carrier holds on its launching spines (= SIG). */
    static final int SPINES = 6;
    /** False when the attack needs something this body has run out of. */
    boolean allows(Attack a) { return a != Attack.FACE_TOSS || !has(T.LAUNCH_SPINES) || x.sig() > 0; }
    private void hugger(LivingEntity at) {
        if (x.level().getEntitiesOfClass(FacehuggerEntity.class, x.getBoundingBox().inflate(16)).size() >= 8) return;
        FacehuggerEntity f = XenomorphMod.FACEHUGGER.get().create(sl()); if (f == null) return;
        f.setVariant(x.huggerKind()); f.moveTo(x.getX(), x.getY() + x.getBbHeight() * 0.6, x.getZ(), rnd.nextFloat() * 360, 0);
        Vec3 d = at != null ? to(at).scale(0.7) : new Vec3(rnd.nextDouble() - 0.5, 0, rnd.nextDouble() - 0.5);
        f.setDeltaMovement(d.x, 0.45, d.z); if (at != null) { f.leapNow(); f.setTarget(at); } sl().addFreshEntity(f);
    }
    private boolean griefing() { return XenoConfig.SMASH_WALLS.get() && x.level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING); }

    // ------------------------------------------------------------------ perception
    /** False for prey this caste does not notice or does not care about. */
    boolean notices(LivingEntity e) {
        boolean angry = x.getLastHurtByMob() == e;
        if (has(T.ALOOF) && !angry && (e instanceof Player || e instanceof AbstractVillager) && x.distanceToSqr(e) > 49) return false;                         // humans are beneath a king until they come close
        if (has(T.CURIOUS) && !angry && e instanceof Player p && p.isShiftKeyDown()) return false;                                                            // takes a crouching human for its mother
        if (has(T.BLIND) && !angry && x.distanceToSqr(e) > 6 && (e.isShiftKeyDown() || e.getId() == blindTo && e.position().distanceToSqr(blindAt) < 0.3)) return false;   // no eyes: feels only movement
        return true;
    }

    // ------------------------------------------------------------------ every tick (server)
    void tick() {
        if (!spent && x.cloneTicks == 0) { if (has(T.PLATES)) { x.setSig(5); spent = true; } if (has(T.ENERGY_SHIELD)) { x.setSig(60); spent = true; } if (has(T.LAUNCH_SPINES)) { x.setSig(SPINES); spent = true; } }
        if (x.isNoAi() || x.cloneTicks > 0 || !x.isAlive() || !XenoConfig.SIGNATURES.get()) return;
        LivingEntity p = x.getTarget(); if (p != null && !p.isAlive()) p = null;
        boolean idle = x.attack() == Attack.NONE; double v = Math.hypot(x.getX() - x.xo, x.getZ() - x.zo), d = p == null ? 1e9 : x.distanceTo(p);
        run = Math.max(run * 0.9, v); still = v < 0.02 && idle ? still + 1 : 0; age++; quiet++; if (rageT > 0 && --rageT == 0) rage = 0; if (recoilT > 0 && --recoilT == 0) recoil = 0;
        if (has(T.CHEST_BEAT)) { if (beat > 0) beat--; if (beat == 0 && x.sig() != 0) x.setSig(0); }
        hunting(p, d, idle, v); moving(p, d, idle, v); enduring(p); hive(p, d, idle);
        if (has(T.ENDOSKELETON) && x.sig() == 1 && every(6)) fx(ParticleTypes.ELECTRIC_SPARK, 2, 0.4);
    }
    private void hunting(LivingEntity p, double d, boolean idle, double v) {
        if (has(T.CAMO) && still > 40 && quiet > 60 && every(5)) { if (!x.isInvisible()) { say(SoundEvents.ILLUSIONER_MIRROR_MOVE, 0.4f, 0.7f); fx(ParticleTypes.SMOKE, 6, 0.4); } self(MobEffects.INVISIBILITY, 25, 0); }
        if (has(T.SHIMMER) && quiet > 50 && (idle || x.isInvisible()) && every(5)) {                                // guanine crystals in the hide: unseen even on the move, but for a glint
            if (!x.isInvisible()) { say(SoundEvents.ILLUSIONER_MIRROR_MOVE, 0.4f, 1.4f); fx(ParticleTypes.END_ROD, 4, 0.4); } else if (every(20)) { fx(ParticleTypes.WAX_OFF, 1, 0.4); if (d < 8) say(SoundEvents.WOLF_GROWL, 0.5f, 0.5f); }
            self(MobEffects.INVISIBILITY, 25, 0);
        }
        if (has(T.DARK_VEIL) && idle && quiet > 40 && every(5) && x.level().getMaxLocalRawBrightness(x.blockPosition()) <= 6) self(MobEffects.INVISIBILITY, 25, 0);
        if (has(T.BLOOD_SCENT) && p == null && every(40)) {                                                        // follows the wounded, walls or not
            LivingEntity w = null; double b = 1e9; for (LivingEntity e : foes(40)) if (wounded(e, 0.7f) && x.distanceToSqr(e) < b) { b = x.distanceToSqr(e); w = e; }
            if (w != null) { x.raid(w); say(XenomorphMod.HISS.get(), 1.4f, 0.7f); fx(new DustParticleOptions(new org.joml.Vector3f(0.6f, 0, 0), 1f), 10, 0.5); }
        }
        if (has(T.ECHO) && every(p == null ? 100 : 200)) {                                                          // clicks, listens, tells the hive
            say(SoundEvents.SCULK_CLICKING, 1.6f, 1.6f); ring(ParticleTypes.SCULK_CHARGE_POP, 2.5);
            LivingEntity w = p; double b = 1e9; if (w == null) for (LivingEntity e : foes(28)) if (!e.isShiftKeyDown() && x.distanceToSqr(e) < b) { b = x.distanceToSqr(e); w = e; }
            if (w != null) { eff(w, MobEffects.GLOWING, 60, 0); if (p == null) x.raid(w); for (XenoEntity o : kin(24)) if (o.getTarget() == null && o.canAttack(w)) o.raid(w); }
        }
        if (has(T.BLIND)) {
            if (p != null && every(20)) {
                if (p.getId() != blindTo || p.position().distanceToSqr(blindAt) > 0.3) { blindTo = p.getId(); blindAt = p.position(); lull = 0; }
                else if (++lull >= 3 && d > 3 && x.getLastHurtByMob() != p) { x.setTarget(null); lull = 0; say(XenomorphMod.HISS.get(), 1f, 0.6f); }           // stand still for three seconds and it loses you
            }
        }
        if (has(T.GAZE) && every(10)) for (LivingEntity e : foes(14)) if (e.getLookAngle().dot(x.getEyePosition().subtract(e.getEyePosition()).normalize()) > 0.95 && e.hasLineOfSight(x)) {
            eff(e, MobEffects.MOVEMENT_SLOWDOWN, 30, 2); eff(e, MobEffects.DIG_SLOWDOWN, 30, 1); on(e, ParticleTypes.ENCHANT, 8); if (use(T.GAZE, 60)) say(SoundEvents.WARDEN_NEARBY_CLOSER, 1.5f, 0.7f);
        }
        if (p == null) return;
        if (d < 26 && use(T.TELEPATHY, 260)) {
            say(SoundEvents.WARDEN_SONIC_CHARGE, 2f, 1.5f); ring(ParticleTypes.SCULK_SOUL, 3); ring(ParticleTypes.SCULK_SOUL, 6);
            for (LivingEntity e : foes(26)) { eff(e, MobEffects.DARKNESS, 100, 0); eff(e, MobEffects.CONFUSION, 120, 0); eff(e, MobEffects.GLOWING, 160, 0); }
            for (XenoEntity o : kin(48)) if (o.getTarget() == null && o.canAttack(p)) o.raid(p);
        }
        if (d < 24 && use(T.SONAR, 170)) {
            say(SoundEvents.DOLPHIN_AMBIENT, 3f, 0.6f); ring(ParticleTypes.BUBBLE_POP, 2); ring(ParticleTypes.BUBBLE_POP, 5);
            for (LivingEntity e : foes(24)) { eff(e, MobEffects.GLOWING, 120, 0); if (e.isInWater() && x.distanceTo(e) < 10) { eff(e, MobEffects.MOVEMENT_SLOWDOWN, 40, 4); eff(e, MobEffects.CONFUSION, 80, 0); } }
        }
        if (d < 9 && use(T.SONIC, 130)) {
            say(SoundEvents.WARDEN_SONIC_BOOM, 2f, 1.5f); ring(ParticleTypes.CLOUD, 2); on(p, ParticleTypes.SONIC_BOOM, 1);
            for (LivingEntity e : foes(9)) { extra(e, x.caste.dmg * 0.4f); eff(e, MobEffects.CONFUSION, 100, 0); shove(e, 1.4, 0.35); }
        }
        if (d < 12 && use(T.DEAFEN, 180)) {
            say(XenomorphMod.SCREECH.get(), 4f, 2f); ring(ParticleTypes.CRIT, 3); lull = 60;
            for (LivingEntity e : foes(12)) { extra(e, 3); eff(e, MobEffects.CONFUSION, 120, 0); eff(e, MobEffects.WEAKNESS, 120, 0); if (e instanceof Mob m && m.getTarget() == x && !(m instanceof XenoEntity)) m.setTarget(null); }
        }
        if (has(T.DEAFEN) && lull > 0 && --lull % 5 == 0) for (LivingEntity e : foes(14)) if (e instanceof ServerPlayer s) s.connection.send(new net.minecraft.network.protocol.game.ClientboundStopSoundPacket(null, null));   // ears ringing: nothing else is heard
        if (beat > 0 && beat % 7 == 0) say(SoundEvents.WARDEN_HEARTBEAT, 3f, 1.1f);                       // fists on the chest
        if (d < 14 && use(T.FEAR, 220)) { say(SoundEvents.RAVAGER_ROAR, 3f, 0.5f); ring(ParticleTypes.POOF, 3); terrify(10); }
        if (d > 3 && d < 18 && use(T.CHEST_BEAT, 260)) {
            x.setSig(1); beat = 44; say(SoundEvents.WARDEN_HEARTBEAT, 3f, 0.7f); say(XenomorphMod.SCREECH.get(), 2.5f, 0.5f); ring(ParticleTypes.POOF, 2.5);
            self(MobEffects.DAMAGE_BOOST, 140, 1); self(MobEffects.DAMAGE_RESISTANCE, 140, 1); terrify(6);
        }
    }
    private void terrify(double r) {
        for (LivingEntity e : foes(r)) {
            eff(e, MobEffects.WEAKNESS, 120, 1); eff(e, MobEffects.MOVEMENT_SLOWDOWN, 40, 1);
            if (e instanceof PathfinderMob m && !(m instanceof XenoEntity) && m.getMaxHealth() < 100) { m.setTarget(null); Vec3 a = DefaultRandomPos.getPosAway(m, 16, 6, x.position()); if (a != null) m.getNavigation().moveTo(a.x, a.y, a.z, 1.5); }
        }
    }
    private void moving(LivingEntity p, double d, boolean idle, double v) {
        if (dig > 0) { burrowed(p); return; }
        if (has(T.QUAKE) && v > 0.04 && x.onGround() && every(26)) {
            say(SoundEvents.GENERIC_EXPLODE, 1.2f, 0.45f); double r = 2 + x.caste.scale; ring(new BlockParticleOption(ParticleTypes.BLOCK, x.getBlockStateOn()), r * 0.6);
            for (LivingEntity e : foes(r)) if (e.onGround()) { e.hurt(x.damageSources().mobAttack(x), x.caste.dmg * 0.12f); e.push(0, 0.32, 0); e.hurtMarked = true; }
        }
        if (has(T.BLIGHT_TRAIL) && v > 0.05 && every(24)) cloud(x.position(), 1.1f, 80, ParticleTypes.WARPED_SPORE, mei(MobEffects.WITHER, 50, 0), mei(MobEffects.HUNGER, 100, 1));
        if (has(T.HEAT_AURA) && every(10)) { fx(ParticleTypes.FLAME, 3, 0.5); fx(ParticleTypes.LAVA, 1, 0.3); for (LivingEntity e : foes(1.6)) if (!e.fireImmune()) e.setSecondsOnFire(4); }
        if (has(T.RADIATION) && every(20)) { fx(ParticleTypes.GLOW, 4, 0.7); for (LivingEntity e : foes(4)) { eff(e, MobEffects.POISON, 45, 0); eff(e, MobEffects.WEAKNESS, 60, 0); on(e, ParticleTypes.GLOW, 3); } }
        if (has(T.FROSTBITE) && every(20)) { fx(ParticleTypes.SNOWFLAKE, 4, 0.6); for (LivingEntity e : foes(3)) if (e.canFreeze()) e.setTicksFrozen(Math.min(300, e.getTicksFrozen() + 70)); }
        if (p == null) { chase = 0; bump = 0; return; }
        if (has(T.RELENTLESS)) { chase++; if (chase % 100 == 0) { self(MobEffects.MOVEMENT_SPEED, 120, Math.min(2, chase / 100 - 1)); fx(ParticleTypes.CLOUD, 5, 0.4); } }
        if (has(T.BLOOD_FRENZY) && every(20) && wounded(p, 0.5f)) { self(MobEffects.MOVEMENT_SPEED, 40, 1); fx(ParticleTypes.DAMAGE_INDICATOR, 2, 0.3); }
        if (rearm && idle) { rearm = false; x.lockout.remove(Attack.CHARGE); x.cooldown = Math.min(x.cooldown, 6); }
        if (has(T.KEEP_RANGE) && d < 5 && idle && x.onGround() && use(T.KEEP_RANGE, 90)) x.tac.flee(p, 26);
        if (has(T.SPRING) && idle && d > 6 && d < 18 && x.onGround() && x.move() == XenoTactics.Move.NONE && x.hasLineOfSight(p) && use(T.SPRING, 110)) {      // over the prey's head and down behind it
            Vec3 t = to(p); double k = (d + 2.5) * 0.068; x.getNavigation().stop(); x.tac.set(XenoTactics.Move.LEAP); x.setDeltaMovement(t.x * k, 0.72, t.z * k); x.setOnGround(false); x.hasImpulse = true;
            say(SoundEvents.GOAT_LONG_JUMP, 1.5f, 0.7f); fx(ParticleTypes.POOF, 8, 0.4);
        }
        if (has(T.WALL_SPIT) && (x.isClimbing() || x.isHanging() || x.getY() > p.getY() + 2.5) && idle && d < 22 && x.hasLineOfSight(p) && use(T.WALL_SPIT, 45)) { x.spitAt(p, 1.6f, 3f, false); say(SoundEvents.LLAMA_SPIT, 1.4f, 0.6f); }
        if (has(T.AMPHIBIOUS) && !x.isInWaterOrBubble() && x.onGround() && idle && every(12)) { Vec3 t = to(p); x.setDeltaMovement(t.x * 0.45, 0.32, t.z * 0.45); x.hasImpulse = true; x.setYRot((float) (Mth.atan2(t.z, t.x) * Mth.RAD_TO_DEG) - 90f); }
        if (has(T.WRECKER)) {
            bump = x.horizontalCollision && (idle || x.attack() == Attack.CHARGE) ? bump + 1 : Math.max(0, bump - 1);
            if (bump >= (x.attack() == Attack.CHARGE ? 2 : 14) && griefing()) { bump = 6; smash(p); }
        }
        if (has(T.BURROW) && idle && d > 8 && d < 30 && x.onGround() && !x.isInWater() && x.move() == XenoTactics.Move.NONE && use(T.BURROW, 300)) {
            dig = 32; spot = x.position(); x.getNavigation().stop(); self(MobEffects.INVISIBILITY, 34, 0); say(SoundEvents.WARDEN_DIG, 2f, 1f); fx(new BlockParticleOption(ParticleTypes.BLOCK, x.getBlockStateOn()), 60, 0.6);
        }
        if (has(T.FUSE)) {
            if (fuse == 0 && x.getHealth() < x.getMaxHealth() * 0.45f) { fuse = 70; self(MobEffects.MOVEMENT_SPEED, 80, 3); say(SoundEvents.CREEPER_PRIMED, 2f, 0.7f); }
            else if (fuse > 1) { fuse--; fx(ParticleTypes.SMALL_FLAME, 2, 0.3); if (fuse % 10 == 0) say(SoundEvents.CREEPER_PRIMED, 1f, 2f - fuse * 0.015f); if (idle && (d < 2.8 || fuse == 1)) { fuse = 1; x.startAttack(Attack.DETONATE); } }
        }
        if (maul > 0 && x.tickCount % 7 == 0) { maul--; if (grip != null && grip.isAlive() && x.distanceTo(grip) < 3.5) { grip.invulnerableTime = 0; if (grip.hurt(x.damageSources().mobAttack(x), x.caste.dmg * 0.35f)) { bleed(grip, 80); on(grip, ParticleTypes.DAMAGE_INDICATOR, 5); say(SoundEvents.WOLF_GROWL, 1f, 0.6f); } } else maul = 0; }
        if (coil > 0) { coil--; if (grip != null && grip.isAlive() && x.distanceTo(grip) < 4) { x.getNavigation().stop(); Vec3 g = grip.position().subtract(to(grip).scale(0.8)); x.setPos(x.position().lerp(g, 0.2)); if (coil % 10 == 0) { eff(grip, MobEffects.MOVEMENT_SLOWDOWN, 20, 5); extra(grip, x.caste.dmg * 0.25f); on(grip, ParticleTypes.CRIT, 6); say(SoundEvents.SLIME_BLOCK_PLACE, 1f, 0.5f); } } else coil = 0; }
    }
    /** Under ground: untouchable and unseen, then up through the floor beside the prey. */
    private void burrowed(LivingEntity p) {
        dig--; x.setDeltaMovement(Vec3.ZERO); x.getNavigation().stop(); BlockState floor = x.level().getBlockState(BlockPos.containing(spot.x, spot.y - 0.2, spot.z)); if (floor.isAir()) floor = Blocks.DIRT.defaultBlockState();
        if (p != null && dig > 6) { spot = spot.lerp(p.position(), 0.12); if (dig % 3 == 0) sl().sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, floor), spot.x, p.getY() + 0.1, spot.z, 12, 0.4, 0.05, 0.4, 0.05); }                                     // a furrow races toward it
        if (dig > 0) return;
        if (p != null) for (int i = 0; i < 16; i++) {
            Vec3 at = p.position().add((rnd.nextDouble() - 0.5) * 3.5, 0, (rnd.nextDouble() - 0.5) * 3.5);
            if (x.level().noCollision(x, x.getDimensions(x.getPose()).makeBoundingBox(at).deflate(0.05)) && !x.level().noCollision(x, new AABB(at.x - 0.3, at.y - 0.6, at.z - 0.3, at.x + 0.3, at.y - 0.05, at.z + 0.3))) { x.teleportTo(at.x, at.y, at.z); break; }
        }
        x.removeEffect(MobEffects.INVISIBILITY); say(SoundEvents.WARDEN_EMERGE, 2f, 1.3f); fx(new BlockParticleOption(ParticleTypes.BLOCK, floor), 80, 0.8);
        for (LivingEntity e : foes(3)) { e.hurt(x.damageSources().mobAttack(x), x.caste.dmg * 0.8f); e.push(0, 0.65, 0); e.hurtMarked = true; }
    }
    /** Shoulders its way through whatever is thin enough; never touches containers or resin. */
    private void smash(LivingEntity p) {
        Vec3 f = to(p); float limit = x.caste == Caste.KING ? 5.1f : 2.1f; int w = Math.max(0, Mth.ceil(x.getBbWidth() / 2 - 0.5)), n = 0;
        BlockPos c = BlockPos.containing(x.getX() + f.x * (x.getBbWidth() / 2 + 0.6), x.getY() + 0.1, x.getZ() + f.z * (x.getBbWidth() / 2 + 0.6));
        for (BlockPos q : BlockPos.betweenClosed(c.offset(-w, 0, -w), c.offset(w, Mth.ceil(x.getBbHeight()) - 1, w))) {
            BlockState s = x.level().getBlockState(q); float h = s.getDestroySpeed(x.level(), q);
            if (s.isAir() || h < 0 || h > limit || s.hasBlockEntity() || com.xenomorph.Resin.is(s) || n >= 12) continue;
            if (x.level().destroyBlock(q, true, x)) n++;
        }
        if (n > 0) { say(SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, 1.6f, 0.6f); fx(ParticleTypes.POOF, 10, 0.6); }
    }
    private void enduring(LivingEntity p) {
        if (has(T.LAUNCH_SPINES) && x.sig() < SPINES) {                                                              // free facehuggers of its strain climb aboard, the rest it grows itself
            if (every(300)) { x.setSig(x.sig() + 1); say(SoundEvents.SLIME_SQUISH_SMALL, 1f, 0.7f); }
            if (x.getTarget() == null && every(10)) for (FacehuggerEntity f : x.level().getEntitiesOfClass(FacehuggerEntity.class, x.getBoundingBox().inflate(10), f -> f.isAlive() && !f.isAttached() && f.getTarget() == null && XenoEntity.faction(f) == XenoEntity.faction(x))) {
                if (x.sig() < SPINES && f.distanceTo(x) < 1.5 + x.getBbWidth()) { f.discard(); x.setSig(x.sig() + 1); say(XenomorphMod.SKITTER.get(), 1f, 1.3f); } else f.getNavigation().moveTo(x, 1.4);
            }
        }
        if (has(T.PLATES)) { if (x.sig() < 5 && quiet > 160 && every(120)) { x.setSig(x.sig() + 1); say(SoundEvents.ARMOR_EQUIP_IRON, 1f, 0.6f); } }
        if (has(T.ENERGY_SHIELD)) { if (x.sig() < 60 && quiet > 100 && every(4)) { if (x.sig() == 0) say(SoundEvents.BEACON_ACTIVATE, 1f, 1.6f); x.setSig(x.sig() + 2); } }
        if (has(T.RESIN_HEAL) && every(20) && x.getHealth() < x.getMaxHealth() && nearResin()) { x.heal(1.5f); fx(ParticleTypes.HAPPY_VILLAGER, 3, 0.5); }
        if (has(T.PHOTOSYNTHESIS) && every(20) && x.getHealth() < x.getMaxHealth() && (x.level().isRainingAt(x.blockPosition().above()) || x.level().isDay() && x.level().canSeeSky(x.blockPosition().above()) || x.level().getBlockState(x.getOnPos()).is(Blocks.GRASS_BLOCK) || x.level().getBlockState(x.getOnPos()).is(Blocks.MOSS_BLOCK))) { x.heal(3f); fx(ParticleTypes.COMPOSTER, 6, 0.6); }
        if (has(T.NIGHT_POWER) && every(20)) { if (!sunlit()) { if (x.getHealth() < x.getMaxHealth()) x.heal(1f); } else fx(ParticleTypes.SMOKE, 5, 0.5); }
        if (has(T.FREEZE_WEAK) && x.getTicksFrozen() > 0 && every(10)) self(MobEffects.MOVEMENT_SLOWDOWN, 30, 2);
        if (has(T.SHIFT)) { if (every(180)) { x.setSig((x.sig() + 1) % 5); say(SoundEvents.ILLUSIONER_PREPARE_MIRROR, 2f, 0.5f); fx(aspect(), 40, 0.7); } if (every(6)) fx(aspect(), 3, 0.6); }
        if (has(T.SCAVENGER)) {
            x.setCanPickUpLoot(true);
            if (every(20)) { loot = null; if (!(x.getMainHandItem().getItem() instanceof TieredItem)) for (ItemEntity i : x.level().getEntitiesOfClass(ItemEntity.class, x.getBoundingBox().inflate(12), i -> i.getItem().getItem() instanceof SwordItem || i.getItem().getItem() instanceof DiggerItem)) { var way = x.getNavigation().createPath(i, 0); if (way != null && way.canReach()) { loot = i; break; } } }
            errand();
        }
        if (has(T.GROW)) { if (p != null && every(160) && x.sig() < 8) { x.setSig(x.sig() + 1); grown(); x.heal(x.getMaxHealth() * 0.06f); say(SoundEvents.BONE_BLOCK_BREAK, 2f, 0.5f); fx(ParticleTypes.ITEM_SLIME, 20, 0.6); } }
    }
    private ItemEntity loot;
    /** On its way to a weapon lying about: this comes before the hunt. */
    boolean errand() {
        if (loot == null || !loot.isAlive() || x.attack() != Attack.NONE) return false;
        if (x.getNavigation().isDone() || x.tickCount % 10 == 0) x.getNavigation().moveTo(loot, 1.35);
        return true;
    }
    private ParticleOptions aspect() { return switch (x.sig()) { case 0 -> ParticleTypes.FLAME; case 1 -> ParticleTypes.SNOWFLAKE; case 2 -> ParticleTypes.SOUL; case 3 -> new DustParticleOptions(new org.joml.Vector3f(0.7f, 0, 0), 1.4f); default -> ParticleTypes.PORTAL; }; }
    private boolean sunlit() { return x.level().isDay() && !x.level().isRaining() && x.level().canSeeSky(x.blockPosition().above()); }
    private boolean nearResin() { for (BlockPos q : BlockPos.betweenClosed(x.blockPosition().offset(-2, -1, -2), x.blockPosition().offset(2, 1, 2))) if (com.xenomorph.Resin.is(x.level().getBlockState(q))) return true; return false; }
    /** Body matching the stage: used by GROW (every stage +5% size, +6% health) and TROPHY (+3 health each). */
    void grown() {
        var a = x.getAttribute(Attributes.MAX_HEALTH); if (a == null) return;
        double base = x.caste.hp * XenoConfig.hp(); a.setBaseValue(base * (has(T.GROW) ? 1 + 0.06 * x.sig() : 1) + (has(T.TROPHY) ? 3 * trophies : 0)); x.refreshDimensions();
    }
    private void hive(LivingEntity p, double d, boolean idle) {
        if (has(T.LITTER) && age == 5 && !litter) { litter = true; for (int i = 0; i < 2; i++) spawn(x.caste, x.position().add(rnd.nextDouble() - 0.5, 0.1, rnd.nextDouble() - 0.5)); say(SoundEvents.SLIME_SQUISH, 1.2f, 1.2f); }
        if (has(T.MEND) && every(40)) { XenoEntity w = null; for (XenoEntity o : kin(7)) if (o.getHealth() < o.getMaxHealth() && (w == null || o.getHealth() / o.getMaxHealth() < w.getHealth() / w.getMaxHealth())) w = o; if (w != null) { w.heal(2.5f); on(w, ParticleTypes.HAPPY_VILLAGER, 5); on(w, ParticleTypes.FALLING_HONEY, 4); say(XenomorphMod.SKITTER.get(), 0.6f, 1.4f); } }
        if (has(T.HIVE_MIGHT) && every(40)) { hiveN = Math.min(10, kin(24).size()); if (hiveN > 0) fx(ParticleTypes.ENCHANT, 3 * hiveN, 0.6); }
        if (has(T.OATH) && every(40)) { oath = false; for (XenoEntity o : kin(32)) if (o.caste.attacks.contains(Attack.LAY)) oath = true; if (oath) fx(ParticleTypes.ENCHANT, 8, 0.5); }
        if (has(T.LEADER) && every(40)) for (XenoEntity o : kin(16)) if (o.caste.hp < 250) { eff(o, MobEffects.DAMAGE_BOOST, 60, 0); eff(o, MobEffects.DAMAGE_RESISTANCE, 60, 0); }
        if (has(T.DOMINION) && every(40)) for (XenoEntity o : x.level().getEntitiesOfClass(XenoEntity.class, x.getBoundingBox().inflate(20), o -> o != x && o.isAlive() && !x.friendly(o) && o.caste.hp < x.caste.hp)) { eff(o, MobEffects.WEAKNESS, 60, 1); eff(o, MobEffects.MOVEMENT_SLOWDOWN, 60, 1); on(o, ParticleTypes.SCULK_SOUL, 4); }
        if (has(T.MOLT)) { int need = x.caste == Caste.LARVA ? 2400 : x.caste == Caste.IMP ? 9600 : 6000, kills = x.caste == Caste.LARVA ? 1 : x.caste == Caste.IMP ? 2 : 3; if ((age > need || trophies >= kills) && idle && x.isAlive()) { molt(x.caste == Caste.LARVA ? Caste.DRONE : x.caste == Caste.IMP ? Caste.STALKER : Caste.QUEEN); return; } }
        if (has(T.CURIOUS) && p == null && every(50)) { Player q = x.level().getNearestPlayer(x, 14); if (q != null && q.isShiftKeyDown() && !q.isSpectator()) { x.getNavigation().moveTo(q, 0.8); x.getLookControl().setLookAt(q, 30, 30); say(XenomorphMod.HISS.get(), 1f, 0.5f); if (x.distanceTo(q) < 4) fx(ParticleTypes.HEART, 1, 0.3); } }
        if (has(T.ROYAL_JELLY) && every(160)) { boolean fed = false; for (XenoEntity o : kin(18)) if (o.getHealth() < o.getMaxHealth() * 0.9f) { eff(o, MobEffects.REGENERATION, 100, 1); eff(o, MobEffects.ABSORPTION, 300, 0); on(o, ParticleTypes.FALLING_HONEY, 12); fed = true; } if (fed) { say(SoundEvents.HONEY_BLOCK_BREAK, 1.5f, 0.7f); fx(ParticleTypes.FALLING_HONEY, 20, 0.6); } }
        if (p == null) return;
        if (use(T.RALLY, 280)) { say(XenomorphMod.SCREECH.get(), 3.5f, 0.75f); ring(ParticleTypes.END_ROD, 3); for (XenoEntity o : kin(24)) { eff(o, MobEffects.DAMAGE_RESISTANCE, 200, 1); eff(o, MobEffects.DAMAGE_BOOST, 200, 0); if (o.getTarget() == null && o.canAttack(p)) o.raid(p); } self(MobEffects.DAMAGE_RESISTANCE, 200, 0); }
        if (use(T.PACK_HOWL, 320)) {
            say(SoundEvents.WOLF_HOWL, 4f, 0.6f); ring(ParticleTypes.POOF, 2.5); int pack = 0;
            for (XenoEntity o : kin(48)) if (o.caste.stance == 0) { pack++; eff(o, MobEffects.MOVEMENT_SPEED, 240, 1); eff(o, MobEffects.DAMAGE_BOOST, 240, 0); if (o.canAttack(p)) o.raid(p); }
            if (pack < 2) { XenoEntity r = spawn(Caste.RUNNER, x.position().subtract(x.fwd().scale(2))); if (r != null) r.raid(p); }
        }
        if (has(T.SQUAD) && every(60)) for (XenoEntity o : kin(20)) if (o.getTarget() != p && o.canAttack(p)) { o.raid(p); on(o, ParticleTypes.NOTE, 1); }
    }
    /** Sheds its skin and stands up as the next stage. */
    public void molt(Caste next) {
        XenoEntity m = spawn(next, x.position()); if (m == null) return;
        m.setYRot(x.getYRot()); if (x.hasCustomName()) m.setCustomName(x.getCustomName()); m.setTarget(x.getTarget());
        say(SoundEvents.SLIME_SQUISH, 2f, 0.5f); say(XenomorphMod.SCREECH.get(), 1.5f, 1.3f); fx(ParticleTypes.ITEM_SLIME, 40, 0.6); fx(ParticleTypes.POOF, 12, 0.5); x.discard();
    }

    // ------------------------------------------------------------------ striking
    /** Damage multiplier of a blow about to land. */
    float edge(LivingEntity t) {
        float m = t.getPersistentData().getLong("XenoMark") > x.level().getGameTime() ? 1.25f : 1;            // marked by a White Hybrid: every xeno strikes true
        if (!XenoConfig.SIGNATURES.get()) return m;
        if (x.isInvisible() && (has(T.CAMO) || has(T.SHIMMER) || has(T.DARK_VEIL))) { m *= 1.6f; cut(t); }
        else if (has(T.BACKSTAB) && t.getLastHurtByMob() != x && flat(t.getLookAngle()).dot(flat(x.position().subtract(t.position()))) < 0.25) { m *= 1.7f; cut(t); }   // never saw it coming
        x.removeEffect(MobEffects.INVISIBILITY); if (has(T.SHIMMER)) quiet = 0;
        if (has(T.PACK_BOND)) m *= 1 + 0.08f * Math.min(5, x.level().getEntitiesOfClass(XenoEntity.class, x.getBoundingBox().inflate(10), o -> o != x && o.isAlive() && o.caste == x.caste).size());
        if (has(T.MOMENTUM)) m *= 1 + (float) Math.min(0.8, run * 2);
        if (has(T.WOUNDED_FURY)) m *= 1 + 0.6f * (1 - x.getHealth() / x.getMaxHealth());
        if (has(T.TROPHY)) m *= 1 + 0.05f * trophies;
        if (has(T.BLOOD_FRENZY) && wounded(t, 0.5f)) m *= 1.35f;
        if (has(T.HARVEST) && t.getHealth() < t.getMaxHealth() * 0.5f) { m *= 1.6f; if (x.level() instanceof ServerLevel) on(t, ParticleTypes.SOUL, 6); }
        if (has(T.HIVE_WAR) && XenoEntity.isXeno(t) && XenoEntity.faction(t) != XenoEntity.faction(x)) { m *= 1.6f; cut(t); }                                     // bred to wipe out the other strains
        if (has(T.BIG_GAME)) m *= 1 + Mth.clamp((t.getMaxHealth() - 20) / 160, 0, 0.5f);
        if (has(T.HIVE_MIGHT)) m *= 1 + 0.05f * hiveN;
        if (has(T.NIGHT_POWER)) m *= sunlit() ? 0.75f : 1.3f;
        if (has(T.AQUA_POWER) && x.isInWaterOrRain()) m *= 1.4f;
        if (has(T.GROW)) m *= 1 + 0.05f * x.sig();
        if (has(T.ENDOSKELETON) && x.sig() == 1) m *= 1.3f;
        if (has(T.SCAVENGER) && x.getMainHandItem().getItem() instanceof TieredItem) for (var a : x.getMainHandItem().getAttributeModifiers(EquipmentSlot.MAINHAND).get(Attributes.ATTACK_DAMAGE)) m *= 1 + (float) a.getAmount() / x.caste.dmg;
        return m * (1 + 0.15f * rage);
    }
    private void cut(LivingEntity t) { if (x.level() instanceof ServerLevel) { on(t, ParticleTypes.CRIT, 14); say(SoundEvents.PLAYER_ATTACK_CRIT, 1.4f, 0.7f); } }
    /** A blow landed. */
    void hit(LivingEntity t, float dmg) {
        if (!(x.level() instanceof ServerLevel) || !XenoConfig.SIGNATURES.get()) return;
        Attack a = x.attack(); quiet = 0;
        if (has(T.SHRED)) {
            if (t.getArmorValue() > 0) { extra(t, dmg * 0.3f); on(t, ParticleTypes.CRIT, 8); say(SoundEvents.ITEM_BREAK, 0.8f, 0.6f); }
            for (EquipmentSlot s : EquipmentSlot.values()) if (s.getType() == EquipmentSlot.Type.ARMOR && !t.getItemBySlot(s).isEmpty()) t.getItemBySlot(s).hurtAndBreak(5, t, e -> e.broadcastBreakEvent(s));
        }
        if (has(T.BEHEAD) && (a == Attack.DOUBLE_CLAW || a == Attack.BLADE_FLURRY || a == Attack.CLAW_L || a == Attack.CLAW_R) && t.isAlive() && t.getMaxHealth() <= 100 && t.getHealth() < t.getMaxHealth() * 0.3f) {     // takes no captives; bosses keep their heads
            on(t, new DustParticleOptions(new org.joml.Vector3f(0.6f, 0, 0), 1.6f), 30); say(SoundEvents.PLAYER_ATTACK_CRIT, 1.8f, 0.5f); say(SoundEvents.RAVAGER_ROAR, 1.2f, 1.2f); extra(t, t.getMaxHealth() * 20);
        }
        if (has(T.WOUNDED_FURY) && x.caste == Caste.RAVAGER && use(T.WOUNDED_FURY, 30)) say(SoundEvents.RAVAGER_ROAR, 1f, 1.3f);                                  // the Ravager's bark
        if (has(T.NEUROTOXIN)) { var s = t.getEffect(MobEffects.MOVEMENT_SLOWDOWN); int k = s == null ? 0 : Math.min(3, s.getAmplifier() + 1); eff(t, MobEffects.MOVEMENT_SLOWDOWN, 90, k); eff(t, MobEffects.DIG_SLOWDOWN, 90, k); if (k >= 2) eff(t, MobEffects.CONFUSION, 120, 0); on(t, ParticleTypes.WITCH, 6); }
        if (has(T.VENOM)) eff(t, MobEffects.POISON, 100, 1);
        if (has(T.STING) && a == Attack.TAIL_STAB) { eff(t, MobEffects.POISON, 120, 1); eff(t, MobEffects.WEAKNESS, 120, 0); on(t, ParticleTypes.WITCH, 8); }
        if (has(T.PARALYZE) && (a == Attack.TAIL_STAB || rnd.nextInt(5) == 0) && use(T.PARALYZE, 100)) { eff(t, MobEffects.MOVEMENT_SLOWDOWN, 50, 6); eff(t, MobEffects.DIG_SLOWDOWN, 50, 4); eff(t, MobEffects.POISON, 60, 0); on(t, ParticleTypes.WITCH, 16); say(SoundEvents.BEE_STING, 1.6f, 0.5f); }
        if (has(T.STUN) && use(T.STUN, 80)) { eff(t, MobEffects.MOVEMENT_SLOWDOWN, 28, 5); eff(t, MobEffects.WEAKNESS, 50, 1); eff(t, MobEffects.CONFUSION, 80, 0); on(t, ParticleTypes.ENCHANTED_HIT, 12); say(SoundEvents.ANVIL_LAND, 0.7f, 0.6f); }
        if (has(T.BLEED)) { bleed(t, 100); on(t, ParticleTypes.DAMAGE_INDICATOR, 3); }
        if (has(T.MAUL) && maul == 0 && (a == Attack.POUNCE || a == Attack.WALL_KICK || a == Attack.GRAB || a == Attack.DROP_STRIKE)) { maul = 3; grip = t; eff(t, MobEffects.MOVEMENT_SLOWDOWN, 30, 6); }
        if (has(T.CONSTRICT) && coil == 0 && t.getBbHeight() < 3 && use(T.CONSTRICT, 160)) { coil = 60; grip = t; eff(t, MobEffects.MOVEMENT_SLOWDOWN, 60, 5); }
        if (has(T.DISARM) && !t.getMainHandItem().isEmpty() && rnd.nextInt(5) == 0 && use(T.DISARM, 160)) { ItemStack w = t.getMainHandItem(); t.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY); ItemEntity i = t.spawnAtLocation(w, 1f); if (i != null) i.setPickUpDelay(30); on(t, ParticleTypes.CRIT, 10); say(SoundEvents.SHIELD_BREAK, 1f, 0.8f); }
        if (has(T.FAST_IMPLANT) && t.isAlive() && t.getHealth() < t.getMaxHealth() * 0.35f && !(t instanceof XenoEntity) && !t.hasEffect(XenomorphMod.EMBRYO.get()) && (t instanceof Player || t instanceof AbstractVillager)) { eff(t, XenomorphMod.EMBRYO.get(), 900, 0); on(t, ParticleTypes.ITEM_SLIME, 14); say(SoundEvents.SLIME_SQUISH, 1.6f, 0.4f); }
        if (has(T.GORE)) { eff(t, MobEffects.BLINDNESS, 30, 0); eff(t, MobEffects.MOVEMENT_SLOWDOWN, 50, 1); on(t, new DustParticleOptions(new org.joml.Vector3f(0.5f, 0, 0), 1.6f), 14); }
        if (has(T.GOO)) { eff(t, MobEffects.WITHER, 70, 0); eff(t, MobEffects.HUNGER, 200, 1); on(t, ParticleTypes.SQUID_INK, 5); }
        if (has(T.WITHER_TOUCH)) { eff(t, MobEffects.WITHER, 100, 1); x.heal(dmg * 0.15f); on(t, ParticleTypes.SOUL, 4); }
        if (has(T.DESICCATE)) { eff(t, MobEffects.HUNGER, 200, 2); eff(t, MobEffects.WEAKNESS, 100, 0); if (t instanceof Player p) p.causeFoodExhaustion(6f); x.heal(dmg * 0.1f); on(t, new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SAND.defaultBlockState()), 14); }
        if (has(T.FROSTBITE) && t.canFreeze()) { t.setTicksFrozen(Math.min(400, t.getTicksFrozen() + 220)); eff(t, MobEffects.MOVEMENT_SLOWDOWN, 60, 1); on(t, ParticleTypes.SNOWFLAKE, 12); }
        if (has(T.DRAIN)) { x.heal(dmg * 0.4f); if (t instanceof Player p) p.causeFoodExhaustion(4f); Vec3 s = x.position().add(0, x.getBbHeight() * 0.7, 0), e = t.position().add(0, t.getBbHeight() * 0.7, 0); for (int i = 0; i <= 8; i++) { Vec3 q = e.lerp(s, i / 8.0); sl().sendParticles(new DustParticleOptions(new org.joml.Vector3f(0.7f, 0.05f, 0.05f), 0.9f), q.x, q.y, q.z, 1, 0, 0, 0, 0); } }
        if (has(T.LIFESTEAL)) x.heal(dmg * 0.6f);
        if (has(T.HEAT_AURA)) t.setSecondsOnFire(5);
        if (has(T.RADIATION)) { eff(t, MobEffects.POISON, 100, 0); eff(t, MobEffects.WEAKNESS, 200, 0); }
        if (has(T.MARK)) { t.getPersistentData().putLong("XenoMark", x.level().getGameTime() + 160); eff(t, MobEffects.GLOWING, 160, 0); on(t, ParticleTypes.END_ROD, 6); }
        if (has(T.RESIN_ROOT)) { eff(t, MobEffects.MOVEMENT_SLOWDOWN, 60, 3); on(t, new BlockParticleOption(ParticleTypes.BLOCK, XenomorphMod.RESIN.get().defaultBlockState()), 16); say(SoundEvents.HONEY_BLOCK_PLACE, 1.2f, 0.6f); }
        if (has(T.CHAIN_CHARGE) && a == Attack.CHARGE) rearm = true;
        if (has(T.SKITTISH)) x.tac.flee(t, 30);
        if (has(T.SHIFT)) switch (x.sig()) {
            case 0 -> t.setSecondsOnFire(5); case 1 -> { if (t.canFreeze()) t.setTicksFrozen(320); eff(t, MobEffects.MOVEMENT_SLOWDOWN, 60, 2); }
            case 2 -> eff(t, MobEffects.WITHER, 100, 1); case 3 -> { bleed(t, 120); x.heal(dmg * 0.3f); } default -> { eff(t, MobEffects.LEVITATION, 25, 1); eff(t, MobEffects.CONFUSION, 80, 0); } }
    }
    /** The blow was caught on a shield. */
    void blocked(LivingEntity t, float dmg) {
        if (!has(T.SHIELD_BREAKER) || !(x.level() instanceof ServerLevel)) return;
        if (t instanceof Player p) p.disableShield(true); t.stopUsingItem(); extra(t, dmg * 0.5f); eff(t, MobEffects.MOVEMENT_SLOWDOWN, 30, 3); on(t, ParticleTypes.CRIT, 16); say(SoundEvents.SHIELD_BREAK, 1.6f, 0.7f);
    }
    /** Something died by this xeno's hand. */
    void kill(LivingEntity t) {
        if (!(x.level() instanceof ServerLevel) || x.cloneTicks > 0 || !XenoConfig.SIGNATURES.get()) return;
        if ((has(T.TROPHY) || has(T.MOLT)) && trophies < 10) { trophies++; if (has(T.TROPHY)) { grown(); x.heal(3); fx(ParticleTypes.ENCHANTED_HIT, 24, 0.6); say(SoundEvents.RAVAGER_CELEBRATE, 1.8f, 0.6f); } }
        if (has(T.HARVEST)) { x.heal(x.getMaxHealth() * 0.3f); fx(ParticleTypes.SOUL, 14, 0.5); say(SoundEvents.SOUL_ESCAPE, 2f, 0.7f); }
        if (has(T.COOLDOWN_RESET)) { x.lockout.clear(); x.cooldown = 0; x.heal(x.getMaxHealth() * 0.15f); fx(ParticleTypes.ENCHANTED_HIT, 20, 0.6); say(XenomorphMod.SCREECH.get(), 2f, 0.7f); }
        if (has(T.BLOODLUST)) {
            self(MobEffects.MOVEMENT_SPEED, 180, 2); self(MobEffects.DAMAGE_BOOST, 180, 1); fx(new DustParticleOptions(new org.joml.Vector3f(0.8f, 0, 0), 1.5f), 24, 0.6); say(XenomorphMod.SCREECH.get(), 1.8f, 1.2f);
            LivingEntity n = null; double b = 1e9; for (LivingEntity e : foes(20)) if (x.distanceToSqr(e) < b) { b = x.distanceToSqr(e); n = e; } if (n != null) x.setTarget(n);
        }
        if (has(T.ASSIMILATE) && t instanceof XenoEntity o && !o.caste.kSeries() && x.level().getEntitiesOfClass(XenoEntity.class, x.getBoundingBox().inflate(32), k -> k.caste.kSeries()).size() < 10) { spawn(Caste.K_DRONE, t.position()); on(t, ParticleTypes.ITEM_SLIME, 30); say(SoundEvents.SLIME_SQUISH, 2f, 0.4f); }
        if (has(T.OVOMORPH) && !XenoEntity.isXeno(t) && t.getBbWidth() < 1.2f && x.level().getEntitiesOfClass(XenoEggEntity.class, x.getBoundingBox().inflate(16)).size() < 5) { XenoEggEntity e = XenomorphMod.EGG.get().create(sl()); if (e != null) { e.moveTo(t.getX(), t.getY(), t.getZ(), 0, 0); sl().addFreshEntity(e); on(t, new BlockParticleOption(ParticleTypes.BLOCK, XenomorphMod.RESIN.get().defaultBlockState()), 30); say(SoundEvents.SLIME_SQUISH, 1.5f, 0.5f); } }
        if (has(T.GOO) && XenoEntity.faction(t) != 2 && t.getBbWidth() < 2 && (rnd.nextInt(3) == 0 || has(T.HIVE_WAR) && XenoEntity.isXeno(t)) && x.level().getEntitiesOfClass(XenoEntity.class, x.getBoundingBox().inflate(32), k -> k.caste != x.caste && XenoEntity.faction(k) == 2 || k.caste == goo(t)).size() < 8) { spawn(goo(t), t.position()); on(t, ParticleTypes.SQUID_INK, 30); say(SoundEvents.ZOMBIE_VILLAGER_CONVERTED, 1f, 0.6f); }
    }

    /** What the black goo makes of a body. */
    static Caste goo(LivingEntity t) {
        if (t instanceof XenoEntity o) return o.caste.weight() >= 1.3f ? Caste.PATHOGEN_BRUTE : o.caste.stance == 0 ? Caste.PATHOGEN_RUNNER : Caste.PATHOGEN_DRONE;
        if (t instanceof Player || t instanceof AbstractVillager || t instanceof net.minecraft.world.entity.monster.AbstractIllager || t instanceof net.minecraft.world.entity.monster.Witch || t instanceof net.minecraft.world.entity.monster.Zombie || t instanceof HunterEntity) return Caste.PATHOGEN_HUSK;
        return t.getBbWidth() < 0.65f ? t instanceof Enemy ? Caste.PATHOGEN_RUNNER : Caste.PATHOGEN_POPPER : t instanceof net.minecraft.world.entity.animal.Animal ? Caste.PATHOGEN_STALKER : Caste.PATHOGEN_RUNNER;
    }

    // ------------------------------------------------------------------ taking blows
    /** Incoming damage after this caste's defences; negative = nothing got through. */
    float absorb(DamageSource src, float amount) {
        if (x.cloneTicks > 0 || !XenoConfig.SIGNATURES.get() || src.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return amount;
        boolean shot = src.is(DamageTypeTags.IS_PROJECTILE), near = melee(src), fire = src.is(DamageTypeTags.IS_FIRE); LivingEntity by = src.getEntity() instanceof LivingEntity l && l != x ? l : null;
        if (dig > 0) return -1;
        Vec3 from = src.getSourcePosition(); double front = from == null ? 0 : flat(from.subtract(x.position())).dot(x.fwd());
        if (shot) {
            if (has(T.BULLETPROOF) || has(T.FRONT_PLATE) && front > 0.35) { spark(); return -1; }
            if (has(T.GUNPROOF)) { spark(); amount *= 0.35f; }
            if (has(T.BLUR) && run > 0.18 && rnd.nextFloat() < 0.4f) { fx(ParticleTypes.CLOUD, 6, 0.4); return -1; }
            if (has(T.CUNNING) && x.tickCount >= cool.getOrDefault(T.CUNNING, 0) && x.onGround() && by != null) { cool.put(T.CUNNING, x.tickCount + 140); if (!x.tac.dodge(to(by), false)) fx(ParticleTypes.CLOUD, 6, 0.4); say(XenomorphMod.HISS.get(), 1f, 1.4f); return -1; }
        }
        if (by != null && (near || shot) && has(T.PHASE) && x.attack() == Attack.NONE && rnd.nextFloat() < 0.35f) { self(MobEffects.INVISIBILITY, 14, 0); fx(ParticleTypes.SOUL, 10, 0.5); say(SoundEvents.PHANTOM_FLAP, 1.4f, 0.5f); return -1; }      // the blow goes straight through
        if (near && by != null && front > 0.2 && has(T.PARRY) && x.holding() == null && rnd.nextFloat() < 0.4f && use(T.PARRY, 24)) {
            say(SoundEvents.TRIDENT_HIT, 1.4f, 1.4f); fx(ParticleTypes.CRIT, 14, 0.5); if (x.attack() == Attack.NONE && x.distanceTo(by) < x.reach() + 1) { x.setTarget(by); x.startAttack(Attack.DOUBLE_CLAW); } by.invulnerableTime = 0; by.hurt(x.damageSources().mobAttack(x), x.caste.dmg * 0.4f); return -1;
        }
        if (amount >= 1 && has(T.PLATES) && x.sig() > 0 && (near || shot || src.is(DamageTypeTags.IS_EXPLOSION))) { x.setSig(x.sig() - 1); quiet = 0; say(SoundEvents.ANVIL_PLACE, 0.8f, 1.4f); fx(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.DEEPSLATE.defaultBlockState()), 24, 0.6); return -1; }
        if (has(T.ENERGY_SHIELD) && x.sig() > 0) { quiet = 0; int s = x.sig(); fx(ParticleTypes.ELECTRIC_SPARK, 20, 0.7); say(SoundEvents.AMETHYST_BLOCK_HIT, 1.5f, 0.6f); if (amount <= s) { x.setSig(s - Mth.ceil(amount)); return -1; } x.setSig(0); amount -= s; say(SoundEvents.BEACON_DEACTIVATE, 1.4f, 1.6f); }
        if (has(T.THICK_HIDE)) { float h = x.caste.hp >= 500 ? 6 : 3; if (amount <= h) { spark(); return -1; } amount -= h * 0.6f; }
        if (fire) { if (has(T.HEAT_HIDE)) amount *= 0.35f; if (has(T.FIRE_WEAK)) amount *= 2.5f; }
        if (has(T.FREEZE_WEAK) && (src.is(DamageTypeTags.IS_FREEZING) || x.getTicksFrozen() > 0)) { amount *= src.is(DamageTypeTags.IS_FREEZING) ? 6 : 1.8f; fx(ParticleTypes.SNOWFLAKE, 10, 0.5); }
        if (near && by != null && has(T.BLUNT_WEAK) && (by.getMainHandItem().getItem() instanceof DiggerItem || by instanceof IronGolem)) { amount *= 1.6f; say(SoundEvents.BONE_BLOCK_BREAK, 1f, 0.6f); }
        if (has(T.FRAIL)) amount *= 1.25f;
        if (has(T.NIGHT_POWER) && sunlit()) amount *= 1.25f;
        if (has(T.AQUA_POWER) && x.isInWaterOrRain()) amount *= 0.7f;
        if (has(T.ADAPT)) {
            String k = src.getMsgId() + (by == null ? "" : by.getMainHandItem().getItem().toString()); if (k.equals(lastKind)) adapted = Math.min(8, adapted + 1); else { adapted /= 2; lastKind = k; }
            if (adapted > 1) { amount *= 1 - 0.08f * adapted; fx(ParticleTypes.ENCHANT, 4 * adapted, 0.6); if (adapted == 4) say(SoundEvents.ARMOR_EQUIP_NETHERITE, 1.5f, 0.6f); }
        }
        if (has(T.HIVE_MIGHT)) amount *= 1 - 0.04f * hiveN;
        if (has(T.OATH) && oath) amount *= 0.65f;
        if (has(T.FOSSIL) && x.sig() == 0) { amount *= 0.5f; fx(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BONE_BLOCK.defaultBlockState()), 8, 0.5); }
        if (has(T.HARDSHELL) && amount > x.getMaxHealth() * 0.1f) { amount = x.getMaxHealth() * 0.1f; spark(); }
        if (by != null && amount > 1) amount = shared(src, amount);
        return amount;
    }
    private void spark() { if (x.level() instanceof ServerLevel) { fx(ParticleTypes.CRIT, 10, 0.5); say(SoundEvents.SHIELD_BLOCK, 1f, 1.3f); } }
    /** Bodyguards step into blows meant for their queen, Seven spreads hers over the squad. */
    private float shared(DamageSource src, float amount) {
        if (x.caste.attacks.contains(Attack.LAY)) for (XenoEntity g : kin(12)) if (g.tr.has(T.BODYGUARD) && g.getHealth() > g.getMaxHealth() * 0.2f) { g.hurt(x.damageSources().generic(), amount * 0.45f); g.tr.say(SoundEvents.SHIELD_BLOCK, 1f, 0.6f); on(g, ParticleTypes.CRIT, 8); return amount * 0.55f; }
        if (has(T.SQUAD)) { var k = kin(16); int n = Math.min(4, k.size()); if (n > 0) { for (int i = 0; i < n; i++) { k.get(i).hurt(x.damageSources().generic(), amount * 0.12f); on(k.get(i), ParticleTypes.NOTE, 1); } return amount * (1 - 0.12f * n); } }
        return amount;
    }
    /** Wounded, still standing. */
    void wounded(DamageSource src, float amount) {
        if (!(x.level() instanceof ServerLevel) || x.cloneTicks > 0 || !XenoConfig.SIGNATURES.get()) return;
        quiet = 0; still = 0; LivingEntity by = src.getEntity() instanceof LivingEntity l && l != x && !x.friendly(l) ? l : null; boolean near = melee(src) && by != null && x.distanceTo(by) < 5 + x.caste.scale; float left = x.getHealth() / x.getMaxHealth();
        if (has(T.CAMO) || has(T.SHIMMER) || has(T.DARK_VEIL)) x.removeEffect(MobEffects.INVISIBILITY);
        if (!x.isAlive()) return;
        if (left < 0.4f && by != null && use(T.SHIMMER, 500)) { quiet = 50; self(MobEffects.INVISIBILITY, 120, 0); self(MobEffects.REGENERATION, 120, 2); say(SoundEvents.ILLUSIONER_MIRROR_MOVE, 1f, 1.4f); fx(ParticleTypes.END_ROD, 14, 0.6); x.startAttack(Attack.NONE); x.tac.flee(by, 120); for (XenoEntity o : kin(24)) if (o.getTarget() == null && o.canAttack(by)) o.raid(by); }          // losing: cloaks, slips away to heal and comes back with the pack
        if (near) {
            if (has(T.THORNS)) { by.hurt(x.damageSources().thorns(x), 2 + amount * 0.25f); on(by, ParticleTypes.CRIT, 8); }
            if (has(T.CRYO_BLOOD)) { if (by.canFreeze()) by.setTicksFrozen(360); eff(by, MobEffects.MOVEMENT_SLOWDOWN, 80, 2); on(by, ParticleTypes.SNOWFLAKE, 16); say(SoundEvents.GLASS_BREAK, 0.8f, 1.6f); }
            if (has(T.HEAT_AURA)) by.setSecondsOnFire(4);
            if (has(T.STATIC)) { by.invulnerableTime = 0; by.hurt(x.damageSources().lightningBolt(), 3); on(by, ParticleTypes.ELECTRIC_SPARK, 20); say(SoundEvents.LIGHTNING_BOLT_IMPACT, 0.5f, 1.8f); }
            if (use(T.WING_GUST, 90)) { say(SoundEvents.ENDER_DRAGON_FLAP, 2.5f, 0.7f); ring(ParticleTypes.CLOUD, 2); for (LivingEntity e : foes(5)) shove(e, 1.6, 0.45); }
            if (has(T.COUNTER) && x.attack() == Attack.NONE && to(by).dot(x.fwd()) < 0.1 && use(T.COUNTER, 40)) { x.setTarget(by); x.startAttack(Attack.TAIL_SWEEP); }          // whoever steps behind it meets the tail
        }
        if (use(T.SPLINTER, 20)) { fx(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BONE_BLOCK.defaultBlockState()), 30, 0.7); say(SoundEvents.SKELETON_HURT, 1.5f, 0.5f); for (LivingEntity e : foes(3.2)) { extra(e, 3); bleed(e, 60); } }
        if (use(T.ACID_NOVA, 50)) { ring(ParticleTypes.ITEM_SLIME, 1.6); ring(ParticleTypes.ITEM_SLIME, 3); say(SoundEvents.LAVA_EXTINGUISH, 1.4f, 0.8f); for (LivingEntity e : foes(3.4)) { burn(e, 3); shove(e, 0.5, 0.15); } }
        if (has(T.SHOCKWAVE)) { recoilT = 60; if (++recoil >= 3 && use(T.SHOCKWAVE, 80)) { recoil = 0; say(SoundEvents.GENERIC_EXPLODE, 1.6f, 0.7f); ring(ParticleTypes.EXPLOSION, 2.2); for (LivingEntity e : foes(5)) { extra(e, x.caste.dmg * 0.4f); shove(e, 1.7, 0.5); } } }
        if (left < 0.85f && rnd.nextInt(3) == 0 && use(T.BROODPOUCH, 70)) { hugger(by); say(SoundEvents.SLIME_SQUISH, 1.4f, 0.7f); }
        if (has(T.SYMBIONT) && !spent && left < 0.5f) { spent = true; x.setSig(1); hugger(by); say(XenomorphMod.SCREECH.get(), 1f, 2f); fx(ParticleTypes.ITEM_SLIME, 14, 0.4); }
        if (has(T.FOSSIL) && x.sig() == 0 && left < 0.5f) { x.setSig(1); say(SoundEvents.TURTLE_EGG_CRACK, 3f, 0.5f); say(SoundEvents.BONE_BLOCK_BREAK, 2f, 0.5f); fx(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BONE_BLOCK.defaultBlockState()), 90, 0.8); self(MobEffects.MOVEMENT_SPEED, 1200, 1); self(MobEffects.DAMAGE_BOOST, 1200, 0); }
    }
    /** Strength of its blood: multiplier for every acid splash. */
    float blood() { return has(T.POTENT_BLOOD) ? 2 : has(T.MILD_BLOOD) ? 0.35f : 1; }
    float blast() { return has(T.BIG_BLAST) ? 1.5f : x.caste == Caste.PATHOGEN_POPPER ? 0.5f : 1; }

    // ------------------------------------------------------------------ dying
    /** Called as the killing blow lands. True: it gets up again. */
    boolean cheats(DamageSource src) {
        if (x.cloneTicks > 0 || src.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        boolean axe = melee(src) && src.getEntity() instanceof LivingEntity l && l.getMainHandItem().getItem() instanceof AxeItem, blast = src.is(DamageTypeTags.IS_EXPLOSION), fire = src.is(DamageTypeTags.IS_FIRE) || x.isOnFire();
        float hp = has(T.PARASITE_REVIVE) && x.sig() == 0 ? 0.4f : has(T.RISE) && x.sig() == 0 && !fire ? 0.5f : has(T.REASSEMBLE) && x.sig() < 2 && !axe && !blast ? 0.35f : has(T.ENDOSKELETON) && x.sig() == 0 && !blast ? 0.5f : 0;
        if (hp == 0) return false;
        x.setSig(x.sig() + 1); x.setHealth(x.getMaxHealth() * hp); x.drop(); x.invulnerableTime = 30; x.clearFire(); x.removeEffect(MobEffects.POISON); x.removeEffect(MobEffects.WITHER);
        ParticleOptions p = has(T.ENDOSKELETON) ? new BlockParticleOption(ParticleTypes.BLOCK, Blocks.IRON_BLOCK.defaultBlockState()) : has(T.REASSEMBLE) ? new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BONE_BLOCK.defaultBlockState()) : ParticleTypes.ITEM_SLIME;
        fx(p, 90, 0.8); fx(ParticleTypes.TOTEM_OF_UNDYING, 30, 0.5); say(has(T.ENDOSKELETON) ? SoundEvents.IRON_GOLEM_REPAIR : SoundEvents.ZOMBIE_VILLAGER_CURE, 2f, 0.5f); say(XenomorphMod.SCREECH.get(), 2.5f, 0.6f);
        self(MobEffects.MOVEMENT_SPEED, 200, 1); self(MobEffects.DAMAGE_BOOST, 200, 0); return true;
    }
    /** Dead for good. */
    void dead(DamageSource src) {
        if (!(x.level() instanceof ServerLevel) || x.cloneTicks > 0 || !XenoConfig.SIGNATURES.get()) return;
        LivingEntity by = src.getEntity() instanceof LivingEntity l && l != x ? l : null; Vec3 at = x.position();
        if (has(T.BROODPOUCH)) { int n = 3 + rnd.nextInt(3); for (int i = 0; i < n; i++) hugger(null); say(SoundEvents.SLIME_SQUISH, 2f, 0.5f); }
        if (has(T.LAUNCH_SPINES)) { for (int i = x.sig(); i > 0; i--) hugger(null); say(SoundEvents.SLIME_SQUISH, 2f, 0.5f); }
        if (has(T.SPORE_BURST)) { cloud(at, 3.5f, 160, ParticleTypes.SPORE_BLOSSOM_AIR, mei(MobEffects.POISON, 120, 1), mei(MobEffects.CONFUSION, 160, 0), mei(MobEffects.WEAKNESS, 200, 0)); fx(ParticleTypes.SPORE_BLOSSOM_AIR, 80, 1.5); say(SoundEvents.PUFFER_FISH_BLOW_OUT, 2f, 0.5f); }
        if (has(T.ACID_GROWTH)) for (int i = 0; i < 4; i++) cloud(at.add((rnd.nextDouble() - 0.5) * 6, 0, (rnd.nextDouble() - 0.5) * 6), 1.3f, 240, ParticleTypes.ITEM_SLIME, mei(MobEffects.POISON, 60, 1), mei(MobEffects.MOVEMENT_SLOWDOWN, 40, 1));
        if (has(T.GORE)) cloud(at, 2.8f, 200, new DustParticleOptions(new org.joml.Vector3f(0.45f, 0, 0), 1.6f), mei(MobEffects.MOVEMENT_SLOWDOWN, 50, 3), mei(MobEffects.JUMP, 50, 250));
        if (has(T.CHAIN_BURST)) { say(SoundEvents.GENERIC_EXPLODE, 1.4f, 1.2f); fx(ParticleTypes.EXPLOSION, 2, 0.4); for (XenoEntity o : kin(5)) if (o.tr.has(T.CHAIN_BURST) || o.tr.has(T.FUSE)) o.hurt(x.damageSources().explosion(x, x), 60); }
        if (has(T.SPLIT)) for (int i = 0; i < (x.caste == Caste.MULTIBURSTER ? 3 : 2); i++) { XenoEntity m = spawn(Caste.LARVA, at.add(rnd.nextDouble() - 0.5, 0.2, rnd.nextDouble() - 0.5)); if (m != null) { m.setDeltaMovement((rnd.nextDouble() - 0.5) * 0.6, 0.35, (rnd.nextDouble() - 0.5) * 0.6); if (by != null && m.canAttack(by)) m.setTarget(by); } }
        if (has(T.LIVE_BIRTH)) { spawn(Caste.NEWBORN, at.add(0, 0.1, 0)); say(XenomorphMod.SCREECH.get(), 3f, 0.6f); fx(ParticleTypes.ITEM_SLIME, 80, 0.8); }
        if (has(T.MARTYR)) { say(XenomorphMod.SCREECH.get(), 5f, 0.5f); for (XenoEntity o : kin(48)) { eff(o, MobEffects.DAMAGE_BOOST, 600, 2); eff(o, MobEffects.MOVEMENT_SPEED, 600, 1); on(o, ParticleTypes.ANGRY_VILLAGER, 5); if (by != null && o.canAttack(by)) o.raid(by); } }
        if (has(T.LEADER)) for (XenoEntity o : kin(24)) { o.removeEffect(MobEffects.DAMAGE_BOOST); eff(o, MobEffects.WEAKNESS, 240, 0); eff(o, MobEffects.MOVEMENT_SLOWDOWN, 240, 1); on(o, ParticleTypes.SPLASH, 8); }
        for (XenoEntity o : kin(24)) o.tr.mourn(x, by);
    }
    /** A nestmate fell nearby. */
    private void mourn(XenoEntity dead, LivingEntity by) {
        boolean queen = has(T.OATH) && dead.caste.attacks.contains(Attack.LAY);
        if (!has(T.VENGEANCE) && !queen) return;
        rage = queen ? 5 : Math.min(5, rage + 1); rageT = queen ? 2400 : 400; self(MobEffects.MOVEMENT_SPEED, 200, 1); fx(ParticleTypes.ANGRY_VILLAGER, 6, 0.5); say(XenomorphMod.SCREECH.get(), 2f, 0.8f);
        if (by != null && x.canAttack(by)) x.raid(by);
    }
    /** An egg was destroyed: every queen in earshot goes wild. */
    static void eggLost(XenoEggEntity egg, DamageSource src) {
        for (XenoEntity q : egg.level().getEntitiesOfClass(XenoEntity.class, egg.getBoundingBox().inflate(32), q -> q.isAlive() && q.tr.has(T.BROOD_RAGE) && q.friendly(egg))) {
            q.tr.self(MobEffects.DAMAGE_BOOST, 400, 1); q.tr.self(MobEffects.MOVEMENT_SPEED, 400, 1); q.tr.say(XenomorphMod.SCREECH.get(), 4f, 0.7f); q.tr.fx(ParticleTypes.ANGRY_VILLAGER, 10, 0.5);
            if (src.getEntity() instanceof LivingEntity by && q.canAttack(by) && !q.friendly(by)) q.raid(by);
        }
    }

    public int rage() { return rage; }
    public boolean burrowing() { return dig > 0; }
    void save(CompoundTag t) { CompoundTag s = new CompoundTag(); s.putInt("Sig", x.sig()); s.putInt("Trophies", trophies); s.putInt("Age", age); s.putBoolean("Spent", spent); s.putBoolean("Litter", litter); t.put("Traits", s); }
    void load(CompoundTag t) { if (!t.contains("Traits")) return; CompoundTag s = t.getCompound("Traits"); x.setSig(s.getInt("Sig")); trophies = s.getInt("Trophies"); age = s.getInt("Age"); spent = s.getBoolean("Spent"); litter = s.getBoolean("Litter"); if (has(T.GROW) || has(T.TROPHY)) { grown(); x.setHealth(t.getFloat("Health")); } }
}
