package com.xenomorph.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.xenomorph.entity.ChestbursterEntity;
import com.xenomorph.entity.FacehuggerEntity;
import com.xenomorph.entity.XenoEggEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.util.Mth;

import static com.xenomorph.client.Anim.*;

/** Facehugger, chestburster and egg models. */
final class SmallModels {
    private SmallModels() {}
    static final int TEX = 256;
    private static CubeListBuilder part(int hint, float x, float y, float z, float w, float h, float d) { return CubeListBuilder.create().texOffs(hint, 0).addBox(x, y, z, w, h, d); }
    private static void put(java.util.Map<String, java.util.List<Sculpt.Loft>> m, String path, Sculpt.Loft l) { m.computeIfAbsent(path, k -> new java.util.ArrayList<>()).add(l); }
    /** Ellipsoid lying along z. */
    private static Sculpt.Loft blob(int kind, float cx, float cy, float z0, float z1, float hw, float up, float down) {
        int n = 7; float[][][] g = new float[n][][];
        for (int i = 0; i < n; i++) { float t = i / (n - 1f), r = Mth.sqrt(Math.max(0.05f, 1 - (2 * t - 1) * (2 * t - 1))); g[i] = XenoModel.oval(10, cx, cy, z0 + (z1 - z0) * t, hw * r, up * r, down * r, 0.95f); }
        return new Sculpt.Loft(kind, g, true, true);
    }

    // ============================================================ FACEHUGGER
    static class Hugger extends EntityModel<FacehuggerEntity> {
        final ModelPart root, body, sac;
        final ModelPart[][] leg = new ModelPart[8][3];
        final ModelPart[] tail = new ModelPart[6];
        final ModelPart wingL, wingR;   // membrane wings, shown only on the flying variant
        final Sculpt sculpt;
        Hugger(ModelPart r) {
            root = r; sculpt = new Sculpt(r, TEX, lofts()); body = r.getChild("body"); sac = body.getChild("sac"); wingL = body.getChild("wingL"); wingR = body.getChild("wingR");
            for (int i = 0; i < 8; i++) { ModelPart p = body.getChild("leg" + i); leg[i][0] = p; leg[i][1] = p.getChild("m"); leg[i][2] = leg[i][1].getChild("t"); }
            ModelPart p = body.getChild("tail0"); tail[0] = p;
            for (int i = 1; i < 6; i++) { p = p.getChild("tail" + i); tail[i] = p; }
        }
        /** Flattened ribbed body, twin air sacs at the hips, eight long knuckled fingers and a segmented strangling tail. */
        static java.util.Map<String, java.util.List<Sculpt.Loft>> lofts() {
            var m = Sculpt.lofts();
            put(m, "body", XenoModel.beam(Sculpt.TRUNK, new float[][]{{-5.2f, 0.9f, -1.0f, 0.1f}, {-4.2f, 2.0f, -1.7f, 0.6f}, {-2.2f, 3.0f, -2.4f, 1.0f}, {0.4f, 3.1f, -2.6f, 1.1f}, {2.8f, 2.4f, -2.2f, 0.9f}, {4.8f, 1.6f, -1.6f, 0.9f}, {6.0f, 1.0f, -1.0f, 0.8f}}, 15, 14, 1, 0.9f));
            for (int sg = -1; sg <= 1; sg += 2) { put(m, "body/sac", blob(Sculpt.FLESH, sg * 2.5f, 0.1f, -3.2f, 2.6f, 1.6f, 1.5f, 1.2f)); put(m, "body", blob(Sculpt.HULL, sg * 1.1f, -1.9f, -4.0f, 1.6f, 0.7f, 0.7f, 0.5f)); }
            put(m, "body", blob(Sculpt.FLESH, 0, 1.0f, -2.6f, 2.2f, 1.3f, 0.6f, 0.9f));                       // underside: the feeding organ
            return m;
        }
        static LayerDefinition create() {
            MeshDefinition m = new MeshDefinition(); PartDefinition r = m.getRoot();
            CubeListBuilder spine = CubeListBuilder.create(); for (int i = 0; i < 6; i++) spine.texOffs(Sculpt.BONE, 0).addBox(-0.5f, -3.0f + Math.abs(i - 2.6f) * 0.28f, -3.8f + i * 1.45f, 1, 1.1f, 1.1f);
            PartDefinition body = r.addOrReplaceChild("body", spine, PartPose.offset(0, 19.6f, 0));
            body.addOrReplaceChild("sac", CubeListBuilder.create(), PartPose.offset(0, 0, 3.5f));
            body.addOrReplaceChild("wingL", part(Sculpt.MEMBRANE, 0, -0.2f, -3, 9, 0.4f, 6), PartPose.offset(2, -2.0f, 0));
            body.addOrReplaceChild("wingR", part(Sculpt.MEMBRANE, -9, -0.2f, -3, 9, 0.4f, 6), PartPose.offset(-2, -2.0f, 0));
            for (int i = 0; i < 8; i++) {
                int side = i < 4 ? 1 : -1, k = i % 4; float len = k == 0 || k == 3 ? 0.9f : 1;
                PartDefinition l = body.addOrReplaceChild("leg" + i, part(Sculpt.BONE, side > 0 ? -0.8f : -4f * len, -0.62f, -0.62f, 0.8f + 4f * len, 1.24f, 1.24f), PartPose.offset(side * 2.2f, -0.3f, -3.1f + k * 2.0f));
                PartDefinition mid = l.addOrReplaceChild("m", part(Sculpt.BONE, side > 0 ? -0.45f : -4.6f * len, -0.52f, -0.52f, 0.45f + 4.6f * len, 1.04f, 1.04f), PartPose.offset(side * 3.9f * len, 0, 0));
                mid.addOrReplaceChild("t", part(Sculpt.CLAW, side > 0 ? -0.4f : -4.8f * len, -0.45f, -0.45f, 0.4f + 4.8f * len, 0.9f, 0.9f), PartPose.offset(side * 4.5f * len, 0, 0));
            }
            PartDefinition t = body.addOrReplaceChild("tail0", part(Sculpt.BONE, -1.1f, -1.0f, -0.6f, 2.2f, 2.0f, 5.8f), PartPose.offset(0, -0.1f, 5));
            for (int i = 1; i < 6; i++) { float w = 1.9f - i * 0.24f; t = t.addOrReplaceChild("tail" + i, part(i == 5 ? Sculpt.SPIKE : Sculpt.BONE, -w / 2, -w / 2, -0.3f, w, w, i == 5 ? 6.5f : 5.5f), PartPose.offset(0, 0, 5)); }
            return LayerDefinition.create(m, TEX, TEX);
        }
        @Override public void setupAnim(FacehuggerEntity e, float ls, float amt, float age, float yaw, float pitch) {
            root.getAllParts().forEach(ModelPart::resetPose);
            float pt = Minecraft.getInstance().getFrameTime();
            boolean att = e.isAttached();
            int lt = e.leapTick();
            float leapT = lt > 0 ? lt + pt : 0;
            float ph = ls * 1.7f;
            float spd = Mth.clamp(amt * 2, 0, 1);
            float air = lt > 0 ? smooth(leapT / 3f) : 0;
            float wrap = att ? 1 : 0;
            float pulse = Mth.sin(age * 0.18f);
            boolean fly = e.variant() == 5 && !att; wingL.visible = wingR.visible = fly;
            if (fly) { float fl = Mth.sin(age * 1.6f) * 0.7f; wingL.zRot = -0.2f + fl; wingR.zRot = 0.2f - fl; }
            sac.zScale = 1 + 0.12f * pulse; sac.yScale = 1 + 0.2f * pulse * (att ? 2.5f : 1);
            for (int i = 0; i < 8; i++) {
                int side = i < 4 ? 1 : -1; int k = i % 4;
                float cyc = ph + k * 0.9f + (i < 4 ? 0 : Mth.PI) + (k % 2) * Mth.PI;
                float sw = Mth.sin(cyc) * 0.5f * spd, lf = Math.max(0, Mth.cos(cyc)) * 0.6f * spd;
                // rest: legs splay out and down, finger-like; idle twitch
                float idle = Mth.sin(age * 0.12f + i) * 0.06f;
                float spread = Mth.lerp(air, 0.0f, -0.55f);          // legs extend wide in flight
                // each finger arches up out of the hip, then folds down at both knuckles; hugging a head it closes from above
                float up = -0.62f - lf * 0.55f + idle, knee = 1.28f + lf * 0.35f - idle, tip = 0.5f - lf * 0.2f;
                up = Mth.lerp(wrap, Mth.lerp(air, up, -0.12f), 0.35f + 0.04f * pulse); knee = Mth.lerp(wrap, Mth.lerp(air, knee, 0.25f), 0.95f + 0.05f * pulse); tip = Mth.lerp(wrap, Mth.lerp(air, tip, 0.3f), 0.8f);
                leg[i][0].zRot = side * up; leg[i][1].zRot = side * knee; leg[i][2].zRot = side * tip;
                leg[i][0].yRot = side * ((1.5f - k) * Mth.lerp(air, 0.34f, 0.5f) * (1 - 0.55f * wrap) + sw);
            }
            for (int i = 0; i < 6; i++) {
                float whip = Mth.sin(age * 0.2f - i * 0.8f) * 0.15f * (0.4f + spd);
                tail[i].yRot = whip + Mth.lerp(wrap, 0, 0.35f);
                tail[i].xRot = -0.08f * i + Mth.lerp(air, 0, 0.1f) + wrap * -0.55f * (i > 0 ? 1 : 0.2f);
            }
            body.xRot = Mth.lerp(air, 0, -0.4f) + (att ? 0.1f : 0);
            body.y = 19.6f - Mth.abs(Mth.sin(ph)) * 0.8f * spd + (att ? 0.4f : 0.35f * Mth.sin(age * 0.09f) * (1 - spd));
            body.zRot = Mth.sin(ph) * 0.07f * spd; body.yRot = Mth.sin(ph + 0.8f) * 0.08f * spd;
        }
        @Override public void renderToBuffer(PoseStack ps, VertexConsumer vc, int l, int o, float r, float g, float b, float a) { sculpt.render(ps, vc, l, o, r, g, b, a, 0); }
    }

    // ============================================================ CHESTBURSTER
    static class Burster extends EntityModel<ChestbursterEntity> {
        static final int SEG = 9;
        final ModelPart root, head, jaw, inner;
        final ModelPart[] seg = new ModelPart[SEG];
        final ModelPart armL, armR;
        final Sculpt sculpt;
        Burster(ModelPart r) {
            root = r; sculpt = new Sculpt(r, TEX, lofts()); ModelPart p = r.getChild("seg0"); seg[0] = p;
            for (int i = 1; i < SEG; i++) { p = p.getChild("seg" + i); seg[i] = p; }
            head = r.getChild("seg0").getChild("head"); jaw = head.getChild("jaw"); inner = head.getChild("inner");
            armL = r.getChild("seg0").getChild("armL"); armR = r.getChild("seg0").getChild("armR");
        }
        /** Smooth swept head with metal teeth, vestigial arms and one long tapering, wormlike body. */
        static java.util.Map<String, java.util.List<Sculpt.Loft>> lofts() {
            var m = Sculpt.lofts();
            put(m, "seg0/head", XenoModel.beam(Sculpt.FLESH, new float[][]{{-6.4f, 0.8f, -1.3f, 0.1f}, {-5.4f, 1.55f, -2.2f, 0.75f}, {-3f, 2.0f, -3.2f, 1.0f}, {0f, 2.0f, -3.7f, 1.2f}, {3f, 1.5f, -3.6f, -0.4f}, {5.2f, 0.7f, -2.9f, -1.4f}, {6.0f, 0.25f, -2.4f, -1.9f}}, 15, 14, 1, 0.9f));
            put(m, "seg0/head/jaw", XenoModel.beam(Sculpt.JAW, new float[][]{{1f, 1.0f, 0, 0.8f}, {-1f, 1.6f, -0.2f, 1.0f}, {-3.6f, 1.5f, -0.1f, 0.95f}, {-5.2f, 0.95f, 0, 0.8f}, {-5.8f, 0.4f, 0.1f, 0.5f}}, 9, 10, 1, 0.85f));
            put(m, "seg0", XenoModel.beam(Sculpt.TRUNK, new float[][]{{-3.6f, 1.5f, -1.4f, 1.6f}, {-2f, 2.2f, -2.0f, 2.2f}, {0.5f, 2.35f, -2.2f, 2.3f}, {3.4f, 2.1f, -2.1f, 2.1f}, {4.6f, 1.4f, -1.4f, 1.4f}}, 11, 12, 1, 0.92f));
            StringBuilder path = new StringBuilder("seg0");
            for (int i = 1; i < SEG; i++) {
                path.append("/seg").append(i); float a = 2.25f * (float) Math.pow(1 - (i - 1f) / SEG, 0.9), b = i == SEG - 1 ? 0.12f : 2.25f * (float) Math.pow(1 - (float) i / SEG, 0.9), L = i == SEG - 1 ? 6.5f : 4.6f;
                put(m, path.toString(), XenoModel.beam(Sculpt.TRUNK, new float[][]{{-0.7f, a * 0.7f, -a * 0.7f, a * 0.7f}, {0.5f, a, -a, a}, {2.3f, (a + b) / 2 * 1.05f, -(a + b) / 2 * 1.05f, (a + b) / 2}, {L, b, -b, b}}, 7, 12, 1, 0.92f));
            }
            return m;
        }
        static LayerDefinition create() {
            MeshDefinition m = new MeshDefinition(); PartDefinition r = m.getRoot();
            PartDefinition p = r.addOrReplaceChild("seg0", CubeListBuilder.create(), PartPose.offset(0, 21.7f, -4));
            CubeListBuilder up = CubeListBuilder.create(), lo = CubeListBuilder.create();
            for (int i = 0; i < 4; i++) for (int sg = -1; sg <= 1; sg += 2) { up.texOffs(Sculpt.TOOTH, 0).addBox(sg * (1.5f - (i == 0 ? 0.55f : 0)) - 0.16f, 0.55f, -5.5f + i * 0.95f, 0.32f, 0.9f - (i & 1) * 0.2f, 0.32f); lo.texOffs(Sculpt.TOOTH, 0).addBox(sg * (1.25f - (i == 0 ? 0.5f : 0)) - 0.15f, -0.75f, -5.1f + i * 0.95f, 0.3f, 0.8f, 0.3f); }
            PartDefinition h = p.addOrReplaceChild("head", up, PartPose.offset(0, -0.2f, -3)); h.addOrReplaceChild("jaw", lo, PartPose.offset(0, 0.8f, 0));
            h.addOrReplaceChild("inner", CubeListBuilder.create().texOffs(Sculpt.TUBE, 0).addBox(-0.6f, -0.5f, -3, 1.2f, 1, 4).texOffs(Sculpt.TOOTH, 0).addBox(-0.4f, -0.3f, -3.7f, 0.25f, 0.25f, 0.9f).addBox(0.15f, -0.3f, -3.7f, 0.25f, 0.25f, 0.9f), PartPose.offset(0, 0.2f, -5));
            for (int sg = -1; sg <= 1; sg += 2) p.addOrReplaceChild(sg > 0 ? "armL" : "armR", CubeListBuilder.create().texOffs(Sculpt.BONE, 0).addBox(-0.5f, -0.4f, -0.5f, 1, 2.6f, 1).texOffs(Sculpt.CLAW, 0).addBox(-0.55f, 1.9f, -0.5f, 0.35f, 1.7f, 0.35f).addBox(0.2f, 1.9f, -0.5f, 0.35f, 1.7f, 0.35f), PartPose.offset(sg * 1.9f, 0.4f, -1));
            PartDefinition q = p;
            for (int i = 1; i < SEG; i++) q = q.addOrReplaceChild("seg" + i, CubeListBuilder.create(), PartPose.offset(0, 0, i == 1 ? 3 : 4.6f));
            return LayerDefinition.create(m, TEX, TEX);
        }
        @Override public void setupAnim(ChestbursterEntity e, float ls, float amt, float age, float yaw, float pitch) {
            root.getAllParts().forEach(ModelPart::resetPose);
            float pt = Minecraft.getInstance().getFrameTime();
            float a = e.age() + pt;
            float spd = Mth.clamp(amt * 2.2f, 0, 1);
            float ph = ls * 1.3f;
            float burst = a < ChestbursterEntity_BURST ? a / ChestbursterEntity_BURST : 1;
            float emerge = smooth(burst * 1.4f);                       // segments pop out progressively
            float screech = kf(a, 0, 0, 6, 1, 28, 1, 36, 0);
            for (int i = 0; i < SEG; i++) {
                seg[i].yRot = Mth.sin(ph - i * 0.75f) * 0.38f * spd + Mth.sin(age * 0.12f - i * 0.6f) * 0.06f;
                seg[i].xRot = Mth.sin(ph * 0.0f + age * 0.1f - i * 0.5f) * 0.03f;
                float vis = Mth.clamp(emerge * (SEG + 2) - i, 0, 1);
                seg[i].xScale = seg[i].yScale = seg[i].zScale = Math.max(0.01f, vis);
            }
            // rear up and screech when born
            seg[0].xRot = -0.65f * screech + 0.0f;
            seg[1].xRot = -0.3f * screech; seg[2].xRot = 0.2f * screech;
            head.xRot = -0.55f * screech - Mth.clamp(pitch, -30, 30) * Mth.DEG_TO_RAD * 0.5f;
            head.yRot = Mth.clamp(Mth.wrapDegrees(yaw), -50, 50) * Mth.DEG_TO_RAD * 0.5f + Mth.sin(a * 2.6f) * 0.1f * screech;
            jaw.xRot = 0.12f + 0.95f * screech + Mth.sin(age * 0.3f) * 0.04f;
            inner.z = -5 - 4.5f * screech * (0.6f + 0.4f * Mth.sin(a * 0.9f)) - Math.max(0, Mth.sin(age * 0.05f) - 0.9f) * 12f;
            float claw = Mth.sin(ph * 1.0f) * 0.5f * spd;
            armL.xRot = -0.4f + claw - 0.8f * screech; armR.xRot = -0.4f - claw - 0.8f * screech;
            armL.zRot = -0.6f; armR.zRot = 0.6f;
            seg[0].y = 21.5f - 3f * screech * 0.0f;
        }
        static final int ChestbursterEntity_BURST = ChestbursterEntity.BURST;
        @Override public void renderToBuffer(PoseStack ps, VertexConsumer vc, int l, int o, float r, float g, float b, float a) { sculpt.render(ps, vc, l, o, r, g, b, a, 0); }
    }

    // ============================================================ EGG
    static class Egg extends EntityModel<XenoEggEntity> {
        final ModelPart root, hugger;
        final ModelPart[] petal = new ModelPart[4];
        final Sculpt sculpt;
        Egg(ModelPart r) {
            root = r; sculpt = new Sculpt(r, TEX, lofts()); hugger = r.getChild("hugger");
            for (int i = 0; i < 4; i++) petal[i] = r.getChild("petal" + i);
        }
        /** Leathery urn rooted to the floor, hollow inside, its mouth sealed by four overlapping petals. */
        static java.util.Map<String, java.util.List<Sculpt.Loft>> lofts() {
            var m = Sculpt.lofts(); int K = 20;
            float[][] q = {{0, 5.6f}, {-1.2f, 5.9f}, {-3f, 6.2f}, {-5.5f, 6.4f}, {-8f, 6.1f}, {-10.5f, 5.5f}, {-12.4f, 4.9f}, {-12.9f, 4.4f}, {-12.2f, 3.9f}, {-9f, 3.6f}, {-6f, 3.0f}};
            float[][][] g = new float[q.length][K][];
            for (int i = 0; i < q.length; i++) for (int k = 0; k < K; k++) { float a = k * Mth.TWO_PI / K, r = q[i][1] * (1 + (i < 7 ? 0.05f * Mth.sin(a * 5 + q[i][0] * 0.35f) : 0)); g[i][k] = new float[]{r * Mth.cos(a), q[i][0], r * Mth.sin(a)}; }
            put(m, "base", new Sculpt.Loft(Sculpt.LIMB, g, true, true));
            for (int j = 0; j < 9; j++) {                                              // roots gripping the floor
                float a = j * Mth.TWO_PI / 9 + 0.3f * Mth.sin(j * 2.7f), len = 3.4f + 1.6f * Mth.abs(Mth.sin(j * 1.9f)); float[][][] h = new float[5][8][];
                for (int i = 0; i < 5; i++) { float t = i / 4f, d = 4.6f + len * t, r = 1.7f * (1 - 0.82f * t), y = -2.6f * (1 - t) * (1 - t) - 0.25f, w = a + 0.22f * t * Mth.sin(j * 5.1f); for (int k = 0; k < 8; k++) { float b = k * Mth.TWO_PI / 8, sx = r * Mth.cos(b); h[i][k] = new float[]{d * Mth.cos(w) - sx * Mth.sin(w), y - r * 0.8f * Mth.sin(b), d * Mth.sin(w) + sx * Mth.cos(w)}; } }
                put(m, "base", new Sculpt.Loft(Sculpt.ROPE, h, false, true));
            }
            for (int i = 0; i < 4; i++) {                                              // a quarter of the dome: outer skin and inner lining around its own hinge
                float[][][] h = new float[8][16][];
                for (int n = 0; n < 8; n++) {
                    float t = n / 7f, y = 1.3f - 10.5f * t, R = 4.85f * (float) Math.pow(1 - t * t * 0.985f, 0.62f), half = (Mth.HALF_PI * 0.5f + 0.07f) * (1 - 0.06f * t);
                    for (int k = 0; k < 16; k++) { boolean out = k < 8; float u = out ? k / 7f : (15 - k) / 7f, a = half * (2 * u - 1), r = R + (out ? 0.35f + 0.35f * Mth.sin(u * Mth.PI) : -0.75f * (1 - 0.5f * t)); if (r < 0.1f) r = 0.1f; h[n][k] = new float[]{r * Mth.sin(a), y, r * Mth.cos(a) - 4.2f}; }
                }
                put(m, "petal" + i, new Sculpt.Loft(Sculpt.NECK, h, true, true));
            }
            put(m, "hugger", blob(Sculpt.FLESH, 0, 0, -2.6f, 2.6f, 2.4f, 1.5f, 1.2f));
            return m;
        }
        static LayerDefinition create() {
            MeshDefinition m = new MeshDefinition(); PartDefinition r = m.getRoot();
            r.addOrReplaceChild("base", CubeListBuilder.create(), PartPose.offset(0, 24, 0));
            CubeListBuilder legs = CubeListBuilder.create(); for (int i = 0; i < 4; i++) legs.texOffs(Sculpt.BONE, 0).addBox(-3f, -1.5f, -2f + i * 1.1f, 6, 0.7f, 0.7f);
            r.addOrReplaceChild("hugger", legs, PartPose.offset(0, 17, 0));
            for (int i = 0; i < 4; i++) { float a = i * Mth.HALF_PI; r.addOrReplaceChild("petal" + i, CubeListBuilder.create(), PartPose.offsetAndRotation(Mth.sin(a) * 4.2f, 11.6f, Mth.cos(a) * 4.2f, 0, a, 0)); }
            return LayerDefinition.create(m, TEX, TEX);
        }
        @Override public void setupAnim(XenoEggEntity e, float ls, float amt, float age, float yaw, float pitch) {
            root.getAllParts().forEach(ModelPart::resetPose);
            float pt = Minecraft.getInstance().getFrameTime();
            float open = Mth.lerp(pt, e.openO, e.open()) / 40f;
            float throb = Mth.sin(age * 0.07f) * 0.01f;
            for (int i = 0; i < 4; i++) {
                // petals tilt about their hinge: closed = leaning inward over the egg, open = splayed out
                float ang = i * Mth.HALF_PI;
                petal[i].xRot = Mth.lerp(smooth(open), 0f, -1.45f + 0.12f * (i & 1)) + Mth.sin(age * 0.2f + i) * 0.015f * (1 + open * 3);
                petal[i].zRot = 0;
                petal[i].x = Mth.sin(ang) * 4.2f; petal[i].z = Mth.cos(ang) * 4.2f;
            }
            hugger.visible = open > 0.15f;
            hugger.y = 17 - 2 * Mth.sin(age * 0.3f) * open;
            hugger.yRot = age * 0.05f;
            root.xScale = root.zScale = 1 + throb; root.yScale = 1 - throb;
        }
        @Override public void renderToBuffer(PoseStack ps, VertexConsumer vc, int l, int o, float r, float g, float b, float a) { sculpt.render(ps, vc, l, o, r, g, b, a, 0); }
    }
}
