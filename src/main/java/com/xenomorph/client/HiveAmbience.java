package com.xenomorph.client;

import com.xenomorph.Resin;
import com.xenomorph.XenoConfig;
import com.xenomorph.XenomorphMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.FogType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Inside a hive the air is warm and wet: mist in the colour of the strain closes in, and something breathes. */
@Mod.EventBusSubscriber(modid = XenomorphMod.ID, value = Dist.CLIENT)
final class HiveAmbience {
    private static final float[][] MIST = {{.10f, .12f, .10f}, {.16f, .05f, .04f}, {.15f, .12f, .06f}, {.17f, .18f, .20f}};
    private static float mist, goal; private static int strain;

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e) {
        var mc = Minecraft.getInstance();
        if (e.phase != TickEvent.Phase.END) return;
        if (mc.level == null || mc.player == null || !XenoConfig.HIVE_FOG.get()) { mist = goal = 0; return; }
        mist += (goal - mist) * 0.04f;
        if (mc.level.getGameTime() % 10 == 0) {   // how much of what surrounds the camera is resin (80 random looks)
            int n = 0; var r = mc.level.random; BlockPos c = mc.gameRenderer.getMainCamera().getBlockPosition();
            for (int i = 0; i < 80; i++) { var s = mc.level.getBlockState(c.offset(r.nextInt(17) - 8, r.nextInt(11) - 5, r.nextInt(17) - 8)); if (Resin.is(s)) { n++; strain = s.getValue(Resin.STRAIN); } }
            goal = Mth.lerp(0.3f, goal, Mth.clamp((n - 7) / 10f, 0, 1));
        }
        if (mist > 0.6f && mc.level.random.nextInt(260) == 0) mc.level.playLocalSound(mc.player.getX(), mc.player.getY() - 3, mc.player.getZ(), mc.level.random.nextBoolean() ? SoundEvents.WARDEN_HEARTBEAT : SoundEvents.SCULK_SHRIEKER_BREAK, SoundSource.AMBIENT, 0.5f, 0.5f, false);
    }
    @SubscribeEvent public static void fog(ViewportEvent.RenderFog e) {
        if (mist < 0.02f || e.getType() != FogType.NONE || e.getMode() != FogRenderer.FogMode.FOG_TERRAIN) return;
        e.setNearPlaneDistance(Mth.lerp(mist, e.getNearPlaneDistance(), 2)); e.setFarPlaneDistance(Mth.lerp(mist, e.getFarPlaneDistance(), 34)); e.setCanceled(true);
    }
    @SubscribeEvent public static void colour(ViewportEvent.ComputeFogColor e) {
        if (mist < 0.02f || e.getCamera().getFluidInCamera() != FogType.NONE) return;
        float[] m = MIST[strain]; e.setRed(Mth.lerp(mist, e.getRed(), m[0])); e.setGreen(Mth.lerp(mist, e.getGreen(), m[1])); e.setBlue(Mth.lerp(mist, e.getBlue(), m[2]));
    }
    private HiveAmbience() {}
}
