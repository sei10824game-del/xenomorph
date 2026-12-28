package com.xenomorph.dev;

import com.xenomorph.entity.Attack;
import com.xenomorph.entity.XenoEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.function.Consumer;

/**
 * Dev-only film studio (never in the jar): boots a flat world and obeys run/studio/cmd.txt, one order per line:
 *   /command | wait N | shot name | seq name frames everyTicks | attack NAME | act hurt|jump v|spin deg|walk speed|climb|hang|move NAME|target|hive x z y|clear|die | reload | quit
 * Pictures land in run/studio/. "done" is written to run/studio/done once the queue is empty.
 */
@Mod.EventBusSubscriber(modid = "xenomorph", value = Dist.CLIENT)
public final class Studio {
    private static final Path DIR = Path.of("studio"), CMD = DIR.resolve("cmd.txt"), DONE = DIR.resolve("done");
    private static final ArrayDeque<String> Q = new ArrayDeque<>();
    private static int wait, seqLeft, seqEvery, seqN, seqT; private static String seqName;
    private static String pending; private static boolean booted, busy;
    private static net.minecraft.world.phys.Vec3 seen;
    private static float spin; private static double walk; private static boolean climb, hang; private static int actT;

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e) throws Exception {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (!booted && mc.screen instanceof TitleScreen && mc.getOverlay() == null) {
            booted = true; Files.createDirectories(DIR);
            GameRules gr = new GameRules();
            gr.getRule(GameRules.RULE_DAYLIGHT).set(false, null); gr.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null); gr.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
            mc.createWorldOpenFlows().createFreshLevel("studio" + System.currentTimeMillis(), new LevelSettings("studio", GameType.CREATIVE, false, Difficulty.NORMAL, true, gr, WorldDataConfiguration.DEFAULT),
                    new WorldOptions(1L, false, false), ra -> ra.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(Files.exists(DIR.resolve("natural")) ? WorldPresets.NORMAL : WorldPresets.FLAT).value().createWorldDimensions());
            return;
        }
        if (mc.level == null || mc.player == null || mc.getSingleplayerServer() == null) return;
        mc.options.hideGui = true; if (mc.screen != null && !(mc.screen instanceof TitleScreen)) mc.setScreen(null);
        if (Q.isEmpty() && wait <= 0 && seqLeft <= 0 && pending == null) {
            if (busy) { busy = false; Files.writeString(DONE, "ok"); }
            if (Files.exists(CMD)) { for (String l : Files.readAllLines(CMD)) if (!l.isBlank() && !l.startsWith("#")) Q.add(l.trim()); Files.delete(CMD); Files.deleteIfExists(DONE); busy = true; }
            return;
        }
        if (mc.getOverlay() != null) return;
        XenoEntity star = null; for (var x : mc.level.entitiesForRendering()) if (x instanceof XenoEntity z) { star = z; break; }     // the camera dollies along with a walking actor
        if (walk != 0 && star != null && seen != null) mc.player.setPos(mc.player.getX() + star.getX() - seen.x, mc.player.getY(), mc.player.getZ() + star.getZ() - seen.z);
        if (climb && star != null) star.climbAmt = star.climbAmtO = 1;
        if (hang && star != null) star.hangAmt = star.hangAmtO = 1;
        seen = star == null ? null : star.position();
        if (seqLeft > 0) { if (seqT-- <= 0) { pending = seqName + "_" + String.format("%03d", seqN++); seqLeft--; seqT = seqEvery - 1; } return; }
        if (wait > 0) { wait--; return; }
        while (!Q.isEmpty() && wait <= 0 && pending == null && seqLeft <= 0) {
            String l = Q.poll(); String[] a = l.split("\\s+");
            if (l.startsWith("/")) { var s = mc.getSingleplayerServer(); s.execute(() -> s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withSuppressedOutput(), l.substring(1))); }
            else switch (a[0]) {
                case "wait" -> wait = Integer.parseInt(a[1]);
                case "shot" -> pending = a[1];
                case "seq" -> { seqName = a[1]; seqLeft = Integer.parseInt(a[2]); seqEvery = Integer.parseInt(a[3]); seqN = 0; seqT = 0; }
                case "attack" -> each(x -> x.startAttack(Attack.valueOf(a[1])));
                case "act" -> act(a);
                case "info" -> { for (var x : mc.level.entitiesForRendering()) if (x instanceof XenoEntity z) System.out.println("INFO " + z.caste + " pos=" + z.position() + " light=" + Integer.toHexString(mc.getEntityRenderDispatcher().getPackedLightCoords(z, 0)) + " sky=" + mc.level.getBrightness(net.minecraft.world.level.LightLayer.SKY, z.blockPosition()) + " up=" + mc.level.getBrightness(net.minecraft.world.level.LightLayer.SKY, z.blockPosition().above(3)) + " invis=" + z.isInvisible() + " hurt=" + z.hurtTime + " fps=" + mc.getFps()); }
                case "bodies" -> { for (var x : mc.level.entitiesForRendering()) if (x instanceof LivingEntity z) System.out.println("BODY " + z.getType() + " y=" + z.getYRot() + " body=" + z.yBodyRot + " head=" + z.yHeadRot + " pose=" + z.getPose() + " at=" + z.position()); }
                case "reload" -> mc.reloadResourcePacks();
                case "quit" -> mc.stop();
                default -> System.err.println("studio: unknown order " + l);
            }
        }
    }

    private static void each(Consumer<XenoEntity> f) {
        var s = Minecraft.getInstance().getSingleplayerServer();
        s.execute(() -> { ServerLevel l = s.overworld(); for (XenoEntity x : l.getEntitiesOfClass(XenoEntity.class, new AABB(-200, -64, -200, 200, 300, 200))) f.accept(x); });
    }

    private static void act(String[] a) {
        switch (a[1]) {
            case "hurt" -> each(x -> x.hurt(x.damageSources().generic(), 1f));
            case "jump" -> { double v = a.length > 2 ? Double.parseDouble(a[2]) : 0.6; each(x -> { x.setDeltaMovement(0, v, 0); x.hasImpulse = true; x.hurtMarked = true; }); }
            case "spin" -> spin = Float.parseFloat(a[2]);
            case "climb" -> climb = true;
            case "hang" -> hang = true;
            case "walk" -> walk = Double.parseDouble(a[2]);
            case "clear" -> { spin = 0; walk = 0; climb = hang = false; var s = Minecraft.getInstance().getSingleplayerServer(); s.execute(() -> { var gone = new java.util.ArrayList<net.minecraft.world.entity.Entity>(); s.overworld().getAllEntities().forEach(x -> { if (!(x instanceof net.minecraft.world.entity.player.Player)) gone.add(x); }); gone.forEach(net.minecraft.world.entity.Entity::discard); }); }
            case "hive" -> { var s = Minecraft.getInstance().getSingleplayerServer(); s.execute(() -> com.xenomorph.Hive.build(s.overworld(), Integer.parseInt(a[2]), Integer.parseInt(a[3]), Integer.parseInt(a[4]))); }
            case "oldramp" -> { var s = Minecraft.getInstance().getSingleplayerServer(); s.execute(() -> { var l = s.overworld(); var p = new net.minecraft.core.BlockPos(Integer.parseInt(a[2]), Integer.parseInt(a[3]), Integer.parseInt(a[4])); com.xenomorph.XenoHiveTests.oldRamp(l, p, Integer.parseInt(a[5]), Integer.parseInt(a[6]), 140); }); }
            case "untunnel" -> { var s = Minecraft.getInstance().getSingleplayerServer(); s.execute(() -> { var t = com.xenomorph.HiveData.get(s.overworld()).tunneled; t.remove(new net.minecraft.core.BlockPos(Integer.parseInt(a[2]), Integer.parseInt(a[3]), Integer.parseInt(a[4])).asLong()); }); }
            case "hives" -> { var s = Minecraft.getInstance().getSingleplayerServer(); s.execute(() -> { var l = s.overworld(); com.xenomorph.HiveData.get(l).hives.forEach(h -> { StringBuilder o = new StringBuilder(); int[][] dd = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
                for (int[] d : dd) for (int from : new int[]{4, 8}) { int i = from; while (l.getBlockState(h.pos().offset(d[0] * i, i - from - 5, d[1] * i)).is(com.xenomorph.XenomorphMod.RESIN_STAIRS.get())) i++; if (i > from + 1) o.append(" ramp ").append(d[0]).append(",").append(d[1]).append(" steps=").append(i - from).append(" mouth=").append(h.pos().offset(d[0] * (i - 1), i - 1 - from - 4, d[1] * (i - 1)).toShortString()); }
                System.out.println("HIVE " + h.kind() + " " + h.pos().toShortString() + o + " cells=" + com.xenomorph.HiveData.get(l).life(h.pos()).cells); }); }); }
            case "move" -> each(x -> x.tac.set(com.xenomorph.entity.XenoTactics.Move.valueOf(a[2])));
            case "target" -> each(x -> x.setTarget(x.level().getNearestEntity(x.level().getEntitiesOfClass(LivingEntity.class, x.getBoundingBox().inflate(40), o -> !XenoEntity.isXeno(o) && !(o instanceof net.minecraft.world.entity.player.Player)), net.minecraft.world.entity.ai.targeting.TargetingConditions.forNonCombat().ignoreLineOfSight(), x, x.getX(), x.getY(), x.getZ())));
            case "die" -> each(LivingEntity::kill);
            default -> { }
        }
    }

    /** spin/walk are driven every server tick so NoAI actors can be posed deterministically. */
    @SubscribeEvent public static void server(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.START || spin == 0 && walk == 0) return;
        for (ServerLevel l : e.getServer().getAllLevels()) for (XenoEntity x : l.getEntitiesOfClass(XenoEntity.class, new AABB(-200, -64, -200, 200, 300, 200))) {
            if (spin != 0) { float y = x.getYRot() + spin; x.setYRot(y); x.setYBodyRot(y); x.setYHeadRot(y); }
            if (walk != 0) { double r = Math.toRadians(x.getYRot()); x.setPos(x.getX() - Math.sin(r) * walk, x.getY(), x.getZ() + Math.cos(r) * walk); }
        }
    }

    @SubscribeEvent public static void frame(TickEvent.RenderTickEvent e) throws Exception {
        if (e.phase != TickEvent.Phase.END || pending == null) return;
        String n = pending; pending = null;
        try (var im = Screenshot.takeScreenshot(Minecraft.getInstance().getMainRenderTarget())) { im.writeToFile(DIR.resolve(n + ".png")); }
    }
}
