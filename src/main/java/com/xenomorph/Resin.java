package com.xenomorph;

import com.xenomorph.entity.XenoEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.registries.RegistryObject;

/** Everything a hive secretes. The strain colours it: 0 black, 1 red, 2 K-Series, 3 pathogen. */
public final class Resin {
    public static final IntegerProperty STRAIN = IntegerProperty.create("strain", 0, 3);

    public static int strain(String caste) {
        return caste.startsWith("pathogen") || caste.equals("harbinger") || caste.equals("thrasher") || caste.equals("goreburster") ? 3 : Hive.strain(caste);
    }
    public static BlockState of(RegistryObject<Block> b, int strain) { return b.get().defaultBlockState().setValue(STRAIN, strain); }
    public static boolean is(BlockState s) { return s.hasProperty(STRAIN); }

    public static class Cube extends Block {
        public Cube(Properties p) { super(p); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(STRAIN); }
        /** Hive ambience: wet drips, a low distant hiss, faint metallic clinks. */
        @Override public void animateTick(BlockState st, Level lv, BlockPos pos, RandomSource r) {
            if (r.nextInt(90) != 0) return;
            double x = pos.getX() + 0.5, y = pos.getY() + 0.5, z = pos.getZ() + 0.5;
            switch (r.nextInt(4)) {
                case 0, 1 -> { lv.playLocalSound(x, y, z, SoundEvents.POINTED_DRIPSTONE_DRIP_WATER, SoundSource.AMBIENT, 0.35f, 0.7f + r.nextFloat() * 0.3f, false); lv.addParticle(ParticleTypes.FALLING_WATER, x, y - 0.5, z, 0, 0, 0); }
                case 2 -> lv.playLocalSound(x, y, z, XenomorphMod.HISS.get(), SoundSource.AMBIENT, 0.25f, 0.4f + r.nextFloat() * 0.15f, false);
                default -> lv.playLocalSound(x, y, z, SoundEvents.CHAIN_STEP, SoundSource.AMBIENT, 0.3f, 0.5f + r.nextFloat() * 0.2f, false);
            }
        }
    }

    public static class Stairs extends StairBlock {
        public Stairs(java.util.function.Supplier<BlockState> s, Properties p) { super(s, p); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { super.createBlockStateDefinition(b); b.add(STRAIN); }
    }

    /** One vertebra of the vaulting that holds up tunnels and chambers. */
    public static class Rib extends RotatedPillarBlock {
        private static final VoxelShape X = box(0, 2, 2, 16, 14, 14), Y = box(2, 0, 2, 14, 16, 14), Z = box(2, 2, 0, 14, 14, 16);
        public Rib(Properties p) { super(p); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { super.createBlockStateDefinition(b); b.add(STRAIN); }
        @Override public VoxelShape getShape(BlockState s, BlockGetter g, BlockPos p, CollisionContext c) { return switch (s.getValue(AXIS)) { case X -> X; case Y -> Y; default -> Z; }; }
        @Override public boolean isPathfindable(BlockState s, BlockGetter g, BlockPos p, PathComputationType t) { return false; }
    }

    /** Hanging strands: they drag at anything that is not of the hive, and they burn. */
    public static class Web extends Block {
        public Web(Properties p) { super(p); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(STRAIN); }
        @Override public void entityInside(BlockState s, Level l, BlockPos p, Entity e) { if (e instanceof LivingEntity && !XenoEntity.isXeno(e)) e.makeStuckInBlock(s, new Vec3(0.55, 0.7, 0.55)); }
        @Override public int getFlammability(BlockState s, BlockGetter l, BlockPos p, Direction d) { return 100; }
        @Override public int getFireSpreadSpeed(BlockState s, BlockGetter l, BlockPos p, Direction d) { return 60; }
    }

    /** Hive Node: heals the brood, spreads resin, and its spores betray intruders and strip cloaks. Killing it enrages the hive. */
    public static class Node extends Block {
        private static final VoxelShape SHAPE = box(1, 0, 1, 15, 12, 15);
        private static final int REACH = 10;
        public Node(Properties p) { super(p); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(STRAIN); }
        @Override public VoxelShape getShape(BlockState s, BlockGetter g, BlockPos p, CollisionContext c) { return SHAPE; }
        @Override public boolean isPathfindable(BlockState s, BlockGetter g, BlockPos p, PathComputationType t) { return false; }
        @Override public void onPlace(BlockState s, Level l, BlockPos p, BlockState old, boolean moved) { l.scheduleTick(p, this, 40); }
        @Override public void tick(BlockState s, ServerLevel sl, BlockPos p, RandomSource r) {
            sl.scheduleTick(p, this, 40);
            var brood = sl.getEntitiesOfClass(XenoEntity.class, new AABB(p).inflate(28), x -> x.isAlive() && x.owner == null);
            LivingEntity prey = null;
            for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, new AABB(p).inflate(REACH), LivingEntity::isAlive)) {
                if (e instanceof XenoEntity x) { if (x.getHealth() < x.getMaxHealth()) { x.heal(2); sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, x.getX(), x.getY(0.6), x.getZ(), 3, 0.4, 0.4, 0.4, 0); } continue; }
                if (XenoEntity.isXeno(e)) continue;
                e.removeEffect(MobEffects.INVISIBILITY);
                if (e instanceof Player pl && !pl.isCreative() && !pl.isSpectator()) prey = e;
            }
            if (prey != null) for (XenoEntity x : brood) if (x.getTarget() == null && !x.isNoAi() && !x.friendly(prey)) x.setTarget(prey);
            if (XenoConfig.HIVE_CREEP.get() && !brood.isEmpty() && r.nextInt(8) == 0) creep(s, sl, p, r);
        }
        /** One more block of exposed rock, soil or timber within six blocks turns to resin. */
        private static void creep(BlockState s, ServerLevel sl, BlockPos p, RandomSource r) {
            for (int i = 0; i < 24; i++) {
                BlockPos q = p.offset(r.nextInt(13) - 6, r.nextInt(9) - 4, r.nextInt(13) - 6); BlockState st = sl.getBlockState(q);
                if (!st.is(BlockTags.BASE_STONE_OVERWORLD) && !st.is(BlockTags.DIRT) && !st.is(BlockTags.LOGS)) continue;
                for (Direction d : Direction.values()) if (sl.isEmptyBlock(q.relative(d))) { sl.setBlock(q, of(XenomorphMod.RESIN, s.getValue(STRAIN)), 3); return; }
            }
        }
        @Override public void playerDestroy(Level l, Player pl, BlockPos p, BlockState s, net.minecraft.world.level.block.entity.BlockEntity be, net.minecraft.world.item.ItemStack tool) {
            super.playerDestroy(l, pl, p, s, be, tool);
            l.playSound(null, p, XenomorphMod.SCREECH.get(), SoundSource.HOSTILE, 2f, 0.6f);
            for (XenoEntity x : l.getEntitiesOfClass(XenoEntity.class, new AABB(p).inflate(32), x -> x.owner == null && !x.isNoAi() && !x.friendly(pl))) x.raid(pl);
        }
        @Override public void animateTick(BlockState s, Level l, BlockPos p, RandomSource r) {
            for (int i = 0; i < 3; i++) l.addParticle(ParticleTypes.SPORE_BLOSSOM_AIR, p.getX() + r.nextDouble() * 9 - 4, p.getY() + 0.8 + r.nextDouble() * 4, p.getZ() + r.nextDouble() * 9 - 4, 0, 0, 0);
            if (r.nextInt(24) == 0) l.playLocalSound(p.getX(), p.getY(), p.getZ(), SoundEvents.SCULK_CATALYST_BLOOM, SoundSource.AMBIENT, 0.6f, 0.5f, false);
        }
    }
    private Resin() {}
}
