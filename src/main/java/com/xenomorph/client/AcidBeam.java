package com.xenomorph.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.xenomorph.XenomorphMod;
import com.xenomorph.entity.Attack;
import com.xenomorph.entity.Caste;
import com.xenomorph.entity.XenoEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import static com.xenomorph.client.Anim.kf;
import static com.xenomorph.client.Anim.smooth;

/**
 * The Godzilla-morph's acid ray. Nothing here comes from the game's own effects: the plates light up from the tail to the neck, the ray is
 * a stack of eye-facing ribbons (glow, braided acid, white core, two lightning helices, shock rings), and where it lands acid splashes,
 * steams, eats into the faces around and, a moment later, erupts along the trace. Aim and reach come from XenoEntity.beam*, the same code
 * the server hurts and melts with. Sprites: tools/bake/beam.py, sounds: tools/gen_beam.py.
 */
@Mod.EventBusSubscriber(modid = XenomorphMod.ID, value = Dist.CLIENT)
final class AcidBeam {
    static final int HIT = Attack.ACID_BEAM.hit, BLAST = XenoEntity.BEAM_TICKS;
    /** Where the model's mouth and plates were last drawn, relative to the creature, and what its ray is doing. */
    static final class Rig { Vec3 mouth; final List<Vec3> plates = new ArrayList<>(); Vec3 last; int quiet, seen = -9, ticked = -1;
        /** Between the jaws, seen from the creature's feet; the server's idea of it while the body itself is not being drawn. */
        Vec3 at(XenoEntity e) { return mouth != null && clock - seen < 3 ? mouth : e.beamMouth().subtract(e.position()); }
    }
    private static final Map<Integer, Rig> RIGS = new HashMap<>();
    static Rig rig(XenoEntity e) { return RIGS.computeIfAbsent(e.getId(), k -> new Rig()); }

    // ------------------------------------------------------------------ course of the attack (t = ticks into it)
    static boolean on(XenoEntity e) { return e.caste == Caste.GODZILLAMORPH && e.attack() == Attack.ACID_BEAM && e.isAlive(); }
    /** How far up the back the light has climbed: 0 tail tip .. 1 neck. */
    static float climb(float t) { return kf(t, 0, -0.1f, 26, 1.1f); }
    /** Light of a plate at u (0 tail tip .. 1 neck); 1 = its idle best. */
    static float plate(float t, float u) {
        float c = climb(t), lit = smooth((c - u) / 0.08f), front = (float) Math.exp(-Math.pow((c - u) / 0.07f, 2)), end = smooth((t - HIT - BLAST) / 11f);
        return Mth.lerp(end, lit * (t < 28 ? 0.85f : t < HIT ? 0.85f + 0.9f * smooth((t - 28) / 3f) : 1.15f + 0.45f * Mth.sin(u * 16 - t * 1.15f)) + front * 0.9f, 0) + 0.4f * Math.max(1 - lit, end);
    }
    /** Plates push out one by one, slam back together just before the blast, then flutter in the recoil. */
    static float spread(float t, float u) { float out = smooth((climb(t) - u) / 0.12f), slam = smooth((t - 27) / 2.5f); return 1 + 0.32f * out * (1 - slam) + kf(t, 27, 0, 30, -0.10f, HIT, -0.10f, HIT + 2, 0.12f, HIT + BLAST, 0.06f, HIT + BLAST + 10, 0) * (t > HIT ? 1 + 0.5f * Mth.sin(t * 2.3f + u * 9) : 1); }
    /** Thickness of the ray n ticks after it broke out: a needle, a burst, the steady ray, a last flicker. */
    private static float power(float n) {
        if (n < 0 || n > BLAST + 5) return 0;
        return kf(n, 0, 0.18f, 1.2f, 0.3f, 3, 1.5f, 7, 1, BLAST - 4, 1, BLAST, 0.75f, BLAST + 2, 0.3f, BLAST + 5, 0) * (1 + 0.07f * Mth.sin(n * 2.7f) + 0.05f * Mth.sin(n * 4.9f + 1));
    }

    // ------------------------------------------------------------------ render states: vanilla's fogged full-bright shader, blended as premultiplied light
    private static final class Fx extends RenderType {
        private Fx() { super(null, null, null, 0, false, false, null, null); }
        static RenderType of(String n) {
            return create(XenomorphMod.ID + "_" + n, DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1 << 16, false, false, CompositeState.builder().setShaderState(RENDERTYPE_EYES_SHADER)
                    .setTextureState(new TextureStateShard(new ResourceLocation(XenomorphMod.ID, "textures/fx/" + n + ".png"), true, false))
                    .setTransparencyState(new TransparencyStateShard(XenomorphMod.ID + "_light", () -> { RenderSystem.enableBlend(); RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA); }, () -> { RenderSystem.disableBlend(); RenderSystem.defaultBlendFunc(); }))
                    .setCullState(NO_CULL).setWriteMaskState(COLOR_WRITE).createCompositeState(false));
        }
    }
    private static final RenderType FLOW = Fx.of("beam_flow"), CORE = Fx.of("beam_core"), HALO = Fx.of("beam_halo"), ARC = Fx.of("beam_arc"), SPRITES = Fx.of("sprites");
    private static final int GLOW = 0, FLARE = 1, SHOCK = 2, DROP = 3, VAPOUR = 4, SCAR = 8, RUBBLE = 12, POOL = 14, EMBER = 15;      // cells of sprites.png

    // ------------------------------------------------------------------ drawing, everything relative to the eye
    private static Matrix4f view; private static VertexConsumer vc; private static float R, G, B, A, veil;
    private static void tint(float r, float g, float b, float a) { R = r; G = g; B = b; A = a; }
    /** Acid light of strength k, whiter the hotter. By night it only adds; by day it also covers a little, or a blue sky would turn it cyan. */
    private static void acid(float k, float heat) { tint(k * (0.55f + 0.45f * heat), k, k * (0.16f + 0.74f * heat), k * veil); }
    private static void put(double x, double y, double z, float u, float v, float k) { vc.vertex(view, (float) x, (float) y, (float) z).color(clamp(R * k), clamp(G * k), clamp(B * k), clamp(A * k)).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(0xF000F0).normal(0, 1, 0).endVertex(); }
    private static float clamp(float f) { return Mth.clamp(f, 0, 1); }
    /** One sprite spanned by the half axes a and b. */
    private static void quad(int cell, Vec3 p, Vec3 a, Vec3 b) {
        float u = (cell & 3) / 4f + 0.002f, v = (cell >> 2) / 4f + 0.002f, w = 0.246f;
        put(p.x - a.x - b.x, p.y - a.y - b.y, p.z - a.z - b.z, u, v, 1); put(p.x + a.x - b.x, p.y + a.y - b.y, p.z + a.z - b.z, u + w, v, 1); put(p.x + a.x + b.x, p.y + a.y + b.y, p.z + a.z + b.z, u + w, v + w, 1); put(p.x - a.x + b.x, p.y - a.y + b.y, p.z - a.z + b.z, u, v + w, 1);
    }
    /** A billboard brought nearer without changing its place in the view, so that the ground does not slice through the light. */
    private static void near(int cell, Vec3 p, double size, float rot) { double k = 1 - Math.min(0.5, size * 0.6 / Math.max(0.1, p.length())); billboard(cell, p.scale(k), size * k, rot); }
    private static void billboard(int cell, Vec3 p, double size, float rot) {
        Vector3f x = Minecraft.getInstance().gameRenderer.getMainCamera().getLeftVector(), y = Minecraft.getInstance().gameRenderer.getMainCamera().getUpVector(); double c = Math.cos(rot) * size, s = Math.sin(rot) * size;
        quad(cell, p, new Vec3(x.x * c + y.x * s, x.y * c + y.y * s, x.z * c + y.z * s), new Vec3(y.x * c - x.x * s, y.y * c - x.y * s, y.z * c - x.z * s));
    }
    /** Ribbon through the points, turned to the eye; texture runs along it from v0, one tile per `tile` blocks. */
    private static void ribbon(List<Vec3> p, float[] half, float[] fade, float v0, float tile) {
        Vec3 ls = null; float lv = v0;
        for (int i = 0; i < p.size(); i++) {
            Vec3 q = p.get(i), d = p.get(Math.min(p.size() - 1, i + 1)).subtract(p.get(Math.max(0, i - 1))), s = d.cross(q); s = s.lengthSqr() < 1e-8 ? new Vec3(half[i], 0, 0) : s.normalize().scale(half[i]);
            float v = i == 0 ? v0 : lv + (float) q.distanceTo(p.get(i - 1)) / tile;
            if (i > 0) { Vec3 o = p.get(i - 1); put(o.x - ls.x, o.y - ls.y, o.z - ls.z, 0, lv, fade[i - 1]); put(o.x + ls.x, o.y + ls.y, o.z + ls.z, 1, lv, fade[i - 1]); put(q.x + s.x, q.y + s.y, q.z + s.z, 1, v, fade[i]); put(q.x - s.x, q.y - s.y, q.z - s.z, 0, v, fade[i]); }
            ls = s; lv = v;
        }
    }
    private static Vec3[] basis(Vec3 d) { Vec3 a = Math.abs(d.y) > 0.95 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0).cross(d).normalize(); return new Vec3[]{a, d.cross(a)}; }

    @SubscribeEvent public static void render(RenderLevelStageEvent ev) {
        if (ev.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        var mc = Minecraft.getInstance(); if (mc.level == null || RIGS.isEmpty() && ALIVE.isEmpty()) return;
        float pt = ev.getPartialTick(); Vec3 eye = ev.getCamera().getPosition(); view = ev.getPoseStack().last().pose(); var buf = mc.renderBuffers().bufferSource();
        float day = mc.level.getSkyDarken(pt); veil = 0.6f * day;                                    // 0.2 at night .. 1 at noon
        vc = buf.getBuffer(SPRITES); for (P p : ALIVE) if (p.kind == Kind.SCAR) p.draw(eye, pt);
        for (int id : RIGS.keySet()) if (mc.level.getEntity(id) instanceof XenoEntity e && on(e)) ray(e, RIGS.get(id), buf, eye, pt, day);
        vc = buf.getBuffer(SPRITES); for (P p : ALIVE) if (p.kind == Kind.VAPOUR || p.kind == Kind.RUBBLE) p.draw(eye, pt);
        for (P p : ALIVE) if (p.kind != Kind.VAPOUR && p.kind != Kind.RUBBLE && p.kind != Kind.SCAR) p.draw(eye, pt);
        buf.endBatch();
    }

    private static void ray(XenoEntity e, Rig rig, MultiBufferSource buf, Vec3 eye, float pt, float day) {
        float t = e.attackTick + pt, n = t - HIT, age = e.tickCount + pt, dark = 1 - 0.75f * day; Vec3 at = e.getPosition(pt).subtract(eye), mouth = at.add(rig.at(e));
        vc = buf.getBuffer(SPRITES);
        // ---- the plates shine into the air, light crackles where the front has got to
        for (int i = 0; i < rig.plates.size(); i++) { float u = i / (rig.plates.size() - 1f), k = Math.max(0, plate(t, u) - 0.4f); if (k > 0.02f) { acid(0.26f * k * (0.5f + 0.5f * dark), 0.1f); billboard(GLOW, at.add(rig.plates.get(i)), 1.5 + 2.2 * u + k * 0.8, 0); } }
        if (t < HIT + 2 && rig.plates.size() > 2) {
            vc = buf.getBuffer(ARC); RandomSource r = RandomSource.create((long) (age * 0.7f) * 77 + e.getId()); int front = Mth.clamp((int) (climb(t) * rig.plates.size()), 1, rig.plates.size() - 1);
            for (int k = 0; k < 3; k++) { int j = Mth.clamp(front - r.nextInt(4), 1, rig.plates.size() - 1); acid(0.9f, 0.6f); bolt(r, at.add(rig.plates.get(j - 1)), at.add(rig.plates.get(Math.max(0, j - 1 - r.nextInt(2)) + 1)), 0.32f); }
            vc = buf.getBuffer(SPRITES);
        }
        // ---- acid gathering in the throat, swallowed to a point, then the muzzle
        float gather = kf(t, 6, 0, 27, 1, 31, 0.35f, HIT, 0.5f, HIT + 1.5f, 2.1f, HIT + 7, 1.15f, HIT + BLAST, 0.9f, HIT + BLAST + 9, 0) * (1 + 0.12f * Mth.sin(age * 1.9f));
        if (gather > 0.01f) { Vec3 f = mouth.add(e.beamDir(Math.max(0, n)).scale(0.7)); acid(0.9f * gather, 0.12f); billboard(GLOW, f, 3.0 * gather + 0.6, 0); acid(Math.min(1, gather), 1); billboard(GLOW, f, 0.95 * gather, 0); acid(0.65f * gather, 0.6f); billboard(FLARE, f, 3.4 * gather, age * 0.21f); billboard(FLARE, f, 2.4 * gather, -age * 0.34f); }
        float w = power(n); if (w <= 0) return;

        Vec3 dir = e.beamDir(Math.min(n, BLAST)), from = e.beamMouth(); BlockHitResult hit = e.beamHit(from, dir); boolean miss = hit.getType() == HitResult.Type.MISS;
        Vec3 end = hit.getLocation().subtract(eye); double full = end.distanceTo(mouth), len = Math.min(full, 2 + n * 14); boolean landed = !miss && len >= full - 0.1; Vec3 d = end.subtract(mouth).normalize(), tip = mouth.add(d.scale(len)); Vec3[] ax = basis(d);
        int m = Mth.clamp((int) (len / 0.8), 4, 60); List<Vec3> line = new ArrayList<>(m + 1); float[] one = new float[m + 1], fade = new float[m + 1], hw = new float[m + 1];
        for (int i = 0; i <= m; i++) {
            double s = len * i / m, wob = 0.07 * Math.min(1, s / 6) * Math.min(1, (len - s) / 3); line.add(mouth.add(d.scale(s)).add(ax[0].scale(wob * Mth.sin((float) s * 0.9f - age * 2.1f))).add(ax[1].scale(wob * Mth.sin((float) s * 0.7f - age * 1.7f + 2))));
            fade[i] = miss ? smooth((float) (len - s) / 16f) : len < full ? smooth((float) (len - s) / 3f) : 1;
            one[i] = w * (0.34f + 0.66f * smooth((float) s / 3.5f)) * (1 + 0.10f * Mth.sin((float) s * 1.15f - age * 2.6f) + (landed ? 0.35f * smooth(1 - (float) (len - s) / 3f) : 0));                      // narrow between the jaws, flaring against whatever stops it
        }
        // ---- light thrown on the ground below
        for (double s = 1.5; s < len; s += 3) {
            Vec3 p = mouth.add(d.scale(s)).add(eye); int gy = e.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(p.x), Mth.floor(p.z)); double dh = p.y - gy; if (dh < 0 || dh > 13) continue;
            float k = (float) (1 - dh / 13); acid(0.42f * w * k * k * (0.35f + 0.65f * dark), 0.05f); double sz = 3.2 + dh * 0.45; quad(POOL, new Vec3(p.x - eye.x, gy + 0.07 - eye.y, p.z - eye.z), new Vec3(sz, 0, 0), new Vec3(0, 0, sz));
        }
        // ---- the ray, from the outside in
        vc = buf.getBuffer(HALO); for (int i = 0; i <= m; i++) hw[i] = 5.2f * one[i]; float hk = 0.55f + 0.45f * dark; tint(hk, hk, hk, day); ribbon(line, hw, fade, -age * 0.10f, 26);
        vc = buf.getBuffer(ARC); for (int k = 0; k < 2; k++) helix(line, one, fade, ax, age, k * Mth.PI, w, true);
        vc = buf.getBuffer(FLOW); for (int i = 0; i <= m; i++) hw[i] = 2.7f * one[i]; tint(0.72f, 0.72f, 0.72f, 0.4f); ribbon(line, hw, fade, -age * 0.21f, 17); for (int i = 0; i <= m; i++) hw[i] = -1.9f * one[i]; tint(1, 1, 1, 0.85f); ribbon(line, hw, fade, -age * 0.33f, 11);
        vc = buf.getBuffer(CORE); for (int i = 0; i <= m; i++) hw[i] = 0.92f * one[i]; tint(1, 1, 1, 1); ribbon(line, hw, fade, -age * 0.47f, 9);
        vc = buf.getBuffer(ARC); for (int k = 0; k < 2; k++) helix(line, one, fade, ax, age, k * Mth.PI, w, false);
        vc = buf.getBuffer(SPRITES);
        for (double s = 1; s < len; s += 2.2) { Vec3 p = mouth.add(d.scale(s)); float c = (float) Math.abs(p.normalize().dot(d)); if (c < 0.6f) continue; float k = (c - 0.6f) / 0.4f * w * fade[(int) (s / len * m)]; acid(0.34f * k * k, 0.5f); billboard(GLOW, p, 2.0 * w, 0); }                 // looked at end-on a ribbon thins out: discs of light fill it
        for (int k = 0; k < 4; k++) { double s = (age * 1.7 + k * 13) % 52; if (s > len) continue; float f = (float) s / 52, z = (1.0f + 1.9f * f) * w; acid(0.55f * (1 - f) * w, 0.2f); quad(SHOCK, mouth.add(d.scale(s)), ax[0].scale(z), ax[1].scale(z)); }                                      // rings of pressure racing down it
        if (n < 9) for (int k = 0; k < 2; k++) { float f = (n - k * 1.6f) / 7.5f; if (f <= 0 || f >= 1) continue; float z = 1 + (k == 0 ? 10 : 6) * (1 - (1 - f) * (1 - f)); acid(1.0f * (1 - f) * (1 - f), 0.45f); quad(SHOCK, mouth.add(d.scale(1.2 + 5 * f * k)), ax[0].scale(z), ax[1].scale(z)); }   // it breaks out
        if (!landed) return;
        // ---- where it lands
        Vec3 no = Vec3.atLowerCornerOf(hit.getDirection().getNormal()), s0 = tip.add(no.scale(0.12)); Vec3[] f = basis(no); float fl = 1 + 0.14f * Mth.sin(age * 3.3f);
        acid(0.55f * w * (0.45f + 0.55f * dark), 0.05f); quad(POOL, tip.add(no.scale(0.09)), f[0].scale(9), f[1].scale(9));
        for (int k = 0; k < 3; k++) { float q = (age * 0.13f + k / 3f) % 1, z = 0.8f + 5.2f * q; acid(0.85f * (1 - q) * (1 - q) * w, 0.3f); quad(SHOCK, s0.add(no.scale(0.25 * q)), f[0].scale(z), f[1].scale(z)); }
        Vec3 q = tip.subtract(d.scale(0.5)); acid(0.62f * w, 0.15f); near(GLOW, q, 5.2 * fl * w, 0); tint(w, w, 0.92f * w, 0.85f * w); near(GLOW, q, 1.9 * fl * w, 0); acid(0.8f * w, 0.7f); near(FLARE, q, 5.5 * fl * w, (int) age * 1.7f); near(FLARE, q, 4 * w, (int) age * -2.3f);
    }
    /** Lightning wound round the ray; the half behind it is drawn before the core, the rest after. */
    private static void helix(List<Vec3> line, float[] one, float[] fade, Vec3[] ax, float age, float phase, float w, boolean behind) {
        List<Vec3> p = new ArrayList<>(); int m = line.size() - 1; float[] h = new float[m * 2 + 1], f = new float[m * 2 + 1]; double step = line.get(0).distanceTo(line.get(m)) / m;
        for (int i = 0; i <= m * 2; i++) {
            int j = i / 2; Vec3 c = i % 2 == 0 ? line.get(j) : line.get(j).lerp(line.get(j + 1), 0.5); float s = (float) (step * i / 2), a = s * 0.62f - age * 1.25f + phase, r = 1.02f * one[j] * (1 + 0.28f * Mth.sin(s * 0.41f + age * 0.5f + phase)); Vec3 o = ax[0].scale(Math.cos(a) * r).add(ax[1].scale(Math.sin(a) * r)); p.add(c.add(o));
            h[i] = 0.42f * w; f[i] = o.dot(c) > 0 == behind ? fade[j] * 0.85f : 0;                    // o·c > 0: beyond the axis as seen from the eye at the origin
        }
        tint(1, 1, 1, 0.5f); ribbon(p, h, f, -age * 0.3f + phase, 7);
    }
    private static void bolt(RandomSource r, Vec3 a, Vec3 b, float half) { List<Vec3> p = new ArrayList<>(); float[] h = new float[6], f = new float[6]; for (int i = 0; i < 6; i++) { double k = i / 5.0, j = i % 5 == 0 ? 0 : 0.9; p.add(a.lerp(b, k).add((r.nextDouble() - 0.5) * j, (r.nextDouble() - 0.2) * j, (r.nextDouble() - 0.5) * j)); h[i] = half; f[i] = 1; } ribbon(p, h, f, r.nextFloat(), 6); }

    // ------------------------------------------------------------------ what flies, steams and burns
    private enum Kind { MOTE, DROP, EMBER, VAPOUR, RUBBLE, RING, FLASH, SCAR }
    private static final int CAP = 1400;
    private static final List<P> ALIVE = new ArrayList<>();
    private record Burst(Vec3 at, Vec3 normal, int due) { }
    private static final List<Burst> DUE = new ArrayList<>();
    static int clock; private static float shake, shakeO; private static ClientLevel world;

    private static final class P {
        final Kind kind; Vec3 p, o, v; final int life, cell; int age; float size, grow, rot, spin, grav, drag = 1, k = 1, light = 1; Vec3 normal; Rig home; XenoEntity owner; BlockPos on; Direction face;
        P(Kind kind, int cell, Vec3 p, Vec3 v, int life, float size) { this.kind = kind; this.cell = cell; this.p = this.o = p; this.v = v; this.life = Math.max(2, life); this.size = size; }
        P set(float grow, float spin, float grav, float drag) { this.grow = grow; this.spin = spin; this.grav = grav; this.drag = drag; return this; }
        boolean tick(ClientLevel w) {
            o = p; rot += spin; size += grow; if (++age >= life) return false;
            switch (kind) {
                case MOTE -> { if (!on(owner)) return false; Vec3 m = owner.position().add(home.at(owner)); float f = (float) age / life; p = p.lerp(m, 0.05 + 0.35 * f * f).add(v.scale(1 - f)); v = v.yRot(0.25f); if (p.distanceToSqr(m) < 0.3) return false; }
                case SCAR -> { return w.getBlockState(on).isFaceSturdy(w, on, face); }                                                     // what it burnt into is gone
                case RING, FLASH -> p = p.add(v);
                default -> {
                    v = v.scale(drag).add(0, -grav, 0); Vec3 q = p.add(v); BlockPos b = BlockPos.containing(q);
                    if (kind != Kind.VAPOUR && w.getBlockState(b).isCollisionShapeFullBlock(w, b)) {
                        if (kind != Kind.DROP) { v = new Vec3(v.x * 0.5, Math.abs(v.y) * 0.3, v.z * 0.5); return age < life - 6 || kind == Kind.RUBBLE; }
                        if (w.random.nextInt(6) == 0) { BlockHitResult h = w.clip(new ClipContext(p, q.add(v), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, null)); if (h.getType() != HitResult.Type.MISS) scar(w, h, 40, 0.2f + w.random.nextFloat() * 0.15f, 0.7f); }
                        return false;
                    }
                    p = q;
                }
            }
            return true;
        }
        void draw(Vec3 eye, float pt) {
            float f = (age + pt) / life, z = size + grow * pt; Vec3 q = o.lerp(p, pt).subtract(eye); if (f >= 1) return;
            switch (kind) {
                case MOTE, DROP -> {
                    Vec3 dv = p.subtract(o); double sp = Math.max(0.02, dv.length()); Vec3 d = dv.lengthSqr() < 1e-7 ? new Vec3(0, -1, 0) : dv.normalize(), s = d.cross(q).normalize().scale(z); if (kind == Kind.MOTE) acid(k * smooth(f * 5), 0.5f); else tint(0.80f * k, k, 0.30f * k, 0.75f * smooth((1 - f) * 4));
                    if (kind == Kind.DROP && f > 0.75f) { float c = (1 - f) * 4; R *= c; G *= c; B *= c; } quad(DROP, q, s, d.scale(z * 1.4 + Math.min(0.7, sp * 0.7)));
                }
                case EMBER -> { float c = k * smooth(f * 6) * (1 - f) * (0.7f + 0.3f * Mth.sin((age + pt) * 1.9f + rot)); acid(c, 0.55f * (1 - f)); billboard(EMBER, q, z, 0); }
                case VAPOUR -> { float al = k * smooth(f * 7) * (float) Math.pow(1 - f, 1.3), hot = (float) Math.pow(Math.max(0, 1 - f * 3.2f), 2) * 0.85f, g = light * 0.86f; tint(al * Mth.lerp(hot, g * 0.88f, 0.62f), al * Mth.lerp(hot, g, 1), al * Mth.lerp(hot, g * 0.74f, 0.22f), al * (1 - 0.35f * hot)); billboard(cell, q, z, rot + spin * pt); }
                case RUBBLE -> { float al = smooth((1 - f) * 5), hot = (float) Math.pow(1 - f, 3); tint(al * (0.16f * light + 0.45f * hot), al * (0.17f * light + 0.75f * hot), al * (0.13f * light + 0.10f * hot), al); billboard(cell, q, z, rot + spin * pt); }
                case RING -> { Vec3[] ax = basis(normal); acid(k * (1 - f) * (1 - f), 0.35f * (1 - f)); quad(SHOCK, q, ax[0].scale(z), ax[1].scale(z)); }
                case FLASH -> { float c = k * (1 - f) * (1 - f); acid(c, 0.4f * (1 - f)); near(cell, q, z, rot); }
                case SCAR -> {                                                                      // white hot, acid green, then a dull stain
                    Vec3[] ax = basis(normal); Vec3 a = ax[0].scale(Math.cos(rot) * z).add(ax[1].scale(Math.sin(rot) * z)), b = ax[1].scale(Math.cos(rot) * z).subtract(ax[0].scale(Math.sin(rot) * z)); float hot = k * (1 - f) * (1 - f) * (0.86f + 0.14f * Mth.sin((age + pt) * 0.7f + rot * 5)), al = 0.62f * k * k * smooth((1 - f) * 4);
                    tint(0.06f * al * light + 0.60f * hot * hot * hot + 0.30f * hot, 0.07f * al * light + 1.0f * hot, 0.04f * al * light + 0.42f * hot * hot * hot * hot + 0.03f * hot, al); quad(cell, q, a, b);
                }
            }
        }
    }
    private static P add(P p) { if (ALIVE.size() < CAP) ALIVE.add(p); return p; }
    private static Vec3 rnd(RandomSource r, double k) { return new Vec3((r.nextDouble() - 0.5) * 2 * k, (r.nextDouble() - 0.5) * 2 * k, (r.nextDouble() - 0.5) * 2 * k); }
    private static float lit(ClientLevel w, Vec3 p) { BlockPos b = BlockPos.containing(p); return Mth.clamp(Math.max(w.getBrightness(LightLayer.BLOCK, b), w.getBrightness(LightLayer.SKY, b) * w.getSkyDarken(1)) / 15f, 0.12f, 1); }
    private static void vapour(ClientLevel w, Vec3 at, Vec3 v, float size, int life, float k) { P p = add(new P(Kind.VAPOUR, VAPOUR + w.random.nextInt(4), at, v, life + w.random.nextInt(life / 2 + 1), size).set(size * 0.045f, (w.random.nextFloat() - 0.5f) * 0.06f, -0.0035f, 0.93f)); p.k = k; p.rot = w.random.nextFloat() * 6; p.light = lit(w, at); }
    private static void drops(ClientLevel w, Vec3 at, Vec3 n, int c, double speed) { var r = w.random; for (int i = 0; i < c; i++) add(new P(Kind.DROP, DROP, at, n.scale(speed * (0.35 + r.nextDouble())).add(rnd(r, speed * 0.75)), 22 + r.nextInt(26), 0.07f + r.nextFloat() * 0.13f).set(0, 0, 0.055f, 0.985f)); }
    private static void rubble(ClientLevel w, Vec3 at, Vec3 n, int c) { var r = w.random; for (int i = 0; i < c; i++) { P p = add(new P(Kind.RUBBLE, RUBBLE + r.nextInt(2), at.add(rnd(r, 0.8)), n.scale(0.25 + r.nextDouble() * 0.5).add(rnd(r, 0.35)).add(0, 0.25, 0), 34 + r.nextInt(30), 0.14f + r.nextFloat() * 0.26f).set(0, (r.nextFloat() - 0.5f) * 0.8f, 0.06f, 0.98f)); p.light = lit(w, at); } }
    private static void ember(ClientLevel w, Vec3 at, double spread, int c) { var r = w.random; for (int i = 0; i < c; i++) add(new P(Kind.EMBER, EMBER, at.add(rnd(r, spread)), rnd(r, 0.14).add(0, 0.05, 0), 24 + r.nextInt(34), 0.10f + r.nextFloat() * 0.14f).set(-0.001f, 0, -0.004f, 0.96f)); }
    /** Acid eating into one whole face of a block, so the stains join up and never hang over an edge; or, under half a block, a splash somewhere on it. */
    private static void scar(ClientLevel w, BlockHitResult h, int life, float size, float heat) {
        BlockPos b = h.getBlockPos(); Direction f = h.getDirection(); if (!w.getBlockState(b).isFaceSturdy(w, b, f)) return;
        if (size > 0.5f) for (P q : ALIVE) if (q.kind == Kind.SCAR && q.size > 0.5f && q.face == f && q.on.equals(b)) { q.age = Math.min(q.age, q.life / 4); return; }
        Vec3 n = Vec3.atLowerCornerOf(f.getNormal()), c = Vec3.atCenterOf(b); if (size < 0.5f) { double m = 0.5 - size; Vec3 o = h.getLocation().subtract(c); c = c.add(Mth.clamp(o.x, -m, m) * (1 - Math.abs(n.x)), Mth.clamp(o.y, -m, m) * (1 - Math.abs(n.y)), Mth.clamp(o.z, -m, m) * (1 - Math.abs(n.z))); }
        P p = add(new P(Kind.SCAR, SCAR + w.random.nextInt(4), c.add(n.scale(0.51 + w.random.nextDouble() * 0.02)), Vec3.ZERO, life + w.random.nextInt(life), size)); p.normal = n; p.k = heat; p.on = b; p.face = f; p.rot = w.random.nextInt(4) * Mth.HALF_PI; p.light = lit(w, p.p);
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent ev) {
        var mc = Minecraft.getInstance(); if (ev.phase != TickEvent.Phase.END || mc.isPaused()) return;
        if (mc.level != world) { world = mc.level; ALIVE.clear(); DUE.clear(); RIGS.clear(); shake = shakeO = 0; }
        if (world == null) return;
        clock++; shakeO = shake; shake *= 0.86f; float much = switch (mc.options.particles().get()) { case ALL -> 1; case DECREASED -> 0.5f; case MINIMAL -> 0.2f; };
        for (var en : world.entitiesForRendering()) if (en instanceof XenoEntity x && on(x)) rig(x);
        for (var it = RIGS.entrySet().iterator(); it.hasNext(); ) { var r = it.next(); if (!(world.getEntity(r.getKey()) instanceof XenoEntity e) || !on(e)) { if (++r.getValue().quiet > 40) it.remove(); } else { Rig g = r.getValue(); g.quiet = 0; if (g.ticked == e.tickCount) e.catchUp(0); g.ticked = e.tickCount; act(e, g, much); } }      // the ray goes on while a culling mod has put the body to sleep
        for (Iterator<Burst> it = DUE.iterator(); it.hasNext(); ) { Burst b = it.next(); if (clock >= b.due) { it.remove(); erupt(b, much); } }
        for (int i = ALIVE.size() - 1; i >= 0; i--) if (!ALIVE.get(i).tick(world)) { ALIVE.set(i, ALIVE.get(ALIVE.size() - 1)); ALIVE.remove(ALIVE.size() - 1); }
    }
    private static void jolt(Vec3 at, float k, double reach) { var pl = Minecraft.getInstance().player; if (pl != null) shake = Math.min(1.6f, Math.max(shake, k * (float) Math.max(0, 1 - pl.position().distanceTo(at) / reach))); }
    /** One tick of a creature breathing its ray. */
    private static void act(XenoEntity e, Rig rig, float much) {
        ClientLevel w = world; var r = w.random; int t = e.attackTick, n = t - HIT; Vec3 mouth = e.position().add(rig.at(e));
        if (t > 5 && t < 30) for (int i = 0; i < much * (2 + t / 4f); i++) {                         // acid drawn out of the air, spiralling in
            Vec3 off = rnd(r, 1).normalize().scale(4 + r.nextDouble() * 5); P p = add(new P(Kind.MOTE, DROP, mouth.add(off), off.cross(new Vec3(0, 1, 0)).scale(0.035), 12 + r.nextInt(8), 0.06f + r.nextFloat() * 0.09f)); p.home = rig; p.owner = e; p.k = 0.9f;
        }
        if (t < HIT && t > 3 && !rig.plates.isEmpty()) { Vec3 p = e.position().add(rig.plates.get(Mth.clamp((int) (climb(t) * rig.plates.size()), 0, rig.plates.size() - 1))); ember(w, p, 0.5, Math.round(3 * much)); if (t % 3 == 0) vapour(w, p, new Vec3(0, 0.05, 0), 0.6f, 24, 0.28f); }
        if (t < HIT) jolt(mouth, 0.10f + 0.12f * t / HIT, 40);
        if (n < 0) { rig.last = null; return; }
        if (n >= BLAST) { if (n < BLAST + 12 && much > 0.3f) for (int i = 0; i < 2; i++) vapour(w, mouth.add(rnd(r, 0.3)), e.beamDir(BLAST).scale(0.12).add(0, 0.06, 0), 0.6f, 34, 0.5f); return; }          // smoke curls out of the jaws
        Vec3 dir = e.beamDir(n), from = e.beamMouth(); BlockHitResult hit = e.beamHit(from, dir); Vec3 end = hit.getLocation(); double len = end.distanceTo(mouth); Vec3 d = end.subtract(mouth).normalize(); Vec3[] ax = basis(d);
        if (n == 0) { jolt(mouth, 1.5f, 70); for (int i = 0; i < 26 * much; i++) { double a = r.nextDouble() * Math.PI * 2; Vec3 o = ax[0].scale(Math.cos(a)).add(ax[1].scale(Math.sin(a))); vapour(w, mouth.add(o.scale(0.5)), o.scale(0.45 + r.nextDouble() * 0.35).subtract(d.scale(0.1)), 0.9f, 26, 0.5f); } drops(w, mouth.add(d), d, (int) (30 * much), 0.7); }
        jolt(mouth, 0.42f, 60);
        for (int i = 0; i < much * 7; i++) { double s = r.nextDouble() * Math.min(len, 2 + n * 14), a = r.nextDouble() * Math.PI * 2; Vec3 o = ax[0].scale(Math.cos(a)).add(ax[1].scale(Math.sin(a))), p = mouth.add(d.scale(s)).add(o.scale(0.7)); if (i % 2 == 0) add(new P(Kind.DROP, DROP, p, d.scale(0.45 + r.nextDouble() * 0.5).add(o.scale(0.16)), 26, 0.05f + r.nextFloat() * 0.07f).set(0, 0, 0.04f, 0.97f)); else ember(w, p, 0.3, 1); }          // spray torn off the ray
        for (LivingEntity v : w.getEntitiesOfClass(LivingEntity.class, new AABB(mouth, end).inflate(2), v -> v != e && !e.friendly(v))) {      // flesh in the way boils
            Vec3 c = v.getBoundingBox().getCenter(); if (mouth.add(d.scale(Mth.clamp(c.subtract(mouth).dot(d), 0, len))).distanceTo(c) > 1.6 + v.getBbWidth()) continue;
            Vec3 at = new Vec3(v.getRandomX(0.6), v.getRandomY(), v.getRandomZ(0.6)); vapour(w, at, new Vec3(0, 0.1, 0), 0.5f, 26, 0.6f); ember(w, at, 0.3, 2); drops(w, at, d.scale(0.5).add(0, 0.6, 0), Math.round(2 * much), 0.4);
        }
        if (hit.getType() == HitResult.Type.MISS || 2 + n * 14 < len) return;
        Vec3 no = Vec3.atLowerCornerOf(hit.getDirection().getNormal()), at = end.add(no.scale(0.3)), out = no.scale(1.1).subtract(d.scale(0.5)).normalize(); jolt(end, 0.7f, 34);
        drops(w, at, out, (int) (9 * much), 0.55); ember(w, at, 1.2, (int) (5 * much)); if (n % 2 == 0) rubble(w, at, out, Math.round(2 * much));
        for (int i = 0; i < 3 * much; i++) vapour(w, at.add(rnd(r, 1.1)), out.scale(0.12 + r.nextDouble() * 0.18).add(rnd(r, 0.08)).add(0, 0.05, 0), 1.0f + r.nextFloat(), 44, 0.55f);
        for (int i = 0; i < 8; i++) { Vec3 s = end.subtract(d.scale(1.4)); BlockHitResult h = w.clip(new ClipContext(s, s.add(rnd(r, 1).normalize().scale(1.5 + 5 * r.nextDouble() * r.nextDouble() + 1.5)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, e)); if (h.getType() != HitResult.Type.MISS) scar(w, h, 70, 0.62f, 1 - (float) h.getLocation().distanceTo(end) / 7); }
        if (rig.last == null || rig.last.distanceTo(end) > 2.4 || n % 8 == 0) { rig.last = end; DUE.add(new Burst(end, no, clock + 9 + r.nextInt(3))); }
    }
    /** The ground gives a moment after the ray has passed. */
    private static void erupt(Burst b, float much) {
        ClientLevel w = world; var r = w.random; Vec3 up = b.normal.add(0, 0.7, 0).normalize(), at = b.at.add(b.normal.scale(0.4));
        P p = add(new P(Kind.RING, SHOCK, at, Vec3.ZERO, 9, 1).set(0.95f, 0, 0, 1)); p.normal = b.normal; p.k = 0.8f;
        P f = add(new P(Kind.FLASH, GLOW, at, Vec3.ZERO, 8, 5.5f)); f.k = 0.9f; f = add(new P(Kind.FLASH, FLARE, at, Vec3.ZERO, 6, 5f)); f.rot = r.nextFloat() * 6;
        for (int i = 0; i < 13 * much; i++) vapour(w, at.add(rnd(r, 0.7)), up.scale(0.15 + 0.055 * i / Math.max(much, 0.3)).add(rnd(r, 0.09)), 1.0f + r.nextFloat() * 0.9f, 46, 0.6f);
        drops(w, at, up, (int) (24 * much), 0.75); rubble(w, at, up, (int) (7 * much)); ember(w, at, 1.4, (int) (12 * much)); jolt(at, 0.6f, 36);
        w.playLocalSound(at.x, at.y, at.z, XenomorphMod.BEAM_BURST.get(), SoundSource.HOSTILE, 3.5f, 0.8f + r.nextFloat() * 0.35f, true);
    }

    @SubscribeEvent public static void quake(ViewportEvent.ComputeCameraAngles ev) {
        float pt = (float) ev.getPartialTick(), k = Mth.lerp(pt, shakeO, shake) * Minecraft.getInstance().options.screenEffectScale().get().floatValue(), a = clock + pt; if (k < 0.01f) return;     // follows the accessibility slider for screen effects
        ev.setPitch(ev.getPitch() + k * (0.9f * Mth.sin(a * 2.3f) + 0.5f * Mth.sin(a * 4.1f))); ev.setYaw(ev.getYaw() + k * (0.7f * Mth.sin(a * 2.9f + 1) + 0.4f * Mth.sin(a * 5.3f))); ev.setRoll(ev.getRoll() + k * 0.8f * Mth.sin(a * 1.9f + 2));
    }
}
