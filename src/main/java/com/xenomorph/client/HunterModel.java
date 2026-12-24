package com.xenomorph.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.xenomorph.entity.HunterEntity;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Vanilla humanoid skeleton under a sculpted skin: the masked, dreadlocked Yautja and the marble-pale Engineer in his ribbed suit. */
final class HunterModel extends HumanoidModel<HunterEntity> {
    final Sculpt sculpt;
    HunterModel(ModelPart root, HunterEntity.Kind k) { super(root); sculpt = new Sculpt(root, SmallModels.TEX, lofts(k)); }
    @Override public void renderToBuffer(PoseStack ps, VertexConsumer vc, int l, int o, float r, float g, float b, float a) { sculpt.render(ps, vc, l, o, r, g, b, a, 0); }

    private static void put(Map<String, List<Sculpt.Loft>> m, String path, Sculpt.Loft l, float dx, float dy, float dz) {
        for (float[][] ring : l.ring) for (float[] p : ring) { p[0] += dx; p[1] += dy; p[2] += dz; }
        m.computeIfAbsent(path, k -> new ArrayList<>()).add(l);
    }
    private static Sculpt.Loft col(int kind, int n, int K, float s, float[]... rows) { return XenoModel.column(kind, rows, n, K, s, s, 1, 0, 0, 0); }
    static Map<String, List<Sculpt.Loft>> lofts(HunterEntity.Kind k) {
        var m = Sculpt.lofts(); boolean pred = k == HunterEntity.Kind.PREDATOR; float s = pred ? 1 : 0.94f;
        put(m, "body", XenoModel.column(Sculpt.TRUNK, new float[][]{{-1.2f, 1.6f, 1.4f, 1.8f}, {0f, 3.9f, 1.9f, 2.6f}, {1.8f, 5.0f, 2.9f, 3.0f}, {4.2f, 4.7f, 3.0f, 2.8f}, {7f, 3.7f, 2.2f, 2.3f}, {9.5f, 3.6f, 2.1f, 2.3f}, {11.6f, 3.9f, 2.3f, 2.6f}, {13f, 2.6f, 1.8f, 2.0f}}, 25, 18, s, 1, 1.3f, pred ? 0 : 0.03f, 0.3f, 0), 0, 0, 0);
        put(m, "head", col(Sculpt.CRANIUM, 13, 14, 1, pred ? new float[][]{{-9.0f, 1.6f, 1.6f, 1.8f}, {-8.0f, 3.5f, 3.3f, 3.8f}, {-5.2f, 4.1f, 3.9f, 4.4f}, {-2.6f, 3.6f, 3.9f, 3.7f}, {-0.4f, 2.7f, 3.0f, 2.8f}, {1.4f, 2.5f, 2.1f, 2.5f}}
                : new float[][]{{-9.2f, 1.4f, 1.4f, 1.6f}, {-8.2f, 3.0f, 3.0f, 3.4f}, {-5.6f, 3.7f, 3.9f, 4.1f}, {-3.4f, 3.3f, 3.9f, 3.5f}, {-1.4f, 2.7f, 3.7f, 2.7f}, {-0.2f, 1.9f, 2.9f, 2.2f}, {1.4f, 2.2f, 1.9f, 2.2f}}), 0, 0, 0);
        if (pred) put(m, "head", col(Sculpt.FACE, 11, 14, 1, new float[]{-8.6f, 2.0f, 3.9f, -1.5f}, new float[]{-7.4f, 3.8f, 4.8f, -0.8f}, new float[]{-5f, 4.45f, 5.1f, -0.4f}, new float[]{-2.8f, 4.0f, 5.2f, -0.8f}, new float[]{-0.8f, 3.0f, 5.0f, -1.4f}, new float[]{0.7f, 1.8f, 4.3f, -2.2f}), 0, 0, 0);
        for (int sg = -1; sg <= 1; sg += 2) {
            String arm = sg > 0 ? "left_arm" : "right_arm", leg = sg > 0 ? "left_leg" : "right_leg";
            put(m, arm, col(Sculpt.LIMB, 15, 12, s, new float[]{-2.8f, 0.8f, 0.8f, 0.8f}, new float[]{-1.7f, 2.2f, 2.1f, 2.1f}, new float[]{0.3f, 2.45f, 2.4f, 2.4f}, new float[]{2.6f, 1.95f, 2.1f, 1.9f}, new float[]{4.4f, 1.55f, 1.5f, 1.7f}, new float[]{6f, 1.85f, 1.9f, 1.8f}, new float[]{8.6f, 1.25f, 1.2f, 1.2f}, new float[]{9.8f, 1.0f, 1.1f, 1.0f}), sg, 0, 0);
            put(m, arm, col(Sculpt.PAW, 6, 10, s, new float[]{9.0f, 0.8f, 1.0f, 1.0f}, new float[]{9.8f, 1.1f, 1.7f, 1.6f}, new float[]{11f, 1.0f, 1.8f, 1.5f}, new float[]{12.1f, 0.7f, 1.4f, 1.1f}), sg, 0, 0);
            put(m, leg, col(Sculpt.LIMB, 15, 12, s, new float[]{-1.4f, 1.2f, 1.4f, 1.6f}, new float[]{0.2f, 2.25f, 2.4f, 2.6f}, new float[]{2.6f, 2.25f, 2.5f, 2.4f}, new float[]{5.2f, 1.65f, 1.75f, 1.75f}, new float[]{6.4f, 1.6f, 1.75f, 1.7f}, new float[]{8f, 1.65f, 1.45f, 2.1f}, new float[]{10.4f, 1.1f, 1.15f, 1.3f}, new float[]{11.4f, 1.1f, 1.2f, 1.3f}), 0, 0, 0);
            put(m, leg, XenoModel.beam(Sculpt.PAW, new float[][]{{2.0f, 0.7f, 10.6f, 12f}, {1f, 1.3f, 10.0f, 12f}, {-0.8f, 1.5f, 10.1f, 12f}, {-3f, 1.75f, 10.9f, 12f}, {-4.4f, 1.2f, 11.4f, 12f}}, 8, 10, 1, 0.8f), 0, 0, 0);
        }
        return m;
    }
    private static CubeListBuilder add(CubeListBuilder b, int hint, float x, float y, float z, float w, float h, float d) { return b.texOffs(hint, 0).addBox(x, y, z, w, h, d); }

    static LayerDefinition create(HunterEntity.Kind k) {
        MeshDefinition m = new MeshDefinition(); PartDefinition r = m.getRoot(); boolean pred = k == HunterEntity.Kind.PREDATOR;
        CubeListBuilder h = CubeListBuilder.create(), b = CubeListBuilder.create();
        if (pred) {
            for (int sg = -1; sg <= 1; sg += 2) { add(h, Sculpt.SOCKET, sg * 1.9f - 1.0f, -5.6f, -5.35f, 2.0f, 1.0f, 0.8f); add(h, Sculpt.TUBE, sg * 3.4f - 0.5f, -3.4f, -4.9f, 1.0f, 1.0f, 4.2f); }        // visor slits, breather hoses
            add(h, Sculpt.BLOCK, -0.6f, -8.4f, -5.35f, 1.2f, 4.4f, 1.2f); add(h, Sculpt.BLOCK, -3.6f, -7.1f, -5.2f, 7.2f, 0.9f, 1.4f);                                              // crest ridge and brow of the mask
            for (int i = 0; i < 4; i++) add(h, Sculpt.BLOCK, -1.8f + i * 1.0f, -1.8f, -5.5f, 0.6f, 1.9f, 0.7f);
            add(b, Sculpt.BLOCK, -4.2f, 10.2f, -2.9f, 8.4f, 1.8f, 5.8f); add(b, Sculpt.HULL, 2.6f, -2.0f, -3.0f, 5.4f, 3.6f, 6.0f); add(b, Sculpt.HULL, -4.4f, 1.0f, -3.7f, 8.8f, 3.8f, 1.8f);          // belt, pauldron, breastplate
            add(b, Sculpt.BLOCK, -7.4f, -4.6f, -1.6f, 3f, 2.6f, 4.8f); add(b, Sculpt.TUBE, -6.6f, -4.0f, -6.6f, 1.4f, 1.4f, 5.4f); add(b, Sculpt.TUBE, -6.2f, -2.4f, 0.4f, 1.2f, 3f, 1.2f);              // plasma caster on its arm
            add(b, Sculpt.MEMBRANE, -2.2f, 11.6f, -2.9f, 4.4f, 6.4f, 0.6f); add(b, Sculpt.MEMBRANE, -2.4f, 11.6f, 2.4f, 4.8f, 6.8f, 0.6f);                                                               // loincloth
            for (int i = 0; i < 5; i++) add(b, Sculpt.BONE, -2.4f + i * 1.0f, 4.6f + 0.3f * (2 - Math.abs(i - 2)), -3.7f, 0.7f, 1.4f, 0.7f);                                                              // trophy necklace
        } else {
            for (int sg = -1; sg <= 1; sg += 2) { add(h, Sculpt.SOCKET, sg * 1.45f - 0.75f, -5.2f, -4.15f, 1.5f, 0.9f, 0.7f); add(b, Sculpt.TUBE, sg * 3.2f - 0.5f, 0.6f, 2.0f, 1.0f, 9.5f, 1.0f); }
            add(h, Sculpt.HULL, -0.5f, -4.6f, -4.7f, 1.0f, 1.9f, 1.2f); add(h, Sculpt.HULL, -2.7f, -6.4f, -4.2f, 5.4f, 1.0f, 1.2f); add(h, Sculpt.HULL, -1.2f, -2.1f, -4.35f, 2.4f, 0.5f, 0.8f);          // nose, brow, lips
            add(b, Sculpt.BLOCK, -3.9f, 10.4f, -2.7f, 7.8f, 1.5f, 5.4f); for (int i = 0; i < 6; i++) add(b, Sculpt.BONE, -0.6f, 0.4f + i * 1.7f, 2.3f, 1.2f, 1.2f, 1.2f);
        }
        PartDefinition head = r.addOrReplaceChild("head", h, PartPose.ZERO); r.addOrReplaceChild("hat", CubeListBuilder.create(), PartPose.ZERO);
        r.addOrReplaceChild("body", b, PartPose.ZERO);
        if (pred) for (int i = 0; i < 13; i++) {                                    // dreadlocks: a crown around the back of the skull, banded near the tips
            float a = (i - 6) * 0.29f, len = 9.5f + 2.5f * net.minecraft.util.Mth.sin(i * 2.3f) + (Math.abs(i - 6) < 4 ? 2 : 0);
            head.addOrReplaceChild("dread" + i, add(CubeListBuilder.create(), Sculpt.ROPE, -0.55f, 0, -0.55f, 1.1f, len, 1.1f), PartPose.offsetAndRotation(net.minecraft.util.Mth.sin(a) * 3.9f, -6.2f + Math.abs(i - 6) * 0.15f, net.minecraft.util.Mth.cos(a) * 3.9f, 0.22f * net.minecraft.util.Mth.cos(a), 0, -0.2f * net.minecraft.util.Mth.sin(a)));
        }
        for (int sg = -1; sg <= 1; sg += 2) {
            CubeListBuilder arm = CubeListBuilder.create(), leg = CubeListBuilder.create();
            if (pred) {
                add(arm, Sculpt.BLOCK, sg - 2.0f, 5.2f, -2.1f, 4f, 3.8f, 4.2f); add(leg, Sculpt.BLOCK, -1.7f, 6.4f, -2.3f, 3.4f, 4f, 2.2f); add(leg, Sculpt.HULL, -1.4f, 4.6f, -2.5f, 2.8f, 2.2f, 1.6f);
                if (sg < 0) { add(arm, Sculpt.CLAW, sg - 1.0f, 8.4f, -2.7f, 0.5f, 7.4f, 0.9f); add(arm, Sculpt.CLAW, sg + 0.5f, 8.4f, -2.7f, 0.5f, 7.4f, 0.9f); }                                      // wrist blades
            }
            for (int i = 0; i < 4; i++) add(arm, Sculpt.CLAW, sg - 0.45f, 11.2f, -1.7f + i * 0.85f, 0.9f, pred ? 2.4f : 2.0f, 0.75f);
            for (int i = 0; i < (pred ? 4 : 0); i++) add(leg, Sculpt.CLAW, -1.5f + i * 0.8f, 11.2f, -5.2f, 0.6f, 0.7f, 1.8f);
            r.addOrReplaceChild(sg > 0 ? "left_arm" : "right_arm", arm, PartPose.offset(sg * 5, 2, 0));
            r.addOrReplaceChild(sg > 0 ? "left_leg" : "right_leg", leg, PartPose.offset(sg * 1.9f, 12, 0));
        }
        return LayerDefinition.create(m, SmallModels.TEX, SmallModels.TEX);
    }
}
