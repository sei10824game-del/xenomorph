package com.xenomorph;

import com.xenomorph.entity.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayDeque;
import java.util.Queue;
import java.util.Random;

/**
 * Natural hives: ~1 in 90 freshly generated overworld chunks gets a resin-lined cavern with eggs and a xeno colony
 * (a Pathogen hive 1 in 6 times). Built a few ticks after chunk load, the side chambers one after the other so that no tick has to dig it all.
 */
@Mod.EventBusSubscriber(modid = XenomorphMod.ID)
public final class Hive {
    private record Job(ServerLevel level, long due, Runnable work) {}
    private static final int THRONE = 8;   // radius of the queen's chamber
    private static final Queue<Job> JOBS = new ArrayDeque<>();
    private static final Caste[] QUEENS = {Caste.QUEEN, Caste.MATRIARCH, Caste.EMPRESS, Caste.QUEEN_MOTHER, Caste.PREDALIEN_QUEEN, Caste.DOG_QUEEN, Caste.FLYING_QUEEN, Caste.VAMPIRIC_QUEEN};
    private static final Caste[] NORMAL = {Caste.DRONE, Caste.DRONE, Caste.WARRIOR, Caste.WARRIOR, Caste.RUNNER, Caste.SPITTER, Caste.LURKER, Caste.PROWLER,
            Caste.SENTINEL, Caste.RAVAGER, Caste.CARRIER, Caste.ARACHNID, Caste.PRAETORIAN, Caste.CRUSHER, Caste.BRUTE, Caste.BULL_ALIEN, Caste.CHARGER, Caste.BOILER, Caste.BURSTER, Caste.STALKER, Caste.WORKER, Caste.PALATINE, Caste.SMASHER, Caste.SPIKER, Caste.WARDEN, Caste.EXPLODER, Caste.SNATCHER, Caste.REAPER, Caste.IRRADIATED, Caste.SCORCHED, Caste.WRAITH, Caste.ARMORED, Caste.TUSKED, Caste.IMP, Caste.TITAN, Caste.ALPHA, Caste.BIODRONE, Caste.INFECTOID, Caste.SYMBIOTIC, Caste.BELLYBURSTER, Caste.CRAWLER, Caste.BIOMORPH, Caste.SIREN, Caste.SEVEN};
    /** Spawn on their own in dark places (see biome modifiers), not in hives. */
    public static final Caste[] WILD = {Caste.CLONE_XENOMORPH, Caste.NEWBORN, Caste.WHITE_HYBRID, Caste.WHITE_KING, Caste.K_WARRIOR, Caste.K_FATALIS};
    /** Only ever born from animal hosts (see EmbryoEffect.hostForm); hives carry cocooned animals so they appear naturally. */
    private static final Caste[] HOSTED = {Caste.PANTHER, Caste.GOAT, Caste.BAT, Caste.WINTERBEAST, Caste.GORILLA_XENO, Caste.RHINO_XENO, Caste.CROCODILE_XENO, Caste.SCORPION_XENO, Caste.SNAKE_XENO, Caste.MANTIS_XENO, Caste.SAURIAN_XENO, Caste.LIONWORM_XENO, Caste.JOCKEY_XENO,
            Caste.DOLPHIN_XENO, Caste.SHARK_XENO, Caste.BELUGA_XENO, Caste.SWIMMER_XENO, Caste.GIANT_BURSTER, Caste.MULTIBURSTER, Caste.BODYBURSTER, Caste.QUEEN_BURSTER, Caste.ABOMINATION, Caste.LARVA, Caste.EARTH_XENO, Caste.NECROMORPH_XENO, Caste.TERMINATOR_XENO, Caste.XENOBORG, Caste.TARKATAN_XENO, Caste.PHANTOM_XENO};   // host-born (see EmbryoEffect.hostForm); not placed in hives
    private static final net.minecraft.world.entity.EntityType<?>[] ANIMALS = {net.minecraft.world.entity.EntityType.COW, net.minecraft.world.entity.EntityType.OCELOT, net.minecraft.world.entity.EntityType.GOAT, net.minecraft.world.entity.EntityType.POLAR_BEAR, net.minecraft.world.entity.EntityType.BAT, net.minecraft.world.entity.EntityType.WOLF};
    private static final Caste[] RED = {Caste.RED_WARRIOR, Caste.RED_WARRIOR, Caste.RED_DRONE, Caste.RED_DRONE, Caste.RED_DRONE};
    private static final Caste[] KSER = {Caste.K_DRONE, Caste.K_DRONE, Caste.K_DRONE, Caste.K_RUNNER, Caste.K_RUNNER, Caste.K_RUNNER, Caste.K_WARRIOR, Caste.K_WARRIOR, Caste.K_CARRIER, Caste.K_RAVAGER, Caste.K_PRAETORIAN, Caste.K_FATALIS};
    private static final Caste[] CLONES = {Caste.CLONE_XENOMORPH, Caste.CLONE_XENOMORPH, Caste.CLONE_XENOMORPH, Caste.CLONE_WARRIOR, Caste.CLONE_WARRIOR, Caste.CLONE_PRAETORIAN};
    private static final Caste[] PROTO = {Caste.PROTOMORPH};   // own faction: never shares a hive with classic xenos
    private static final Caste[] PATHOGEN = {Caste.PATHOGEN_DRONE, Caste.PATHOGEN_DRONE, Caste.PATHOGEN_DRONE, Caste.PATHOGEN_RUNNER, Caste.PATHOGEN_RUNNER, Caste.PATHOGEN_STALKER, Caste.PATHOGEN_STALKER, Caste.PATHOGEN_HUSK, Caste.PATHOGEN_HUSK, Caste.PATHOGEN_POPPER, Caste.PATHOGEN_BLIGHT, Caste.PATHOGEN_BLIGHT, Caste.PATHOGEN_BRUTE, Caste.HARBINGER, Caste.THRASHER, Caste.GOREBURSTER};
    /** The mutant lineage (Mutant Monsters-style apex castes): rare guardians of classic hives. */
    private static final Caste[] MUTANTS = {Caste.HULK_XENO, Caste.BONE_XENO, Caste.BLAST_XENO, Caste.VOID_XENO, Caste.FROST_XENO,
            Caste.WITHER_XENO, Caste.BLAZE_XENO, Caste.SHULKER_XENO, Caste.HUSK_XENO, Caste.HOG_XENO, Caste.FROZEN_XENO, Caste.JUNGLE_XENO};
    private static final Caste[] NEO = {Caste.NEOMORPH, Caste.NEOMORPH, Caste.BLOODBURSTER};   // own faction
    /** Every caste a natural hive can produce, directly or via a cocooned host (Predator -> Predalien, Engineer -> Deacon). */
    public static java.util.Set<Caste> reachable() {
        java.util.EnumSet<Caste> r = java.util.EnumSet.noneOf(Caste.class);
        for (Caste[] a : new Caste[][]{QUEENS, NORMAL, HOSTED, PATHOGEN, PROTO, NEO, RED, KSER, CLONES, {Caste.K_QUEEN, Caste.CLONE_QUEEN}, WILD, {Caste.TRUE_KING, Caste.CHIMERA_QUEEN, Caste.GODZILLAMORPH}, MUTANTS, {Caste.RED_QUEEN_MOTHER}, {Caste.KING, Caste.PATHOGEN_QUEEN, Caste.PREDALIEN, Caste.BERSERKER, Caste.DEACON, Caste.ULTRAMORPH}}) r.addAll(java.util.Arrays.asList(a));
        return r;
    }

    @SubscribeEvent
    public static void onChunk(ChunkEvent.Load e) {
        if (!(e.getLevel() instanceof ServerLevel sl) || sl.dimension() != Level.OVERWORLD || !e.isNewChunk()) return;
        int cx = e.getChunk().getPos().x, cz = e.getChunk().getPos().z;
        if (new Random(sl.getSeed() ^ (cx * 341873128712L + cz * 132897987541L)).nextInt(Math.max(1, (int) (XenoConfig.HIVE_RARITY.get() / XenoConfig.hiveFreq()))) == 0) JOBS.add(new Job(sl, sl.getGameTime() + 60, () -> build(sl, cx, cz, null)));
    }

    @SubscribeEvent
    public static void tick(TickEvent.LevelTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.level instanceof ServerLevel sl)) return;
        if (sl.getGameTime() % 6000 == 3000) regrow(sl);
        if (sl.getGameTime() % 20 == 0) warnTerritory(sl);
        if (sl.getGameTime() % 100 == 40) mend(sl);
        if (sl.getGameTime() % 12000 == 6000 && XenoConfig.HIVE_RAIDS.get()) raid(sl);
        Job j = JOBS.peek();
        if (j == null || j.level != sl || j.due > sl.getGameTime()) return;
        JOBS.poll();
        try { j.work.run(); } catch (RuntimeException ex) { XenomorphMod.LOG.warn("hive build failed", ex); }
    }

    private static final java.util.Set<java.util.UUID> INSIDE = new java.util.HashSet<>();
    /** Walking into a hive's territory (within 24 blocks of its core) gives a one-time warning with a heartbeat. */
    private static void warnTerritory(ServerLevel sl) {
        var data = HiveData.get(sl);
        for (var p : sl.players()) {
            boolean in = false;
            for (HiveData.Entry h : data.hives) if (h.pos().distSqr(p.blockPosition()) < 576 && !data.silent(h.pos())) { in = true; break; }
            if (in && INSIDE.add(p.getUUID())) {
                p.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.xenomorph.territory").withStyle(net.minecraft.ChatFormatting.DARK_RED), true);
                p.playNotifySound(net.minecraft.sounds.SoundEvents.WARDEN_HEARTBEAT, net.minecraft.sounds.SoundSource.AMBIENT, 1f, 0.8f);
            } else if (!in) INSIDE.remove(p.getUUID());
        }
    }

    /** Every 10 minutes a guarded hive may send a raiding party at the nearest settlement (villager, golem or survival player) 30-160 blocks away. */
    private static void raid(ServerLevel sl) {
        Random r = new Random(sl.getGameTime());
        for (HiveData.Entry h : HiveData.get(sl).hives) raidOne(sl, h, r, false);
    }
    /** One hive's raid roll; force skips the 1-in-3 chance (used by tests). Returns how many raiders were sent. */
    static int raidOne(ServerLevel sl, HiveData.Entry h, Random r, boolean force) {
        {
            if (!sl.isLoaded(h.pos()) || (!force && r.nextInt(3) != 0)) return 0;
            var box = new net.minecraft.world.phys.AABB(h.pos()).inflate(16);
            if (sl.getEntitiesOfClass(XenoEntity.class, box).size() < 3) return 0;
            XenoEntity guard = sl.getEntitiesOfClass(XenoEntity.class, box).get(0);
            // any living thing outside the hive's own faction is fair game: villagers, golems, players, other mods' mobs, bosses and rival queens
            var prey = sl.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, new net.minecraft.world.phys.AABB(h.pos()).inflate(160), e -> e.isAlive() && h.pos().distSqr(e.blockPosition()) > 900
                    && !(e instanceof net.minecraft.world.entity.decoration.ArmorStand) && !guard.friendly(e)
                    && !(e instanceof net.minecraft.world.entity.player.Player pl && (pl.isCreative() || pl.isSpectator()))
                    && !(e instanceof net.minecraft.world.entity.animal.Animal && e.getMaxHealth() < 40));   // livestock is not worth a raid unless it is huge
            if (prey.isEmpty()) return 0;
            // priority: bosses and rival queens first (highest max health within range), otherwise the nearest settlement/creature
            var tgt = prey.stream().filter(e -> e.getMaxHealth() >= 150 || (e instanceof XenoEntity q && q.caste.attacks.contains(com.xenomorph.entity.Attack.LAY))).max(java.util.Comparator.comparingDouble(net.minecraft.world.entity.LivingEntity::getMaxHealth))
                    .orElseGet(() -> prey.stream().min(java.util.Comparator.comparingDouble(e -> h.pos().distSqr(e.blockPosition()))).get());
            boolean tough = tgt.getMaxHealth() >= 100;
            Caste[] pool = h.kind().startsWith("red") ? new Caste[]{Caste.RED_DRONE, Caste.RED_WARRIOR} : h.kind().startsWith("pathogen") ? new Caste[]{Caste.PATHOGEN_DRONE, Caste.PATHOGEN_RUNNER, Caste.PATHOGEN_STALKER, Caste.PATHOGEN_HUSK, Caste.PATHOGEN_POPPER} : strain(h.kind()) == 2 ? new Caste[]{Caste.K_DRONE, Caste.K_WARRIOR, Caste.K_RUNNER} : new Caste[]{Caste.DRONE, Caste.WARRIOR, Caste.RUNNER};
            if (tough) pool = h.kind().startsWith("red") ? new Caste[]{Caste.RED_WARRIOR} : strain(h.kind()) == 3 ? new Caste[]{Caste.PATHOGEN_DRONE, Caste.PATHOGEN_STALKER, Caste.PATHOGEN_BRUTE, Caste.HARBINGER} : strain(h.kind()) == 2 ? new Caste[]{Caste.K_WARRIOR, Caste.K_PRAETORIAN, Caste.K_RAVAGER} : new Caste[]{Caste.WARRIOR, Caste.PRAETORIAN, Caste.BRUTE, Caste.CRUSHER, Caste.RAVAGER};
            int n = 3 + r.nextInt(3) + (int) Math.min(5, tgt.getMaxHealth() / 60), made = 0;
            for (int i = 0; i < n * 3 && made < n; i++) {
                double an = r.nextDouble() * Math.PI * 2, rad = 26 + r.nextInt(8);
                BlockPos f = floor(sl, (int) (tgt.getX() + Math.cos(an) * rad), tgt.getBlockY(), (int) (tgt.getZ() + Math.sin(an) * rad));
                if (f == null) continue;
                XenoEntity m = XenomorphMod.XENOS.get(pool[r.nextInt(pool.length)]).get().create(sl);
                if (m == null) continue;
                m.moveTo(f.getX() + .5, f.getY(), f.getZ() + .5, r.nextFloat() * 360, 0);
                m.finalizeSpawn(sl, sl.getCurrentDifficultyAt(f), MobSpawnType.EVENT, null, null);
                sl.addFreshEntity(m); m.raid(tgt); made++;
            }
            if (made > 0) for (var pl : sl.players()) if (pl.distanceToSqr(tgt) < 4096) pl.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.xenomorph.raid").withStyle(net.minecraft.ChatFormatting.DARK_RED), true);
            if (made > 0) for (var pl : sl.players()) if (pl.distanceToSqr(tgt) < 4096) sl.playSound(null, pl.blockPosition(), net.minecraft.sounds.SoundEvents.WARDEN_NEARBY_CLOSER, net.minecraft.sounds.SoundSource.HOSTILE, 1.5f, 0.7f);   // warning rumble: the raiders are ~30 blocks out
            return made;
        }
    }

    private static HiveDig dig(ServerLevel sl, HiveData.Entry h) { return new HiveDig(sl, h.pos(), Resin.strain(h.kind()), HiveDig.ground(sl), new Random(h.pos().asLong() + sl.getGameTime())); }
    /** The shortest ramp from a hive whose throne ends at step from up to daylight; surface gives the first free y above ground. Returns its direction or -1. */
    static int tunnel(ServerLevel sl, BlockPos core, int from, java.util.function.IntBinaryOperator surface) {
        var dig = new HiveDig(sl, core, 0, surface, new Random(core.asLong()));
        int d = dig.best(from, HiveDig.DEEP);
        if (d >= 0) dig.ramp(d, from, dig.reach(d, from, HiveDig.DEEP));
        return d;
    }
    /** Hives of older versions, once a player comes near: the ramp that ran on through the sky is taken down to a short way out, and the hive gets its node and first side chambers. */
    private static void mend(ServerLevel sl) {
        var data = HiveData.get(sl);
        for (HiveData.Entry h : data.hives) {
            if (data.isTunneled(h.pos()) || !sl.isLoaded(h.pos()) || sl.getNearestPlayer(h.pos().getX(), h.pos().getY(), h.pos().getZ(), 160, false) == null) continue;
            data.markTunneled(h.pos());
            try {
                var dig = dig(sl, h); var life = data.life(h.pos());
                life.cells = dig.trim(HiveDig.terrain(sl));
                int d = life.cells == 0 ? dig.best(4, HiveDig.DEEP) : -1;
                if (d >= 0) { dig.ramp(d, 4, dig.reach(d, 4, HiveDig.DEEP)); life.cells = 1 << d; }
                node(sl, h.pos(), Resin.strain(h.kind()), 4, new Random(h.pos().asLong()));
                if (XenoConfig.HIVE_GROWTH.get() && !brood(sl, h, 16).isEmpty()) for (int i = 1; i < 3; i++) JOBS.add(new Job(sl, sl.getGameTime() + i * 20, () -> grow(sl, h)));
            } catch (RuntimeException ex) { XenomorphMod.LOG.warn("hive repair failed", ex); }
            return;                                                                   // one per pass
        }
    }
    private static java.util.List<XenoEntity> brood(ServerLevel sl, HiveData.Entry h, double reach) { return sl.getEntitiesOfClass(XenoEntity.class, new net.minecraft.world.phys.AABB(h.pos()).inflate(reach), x -> x.isAlive() && x.owner == null); }

    /** Every 5 min, a guarded hive with a player nearby lays a fresh egg if it has fewer than 6, grows a chamber every third time, and replaces a queen that is gone. */
    private static void regrow(ServerLevel sl) {
        Random r = new Random(sl.getGameTime());
        for (HiveData.Entry h : java.util.List.copyOf(HiveData.get(sl).hives)) {
            if (sl.getNearestPlayer(h.pos().getX(), h.pos().getY(), h.pos().getZ(), 80, false) == null || !sl.isLoaded(h.pos())) continue;
            var brood = brood(sl, h, 26);
            if (brood.isEmpty()) continue;                                             // only while some xeno still guards it
            pass(sl, h, brood);
            if (sl.getEntitiesOfClass(XenoEggEntity.class, new net.minecraft.world.phys.AABB(h.pos()).inflate(16)).size() < 6 && (strain(h.kind()) != 3 || brood.size() < 16)) egg(sl, floor(sl, h.pos().getX() + r.nextInt(11) - 5, h.pos().getY(), h.pos().getZ() + r.nextInt(11) - 5), strain(h.kind()), r);
        }
    }
    /** One step in the life of a guarded hive. */
    static void pass(ServerLevel sl, HiveData.Entry h, java.util.List<XenoEntity> brood) {
        var life = HiveData.get(sl).life(h.pos()); life.silent = false; life.age++;
        if (!XenoConfig.HIVE_GROWTH.get()) return;
        boolean royal = java.util.Arrays.stream(Caste.values()).anyMatch(c -> c.id.equals(h.kind()) && c.attacks.contains(Attack.LAY)), queen = brood(sl, h, 64).stream().anyMatch(x -> x.caste.id.equals(h.kind()));
        if (royal && !queen) { if (++life.orphan >= 2 && brood.size() >= 3) crown(sl, h, brood); return; }
        life.orphan = 0;
        if (life.age % 3 == 0) grow(sl, h);
    }
    /** The strongest of an orphaned brood moults into its new queen. */
    private static void crown(ServerLevel sl, HiveData.Entry h, java.util.List<XenoEntity> brood) {
        var heir = brood.stream().filter(x -> !x.isNoAi() && Resin.strain(x.caste.id) == Resin.strain(h.kind()) && !x.caste.attacks.contains(Attack.LAY)).max(java.util.Comparator.comparingDouble(XenoEntity::getMaxHealth));
        for (Caste c : Caste.values()) if (c.id.equals(h.kind()) && heir.isPresent()) { heir.get().setPersistenceRequired(); heir.get().tr.molt(c); tell(sl, h.pos(), "message.xenomorph.new_queen"); HiveData.get(sl).life(h.pos()).orphan = 0; }
    }
    private static void tell(ServerLevel sl, BlockPos p, String key) { for (var pl : sl.players()) if (p.distSqr(pl.blockPosition()) < 4096) pl.displayClientMessage(net.minecraft.network.chat.Component.translatable(key).withStyle(net.minecraft.ChatFormatting.DARK_RED), true); }

    /** Called when any xeno dies: a queen's death maddens her brood, and the last death of all leaves the hive silent. */
    public static void mourn(XenoEntity x, net.minecraft.world.damagesource.DamageSource src) {
        if (!(x.level() instanceof ServerLevel sl) || x.owner != null) return;
        for (HiveData.Entry h : HiveData.get(sl).hives) {
            if (h.pos().distSqr(x.blockPosition()) > 40 * 40) continue;
            var kin = brood(sl, h, 32); kin.removeIf(o -> o == x || !x.friendly(o));
            if (x.caste.id.equals(h.kind()) && x.caste.attacks.contains(Attack.LAY) && !kin.isEmpty()) {
                for (XenoEntity o : kin) {
                    o.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.DAMAGE_BOOST, 600, 0)); o.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED, 600, 1));
                    if (src.getEntity() instanceof net.minecraft.world.entity.LivingEntity k && !o.friendly(k) && !o.isNoAi()) o.raid(k);
                }
                sl.playSound(null, h.pos(), XenomorphMod.SCREECH.get(), net.minecraft.sounds.SoundSource.HOSTILE, 4f, 0.5f); tell(sl, h.pos(), "message.xenomorph.queen_dead");
            }
            var life = HiveData.get(sl).life(h.pos());
            if (!kin.isEmpty() || life.silent) continue;
            life.silent = true; tell(sl, h.pos(), "message.xenomorph.silent");
            var adv = sl.getServer().getAdvancements().getAdvancement(new net.minecraft.resources.ResourceLocation(XenomorphMod.ID, "hive_silenced"));
            if (adv != null) for (var pl : sl.players()) if (h.pos().distSqr(pl.blockPosition()) < 4096) pl.getAdvancements().award(adv, "c");
        }
    }

    // ------------------------------------------------------------------ side chambers
    /** Digs the hive's next chamber: egg nursery, then host gallery, then the guards' den. */
    private static void grow(ServerLevel sl, HiveData.Entry h) {
        var life = HiveData.get(sl).life(h.pos()); int n = Math.max(0, Integer.bitCount(life.cells) - 1);
        if (n < 3) for (int d = 0; d < 4; d++) if ((life.cells >> d & 1) == 0 && chamber(sl, h, dig(sl, h), d, n)) { life.cells |= 1 << d; return; }
    }
    static boolean chamber(ServerLevel sl, HiveData.Entry h, HiveDig dig, int d, int use) {
        BlockPos c = dig.cell(d); if (c == null) return false;
        Random r = new Random(c.asLong()); int strain = strain(h.kind()), skin = Resin.strain(h.kind());
        switch (strain == 3 && use == 1 ? 2 : use) {                                           // nor does it keep hosts
            case 0 -> { for (int i = 0; i < 11; i++) { double a = i < 4 ? i * Math.PI / 2 + .78 : i * Math.PI * 2 / 7, q = i < 4 ? 1.7 : 4; egg(sl, floor(sl, c.getX() + (int) Math.round(Math.cos(a) * q), c.getY() - 3, c.getZ() + (int) Math.round(Math.sin(a) * q)), strain, r); } }
            case 1 -> {   // hosts stand glued between ribs along the wall, facing the middle; the spent ones are bones
                for (int i = 0; i < 4; i++) {
                    double a = Math.PI / 4 + i * Math.PI / 2; int sx = Math.cos(a) > 0 ? 1 : -1, sz = Math.sin(a) > 0 ? 1 : -1;
                    BlockPos f = floor(sl, c.getX() + sx * 3, c.getY() - 3, c.getZ() + sz * 3); if (f == null) continue;
                    if (i == 3) { sl.setBlock(f, Blocks.SKELETON_SKULL.defaultBlockState().setValue(net.minecraft.world.level.block.SkullBlock.ROTATION, r.nextInt(16)), 2); chest(sl, f.offset(sx, 0, 0), r); continue; }
                    var host = i == 0 && r.nextInt(3) == 0 ? XenomorphMod.HUNTERS.get(HunterEntity.Kind.PREDATOR).get().create(sl) : r.nextBoolean() ? net.minecraft.world.entity.EntityType.VILLAGER.create(sl) : ANIMALS[r.nextInt(ANIMALS.length)].create(sl);
                    if (host instanceof net.minecraft.world.entity.Mob m) glue(sl, m, f, (float) Math.toDegrees(Math.atan2(sx, -sz)), strain, r);
                    for (BlockPos q : new BlockPos[]{f.offset(sx, 0, 0), f.offset(0, 0, sz), f.offset(sx, 0, sz)}) for (int y = 0; y < 3; y++) if (sl.isEmptyBlock(q.above(y))) sl.setBlock(q.above(y), y < 2 ? Resin.of(XenomorphMod.RESIN, skin) : Resin.of(XenomorphMod.RESIN_WEB, skin), 2);
                    for (int y = 0; y < 2; y++) if (sl.isEmptyBlock(f.above(y))) sl.setBlock(f.above(y), Resin.of(XenomorphMod.RESIN_WEB, skin), 2);   // strands across the body
                }
            }
            default -> { node(sl, c, skin, 1, r); for (int i = 0; i < 3 + r.nextInt(2); i++) { BlockPos f = floor(sl, c.getX() + r.nextInt(7) - 3, c.getY() - 3, c.getZ() + r.nextInt(7) - 3); if (f != null) { Caste[] pool = pool(h.kind()); spawn(sl, pool[r.nextInt(pool.length)], f.getX() + .5, f.getY(), f.getZ() + .5, r); } } }
        }
        return true;
    }
    private static Caste[] pool(String kind) {
        return kind.startsWith("k_") ? KSER : kind.startsWith("clone") ? CLONES : kind.startsWith("red") ? RED : kind.equals(Caste.NEOMORPH.id) ? NEO : kind.equals(Caste.PROTOMORPH.id) ? PROTO : kind.startsWith("pathogen") ? PATHOGEN : NORMAL;
    }
    private static void node(ServerLevel sl, BlockPos c, int skin, int spread, Random r) {
        for (int i = 0; i < 12; i++) { BlockPos f = floor(sl, c.getX() + r.nextInt(spread * 2 + 1) - spread, c.getY() - 3, c.getZ() + r.nextInt(spread * 2 + 1) - spread); if (f != null && (f.getX() != c.getX() || f.getZ() != c.getZ() || spread < 2)) { sl.setBlock(f, Resin.of(XenomorphMod.HIVE_NODE, skin), 2); return; } }
    }
    private static void egg(ServerLevel sl, BlockPos f, int strain, Random r) {
        if (strain == 3) { if (f != null && r.nextInt(3) == 0) spawn(sl, Caste.PATHOGEN_POPPER, f.getX() + .5, f.getY(), f.getZ() + .5, r); return; }          // the pathogen lays no eggs: vermin swarm in its nurseries
        XenoEggEntity egg = XenomorphMod.EGG.get().create(sl);
        if (f != null && egg != null) { egg.setStrain(strain); egg.moveTo(f.getX() + .5, f.getY(), f.getZ() + .5, r.nextFloat() * 360, 0); sl.addFreshEntity(egg); }
    }
    /** A host glued to the spot with an embryo already inside. */
    private static void glue(ServerLevel sl, net.minecraft.world.entity.Mob m, BlockPos f, float yaw, int strain, Random r) {
        m.moveTo(f.getX() + .5, f.getY(), f.getZ() + .5, yaw, 0); m.setYBodyRot(yaw); m.setYHeadRot(yaw); m.setNoAi(true); m.setPersistenceRequired();
        m.addEffect(new net.minecraft.world.effect.MobEffectInstance((strain == 1 ? XenomorphMod.RED_EMBRYO : XenomorphMod.EMBRYO).get(), 1800 + r.nextInt(1200), strain == 2 ? 1 : 0, false, false));
        sl.addFreshEntity(m);
    }
    /** A cocooned researcher's cache: supplies (Mutagen, acid glands) left by the hive's previous victims. */
    private static void chest(ServerLevel sl, BlockPos cf, Random r) {
        if (cf == null) return;
        sl.setBlock(cf, Blocks.CHEST.defaultBlockState(), 2);
        if (sl.getBlockEntity(cf) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity ch) {
            ch.setItem(0, new net.minecraft.world.item.ItemStack(XenomorphMod.MUTAGEN.get(), 1 + r.nextInt(2)));
            ch.setItem(3, new net.minecraft.world.item.ItemStack(XenomorphMod.GLAND.get(), 1 + r.nextInt(3)));
            ch.setItem(5, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GUNPOWDER, 2 + r.nextInt(5)));
            if (r.nextInt(3) == 0) ch.setItem(7, new net.minecraft.world.item.ItemStack(XenomorphMod.PEDIA.get()));
            ch.setItem(9, new net.minecraft.world.item.ItemStack(XenomorphMod.TRACKER.get()));
        }
    }

    public static void build(ServerLevel sl, int cx, int cz, Integer forceY) { build(sl, cx, cz, forceY, false); }

    public static void build(ServerLevel sl, int cx, int cz, Integer forceY, boolean forceRed) {
        Random r = new Random(sl.getSeed() ^ (cx * 7919L + cz * 104729L));
        int x0 = cx * 16 + 8, z0 = cz * 16 + 8;
        if (!sl.hasChunk(cx, cz)) return;
        if (forceY == null && HiveData.get(sl).hives.stream().anyMatch(h -> Math.hypot(h.pos().getX() - x0, h.pos().getZ() - z0) < 56)) return;   // side chambers would run into the neighbours
        java.util.function.IntBinaryOperator ground = HiveDig.ground(sl);
        var terrain = HiveDig.terrain(sl);
        int surf = 999; if (forceY == null) { surf = terrain.applyAsInt(x0, z0) + 2; for (int[] o : new int[][]{{0, 0}, {9, 0}, {-9, 0}, {0, 9}, {0, -9}}) surf = Math.min(surf, ground.applyAsInt(x0 + o[0], z0 + o[1])); }
        int y0 = forceY != null ? forceY : surf - 16;                                    // just deep enough for the vault: the way out stays about twenty steps
        if (y0 < sl.getMinBuildHeight() + 12) return;
        BlockPos core = new BlockPos(x0, y0, z0);
        boolean pathogen = !forceRed && r.nextInt(6) == 0, proto = !forceRed && !pathogen && r.nextInt(7) == 0, neo = !forceRed && !pathogen && !proto && r.nextInt(7) == 0, red = forceRed || (!pathogen && !proto && !neo && r.nextInt(8) == 0),
                kser = !forceRed && !pathogen && !proto && !neo && !red && r.nextInt(9) == 0, clone = !forceRed && !pathogen && !proto && !neo && !red && !kser && r.nextInt(9) == 0;
        Caste q = kser ? Caste.K_QUEEN : clone ? Caste.CLONE_QUEEN : red ? Caste.RED_QUEEN_MOTHER : neo ? Caste.NEOMORPH : proto ? Caste.PROTOMORPH : pathogen ? Caste.PATHOGEN_QUEEN : r.nextInt(30) == 0 ? Caste.CHIMERA_QUEEN : QUEENS[r.nextInt(100) < 70 ? 0 : 1 + r.nextInt(QUEENS.length - 1)];
        var dig = new HiveDig(sl, core, Resin.strain(q.id), ground, r);
        int way = dig.best(THRONE, HiveDig.RAMP);
        int out = way < 0 ? 0 : dig.reach(way, THRONE, HiveDig.RAMP);
        if (forceY == null && (way < 0 || y0 - 4 + out - THRONE > terrain.applyAsInt(x0 + HiveDig.DIRS[way][0] * out, z0 + HiveDig.DIRS[way][1] * out) + 5)) return;   // sea, lake, cliffs or somebody's tower all round: a hive nobody could walk out of
        dig.room(core, THRONE, 6, false);
        for (int i = 0; i < 4; i++) {   // resin pillars floor-to-ceiling
            BlockPos f = floor(sl, x0 + (r.nextBoolean() ? 1 : -1) * (3 + r.nextInt(3)), y0, z0 + (r.nextBoolean() ? 1 : -1) * (3 + r.nextInt(3)));
            if (f != null) for (int y = 0; y < 12; y++) { BlockPos q2 = f.above(y); if (sl.getBlockState(q2).isAir()) sl.setBlock(q2, y == 0 || !sl.isEmptyBlock(q2.above()) ? Resin.of(XenomorphMod.RESIN, Resin.strain(q.id)) : Resin.of(XenomorphMod.RESIN_RIB, Resin.strain(q.id)), 2); else break; }
        }
        spawn(sl, q, x0 + 0.5, y0 - 3, z0 + 0.5, r);
        if (q == Caste.CHIMERA_QUEEN) for (int i = 0; i < 3; i++) { BlockPos ef = floor(sl, x0 + r.nextInt(7) - 3, y0, z0 + r.nextInt(7) - 3); if (ef != null) spawn(sl, MUTANTS[r.nextInt(MUTANTS.length)], ef.getX() + .5, ef.getY(), ef.getZ() + .5, r); }   // her mutant escort
        HiveData.get(sl).add(core, q.id);
        var entry = new HiveData.Entry(core, q.id); HiveData.get(sl).markTunneled(core);
        if (way >= 0) { dig.ramp(way, THRONE, out); HiveData.get(sl).life(core).cells = 1 << way; }
        dig.hang(core, THRONE - 1, red ? 30 : 22); node(sl, core, Resin.strain(q.id), 5, r);
        if (forceY == null) for (int i = 1; i < 3; i++) JOBS.add(new Job(sl, sl.getGameTime() + i * 10, () -> grow(sl, entry)));   // the third chamber is left for the hive to dig itself
        if (!proto && !neo && !red && !kser && !clone && r.nextInt(8) == 0) spawn(sl, Caste.KING, x0 + 2.5, y0 - 3, z0 - 2.5, r);
        if (!proto && !neo && !red && !kser && !clone && !pathogen && r.nextInt(20) == 0) spawn(sl, Caste.TRUE_KING, x0 - 2.5, y0 - 3, z0 + 2.5, r);   // the apex caste, very rare
        if (!proto && !neo && !red && !kser && !clone && !pathogen && r.nextInt(6) == 0) { BlockPos mf = floor(sl, x0 + r.nextInt(9) - 4, y0, z0 + r.nextInt(9) - 4); if (mf != null) spawn(sl, MUTANTS[r.nextInt(MUTANTS.length)], mf.getX() + .5, mf.getY(), mf.getZ() + .5, r); }
        int n = 5 + r.nextInt(5);
        for (int i = 0; i < n; i++) {
            Caste[] pool = pool(q.id);
            BlockPos f = floor(sl, x0 + r.nextInt(11) - 5, y0, z0 + r.nextInt(11) - 5);
            if (f != null) spawn(sl, pool[r.nextInt(pool.length)], f.getX() + .5, f.getY(), f.getZ() + .5, r);
        }
        if (!pathogen && r.nextInt(3) == 0) {   // a cocooned animal: its brood inherits the species' traits
            BlockPos f = floor(sl, x0 + r.nextInt(9) - 4, y0, z0 + r.nextInt(9) - 4);
            net.minecraft.world.entity.Entity an = ANIMALS[r.nextInt(ANIMALS.length)].create(sl);
            if (f != null && an instanceof net.minecraft.world.entity.Mob m) glue(sl, m, f, r.nextFloat() * 360, strain(q.id), r);
        }
        // cocooned hosts: embryo already inside, born (after the timer) as Predalien / Deacon
        cocoon(sl, HunterEntity.Kind.PREDATOR, !pathogen && r.nextInt(3) == 0, strain(q.id), x0, y0, z0, r);
        cocoon(sl, HunterEntity.Kind.ENGINEER, !pathogen && r.nextInt(6) == 0, strain(q.id), x0, y0, z0, r);
        for (int i = 0; i < 7; i++) egg(sl, floor(sl, x0 + r.nextInt(11) - 5, y0, z0 + r.nextInt(11) - 5), strain(q.id), r);
        if (r.nextInt(3) == 0) chest(sl, floor(sl, x0 + r.nextInt(9) - 4, y0, z0 + r.nextInt(9) - 4), r);
        if (!pathogen && !proto && !neo) for (int i = 0; i < 6; i++) { double an = i * Math.PI / 3; egg(sl, floor(sl, x0 + (int) Math.round(Math.cos(an) * 5), y0, z0 + (int) Math.round(Math.sin(an) * 5)), strain(q.id), r); }   // a ring of eggs around the queen
    }

    private static void cocoon(ServerLevel sl, HunterEntity.Kind k, boolean yes, int strain, int x0, int y0, int z0, Random r) {
        if (!yes) return;
        BlockPos f = floor(sl, x0 + r.nextInt(9) - 4, y0, z0 + r.nextInt(9) - 4);
        HunterEntity h = XenomorphMod.HUNTERS.get(k).get().create(sl);
        if (f != null && h != null) glue(sl, h, f, r.nextFloat() * 360, strain, r);
    }

    /** Egg strain of a hive, from its queen: 0 black, 1 red, 2 K-Series. */
    public static int strain(String kind) { return kind.startsWith("red") ? 1 : kind.startsWith("k_") ? 2 : kind.startsWith("pathogen") ? 3 : 0; }
    private static BlockPos floor(ServerLevel sl, int x, int yc, int z) {
        for (int y = yc + 4; y > yc - 7; y--) {
            BlockPos p = new BlockPos(x, y, z);
            if (sl.getBlockState(p).isAir() && sl.getBlockState(p.above()).isAir() && sl.getBlockState(p.below()).isSolid()) return p;
        }
        return null;
    }

    private static void spawn(ServerLevel sl, Caste c, double x, double y, double z, Random r) {
        XenoEntity m = XenomorphMod.XENOS.get(c).get().create(sl);
        if (m == null) return;
        BlockPos f = floor(sl, (int) Math.floor(x), (int) y + 3, (int) Math.floor(z));
        m.moveTo(x, f != null ? f.getY() : y, z, r.nextFloat() * 360, 0);
        m.setPersistenceRequired();
        m.finalizeSpawn(sl, sl.getCurrentDifficultyAt(m.blockPosition()), MobSpawnType.STRUCTURE, null, null);
        sl.addFreshEntity(m);
    }
}
