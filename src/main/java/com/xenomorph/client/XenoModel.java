package com.xenomorph.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.xenomorph.entity.Attack;
import com.xenomorph.entity.Caste;
import com.xenomorph.entity.XenoEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.util.Mth;

import com.xenomorph.entity.XenoTactics.Move;
import static com.xenomorph.client.Anim.*;

/** Fully procedural xenomorph: 2-bone IK gait, quad/biped blend, per-attack keyframed poses. */
public class XenoModel extends EntityModel<XenoEntity> {
    static final int TAIL = 8, TEX = 256;
    public Sculpt sculpt() { return sculpt; }
    final ModelPart root, hips, body, chest, neck, head, jaw, inner, dome, ridges, fan, horns, dreads, bulb, tubeL, tubeR, tail0;
    final ModelPart[] tail = new ModelPart[TAIL];
    final ModelPart[] arm = new ModelPart[2], fore = new ModelPart[2], hand = new ModelPart[2];
    ModelPart ovi;   // queen ovipositor, only on castes that lay eggs
    ModelPart[] shields, vines, xarms, sacs, crystals, lids, tusks;   // mutant-lineage extras (null when the caste has none)
    ModelPart cape; ModelPart[] wings, all;
    final float[] mv = new float[Move.values().length];      // weight of every Move in the coming pose; all zero for the offline tools
    float drift, pitch, wallSide;
    private float mv(Move m) { return mv[m.ordinal()]; }
    float tintR = 1, tintG = 1, tintB = 1;   // per-individual / per-status colour multiplier
    final ModelPart[] arm2 = new ModelPart[2], fore2 = new ModelPart[2];
    final ModelPart[] thigh = new ModelPart[2], shin = new ModelPart[2], foot = new ModelPart[2];

    final Sculpt sculpt; int lod;                  // sculpted skin over the box rig, and its current level of detail

    public XenoModel(ModelPart r, Caste c) {
        sculpt = new Sculpt(r, TEX, lofts(c));
        root = r; hips = r.getChild("hips");
        body = hips.getChild("body"); chest = body.getChild("chest"); neck = chest.getChild("neck"); head = neck.getChild("head");
        jaw = head.getChild("jaw"); inner = head.getChild("inner"); dome = head.getChild("dome"); ridges = head.getChild("ridges");
        fan = head.getChild("fan"); horns = head.getChild("horns"); dreads = head.getChild("dreads"); bulb = head.getChild("bulb");
        tubeL = chest.getChild("tubeL"); tubeR = chest.getChild("tubeR");
        for (int s = 0; s < 2; s++) {
            String n = s == 0 ? "L" : "R";
            arm[s] = chest.getChild("arm" + n); fore[s] = arm[s].getChild("fore"); hand[s] = fore[s].getChild("hand");
            arm2[s] = chest.getChild("arm2" + n); fore2[s] = arm2[s].getChild("fore");
            thigh[s] = hips.getChild("thigh" + n); shin[s] = thigh[s].getChild("shin"); foot[s] = shin[s].getChild("foot");
        }
        if (hips.hasChild("ovi")) ovi = hips.getChild("ovi");
        if (chest.hasChild("shield0")) shields = new ModelPart[]{chest.getChild("shield0"), chest.getChild("shield1"), chest.getChild("shield2")};
        if (chest.hasChild("vineL")) vines = new ModelPart[]{chest.getChild("vineL"), chest.getChild("vineR")};
        if (chest.hasChild("xarmL")) xarms = new ModelPart[]{chest.getChild("xarmL"), chest.getChild("xarmR")};
        if (chest.hasChild("sacL")) sacs = new ModelPart[]{chest.getChild("sacL"), chest.getChild("sacR")};
        if (chest.hasChild("lidL")) lids = new ModelPart[]{chest.getChild("lidL"), chest.getChild("lidR")};
        if (head.hasChild("tuskL")) tusks = new ModelPart[]{head.getChild("tuskL"), head.getChild("tuskR")};
        if (chest.hasChild("crystal0")) { crystals = new ModelPart[7]; for (int i = 0; i < 7; i++) crystals[i] = chest.getChild("crystal" + i); }
        if (chest.hasChild("wingL")) wings = new ModelPart[]{chest.getChild("wingL"), chest.getChild("wingR")};
        all = r.getAllParts().filter(q -> wings == null || q != wings[0] && q != wings[1]).toArray(ModelPart[]::new);      // wings pose themselves near gimbal lock: never cross-faded as angles
        if (chest.hasChild("cape")) cape = chest.getChild("cape");
        organ = new java.util.HashMap<>(); for (ModelPart at : new ModelPart[]{chest, hips}) for (String n : new String[]{"hug", "plate", "leg", "twin"}) { var l = new java.util.ArrayList<ModelPart>(); while (at.hasChild(n + l.size())) l.add(at.getChild(n + l.size())); if (!l.isEmpty()) organ.put(n, l.toArray(ModelPart[]::new)); }
        if (chest.hasChild("frame")) frame = chest.getChild("frame");
        if (chest.hasChild("cannon")) cannon = chest.getChild("cannon");
        tail0 = hips.getChild("tail0");
        ModelPart p = tail0;
        for (int i = 0; i < TAIL; i++) { tail[i] = i == 0 ? tail0 : p.getChild("tail" + i); p = tail[i]; }
        if (c == Caste.GODZILLAMORPH) {
            int n = Math.min(TAIL, spec(c).tailSegs); for (int i = n - 1; i >= 0; i--) { fins.add(tail[i]); finAt.add(0.5f * (n - 1 - i) / (n - 1)); }
            for (int i = 3; i >= 0; i--) { fins.add(hips.getChild("hfin" + i)); finAt.add(0.70f - 0.05f * i); }
            for (int i = 3; i >= 0; i--) { fins.add(chest.getChild("fin" + i)); finAt.add(1 - 0.08f * i); }
            for (int i = 4; i < 10; i++) { fins.add(chest.getChild("fin" + i)); finAt.add(1 - 0.1f * (i / 2 - 2)); }
        }
    }

    // ------------------------------------------------------------------ geometry
    // Boxes are only hints for Sculpt: the texture offset carries the shape (hull, spike, claw...), real UVs are laid out by Sculpt itself.
    private static CubeListBuilder shape(CubeListBuilder b, int hint, float x, float y, float z, float w, float h, float d) { return b.texOffs(hint, 0).addBox(x, y, z, w, h, d); }
    private static CubeListBuilder box(float x, float y, float z, float w, float h, float d) { return shape(CubeListBuilder.create(), Sculpt.HULL, x, y, z, w, h, d); }
    private static CubeListBuilder block(float x, float y, float z, float w, float h, float d) { return shape(CubeListBuilder.create(), Sculpt.BLOCK, x, y, z, w, h, d); }
    private static CubeListBuilder bone(float x, float y, float z, float w, float h, float d) { return shape(CubeListBuilder.create(), Sculpt.BONE, x, y, z, w, h, d); }
    private static CubeListBuilder pipe(float x, float y, float z, float w, float h, float d) { return shape(CubeListBuilder.create(), Sculpt.TUBE, x, y, z, w, h, d); }
    private static CubeListBuilder add(CubeListBuilder b, float x, float y, float z, float w, float h, float d) { return shape(b, Sculpt.HULL, x, y, z, w, h, d); }
    private static CubeListBuilder slab(CubeListBuilder b, float x, float y, float z, float w, float h, float d) { return shape(b, Sculpt.BLOCK, x, y, z, w, h, d); }
    private static CubeListBuilder knob(CubeListBuilder b, float x, float y, float z, float w, float h, float d) { return shape(b, Sculpt.BONE, x, y, z, w, h, d); }
    private static CubeListBuilder ring(CubeListBuilder b, float x, float y, float z, float w, float h, float d) { return shape(b, Sculpt.TUBE, x, y, z, w, h, d); }
    private static CubeListBuilder spike(CubeListBuilder b, float x, float y, float z, float w, float h, float d) { return shape(b, Sculpt.SPIKE, x, y, z, w, h, d); }
    private static CubeListBuilder claw(CubeListBuilder b, float x, float y, float z, float w, float h, float d) { return shape(b, Sculpt.CLAW, x, y, z, w, h, d); }
    private static CubeListBuilder rope(CubeListBuilder b, float x, float y, float z, float w, float h, float d) { return shape(b, Sculpt.ROPE, x, y, z, w, h, d); }
    private static CubeListBuilder tooth(CubeListBuilder b, float x, float y, float z, float w, float h, float d) { float k = h < 0.6f ? 1 : 0.76f; return shape(b, Sculpt.TOOTH, x + w * 0.1f, y < -0.3f ? y + h * (1 - k) : y, z + d * 0.1f, w * 0.8f, h * k, d * 0.8f); }

    /** Per-caste silhouette parameters. Limb LENGTHS are fixed (IK depends on them); everything else varies. */
    static final class Sp {
        float domeL = 15, domeH = 3.6f, domeW = 4.0f, headW = 1, torso = 1, limb = 1, tailT = 1, clawL = 1, fan = 12, armK = 1, legK = 1, neckK = 1, upright = 0;
        int style, tailSegs = 8, tailEnd, ribs = 3, spines, plates, horns, tubeLen = 14;
        boolean legless, armless, snout, singleNail, glowHead, rider, wings, fan2, bare, cheek, mand, carapace, sac, belly, knee, blade, elbow, dreads, brow;
    }
    // style: 0 smooth dome, 1 ridged, 2 crowned fan, 3 frill+horns, 4 bulb (pathogen/neomorph), 5 spiked crest
    // tailEnd: 0 blade, 1 spear, 2 club, 3 twin-blade, 4 bare tip
    static Sp spec(Caste c) {
        Sp p = new Sp();
        switch (c) {
            case HULK_XENO -> { p.style = 5; p.domeL = 9; p.domeW = 6.4f; p.domeH = 5.6f; p.torso = 1.55f; p.limb = 1.45f; p.armK = 1.35f; p.plates = 2; p.spines = 9; p.ribs = 3; p.elbow = true; p.knee = true; p.carapace = true; p.tailEnd = 2; p.tailT = 1.2f; p.cheek = true; p.brow = true; p.clawL = 1.2f; }   // Mutant Zombie: hulking slab of muscle, giant fists
            case BONE_XENO -> { p.domeL = 14; p.domeW = 3.4f; p.limb = 0.78f; p.torso = 0.9f; p.armK = 1.3f; p.legK = 1.15f; p.neckK = 1.2f; p.ribs = 9; p.spines = 7; p.tubeLen = 0; p.elbow = true; p.knee = true; p.mand = true; p.clawL = 1.5f; p.tailEnd = 1; p.bare = true; }   // Mutant Skeleton: exposed rib cage and long bone limbs
            case BLAST_XENO -> { p.style = 4; p.sac = true; p.domeW = 5.6f; p.domeH = 4.8f; p.torso = 1.25f; p.limb = 1.1f; p.spines = 5; p.ribs = 2; p.plates = 1; p.cheek = true; p.tubeLen = 0; p.tailEnd = 4; p.clawL = 1.1f; }   // Mutant Creeper: swollen, charged body
            case VOID_XENO -> { p.style = 2; p.fan = 13; p.domeL = 16; p.domeH = 4.4f; p.limb = 0.92f; p.torso = 1.05f; p.armK = 1.5f; p.legK = 1.35f; p.neckK = 1.3f; p.upright = 0.12f; p.dreads = true; p.mand = true; p.ribs = 5; p.spines = 4; p.tubeLen = 0; p.clawL = 1.8f; p.tailEnd = 3; p.horns = 2; }   // Mutant Enderman: tall, long-armed, extra limbs trailing
            case FROST_XENO -> { p.style = 3; p.horns = 4; p.domeL = 10; p.domeW = 5f; p.carapace = true; p.plates = 2; p.spines = 8; p.ribs = 2; p.torso = 1.3f; p.limb = 1.2f; p.armK = 1.15f; p.tubeLen = 6; p.tailEnd = 2; p.clawL = 1.2f; p.cheek = true; }   // Mutant Snow Golem: iced carapace, crystal spikes
            case WITHER_XENO -> { p.domeL = 15; p.domeW = 3.8f; p.limb = 0.9f; p.torso = 0.95f; p.armK = 1.45f; p.legK = 1.2f; p.neckK = 1.15f; p.ribs = 7; p.spines = 6; p.blade = true; p.elbow = true; p.mand = true; p.clawL = 1.7f; p.tailEnd = 3; p.brow = true; }   // Mutant Wither Skeleton: lean, long blade arms
            case BLAZE_XENO -> { p.style = 5; p.sac = true; p.domeL = 11; p.domeW = 5.4f; p.torso = 1.3f; p.limb = 1.15f; p.plates = 2; p.spines = 8; p.carapace = true; p.cheek = true; p.ribs = 2; p.tailEnd = 4; p.horns = 3; p.clawL = 1.2f; }   // Mutant Blaze: layered armour plates (the shields)
            case SHULKER_XENO -> { p.style = 3; p.domeL = 8; p.domeW = 6f; p.domeH = 5f; p.torso = 1.5f; p.limb = 1.35f; p.armK = 0.9f; p.legK = 0.85f; p.neckK = 0.8f; p.plates = 2; p.carapace = true; p.spines = 4; p.ribs = 0; p.elbow = true; p.knee = true; p.tailEnd = 2; p.tailSegs = 6; }   // Mutant Shulker: shell-backed
            case HUSK_XENO -> { p.style = 5; p.domeL = 9; p.domeW = 6.2f; p.domeH = 5.4f; p.torso = 1.5f; p.limb = 1.4f; p.armK = 1.3f; p.plates = 2; p.spines = 7; p.ribs = 3; p.elbow = true; p.knee = true; p.carapace = true; p.tailEnd = 2; p.tailT = 1.15f; p.cheek = true; p.clawL = 1.15f; }   // Mutant Husk: bulky hammer fists
            case HOG_XENO -> { p.style = 3; p.horns = 6; p.domeL = 7; p.domeW = 6.8f; p.domeH = 5.6f; p.torso = 1.45f; p.limb = 1.3f; p.neckK = 0.6f; p.plates = 1; p.spines = 9; p.ribs = 3; p.mand = true; p.cheek = true; p.carapace = true; p.tailEnd = 2; p.tailSegs = 5; p.clawL = 1.1f; }   // Mutant Hoglin: tusked, mane of spines
            case FROZEN_XENO -> { p.style = 3; p.horns = 5; p.domeL = 9; p.domeW = 5.6f; p.torso = 1.4f; p.limb = 1.3f; p.armK = 1.05f; p.plates = 2; p.carapace = true; p.spines = 11; p.ribs = 2; p.elbow = true; p.knee = true; p.tailEnd = 2; p.cheek = true; p.clawL = 1.1f; }   // Mutant Frozen Zombie: icicle-spiked back
            case JUNGLE_XENO -> { p.style = 2; p.fan = 11; p.domeL = 12; p.domeW = 4.4f; p.torso = 1.25f; p.limb = 1.2f; p.armK = 1.4f; p.dreads = true; p.mand = true; p.spines = 6; p.ribs = 4; p.tailEnd = 3; p.tailSegs = 10; p.clawL = 1.5f; p.elbow = true; p.horns = 3; }   // Mutant Jungle Zombie: vine-draped
            case CHIMERA_QUEEN -> { p.style = 3; p.horns = 7; p.fan = 15; p.domeL = 17; p.domeH = 5.6f; p.domeW = 5.4f; p.torso = 1.35f; p.limb = 1.2f; p.armK = 1.3f; p.plates = 2; p.carapace = true; p.spines = 12; p.ribs = 6; p.elbow = true; p.knee = true; p.dreads = true; p.mand = true; p.cheek = true; p.sac = true; p.tailEnd = 3; p.tailT = 1.15f; p.clawL = 1.5f; }   // every mutant trait on one queen
            case GORILLA_XENO -> { p.style = 5; p.torso = 1.45f; p.limb = 1.3f; p.armK = 1.55f; p.legK = 0.8f; p.neckK = 0.5f; p.plates = 1; p.spines = 4; p.ribs = 3; p.domeL = 8; p.domeW = 6f; p.domeH = 5.4f; p.tailEnd = 0; p.tailSegs = 3; }
            case RHINO_XENO -> { p.style = 3; p.horns = 0; p.carapace = true; p.plates = 2; p.torso = 1.4f; p.limb = 1.3f; p.domeL = 7; p.domeW = 6.4f; p.domeH = 5.8f; p.spines = 3; p.tubeLen = 0; p.tailEnd = 1; }
            case CROCODILE_XENO -> { p.snout = true; p.domeL = 9; p.domeW = 5f; p.domeH = 2.8f; p.mand = true; p.cheek = true; p.limb = 0.75f; p.torso = 1.1f; p.tailSegs = 9; p.tailT = 1.35f; p.spines = 9; p.ribs = 1; p.tubeLen = 0; }
            case SCORPION_XENO -> { p.tailEnd = 1; p.tailT = 1.3f; p.tailSegs = 7; p.limb = 0.85f; p.clawL = 1.6f; p.armK = 1.4f; p.spines = 5; p.carapace = true; p.plates = 1; p.tubeLen = 0; }
            case SNAKE_XENO -> { p.legless = true; p.armless = true; p.limb = 0.5f; p.torso = 0.75f; p.tailSegs = 12; p.tailT = 0.9f; p.domeL = 11; p.domeW = 3.2f; p.mand = true; p.ribs = 0; p.spines = 2; p.tubeLen = 0; p.clawL = 0.6f; }
            case MANTIS_XENO -> { p.blade = true; p.elbow = true; p.limb = 0.8f; p.armK = 1.5f; p.clawL = 1.8f; p.neckK = 1.45f; p.upright = 0.15f; p.ribs = 5; p.spines = 2; }
            case SAURIAN_XENO -> { p.snout = true; p.domeL = 10; p.cheek = true; p.limb = 1.0f; p.torso = 0.95f; p.tailSegs = 9; p.tailEnd = 2; p.spines = 6; p.upright = 0.1f; }
            case LIONWORM_XENO -> { p.torso = 1.0f; p.limb = 0.8f; p.tailSegs = 12; p.tailT = 1.5f; p.domeL = 9; p.mand = true; p.cheek = true; p.spines = 8; p.ribs = 2; p.tubeLen = 0; p.dreads = true; }
            case JOCKEY_XENO -> { p.limb = 0.75f; p.torso = 0.8f; p.clawL = 1.5f; p.armK = 1.3f; p.rider = true; p.tubeLen = 0; p.spines = 3; }
            case DOLPHIN_XENO -> { p.snout = true; p.limb = 0.6f; p.torso = 1.0f; p.domeL = 10; p.domeW = 3.8f; p.tailSegs = 7; p.tailEnd = 5; p.tubeLen = 0; p.spines = 3; }
            case SHARK_XENO -> { p.snout = true; p.limb = 0.55f; p.torso = 1.2f; p.domeL = 10; p.domeW = 4.8f; p.cheek = true; p.tailSegs = 7; p.tailEnd = 5; p.tubeLen = 0; p.spines = 6; }
            case BELUGA_XENO -> { p.limb = 0.6f; p.torso = 1.25f; p.domeL = 9; p.domeW = 5.4f; p.domeH = 6.5f; p.tailSegs = 6; p.tailEnd = 5; p.tubeLen = 0; p.spines = 0; }
            case SWIMMER_XENO -> { p.limb = 0.55f; p.torso = 0.85f; p.tailSegs = 8; p.tailT = 1.1f; p.tailEnd = 5; p.domeL = 12; p.tubeLen = 0; p.spines = 0; p.ribs = 2; }
            case GIANT_BURSTER -> { p.legless = true; p.limb = 0.8f; p.torso = 1.3f; p.domeL = 7; p.tubeLen = 0; p.ribs = 1; p.spines = 2; p.bare = true; p.tailSegs = 5; }
            case MULTIBURSTER -> { p.limb = 0.7f; p.torso = 0.95f; p.tubeLen = 0; p.ribs = 4; p.spines = 5; p.sac = true; p.tailSegs = 5; }
            case BODYBURSTER -> { p.belly = true; p.limb = 0.75f; p.torso = 1.05f; p.tubeLen = 0; p.ribs = 5; p.spines = 3; p.glowHead = true; p.style = 4; p.sac = true; }
            case QUEEN_BURSTER -> { p.style = 2; p.fan = 11; p.limb = 0.85f; p.torso = 1.2f; p.domeL = 9; p.tubeLen = 0; p.ribs = 2; p.spines = 4; p.sac = true; p.tailSegs = 6; }
            case ABOMINATION -> { p.dreads = true; p.mand = true; p.cheek = true; p.brow = true; p.torso = 1.4f; p.limb = 1.25f; p.armK = 1.2f; p.plates = 1; p.spines = 6; p.ribs = 5; p.clawL = 1.4f; p.domeL = 9; p.domeW = 5.6f; p.domeH = 5.4f; p.tailEnd = 3; }
            case LARVA -> { p.legless = true; p.limb = 0.5f; p.torso = 0.65f; p.tailSegs = 6; p.tubeLen = 0; p.domeL = 7; p.ribs = 2; p.spines = 0; p.clawL = 0.7f; }
            case EARTH_XENO -> { p.ribs = 5; p.spines = 3; p.limb = 0.95f; p.torso = 0.9f; p.clawL = 1.3f; p.cheek = true; }
            case NECROMORPH_XENO -> { p.blade = true; p.elbow = true; p.knee = true; p.limb = 0.9f; p.torso = 1.0f; p.armK = 1.45f; p.ribs = 7; p.spines = 8; p.bare = true; p.clawL = 1.7f; p.tubeLen = 0; }
            case TERMINATOR_XENO -> { p.carapace = true; p.plates = 2; p.elbow = true; p.knee = true; p.torso = 1.25f; p.limb = 1.15f; p.ribs = 4; p.spines = 3; p.cheek = true; p.brow = true; p.clawL = 1.3f; }
            case XENOBORG -> { p.carapace = true; p.plates = 2; p.blade = true; p.elbow = true; p.knee = true; p.torso = 1.2f; p.limb = 1.15f; p.armK = 1.2f; p.ribs = 4; p.spines = 4; p.cheek = true; p.brow = true; p.clawL = 1.4f; }
            case TARKATAN_XENO -> { p.blade = true; p.elbow = true; p.knee = true; p.limb = 0.9f; p.armK = 1.5f; p.clawL = 1.8f; p.torso = 1.05f; p.ribs = 6; p.spines = 7; p.mand = true; p.domeL = 11; }
            case PHANTOM_XENO -> { p.wings = true; p.limb = 0.8f; p.torso = 0.9f; p.armK = 1.35f; p.neckK = 1.3f; p.upright = 0.15f; p.domeL = 16; p.domeW = 3.4f; p.tailSegs = 10; p.tailEnd = 3; p.spines = 5; p.ribs = 6; p.clawL = 1.5f; p.horns = 2; }
            case GODZILLAMORPH -> { p.domeL = 21; p.domeH = 5.2f; p.domeW = 5.2f; p.limb = 1.45f; p.torso = 1.7f; p.armK = 0.95f; p.legK = 1.35f; p.neckK = 0.8f; p.upright = 0.12f; p.ribs = 7; p.spines = 14; p.plates = 2; p.carapace = true; p.knee = true; p.elbow = true; p.cheek = true; p.brow = true; p.mand = true; p.tubeLen = 0; p.tailSegs = 10; p.tailT = 1.9f; p.tailEnd = 3; p.clawL = 1.6f; }   // Godzilla x Xenomorph
            case DRONE -> { p.spines = 1; }
            case RED_DRONE -> { p.domeL = 17; p.domeH = 3.7f; p.domeW = 3.9f; p.neckK = 1.15f; p.limb = 0.9f; p.torso = 0.9f; p.ribs = 5; p.spines = 0; p.clawL = 1.25f; p.tubeLen = 13; p.tailT = 0.85f; p.tailEnd = 4; }          // Genocide: gaunt, long smooth smoky dome
            case RED_WARRIOR -> { p.style = 5; p.domeL = 11; p.domeW = 4.8f; p.domeH = 4.6f; p.horns = 5; p.spines = 8; p.clawL = 1.4f; p.brow = true; p.mand = true; p.plates = 2; p.knee = true; p.ribs = 5; p.limb = 1.25f; p.torso = 1.28f; p.tailEnd = 3; p.tailT = 1.15f; }          // Genocide: scarlet brawler, crown of swept-back spikes
            case K_DRONE -> { p.spines = 2; p.plates = 1; p.ribs = 4; p.elbow = true; p.knee = true; p.limb = 1.15f; p.torso = 1.1f; }
            case WARRIOR, CLONE_WARRIOR -> { p.style = 1; p.ribs = 4; p.spines = 3; p.clawL = 1.15f; p.brow = true; }
            case PRAETORIAN, K_PRAETORIAN, CLONE_PRAETORIAN -> { p.style = 2; p.fan = 13; p.limb = 1.2f; p.torso = 1.2f; p.plates = 1; p.spines = 4; p.horns = 2; p.elbow = true; p.tailEnd = 1; }
            case QUEEN, K_QUEEN, CLONE_QUEEN -> { p.style = 2; p.fan = 17; p.domeL = 14; p.torso = 1.15f; p.carapace = true; p.spines = 5; p.ribs = 4; p.plates = 1; p.horns = 3; p.limb = 1.1f; }
            case MATRIARCH -> { p.style = 2; p.fan = 14; p.domeL = 16; p.domeH = 5; p.limb = 0.9f; p.spines = 7; p.sac = true; p.horns = 2; p.tailEnd = 3; p.clawL = 1.3f; p.belly = true; }
            case EMPRESS -> { p.fan2 = true; p.style = 2; p.fan = 20; p.domeL = 13; p.carapace = true; p.plates = 2; p.horns = 5; p.tailEnd = 1; p.torso = 1.25f; p.elbow = true; p.knee = true; p.ribs = 5; }
            case QUEEN_MOTHER -> { p.style = 2; p.fan = 13; p.domeL = 18; p.domeH = 6; p.domeW = 5.6f; p.carapace = true; p.plates = 2; p.horns = 7; p.spines = 9; p.belly = true; p.elbow = true; p.knee = true; p.torso = 1.35f; p.limb = 1.25f; p.tailEnd = 3; p.cheek = true; p.mand = true; }
            case RUNNER -> { p.domeL = 9; p.domeH = 3.6f; p.domeW = 3.6f; p.limb = 0.8f; p.torso = 0.85f; p.tubeLen = 7; p.cheek = true; p.clawL = 1.2f; p.ribs = 2; p.tailEnd = 4; }
            case CRUSHER -> { p.style = 3; p.horns = 3; p.carapace = true; p.limb = 1.35f; p.torso = 1.3f; p.tailSegs = 6; p.tailEnd = 2; p.plates = 2; p.knee = true; p.domeL = 7; p.domeH = 5; p.domeW = 5; p.ribs = 1; }
            case SPITTER -> { p.domeL = 13; p.domeH = 4; p.sac = true; p.spines = 0; p.tailEnd = 4; p.tailT = 0.7f; p.limb = 0.85f; p.tubeLen = 9; p.ribs = 4; }
            case K_RUNNER -> { p.domeL = 11; p.domeH = 3.6f; p.domeW = 3.7f; p.limb = 0.8f; p.torso = 0.88f; p.tubeLen = 0; p.cheek = true; p.clawL = 1.3f; p.ribs = 5; p.spines = 0; p.tailEnd = 4; p.tailT = 1.1f; }          // AvP Extinction: on all fours, no dorsal tubes, ringed whip of a tail
            case K_RAVAGER -> { p.style = 5; p.blade = true; p.elbow = true; p.spines = 5; p.horns = 4; p.cheek = true; p.brow = true; p.clawL = 1.3f; p.tailEnd = 1; p.ribs = 5; p.plates = 2; p.tubeLen = 20; }
            case K_CARRIER -> { p.domeL = 13; p.limb = 1.05f; p.torso = 1.12f; p.ribs = 4; p.tubeLen = 0; p.spines = 0; p.clawL = 1.2f; }
            case RAVAGER -> { p.style = 1; p.blade = true; p.elbow = true; p.spines = 7; p.cheek = true; p.clawL = 1.2f; p.tailEnd = 3; p.ribs = 4; p.brow = true; }
            case LURKER -> { p.domeL = 17; p.domeH = 3.4f; p.limb = 0.8f; p.clawL = 1.7f; p.torso = 0.85f; p.armK = 1.2f; p.legK = 1.1f; p.tubeLen = 0; p.ribs = 6; p.spines = 0; p.tailT = 0.8f; p.neckK = 1.2f; }
            case SENTINEL -> { p.style = 1; p.spines = 5; p.limb = 0.95f; p.clawL = 1.3f; p.tubeLen = 0; p.ribs = 4; p.plates = 1; p.tailEnd = 0; }
            case CARRIER -> { p.domeL = 12; p.limb = 1.1f; p.torso = 1.1f; p.ribs = 2; p.tubeLen = 16; p.spines = 0; }
            case PREDALIEN -> { p.dreads = true; p.domeL = 8; p.domeW = 5.4f; p.domeH = 5; p.mand = true; p.torso = 1.25f; p.plates = 1; p.spines = 3; p.ribs = 4; p.limb = 1.15f; p.cheek = true; p.brow = true; }
            case BERSERKER -> { p.style = 0; p.domeL = 7; p.domeW = 6.2f; p.domeH = 5.4f; p.brow = true; p.cheek = true; p.torso = 1.2f; p.limb = 1.15f; p.plates = 1; p.spines = 5; p.ribs = 4; p.elbow = true; p.tailEnd = 1; p.armK = 1.1f; p.clawL = 1.3f; }
            case RED_QUEEN_MOTHER -> { p.style = 2; p.fan = 21; p.domeL = 15; p.domeH = 5.2f; p.carapace = true; p.plates = 1; p.horns = 4; p.spines = 7; p.ribs = 4; p.torso = 1.25f; p.limb = 1.15f; p.cheek = true; p.tailEnd = 3; }
            case TRUE_KING -> { p.style = 3; p.horns = 8; p.domeL = 10; p.domeH = 6; p.domeW = 6.4f; p.carapace = true; p.plates = 2; p.spines = 10; p.ribs = 6; p.elbow = true; p.knee = true; p.torso = 1.5f; p.limb = 1.4f; p.tailEnd = 3; p.blade = true; p.clawL = 1.5f; p.cheek = true; p.brow = true; p.mand = true; p.tailT = 1.15f; }
            case CLONE_XENOMORPH -> { p.style = 1; p.domeL = 12; p.limb = 0.95f; p.spines = 4; p.ribs = 5; p.brow = true; p.domeW = 4.6f; p.cheek = true; }
            case WHITE_HYBRID -> { p.domeL = 11; p.domeW = 4f; p.limb = 0.9f; p.armK = 1.15f; p.upright = 0.15f; p.spines = 4; p.ribs = 5; p.cheek = true; p.mand = true; p.dreads = true; p.tailEnd = 1; p.tubeLen = 0; p.clawL = 1.25f; }
            case K_WARRIOR -> { p.style = 1; p.plates = 1; p.elbow = true; p.knee = true; p.torso = 1.2f; p.limb = 1.25f; p.ribs = 4; p.spines = 3; p.clawL = 1.2f; p.brow = true; }
            case K_FATALIS -> { p.style = 5; p.horns = 4; p.plates = 2; p.carapace = true; p.blade = true; p.elbow = true; p.knee = true; p.torso = 1.3f; p.limb = 1.3f; p.spines = 7; p.ribs = 5; p.clawL = 1.5f; p.tailEnd = 3; p.mand = true; p.cheek = true; }
            case WHITE_KING -> { p.style = 2; p.fan = 14; p.domeL = 10; p.dreads = true; p.mand = true; p.cheek = true; p.carapace = true; p.plates = 2; p.torso = 1.35f; p.limb = 1.3f; p.armK = 1.15f; p.spines = 7; p.ribs = 5; p.tailEnd = 3; p.tubeLen = 0; p.elbow = true; p.knee = true; }
            case WORKER -> { p.domeL = 10; p.limb = 0.8f; p.torso = 0.8f; p.tailEnd = 4; p.tubeLen = 0; p.ribs = 2; p.spines = 0; p.tailT = 0.8f; }
            case PALATINE -> { p.style = 5; p.mand = true; p.cheek = true; p.torso = 1.2f; p.limb = 1.2f; p.plates = 1; p.spines = 5; p.ribs = 4; p.elbow = true; p.tailEnd = 0; p.domeL = 14; p.horns = 4; }
            case SMASHER -> { p.style = 3; p.horns = 0; p.torso = 1.1f; p.limb = 1.1f; p.plates = 1; p.ribs = 4; p.spines = 3; p.domeW = 4.4f; p.brow = true; }
            case SPIKER -> { p.limb = 1.4f; p.neckK = 0.55f; p.domeL = 6; p.domeW = 5.4f; p.mand = true; p.spines = 9; p.torso = 1.5f; p.armK = 0.8f; p.legK = 0.85f; p.tubeLen = 0; p.ribs = 2; p.tailEnd = 2; p.tailSegs = 6; p.plates = 2; p.carapace = true; }
            case WARDEN -> { p.style = 2; p.fan = 12; p.carapace = true; p.plates = 2; p.torso = 1.3f; p.limb = 1.3f; p.horns = 3; p.tailEnd = 1; p.elbow = true; p.spines = 5; p.ribs = 4; }
            case HARBINGER -> { p.style = 4; p.sac = true; p.mand = true; p.domeW = 5.2f; p.spines = 6; p.ribs = 0; p.tubeLen = 0; p.clawL = 1.5f; p.limb = 1.1f; p.armK = 1.2f; }
            case PREDALIEN_QUEEN -> { p.style = 2; p.fan = 15; p.dreads = true; p.mand = true; p.cheek = true; p.carapace = true; p.plates = 1; p.torso = 1.2f; p.limb = 1.15f; p.spines = 6; p.tailEnd = 3; p.ribs = 4; }
            case SNATCHER -> { p.limb = 1.2f; p.armK = 1.35f; p.neckK = 0.8f; p.domeL = 9; p.spines = 3; p.ribs = 4; p.clawL = 1.2f; p.tubeLen = 0; }
            case PANTHER -> { p.limb = 0.85f; p.torso = 0.9f; p.domeL = 11; p.tailT = 0.85f; p.tubeLen = 0; p.ribs = 4; p.spines = 2; p.clawL = 1.3f; p.cheek = true; }
            case GOAT -> { p.style = 3; p.horns = 2; p.domeW = 3.6f; p.limb = 1.0f; p.torso = 1.0f; p.tubeLen = 0; p.ribs = 3; p.spines = 3; p.cheek = true; p.tailSegs = 6; p.tailEnd = 4; }
            case BAT -> { p.wings = true; p.domeL = 9; p.limb = 0.7f; p.torso = 0.75f; p.armK = 1.35f; p.neckK = 1.1f; p.tubeLen = 0; p.ribs = 5; p.spines = 0; p.clawL = 1.5f; p.tailEnd = 4; p.tailT = 0.7f; }
            case WINTERBEAST -> { p.limb = 1.35f; p.torso = 1.35f; p.domeL = 10; p.domeW = 5.4f; p.plates = 2; p.spines = 6; p.carapace = true; p.tailEnd = 2; p.tailSegs = 6; p.tubeLen = 0; p.ribs = 3; p.mand = true; p.cheek = true; }
            case DOG_QUEEN -> { p.style = 2; p.fan = 11; p.domeL = 12; p.limb = 1.1f; p.torso = 1.05f; p.spines = 4; p.ribs = 4; p.carapace = true; p.tailEnd = 0; p.plates = 1; }
            case REAPER -> { p.domeL = 12; p.mand = true; p.cheek = true; p.spines = 0; p.tubeLen = 0; p.ribs = 4; p.clawL = 1.2f; p.brow = true; }
            case FLYING_QUEEN -> { p.style = 2; p.fan = 14; p.wings = true; p.carapace = false; p.limb = 0.95f; p.spines = 4; p.ribs = 5; p.tailEnd = 1; p.domeL = 14; }
            case VAMPIRIC_QUEEN -> { p.style = 2; p.fan = 12; p.wings = true; p.mand = true; p.cheek = true; p.limb = 0.9f; p.ribs = 6; p.spines = 3; p.domeL = 13; p.tailEnd = 3; }
            case IRRADIATED -> { p.style = 1; p.spines = 7; p.ribs = 5; p.cheek = true; p.limb = 1.05f; p.tailEnd = 3; }
            case SCORCHED -> { p.style = 5; p.spines = 5; p.ribs = 4; p.plates = 1; p.tailEnd = 0; p.clawL = 1.3f; }
            case TITAN -> { p.style = 3; p.horns = 6; p.domeW = 6.8f; p.carapace = true; p.plates = 2; p.spines = 11; p.ribs = 6; p.elbow = true; p.knee = true; p.torso = 1.5f; p.limb = 1.45f; p.tailEnd = 2; p.mand = true; p.cheek = true; p.clawL = 1.5f; }
            case WRAITH -> { p.domeL = 15; p.limb = 0.8f; p.armK = 1.2f; p.neckK = 1.2f; p.ribs = 7; p.spines = 2; p.clawL = 1.5f; p.tubeLen = 0; p.tailEnd = 1; }
            case ARMORED -> { p.style = 1; p.carapace = true; p.plates = 2; p.torso = 1.3f; p.limb = 1.3f; p.elbow = true; p.knee = true; p.spines = 4; p.ribs = 2; }
            case TUSKED -> { p.style = 3; p.horns = 0; p.mand = true; p.cheek = true; p.torso = 1.15f; p.limb = 1.15f; p.plates = 1; p.domeW = 4.6f; p.spines = 3; }
            case IMP -> { p.domeL = 8; p.limb = 0.8f; p.torso = 0.8f; p.tailSegs = 5; p.tailEnd = 4; p.tubeLen = 0; p.ribs = 2; p.spines = 0; }
            case ALPHA -> { p.style = 3; p.horns = 2; p.domeW = 4.8f; p.torso = 1.2f; p.limb = 1.2f; p.plates = 1; p.spines = 4; p.ribs = 4; p.cheek = true; p.elbow = true; }
            case CRAWLER -> { p.legless = true; p.limb = 0.8f; p.torso = 0.85f; p.domeL = 11; p.spines = 5; p.ribs = 4; p.clawL = 1.4f; p.tailEnd = 4; p.armK = 1.1f; }
            case BIOMORPH -> { p.limb = 0.9f; p.torso = 0.95f; p.domeL = 16; p.domeH = 4.4f; p.ribs = 6; p.spines = 3; p.clawL = 1.3f; p.tubeLen = 0; p.tailEnd = 0; }
            case SIREN -> { p.style = 2; p.fan = 8.5f; p.horns = 3; p.domeL = 11; p.limb = 0.85f; p.torso = 0.85f; p.sac = true; p.spines = 2; p.ribs = 3; p.tailEnd = 4; }
            case SEVEN -> { p.spines = 1; p.domeL = 16; p.limb = 0.95f; p.ribs = 4; }
            case THRASHER -> { p.style = 3; p.horns = 0; p.domeW = 9f; p.domeH = 6f; p.limb = 1.5f; p.torso = 1.5f; p.mand = true; p.cheek = true; p.tubeLen = 0; p.ribs = 0; p.spines = 5; p.tailSegs = 3; p.tailEnd = 4; p.tailT = 1.3f; p.sac = true; p.legK = 0.8f; }
            case ULTRAMORPH -> { p.style = 2; p.fan = 10; p.domeL = 16; p.torso = 1.1f; p.limb = 1.1f; p.armK = 1.2f; p.legK = 1.15f; p.upright = 0.2f; p.ribs = 6; p.spines = 5; p.mand = true; p.plates = 1; p.tailEnd = 1; }
            case BIODRONE -> { p.spines = 0; p.ribs = 3; p.limb = 0.9f; p.tubeLen = 8; }
            case INFECTOID -> { p.style = 0; p.domeL = 8; p.domeW = 3.8f; p.limb = 0.7f; p.torso = 0.75f; p.armK = 1.2f; p.upright = 0.2f; p.bare = true; p.tailSegs = 0; p.ribs = 7; p.tubeLen = 0; p.spines = 0; p.neckK = 1.2f; }
            case SYMBIOTIC -> { p.style = 5; p.rider = true; p.domeL = 9; p.domeW = 5.6f; p.torso = 1.5f; p.limb = 1.5f; p.armK = 1.3f; p.plates = 2; p.spines = 5; p.ribs = 3; p.knee = true; p.elbow = true; p.tubeLen = 0; p.tailEnd = 2; p.tailSegs = 5; p.mand = true; }
            case BELLYBURSTER -> { p.domeL = 7; p.limb = 0.8f; p.torso = 0.8f; p.tubeLen = 0; p.ribs = 2; p.spines = 0; p.tailSegs = 5; p.tailEnd = 4; p.belly = true; }
            case BLOODBURSTER -> { p.style = 4; p.domeW = 4.2f; p.limb = 0.75f; p.torso = 0.8f; p.tubeLen = 0; p.ribs = 0; p.spines = 3; p.tailSegs = 4; p.tailEnd = 4; }
            case GOREBURSTER -> { p.style = 4; p.sac = true; p.domeW = 5f; p.limb = 0.9f; p.tubeLen = 0; p.ribs = 3; p.spines = 5; p.tailSegs = 3; p.tailEnd = 4; p.belly = true; }
            case NEOMORPH -> { p.style = 4; p.domeW = 4.6f; p.armK = 1.25f; p.legK = 1.1f; p.neckK = 1.25f; p.upright = 0.15f; p.limb = 0.7f; p.torso = 0.75f; p.tailSegs = 3; p.tailEnd = 4; p.spines = 6; p.ribs = 0; p.tubeLen = 0; p.clawL = 1.1f; }
            // gaunt, long-limbed, skull-faced humanoid: swept-back smooth cranium, hanging arms, bare ribcage, no tail
            case NEWBORN -> { p.style = 0; p.domeL = 8; p.domeH = 3.4f; p.domeW = 3.2f; p.headW = 0.85f; p.limb = 0.6f; p.torso = 0.62f; p.armK = 1.5f; p.legK = 1.25f; p.neckK = 1.6f; p.upright = 0.3f; p.bare = true; p.clawL = 1.6f; p.tailSegs = 0; p.ribs = 8; p.spines = 0; p.tubeLen = 0; p.brow = true; p.cheek = true; }
            case DEACON -> { p.domeL = 17; p.domeH = 3.2f; p.domeW = 3.0f; p.limb = 0.8f; p.armK = 1.15f; p.upright = 0.25f; p.tailSegs = 5; p.tailEnd = 4; p.ribs = 3; p.tubeLen = 0; p.headW = 0.85f; p.neckK = 1.15f; }
            case BOILER -> { p.sac = true; p.domeL = 15; p.domeW = 3.3f; p.torso = 0.8f; p.spines = 9; p.limb = 0.68f; p.armK = 1.25f; p.legK = 1.12f; p.tailEnd = 4; p.ribs = 10; p.neckK = 1.45f; p.upright = 0.12f; }   // gaunt, skeletal frame with a long narrow head
            case PROTOMORPH -> { p.style = 4; p.domeW = 4.4f; p.ribs = 1; p.spines = 5; p.limb = 0.95f; p.tailEnd = 1; p.cheek = true; p.tubeLen = 0; }
            case STALKER -> { p.style = 5; p.mand = true; p.domeL = 11; p.limb = 1.2f; p.torso = 1.2f; p.tailT = 1.25f; p.spines = 7; p.ribs = 3; p.plates = 1; p.clawL = 1.2f; }
            case KING -> { p.style = 3; p.horns = 6; p.carapace = true; p.plates = 2; p.elbow = true; p.knee = true; p.torso = 1.2f; p.limb = 1.2f; p.domeL = 9; p.domeH = 5; p.ribs = 4; p.spines = 5; p.tubeLen = 0; }
            case CHARGER -> { p.style = 3; p.horns = 4; p.carapace = true; p.limb = 1.3f; p.tailSegs = 5; p.tailEnd = 2; p.domeL = 6; p.domeH = 5; p.domeW = 5; p.torso = 1.1f; p.tubeLen = 0; p.ribs = 0; }
            case BRUTE -> { p.style = 5; p.domeL = 8; p.domeW = 6.6f; p.domeH = 6; p.plates = 2; p.spines = 4; p.armK = 1.3f; p.torso = 1.4f; p.limb = 1.4f; p.knee = true; p.elbow = true; p.tailEnd = 0; p.tailT = 1.2f; p.ribs = 3; p.clawL = 1.3f; }
            case BULL_ALIEN -> { p.style = 3; p.horns = 2; p.torso = 1.4f; p.limb = 1.3f; p.armK = 0.95f; p.neckK = 0.6f; p.cheek = true; p.mand = true; p.brow = true; p.domeL = 8; p.domeH = 5; p.domeW = 5; p.plates = 2; p.tailEnd = 1; p.ribs = 4; p.spines = 9; }
            case PATHOGEN_RUNNER -> { p.style = 4; p.limb = 0.8f; p.torso = 0.85f; p.tailSegs = 6; p.spines = 5; p.domeW = 4f; p.tailEnd = 4; p.ribs = 0; p.tubeLen = 0; p.clawL = 1.2f; p.mand = true; p.singleNail = true; }
            case PATHOGEN_DRONE -> { p.style = 4; p.domeW = 4f; p.limb = 0.95f; p.torso = 0.95f; p.armK = 1.2f; p.legK = 1.1f; p.neckK = 1.05f; p.upright = 0.1f; p.tailSegs = 9; p.tailEnd = 0; p.spines = 5; p.ribs = 7; p.tubeLen = 0; p.clawL = 1.45f; }
            case PATHOGEN_STALKER -> { p.bare = true; p.limb = 0.85f; p.torso = 1.12f; p.neckK = 0.55f; p.tailSegs = 0; p.spines = 7; p.ribs = 4; p.tubeLen = 0; p.clawL = 0.9f; }
            case PATHOGEN_POPPER -> { p.bare = true; p.legless = true; p.armless = true; p.tailSegs = 0; p.ribs = 0; p.spines = 0; p.tubeLen = 0; }
            case PATHOGEN_HUSK -> { p.bare = true; p.limb = 0.8f; p.torso = 0.8f; p.armK = 1.12f; p.legK = 1.2f; p.neckK = 0.75f; p.upright = 0.6f; p.tailSegs = 0; p.ribs = 0; p.spines = 0; p.tubeLen = 0; p.clawL = 1.0f; }
            case PATHOGEN_BLIGHT -> { p.style = 4; p.sac = true; p.mand = true; p.domeW = 4.8f; p.spines = 4; p.tailEnd = 4; p.tubeLen = 0; p.ribs = 0; p.limb = 1.1f; }
            case PATHOGEN_BRUTE -> { p.style = 4; p.torso = 1.3f; p.limb = 1.2f; p.spines = 4; p.tailSegs = 0; p.domeW = 5f; p.ribs = 0; p.tubeLen = 0; }
            case PATHOGEN_QUEEN -> { p.style = 4; p.domeW = 6f; p.horns = 6; p.carapace = true; p.mand = true; p.torso = 1.2f; p.spines = 9; p.tubeLen = 0; p.ribs = 0; p.tailEnd = 1; }
            case BURSTER, EXPLODER -> { p.glowHead = true; p.style = 4; p.domeW = 6.4f; p.limb = 0.8f; p.torso = 0.85f; p.tubeLen = 0; p.cheek = true; p.spines = 6; p.clawL = 1.3f; p.ribs = 3; p.tailEnd = 0; p.tailT = 0.8f; }
            case PROWLER -> { p.style = 1; p.domeL = 9; p.brow = true; p.limb = 0.8f; p.tubeLen = 0; p.spines = 2; p.ribs = 6; p.tailT = 0.85f; p.tailEnd = 0; p.clawL = 1.4f; }
            case ARACHNID -> { p.style = 2; p.fan = 9; p.domeL = 9; p.domeH = 3.6f; p.mand = true; p.spines = 4; p.limb = 1.1f; p.tubeLen = 0; p.clawL = 1.3f; p.ribs = 2; p.tailEnd = 0; }
            default -> {}
        }
        // strain-wide family traits, applied to every rank so a faction reads as one family
        if (!c.mutant()) p.domeL = Math.min(26f, p.domeL * 1.3f);
        if (!c.mutant() && p.style != 4) { p.domeH *= 1.22f; p.domeW *= 1.1f; }
        if (!c.mutant() && !p.bare && p.style != 4) p.cheek = true;               // cheek bones on every classic face   // fuller, higher crown   // reference renders: the cranium runs about as long as the torso
        switch (c) {   // mutant silhouettes: neck, posture and trunk proportions pushed apart so the line-up reads at a glance
            case HULK_XENO -> { p.neckK = 0.62f; p.upright = 0f; p.torso *= 1.08f; }
            case HUSK_XENO -> { p.neckK = 0.7f; p.torso *= 1.05f; }
            case BONE_XENO -> { p.neckK = 1.55f; p.upright = 0.18f; p.torso *= 0.92f; }
            case WITHER_XENO -> { p.neckK = 1.3f; p.upright = 0.2f; p.torso *= 0.9f; }
            case VOID_XENO -> { p.neckK = 1.45f; p.upright = 0.28f; p.legK = Math.max(p.legK, 1.45f); }
            case BLAST_XENO -> { p.neckK = 0.85f; p.torso *= 1.1f; }
            case FROST_XENO, FROZEN_XENO -> { p.neckK = 0.8f; p.upright = 0.05f; }
            case HOG_XENO -> { p.neckK = 0.5f; p.torso *= 1.1f; }
            case JUNGLE_XENO -> { p.neckK = 1.2f; p.upright = 0.12f; p.armK = Math.max(p.armK, 1.5f); }
            case SHULKER_XENO -> { p.neckK = 0.7f; }
            case BLAZE_XENO -> { p.neckK = 0.9f; p.upright = 0.1f; }
            default -> {}
        }
        if (c.red() && c != Caste.RED_DRONE) { p.blade = true; p.cheek = true; p.clawL *= 1.25f; p.spines += 3; p.elbow = true; }                       // killers: blades, long claws, spiky
        if (c.kSeries()) { p.plates = Math.max(p.plates, 1); p.elbow = true; p.knee = true; p.limb *= 1.1f; p.torso *= 1.08f; p.ribs = Math.max(p.ribs, 3); }   // armoured
        if (c.cloneStrain() || c == Caste.CLONE_XENOMORPH) { p.ribs = Math.max(p.ribs, 5); p.spines = Math.max(p.spines, 4); p.brow = true; p.cheek = true; p.tailT *= 0.9f; }   // lab clones: sinewy, human-ish brow
        if (c.id.startsWith("pathogen") || c == Caste.HARBINGER || c == Caste.THRASHER) if (!p.bare) { p.mand = c != Caste.PATHOGEN_DRONE; p.spines = Math.max(p.spines, 4); }                         // mutated: arthropod mandibles, quills
        return p;
    }

    public static LayerDefinition create(Caste c) {
        Sp sp = spec(c);
        float T = sp.torso * 0.93f, L = sp.limb * 0.86f;       // slimmer frame, closer to the film suit / statue proportions
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition hips = root.addOrReplaceChild("hips", CubeListBuilder.create(), PartPose.offset(0, 11, 1));

        // torso
        CubeListBuilder bodyB = CubeListBuilder.create();                               // trunk, limbs, neck and face are lofts: see lofts()
        boolean spine = c != Caste.PATHOGEN_HUSK && c != Caste.PATHOGEN_POPPER;
        if (spine) for (int i = 0; i < 5; i++) knob(bodyB, -0.9f - (i % 2) * 0.25f, -9f + i * 1.9f, 1.9f, 1.8f + (i % 2) * 0.5f, 1.3f, 1.5f + (i % 2) * 0.6f);   // vertebrae
        if (sp.belly) add(bodyB, -3.8f * T, -7, -5, 7.6f * T, 8, 2.4f);               // distended belly
        PartDefinition body = hips.addOrReplaceChild("body", bodyB, PartPose.offset(0, -1, -1));
        CubeListBuilder chestB = CubeListBuilder.create();
        if (spine) for (int i = 0; i < 6; i++) knob(chestB, -0.9f - (i % 2) * 0.25f, -8.4f + i * 1.4f, 3.0f, 1.8f + (i % 2) * 0.5f, 1.1f, 1.5f + (i % 2) * 0.7f);   // vertebrae
        if (c == Caste.BRUTE) for (int i = 0; i < 9; i++) {   // the Brute's mane of tall bone spikes over the shoulders and spine
            float bx = (-4.8f + i * 1.2f) * T, len = 8 + (i * 7 % 4) * 2.2f;
            spike(chestB, bx - 0.5f, -9.5f - len, 0.4f + (i % 3) * 1.4f, 1.0f, len, 1.0f);
        }     // shoulder hump behind the neck, as on the reference renders
        for (int i = 0; i < sp.spines; i++) { float y = -8.2f + i * (8.4f / Math.max(1, sp.spines)); spike(chestB, -0.6f, y, 3.7f, 1.2f, 1.5f, 3.6f + (i % 2) * 1.2f); }
        CubeListBuilder quillB = CubeListBuilder.create();
        if (c == Caste.SPIKER) for (int i = 0; i < 16; i++) {   // quill field: long swept-back spikes across the back and shoulders
            float qx = -4.2f * T + (i % 4) * 2.8f * T, qy = -8.5f + (i / 4) * 2.4f, ql = 7 + (i * 5 % 4) * 2.2f;
            spike(quillB, qx, qy, 4.6f, 1.0f, 1.0f, ql + 2.2f);
        }
        if (sp.dreads && !c.mutant()) for (int i = 0; i < 4; i++) { float ry = -5.6f + i * 1.8f, rl = 5.4f - i * 0.7f; spike(chestB, 4.0f * T, ry, -1.2f, rl + 0.6f, 1.0f, 1.0f); spike(chestB, -4.6f * T - rl, ry, -1.2f, rl + 0.6f, 1.0f, 1.0f); }   // ribs jutting out of the flanks (Predalien)
        for (int i = 0; i < sp.plates; i++) {
            add(chestB, -5.6f * T, -9f, -3.2f + i * 0.4f, 3.2f, 1.6f, 6.4f); add(chestB, 2.4f * T, -9f, -3.2f + i * 0.4f, 3.2f, 1.6f, 6.4f);   // pauldrons
            if (i == 1) { spike(chestB, -6.0f * T, -12.4f, -2.2f, 1.5f, 4f, 1.5f); spike(chestB, 4.6f * T, -12.4f, -2.2f, 1.5f, 4f, 1.5f); }          // shoulder spikes
        }
        if (sp.carapace) { add(chestB, -4.4f * T, -9.2f, 3.6f, 8.8f * T, 10.5f, 2.2f); add(chestB, -5f * T, -9.8f, 3.2f, 10f * T, 1.6f, 3f); }
        if (sp.belly) add(chestB, -4.4f * T, -2.5f, -4.8f, 8.8f * T, 3.5f, 2f);
        PartDefinition chest = body.addOrReplaceChild("chest", chestB, PartPose.offset(0, c == Caste.PATHOGEN_POPPER ? -2 : -8.5f, 0));
        if (c == Caste.SPIKER) chest.addOrReplaceChild("quills", quillB, PartPose.offset(0, 4f, 0));
        CubeListBuilder neckB = CubeListBuilder.create();
        if (sp.rider) {   // a small rider xenomorph perched between the shoulders
            add(chestB, -1.6f, -12.5f, -1.2f, 3.2f, 3.6f, 3.6f); add(chestB, -1.2f, -15f, -2.4f, 2.4f, 2.6f, 5.5f); add(chestB, -0.5f, -15.8f, 0.5f, 1f, 1f, 3f);
            add(chestB, -2.8f, -11.5f, -0.5f, 0.9f, 3.4f, 0.9f); add(chestB, 1.9f, -11.5f, -0.5f, 0.9f, 3.4f, 0.9f);
        }
        if (sp.wings) for (int sg = -1; sg <= 1; sg += 2)   // folded membrane wings
            chest.addOrReplaceChild(sg > 0 ? "wingL" : "wingR", bone(-0.6f, -0.6f, -0.6f, 1.2f, 17, 1.2f), PartPose.offsetAndRotation(sg * 4.4f * T, -8.0f, 2.2f, 0.12f, sg * 0.3f, sg * -0.12f));   // folded: hangs down the flank
        PartDefinition neck = chest.addOrReplaceChild("neck", neckB, PartPose.offset(0, c == Caste.PATHOGEN_POPPER ? -2 : -7.5f, 0));

        // head
        float hw = sp.headW;
        CubeListBuilder headB = CubeListBuilder.create();                 // low eyeless face; the dome rides over it from the very front
        if (!sp.bare) for (int i = 0; i < 4; i++) tooth(headB, (i - 1.5f) * 0.9f * hw - 0.2f, 0.8f, -6.25f, 0.45f, 1.0f + (i % 3 == 0 ? 0 : 0.4f), 0.4f);   // front fangs
        if (sp.brow) slab(headB, -2.5f * hw, -3.2f, -6.3f, 5.0f * hw, 1.0f, 2.5f);
        if (sp.bare && c == Caste.NEWBORN) { headB.texOffs(Sculpt.SOCKET, 0).addBox(-2.0f * hw, -1.9f, -6.35f, 1.5f, 1.3f, 0.5f).addBox(0.5f * hw, -1.9f, -6.35f, 1.5f, 1.3f, 0.5f).addBox(-0.4f, -0.6f, -6.35f, 0.8f, 0.7f, 0.4f); }   // dark eye sockets and nose pit: a skull-like human face
        PartDefinition head = neck.addOrReplaceChild("head", headB, PartPose.offset(0, c == Caste.PATHOGEN_POPPER ? -1 : -4.5f, c == Caste.PATHOGEN_POPPER ? -8.5f : 0));
        head.addOrReplaceChild("dome", CubeListBuilder.create(), PartPose.ZERO);         // cranium: a loft, see lofts()
        CubeListBuilder rid = CubeListBuilder.create();
        if (sp.style == 5) for (int i = 0; i < 6; i++) spike(rid, -0.6f, -4.6f - sp.domeH * 0.8f + (i % 2) * 0.8f + i * 0.2f, -5f + i * 2.4f, 1.2f, 3.6f - (i % 2) * 0.8f, 1.4f);
        if (sp.cheek) { for (int sg = -1; sg <= 1; sg += 2) { box2(rid, sg * 2.25f * hw - 0.45f, -1.2f, -4.6f, 0.9f, 0.9f, 4.6f); box2(rid, sg * 2.3f * hw - 0.4f, 0.1f, -3.4f, 0.8f, 0.8f, 3.8f); }   // jaw tendons, half sunk into the cheek
         }
        head.addOrReplaceChild("ridges", rid, PartPose.ZERO);
        CubeListBuilder fanB = CubeListBuilder.create();
        if (sp.style == 2) {   // royal crest: a swept-back armoured hood (centre keel, broad wings, flared rear edge with spines), not a flat board
            float fw = sp.fan;                                             // the hood itself is a loft
            for (int i = 0; i < sp.horns; i++) { float x = -fw * 0.42f + 0.4f + i * ((fw * 0.84f - 0.8f) / Math.max(1, sp.horns - 1)); spike(fanB, x - 0.7f, crestY(x, 17f, fw) - 0.5f, 15.5f, 1.4f, 1.4f, 6.5f + (i % 2) * 2f); }
        }
        head.addOrReplaceChild("fan", fanB, PartPose.rotation(-0.22f, 0, 0));
        CubeListBuilder hornB = CubeListBuilder.create();
        if (sp.style == 3) {   // armoured helmet crest (Crusher/Charger/Brute/King): thick sloped block with a brow overhang, side cheek plates
            float W = Mth.clamp(sp.domeW, 5f, 7f) + 2.2f;
            if (sp.horns != 2 && sp.horns != 1) for (int i = 0; i < sp.horns; i++) {   // crown spikes along the crest
                float x = -W * 0.4f + i * (W * 0.8f / Math.max(1, sp.horns - 1));
                spike(hornB, x - 0.7f, -12f - (i % 2) * 1.6f, -0.5f + (i % 3) * 1.2f, 1.4f, 4.6f + (i % 2) * 1.6f, 1.4f);
            }
        }
        head.addOrReplaceChild("horns", hornB, PartPose.offsetAndRotation(0, -1, -1.5f, -0.1f, 0, 0));
        CubeListBuilder dr = CubeListBuilder.create();
        if (sp.dreads) for (int sd = -1; sd <= 1; sd += 2) for (int k = 0; k < 6; k++) rope(dr, sd * (3.6f * hw + k * 0.95f) - 0.5f, -1, (k % 3) * 0.7f - 0.5f, 1.0f, 14 + (k & 1) * 4 + (5 - k) * 1.2f, 1.0f);   // ropes of dreadlocks hang from both sides of the skull, over the shoulders
        head.addOrReplaceChild("dreads", dr, PartPose.offsetAndRotation(0, -1.5f, 2.5f, -0.18f, 0, 0));
        CubeListBuilder bulbB = CubeListBuilder.create();
        if (sp.style == 4) {
            float bw = sp.domeW + 1.6f;
            // the skull itself is a loft
            slab(bulbB, -2, -3.4f, -6.5f, 4, 3, 2.5f);
            for (int i = 0; i < sp.horns; i++) { float x = -4 + i * (8f / Math.max(1, sp.horns - 1)); spike(bulbB, x, -11f - (i % 2) * 1.5f, 0.5f, 1.2f, 4.5f + (i % 2) * 1.5f, 1.2f); }
        }
        head.addOrReplaceChild("bulb", bulbB, PartPose.ZERO);

        CubeListBuilder jawB = CubeListBuilder.create();
        for (int i = 0; i < (sp.bare ? 0 : 6); i++) { float th = 0.9f + (i % 2) * 0.6f; tooth(jawB, -1.8f * hw, -th, -5.6f + i * 1.1f, 0.45f, th, 0.45f); tooth(jawB, 1.35f * hw, -th, -5.6f + i * 1.1f, 0.45f, th, 0.45f); }
        if (!sp.bare) for (int i = 0; i < 4; i++) tooth(jawB, (i - 1.5f) * 0.85f * hw - 0.2f, -0.9f, -6.15f, 0.4f, 0.9f, 0.4f);
        if (!sp.bare) for (int i = 0; i < 4; i++) { float th = 0.7f + (i % 2) * 0.4f; tooth(jawB, -1.15f * hw, -th, -4.9f + i * 1.25f, 0.4f, th, 0.4f); tooth(jawB, 0.75f * hw, -th, -4.9f + i * 1.25f, 0.4f, th, 0.4f); }   // second, inner row: the double set of metal teeth
        if (c == Caste.DEACON) jawB.texOffs(Sculpt.ROPE, 0).addBox(-0.7f, -0.4f, -15f, 1.4f, 0.6f, 11f).addBox(-0.5f, -0.2f, -17f, 1.0f, 0.5f, 2.2f);   // long tongue lolling out of the open mouth
        if (sp.sac) box2(jawB, -2.6f, 1.4f, -4.5f, 5.2f, 3.2f, 6);
        // pharyngeal jaw: a telescoping, ribbed tube of four tapering segments ending in a ring of needle teeth around a centre fang
        CubeListBuilder inB = pipe(-1.0f, -0.9f, 0.5f, 2.0f, 1.8f, 2.6f);                    // hidden rear body
        knob(inB, -1.5f, -1.2f, -1.2f, 3.0f, 2.4f, 1.3f);                                         // fleshy collar where it emerges
        inB.texOffs(Sculpt.TUBE, 0).addBox(-0.95f, -0.85f, -2.2f, 1.9f, 1.7f, 3.0f).addBox(-0.8f, -0.7f, -5.0f, 1.6f, 1.4f, 2.9f).addBox(-0.65f, -0.55f, -7.2f, 1.3f, 1.1f, 2.3f).addBox(-0.5f, -0.45f, -8.8f, 1.0f, 0.9f, 1.7f);
        for (int k = 0; k < 4; k++) { float z = -2.0f - k * 2.2f, w = 1.1f - k * 0.17f; inB.texOffs(Sculpt.TUBE, 0).addBox(-w - 0.15f, -w * 0.9f - 0.15f, z, 2 * w + 0.3f, 1.8f * w + 0.3f, 0.45f); }   // segment rings
        for (int i = 0; i < 3; i++) { tooth(inB, -1.0f, -0.2f, -2.4f - i * 2.2f, 0.35f, 0.7f, 0.4f); tooth(inB, 0.65f, -0.2f, -2.4f - i * 2.2f, 0.35f, 0.7f, 0.4f); }   // side teeth rows
        tooth(inB, -0.7f, -0.7f, -10.0f, 0.35f, 0.35f, 1.3f); tooth(inB, 0.35f, -0.7f, -10.0f, 0.35f, 0.35f, 1.3f); tooth(inB, -0.7f, 0.25f, -10.0f, 0.35f, 0.35f, 1.3f); tooth(inB, 0.35f, 0.25f, -10.0f, 0.35f, 0.35f, 1.3f);
        tooth(inB, -0.2f, -0.2f, -10.6f, 0.4f, 0.4f, 1.8f);                                      // centre fang
        head.addOrReplaceChild("inner", ownHead(c) ? CubeListBuilder.create() : inB, PartPose.offset(0, 0.4f, -1.5f));
        CubeListBuilder upT = CubeListBuilder.create();
        for (int i = 0; i < (sp.bare ? 0 : 5); i++) { float th = 1.0f + ((i + 1) % 2) * 0.6f; tooth(upT, -2 * hw, 0.9f, -5.7f + i * 1.2f, 0.45f, th, 0.45f); tooth(upT, 1.55f * hw, 0.9f, -5.7f + i * 1.2f, 0.45f, th, 0.45f); }
        if (sp.mand) { box2(upT, -4f * hw, -0.5f, -8f, 1.3f, 1.3f, 6); box2(upT, 2.7f * hw, -0.5f, -8f, 1.3f, 1.3f, 6); claw(upT, -3.6f * hw, -0.5f, -10.6f, 1.1f, 1.1f, 3.2f); claw(upT, 2.5f * hw, -0.5f, -10.6f, 1.1f, 1.1f, 3.2f); }
        if (!sp.bare) for (int i = 0; i < 4; i++) { float th = 0.7f + ((i + 1) % 2) * 0.4f; tooth(upT, -1.15f * hw, 0.9f, -4.7f + i * 1.25f, 0.4f, th, 0.4f); tooth(upT, 0.75f * hw, 0.9f, -4.7f + i * 1.25f, 0.4f, th, 0.4f); }
        if (sp.snout) for (int i = 0; i < 6; i++) for (int sg = -1; sg <= 1; sg += 2) {      // interlocking rows down the long jaws
            float z = -7.2f - i * 1.35f, w = 1.62f - i * 0.13f, th = 1.0f + (i * 5 % 3) * 0.35f; tooth(upT, sg * w - 0.22f, 0.6f, z, 0.45f, th, 0.45f); tooth(jawB, sg * (w - 0.15f) - 0.22f, 0.1f - th, z - 1.5f, 0.45f, th, 0.45f);
        }
        head.addOrReplaceChild("upperTeeth", upT, PartPose.ZERO);
        head.addOrReplaceChild("jaw", jawB, PartPose.offset(0, 1, 1));

        // back pipes
        float tl = c.tubes ? sp.tubeLen * 0.78f : 0;
        CubeListBuilder pl = CubeListBuilder.create(), pr = CubeListBuilder.create();
        if (tl > 0) { ring(pl, -1.15f, -1.2f, 0, 2.3f, 2.3f, tl); ring(pr, -1.15f, -1.2f, 0, 2.3f, 2.3f, tl); }
        for (int i = 0; i * 2.6f < tl - 1; i++) { knob(pl, -1.5f, -1.55f, 0.8f + i * 2.6f, 3.0f, 3.0f, 0.9f); knob(pr, -1.5f, -1.55f, 0.8f + i * 2.6f, 3.0f, 3.0f, 0.9f); }   // ribbed rings
        PartDefinition tubL = chest.addOrReplaceChild("tubeL", pl, PartPose.offsetAndRotation(2 * T, -6.5f, 3.6f, 0.25f, 0.1f, 0));
        PartDefinition tubR = chest.addOrReplaceChild("tubeR", pr, PartPose.offsetAndRotation(-2 * T, -6.5f, 3.6f, 0.25f, -0.1f, 0));
        if (tl > 4) {   // tubes curve: a tapered tip segment bends up and out at the end
            tubL.addOrReplaceChild("tip", pipe(-0.8f, -0.8f, 0, 1.6f, 1.6f, tl * 0.45f), PartPose.offsetAndRotation(0, 0, tl - 0.4f, -0.55f, 0.18f, 0));
            tubR.addOrReplaceChild("tip", pipe(-0.8f, -0.8f, 0, 1.6f, 1.6f, tl * 0.45f), PartPose.offsetAndRotation(0, 0, tl - 0.4f, -0.55f, -0.18f, 0));
        }
        if (tl > 4) {   // second, lower pair of dorsal tubes like the film creature (four in all)
            tubL.addOrReplaceChild("low", pipe(-0.8f, -0.8f, 0, 1.6f, 1.6f, tl * 0.7f), PartPose.offsetAndRotation(0.7f, 4.4f, -0.6f, -0.22f, 0.14f, 0));
            tubR.addOrReplaceChild("low", pipe(-0.8f, -0.8f, 0, 1.6f, 1.6f, tl * 0.7f), PartPose.offsetAndRotation(-0.7f, 4.4f, -0.6f, -0.22f, -0.14f, 0));
        }

        // arms (index 0 = left / +x)
        for (int s = 0; s < 2; s++) {
            float sx = s == 0 ? 1 : -1;
            String n = s == 0 ? "L" : "R";
            CubeListBuilder ab = CubeListBuilder.create();
            if (sp.elbow) spike(ab, -0.6f, 6.5f, 1.0f * L, 1.2f, 1.3f, 4.2f);
            PartDefinition a = chest.addOrReplaceChild("arm" + n, ab, PartPose.offset(sx * 5 * T, -6.5f, 0));
            CubeListBuilder fb = CubeListBuilder.create();
            if (!sp.armless) add(fb, -0.3f, 1.2f, -1.3f * L - 0.45f, 0.6f, 6.5f, 0.6f);                 // bone ridge
            if (sp.blade) slab(fb, -0.4f, 0.5f, 1.1f * L, 0.8f, 10.5f, 1.9f);
            PartDefinition f = a.addOrReplaceChild("fore", fb, PartPose.offset(0, 8.5f, 0));
            float fl = 3.8f * sp.clawL;
            PartDefinition hd = f.addOrReplaceChild("hand", CubeListBuilder.create(), PartPose.offset(0, 10f, 0));
            for (int k = 0; k < 4; k++) {   // canon hand: three long two-jointed fingers + opposed thumb; each finger curls at two joints
                boolean th = k == 3;
                float fx = th ? (sx > 0 ? 1.45f * L : -2.05f * L) : (k - 1) * 1.05f * L - 0.3f;
                float f2 = th ? fl * 0.6f + 2f : fl * (k == 1 ? 1.45f : 1.25f), p1 = f2 * 0.55f, p2 = f2 - p1, w0 = th ? 0.65f : 0.6f;
                PartDefinition fg = hd.addOrReplaceChild("f" + k, sp.armless ? CubeListBuilder.create() : add(box(0, 0, -p1, w0, 0.7f, p1), -0.1f, -0.45f, -0.3f, 0.8f, 0.7f, 1.0f),
                    PartPose.offsetAndRotation(fx, th ? 0.2f : 0.3f, th ? -1.6f : -2.4f, 0.1f, th ? (sx > 0 ? 0.5f : -0.5f) : (k - 1) * 0.12f, 0));
                CubeListBuilder dc = box(0.05f, 0.1f, -(p2 + 0.4f), 0.5f, 0.55f, p2 + 0.4f);
                if (!sp.singleNail || k == 1) claw(dc, -0.02f, 0.05f, -(p2 + 0.4f) - 1.9f, 0.62f, 0.62f, 2.3f);
                fg.addOrReplaceChild("d", sp.armless ? CubeListBuilder.create() : dc, PartPose.offset(0, 0, -p1));
            }
            PartDefinition a2 = chest.addOrReplaceChild("arm2" + n, c.extraArms && c != Caste.PATHOGEN_STALKER ? box(-1, -1, -1, 2, 5.6f, 2) : CubeListBuilder.create(), c == Caste.PATHOGEN_STALKER ? PartPose.offset(sx * 2.7f * T, -4.5f, 3.0f) : PartPose.offset(sx * 3.6f * T, -3.5f, -2.5f));
            a2.addOrReplaceChild("fore", c.extraArms && c != Caste.PATHOGEN_STALKER ? claw(claw(claw(add(box(-0.8f, -0.4f, -0.8f, 1.6f, 5.8f, 1.6f), -1.2f, 5, -1.2f, 2.4f, 1, 2), -1.1f, 5.1f, -4.6f, 0.7f, 0.7f, 3.8f), -0.35f, 5.1f, -5f, 0.7f, 0.7f, 4.2f), 0.4f, 5.1f, -4.6f, 0.7f, 0.7f, 3.8f) : CubeListBuilder.create(), PartPose.offset(0, c == Caste.PATHOGEN_STALKER ? 11 : 4.5f, 0));
        }
        // legs
        for (int s = 0; s < 2; s++) {
            float sx = s == 0 ? 1 : -1;
            String n = s == 0 ? "L" : "R";
            CubeListBuilder tb = CubeListBuilder.create();
            if (sp.knee) spike(tb, -0.7f, 6.6f, -3.2f * L - 2, 1.4f, 1.6f, 3.4f);
            PartDefinition t = hips.addOrReplaceChild("thigh" + n, tb, PartPose.offset(sx * 4.2f * T, 0, 1));
            CubeListBuilder shB = CubeListBuilder.create();
            PartDefinition sh = t.addOrReplaceChild("shin", shB, PartPose.offset(0, 8, 0));
            CubeListBuilder ft = CubeListBuilder.create();
            for (int k = -1; k <= (sp.legless || c == Caste.PATHOGEN_HUSK ? -2 : 1); k++) { knob(ft, k * 1.15f * L - 0.5f, 0.3f, -7.3f, 1.0f, 1.2f, 3.4f); claw(ft, k * 1.15f * L - 0.38f, 0.2f, -9.4f, 0.76f, 0.8f, 2.6f); }   // toes with claw tips
            if (!sp.legless && c != Caste.PATHOGEN_HUSK) claw(ft, -0.5f, 0.1f, 0.9f, 1.0f, 1.2f, 2.9f);                                // heel spur
            sh.addOrReplaceChild("foot", ft, PartPose.offset(0, 8, 0));
        }
        if (c.attacks.contains(Attack.LAY)) {   // ovipositor: a ribbed tube under the tail root that unfolds during egg-laying, with an egg bulge sliding down it
            CubeListBuilder ob = box(-1.3f, -1.3f, 0, 2.6f, 2.6f, 11);
            for (int i = 0; i < 4; i++) add(ob, -1.7f, -1.7f, 1.2f + i * 2.6f, 3.4f, 3.4f, 0.6f);
            add(ob, -2.1f, -2.1f, 11, 4.2f, 4.2f, 3.2f);
            hips.addOrReplaceChild("ovi", ob, PartPose.offsetAndRotation(0, 2.5f, 3.5f, -0.75f, 0, 0));
        }
        // tail
        int N = Math.max(1, sp.tailSegs);
        PartDefinition tp = hips.addOrReplaceChild("tail0", sp.tailSegs == 0 ? CubeListBuilder.create() : bone(-2.4f * sp.tailT, -2.4f * sp.tailT, -1.2f, 4.8f * sp.tailT, 4.8f * sp.tailT, 8.4f), PartPose.offset(0, -0.5f, 4.5f));
        for (int i = 1; i < TAIL; i++) {
            float w = Math.max(1.1f, (4.6f - 3.5f * (float) Math.pow((float) i / Math.max(1, Math.min(N, TAIL) - 1), 0.85)) * sp.tailT);
            if (i >= sp.tailSegs) { tp = tp.addOrReplaceChild("tail" + i, CubeListBuilder.create(), PartPose.offset(0, 0, 7)); continue; }
            CubeListBuilder cb = bone(-w / 2, -w / 2, -0.4f, w, w, 7.6f);
            if (c != Caste.GODZILLAMORPH) spike(cb, -w * 0.16f, -w * 0.5f - 1.0f, 1.8f, w * 0.32f, 1.6f, 1.5f);    // serrated crest
            if (i == Math.min(N, TAIL) - 1) tailEnd(cb, sp.tailEnd, w);
            tp = tp.addOrReplaceChild("tail" + i, cb, PartPose.offset(0, 0, 7));
        }
        mutantParts(c, chest, head, T, L);
        godzillaFins(c, hips, chest);
        organParts(c, hips, chest, T);
        return LayerDefinition.create(mesh, TEX, TEX);
    }

    // ------------------------------------------------------------------ free-form skin
    private static float bump(float t) { return Mth.sqrt(Math.max(0, 1 - (1 - t) * (1 - t))); }      // 0..1 -> quarter-circle rise
    /** Closed ring in the x/y plane at z: half width, crown and belly heights around the widest line; pow > 1 pinches the sides to an edge. */
    static float[][] oval(int K, float cx, float cy, float z, float hw, float up, float down, float pow) {
        float[][] r = new float[K][];
        for (int k = 0; k < K; k++) { float a = k * Mth.TWO_PI / K, cs = Mth.cos(a), sn = Mth.sin(a); r[k] = new float[]{cx + hw * Math.signum(cs) * (float) Math.pow(Math.abs(cs), pow), cy - (sn > 0 ? up : down) * sn, z}; }
        return r;
    }
    /** The long eyeless cranium: rounded brow, smooth crown dropping and narrowing toward the back; ridged castes get lengthwise flutes. */
    private static Sculpt.Loft cranium(float W, float H, float Ln, float flute, int kind) {
        int n = 13, K = 16; float zf = -6.9f, zb = 1 + Ln; float[][][] g = new float[n][][];
        for (int i = 0; i < n; i++) {
            float t = i / (n - 1f), z = zf + (zb - zf) * (float) Math.pow(t, 1.35), tm = Mth.clamp((z - 1) / Ln, 0, 1);
            float front = bump(Mth.clamp((z - zf + 0.35f) / 6.5f, 0, 1)), back = bump(Mth.clamp((zb - z + 0.25f) / (Ln * 0.3f), 0, 1)), e = front * back;
            float bottom = -0.5f + 2.6f * tm * tm - 0.9f * tm + (1 - front) * 0.2f, hh = H * (1.12f - 0.42f * (float) Math.pow(tm, 1.3)), hw = W * (0.58f - 0.32f * (float) Math.pow(tm, 1.3));
            float side = bottom - hh * 0.3f;
            g[i] = oval(K, 0, side, z, hw * (0.25f + 0.75f * e), hh * 0.74f * (0.2f + 0.8f * e), hh * 0.3f * e, 0.85f);
            if (flute > 0) for (int k = 1; k < K / 2; k += 2) { g[i][k][1] += flute * hh * e; g[i][k][0] *= 1 - flute * 0.7f; }
        }
        return new Sculpt.Loft(kind, g, true, true);
    }
    private static float crestY(float x, float z, float fw) { float t = Mth.clamp((z + 7) / 25f, 0, 1), k = x / (fw * 0.5f); return -2.2f - 8.6f * Mth.sin(t * 1.7f) + (4.2f - 1.8f * t) * k * k; }
    /** Royal hood: a thin arched shield sweeping up and back from the brow, its rear rim cut into lobes. */
    private static Sculpt.Loft crest(float fw, int lobes, float dy, float len) {
        int n = 10, K = 24; float[][][] g = new float[n][K][];
        for (int i = 0; i < n; i++) {
            float t = i / (n - 1f), z = -7 + 25 * len * t, hw = fw * (0.15f + 0.36f * (float) Math.pow(Mth.sin(Math.min(1, t * 1.25f) * Mth.HALF_PI), 1.2) - 0.06f * t * t), th = 2.4f * (1 - 0.8f * t);
            for (int k = 0; k < K; k++) {
                float a = k * Mth.TWO_PI / K, cs = Mth.cos(a), sn = Mth.sin(a), x = hw * cs, q = Math.abs(cs), rim = t * t * t * 3.2f * Mth.abs(Mth.cos(cs * lobes * Mth.HALF_PI)) - 1.6f * t * q * q;
                g[i][k] = new float[]{x, crestY(x, -7 + 25 * t, fw) + dy - th * sn * (1 - 0.6f * q) * (sn < 0 ? 1 + 1.7f * Mth.sin(t * Mth.PI) * (1 - q) : 1) - 0.5f * t * Mth.abs(Mth.cos(cs * lobes * Mth.HALF_PI)) * Math.max(0, sn), z + rim};
            }
        }
        return new Sculpt.Loft(Sculpt.CREST, g, true, true);
    }
    /** Battering crest (Crusher, King, Titan...): a heavy wedge, blunt over the snout and flaring back over the neck. */
    private static Sculpt.Loft helmet(float W, float len, boolean ram) {
        int n = 10, K = 20; float z0 = ram ? -10.5f : -8, z1 = ram ? 15 : Math.min(12, 4 + len * 0.65f); float[][][] g = new float[n][K][];
        for (int i = 0; i < n; i++) {
            float t = i / (n - 1f), z = z0 + (z1 - z0) * t, fr = bump(Mth.clamp(t * 4.5f + 0.12f, 0, 1));
            float hw = W * (ram ? 0.55f + 0.85f * (float) Math.pow(t, 0.9) : 0.37f + 0.2f * Mth.sin(t * 2.4f)) * (0.55f + 0.45f * fr), top = -3.4f - (ram ? 8.2f : 4.4f) * Mth.sin(Math.min(1, t * (ram ? 1.0f : 1.35f)) * Mth.HALF_PI), th = (ram ? 3.6f : 4.4f) * (1 - 0.6f * t) * fr, droop = ram ? 4.6f * (0.45f + 0.55f * t) : 0.5f - 3.4f * t * t - top, root = fr * ((ram ? -1.6f : -0.6f) - (ram ? 9f : 3.5f) * Mth.square(Mth.clamp((z - 1) / (z1 - 1), 0, 1)));   // the underside stays seated on the skull, lifting only behind it
            for (int k = 0; k < K; k++) {
                float a = k * Mth.TWO_PI / K, cs = Mth.cos(a), sn = Mth.sin(a), q = Math.abs(cs);
                g[i][k] = new float[]{hw * Math.signum(cs) * (float) Math.pow(q, 0.8), sn > 0 ? top + droop * (float) Math.pow(q, ram ? 2.4 : 1.9) - 0.35f * th * sn : Mth.lerp(smooth((0.86f - q) / 0.32f), top + droop * (float) Math.pow(q, ram ? 2.4 : 1.9), Math.max(top + th, root)), z - (ram ? 3.0f : 2.4f) * t * q * q};
            }
        }
        return new Sculpt.Loft(Sculpt.CREST, g, true, true);
    }
    private static Sculpt.Loft horn(float sg, float x0, float k0) {              // out, up, and forward to a point
        int n = 8; float[][][] g = new float[n][][];
        for (int i = 0; i < n; i++) { float t = i / (n - 1f), r = 1.7f * k0 * (1 - 0.94f * t); g[i] = oval(8, sg * (x0 + 5.6f * k0 * Mth.sin(t * 1.35f)), -5.4f - 9.5f * k0 * (float) Math.pow(t, 1.5), -2.3f - 3.5f * t * t, r, r, r, 1); if (i > 0) for (float[] p : g[i]) { float dy = (p[1] - (-5.4f - 9.5f * k0 * (float) Math.pow(t, 1.5))); p[0] += sg * dy * 0.55f * t; } }
        return new Sculpt.Loft(Sculpt.CREST, g, true, true);
    }
    private static Sculpt.Loft leaf(float cx, float yaw, float hh, float z0, float len) {     // tail blade: a double-edged leaf with a thick keel
        int n = 9; float[][][] g = new float[n][8][];
        for (int i = 0; i < n; i++) {
            float t = i / (n - 1f), z = z0 + len * t, h = hh * (float) Math.pow(Mth.sin((float) Math.pow(t, 0.62) * Mth.PI), 0.9) + 0.55f * (1 - t) + 0.05f, th = 0.75f * (1 - 0.85f * t);
            for (int k = 0; k < 8; k++) { float a = k * Mth.TWO_PI / 8, cs = Mth.cos(a), sn = Mth.sin(a); g[i][k] = new float[]{cx + yaw * (z - z0) + th * Math.signum(cs) * (float) Math.pow(Math.abs(cs), 1.7), h * sn, z}; }
        }
        return new Sculpt.Loft(Sculpt.BLADE, g, true, true);
    }
    private static Sculpt.Loft wing() {                                           // folded bat wing hanging down the flank, trailing edge scalloped between the fingers
        int n = 12, K = 12; float[][][] g = new float[n][K][];
        for (int i = 0; i < n; i++) {
            float t = i / (n - 1f), y = 19 * t, lead = -0.4f + 1.5f * t, trail = 15.5f * (1 - 0.8f * t * t) - 2.4f * Math.abs(Mth.sin(t * 3 * Mth.PI)), mid = (lead + trail) / 2, h = (trail - lead) / 2;
            for (int k = 0; k < K; k++) { float a = k * Mth.TWO_PI / K, cs = Mth.cos(a), sn = Mth.sin(a); g[i][k] = new float[]{0.3f * sn, y, mid + h * cs}; }
        }
        return new Sculpt.Loft(Sculpt.MEMBRANE, g, true, true);
    }
    /** Smoothly interpolated profile: rows {along, ...values}, sampled at n rings. */
    private static float[][] sweep(float[][] row, int n) {
        float[][] o = new float[n][row[0].length]; float a = row[0][0], b = row[row.length - 1][0];
        for (int i = 0; i < n; i++) {
            float x = a + (b - a) * i / (n - 1); int j = 0; while (j < row.length - 2 && (b > a ? x > row[j + 1][0] : x < row[j + 1][0])) j++;
            float t = Mth.clamp((x - row[j][0]) / (row[j + 1][0] - row[j][0]), 0, 1); o[i][0] = x;
            for (int k = 1; k < row[0].length; k++) {                                // Catmull-Rom, so muscles swell instead of kinking
                float p0 = row[Math.max(0, j - 1)][k], p1 = row[j][k], p2 = row[j + 1][k], p3 = row[Math.min(row.length - 1, j + 2)][k];
                o[i][k] = 0.5f * (2 * p1 + (p2 - p0) * t + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t * t + (3 * p1 - p0 - 3 * p2 + p3) * t * t * t);
            }
        }
        return o;
    }
    /** Rings stacked along y from rows {y, halfWidth, front, back}; relief carves ribs (period per, amplitude amp, sloping with |x|). */
    static Sculpt.Loft column(int kind, float[][] rows, int n, int K, float sx, float sz, float per, float amp, float slope, float keel) {
        float[][] q = sweep(rows, n); float[][][] g = new float[n][K][];
        for (int i = 0; i < n; i++) for (int k = 0; k < K; k++) {
            float a = k * Mth.TWO_PI / K, cs = Mth.cos(a), sn = Mth.sin(a), x = q[i][1] * sx * Math.signum(cs) * (float) Math.pow(Math.abs(cs), 0.86), z = -sz * (sn > 0 ? q[i][2] : q[i][3]) * Math.signum(sn) * (float) Math.pow(Math.abs(sn), 0.86);
            float e = Mth.clamp(Math.min(i, n - 1 - i) / 3f, 0, 1), r = 1 + (amp == 0 ? 0 : amp * e * Mth.cos(Mth.TWO_PI * (q[i][0] + slope * Math.abs(x)) / per) * (1 - 0.7f * Math.max(0, -sn)));
            if (keel > 0 && sn > 0.9f) z -= keel * e;
            g[i][k] = new float[]{x * r, q[i][0], z * r};
        }
        return new Sculpt.Loft(kind, g, true, true);
    }
    /** Rings stacked along z from rows {z, halfWidth, top, bottom}. */
    static Sculpt.Loft beam(int kind, float[][] rows, int n, int K, float sx, float pow) {
        float[][] q = sweep(rows, n); float[][][] g = new float[n][][];
        for (int i = 0; i < n; i++) { float mid = (q[i][2] + q[i][3]) / 2, h = Math.max(0.05f, (q[i][3] - q[i][2]) / 2); g[i] = oval(K, 0, mid, q[i][0], q[i][1] * sx, h, h, pow); for (float[] p : g[i]) p[1] = mid + h * Math.signum(p[1] - mid) * (float) Math.pow(Math.min(1, Math.abs(p[1] - mid) / h), pow); }
        return new Sculpt.Loft(kind, g, true, true);
    }
    /** Dorsal plate in the sagittal plane, jagged like a maple leaf. up: grows along -y (hips, tail); otherwise along +z (upright back). */
    private static Sculpt.Loft fin(float h, float w, boolean up) {
        int n = 10; float[][][] g = new float[n][8][];
        for (int i = 0; i < n; i++) {
            float t = i / (n - 1f), jag = 1 + 0.32f * ((i & 1) == 0 ? 1 : -1) * Mth.sin(t * Mth.PI), hw = w * ((0.62f + 0.75f * t) * (1 - (float) Math.pow(t, 2.2)) * jag + 0.03f), th = 0.75f * (1 - 0.88f * t), sweep = -0.35f * w * t * t;
            for (int k = 0; k < 8; k++) { float a = k * Mth.TWO_PI / 8, cs = Mth.cos(a), sn = Mth.sin(a), x = th * Math.signum(cs) * (float) Math.pow(Math.abs(cs), 1.6), s = hw * sn, r = -0.8f + (h + 0.8f) * t; g[i][k] = up ? new float[]{x, -r, s - sweep} : new float[]{x, s + sweep, r}; }
        }
        return new Sculpt.Loft(Sculpt.FIN, g, true, true);
    }
    private static void anatomy(Caste c, Sp sp, java.util.function.BiConsumer<String, Sculpt.Loft> put) {
        float T = sp.torso * 0.93f, L = sp.limb * 0.86f, dz = Mth.sqrt(T), hw = sp.headW; String chest = "hips/body/chest", head = chest + "/neck/head";
        float ribs = sp.ribs == 0 ? 0 : 0.03f + 0.009f * Math.min(8, sp.ribs), hump = c.mutant() || sp.bare ? 0 : 1;
        if (c == Caste.PATHOGEN_POPPER) return;
        put.accept(chest, column(Sculpt.TRUNK, new float[][]{{-10.9f, 1.2f, 0.9f, 2.0f + 1.2f * hump}, {-9.5f, 2.7f, 2.5f, 3.3f + 1.2f * hump}, {-7.8f, 3.75f, 3.7f, 3.8f + 0.6f * hump}, {-5f, 3.9f, 4.2f, 3.8f}, {-2f, 3.45f, 3.9f, 3.4f}, {0.3f, 2.75f, 3.0f, 2.9f}, {1.7f, 2.2f, 2.3f, 2.4f}}, 31, 18, T, dz, 1.55f, ribs, 0.3f, 0.35f));
        put.accept("hips/body", column(Sculpt.TRUNK, new float[][]{{-10f, 1.9f, 1.9f, 2.0f}, {-8f, 2.35f, 2.35f, 2.4f}, {-5f, 2.25f, 2.2f, 2.4f}, {-2.4f, 2.7f, 2.6f, 2.8f}, {0.4f, 3.0f, 2.9f, 3.0f}, {1.9f, 2.2f, 2.1f, 2.4f}}, 23, 14, T, dz, 1.3f, sp.ribs == 0 ? 0 : 0.045f, -0.12f, 0));
        put.accept("hips", column(Sculpt.TRUNK, new float[][]{{-4.4f, 1.6f, 1.6f, 2.4f}, {-3f, 3.0f, 3.3f, 4.2f}, {-0.6f, 3.6f, 4.1f, 5.0f}, {1.6f, 2.9f, 3.4f, 4.3f}, {3.4f, 1.1f, 1.3f, 1.8f}}, 11, 14, T, dz, 1, 0, 0, 0));
        put.accept(chest + "/neck", column(Sculpt.NECK, new float[][]{{2.2f, 1.9f, 1.9f, 2.1f}, {0, 2.15f, 2.1f, 2.5f}, {-2.5f, 1.85f, 1.8f, 2.1f}, {-5f, 1.75f, 1.7f, 1.9f}, {-6f, 1.2f, 1.2f, 1.3f}}, 21, 12, L * 1.02f, L * 1.02f, 1.15f, sp.bare ? 0.02f : 0.075f, 0, 0));
        if (!ownHead(c)) put.accept(head, beam(Sculpt.FACE, new float[][]{{1.6f, 1.3f, -2.0f, 0.4f}, {0.2f, 2.35f, -3.0f, 1.0f}, {-2f, 2.4f, -3.0f, 1.1f}, {-4.2f, 2.2f, -2.6f, 1.1f}, {-5.7f, 1.85f, -2.1f, 1.05f}, {-6.6f, 1.15f, -1.3f, 0.85f}}, 12, 14, hw, 0.8f));
        if (!ownHead(c)) put.accept(head + "/jaw", beam(Sculpt.JAW, new float[][]{{2.6f, 1.0f, 0.1f, 1.3f}, {1f, 2.1f, -0.25f, 1.6f}, {-1.5f, 2.15f, 0, 1.6f}, {-4f, 1.95f, 0, 1.7f}, {-5.8f, 1.55f, 0.05f, sp.bare ? 1.6f : 2.2f}, {-6.8f, 0.95f, 0.35f, sp.bare ? 1.4f : 2.7f}, {-7.4f, 0.35f, 0.9f, sp.bare ? 1.2f : 2.3f}}, 13, 12, hw, 0.8f));
        for (String n : new String[]{"L", "R"}) {
            if (!sp.armless) put.accept(chest + "/arm" + n, column(Sculpt.LIMB, new float[][]{{-2.1f, 0.6f, 0.6f, 0.6f}, {-1.2f, 1.55f, 1.55f, 1.55f}, {0.3f, 1.95f, 1.95f, 1.9f}, {2.4f, 1.65f, 1.75f, 1.6f}, {4.8f, 1.2f, 1.25f, 1.2f}, {7.2f, 1.05f, 1.0f, 1.2f}, {8.5f, 1.25f, 1.15f, 1.45f}, {9.7f, 0.7f, 0.7f, 0.8f}}, 13, 10, L, L, 1, 0, 0, 0));
            if (!sp.armless) put.accept(chest + "/arm" + n + "/fore", column(Sculpt.LIMB, new float[][]{{-1.1f, 0.6f, 0.6f, 0.8f}, {0, 1.2f, 1.2f, 1.35f}, {1.8f, 1.6f, 1.7f, 1.5f}, {3.6f, 1.45f, 1.5f, 1.35f}, {6f, 0.98f, 1.0f, 0.95f}, {8.6f, 0.8f, 0.8f, 0.8f}, {10.2f, 0.95f, 0.85f, 0.9f}, {11f, 0.5f, 0.5f, 0.5f}}, 13, 10, L, L, 1, 0, 0, 0));
            if (!sp.armless) put.accept(chest + "/arm" + n + "/fore/hand", beam(Sculpt.PAW, new float[][]{{2.0f, 0.5f, 0.3f, 1.2f}, {1.2f, 1.0f, -0.2f, 1.5f}, {-0.4f, 1.4f, -0.15f, 1.6f}, {-1.9f, 1.6f, 0.05f, 1.5f}, {-3f, 1.2f, 0.4f, 1.2f}}, 7, 10, L, 0.9f));
            if (sp.legless) continue;
            put.accept("hips/thigh" + n, column(Sculpt.LIMB, new float[][]{{-2f, 1.0f, 1.1f, 1.1f}, {-0.8f, 2.1f, 2.4f, 2.4f}, {1.2f, 2.4f, 2.85f, 2.6f}, {3.5f, 2.05f, 2.4f, 2.15f}, {6f, 1.45f, 1.6f, 1.5f}, {8f, 1.4f, 1.65f, 1.4f}, {9.2f, 0.8f, 0.9f, 0.8f}}, 13, 12, L, L, 1, 0, 0, 0));
            put.accept("hips/thigh" + n + "/shin", column(Sculpt.LIMB, new float[][]{{-1.2f, 0.7f, 0.9f, 0.8f}, {0, 1.3f, 1.5f, 1.45f}, {1.7f, 1.4f, 1.25f, 2.0f}, {3.5f, 1.15f, 1.05f, 1.7f}, {5.6f, 0.88f, 0.9f, 1.05f}, {7.5f, 0.85f, 0.85f, 0.95f}, {8.5f, 0.9f, 1.0f, 0.95f}, {9.3f, 0.4f, 0.5f, 0.4f}}, 13, 10, L, L, 1, 0, 0, 0));
            put.accept("hips/thigh" + n + "/shin/foot", beam(Sculpt.PAW, new float[][]{{2.0f, 0.45f, 0, 1.1f}, {1.1f, 0.95f, -0.8f, 1.6f}, {-0.6f, 1.2f, -0.8f, 1.6f}, {-2.8f, 1.6f, -0.1f, 1.6f}, {-4.8f, 1.8f, 0.35f, 1.6f}, {-6f, 1.3f, 0.7f, 1.5f}}, 9, 10, L, 0.85f));
        }
        if (c == Caste.GODZILLAMORPH) {
            float[] h = {8.5f, 11.5f, 10.5f, 7.5f}; for (int i = 0; i < 4; i++) { put.accept(chest + "/fin" + i, fin(h[i], h[i] * 0.42f, false)); put.accept("hips/hfin" + i, fin(6.5f - i * 0.6f, 2.8f - i * 0.2f, true)); }
            for (int i = 4; i < 10; i++) put.accept(chest + "/fin" + i, fin(6.4f - Math.abs(i / 2 - 3) * 1.2f, 2.5f, false));
            StringBuilder t = new StringBuilder("hips"); for (int i = 0; i < Math.min(TAIL, sp.tailSegs); i++) { t.append("/tail").append(i); float w = Math.max(1.2f, 4.6f - i * 0.4f) * sp.tailT * 0.5f; Sculpt.Loft f = fin(4.8f - i * 0.45f, 2.3f - i * 0.15f, true); for (float[][] r : f.ring) for (float[] q : r) { q[1] -= w - 0.6f; q[2] += 3.4f; } put.accept(t.toString(), f); }
        }
    }
    static java.util.Map<String, java.util.List<Sculpt.Loft>> lofts(Caste c) {
        Sp sp = spec(c); var m = Sculpt.lofts(); String chest = "hips/body/chest/", head = chest + "neck/head/";
        java.util.function.BiConsumer<String, Sculpt.Loft> put = (k, l) -> m.computeIfAbsent(k, x -> new java.util.ArrayList<>()).add(l);
        anatomy(c, sp, put); organs(c, sp, put);
        boolean ram = c == Caste.CRUSHER || c == Caste.CHARGER;
        if (sp.style != 4 && sp.style != 3 && !ownHead(c)) put.accept(head + "dome", cranium(sp.domeW, sp.domeH, sp.domeL, sp.style == 1 ? 0.13f : 0, sp.bare ? Sculpt.SKULL : Sculpt.CRANIUM));
        if (sp.style == 2) { put.accept(head + "fan", crest(sp.fan, Mth.clamp(sp.horns, 3, 5), 0, 1)); if (sp.fan2) put.accept(head + "fan", crest(sp.fan * 1.24f, 4, 2.4f, 0.9f)); }
        if (sp.style == 3) {
            float W = Mth.clamp(sp.domeW, 5f, 7f) + 2.2f; put.accept(head + "horns", helmet(W, sp.domeL, ram));
            if (sp.horns == 2 || sp.horns == 1) for (int sg = -1; sg <= 1; sg += 2) put.accept(head + "horns", horn(sg, W * 0.46f, 1));
        }
        if (c == Caste.PATHOGEN_DRONE) put.accept(head + "bulb", tube(Sculpt.FLESH, 25, 16, new float[]{0, 0, -1.7f, -6.9f, 0.7f}, new float[]{0.35f, 0, -2.3f, -6.2f, 2.3f}, new float[]{1, 0, -3.4f, -3.2f, 3.5f}, new float[]{2, 0, -4.2f, 1.6f, 3.9f}, new float[]{3, 0, -4.4f, 6.8f, 3.2f}, new float[]{4, 0, -5.2f, 11.6f, 2.2f}, new float[]{5, 0, -7.4f, 15.6f, 1.3f}, new float[]{6, 0, -11f, 17.6f, 0.1f}));   // smooth skull swept back into one curled horn
        else if (sp.style == 4) {
            float bw = sp.domeW + 1.6f; int n = 11; float[][][] g = new float[n][][];
            for (int i = 0; i < n; i++) {
                float t = i / (n - 1f);
                if (c == Caste.NEOMORPH) {                                        // narrow muzzle, smooth arc back over a bulging, tapering hood
                    float w = bw * (0.3f + 0.62f * Mth.sin(Mth.PI * Math.min(1, t * 0.95f + 0.05f)) - 0.18f * t), h = 2.6f + 3.7f * Mth.sin(Mth.PI * Math.min(1, t * 1.02f + 0.02f)) - 1.6f * t, by = -0.7f - 1.7f * t;
                    g[i] = oval(16, 0, by - h * 0.4f, -7.0f + 20f * t, w * 0.5f, h * 0.6f, h * 0.4f, 0.9f);
                } else { float r = Mth.sqrt(Math.max(0.02f, 1 - (2 * t - 1) * (2 * t - 1))), swell = 1 - 0.3f * t; g[i] = oval(16, 0, -2.4f - 0.6f * t, -6.7f + 15.5f * t, bw * 0.55f * r * swell, 5.0f * r * swell, 2.3f * r, 0.85f); }
            }
            put.accept(head + "bulb", new Sculpt.Loft(sp.glowHead ? Sculpt.CRANIUM : Sculpt.FLESH, g, true, true));
        }
        if (sp.tailSegs > 0 && (sp.tailEnd == 0 || sp.tailEnd == 3)) {
            int N = Math.min(TAIL, Math.max(1, sp.tailSegs)); StringBuilder t = new StringBuilder("hips/tail0"); for (int i = 1; i < N; i++) t.append("/tail").append(i);
            { if (sp.tailEnd == 0) put.accept(t.toString(), leaf(0, 0, 3.9f, 2.5f, 17)); else { put.accept(t.toString(), leaf(1.1f, 0.13f, 3f, 4, 14)); put.accept(t.toString(), leaf(-1.1f, -0.13f, 3f, 4, 14)); } }
        }
        if (sp.wings) { put.accept(chest + "wingL", wing()); put.accept(chest + "wingR", wing()); }
        return m;
    }

    private static CubeListBuilder box2(CubeListBuilder b, float x, float y, float z, float w, float h, float d) { return add(b, x, y, z, w, h, d); }

    private static void tailEnd(CubeListBuilder cb, int kind, float w) {
        switch (kind) {
            case 0 -> { }                                                 // leaf blade: a loft
            case 1 -> { spike(cb, -0.9f, -0.9f, 4, 1.8f, 1.8f, 13); spike(cb, -0.4f, -3.2f, 7, 0.8f, 3.4f, 1.4f); spike(cb, -0.4f, -0.2f, 7, 0.8f, 3.4f, 1.4f); spike(cb, -0.35f, -2.4f, 11f, 0.7f, 2.6f, 1.1f); spike(cb, -0.35f, -0.2f, 11f, 0.7f, 2.6f, 1.1f); } // spear + barbs
            case 2 -> { add(cb, -3f, -3f, 1, 6, 6, 6); spike(cb, -0.8f, -6.2f, 3, 1.6f, 4f, 1.6f); spike(cb, -0.8f, 2.2f, 3, 1.6f, 4f, 1.6f); spike(cb, -6.2f, -0.8f, 3, 4f, 1.6f, 1.6f); spike(cb, 2.2f, -0.8f, 3, 4f, 1.6f, 1.6f); spike(cb, -0.8f, -0.8f, 6, 1.6f, 1.6f, 4f); } // spiked club
            case 3 -> add(cb, -1.4f, -0.8f, 3, 2.8f, 1.6f, 4);            // yoke of the twin blades (lofts)
            case 5 -> { }                                                 // fluke: a loft
            default -> spike(cb, -w * 0.42f, -w * 0.42f, 6.6f, w * 0.84f, w * 0.84f, 7);
        }
    }

    // ------------------------------------------------------------------ animation
    private float veil = 1;
    private float P;  // current chest pitch (world, rad)


    /** Silhouette extras for the mutant lineage: hulk shoulders, blaze orbiting shields, shulker lids, hog tusks, jungle vines, frost crystals, void spare arms, blast sacs, wither cape. */
    private static void mutantParts(Caste c, PartDefinition chest, PartDefinition head, float T, float L) {
        switch (c) {
            case HULK_XENO, HUSK_XENO, GORILLA_XENO -> {
                chest.addOrReplaceChild("trapL", box(2f * T, -11, -3.5f, 6 * T, 6, 8), PartPose.rotation(0, 0, 0.25f));
                chest.addOrReplaceChild("trapR", box(-8f * T, -11, -3.5f, 6 * T, 6, 8), PartPose.rotation(0, 0, -0.25f));
                chest.addOrReplaceChild("hump", add(box(-3.5f, -13.5f, 1, 7, 6, 7), -2f, -15.5f, 2.5f, 4, 3, 4), PartPose.ZERO);
            }
            case BLAZE_XENO -> { for (int i = 0; i < 3; i++) chest.addOrReplaceChild("shield" + i, add(box(-3.5f, -6, -13, 7, 12, 1.4f), -2.2f, -4.5f, -14.2f, 4.4f, 9, 1f), PartPose.offset(0, -1, 0)); }
            case SHULKER_XENO -> {
                chest.addOrReplaceChild("lidL", add(box(-1, -2, -1, 11, 3, 14), 1, -3.2f, 0, 8, 1.2f, 11), PartPose.offset(0.5f, -10.5f, 2));
                chest.addOrReplaceChild("lidR", add(box(-10, -2, -1, 11, 3, 14), -9, -3.2f, 0, 8, 1.2f, 11), PartPose.offset(-0.5f, -10.5f, 2));
            }
            case HOG_XENO -> {
                for (int s = -1; s <= 1; s += 2) {
                    PartDefinition t = head.addOrReplaceChild(s < 0 ? "tuskR" : "tuskL", box(-1f, -1f, -8, 2, 2, 8), PartPose.offsetAndRotation(s * 3.2f, 2.5f, -7f, 0.55f, 0, 0));
                    t.addOrReplaceChild("tip", spike(CubeListBuilder.create(), -0.95f, -0.95f, -7, 1.9f, 1.9f, 7), PartPose.offsetAndRotation(0, 0, -7.5f, 0.8f, 0, 0));
                }
                CubeListBuilder mane = CubeListBuilder.create();
                for (int i = 0; i < 6; i++) spike(mane, -0.8f, -13.5f - (i % 2) * 2, -3 + i * 1.8f, 1.6f, 7 + (i % 2) * 2, 1.6f);
                chest.addOrReplaceChild("maneHog", mane, PartPose.ZERO);
            }
            case JUNGLE_XENO -> {
                for (int s = -1; s <= 1; s += 2) {
                    PartDefinition v = chest.addOrReplaceChild(s < 0 ? "vineR" : "vineL", box(-0.6f, 0, -0.6f, 1.2f, 7, 1.2f), PartPose.offset(s * (5.2f * T + 1.5f), -8, 0.5f));
                    PartDefinition v2 = v.addOrReplaceChild("v2", box(-0.5f, 0, -0.5f, 1f, 7, 1f), PartPose.offset(0, 7, 0));
                    v2.addOrReplaceChild("v3", add(box(-0.4f, 0, -0.4f, 0.8f, 6, 0.8f), -1.6f, 5.5f, -0.1f, 3.2f, 0.3f, 2.4f), PartPose.offset(0, 7, 0));   // leaf at the tip
                }
            }
            case FROST_XENO, WINTERBEAST -> {
                for (int i = 0; i < 7; i++) {
                    float len = 8 + (i * 5 % 4) * 2.5f;
                    chest.addOrReplaceChild("crystal" + i, spike(CubeListBuilder.create(), -1.2f, -len, -1.2f, 2.4f, len, 2.4f), PartPose.offsetAndRotation(-4.2f * T + i * 1.4f * T, -6 - (i % 3) * 1.2f, 3.2f + (i % 2) * 0.8f, c == Caste.WINTERBEAST ? -0.95f - (i % 3) * 0.15f : 0.5f + (i % 3) * 0.12f, 0, -0.3f + i * 0.1f));
                }
            }
            case VOID_XENO -> {
                for (int s = -1; s <= 1; s += 2) {
                    PartDefinition a = chest.addOrReplaceChild(s < 0 ? "xarmR" : "xarmL", add(box(-0.6f, 0, -0.6f, 1.2f, 10, 1.2f), -0.9f, 9.2f, -0.9f, 1.8f, 1.6f, 1.8f), PartPose.offsetAndRotation(s * 2.8f, -6.5f, 4.5f, 0.6f, 0, s * 0.7f));
                    a.addOrReplaceChild("f", add(box(-0.5f, 0, -0.5f, 1f, 10, 1f), -0.8f, 9, -2.2f, 1.6f, 3.5f, 0.8f), PartPose.offset(0, 10, 0));
                }
            }
            case BLAST_XENO -> {
                chest.addOrReplaceChild("sacL", box(-2.7f, -2.7f, -2.7f, 5.4f, 5.4f, 5.4f), PartPose.offset(5.4f * T, -7.5f, 5.5f));
                chest.addOrReplaceChild("sacR", box(-2.7f, -2.7f, -2.7f, 5.4f, 5.4f, 5.4f), PartPose.offset(-5.4f * T, -7.5f, 5.5f));
            }
            case WITHER_XENO -> chest.addOrReplaceChild("cape", add(box(-5 * T, 0, 0, 10 * T, 16, 0.8f), -3 * T, 14, 0.2f, 6 * T, 3, 0.6f), PartPose.offsetAndRotation(0, -9, 5.6f, 0.15f, 0, 0));
            default -> {}
        }
    }

    /** Idle personality and attack-specific moves of the mutant lineage, layered on top of the shared pose. */
    private void mutantMotion(Caste c, Attack at, float t, float age, float aw) {
        float idle = 1 - aw;
        float pulse = (float) Math.pow(Math.max(0, Mth.sin(age * 0.063f)), 8);        // a short beat every ~100 ticks
        switch (c) {
            case HULK_XENO, HUSK_XENO -> { for (int s = 0; s < 2; s++) { arm[s].xRot -= 0.7f * pulse * idle; fore[s].xRot -= 0.5f * pulse * idle; } chest.xRot += 0.12f * pulse * idle; hips.zRot += 0.03f * Mth.sin(age * 0.04f) * idle; }   // fist pounding, heavy sway
            case BONE_XENO -> { head.zRot += 0.28f * pulse * idle; jaw.xRot += Math.abs(Mth.sin(age * 1.4f)) * 0.22f * pulse * idle; chest.yRot += 0.05f * Mth.sin(age * 0.05f) * idle; }      // neck crack, jaw clatter
            case BLAST_XENO -> { float th = 1 + 0.05f * Mth.sin(age * 0.3f) * idle; chest.xScale *= th; chest.zScale *= th; hips.yScale *= 1 + 0.03f * Mth.sin(age * 0.3f + 1) * idle; }              // throbbing
            case VOID_XENO -> { head.yRot += 0.07f * Mth.sin(age * 1.7f) * Mth.sin(age * 0.23f) * idle; chest.zRot += 0.05f * Mth.sin(age * 0.9f) * Math.max(0, Mth.sin(age * 0.11f)) * idle; }    // flicker
            case FROST_XENO, FROZEN_XENO -> { for (int s = 0; s < 2; s++) arm[s].zRot += 0.025f * Mth.sin(age * 2.2f + s) * idle; }                                                              // shiver
            case BLAZE_XENO -> { chest.xRot += 0.035f * Mth.sin(age * 0.2f) * idle; for (int s = 0; s < 2; s++) arm[s].zRot += (s == 0 ? 0.12f : -0.12f) * idle; }                              // heat haze sway, arms flared
            case WITHER_XENO -> { for (int s = 0; s < 2; s++) { arm[s].zRot += (s == 0 ? 0.18f : -0.18f) * idle; fore[s].xRot = Math.max(-2.6f, fore[s].xRot - 0.25f * idle); } hips.zRot += 0.03f * Mth.sin(age * 0.07f) * idle; }  // blades held ready
            case HOG_XENO -> { head.xRot += 0.22f * pulse * idle; neck.xRot += 0.1f * pulse * idle; }                                                                                              // pawing
            case JUNGLE_XENO -> { chest.zRot += 0.05f * Mth.sin(age * 0.06f) * idle; head.zRot += 0.04f * Mth.sin(age * 0.06f + 1) * idle; }
            default -> {}
        }
        if (at == Attack.NONE) return;
        float hit = at.hit;
        switch (at) {
            case BONE_BARRAGE -> {                                                       // draw the bow: lead arm out, other hand pulled to the cheek, recoil on release
                float draw = kf(t, 10, 0, 22, 1, hit + 1, 1, hit + 8, 0.2f, at.duration, 0);
                arm[0].xRot = Mth.lerp(draw * aw, arm[0].xRot, -1.45f); arm[0].zRot = Mth.lerp(draw * aw, arm[0].zRot, 0.1f); fore[0].xRot = Mth.lerp(draw * aw, fore[0].xRot, 0f);
                arm[1].xRot = Mth.lerp(draw * aw, arm[1].xRot, -1.0f); fore[1].xRot = Mth.lerp(draw * aw, fore[1].xRot, -2.2f); head.xRot -= 0.15f * draw * aw;
            }
            case FIRE_VOLLEY -> { float k = Mth.sin(t * 0.8f) * kf(t, hit - 4, 0, hit, 1, hit + 16, 1, hit + 22, 0); arm[0].xRot -= (0.9f + 0.5f * k) * aw; arm[1].xRot -= (0.9f - 0.5f * k) * aw; chest.xRot -= 0.12f * aw; }   // alternate thrusts
            case THORN_PATCH -> { float k = kf(t, 0, 0, hit - 3, 1, hit + 6, 0.8f, at.duration, 0); for (int s = 0; s < 2; s++) { arm[s].xRot += 1.5f * k * aw; fore[s].xRot += 0.3f * k * aw; } chest.xRot += 0.35f * k * aw; }       // hands plunge into the ground
            case GUST -> { float k = kf(t, 0, 0, hit - 2, 1, hit + 14, 1, at.duration, 0); for (int s = 0; s < 2; s++) { arm[s].zRot += (s == 0 ? -1 : 1) * 0.9f * k * aw * Mth.sin(t * 0.7f); arm[s].xRot -= 0.9f * k * aw; } }   // sweeping blower arms
            case SHELL_GUARD -> { float k = kf(t, 0, 0, 8, 1, hit + 34, 1, hit + 44, 0); chest.xRot += 0.5f * k * aw; head.xRot += 0.5f * k * aw; for (int s = 0; s < 2; s++) { arm[s].zRot += (s == 0 ? -0.6f : 0.6f) * k * aw; arm[s].xRot -= 0.7f * k * aw; } }   // hunker down
            case CLONE_SPLIT -> { float k = kf(t, 0, 0, hit, 1, hit + 30, 1, at.duration, 0); for (int s = 0; s < 2; s++) arm[s].zRot += (s == 0 ? 1 : -1) * 1.1f * k * aw; head.xRot -= 0.3f * k * aw; }
            case MINION_BURST -> { float k = kf(t, 0, 0, hit - 2, 1, hit + 4, 0); chest.xScale *= 1 + 0.25f * k * aw; chest.zScale *= 1 + 0.2f * k * aw; head.xRot -= 0.4f * k * aw; jaw.xRot += 0.6f * k * aw; }       // heave and spit
            case QUICKSAND -> { float k = kf(t, 0, 0, hit - 4, 1, hit + 4, 0.4f, at.duration, 0); for (int s = 0; s < 2; s++) arm[s].xRot += 1.1f * k * aw; chest.xRot += 0.3f * k * aw; }
            case ICE_SMASH -> { float up = kf(t, 0, 0, hit - 8, 1, hit, 0.1f, at.duration, 0); for (int s = 0; s < 2; s++) { arm[s].xRot -= 1.4f * up * aw; arm[s].zRot += (s == 0 ? 0.2f : -0.2f) * up * aw; } }
            default -> {}
        }
    }


    /** Swimming: whole-body undulation, tail beating, legs and arms tucked against the body. */
    private void swim(XenoEntity e, float age) {
        float w = Mth.sin(age * 0.3f), sp = Mth.clamp((float) e.getDeltaMovement().horizontalDistance() * 6f, 0.25f, 1f);
        hips.yRot += 0.22f * w * sp; body.yRot -= 0.18f * w * sp; chest.yRot -= 0.25f * w * sp; head.yRot -= 0.15f * w * sp;
        for (int i = 0; i < TAIL; i++) tail[i].yRot += 0.42f * Mth.sin(age * 0.3f - i * 0.7f) * (0.5f + sp);
        for (int s = 0; s < 2; s++) { thigh[s].xRot = -0.9f; shin[s].xRot = 1.7f; foot[s].xRot = -0.6f; arm[s].xRot = 0.55f + 0.15f * w; fore[s].xRot = -0.2f; }
    }

    /** Folded along the flanks at rest; spread and beating in the air, swept back in a stoop. */
    private void wings(XenoEntity e, float age) {
        float f = mv(Move.FLY); if (f < 0.01f) return;
        float t = e.attackTick, stoop = e.attack() == Attack.DIVE ? kf(t, 10, 0, 14, 1, 40, 1, 46, 0) : 0, beat = Mth.sin(age * (e.attack() == Attack.DIVE && stoop < 0.5f ? 0.75f : 0.42f)), fold = Mth.sin(age * 0.42f - 0.9f);
        for (int s = 0; s < 2; s++) {
            float sg = s == 0 ? 1 : -1;
            float up = 0.2f + 0.62f * beat * (1 - stoop), back = 0.18f + 0.25f * fold * (1 - stoop) + 0.95f * stoop;                       // chest frame: x out, y toward the tail, z up off the back
            var span = new org.joml.Vector3f(sg * Mth.cos(up) * Mth.cos(back), Mth.sin(back), Mth.sin(up) * Mth.cos(back)); var chord = new org.joml.Vector3f(0, 1, -0.25f * beat).sub(new org.joml.Vector3f(span).mul(span.y - 0.25f * beat * span.z)).normalize();
            var q = new org.joml.Quaternionf().rotationZYX(wings[s].zRot, wings[s].yRot, wings[s].xRot).slerp(new org.joml.Quaternionf().setFromNormalized(new org.joml.Matrix3f(new org.joml.Vector3f(span).cross(chord), span, chord)), f);
            var eu = q.getEulerAnglesZYX(new org.joml.Vector3f()); wings[s].xRot = eu.x; wings[s].yRot = eu.y; wings[s].zRot = eu.z;
            wings[s].xScale = wings[s].yScale = wings[s].zScale = 1 + 0.9f * f;
        }
        hips.y -= 1.2f * beat * f * (1 - stoop);
    }

    /** Individual and status looks: colour drift per entity, veteran claws, freezing / poison / wither tints, and the face's mood. */
    private void individual(XenoEntity e, float age) {
        float sd = e.seed(), vet = e.veteran();
        float drift = (sd - 0.5f) * 0.14f;                                           // +-7% brightness, a little warm or cool
        tintR = 0.92f + drift * 1.2f - 0.035f * vet; tintG = 0.92f + drift - 0.035f * vet; tintB = 0.92f + drift * 0.8f - 0.035f * vet;
        veil = e.caste == Caste.PATHOGEN_STALKER && e.isInvisible() ? 0.10f + 0.07f * Math.max(0, Mth.sin(age * 0.16f + sd * 6)) : 1;                                             // crystals in the hide: a glassy shimmer is all that shows
        if (e.getTicksFrozen() > 40) { float f = Mth.clamp(e.getTicksFrozen() / (float) e.getTicksRequiredToFreeze(), 0, 1); tintR *= 1 - 0.35f * f; tintG *= 1 - 0.1f * f; tintB *= 1 + 0.25f * f; }
        if (e.hasEffect(net.minecraft.world.effect.MobEffects.POISON)) { tintR *= 0.85f; tintB *= 0.8f; tintG *= 1.12f; }
        if (e.hasEffect(net.minecraft.world.effect.MobEffects.WITHER)) { tintR *= 0.6f; tintG *= 0.6f; tintB *= 0.62f; }
        float hid = 1 - 0.4f * mv(Move.AMBUSH); tintR *= hid; tintG *= hid; tintB *= hid;                                  // sinks into the resin's shadow
        if (e.getHealth() < e.getMaxHealth() * 0.25f) { tintG *= 0.9f; tintB *= 0.9f; }       // flagging
        for (int s = 0; s < 2; s++) hand[s].zScale *= 1 + 0.09f * vet;                    // veterans grow longer claws
        if (e.isAggressive() && e.attack() == com.xenomorph.entity.Attack.NONE) {         // hostile face: jaw agape, inner jaw flicking
            float fl = Mth.sin(age * 0.35f + sd * 6) * 0.5f + 0.5f;
            jaw.xRot += 0.14f + 0.1f * fl; inner.z -= 1.4f * fl; head.xRot -= 0.05f;
        }
    }

    // ------------------------------------------------------------------ organs only one or two castes carry
    /** Tube along a smooth path: rows {s, x, y, z, radius}. */
    private static Sculpt.Loft tube(int kind, int n, int K, float[]... row) {
        float[][] q = sweep(row, n); float[][][] g = new float[n][K][];
        var side = new org.joml.Vector3f(1, 0, 0);
        for (int i = 0; i < n; i++) {
            float[] a = q[Math.max(0, i - 1)], b = q[Math.min(n - 1, i + 1)]; var d = new org.joml.Vector3f(b[1] - a[1], b[2] - a[2], b[3] - a[3]).normalize();
            side.sub(new org.joml.Vector3f(d).mul(side.dot(d))); if (side.lengthSquared() < 1e-3f) side.set(Math.abs(d.y) > 0.9f ? 1 : 0, Math.abs(d.y) > 0.9f ? 0 : 1, 0).sub(new org.joml.Vector3f(d).mul(d.y)); side.normalize();
            var up = new org.joml.Vector3f(side).cross(d);                                   // ring runs side -> up with d as its axis, like oval() does along +z
            for (int k = 0; k < K; k++) { float t = k * Mth.TWO_PI / K, cs = Mth.cos(t) * q[i][4], sn = Mth.sin(t) * q[i][4]; g[i][k] = new float[]{q[i][1] + side.x * cs + up.x * sn, q[i][2] + side.y * cs + up.y * sn, q[i][3] + side.z * cs + up.z * sn}; }
        }
        return new Sculpt.Loft(kind, g, true, true);
    }
    private static Sculpt.Loft ball(int kind, float x, float y, float z, float r) {
        int n = 8; float[][][] g = new float[n][][]; for (int i = 0; i < n; i++) { float a = Mth.PI * (i + 0.15f) / (n - 0.7f), q = r * Mth.sin(a); g[i] = oval(10, x, y, z - r * Mth.cos(a), q, q, q, 1); } return new Sculpt.Loft(kind, g, true, true);
    }
    /** Sickle blade along a forearm: from y0 past the wrist to y1, bowed toward z. */
    private static Sculpt.Loft scythe(float y0, float y1, float w, float bow, float z0) {
        int n = 14; float[][][] g = new float[n][8][];
        for (int i = 0; i < n; i++) {
            float t = i / (n - 1f), h = w * (float) Math.pow(Mth.sin((0.12f + 0.88f * (float) Math.pow(t, 0.8)) * Mth.PI), 0.7) + 0.06f, th = 0.62f * (1 - 0.8f * t), z = z0 + bow * Mth.sin(t * 2.2f) - 0.25f * bow * t;
            for (int k = 0; k < 8; k++) { float a = -k * Mth.TWO_PI / 8, cs = Mth.cos(a), sn = Mth.sin(a); g[i][k] = new float[]{th * Math.signum(cs) * (float) Math.pow(Math.abs(cs), 1.6), Mth.lerp(t, y0, y1), z + h * sn}; }
        }
        return new Sculpt.Loft(Sculpt.BLADE, g, true, true);
    }
    /** Crescent tail fin, upright (shark) or flat (whale). */
    private static Sculpt.Loft fluke(float span, float chord, float z0, boolean flat) {
        int n = 15; float[][][] g = new float[n][8][];
        for (int i = 0; i < n; i++) {
            float q = (i / (n - 1f) * 2 - 1), u = Math.abs(q), h = chord * (1 - 0.92f * (float) Math.pow(u, 1.5)), z = z0 + 6.5f * (float) Math.pow(u, 1.4), th = 0.7f * (1 - 0.7f * u) + 0.05f;
            for (int k = 0; k < 8; k++) { float a = k * Mth.TWO_PI / 8, cs = Mth.cos(a) * th, sn = Mth.sin(a) * h; g[i][k] = flat ? new float[]{q * span, -cs, z + sn} : new float[]{cs, q * span, z + sn}; }
        }
        return new Sculpt.Loft(Sculpt.FIN, g, true, true);
    }
    /** Rings squashed to k across every direction but the given one. */
    private static Sculpt.Loft flat(Sculpt.Loft l, float ax, float ay, float az, float k) {
        for (float[][] r : l.ring) {
            float x = 0, y = 0, z = 0; for (float[] p : r) { x += p[0] / r.length; y += p[1] / r.length; z += p[2] / r.length; }
            for (float[] p : r) { float d = (p[0] - x) * ax + (p[1] - y) * ay + (p[2] - z) * az; p[0] = x + ax * d + (p[0] - x - ax * d) * k; p[1] = y + ay * d + (p[1] - y - ay * d) * k; p[2] = z + az * d + (p[2] - z - az * d) * k; }
        }
        return l;
    }
    /** Heads of their own making: no alien muzzle, dome or pharyngeal jaw. */
    private static boolean ownHead(Caste c) { return c == Caste.PATHOGEN_STALKER || c == Caste.PATHOGEN_POPPER || c == Caste.PATHOGEN_HUSK; }
    /** What is left of a human face: bald skull, white eyes, mouth hanging open. */
    private static void deadFace(String head, float k, java.util.function.BiConsumer<String, Sculpt.Loft> put) {
        put.accept(head, scaled(column(Sculpt.SKULL, new float[][]{{-10.4f, 0.4f, 0.3f, 0.5f}, {-9.9f, 1.8f, 1.5f, 2.2f}, {-8.4f, 2.85f, 2.6f, 3.5f}, {-6.6f, 3.05f, 3.05f, 3.8f}, {-5.2f, 2.8f, 2.75f, 3.6f}, {-4.0f, 2.6f, 3.0f, 3.0f}, {-2.9f, 2.0f, 2.9f, 2.4f}, {-2.2f, 1.2f, 2.0f, 1.6f}}, 25, 24, 1, 1, 1, 0, 0, 0), k));
        put.accept(head, scaled(tube(Sculpt.SKULL, 7, 8, new float[]{0, 0, -5.7f, -2.7f, 0.35f}, new float[]{1, 0, -4.5f, -3.5f, 0.6f}, new float[]{2, 0, -3.9f, -3.0f, 0.2f}), k));                      // nose
        for (int sg = -1; sg <= 1; sg += 2) put.accept(head, scaled(ball(Sculpt.CREST, sg * 1.25f, -5.5f, -2.15f, 0.62f), k));                                                                              // eyes
        put.accept(head, scaled(flat(ball(Sculpt.MEMBRANE, 0, -1.6f, -0.9f, 2.2f), 0, 1, 0, 0.85f), k));                                                                                                   // the gullet
        for (int i = 0; i < 6; i++) { float a = (i - 2.5f) * 0.42f, x = 1.75f * Mth.sin(a), z = -0.4f - 2.3f * Mth.cos(a); put.accept(head, scaled(tube(Sculpt.BLADE, 3, 5, new float[]{0, x, -2.6f, z, 0.26f}, new float[]{1, x, -1.7f, z, 0.16f}), k)); }
        put.accept(head + "/jaw", scaled(beam(Sculpt.SKULL, new float[][]{{1.6f, 1.7f, -2.2f, 0.4f}, {0.2f, 2.2f, -0.9f, 0.9f}, {-1.8f, 2.05f, 0, 1.2f}, {-3.4f, 1.5f, 0, 1.3f}, {-4.2f, 0.6f, 0.2f, 1.0f}}, 13, 12, 1, 0.8f), k));
        for (int i = 0; i < 6; i++) { float a = (i - 2.5f) * 0.42f, x = 1.45f * Mth.sin(a), z = -1.2f - 2.3f * Mth.cos(a); put.accept(head + "/jaw", scaled(tube(Sculpt.BLADE, 3, 5, new float[]{0, x, 0.2f, z, 0.24f}, new float[]{1, x, -0.75f, z, 0.14f}), k)); }
    }
    /** Shallow curved armour plate bulging toward +z. */
    private static Sculpt.Loft plate(float w, float h) { return column(Sculpt.CREST, new float[][]{{-h, w * 0.35f, 0.1f, 0.5f}, {-h * 0.7f, w * 0.9f, 0.2f, 1.2f}, {0, w, 0.2f, 1.7f}, {h * 0.6f, w * 0.8f, 0.2f, 1.3f}, {h, w * 0.2f, 0.1f, 0.4f}}, 9, 12, 1, 1, 1, 0, 0, 0.25f); }
    private static Sculpt.Loft scaled(Sculpt.Loft l, float k) { for (float[][] r : l.ring) for (float[] p : r) { p[0] *= k; p[1] *= k; p[2] *= k; } return l; }
    /** A facehugger clinging on: eight legs clasped round whatever is under it (-z), tail curled away. */
    private static void clinger(java.util.function.Consumer<Sculpt.Loft> put) {
        put.accept(ball(Sculpt.FLESH, 0, 0, 0.6f, 1.7f)); put.accept(ball(Sculpt.FLESH, 0, 2.0f, 0.5f, 1.35f));
        for (int sg = -1; sg <= 1; sg += 2) for (int i = 0; i < 4; i++) { float y = -1.1f + i * 1.1f; put.accept(tube(Sculpt.LIMB, 9, 6, new float[]{0, sg * 0.8f, y, 0.8f, 0.42f}, new float[]{1, sg * 3.0f, y - 0.5f + i * 0.2f, 1.2f, 0.36f}, new float[]{2, sg * 4.0f, y - 0.4f + i * 0.3f, -1.4f, 0.28f}, new float[]{3, sg * 3.3f, y - 0.2f + i * 0.3f, -3.6f, 0.08f})); }
        put.accept(tube(Sculpt.NECK, 13, 7, new float[]{0, 0, 3f, 0.5f, 0.7f}, new float[]{1, 0.8f, 6f, 1.2f, 0.52f}, new float[]{2, 3.2f, 7.2f, 0.6f, 0.4f}, new float[]{3, 5.0f, 5.4f, -1.0f, 0.12f}));
    }
    private static void organParts(Caste c, PartDefinition hips, PartDefinition chest, float T) {
        CubeListBuilder none = CubeListBuilder.create();
        switch (c) {
            case PANTHER -> chest.addOrReplaceChild("hug0", none, PartPose.offsetAndRotation(0, -3.5f, 5.6f, 0, 0, 0));
            case CARRIER -> { for (int i = 0; i < 4; i++) chest.addOrReplaceChild("hug" + i, none, PartPose.offsetAndRotation((i < 2 ? i * 6f - 3f : i == 2 ? -4.4f : 4.4f) * T, i < 2 ? -6.5f : 0.4f, i < 2 ? 5.8f : 3.4f, 0, i < 2 ? (i * 2 - 1) * 0.35f : (i * 2 - 5) * 1.0f, i * 0.5f - 0.7f)); }
            case K_CARRIER -> { for (int i = 0; i < 6; i++) chest.addOrReplaceChild("hug" + i, none, PartPose.offsetAndRotation((i % 2 * 2 - 1) * (3.2f + (i / 2) * 1.7f) * T, -10.5f + (i / 2) * 4.6f, 7.6f - (i / 2) * 1.1f, 0, (i % 2 * 2 - 1) * 0.55f, (i % 2 * 2 - 1) * (0.9f + (i / 2) * 0.35f))); }
            case ARMORED, JOCKEY_XENO -> {
                float[][] at = {{0, -5.5f, 5.2f, 0, 0}, {6.2f, -7.4f, 0.8f, 0, 1.3f}, {-6.2f, -7.4f, 0.8f, 0, -1.3f}, {3.0f, 1.0f, 4.0f, 0, 0.55f}, {-3.0f, 1.0f, 4.0f, 0, -0.55f}};
                for (int i = 0; i < 5; i++) chest.addOrReplaceChild("plate" + i, none, PartPose.offsetAndRotation(at[i][0] * T, at[i][1], at[i][2], at[i][3], at[i][4], 0));
            }
            case ARACHNID -> { for (int i = 0; i < 4; i++) chest.addOrReplaceChild("leg" + i, none, PartPose.offsetAndRotation((i % 2 == 0 ? 2.2f : -2.2f) * T, -7f + (i / 2) * 5f, 2.8f, 0, 0, 0)); }
            case PATHOGEN_POPPER -> { for (int i = 0; i < 4; i++) hips.addOrReplaceChild("leg" + i, none, PartPose.offsetAndRotation(i % 2 == 0 ? 3.6f : -3.6f, 0.4f, -2.6f + (i / 2) * 5.2f, 0, 0, 0)); }
            case CRAWLER -> { for (int i = 0; i < 6; i++) hips.addOrReplaceChild("leg" + i, none, PartPose.offsetAndRotation((i % 2 == 0 ? 2.6f : -2.6f) * T, -0.5f, -2.5f + (i / 2) * 2.6f, 0, 0, 0)); }
            case MULTIBURSTER -> { for (int i = 0; i < 2; i++) chest.addOrReplaceChild("twin" + i, none, PartPose.offsetAndRotation((i == 0 ? 4.2f : -4.2f) * T, -8.5f, 0, -0.9f, 0, (i == 0 ? 1 : -1) * 0.75f)); }
            case XENOBORG -> chest.addOrReplaceChild("cannon", ring(ring(slab(slab(none, -1.8f, -1.6f, -3f, 3.6f, 3.4f, 7f), -1.2f, -2.6f, -1f, 2.4f, 1.2f, 3.4f), -0.95f, -0.8f, -11f, 1.9f, 1.9f, 8.5f), -1.25f, -1.1f, -12f, 2.5f, 2.5f, 2f), PartPose.offset(-6.4f * T, -10.4f, 1f));
            case TERMINATOR_XENO -> chest.addOrReplaceChild("frame", slab(slab(slab(slab(CubeListBuilder.create(), -3.6f * T, -7.6f, -5.0f * T, 3.2f * T, 4.2f, 1.6f), 0.4f * T, -7.6f, -5.0f * T, 3.2f * T, 4.2f, 1.6f), -2.4f * T, -2.8f, -4.6f * T, 4.8f * T, 1.2f, 1.4f), -2.0f * T, -1.0f, -4.2f * T, 4.0f * T, 1.2f, 1.4f), PartPose.ZERO);
            default -> { }
        }
    }
    private static void organs(Caste c, Sp sp, java.util.function.BiConsumer<String, Sculpt.Loft> put) {
        String chest = "hips/body/chest/", head = chest + "neck/head"; float T = sp.torso * 0.93f, L = sp.limb * 0.86f;
        if (sp.snout) {
            float w = c == Caste.CROCODILE_XENO ? 1.15f : c == Caste.SHARK_XENO ? 1.3f : 0.95f, len = c == Caste.SAURIAN_XENO ? 0.8f : c == Caste.SHARK_XENO ? 0.75f : 1.05f;
            put.accept(head, beam(Sculpt.FACE, new float[][]{{-4.6f, 2.0f, -2.2f, 1.0f}, {-6.6f, 1.9f, -1.7f, 1.0f}, {-6.6f - 4f * len, 1.55f, -1.1f, 0.95f}, {-6.6f - 7.5f * len, 1.35f, -1.0f, 0.9f}, {-6.6f - 9f * len, 0.7f, -0.7f, 0.6f}}, 12, 12, w, 0.8f));
            put.accept(head + "/jaw", beam(Sculpt.JAW, new float[][]{{-4.6f, 1.8f, 0.2f, 1.7f}, {-7.6f, 1.6f, 0.2f, 1.7f}, {-7.6f - 4f * len, 1.35f, 0.15f, 1.35f}, {-7.6f - 7f * len, 1.1f, 0.15f, 1.1f}, {-7.6f - 8.2f * len, 0.5f, 0.3f, 0.8f}}, 12, 10, w, 0.8f));
        }
        if (sp.tailEnd == 5) { StringBuilder t = new StringBuilder("hips/tail0"); for (int i = 1; i < Math.min(TAIL, sp.tailSegs); i++) t.append("/tail").append(i); put.accept(t.toString(), fluke(c == Caste.SWIMMER_XENO ? 6 : 8.5f, 2.6f, 5, c != Caste.SHARK_XENO)); }
        if (c.aquatic()) {                                                                     // paddles instead of hands, a fin on the back
            for (String n : new String[]{"L", "R"}) { Sculpt.Loft f = scythe(1, 16, 2.9f, 1.2f, 0.4f); put.accept(chest + "arm" + n + "/fore", new Sculpt.Loft(Sculpt.FIN, f.ring, true, true)); }
            if (c != Caste.BELUGA_XENO) { put.accept("hips/body/chest", fin(c == Caste.SHARK_XENO ? 11 : 8, c == Caste.SHARK_XENO ? 4.2f : 3.2f, false)); }
            else put.accept(head + "/dome", ball(Sculpt.FLESH, 0, -4.6f, -4.2f, 3.6f));              // the melon
        }
        switch (c) {
            case SNAKE_XENO -> put.accept("hips/body/chest", column(Sculpt.NECK, new float[][]{{-12.5f, 1.4f, 0.8f, 1.0f}, {-10f, 4.4f, 0.8f, 1.1f}, {-6f, 6.6f, 0.8f, 1.2f}, {-1.5f, 5.0f, 0.8f, 1.2f}, {2.5f, 2.0f, 0.8f, 1.0f}}, 17, 16, 1, 1, 1.5f, 0.05f, 0.25f, 0));       // cobra hood
            case MANTIS_XENO -> {
                for (String n : new String[]{"L", "R"}) put.accept(chest + "arm" + n + "/fore", scythe(-1.5f, 19, 1.5f, -3.4f, -0.6f));
                for (int sg = -1; sg <= 1; sg += 2) put.accept(head, tube(Sculpt.NECK, 13, 6, new float[]{0, sg * 1.2f, -3.2f, -5.4f, 0.32f}, new float[]{1, sg * 3.4f, -8.5f, -9f, 0.24f}, new float[]{2, sg * 6.5f, -11.5f, -6f, 0.17f}, new float[]{3, sg * 9f, -11f, 0f, 0.05f}));   // antennae
            }
            case PATHOGEN_DRONE -> {
                for (int sg = -1; sg <= 1; sg += 2) {                                                // long curling forked horns from the shoulders, a smaller pair below
                    float s = sg * T;
                    put.accept("hips/body/chest", tube(Sculpt.CREST, 21, 9, new float[]{0, s * 2.9f, -7.6f, 1.6f, 1.6f}, new float[]{1, s * 4.6f, -9.6f, 6.5f, 1.25f}, new float[]{2, s * 6.2f, -9.4f, 12f, 0.95f}, new float[]{3, s * 6.6f, -6.4f, 17f, 0.62f}, new float[]{4, s * 5.2f, -1.6f, 20f, 0.06f}));
                    put.accept("hips/body/chest", tube(Sculpt.CREST, 13, 8, new float[]{0, s * 5.0f, -9.6f, 8f, 0.9f}, new float[]{1, s * 7.4f, -12.4f, 11.5f, 0.65f}, new float[]{2, s * 9.0f, -16.8f, 12.5f, 0.05f}));
                    put.accept("hips/body/chest", tube(Sculpt.CREST, 13, 8, new float[]{0, s * 2.6f, -2.4f, 2.2f, 1.1f}, new float[]{1, s * 3.8f, -2.4f, 7f, 0.75f}, new float[]{2, s * 4.0f, 1.2f, 11.5f, 0.05f}));
                    for (int i = 0; i < 2; i++) put.accept(head + "/jaw", tube(Sculpt.NECK, 11, 7, new float[]{0, sg * (1.8f - i * 1.0f), 0.6f, -4.2f - i * 1.4f, 0.62f}, new float[]{1, sg * (2.3f - i * 1.1f), 3.6f, -5.4f - i * 1.4f, 0.45f}, new float[]{2, sg * (1.7f - i * 1.0f), 7.2f - i * 1.4f, -4.6f - i * 1.2f, 0.06f}));       // the ragged fringe under the jaw
                }
            }
            case PATHOGEN_STALKER -> {
                put.accept(head, flat(ball(Sculpt.MEMBRANE, 0, -0.4f, -1.4f, 3.0f), 1, 0, 0, 0.9f));
                for (int i = 0; i < 5; i++) {                                                        // a starfish of a mouth: three lobes above, two on the jaw
                    float a = -Mth.HALF_PI + (i < 3 ? (i - 1) * 1.15f : (i * 2 - 7) * 2.45f), cs = Mth.cos(a), sn = Mth.sin(a), oy = i < 3 ? -0.4f : -1.4f, oz = i < 3 ? 0 : -1; String at = i < 3 ? head : head + "/jaw";
                    put.accept(at, flat(tube(Sculpt.FACE, 15, 14, new float[]{0, cs * 1.6f, oy + sn * 1.6f, oz + 1.6f, 1.6f}, new float[]{1, cs * 3.6f, oy + sn * 3.6f, oz - 1.4f, 3.0f}, new float[]{2, cs * 5.6f, oy + sn * 5.6f, oz - 4.2f, 2.9f}, new float[]{3, cs * 8.0f, oy + sn * 8.0f, oz - 6.4f, 1.7f}, new float[]{4, cs * 11.0f, oy + sn * 11.0f, oz - 6.6f, 0.08f}), -sn, cs, 0, 0.32f));
                    for (int k = 0; k < 6; k++) { float t = 0.9f + (k / 2) * 0.85f, w = (k % 2 * 2 - 1) * (2.1f - 0.5f * (k / 2)), r = 2.6f + t * 1.75f, z = oz + 0.6f - t * 2.5f; put.accept(at, tube(Sculpt.BLADE, 4, 5, new float[]{0, cs * r - sn * w, oy + sn * r + cs * w, z, 0.32f}, new float[]{1, cs * (r - 2.0f) - sn * w * 0.75f, oy + sn * (r - 2.0f) + cs * w * 0.75f, z - 1.0f, 0.04f})); }
                }
                for (int i = 0; i < 3; i++) { float x = (i - 1) * 1.5f, y = i == 1 ? 0.7f : -0.7f; put.accept(head + "/inner", tube(Sculpt.NECK, 21, 8, new float[]{0, x * 0.5f, y, 1.5f, 1.0f}, new float[]{1, x, y - 0.4f, -4f, 0.95f}, new float[]{2, x * 1.7f, y - 1.6f, -9f, 0.8f}, new float[]{3, x * 2.6f, y - 0.2f, -14f, 0.6f}, new float[]{4, x * 3.4f, y - 2.6f, -18.5f, 0.06f})); }        // three tongues
                for (String n : new String[]{"L", "R"}) {
                    put.accept(chest + "arm2" + n, column(Sculpt.LIMB, new float[][]{{-1.8f, 0.8f, 0.8f, 0.8f}, {-0.4f, 1.9f, 1.9f, 1.9f}, {2.4f, 1.75f, 1.7f, 1.9f}, {6f, 1.05f, 1.05f, 1.1f}, {9.4f, 1.0f, 1.0f, 1.0f}, {11.2f, 1.25f, 1.2f, 1.35f}, {12.4f, 0.5f, 0.5f, 0.5f}}, 15, 10, 1, 1, 1, 0, 0, 0));
                    put.accept(chest + "arm2" + n + "/fore", column(Sculpt.LIMB, new float[][]{{-1f, 0.6f, 0.6f, 0.6f}, {0.2f, 1.2f, 1.2f, 1.3f}, {3f, 1.0f, 1.0f, 1.2f}, {6.5f, 0.8f, 0.9f, 0.9f}, {8.5f, 0.4f, 0.4f, 0.4f}}, 11, 10, 1, 1, 1, 0, 0, 0));
                    put.accept(chest + "arm2" + n + "/fore", scythe(3.5f, 20, 1.9f, 6.0f, -1.6f));
                }
            }
            case PATHOGEN_POPPER -> {
                put.accept("hips", column(Sculpt.FLESH, new float[][]{{-10.2f, 0.6f, 0.6f, 0.8f}, {-9.4f, 3.8f, 3.6f, 4.6f}, {-6.8f, 6.6f, 6.0f, 7.8f}, {-3.4f, 7.5f, 6.6f, 9.0f}, {-0.2f, 6.9f, 6.0f, 8.2f}, {2.4f, 5.0f, 4.6f, 5.6f}, {4.2f, 2.6f, 2.4f, 2.8f}, {4.8f, 0.6f, 0.6f, 0.6f}}, 27, 26, 1, 1, 1, 0, 0, 0));       // the swollen body
                for (int i = 0; i < 9; i++) { float a = (i - 4) * 0.34f, x = 6.4f * Mth.sin(a), z = -5.6f * Mth.cos(a) - 0.4f; put.accept("hips", tube(Sculpt.CREST, 6, 6, new float[]{0, x * 0.93f, -1.2f, z * 0.93f, 0.6f}, new float[]{1, x * 1.12f, 0.6f, z * 1.12f, 0.36f}, new float[]{2, x * 1.12f, 2.4f + (i & 1) * 0.9f, z * 1.06f, 0.05f})); }                      // torn rim above the face
                deadFace(head, 0.72f, put);
                for (int i = 0; i < 4; i++) { float sg = i % 2 == 0 ? 1 : -1, z = i / 2 == 0 ? -8f : 8f; put.accept("hips/leg" + i, tube(Sculpt.LIMB, 25, 9, new float[]{0, 0, 0, 0, 2.3f}, new float[]{1, sg * 4.0f, -2.6f, z * 0.32f, 1.5f}, new float[]{2, sg * 7.6f, -4.8f, z * 0.62f, 1.05f}, new float[]{3, sg * 10.2f, -4.8f, z * 0.86f, 1.75f}, new float[]{4, sg * 10.8f, -1.2f, z * 0.96f, 1.0f}, new float[]{5, sg * 11.6f, 4.2f, z * 1.04f, 0.72f}, new float[]{6, sg * 12.6f, 8.2f, z * 1.12f, 1.15f}, new float[]{7, sg * 11.4f, 10.0f, z * 1.34f, 0.7f}, new float[]{8, sg * 8.8f, 9.0f, z * 1.46f, 0.06f})); }
            }
            case PATHOGEN_HUSK -> {
                deadFace(head, 1, put);
                put.accept("hips/body/chest", column(Sculpt.CREST, new float[][]{{-8.6f, 3.4f, 3.6f, 3.6f}, {-7.6f, 4.4f, 4.7f, 4.4f}, {-3f, 4.5f, 4.9f, 4.3f}, {0.4f, 4.0f, 4.3f, 3.9f}, {1.6f, 3.6f, 3.7f, 3.5f}}, 13, 18, T, Mth.sqrt(T), 1, 0, 0, 0));                                           // armoured vest
                put.accept("hips", column(Sculpt.CREST, new float[][]{{-4.8f, 3.4f, 3.8f, 4.4f}, {-3.9f, 3.9f, 4.3f, 5.0f}, {-2.8f, 3.7f, 4.1f, 4.8f}}, 5, 16, T, Mth.sqrt(T), 1, 0, 0, 0));                                                                                                              // belt
                for (String n : new String[]{"L", "R"}) { put.accept(chest + "arm" + n, flat(ball(Sculpt.CREST, 0, -0.4f, 0, 2.5f), 0, 1, 0, 0.95f)); put.accept("hips/thigh" + n + "/shin", ball(Sculpt.CREST, 0, 0.6f, -0.9f, 1.75f)); put.accept("hips/thigh" + n + "/shin/foot", beam(Sculpt.CREST, new float[][]{{2.0f, 1.0f, -1.6f, 1.75f}, {0.8f, 1.6f, -2.4f, 1.8f}, {-1.6f, 1.75f, -1.6f, 1.8f}, {-4.6f, 1.95f, -0.6f, 1.8f}, {-6.6f, 1.2f, 0.2f, 1.7f}}, 11, 12, 0.9f, 0.8f)); } // pauldrons, knee pads, boots
            }
            case RAVAGER -> { for (String n : new String[]{"L", "R"}) put.accept(chest + "arm" + n + "/fore", scythe(-6, 23, 1.9f, 4.4f, 0.6f)); }
            case RED_WARRIOR -> {
                for (String n : new String[]{"L", "R"}) put.accept(chest + "arm" + n + "/fore", scythe(-3, 14, 1.2f, 3.0f, 0.4f));
                for (int i = 0; i < 6; i++) { int sg = i % 2 * 2 - 1, k = i / 2; put.accept(head, tube(Sculpt.CREST, 10, 7, new float[]{0, sg * (1.6f + k * 0.9f), -3.6f + k * 1.5f, 1.5f + k * 0.8f, 1.05f}, new float[]{1, sg * (2.6f + k * 1.5f), -5.6f + k * 1.5f, 6.5f + k * 0.8f, 0.8f}, new float[]{2, sg * (3.4f + k * 2.1f), -8.6f + k * 1.9f, 12.5f - k * 0.6f, 0.06f})); }          // the crown
            }
            case K_RAVAGER -> { for (String n : new String[]{"L", "R"}) { put.accept(chest + "arm" + n + "/fore", scythe(-4, 25, 2.6f, -6.0f, -0.4f)); put.accept(chest + "arm" + n + "/fore", scythe(-7, 11, 1.5f, 3.4f, 0.6f)); } }
            case K_CARRIER -> {
                for (int i = 0; i < 6; i++) { String at = chest + "hug" + i; clinger(l -> put.accept(at, scaled(l, 0.95f))); }
                for (int i = 0; i < 6; i++) { int sg = i % 2 * 2 - 1, k = i / 2; put.accept("hips/body/chest", tube(Sculpt.CREST, 12, 7, new float[]{0, sg * 1.6f * T, -7.5f + k * 3.6f, 2.6f, 1.0f}, new float[]{1, sg * (3.2f + k * 1.7f) * T, -10.5f + k * 4.4f, 6.2f, 0.8f}, new float[]{2, sg * (5.2f + k * 2.2f) * T, -15f + k * 5.2f, 9.6f, 0.5f}, new float[]{3, sg * (6.6f + k * 2.6f) * T, -20f + k * 6.2f, 11.5f, 0.06f})); }          // the launching spines
            }
            case REAPER -> { for (String n : new String[]{"L", "R"}) put.accept(chest + "arm" + n + "/fore", scythe(4, 22, 1.0f, -6.5f, -0.2f)); }
            case TARKATAN_XENO -> { for (String n : new String[]{"L", "R"}) { put.accept(chest + "arm" + n + "/fore", scythe(3, 27, 0.85f, 0.4f, -0.8f)); put.accept(chest + "arm2" + n + "/fore", scythe(1, 15, 0.6f, 0.3f, 0)); } }
            case NECROMORPH_XENO -> { for (String n : new String[]{"L", "R"}) { put.accept(chest + "arm" + n + "/fore", scythe(2, 26, 1.25f, -4.2f, -0.2f)); put.accept(chest + "arm2" + n + "/fore", scythe(2, 14, 0.7f, -2.0f, 0)); } }
            case SCORPION_XENO -> {
                for (String n : new String[]{"L", "R"}) for (int sg = -1; sg <= 1; sg += 2) put.accept(chest + "arm" + n + "/fore/hand", tube(Sculpt.CREST, 12, 8, new float[]{0, 0, 0.6f, 0.4f, 1.9f}, new float[]{1, sg * 2.5f, 0.6f, -2.6f, 1.9f}, new float[]{2, sg * 2.7f, 0.6f, -7f, 1.25f}, new float[]{3, sg * 0.5f, 0.6f, -10.5f, 0.1f}));   // pincers
                put.accept("hips/tail0/tail1/tail2/tail3/tail4/tail5/tail6", ball(Sculpt.FLESH, 0, 0, 4.6f, 2.9f));                                                                                                                  // venom bulb under the stinger
            }
            case PANTHER -> clinger(l -> put.accept(chest + "hug0", scaled(l, 1.3f)));
            case CARRIER -> { for (int i = 0; i < 4; i++) { String at = chest + "hug" + i; clinger(l -> put.accept(at, scaled(l, 1.05f))); } }
            case ARMORED, JOCKEY_XENO -> { for (int i = 0; i < 5; i++) put.accept(chest + "plate" + i, plate(i == 0 ? 5.2f * T : 4.2f, i == 0 ? 6f : 5f)); if (c == Caste.JOCKEY_XENO) put.accept(head, tube(Sculpt.NECK, 19, 10, new float[]{0, 0, 0f, -5.6f, 1.6f}, new float[]{1, 0, 2.5f, -8.6f, 1.25f}, new float[]{2, 0, 7f, -7.4f, 1.0f}, new float[]{3, 0, 10.5f, -3.2f, 0.8f})); }   // elephantine trunk, as on the fossil pilot
            case RHINO_XENO -> { put.accept(head + "/horns", tube(Sculpt.CREST, 12, 10, new float[]{0, 0, -0.5f, -5.5f, 2.3f}, new float[]{1, 0, -2.5f, -9.2f, 1.8f}, new float[]{2, 0, -6.5f, -11f, 1.0f}, new float[]{3, 0, -10.8f, -10.2f, 0.08f})); put.accept(head + "/horns", tube(Sculpt.CREST, 9, 8, new float[]{0, 0, -3.5f, -4.5f, 1.6f}, new float[]{1, 0, -8f, -6.4f, 1.1f}, new float[]{2, 0, -11.5f, -6f, 0.08f})); }
            case TUSKED -> { for (int sg = -1; sg <= 1; sg += 2) put.accept(head, tube(Sculpt.CREST, 12, 8, new float[]{0, sg * 2.2f, 1.2f, -3.4f, 1.0f}, new float[]{1, sg * 4.2f, 2.8f, -7.5f, 0.95f}, new float[]{2, sg * 4.4f, 0.5f, -12f, 0.65f}, new float[]{3, sg * 3.2f, -4.5f, -13.5f, 0.06f})); }
            case BIOMORPH -> put.accept(head + "/jaw", tube(Sculpt.NECK, 17, 8, new float[]{0, 0, 0.2f, -3f, 0.95f}, new float[]{1, 0, 0.6f, -9f, 0.75f}, new float[]{2, 0, 3.2f, -14f, 0.55f}, new float[]{3, 0, 8f, -16.5f, 0.06f}));                      // proboscis
            case ARACHNID, CRAWLER -> {
                boolean back = c == Caste.ARACHNID; int n = back ? 4 : 6; float floor = back ? 9 : 10.6f;
                for (int i = 0; i < n; i++) { float sg = i % 2 == 0 ? 1 : -1, z = back ? (i / 2 == 0 ? -7f : 6f) : (i / 2 - 1) * 8.5f; put.accept((back ? chest : "hips/") + "leg" + i, tube(Sculpt.LIMB, 17, 8, new float[]{0, 0, 0, 0, 1.25f}, new float[]{1, sg * 6.5f, back ? -6f : -7.5f, z * 0.45f, 0.95f}, new float[]{2, sg * 11f, back ? -3f : -2f, z * 0.8f, 0.8f}, new float[]{3, sg * 13.5f, floor, z, 0.08f})); }
            }
            case MULTIBURSTER -> { for (int i = 0; i < 2; i++) {                                 // two more heads, not quite finished
                String at = chest + "twin" + i;
                put.accept(at, column(Sculpt.NECK, new float[][]{{3f, 1.6f, 1.6f, 1.6f}, {0, 1.7f, 1.7f, 1.7f}, {-4f, 1.3f, 1.3f, 1.3f}, {-6.5f, 1.2f, 1.2f, 1.2f}}, 15, 10, 1, 1, 1.1f, 0.07f, 0, 0));
                for (Sculpt.Loft l : new Sculpt.Loft[]{cranium(sp.domeW, sp.domeH, sp.domeL * 0.7f, 0, Sculpt.CRANIUM), beam(Sculpt.FACE, new float[][]{{1.6f, 1.3f, -2.0f, 0.4f}, {-2f, 2.4f, -3.0f, 1.1f}, {-5.7f, 1.85f, -2.1f, 1.05f}, {-6.6f, 1.15f, -1.3f, 0.85f}}, 9, 12, 1, 0.8f), beam(Sculpt.JAW, new float[][]{{2.6f, 1.0f, 1.4f, 2.4f}, {-1.5f, 2.1f, 1.6f, 3.2f}, {-5.8f, 1.5f, 2.2f, 3.8f}, {-7.2f, 0.4f, 2.8f, 3.6f}}, 9, 10, 1, 0.8f)}) { scaled(l, 0.72f); for (float[][] q : l.ring) for (float[] v : q) v[1] -= 7.2f; put.accept(at, l); }
            } }
            case BODYBURSTER, EXPLODER -> { float[][] q = {{2.4f, -5f, 3.8f, 2.5f}, {-2.2f, -2f, 4.0f, 2.8f}, {1.2f, 1.6f, 3.6f, 2.1f}, {-3.4f, -7.4f, 2.6f, 1.7f}}; for (float[] v : q) put.accept("hips/body/chest", ball(Sculpt.FLESH, v[0] * T, v[1], v[2], v[3])); }       // brood sacs / volatile blisters
            case GORILLA_XENO -> { for (String n : new String[]{"L", "R"}) put.accept(chest + "arm" + n + "/fore", column(Sculpt.LIMB, new float[][]{{0.2f, 1.2f, 1.2f, 1.2f}, {2f, 2.3f, 2.3f, 2.2f}, {5f, 2.5f, 2.4f, 2.4f}, {8.4f, 2.0f, 1.9f, 1.9f}, {10.4f, 1.0f, 1.0f, 1.0f}}, 13, 12, L, L, 1, 0, 0, 0)); }
            default -> { }
        }
    }

    /** The Godzilla-morph's dorsal plates: tall tiered fins down the back, smaller ones over the hips. */
    private static void godzillaFins(Caste c, PartDefinition hips, PartDefinition chest) {
        if (c != Caste.GODZILLAMORPH) return;
        for (int i = 0; i < 4; i++) chest.addOrReplaceChild("fin" + i, CubeListBuilder.create(), PartPose.offsetAndRotation(0, -8.6f + i * 2.9f, 3.0f, 0.18f - i * 0.12f, 0, 0));
        for (int i = 4; i < 10; i++) { int sg = (i & 1) == 0 ? 1 : -1; chest.addOrReplaceChild("fin" + i, CubeListBuilder.create(), PartPose.offsetAndRotation(sg * 3.0f, -8.0f + (i / 2 - 2) * 3.1f, 2.4f, 0.1f, sg * 0.42f, 0)); }
        for (int i = 0; i < 4; i++) hips.addOrReplaceChild("hfin" + i, CubeListBuilder.create(), PartPose.offsetAndRotation(0, -2.6f, -2.4f + i * 2.6f, -0.35f, 0, 0));
    }

    private java.util.Map<String, ModelPart[]> organ; private ModelPart frame, cannon;
    /** Habits of each caste between blows, and how its signature trait shows on the body (plates left, riders gone, bare metal...). */
    private void signature(XenoEntity e, float age) {
        Caste c = e.caste; int sig = e.sig(); boolean dry = !e.isInWater(), busy = e.attack() != Attack.NONE;
        float sd = e.seed() * 6.28f, walk = Mth.clamp(e.walkAnimation.speed() * 1.6f, 0, 1), idle = busy ? 0 : 1, calm = idle * (1 - walk), b = e.bipedAmt, slow = Mth.sin(age * 0.05f + sd), beat = (float) Math.pow(Math.max(0, Mth.sin(age * 0.063f + sd)), 8), quick = Mth.sin(age * 0.9f + sd);
        float dart = Mth.sin((float) Math.floor(age / 14 + sd) * 12.9898f) * calm;                                            // sudden, bird-like changes of direction
        for (var o : organ.entrySet()) { ModelPart[] p = o.getValue(); for (int i = 0; i < p.length; i++) switch (o.getKey()) {
            case "hug" -> { p[i].visible = c == Caste.PANTHER ? sig == 0 : c != Caste.K_CARRIER || i < sig; float k = 1 + 0.05f * Mth.sin(age * 0.17f + i * 2); p[i].xScale = p[i].yScale = k; p[i].zRot += 0.06f * Mth.sin(age * 0.23f + i * 1.7f); }
            case "plate" -> { p[i].visible = c == Caste.ARMORED ? i < sig : sig == 0; p[i].zScale = 1 + 0.06f * slow; }
            case "twin" -> { p[i].yRot += 0.25f * Mth.sin(age * 0.06f + i * 2.4f); p[i].xRot += 0.14f * Mth.sin(age * 0.09f + i * 3.1f) - (busy ? 0.35f : 0); }
            default -> {
                float sg = i % 2 == 0 ? 1 : -1, g = e.gait * 1.1f + (i % 2 ^ i / 2 & 1) * Mth.PI;                                  // alternating tripods
                if (c == Caste.CRAWLER || c == Caste.PATHOGEN_POPPER) { p[i].yRot = sg * -0.32f * Mth.sin(g) * walk; p[i].zRot = sg * -0.22f * Math.max(0, Mth.cos(g)) * walk; p[i].y += 10.6f - (24 - hips.y - 0.5f); }
                else { p[i].zRot = sg * (0.08f * Mth.sin(age * 0.11f + i * 1.9f) - (busy ? 0.45f : 0.1f * walk * Mth.sin(g))); p[i].yRot = sg * 0.12f * Mth.sin(age * 0.07f + i); }
            } } }
        if (frame != null) { frame.visible = sig == 1; if (sig == 1) { tintR = 1.05f; tintG = 1.12f; tintB = 1.2f; chest.xScale *= 0.86f; for (int s = 0; s < 2; s++) { arm[s].xScale *= 0.78f; thigh[s].xScale *= 0.78f; } } }
        if (cannon != null) { cannon.yRot = head.yRot * 0.7f; cannon.xRot = -chest.xRot - body.xRot * 0.9f + head.xRot * 0.3f; }
        if (c == Caste.JOCKEY_XENO && sig == 0) { tintR *= 1.35f; tintG *= 1.28f; tintB *= 1.1f; }
        switch (c) {
            case SNAKE_XENO, LARVA, GIANT_BURSTER -> {                                                    // no legs: belly on the ground, front third reared up like a cobra
                if (dry) { hips.y = 21.2f; body.xRot -= 0.55f; chest.xRot -= 0.35f + 0.05f * slow; neck.xRot += 0.45f; head.xRot += 0.4f; }
                float w = e.gait * 0.9f + age * 0.03f; hips.yRot += 0.12f * Mth.sin(w) * (0.3f + walk); chest.yRot -= 0.16f * Mth.sin(w + 0.6f) * (0.4f + walk); for (int i = 0; i < TAIL; i++) { tail[i].yRot += 0.34f * Mth.sin(w - i * 0.8f) * (0.45f + 0.55f * walk); if (i > 0) tail[i].xRot = 0; else tail[i].xRot -= 0.05f; }
            }
            case SCORPION_XENO -> { float k = busy && e.attack() == Attack.TAIL_STAB ? 0.3f : 1; for (int i = 0; i < TAIL; i++) tail[i].xRot += k * (i < 2 ? 0.5f : 0.38f); for (int s = 0; s < 2; s++) hand[s].getChild("f1").xRot += 0.1f * beat; }                     // tail cocked over the back
            case MANTIS_XENO -> { for (int s = 0; s < 2; s++) { arm[s].xRot -= 0.35f * idle * b; fore[s].xRot = Mth.lerp(0.85f * idle * b, fore[s].xRot, -2.35f); } chest.zRot += 0.05f * Mth.sin(age * 0.13f) * calm; head.zRot += 0.3f * dart; }                                      // praying, swaying like a leaf
            case GORILLA_XENO -> { if (sig == 1 && !busy) { chest.xRot -= 0.3f; head.xRot -= 0.25f; jaw.xRot += 0.6f; for (int s = 0; s < 2; s++) { float k = Math.max(0, Mth.sin(age * 0.9f + s * Mth.PI)); float sg = s == 0 ? 1 : -1; arm[s].xRot = Mth.lerp(b, arm[s].xRot, -0.35f - 0.3f * k); arm[s].yRot = Mth.lerp(b, arm[s].yRot, 0); arm[s].zRot = Mth.lerp(b, arm[s].zRot, -sg * 0.4f); fore[s].xRot = Mth.lerp(b, fore[s].xRot, -2.25f + 0.45f * k); fore[s].yRot = sg * (0.95f - 0.35f * k) * b; hand[s].xRot = Mth.lerp(b, hand[s].xRot, 0.9f); fore[s].zRot = 0; } } }
            case NEWBORN, CLONE_XENOMORPH -> { head.zRot += (c == Caste.NEWBORN ? 0.4f : 0.22f) * slow * calm; head.yRot += 0.2f * dart; }                                                                        // puzzled tilt of the head
            case STALKER, KING -> { neck.xRot += 0.12f * calm; head.xRot -= 0.1f * calm; head.yRot *= 1 - 0.4f * calm; }                                                                                           // fixes you with a stare
            case RUNNER, K_RUNNER, IMP, BAT, SNATCHER, PATHOGEN_RUNNER, BLOODBURSTER, BELLYBURSTER -> { head.yRot += 0.5f * dart; head.xRot += 0.12f * dart; tail[0].yRot += 0.2f * dart; }                                                       // nervous, never still
            case BOILER -> { for (int s = 0; s < 2; s++) arm[s].xRot -= (0.3f + 0.3f * Mth.sin(age * 0.08f + s * 2.6f)) * idle * b; head.yRot += 0.45f * Mth.sin(age * 0.035f + sd) * calm; }              // feels its way forward
            case SPITTER, WARDEN, CRAWLER, SENTINEL -> { float k = 1 + 0.12f * Math.max(0, Mth.sin(age * 0.12f + sd)); jaw.xScale *= k; neck.xScale *= k; neck.zScale *= k; }                                                     // glands pumping
            case RAVAGER, K_RAVAGER, REAPER, TARKATAN_XENO -> { for (int s = 0; s < 2; s++) { arm[s].yRot += (s == 0 ? -0.5f : 0.5f) * beat * calm * b; fore[s].xRot -= 0.7f * beat * calm * b + 0.05f * quick * beat * b; } }          // draws one blade along the other
            case BURSTER, EXPLODER, BODYBURSTER, GOREBURSTER -> { float k = 1 + (0.04f + 0.12f * (1 - e.getHealth() / e.getMaxHealth())) * Mth.sin(age * 0.45f + sd); chest.xScale *= k; chest.zScale *= k; chest.zRot += 0.02f * quick; }   // about to go off
            case WRAITH, PHANTOM_XENO -> { hips.y -= 1.2f + 0.9f * slow; for (int s = 0; s < 2; s++) { thigh[s].xRot += 0.18f * calm; arm[s].zRot += (s == 0 ? -0.12f : 0.12f) * calm; } head.zRot += 0.1f * slow; }        // hangs in the air more than it stands
            case PRAETORIAN, PALATINE, K_PRAETORIAN, CLONE_PRAETORIAN -> { chest.xRot -= 0.12f * calm * b; head.yRot += 0.35f * Mth.sin(age * 0.02f + sd) * calm; }                                                 // sentry
            case WORKER -> { for (int s = 0; s < 2; s++) fore[s].xRot += 0.35f * Mth.sin(age * 0.35f + s * 2.4f) * calm * b; head.xRot += 0.18f * calm; }                                                                // kneading resin
            case PATHOGEN_DRONE -> { head.zRot += 0.22f * dart; head.yRot += 0.3f * slow * calm; for (int i = 5; i < TAIL; i++) tail[i].yRot += 0.12f * beat * Mth.sin(age * 0.8f - i); }          // cocks its head, the blade twitching
            case PATHOGEN_STALKER -> {
                float t = e.attackTick; boolean stab = busy && (e.attack() == Attack.CLAW_L || e.attack() == Attack.CLAW_R || e.attack() == Attack.LEAP_SLASH || e.attack() == Attack.MULTI_STAB); float hit = e.attack().hit;
                for (int s = 0; s < 2; s++) {                                                        // scythes carried over the back like a scorpion's tail, hacking down past the head
                    float blow = !stab ? 0 : e.attack() == Attack.MULTI_STAB ? Math.max(0, Mth.sin((t - hit) * 1.05f + s * Mth.PI)) * kf(t, hit - 3, 0, hit, 1, hit + 15, 1, hit + 20, 0) : (e.attack() == Attack.CLAW_L ? s == 0 : e.attack() == Attack.CLAW_R ? s == 1 : true) ? kf(t, 0, 0, hit * 0.6f, -0.45f, hit, 1, hit + 3, 1, hit + 10, 0) : 0;
                    float sg = s == 0 ? 1 : -1, w = Mth.sin(age * 0.07f + s * 2.1f + sd);
                    arm2[s].xRot = 0.95f + 0.09f * w + 0.12f * walk * Mth.sin(e.gait + s * Mth.PI) + 1.25f * blow; arm2[s].zRot = sg * (-0.2f + 0.16f * Math.max(0, blow)); fore2[s].xRot = 1.75f + 0.07f * Mth.sin(age * 0.09f + s) + 0.8f * blow; fore2[s].yScale = 1 + 0.3f * Math.max(0, blow);
                }
                inner.zScale = 0.62f + 0.1f * slow + (busy ? 0.5f : 0); inner.yRot += 0.14f * Mth.sin(age * 0.13f + sd); inner.xRot += 0.12f * Mth.sin(age * 0.1f + sd); inner.z = 0.5f; jaw.xRot += 0.12f + 0.08f * slow;                                                                         // tongues taste the air
            }
            case PATHOGEN_POPPER -> { float rage = 1 - e.getHealth() / e.getMaxHealth(), k = chest.xScale * (1 + (0.03f + 0.08f * rage) * Mth.sin(age * (0.18f + 0.3f * rage) + sd)); chest.xScale = chest.yScale = chest.zScale = 1 / k; hips.xScale *= k; hips.yScale *= k; hips.zScale *= k;                          // the body swells, not the face or the legs
                for (ModelPart l : organ.get("leg")) l.xScale = l.yScale = l.zScale = 1 / k; hips.y += 0.7f * Mth.sin(age * 0.21f + sd) * calm; hips.yRot += 0.12f * dart; jaw.xRot += 0.45f + 0.25f * Math.max(0, quick) * beat; }
            case PATHOGEN_HUSK -> {
                float g = e.gait * 0.55f; head.zRot += 0.24f + 0.08f * slow; head.xRot += 0.12f * calm; chest.zRot += -0.08f + 0.09f * Mth.sin(g) * walk; chest.yRot += 0.16f * Mth.sin(g) * walk; jaw.xRot += 0.62f + 0.06f * slow + 0.2f * beat;
                if (!busy) { arm[0].xRot -= 0.45f + 0.12f * slow; fore[0].xRot -= 0.15f; arm[1].xRot += 0.12f + 0.1f * Mth.sin(g) * walk; arm[1].zRot -= 0.12f; }                       // one arm reaching, the other hanging
                for (int s = 0; s < 2; s++) hand[s].xScale = hand[s].yScale = hand[s].zScale = 1.2f;
            }
            case INFECTOID -> { chest.zRot += 0.13f + 0.05f * slow; head.zRot += 0.28f; arm[1].xRot += 0.35f * idle; }                                                                                                 // shambling, still half a man
            case GOAT, RHINO_XENO, BULL_ALIEN, TUSKED, CHARGER, CRUSHER -> { arm[0].xRot += 0.45f * beat * calm * (1 - b) * Mth.sin(age * 0.7f); head.xRot += 0.3f * beat * calm; neck.xRot += 0.12f * beat * calm; }                                  // paws the ground, lowers the horns
            case NECROMORPH_XENO, HARBINGER -> { float j = beat * calm * Mth.sin(age * 2.1f); head.zRot += 0.35f * j; chest.zRot += 0.1f * j; for (int s = 0; s < 2; s++) arm[s].zRot += 0.25f * j; }                               // spasms
            case DOG_QUEEN, PANTHER, WINTERBEAST -> { float k = Mth.sin(age * 0.5f + sd) * calm; jaw.xRot += 0.18f * calm + 0.07f * k; chest.zScale *= 1 + 0.03f * k; }                                                      // panting
            case TERMINATOR_XENO, XENOBORG -> { head.yRot = Math.round(head.yRot * 5) / 5f; head.xRot = Math.round(head.xRot * 6) / 6f; chest.yRot = Math.round(chest.yRot * 12) / 12f; }                               // moves in servo steps
            case CARRIER, K_CARRIER -> chest.xRot += 0.08f * calm;
            case SIREN -> { fan.xScale *= 1 + 0.25f * beat + (busy ? 0.2f : 0); head.xRot -= 0.2f * beat * calm; }
            case ALPHA, THRASHER, TITAN, TRUE_KING, WHITE_KING -> { head.xRot -= 0.28f * beat * calm; jaw.xRot += 0.45f * beat * calm; chest.xRot -= 0.1f * beat * calm; }                                              // challenges everyone in sight
            case PROWLER, LURKER, EARTH_XENO, DRONE -> { crouchBy(1.4f * calm * (1 - b)); head.yRot += 0.3f * Mth.sin(age * 0.03f + sd) * calm; }
            default -> { }
        }
    }
    /** Pose stack carried down the right arm to the palm. */
    void toHand(com.mojang.blaze3d.vertex.PoseStack ps) { for (ModelPart p : new ModelPart[]{root, hips, body, chest, arm[1], fore[1], hand[1]}) p.translateAndRotate(ps); }
    /** Sinks the hips and bends the legs to match (small amounts only: no foot IK here). */
    private void crouchBy(float d) { hips.y += d; for (int s = 0; s < 2; s++) { thigh[s].xRot -= 0.07f * d; shin[s].xRot += 0.13f * d; foot[s].xRot -= 0.06f * d; arm[s].xRot -= 0.05f * d; fore[s].xRot -= 0.04f * d; } }

    /** Per-frame motion of the mutant extras (needs entity state, so it lives outside pose()). */
    private void mutantAnim(XenoEntity e, float age, float pt) {
        float t = age;
        if (shields != null) {
            int layers = e.shieldLayers();
            for (int i = 0; i < 3; i++) { shields[i].visible = i < layers; shields[i].yRot = t * 0.07f + i * Mth.TWO_PI / 3f; shields[i].y = -1 + Mth.sin(t * 0.1f + i * 2) * 1.2f; }
        }
        if (lids != null) {
            float open = e.shellTicks > 0 ? 0.02f : 0.5f + 0.12f * Mth.sin(t * 0.05f);
            if (e.shellTicks > 0 && e.shellTicks < 6) open = 0.9f;           // pops open at the end of the guard
            lids[0].zRot = -open; lids[1].zRot = open;
        }
        if (vines != null) for (int s = 0; s < 2; s++) {
            float sw = Mth.sin(t * 0.09f + s * 1.7f);
            vines[s].xRot = arm[s].xRot * 0.8f + 0.1f + sw * 0.12f; vines[s].zRot = (s == 0 ? 0.25f : -0.25f) + sw * 0.1f;
            vines[s].getChild("v2").xRot = 0.25f + Mth.sin(t * 0.11f + s) * 0.18f; vines[s].getChild("v2").getChild("v3").xRot = 0.3f + Mth.sin(t * 0.13f + s * 2) * 0.22f;
        }
        if (xarms != null) {
            boolean atk = e.attack() != com.xenomorph.entity.Attack.NONE;
            for (int s = 0; s < 2; s++) {
                float sg = s == 0 ? 1 : -1, w = Mth.sin(t * 0.08f + s * 2.2f);
                xarms[s].xRot = (atk ? 1.2f : 0.6f) + w * 0.15f; xarms[s].zRot = sg * ((atk ? 1.0f : 0.7f) + w * 0.12f);
                xarms[s].getChild("f").xRot = 0.5f + Mth.sin(t * 0.1f + s) * 0.3f;
            }
        }
        if (sacs != null) {
            boolean charging = e.attack() == com.xenomorph.entity.Attack.BLAST_CHARGE;
            float sw = 1 + 0.12f * Mth.sin(t * 0.2f) + (charging ? 0.6f * Mth.clamp(e.attackTick / 56f, 0, 1.2f) : 0);
            for (ModelPart sac : sacs) sac.xScale = sac.yScale = sac.zScale = sw;
        }
        if (crystals != null) for (int i = 0; i < 7; i++) crystals[i].zRot = (-0.3f + i * 0.1f) + Mth.sin(t * 0.05f + i) * 0.03f;
        if (cape != null) { float walk = Mth.clamp(e.walkAnimation.speed() * 2f, 0, 1); cape.xRot = 0.15f + walk * 0.35f + Mth.sin(t * 0.1f) * 0.05f; cape.zRot = Mth.sin(t * 0.07f) * 0.05f; }
        if (tusks != null) for (ModelPart tk : tusks) tk.xRot = 0.55f + (e.attack() == com.xenomorph.entity.Attack.HORN_TOSS || e.attack() == com.xenomorph.entity.Attack.CHARGE ? 0.3f * Mth.sin(e.attackTick * 0.4f) : 0);
    }

    @Override
    public void setupAnim(XenoEntity e, float limbSwing, float amt, float age, float headYaw, float headPitch) {
        float pt = Minecraft.getInstance().getFrameTime();
        for (int i = 0; i < mv.length; i++) mv[i] = smooth(Mth.lerp(pt, e.moveAmtO[i], e.moveAmt[i]));
        drift = Mth.lerp(pt, e.driftO, e.drift) * Mth.DEG_TO_RAD; pitch = Mth.lerp(pt, e.pitchO, e.pitch); wallSide = e.wallSide;
        pose(e.caste, Mth.lerp(pt, e.bipedAmtO, e.bipedAmt), e.attack(), e.attackTick + pt, Mth.lerp(pt, e.gaitO, e.gait), amt, age, headYaw, headPitch, Mth.lerp(pt, e.climbAmtO, e.climbAmt), Mth.lerp(pt, e.hangAmtO, e.hangAmt));
        if (e.deathTime > 0) {                      // death throes: small castes keel over onto their side, giants sag at the knees and slump forward
            float d = Mth.clamp((e.deathTime + pt) / 20f, 0, 1), eased = d * d * (3 - 2 * d);
            if (e.caste.weight() < 1.2f) { hips.zRot += 1.4f * eased; hips.y += 5 * eased; head.zRot += 0.4f * eased; }
            else { hips.y += 7 * eased; chest.xRot += 0.55f * eased; neck.xRot += 0.45f * eased; head.xRot += 0.35f * eased; for (int s = 0; s < 2; s++) arm[s].xRot += 0.4f * eased; }
            for (int i = 0; i < TAIL; i++) tail[i].xRot += 0.08f * eased;
        }
        secondary(e, pt);
        individual(e, age);
        if (e.caste.aquatic() && e.isInWater()) swim(e, age);
        if (wings != null) wings(e, age);
        mutantAnim(e, age, pt);
        signature(e, age);
        if (AcidBeam.on(e)) aimBeam(e, e.attackTick + pt);
        flow(e, age);
    }

    /** The Godzilla-morph's dorsal plates from the tip of the tail (0) to the neck (1), for the light that climbs them. */
    final java.util.List<ModelPart> fins = new java.util.ArrayList<>(); final java.util.List<Float> finAt = new java.util.ArrayList<>();
    /** Head, neck and chest share the turn onto the ray; whatever the pose left over, the skull ends up looking straight down it. */
    private void aimBeam(XenoEntity e, float t) {
        for (int i = 0; i < fins.size(); i++) { ModelPart f = fins.get(i); if (finAt.get(i) < 0.55f) continue; float k = AcidBeam.spread(t, finAt.get(i)); f.yScale = k; f.zScale = 0.5f + 0.5f * k; f.xScale = k; }
        float w = Anim.kf(t, 29, 0, AcidBeam.HIT, 1, AcidBeam.HIT + AcidBeam.BLAST + 1, 1, 89, 0); if (w <= 0) return;
        var d = e.beamDir(Math.max(0, t - AcidBeam.HIT)); float yaw = Mth.clamp(Mth.wrapDegrees((float) Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG - 90 - e.yBodyRot), -80, 80) * Mth.DEG_TO_RAD, down = Mth.clamp((float) -Math.asin(d.y), -0.9f, 0.9f);
        chest.yRot += 0.35f * yaw * w; neck.yRot = Mth.lerp(w, neck.yRot, 0.3f * yaw); neck.xRot += 0.35f * down * w;
        var up = new org.joml.Quaternionf(); for (ModelPart p : new ModelPart[]{root, hips, body, chest, neck}) up.mul(new org.joml.Quaternionf().rotationZYX(p.zRot, p.yRot, p.xRot));
        var q = new org.joml.Quaternionf().rotationZYX(head.zRot, head.yRot, head.xRot).slerp(up.conjugate().mul(new org.joml.Quaternionf().rotationZYX(0.03f * Mth.sin(t * 3.3f), yaw, down)), w).getEulerAnglesZYX(new org.joml.Vector3f());
        head.xRot = q.x; head.yRot = q.y; head.zRot = q.z;
    }
    /** Carries the pose stack between the jaws. */
    void toMouth(com.mojang.blaze3d.vertex.PoseStack ps) { for (ModelPart p : new ModelPart[]{root, hips, body, chest, neck, head}) p.translateAndRotate(ps); ps.translate(0, 0.06, -0.5); }

    /** Carries the body over from wherever the last attack left it, so chained and interrupted moves run into each other instead of snapping. */
    private void flow(XenoEntity e, float age) {
        int n = all.length * 6; float[] p = e.posed; boolean fresh = p != null && age - e.posedAt < 4 && age >= e.posedAt;
        if (p == null) p = e.posed = new float[n];
        if (e.attack() != e.posedAttack) { e.posedAttack = e.attack(); if (fresh) { e.poseFrom = p.clone(); e.poseSwitch = age; } else e.poseFrom = null; }
        float w = e.poseFrom == null ? 0 : 1 - smooth((age - e.poseSwitch) / 4f); if (w <= 0) e.poseFrom = null;
        for (int i = 0, k = 0; i < all.length; i++, k += 6) {
            ModelPart m = all[i];
            if (w > 0) {
                float[] f = e.poseFrom;
                m.xRot += turn(f[k] - m.xRot) * w; m.yRot += turn(f[k + 1] - m.yRot) * w; m.zRot += turn(f[k + 2] - m.zRot) * w;
                m.x += (f[k + 3] - m.x) * w; m.y += (f[k + 4] - m.y) * w; m.z += (f[k + 5] - m.z) * w;
            }
            p[k] = m.xRot; p[k + 1] = m.yRot; p[k + 2] = m.zRot; p[k + 3] = m.x; p[k + 4] = m.y; p[k + 5] = m.z;
        }
        e.posedAt = age;
    }
    private static float turn(float a) { a %= Mth.TWO_PI; return a > Mth.PI ? a - Mth.TWO_PI : a < -Mth.PI ? a + Mth.TWO_PI : a; }

    /** Secondary motion that needs entity state: banking into turns with the tail swinging out, hurt flinch, jump tuck and reach. */
    private void secondary(XenoEntity e, float pt) {
        float w = Math.max(0.6f, e.caste.weight());
        float turn = Mth.clamp(Mth.wrapDegrees(e.yBodyRot - e.yBodyRotO) / w, -12f, 12f);            // degrees per tick, heavier bodies bank less
        chest.zRot += turn * 0.018f; head.zRot -= turn * 0.012f;
        for (int i = 0; i < TAIL; i++) tail[i].yRot -= turn * 0.008f;                 // the tail lags behind the turn and whips out
        if (e.hurtTime > 0) {
            float f = (e.hurtTime - pt) / 10f; f = Mth.clamp(f, 0, 1);
            chest.xRot -= 0.3f * f; head.xRot -= 0.35f * f; for (int s = 0; s < 2; s++) arm[s].xRot -= 0.5f * f;
            for (int i = 0; i < TAIL; i++) tail[i].xRot -= 0.12f * f;
        }
        float land = Mth.lerp(pt, e.landAmtO, e.landAmt);
        if (land > 0) {                                                                                  // impact: knees buckle, torso dips, arms and tail swing up
            hips.y += 3.5f * land / w; chest.xRot += 0.25f * land; head.xRot -= 0.2f * land;
            for (int s = 0; s < 2; s++) { thigh[s].xRot -= 0.35f * land; arm[s].xRot -= 0.3f * land; }
            for (int i = 0; i < TAIL; i++) tail[i].xRot -= 0.05f * land;
        }
        if (!e.onGround() && !e.isInWater() && !e.isClimbing() && !e.isHanging() && e.move() != Move.FLY) {
            float vy = (float) e.getDeltaMovement().y, up = Mth.clamp(vy * 3f, -1f, 1f);
            for (int s = 0; s < 2; s++) { thigh[s].xRot -= 0.5f * Math.max(0, up); arm[s].xRot -= 0.6f * Math.max(0, up) + 0.5f * Math.max(0, -up); }   // tuck rising, stretch falling
        }
    }

    /** Pure pose function (also used by the offline preview tool). b = biped blend, t = ticks into attack. */
    public void pose(Caste c, float bipedBlend, Attack at, float t, float limbSwing, float amt, float age, float headYaw, float headPitch) { pose(c, bipedBlend, at, t, limbSwing, amt, age, headYaw, headPitch, false, false); }

    public void pose(Caste c, float bipedBlend, Attack at, float t, float limbSwing, float amt, float age, float headYaw, float headPitch, boolean climb, boolean hang) { pose(c, bipedBlend, at, t, limbSwing, amt, age, headYaw, headPitch, climb ? 1f : 0f, hang ? 1f : 0f); }

    /**
     * Arm poses are authored as a reach (where the wrist goes). The joints then follow the film suit: mirrored about the shoulder-wrist line so the elbow
     * always juts backward, never like a knee, and the hand carries on from the forearm, drooping rather than cocked up at a right angle.
     */
    private static void joints(float[] a) {
        if (a[3] <= 0) return;
        float el = Math.min(a[3], 2.5f), d = 2 * (float) Mth.atan2(10f * Mth.sin(el), 8.5f + 10f * Mth.cos(el));
        a[4] = Mth.clamp(2 * el + a[4] - d, 1.2f, 2.35f); a[0] += d; a[3] = -el;
    }
    /** Blend one arm toward pitch, yaw, roll, elbow, wrist with weight w. */
    private static void mix(float[] a, float w, float... v) { for (int i = 0; i < 5; i++) a[i] = Mth.lerp(w, a[i], v[i]); a[5] = Math.max(a[5], w); }

    /** climbAmt / hangAmt are 0..1 blend weights so wall and ceiling poses ease in and out. */
    public void pose(Caste c, float bipedBlend, Attack at, float t, float limbSwing, float amt, float age, float headYaw, float headPitch, float climbAmt, float hangAmt) {
        boolean kick = at == Attack.WALL_KICK; if (kick && t >= 10) { at = Attack.POUNCE; t += 4; }                                      // off the wall it is a pounce
        if (at != Attack.NONE && at.hit > 0 && at.duration > at.hit + 8) t = t < at.hit ? t : t < at.hit + 2.5f ? at.hit : t - 2.5f;   // hit-stop: pose freezes 2.5 ticks on impact
        headYaw = Mth.wrapDegrees(headYaw);                                   // vanilla hands over head minus body without wrapping: across north that is off by a full turn, which the clamps below would freeze into a twisted neck
        root.getAllParts().forEach(ModelPart::resetPose);
        for (ModelPart p : root.getAllParts().toList()) { p.xScale = p.yScale = p.zScale = 1; p.visible = true; }
        float maim = mv(Move.MAIMED), low = Math.max(mv(Move.CRAWL), maim), aloft = mv(Move.FLY), wet = mv(Move.SWIM),
                lurk = mv(Move.AMBUSH), guard = mv(Move.GUARD), prowl = mv(Move.PROWL), leap = mv(Move.LEAP),
                dodge = mv(Move.DODGE_L) - mv(Move.DODGE_R), free = Math.max(Math.max(Math.max(maim, aloft), Math.max(wet, lurk)), Math.max(Math.max(guard, prowl), Math.max(leap, Math.abs(dodge))));
        float b = smooth(bipedBlend) * (1 - low);
        float aw = 0;                                   // attack weight 0..1
        if (at != Attack.NONE) aw = smooth(t / 3f) * smooth((at.duration - t) / 4f);

        Sp sp = spec(c);
        tubeL.visible = tubeR.visible = c.tubes && sp.tubeLen > 0;
        arm2[0].visible = arm2[1].visible = c.extraArms;
        for (int i = 0; i < TAIL; i++) tail[i].visible = i < Math.max(1, sp.tailSegs);
        neck.yScale = sp.neckK;
        tail0.visible = sp.tailSegs > 0;

        // ---- stance
        P = Mth.lerp(b, 1.38f, 0.66f - sp.upright * 0.6f * b);          // reference renders: strongly hunched, head slung forward          // film stance: torso close to upright, not a dinosaur lean
        float H = Mth.lerp(b, 10.5f, 14.7f) * Math.min(1.4f, 1 + (spec(c).legK - 1) * 1.45f);
        float spd = Mth.clamp(amt * 1.6f, 0, 1);
        float wt = c.weight(), fer = c.ferocity();
        // gait: cadence falls with size and mass, and the stride is whatever keeps a planted foot still on the ground
        float mass = (float) Math.pow(Math.max(0.6f, wt), 0.35), cad = 1.05f / (mass * Mth.sqrt(c.scale)), runK = smooth((amt - 0.55f) / 0.4f), moving = Mth.clamp(amt * 5, 0, 1);
        float ph = limbSwing * cad, duty = Mth.lerp(runK, 0.62f, 0.44f), gal = (1 - b) * runK * (1 - 0.6f * Mth.clamp((wt - 1.2f) / 1.0f, 0, 1));
        float stridePlant = duty * 25.13f / (cad * c.scale) * 0.5f;
        float crouch = 0;
        float bodyX = 0, bodyY = 0, chestX = 0, chestY = 0, chestZ = 0, neckX = 0, neckY = 0, headX = 0, headY = 0, headZ = 0;
        float jawOpen = 0, innerExt = 0, hipZ = 0, rootSpin = 0;
        float chestScale = 1, neckScale = 1;
        float[] tailYaw = new float[TAIL], tailPitch = new float[TAIL];
        float tailBaseY = 0, tailBaseX = 0;
        // arm overrides (world pitch etc.)
        float[][] A = new float[2][6];  // [pitch, yaw, roll, elbow, wrist, weight]
        float[] legOv = new float[]{0, 0, 0, 0};
        float[] stepTz = new float[2], stepLift = new float[2];       // footwork offsets during melee attacks  // blend, tz, ty
        float legSpeed = 1;
        float hRoll = 0, flip = 0, a2w = 0;
        float[] a2p = new float[2];

        float breathe = Mth.sin(age * 0.09f);
        float sway = Mth.sin(age * 0.045f);

        // ---------- idle / locomotion into base pose
        chestX += breathe * 0.025f; neckX += breathe * -0.02f + sway * 0.02f;
        neckY += sway * 0.12f * (1 - spd); headY += Mth.sin(age * 0.031f + 1) * 0.18f * (1 - spd);
        jawOpen += 0.06f + Mth.sin(age * 0.2f) * 0.03f * (1 - spd) + (Mth.sin(age * 0.013f) > 0.97f ? 0.4f : 0);
        innerExt += Math.max(0, Mth.sin(age * 0.07f + 2) - 0.8f) * 6f;      // occasional inner-jaw flick
        float calm = (1 - aw) * (1 - Mth.clamp(amt * 3f, 0, 1));
        if (fer >= 0.6f) {                                                                 // fierce: periodic threat display
            float th = (float) Math.pow(Math.max(0, Mth.sin(age * 0.045f + c.ordinal())), 12);
            jawOpen += 0.5f * th * calm; headX -= 0.22f * th * calm; chestX -= 0.1f * th * calm; neckY += 0.12f * Mth.sin(age * 0.9f) * th * calm; tailYaw[0] += 0.3f * Mth.sin(age * 0.5f) * th * calm;
        } else if (fer < 0.35f) {                                                          // wary: slow head sweeps, shy crouch
            headY += 0.4f * Mth.sin(age * 0.028f + c.ordinal()) * calm; neckY += 0.12f * Mth.sin(age * 0.028f + c.ordinal()) * calm; crouch += 0.8f * calm;
        }
        float bob = -Mth.abs(Mth.sin(ph)) * 0.9f * spd * (0.4f + b * 0.6f) * wt;
        // spine undulation
        float und = Mth.sin(ph) * 0.22f * spd * (1.2f - 0.6f * b);
        bodyY += und; chestY -= und * 1.3f; neckY += und * 0.6f; headY -= und * 0.5f;
        float walkRoll = Mth.sin(ph) * -0.055f * spd;                       // pelvis dips toward the swinging leg
        float lightK = Mth.clamp((1 - wt) / 0.4f, 0, 1), heavyK = Mth.clamp((wt - 1.2f) / 1.0f, 0, 1);   // gait character: light = springy bounding, heavy = rolling lumber
        bob *= 1 + 1.2f * lightK + 0.8f * heavyK; walkRoll *= 1 + 2.2f * heavyK;
        neckX += Mth.sin(ph * 2) * 0.05f * spd * (1 + lightK * 1.5f - heavyK * 0.4f); headX += Mth.sin(ph * 2 + 0.6f) * 0.04f * spd * (1 + lightK);   // head bobs with the stride: quick on light castes, stolid on heavy ones
        bodyX += lightK * Mth.sin(ph * 2) * 0.06f * spd; chestY += heavyK * Mth.sin(ph) * 0.1f * spd;
        float hipYaw = 0.14f * Mth.cos(ph) * moving * (1 - 0.7f * gal), flex = -Mth.cos(ph - 2.83f) * gal;          // stride opens the pelvis; a gallop folds and stretches the whole spine
        bodyY -= hipYaw * 1.1f; chestY -= hipYaw * 0.5f; headY += hipYaw * 0.4f;
        bodyX += -0.15f * flex + 0.07f * runK * b; chestX += 0.28f * flex + 0.05f * runK * b; neckX -= 0.12f * flex; headX -= 0.1f * flex;
        bob = Mth.lerp(gal, bob, -1.5f * Mth.cos(ph - 5.9f) - 0.6f);
        // tail
        for (int i = 0; i < TAIL; i++) {
            float w = (0.14f + 0.12f * spd) * (0.6f + i * 0.14f);
            tailYaw[i] = Mth.sin(age * 0.05f - i * 0.55f + ph * 0.0f) * 0.08f * (0.6f + i * 0.1f) + Mth.sin(ph * 1.0f - i * 0.7f) * w * spd;
            tailPitch[i] = Mth.lerp(b, 0.012f * i, i == 0 ? 0 : -0.1f) + Mth.sin(ph * 2 - i * 0.6f) * 0.05f * spd * (1 - gal) + Mth.sin(ph - 2f - i * 0.45f) * 0.075f * gal;   // biped: tail hangs, then sweeps back up
        }
        tailBaseX = Mth.lerp(b, -0.08f, 0.5f);   // biped: tail arches higher for balance, quad: trails

        // arms loco
        for (int s = 0; s < 2; s++) {
            float sign = s == 0 ? 1 : -1;
            float swing = Mth.sin(ph + (s == 0 ? Mth.PI : 0));
            // biped: relaxed hang with ready claws, counter swing
            A[s][0] = -1.0f + swing * 0.5f * spd * b - breathe * 0.04f;
            A[s][1] = sign * (-0.25f - 0.1f * b);                 // splay outward (yaw)
            A[s][2] = 0;
            A[s][3] = 1.35f - 0.25f * spd - swing * 0.2f * spd;   // elbows drawn back past the flanks, forearms carried forward
            A[s][4] = 0.75f;                       // long fingers hang, claws down
            A[s][5] = 0;
        }

        // ---------- how it carries itself between blows
        if (free > 0.01f || low > 0.01f) {
            float slow = Mth.sin(age * 0.16f);
            if (low > 0) { P = Mth.lerp(low, P, 1.6f); jawOpen += 0.15f * low; for (int i = 0; i < TAIL; i++) { tailPitch[i] = Mth.lerp(low, tailPitch[i], i == 0 ? 0.06f : 0.012f); tailYaw[i] += low * 0.16f * Mth.sin(ph - i * 0.8f) * spd; } tailBaseX = Mth.lerp(low, tailBaseX, 0.02f); }
            if (maim > 0) { legOv[0] = maim; legOv[1] = 12.5f; legOv[2] = 3.4f; chestX += maim * (-0.25f + 0.12f * Mth.sin(ph)); bodyY += maim * 0.2f * Mth.sin(ph); headZ += maim * 0.12f * Mth.sin(age * 0.5f); jawOpen += 0.5f * maim; }
            if (guard > 0) {                                                                      // crest first, arms braced wide, creeping forward
                P = Mth.lerp(guard, P, P + 0.3f * b); crouch += 1.6f * guard; neckX += 0.3f * guard; headX += 0.55f * guard; jawOpen += 0.1f * guard;
                for (int s = 0; s < 2; s++) { float sg = s == 0 ? 1 : -1; mix(A[s], guard, -0.85f + 0.05f * slow, sg * -0.75f, sg * -0.25f, 1.0f, 0.2f); }
            }
            if (prowl > 0) {                                                                      // side-stepping half crouched, claws spread, face nailed to the prey
                crouch += 1.3f * prowl; chestX += 0.1f * prowl; jawOpen += (0.3f + 0.15f * slow) * prowl; headZ += 0.12f * Mth.sin(age * 0.11f) * prowl;
                for (int s = 0; s < 2; s++) { float sg = s == 0 ? 1 : -1; mix(A[s], prowl * b, -1.0f + 0.12f * Mth.sin(age * 0.13f + s * 1.6f), sg * (-0.6f + 0.08f * slow), sg * -0.25f, 1.25f, -0.25f); }
                for (int i = 0; i < TAIL; i++) { tailPitch[i] -= prowl * 0.055f * i * b; tailYaw[i] += prowl * 0.12f * Mth.sin(age * 0.14f - i * 0.6f); }
            }
            if (dodge != 0) {                                                                     // thrown sideways, one flank dropped, tail whipping the other way
                float w = Math.abs(dodge); crouch += 2.6f * w; hRoll += -0.42f * dodge; chestZ += 0.3f * dodge; headZ += 0.2f * dodge; jawOpen += 0.4f * w;
                for (int s = 0; s < 2; s++) { float sg = s == 0 ? 1 : -1; mix(A[s], w, sg * dodge > 0 ? -0.95f : -0.3f, sg * -0.9f, sg * -0.4f, 0.5f, 0.2f); }
                for (int i = 0; i < TAIL; i++) tailYaw[i] -= dodge * 0.17f;
            }
            if (leap > 0) {                                                                       // full stretch
                P = Mth.lerp(leap, P, 1.45f); crouch -= 2 * leap; headX -= 0.1f * leap; legOv[0] = Math.max(legOv[0], leap); legOv[1] = 10f; legOv[2] = 10.5f; tailBaseX = Mth.lerp(leap, tailBaseX, 0.05f);
                for (int s = 0; s < 2; s++) { float sg = s == 0 ? 1 : -1; mix(A[s], leap, -2.0f, sg * -0.35f, 0, 0.2f, 0.25f); }
                for (int i = 0; i < TAIL; i++) tailPitch[i] = Mth.lerp(leap, tailPitch[i], -0.03f);
            }
            if (aloft > 0) {                                                                        // slung beneath the wings: body level, legs trailing, great arms tucked
                P = Mth.lerp(aloft, P, 1.2f); legOv[0] = Math.max(legOv[0], aloft); legOv[1] = 9f; legOv[2] = 10f + slow * 0.6f; tailBaseX = Mth.lerp(aloft, tailBaseX, 0.12f);
                for (int s = 0; s < 2; s++) { float sg = s == 0 ? 1 : -1; mix(A[s], aloft, -0.35f + 0.08f * slow, sg * -0.2f, 0, 1.7f, 0.6f); }
                for (int i = 0; i < TAIL; i++) { tailPitch[i] = Mth.lerp(aloft, tailPitch[i], 0.03f + 0.06f * Mth.sin(age * 0.21f - i * 0.6f)); tailYaw[i] = Mth.lerp(aloft, tailYaw[i], 0.08f * Mth.sin(age * 0.09f - i * 0.5f)); }
            }
            if (wet > 0) {                                                                        // eel-like: a wave runs from the shoulders down the tail, limbs folded away between strokes
                float w = age * 0.34f; P = Mth.lerp(wet, P, 1.5f); legOv[0] = Math.max(legOv[0], wet); legOv[1] = 9.5f + 2.5f * Mth.sin(w); legOv[2] = 8.5f; tailBaseX = Mth.lerp(wet, tailBaseX, 0.02f);
                bodyX += wet * 0.1f * Mth.sin(w); chestX += wet * -0.14f * Mth.sin(w + 0.8f); neckX += wet * 0.1f * Mth.sin(w + 1.6f);
                for (int s = 0; s < 2; s++) { float sg = s == 0 ? 1 : -1; mix(A[s], wet, 1.35f + 0.2f * Mth.sin(w + s), sg * -0.15f, 0, 0.35f, 0.2f); }
                for (int i = 0; i < TAIL; i++) { tailPitch[i] = Mth.lerp(wet, tailPitch[i], (0.1f + 0.03f * i) * Mth.sin(w - 0.6f - i * 0.62f)); tailYaw[i] = Mth.lerp(wet, tailYaw[i], (0.08f + 0.02f * i) * Mth.sin(w * 0.5f - i * 0.5f)); }
            }
            if (lurk > 0) {                                                                       // folded into the wall: skull tucked, arms round the knees, tail coiled about the feet
                P = Mth.lerp(lurk, P, 0.95f); crouch += 6.2f * lurk; chestX += 0.45f * lurk; neckX += 0.55f * lurk; headX += 0.1f * lurk; jawOpen *= 1 - lurk; neckY *= 1 - lurk; headY *= 1 - lurk;
                for (int s = 0; s < 2; s++) { float sg = s == 0 ? 1 : -1; mix(A[s], lurk, -0.75f, sg * 0.35f, 0, 2.0f, 0.9f); }
                for (int i = 0; i < TAIL; i++) { tailYaw[i] = Mth.lerp(lurk, tailYaw[i], i < 2 ? 0.5f : 0.62f); tailPitch[i] = Mth.lerp(lurk, tailPitch[i], i == 0 ? 0.1f : 0.02f); } tailBaseX = Mth.lerp(lurk, tailBaseX, 0.15f);
            }
        }
        // ---------- wall climbing: upright against the wall, hands and feet alternately reaching
        float cph = age * 0.55f;
        float cl = at == Attack.NONE ? climbAmt * (1 - hangAmt) : 0, hg = hangAmt;
        boolean climbing = cl > 0.01f, hang = hg > 0.01f;
        if (climbing) {
            P = Mth.lerp(cl, P, 0.1f); crouch -= 1.5f * cl;
            for (int s = 0; s < 2; s++) {
                float sg = s == 0 ? 1 : -1, sw = Mth.sin(cph + s * Mth.PI);
                A[s][0] = Mth.lerp(cl, A[s][0], -2.55f + 0.5f * sw); A[s][1] = Mth.lerp(cl, A[s][1], sg * -0.3f); A[s][2] = Mth.lerp(cl, A[s][2], 0); A[s][3] = Mth.lerp(cl, A[s][3], 0.45f + 0.45f * Math.max(0, Mth.sin(cph + s * Mth.PI + 1.57f))); A[s][4] = Mth.lerp(cl, A[s][4], 0.5f); A[s][5] = cl;
            }
            legOv[0] = cl; legOv[1] = -3.2f; legOv[2] = 7.5f; legOv[3] = 2.2f;
            headX += -0.7f * cl; chestX += -0.12f * cl; chestY += Mth.sin(cph) * 0.12f * cl;
            for (int i = 0; i < TAIL; i++) tailPitch[i] += 0.1f * cl;
        }
        // ---------- ceiling hang: belly to the ceiling, claws gripping, tail dangling
        if (hang) {
            hRoll += Mth.PI * hg;
            for (int s = 0; s < 2; s++) { A[s][0] = Mth.lerp(hg, A[s][0], -2.9f + 0.05f * Mth.sin(age * 0.07f + s) + 0.55f * spd * Mth.sin(ph + s * Mth.PI)); A[s][1] = Mth.lerp(hg, A[s][1], (s == 0 ? 1 : -1) * -0.75f); A[s][3] = Mth.lerp(hg, A[s][3], 0.15f); A[s][4] = Mth.lerp(hg, A[s][4], -0.3f); A[s][5] = Math.max(A[s][5], hg); }
            headX += 0.9f * hg; jawOpen += (0.15f + 0.2f * Math.max(0, Mth.sin(age * 0.05f))) * hg;
            for (int i = 0; i < TAIL; i++) { tailPitch[i] += 0.12f * hg; tailYaw[i] += Mth.sin(age * 0.06f - i * 0.5f) * 0.08f * hg; }
        }

        // ---------- attack overlays (all times in ticks)
        if (at != Attack.NONE) {
            float hit = at.hit, dur = at.duration;
            switch (at) {
                case CLAW_L, CLAW_R -> {
                    int s = at == Attack.CLAW_L ? 0 : 1; float sg = s == 0 ? 1 : -1;
                    A[s][0] = kf(t, 0, -0.6f, 4.5f, -2.3f, 6.5f, -1.55f, 9f, -1.15f, 14f, -0.6f);
                    A[s][1] = sg * kf(t, 0, -0.2f, 4.5f, -1.15f, 6.5f, 0.2f, 9f, 1.0f, 14f, 0.3f);
                    A[s][2] = sg * kf(t, 0, 0, 4.5f, -0.5f, 8, 0.4f, 14, 0);
                    A[s][3] = kf(t, 0, 0.9f, 4.5f, 1.4f, 7f, 0.15f, 9, 0.35f, 14, 0.9f);
                    A[s][4] = kf(t, 0, .3f, 4.5f, -0.6f, 7, 0.7f, 14, .3f);
                    A[s][5] = aw;
                    int o = 1 - s;                                   // off hand braces / guard
                    A[o][0] = -1.2f; A[o][3] = 1.3f; A[o][1] = (o == 0 ? 1 : -1) * 0.2f; A[o][5] = aw * 0.7f;
                    chestY += sg * kf(t, 0, 0, 4.5f, -0.55f, 7f, 0.65f, 14, 0);
                    bodyY += sg * kf(t, 0, 0, 4.5f, -0.2f, 7f, 0.3f, 14, 0);
                    chestX += kf(t, 0, 0, 4.5f, -0.12f, 7f, 0.2f, 14, 0);
                    hipZ -= kf(t, 0, 0, 4.5f, 0.5f, 7, -2f, 14, 0);
                    headY += sg * kf(t, 0, 0, 4.5f, -0.2f, 7, 0.35f, 14, 0);
                    jawOpen += kf(t, 0, 0, 5, 0.3f, 7, 0.7f, 14, 0);
                    tailYaw[0] += -sg * kf(t, 0, 0, 5, 0.5f, 8, -0.4f, 14, 0);
                }
                case DOUBLE_CLAW, RIB_CRUSH, WITHER_SLASH -> {
                    for (int s = 0; s < 2; s++) {
                        float sg = s == 0 ? 1 : -1; float d = s == 0 ? 0 : 6;
                        A[s][0] = kf(t, 0, -0.6f, 5, -2.5f, 7 + d, -2.2f + (d > 0 ? 0 : 0), 9 + d, -1.3f, 17 + d, -1.2f, 24, -0.6f);
                        A[s][0] = kf(t - d, 0, -0.6f, 5, -2.5f, 7, -2.4f, 9.5f, -1.3f, 16, -1.2f, 24 - d, -0.6f);
                        A[s][1] = sg * kf(t - d, 0, -0.2f, 5, -1.3f, 7, -1.2f, 9.5f, 1.05f, 16, 0.8f, 24 - d, 0.2f);
                        A[s][2] = sg * kf(t - d, 0, 0, 5, -0.6f, 9.5f, 0.5f, 24, 0);
                        A[s][3] = kf(t - d, 0, 0.9f, 5, 1.5f, 9.5f, 0.2f, 16, 0.4f, 24, 0.9f);
                        A[s][4] = kf(t - d, 0, 0.3f, 5, -0.7f, 9.5f, 0.8f, 24, 0.3f);
                        A[s][5] = aw;
                    }
                    chestX += kf(t, 0, 0, 6, -0.4f, 9, 0.35f, 16, 0.3f, 24, 0);
                    chestY += kf(t, 0, 0, 5, -0.4f, 9.5f, 0.45f, 12, 0.1f, 15, -0.45f, 20, 0.1f, 24, 0);
                    hipZ -= kf(t, 0, 0, 6, 1.5f, 9, -2.5f, 24, 0);
                    crouch += kf(t, 0, 0, 6, 1.2f, 9, -0.6f, 24, 0);
                    headX += kf(t, 0, 0, 6, -0.3f, 9, 0.5f, 24, 0);
                    jawOpen += kf(t, 0, 0, 6, 0.4f, 9, 0.9f, 24, 0);
                    innerExt += kf(t, 0, 0, 9, 0, 11, 3, 18, 0);
                    tailYaw[0] += kf(t, 0, 0, 7, 0.6f, 15, -0.6f, 24, 0);
                }
                case TAIL_STAB, SHIELD_RIP -> {
                    // wind-up: tail rises and arches over the back, draws back, then snaps forward over the shoulder
                    float curl = kf(t, 0, 0.25f, 6, 0.6f, 9, 0.5f, 11, 1.12f, 13, 1.05f, 17, 0.9f, 22, 0);
                    for (int i = 0; i < TAIL; i++) {
                        tailPitch[i] = -curl * 0.31f;
                        tailYaw[i] = tailYaw[i] * (1 - aw);
                    }
                    tailBaseX = -0.3f - 0.3f * curl;
                    hipZ += kf(t, 0, 0, 7, 1.5f, 11, -1.5f, 22, 0);
                    if (at == Attack.SHIELD_RIP) { float yank = kf(t, 11, 0, 15, 1, 19, 0.8f, 26, 0); hipZ += 3.5f * yank; chestX -= 0.45f * yank; bodyY += 0.35f * yank; crouch += 1.5f * yank; for (int i = 0; i < TAIL; i++) { tailPitch[i] += 0.12f * yank; tailYaw[i] += 0.1f * yank; } }   // hooked: heave it away
                    crouch += kf(t, 0, 0, 7, 1.5f, 11, 0, 22, 0);
                    chestX += kf(t, 0, 0, 7, -0.25f, 11, 0.3f, 22, 0);
                    headX += kf(t, 0, 0, 7, -0.2f, 11, 0.2f, 22, 0);
                    jawOpen += kf(t, 0, 0, 7, 0.7f, 22, 0.2f);
                    for (int s = 0; s < 2; s++) { A[s][0] = kf(t, 0, -0.6f, 8, -1.3f, 22, -0.6f); A[s][3] = 1.3f; A[s][1] = (s == 0 ? 1 : -1) * 0.5f; A[s][5] = aw * 0.8f; }
                }
                case TAIL_SWEEP -> {
                    float wind = kf(t, 0, 0, 10, 1f, 12, 1f, 14, 0, 22, 0, 28, 0);
                    rootSpin = kf(t, 0, 0, 9, 0.5f, 12, 0.7f, 20, 6.28f, 28, 6.28f);
                    for (int i = 0; i < TAIL; i++) {
                        tailYaw[i] = kf(t, 0, tailYaw[i], 9, 1.0f - i * 0.04f, 12, 0.5f, 20, -0.05f, 28, 0);
                        tailPitch[i] = kf(t, 0, tailPitch[i], 10, -0.03f * i, 20, 0.0f, 28, tailPitch[i]);
                    }
                    tailBaseX = kf(t, 0, tailBaseX, 10, -0.05f, 22, -0.05f, 28, tailBaseX);
                    crouch += kf(t, 0, 0, 9, 2.2f, 14, 3.5f, 22, 1.2f, 28, 0);
                    bodyY += -kf(t, 0, 0, 10, 0.55f, 12, 0.4f, 20, 0, 28, 0);
                    chestX += kf(t, 0, 0, 10, 0.2f, 20, 0.1f, 28, 0);
                    for (int s = 0; s < 2; s++) { A[s][0] = kf(t, 0, -0.6f, 9, -1.0f, 20, -1.2f, 28, -0.6f); A[s][1] = (s == 0 ? 1 : -1) * kf(t, 0, -0.3f, 10, -1.2f, 20, -1.3f, 28, -0.3f); A[s][2] = (s == 0 ? 1 : -1) * 0.5f * wind; A[s][3] = 0.6f; A[s][5] = aw; }
                    jawOpen += kf(t, 0, 0, 10, 0.5f, 20, 0.8f, 28, 0);
                    headX += kf(t, 0, 0, 10, -0.2f, 20, -0.2f, 28, 0);
                }
                case BITE -> {
                    headX += kf(t, 0, 0, 5, -0.6f, 8, 0.2f, 11, 0.2f, 18, 0);
                    neckX += kf(t, 0, 0, 5, -0.3f, 8, 0.15f, 11, 0.1f, 18, 0);
                    chestX += kf(t, 0, 0, 5, -0.25f, 8, 0.3f, 18, 0);
                    jawOpen += kf(t, 0, 0.1f, 4, 1.1f, 8, 1.3f, 9.5f, 0.1f, 18, 0.1f);
                    innerExt += kf(t, 0, 0, 5, 0, 8, 7.5f, 10, 7.5f, 13, 0, 18, 0);
                    hipZ -= kf(t, 0, 0, 5, -0.5f, 8, 2.0f, 18, 0);
                    for (int s = 0; s < 2; s++) { A[s][0] = kf(t, 0, -0.6f, 8, -1.6f, 18, -0.6f); A[s][3] = 0.8f; A[s][1] = (s == 0 ? 1 : -1) * 0.3f; A[s][5] = aw * 0.8f; }
                    headY += Mth.sin(t * 2.2f) * 0.05f * kf(t, 8, 0, 10, 1, 13, 0);
                }
                case GRAB -> {
                    float reach = kf(t, 0, 0, 5, 1, 8, 1, 11, 0);                          // reaching phase
                    for (int s = 0; s < 2; s++) {
                        float sg = s == 0 ? 1 : -1;
                        A[s][0] = kf(t, 0, -0.6f, 5, -1.75f, 8, -1.65f, 12, -1.6f, 20, -2.15f, 24, -2.05f, 29, -2.1f, 41, -2.05f, 50, -2.1f, 54, -1.6f, 57, -1.2f, 60, -0.6f);
                        A[s][1] = sg * kf(t, 0, -0.2f, 5, -0.55f, 8, -0.45f, 12, 0.35f, 24, 0.45f, 50, 0.45f, 54, -0.8f, 60, -0.2f);
                        A[s][2] = sg * kf(t, 0, 0, 8, -0.2f, 12, 0.3f, 50, 0.3f, 57, -0.4f, 60, 0);
                        A[s][3] = kf(t, 0, 0.9f, 5, 0.2f, 8, 0.15f, 12, 1.0f, 20, 1.5f, 50, 1.5f, 54, 0.3f, 60, 0.9f);
                        A[s][4] = kf(t, 0, .3f, 5, -.2f, 8, .6f, 12, -.5f, 50, -.5f, 57, .8f, 60, .3f);
                        A[s][5] = aw;
                    }
                    chestX += kf(t, 0, 0, 6, 0.2f, 12, -0.15f, 24, -0.4f, 28, -0.45f, 30, 0.35f, 34, -0.3f, 41, -0.45f, 42, 0.35f, 46, -0.3f, 52, -0.2f, 54, 0.3f, 60, 0);
                    headX += kf(t, 0, 0, 12, 0, 25, -0.4f, 28.5f, -0.55f, 30, 0.6f, 34, 0.1f, 41, -0.5f, 42, 0.6f, 46, 0.1f, 54, 0, 60, 0);
                    neckX += kf(t, 0, 0, 25, -0.3f, 29, -0.4f, 30, 0.35f, 35, 0, 41, -0.35f, 42, 0.35f, 46, 0, 60, 0);
                    jawOpen += kf(t, 0, 0.1f, 8, 0.6f, 24, 1.0f, 29, 1.3f, 30.5f, 0.2f, 38, 0.9f, 41, 1.3f, 42.5f, 0.2f, 50, 0.4f, 54, 1.1f, 60, 0.1f);
                    innerExt += kf(t, 0, 0, 24, 0, 29, 0, 30.5f, 8.5f, 33, 8f, 36, 0, 41, 0, 42.5f, 8.5f, 45, 8f, 48, 0, 60, 0);
                    hipZ -= kf(t, 0, 0, 5, 1f, 8, -1.5f, 12, 0, 60, 0);
                    crouch += kf(t, 0, 0, 6, 1f, 10, 0.5f, 54, 0.5f, 60, 0);
                    chestScale = 1 + kf(t, 29, 0, 30.5f, 0.05f, 36, 0, 41, 0, 42.5f, 0.05f, 48, 0);
                    tailYaw[0] += Mth.sin(t * 0.5f) * 0.15f;
                    for (int i = 0; i < TAIL; i++) tailPitch[i] -= 0.04f * i * kf(t, 8, 0, 14, 1, 54, 1, 60, 0);
                }
                case POUNCE -> {
                    float cr = kf(t, 0, 0, 12, 5.5f, 14, 4f, 16, -1.5f, 22, -3f, 26, 0f, 30, 3.5f, 34, 0);
                    crouch += cr;
                    float air = kf(t, 13, 0, 15, 1, 25, 1, 28, 0);
                    legOv[0] = air; legOv[1] = 11f; legOv[2] = 11f;                      // legs trail back, toes pointed
                    P = Mth.lerp(air, P, 1.52f);
                    bodyX += kf(t, 0, 0, 12, 0.3f, 15, -0.15f, 25, 0.1f, 30, 0.3f, 34, 0);
                    chestX += kf(t, 0, 0, 12, 0.35f, 15, -0.3f, 25, -0.1f, 34, 0);
                    headX += kf(t, 0, 0, 12, 0.3f, 15, -0.2f, 25, 0.2f, 34, 0);
                    neckX += kf(t, 0, 0, 12, 0.2f, 15, -0.15f, 34, 0);
                    jawOpen += kf(t, 0, 0.1f, 11, 0.5f, 15, 1.35f, 25, 1.3f, 29, 0.2f, 34, 0.1f);
                    innerExt += kf(t, 0, 0, 14, 0, 17, 5, 25, 7, 29, 0, 34, 0);
                    for (int s = 0; s < 2; s++) {
                        float sg = s == 0 ? 1 : -1;
                        A[s][0] = kf(t, 0, -0.6f, 11, 0.2f, 14, -0.6f, 17, -2.0f, 25, -1.95f, 29, -1.1f, 34, -0.6f);
                        A[s][1] = sg * kf(t, 0, -0.2f, 11, -0.4f, 17, -0.5f, 25, -0.45f, 29, 0.1f, 34, -0.2f);
                        A[s][2] = sg * kf(t, 0, 0, 17, -0.45f, 25, -0.4f, 34, 0);
                        A[s][3] = kf(t, 0, 0.9f, 11, 1.2f, 17, 0.1f, 25, 0.2f, 28, 1.0f, 34, 0.9f);
                        A[s][4] = kf(t, 0, .3f, 17, -.3f, 25, -.4f, 34, .3f);
                        A[s][5] = aw;
                    }
                    for (int i = 0; i < TAIL; i++) {
                        tailPitch[i] = kf(t, 0, tailPitch[i], 11, -0.2f - i * 0.03f, 15, 0.02f, 25, 0.04f - i * 0.01f, 34, tailPitch[i]);
                        tailYaw[i] = tailYaw[i] * (1 - aw * 0.8f);
                    }
                    tailBaseX = Mth.lerp(air, tailBaseX, 0.05f);
                }
                case SPIT, BONE_SHOT -> {
                    float gather = kf(t, 0, 0, 10, 1, 12, 0, 20, 0);
                    headX += kf(t, 0, 0, 10, -0.75f, 12, 0.65f, 15, 0.45f, 26, 0);
                    neckX += kf(t, 0, 0, 10, -0.5f, 12, 0.5f, 26, 0);
                    chestX += kf(t, 0, 0, 10, -0.5f, 12, 0.3f, 26, 0);
                    jawOpen += kf(t, 0, 0.1f, 6, 0.8f, 11, 1.2f, 13, 1.35f, 18, 0.4f, 26, 0.1f);
                    innerExt += kf(t, 0, 0, 8, 2f, 11, 5f, 13, 6, 18, 0, 26, 0);
                    neckScale = 1 + 0.5f * gather;
                    chestScale = 1 + 0.12f * gather;
                    hipZ += kf(t, 0, 0, 10, 1.2f, 12, -1.2f, 26, 0);
                    crouch += kf(t, 0, 0, 10, 1.5f, 26, 0);
                    for (int s = 0; s < 2; s++) { A[s][0] = kf(t, 0, -0.6f, 10, -1.15f, 26, -0.6f); A[s][1] = (s == 0 ? 1 : -1) * 0.4f; A[s][3] = 1.2f; A[s][5] = aw * 0.8f; }
                    for (int i = 0; i < TAIL; i++) tailPitch[i] -= 0.05f * i * gather;
                }
                case ACID_BEAM -> {                                     // draws breath and rears while the plates light, gulps as they slam shut, then throws its weight behind the ray; aimBeam() turns the head onto it
                    float rear = kf(t, 0, 0, 20, 1, 27, 1.1f, 31, 0.55f, 34, -0.35f, 37, -0.2f, 78, -0.16f, 90, 0), gulp = kf(t, 26, 0, 30, 1, 34, 0), fire = kf(t, 32, 0, 34, 1, 78, 1, 84, 0);
                    float shake = Mth.sin(t * 3.3f) * (0.35f * kf(t, 14, 0, 28, 1, 31, 0) + fire), heave = Mth.sin(t * 0.45f);
                    P = Mth.lerp(b * Math.max(0, rear), P, 0.16f); chestX += -0.34f * Math.max(0, rear) - 0.55f * Math.min(0, rear) + 0.2f * gulp; neckX += -0.40f * Math.max(0, rear) + 0.35f * gulp; headX += -0.42f * Math.max(0, rear) + 0.55f * gulp;
                    jawOpen += kf(t, 0, 0, 10, 0.42f, 25, 0.6f, 30, 0.02f, 32, 0.1f, 34, 1.45f, 76, 1.4f, 84, 0.45f, 90, 0);
                    crouch += 1.1f * gulp + 2.0f * fire + 0.15f * shake * fire; hipZ += kf(t, 0, 0, 24, 1.6f, 31, 2.0f, 34, -1.8f, 37, -0.4f, 78, 0.6f, 90, 0);           // the recoil pushes it back step by step
                    chestScale = 1 + 0.15f * kf(t, 4, 0, 26, 1, 34, 0.3f, 76, -0.1f, 88, 0) + 0.02f * heave * fire; neckScale = 1 + 0.16f * gulp + 0.07f * fire * (1 + Mth.sin(t * 1.7f)); 
                    bodyY += shake * 0.018f; chestZ += shake * 0.018f; headZ += shake * 0.02f;
                    for (int s = 0; s < 2; s++) { float sg = s == 0 ? 1 : -1; A[s][0] = kf(t, 0, -0.6f, 24, -0.95f, 31, -1.15f, 34, -0.1f, 78, -0.2f, 90, -0.6f) + shake * 0.03f; A[s][1] = sg * kf(t, 0, 0.1f, 24, 0.35f, 31, 0.1f, 34, 0.75f, 78, 0.65f, 90, 0.1f); A[s][3] = kf(t, 0, 0.9f, 24, 1.5f, 34, 0.75f, 78, 0.85f, 90, 0.9f); A[s][5] = aw * 0.9f; }
                    for (int i = 0; i < TAIL; i++) { tailPitch[i] -= (0.05f * Math.max(0, rear) + 0.012f * fire) * (i < 5 ? 1 : 0.6f); tailYaw[i] += 0.05f * Mth.sin(t * 0.35f - i * 0.6f) * (1 - gulp); }
                }
                case SCREECH, ROAR_BLAST -> {
                    float in = kf(t, 0, 0, 10, 1, 16, 1, 40, 1, 44, 0);
                    float shake = Mth.sin(t * 3.1f) * kf(t, 14, 0, 17, 1, 38, 1, 44, 0);
                    headX += kf(t, 0, 0, 10, -0.95f, 16, -0.9f, 40, -0.85f, 44, 0);
                    neckX += kf(t, 0, 0, 10, -0.5f, 40, -0.45f, 44, 0);
                    chestX += kf(t, 0, 0, 10, -0.55f, 40, -0.5f, 44, 0);
                    jawOpen += kf(t, 0, 0.1f, 10, 0.6f, 16, 1.45f, 40, 1.4f, 44, 0.1f);
                    innerExt += kf(t, 0, 0, 12, 0, 17, 6.5f, 40, 6.5f, 44, 0) + shake * 0.8f;
                    headY += shake * 0.07f; headZ += shake * 0.05f; chestZ += shake * 0.03f; bodyY += shake * 0.04f;
                    chestScale = 1 + 0.16f * in;
                    crouch += kf(t, 0, 0, 10, 1.5f, 44, 0);
                    P = Mth.lerp(in * b, P, 0.1f);
                    for (int s = 0; s < 2; s++) {
                        float sg = s == 0 ? 1 : -1;
                        A[s][0] = kf(t, 0, -0.6f, 10, -1.2f, 16, -1.0f, 40, -1.0f, 44, -0.6f);
                        A[s][1] = sg * kf(t, 0, -0.2f, 10, -1.5f, 16, -1.65f, 40, -1.6f, 44, -0.2f) + shake * 0.05f;
                        A[s][2] = sg * kf(t, 0, 0, 10, -0.7f, 40, -0.7f, 44, 0);
                        A[s][3] = kf(t, 0, 0.9f, 10, 0.35f, 40, 0.35f, 44, 0.9f);
                        A[s][4] = shake * 0.2f; A[s][5] = aw;
                    }
                    for (int i = 0; i < TAIL; i++) { tailPitch[i] = -0.07f * i * in; tailYaw[i] += Mth.sin(t * 0.6f - i * 0.5f) * 0.25f * in; }
                    tailBaseX = Mth.lerp(in, tailBaseX, -0.5f);
                }
                case CHARGE -> {
                    float run = kf(t, 8, 0, 11, 1, 44, 1, 49, 0);
                    P = Mth.lerp(run, P, 1.5f);
                    headX += kf(t, 0, 0, 8, 0.55f, 12, 0.75f, 46, 0.7f, 50, 0);
                    neckX += kf(t, 0, 0, 8, 0.4f, 46, 0.4f, 50, 0);
                    crouch += kf(t, 0, 0, 8, 2.5f, 46, 2.5f, 50, 0);
                    jawOpen += kf(t, 0, 0.1f, 8, 1.0f, 12, 1.3f, 46, 1.3f, 50, 0.1f);
                    // pawing: alternate forelegs scrape the ground while winding up
                    float paw = kf(t, 0, 1, 8, 1, 10, 0);
                    for (int s = 0; s < 2; s++) {
                        float ps = Mth.sin(t * 1.9f + s * Mth.PI);
                        A[s][0] = -1.57f + P * 0.0f - 0.5f + ps * 0.7f * paw - (1 - paw) * 0.2f;
                        A[s][3] = 0.7f + Math.max(0, ps) * paw; A[s][1] = 0; A[s][5] = aw * paw;
                    }
                    legSpeed = 1.8f;
                    chestScale = 1 + 0.08f * run;
                }
                case IMPALE -> {
                    float coil = kf(t, 0, 0, 9, 1f, 15, 0.85f, 18, 1.15f, 30, 1.15f, 34, 0.3f);
                    for (int i = 0; i < TAIL; i++) {
                        tailPitch[i] = -(0.12f + 0.05f * i) * kf(t, 0, 0.1f, 9, 1.0f, 15, 1.55f, 18, 1.2f, 30, 1.3f, 32, 0.2f, 34, 0);
                        tailYaw[i] *= (1 - aw);
                    }
                    tailBaseX = -0.5f - 0.5f * coil;
                    chestX += kf(t, 0, 0, 9, -0.4f, 15, 0.4f, 18, 0.1f, 30, 0.1f, 34, 0);
                    headX += kf(t, 0, 0, 9, -0.3f, 15, 0.3f, 18, -0.35f, 30, -0.4f, 32, 0.3f, 34, 0);
                    jawOpen += kf(t, 0, .1f, 9, .8f, 18, 1.3f, 30, 1.3f, 34, .2f);
                    innerExt += kf(t, 0, 0, 18, 0, 20, 7, 30, 7, 33, 0);
                    crouch += kf(t, 0, 0, 9, 2f, 15, -0.5f, 34, 0);
                    for (int s = 0; s < 2; s++) {
                        float sg = s == 0 ? 1 : -1;
                        A[s][0] = kf(t, 0, -0.6f, 9, -1.7f, 15, -2.1f, 30, -2.4f, 34, -0.6f); A[s][3] = 0.5f;
                        A[s][1] = sg * kf(t, 0, -.2f, 9, -.9f, 30, -1.1f, 34, -.2f); A[s][2] = sg * -0.4f * aw; A[s][5] = aw;
                    }
                }
                case SLAM, SEISMIC, TELE_SMASH, QUICKSAND, ICE_SMASH -> {
                    float up = kf(t, 0, 0, 11, 1, 13, 0.8f, 14, 0, 30, 0);
                    float rear = kf(t, 0, 0, 11, 1, 13, 1, 15, 0, 24, 0);
                    P = Mth.lerp(rear * 0.9f, P, 0.08f);
                    for (int s = 0; s < 2; s++) {
                        float sg = s == 0 ? 1 : -1;
                        A[s][0] = kf(t, 0, -0.6f, 11, -3.0f, 14, -0.85f, 17, -0.95f, 30, -0.6f);
                        A[s][1] = sg * kf(t, 0, -0.2f, 11, 0.1f, 14, 0.15f, 17, 0.1f, 30, -0.2f);
                        A[s][2] = sg * kf(t, 0, 0, 11, -0.35f, 14, 0, 30, 0);
                        A[s][3] = kf(t, 0, 0.9f, 11, 0.3f, 14, 0.1f, 17, 0.3f, 30, 0.9f);
                        A[s][4] = kf(t, 0, .3f, 11, -.4f, 14, .9f, 30, .3f);
                        A[s][5] = aw;
                    }
                    chestX += kf(t, 0, 0, 11, -0.45f, 14, 0.75f, 17, 0.55f, 30, 0);
                    headX += kf(t, 0, 0, 11, -0.6f, 14, 0.7f, 30, 0);
                    neckX += kf(t, 0, 0, 11, -0.3f, 14, 0.4f, 30, 0);
                    jawOpen += kf(t, 0, .1f, 11, 1.3f, 14, 1.0f, 22, .3f, 30, .1f);
                    hipZ += kf(t, 0, 0, 11, 2f, 14, -2.5f, 30, 0);
                    crouch += kf(t, 0, 0, 11, -0.5f, 14, 3.5f, 20, 2f, 30, 0);
                    float quake = Mth.sin(t * 4f) * kf(t, 14, 1, 22, 0);
                    bodyX += quake * 0.04f; chestZ += quake * 0.03f;
                    for (int i = 0; i < TAIL; i++) { tailPitch[i] = kf(t, 0, tailPitch[i], 11, -0.06f * i, 14, 0.05f, 30, tailPitch[i]); }
                }
                case LAY -> {
                    float sq = kf(t, 0, 0, 12, 1, 58, 1, 70, 0);
                    float pulse = Mth.sin(t * 0.55f) * kf(t, 12, 0, 20, 1, 50, 1, 60, 0);
                    crouch += 3.5f * sq + pulse * 0.6f;
                    P = Mth.lerp(sq, P, 0.2f);
                    hipZ += 1.5f * sq;
                    chestX += -0.3f * sq + pulse * 0.03f;
                    headX += -0.5f * sq + Mth.sin(t * 0.3f) * 0.05f * sq;
                    jawOpen += 0.5f * sq + pulse * 0.2f;
                    chestScale = 1 + 0.04f * pulse;
                    for (int i = 0; i < TAIL; i++) { tailPitch[i] = -0.18f * sq - 0.02f * i; tailYaw[i] *= (1 - sq); }
                    tailBaseX = -0.9f * sq + tailBaseX * (1 - sq);
                    for (int s = 0; s < 2; s++) { float sg = s == 0 ? 1 : -1; A[s][0] = -0.9f; A[s][1] = sg * 0.1f; A[s][3] = 1.8f; A[s][5] = aw * 0.9f; }
                    float tw = kf(t, 30, 0, 35, 1, 45, 0);
                    hips.zScale = 1 + 0.12f * tw; hips.yScale = 1 + 0.12f * tw;
                }
                case DROP_STRIKE -> {
                    hRoll = kf(t, 0, Mth.PI, 9, 0);
                    crouch += kf(t, 0, 0, 9, -1f, 12, 4f, 20, 1.5f, 30, 0); chestX += kf(t, 0, 0, 9, -0.2f, 12, 0.6f, 30, 0); headX += kf(t, 0, 0, 10, -0.3f, 13, 0.5f, 30, 0);
                    jawOpen += kf(t, 0, 0.3f, 8, 1.4f, 14, 0.4f, 30, 0.1f); innerExt += kf(t, 6, 0, 10, 6, 16, 0);
                    for (int s = 0; s < 2; s++) {
                        float sg = s == 0 ? 1 : -1;
                        A[s][0] = kf(t, 0, -2.9f, 8, -2.2f, 12, -1.0f, 20, -0.9f, 30, -0.6f); A[s][1] = sg * kf(t, 0, -0.15f, 8, -1.0f, 12, 0.2f, 30, -0.2f); A[s][3] = kf(t, 0, 0.2f, 8, 0.3f, 12, 0.9f, 30, 0.9f); A[s][5] = aw;
                    }
                    legOv[0] = kf(t, 0, 0, 6, 1, 10, 1, 12, 0); legOv[1] = 3f; legOv[2] = 6f;
                }
                case BLADE_FLURRY -> {
                    float w8 = t * 0.785f;
                    rootSpin = kf(t, 0, 0, 5, 0.3f, 8, 0.9f, 30, 6.28f, 34, 6.28f);
                    for (int s = 0; s < 2; s++) {
                        float sg = s == 0 ? 1 : -1, ps = Mth.sin(w8 - s * Mth.PI), pc = Mth.cos(w8 - s * Mth.PI);
                        A[s][0] = -1.35f + 0.85f * ps; A[s][1] = sg * (0.5f + 0.9f * pc); A[s][2] = sg * 0.6f * ps; A[s][3] = 0.35f; A[s][4] = 0.4f * ps; A[s][5] = aw;
                    }
                    chestY += 0.5f * Mth.sin(w8) * aw; headY -= 0.4f * Mth.sin(w8) * aw; crouch += 1.4f * aw; jawOpen += 0.9f * aw;
                    for (int i = 0; i < TAIL; i++) tailYaw[i] += Mth.sin(t * 0.9f - i * 0.6f) * 0.5f * aw;
                }
                case FRENZY -> {
                    float w4 = t * 1.57f, bite = Math.max(0, Mth.sin(w4 * 0.5f)) * aw;
                    for (int s = 0; s < 2; s++) {
                        float sg = s == 0 ? 1 : -1, sw = Mth.sin(w4 - s * Mth.PI);
                        A[s][0] = -1.6f + 0.8f * sw; A[s][1] = sg * (0.1f + 0.8f * Mth.cos(w4 - s * Mth.PI)); A[s][2] = sg * 0.4f * sw; A[s][3] = 0.4f + 0.3f * sw; A[s][5] = aw;
                    }
                    headX += 0.5f * bite - 0.2f * aw; neckX += 0.4f * bite; chestX += 0.3f * bite; jawOpen += 1.0f * bite + 0.2f * aw; innerExt += 7 * Math.max(0, Mth.sin(w4 * 0.5f + 0.5f)) * aw;
                    crouch += (1.5f + Mth.sin(w4 * 0.5f) * 0.8f) * aw; chestY += 0.4f * Mth.sin(w4) * aw; headY += 0.3f * Mth.cos(w4) * aw;
                    for (int i = 0; i < TAIL; i++) tailYaw[i] += Mth.sin(t * 0.8f - i * 0.5f) * 0.4f * aw;
                }
                case HORN_TOSS -> {
                    headX += kf(t, 0, 0, 6, 0.95f, 12, 1.0f, 17, -0.9f, 24, -0.3f, 30, 0);
                    neckX += kf(t, 0, 0, 6, 0.6f, 12, 0.7f, 17, -0.7f, 30, 0);
                    chestX += kf(t, 0, 0, 6, 0.35f, 12, 0.4f, 17, -0.5f, 30, 0);
                    crouch += kf(t, 0, 0, 6, 3f, 13, 3.5f, 17, -0.5f, 30, 0);
                    hipZ += kf(t, 0, 0, 6, 1.5f, 13, -1f, 30, 0);
                    jawOpen += 0.1f;
                    for (int s = 0; s < 2; s++) { float sg = s == 0 ? 1 : -1; A[s][0] = kf(t, 0, -0.6f, 6, -0.9f, 17, -1.8f, 30, -0.6f); A[s][1] = sg * kf(t, 0, -0.2f, 6, -0.7f, 17, -0.9f, 30, -0.2f); A[s][3] = 0.9f; A[s][5] = aw * 0.8f; }
                    for (int i = 0; i < TAIL; i++) tailPitch[i] = -0.08f * i * aw;
                }
                case STOMP -> {
                    float rise = kf(t, 0, 0, 10, 1, 15, 1, 17, 0);
                    P = Mth.lerp(rise * 0.8f, P, 0.05f);
                    crouch += kf(t, 0, 0, 6, -0.5f, 12, -3.5f, 15, -3f, 17, 4.5f, 22, 3f, 38, 0);
                    chestX += kf(t, 0, 0, 12, -0.55f, 15, -0.5f, 17, 0.7f, 24, 0.3f, 38, 0);
                    headX += kf(t, 0, 0, 12, -0.8f, 15, -0.8f, 17, 0.6f, 38, 0);
                    jawOpen += kf(t, 0, 0.1f, 8, 1.2f, 15, 1.45f, 17, 0.3f, 38, 0.1f);
                    for (int s = 0; s < 2; s++) {
                        float sg = s == 0 ? 1 : -1;
                        A[s][0] = kf(t, 0, -0.6f, 12, -2.9f, 15, -2.9f, 17, -0.7f, 38, -0.6f); A[s][1] = sg * kf(t, 0, -0.2f, 12, -0.9f, 15, -0.9f, 17, -0.1f, 38, -0.2f);
                        A[s][2] = sg * kf(t, 0, 0, 12, -0.5f, 17, 0, 38, 0); A[s][3] = kf(t, 0, 0.9f, 12, 0.3f, 17, 0.2f, 38, 0.9f); A[s][5] = aw;
                    }
                    float qk = Mth.sin(t * 5f) * kf(t, 17, 1, 30, 0); bodyX += qk * 0.05f; chestZ += qk * 0.04f;
                    for (int i = 0; i < TAIL; i++) tailPitch[i] = kf(t, 0, tailPitch[i], 12, -0.07f * i, 17, 0.04f, 38, tailPitch[i]);
                }
                case GRAB_SLAM, HURL -> {
                    for (int s = 0; s < 2; s++) {
                        float sg = s == 0 ? 1 : -1;
                        A[s][0] = kf(t, 0, -0.6f, 5, -1.7f, 8, -1.65f, 14, -2.9f, 28, -3.0f, 30, -0.9f, 33, -0.9f, 40, -2.9f, 44, -3.0f, 46, -0.8f, 50, -1.5f, 58, -0.6f);
                        A[s][1] = sg * kf(t, 0, -0.2f, 8, -0.4f, 14, 0.1f, 44, 0.1f, 46, -0.2f, 58, -0.2f); A[s][2] = sg * kf(t, 0, 0, 14, -0.2f, 58, 0);
                        A[s][3] = kf(t, 0, 0.9f, 8, 0.15f, 14, 0.4f, 28, 0.3f, 30, 0.15f, 40, 0.4f, 46, 0.2f, 58, 0.9f); A[s][4] = 0.3f; A[s][5] = aw;
                    }
                    chestX += kf(t, 0, 0, 8, 0.2f, 14, -0.45f, 28, -0.5f, 30, 0.8f, 33, 0.6f, 40, -0.5f, 44, -0.5f, 46, 0.85f, 52, 0.2f, 58, 0);
                    headX += kf(t, 0, 0, 14, -0.4f, 28, -0.5f, 30, 0.7f, 40, -0.5f, 46, 0.7f, 58, 0);
                    jawOpen += kf(t, 0, 0.1f, 8, 1f, 14, 1.3f, 30, 0.5f, 40, 1.3f, 46, 0.5f, 58, 0.1f);
                    crouch += kf(t, 0, 0, 8, 1f, 28, -0.5f, 30, 3.5f, 34, 1.5f, 44, -0.5f, 46, 4f, 52, 1f, 58, 0);
                    for (int i = 0; i < TAIL; i++) tailPitch[i] -= 0.04f * i * aw;
                }
                case SHADOW_STRIKE -> {
                    crouch += kf(t, 0, 0, 5, 5.5f, 12, 5.5f, 13, -0.5f, 18, 2f, 28, 0);
                    P = Mth.lerp(kf(t, 2, 0, 6, 1, 12, 1, 15, 0), P, 1.45f);
                    chestX += kf(t, 0, 0, 6, 0.3f, 12, 0.3f, 14, -0.3f, 28, 0); headX += kf(t, 0, 0, 6, 0.4f, 12, 0.4f, 14, -0.5f, 28, 0);
                    for (int s = 0; s < 2; s++) {
                        float sg = s == 0 ? 1 : -1, d = s * 2;
                        A[s][0] = kf(t - d, 0, -0.6f, 6, -0.2f, 12, 0.3f, 14, -2.2f, 17, -1.3f, 28, -0.6f); A[s][1] = sg * kf(t - d, 0, -0.2f, 12, -0.9f, 14, 1.0f, 17, 0.7f, 28, -0.2f); A[s][3] = 0.6f; A[s][5] = aw;
                    }
                    jawOpen += kf(t, 0, 0, 12, 0, 14, 1.2f, 20, 0.2f, 28, 0);
                    for (int i = 0; i < TAIL; i++) tailPitch[i] = kf(t, 0, tailPitch[i], 6, -0.12f * i, 12, -0.12f * i, 14, 0.03f * i, 28, tailPitch[i]);
                }
                case IMPREGNATE -> {
                    for (int s = 0; s < 2; s++) {
                        float sg = s == 0 ? 1 : -1;
                        A[s][0] = kf(t, 0, -0.6f, 5, -1.75f, 8, -1.65f, 12, -1.6f, 20, -1.9f, 56, -1.9f, 60, -1.0f, 64, -0.6f); A[s][1] = sg * kf(t, 0, -0.2f, 8, -0.45f, 20, 0.4f, 56, 0.4f, 64, -0.2f);
                        A[s][3] = kf(t, 0, 0.9f, 8, 0.15f, 20, 1.2f, 56, 1.2f, 64, 0.9f); A[s][5] = aw;
                    }
                    chestX += kf(t, 0, 0, 8, 0.2f, 20, 0.45f, 52, 0.4f, 64, 0); headX += kf(t, 0, 0, 20, 0.5f, 52, 0.5f, 64, 0);
                    jawOpen += kf(t, 0, 0.1f, 8, 1.0f, 28, 1.3f, 52, 1.2f, 64, 0.1f); innerExt += kf(t, 28, 0, 34, 9, 40, 9, 46, 0);
                    crouch += kf(t, 0, 0, 8, 1.2f, 56, 1.2f, 64, 0);
                    float tl = kf(t, 0, 0, 14, 0, 26, 1, 34, 1.15f, 46, 1, 56, 0, 64, 0);       // tail curls forward under the body
                    tailBaseX = Mth.lerp(tl, tailBaseX, 1.25f);
                    for (int i = 0; i < TAIL; i++) { tailPitch[i] = Mth.lerp(tl, tailPitch[i], 0.22f); tailYaw[i] *= (1 - tl); }
                }
                case DEATH_ROLL -> {
                    hRoll = kf(t, 8, 0, 50, 18.85f);
                    float rl = kf(t, 8, 0, 12, 1, 48, 1, 52, 0);
                    jawOpen += 1.2f * aw; crouch += 1.2f * aw; headZ += Mth.sin(t * 1.5f) * 0.2f * rl; headY += Mth.sin(t * 1.8f) * 0.4f * rl;
                    for (int s = 0; s < 2; s++) { A[s][0] = kf(t, 0, -0.6f, 6, -1.7f, 10, -1.0f, 50, -1.0f, 56, -0.6f); A[s][1] = (s == 0 ? 1 : -1) * 0.5f; A[s][3] = 1.3f; A[s][5] = aw; }
                    for (int i = 0; i < TAIL; i++) tailYaw[i] += Mth.sin(t * 0.9f - i * 0.5f) * 0.8f * rl;
                }
                case LEAP_SLASH -> {
                    float air = kf(t, 7, 0, 9, 1, 22, 1, 25, 0);
                    flip = kf(t, 8, 0, 21, 6.28f); legOv[0] = air; legOv[1] = 2f; legOv[2] = 7f;
                    crouch += kf(t, 0, 0, 6, 4f, 8, -1f, 22, -1f, 25, 3f, 30, 0);
                    jawOpen += kf(t, 0, 0.1f, 8, 1.0f, 20, 1.0f, 26, 0.1f);
                    for (int s = 0; s < 2; s++) {
                        float sg = s == 0 ? 1 : -1;
                        A[s][0] = kf(t, 0, -0.6f, 6, 0.3f, 8, -2.3f, 13, -2.3f, 15, -0.9f, 26, -0.6f); A[s][1] = sg * kf(t, 0, -0.2f, 6, -0.6f, 8, -1.4f, 12, -1.4f, 15, 0.9f, 26, -0.2f);
                        A[s][3] = 0.4f; A[s][5] = aw;
                    }
                }
                case FLAIL -> {
                    float ww = t * 0.8f;
                    for (int s = 0; s < 2; s++) {
                        float sg = s == 0 ? 1 : -1;
                        A[s][0] = ww * (s == 0 ? 1 : -0.8f) - 1.0f; A[s][1] = sg * (0.3f + 0.5f * Mth.sin(ww * 1.3f + s)); A[s][2] = sg * 0.8f * Mth.sin(ww + s);
                        A[s][3] = 0.3f + 0.4f * Mth.sin(ww * 2); A[s][5] = aw;
                    }
                    headY += 0.8f * Mth.sin(t * 1.1f) * aw; headX += 0.3f * Mth.sin(t * 1.7f) * aw; chestY += 0.6f * Mth.sin(t * 0.9f) * aw; chestX += 0.2f * Mth.sin(t * 1.3f) * aw;
                    crouch += (1.0f + 0.8f * Mth.sin(t * 1.5f)) * aw; jawOpen += 1.2f * aw;
                    for (int i = 0; i < TAIL; i++) tailYaw[i] += Mth.sin(t * 1.2f - i * 0.5f) * 0.7f * aw;
                }
                case SPORE, SHELL_GUARD -> {
                    float sw = kf(t, 0, 0, 18, 1, 20, 1.15f, 26, 0.1f, 44, 0);
                    chestScale = 1 + 0.4f * sw; neckScale = 1 + 0.2f * sw;
                    headX += kf(t, 0, 0, 16, -0.8f, 20, -0.9f, 26, 0.2f, 44, 0); chestX += kf(t, 0, 0, 16, -0.4f, 20, -0.45f, 26, 0.1f, 44, 0);
                    jawOpen += kf(t, 0, 0.1f, 16, 1.2f, 26, 1.3f, 34, 0.2f, 44, 0.1f); crouch += kf(t, 0, 0, 18, 1.2f, 20, -0.5f, 30, 0.5f, 44, 0);
                    chestZ += Mth.sin(t * 3) * 0.04f * kf(t, 8, 0, 18, 1, 20, 0);
                    for (int s = 0; s < 2; s++) { float sg = s == 0 ? 1 : -1; A[s][0] = -0.9f; A[s][1] = sg * (-0.2f - 0.9f * sw); A[s][2] = sg * -0.5f * sw; A[s][3] = 0.5f; A[s][5] = aw * Math.min(1, sw * 2); }
                }
                case LOB, THROW_BLOCK, WITHER_BOMB -> {
                    headX += kf(t, 0, 0, 9, -1.0f, 12, -0.9f, 14, 0.7f, 22, 0.2f, 30, 0); neckX += kf(t, 0, 0, 9, -0.6f, 13, 0.5f, 30, 0);
                    neckScale = 1 + 0.5f * kf(t, 0, 0, 9, 1, 13, 0, 22, 0); chestX += kf(t, 0, 0, 9, -0.6f, 14, 0.4f, 30, 0);
                    jawOpen += kf(t, 0, 0.1f, 8, 0.7f, 13, 1.4f, 18, 0.3f, 30, 0.1f); crouch += kf(t, 0, 0, 9, -0.5f, 14, 2f, 30, 0);
                    A[0][0] = kf(t, 0, -0.6f, 9, -2.8f, 14, -0.4f, 30, -0.6f); A[0][1] = 0.4f; A[0][3] = 0.5f; A[0][5] = aw;
                    A[1][0] = -1.0f; A[1][1] = -0.4f; A[1][3] = 1.2f; A[1][5] = aw * 0.8f;
                }
                case VOLLEY, FIREARM, BONE_BARRAGE, FIRE_VOLLEY, SHULKER_STORM, ICICLE_VOLLEY -> {
                    float v = Math.max(0, Mth.sin((t - 8f) * 1.25f)) * kf(t, 8, 0, 9, 1, 25, 1, 27, 0);
                    headX += -0.5f * v - 0.2f * aw; jawOpen += 0.1f + 1.3f * v; neckScale = 1 + 0.35f * v; chestScale = 1 + 0.07f * v; chestX += -0.2f * v; crouch += 1.2f * aw;
                    for (int s = 0; s < 2; s++) { A[s][0] = -1.0f; A[s][1] = (s == 0 ? 1 : -1) * 0.4f; A[s][3] = 1.2f; A[s][5] = aw * 0.8f; }
                }
                case VOMIT, GUST -> {
                    float up = kf(t, 0, 0, 8, 1, 36, 1, 42, 0), pulse = Mth.sin(t * 0.9f) * kf(t, 10, 0, 14, 1, 34, 1, 38, 0);
                    headX += -1.1f * up; neckX += -0.5f * up; chestX += -0.5f * up + pulse * 0.05f; jawOpen += 0.1f + 1.4f * up; innerExt += 4 * up;
                    chestScale = 1 + 0.12f * pulse; neckScale = 1 + 0.4f * up + 0.2f * pulse; crouch += 1.2f * up;
                    for (int s = 0; s < 2; s++) { A[s][0] = -0.9f; A[s][1] = (s == 0 ? 1 : -1) * 0.6f; A[s][3] = 0.8f; A[s][5] = aw * 0.8f; }
                }
                case DETONATE, BLAST_CHARGE -> {
                    float sw = kf(t, 0, 0, 34, 1, 36, 1), shake = Mth.sin(t * 2.9f) * sw * sw;
                    chestScale = 1 + 0.9f * sw; neckScale = 1 + 0.4f * sw; bodyY += shake * 0.12f; chestZ += shake * 0.08f; headZ += shake * 0.2f; jawOpen += 0.1f + 1.4f * sw;
                    crouch += 1.5f * sw + shake * 0.6f; innerExt += 3 * sw;
                    for (int s = 0; s < 2; s++) { A[s][0] = -1.0f + shake * 0.5f; A[s][1] = (s == 0 ? 1 : -1) * 0.7f; A[s][3] = 0.5f; A[s][5] = aw; }
                }
                case SUMMON, CLONE_SPLIT -> {
                    float up = kf(t, 0, 0, 10, 1, 50, 1, 58, 0);
                    P = Mth.lerp(up * b, P, 0.1f);
                    chestX += -0.55f * up; headX += -0.9f * up; neckX += -0.5f * up; jawOpen += 0.1f + 1.4f * up * (0.6f + 0.4f * Mth.sin(t * 0.9f)); innerExt += 5 * up;
                    crouch += 1.5f * up * Math.max(0, Mth.sin(t * 0.55f)); chestScale = 1 + 0.1f * up * Math.max(0, Mth.sin(t * 0.55f));
                    for (int s = 0; s < 2; s++) {
                        float sg = s == 0 ? 1 : -1;
                        A[s][0] = kf(t, 0, -0.6f, 10, -1.5f, 50, -1.5f, 58, -0.6f); A[s][1] = sg * (kf(t, 0, -0.2f, 10, -1.7f, 50, -1.7f, 58, -0.2f) + Mth.sin(t * 0.4f) * 0.15f * up);
                        A[s][2] = sg * -0.9f * up; A[s][3] = 0.3f; A[s][5] = aw;
                    }
                    for (int i = 0; i < TAIL; i++) { tailPitch[i] = -0.09f * i * up + Mth.sin(t * 1.2f - i) * 0.05f * up; tailYaw[i] *= (1 - up); }
                }
                case FACE_TOSS, MINION_BURST -> {
                    chestScale = 1 + 0.15f * kf(t, 0, 0, 8, 1, 24, 1, 30, 0);
                    chestX += kf(t, 0, 0, 11, -0.55f, 14, 0.5f, 19, -0.55f, 22, 0.5f, 32, 0); headX += kf(t, 0, 0, 11, -0.3f, 14, 0.4f, 19, -0.3f, 22, 0.4f, 32, 0);
                    jawOpen += kf(t, 0, 0.1f, 11, 1f, 14, 0.4f, 19, 1f, 22, 0.4f, 32, 0.1f); crouch += kf(t, 0, 0, 8, 1.5f, 24, 1.5f, 32, 0);
                    for (int s = 0; s < 2; s++) {
                        float sg = s == 0 ? 1 : -1;
                        A[s][0] = kf(t, 0, -0.6f, 5, -1.9f, 11, -3.0f, 14, -0.5f, 17, -1.7f, 19, -3.0f, 22, -0.5f, 32, -0.6f); A[s][1] = sg * 0.3f; A[s][3] = 0.4f; A[s][5] = aw;
                    }
                }
                case WEB, THORN_PATCH -> {
                    headX += kf(t, 0, 0, 8, -0.5f, 11, 0.5f, 18, 0, 26, 0); neckScale = 1 + 0.4f * kf(t, 0, 0, 8, 1, 11, 0, 26, 0); jawOpen += kf(t, 0, 0.1f, 7, 0.9f, 12, 1.2f, 26, 0.1f);
                    float rl = kf(t, 10, 0, 12, 1, 24, 1, 26, 0); a2w = aw;
                    for (int s = 0; s < 2; s++) {
                        float rs = Mth.sin((t - 11) * 0.9f - s * Mth.PI);
                        A[s][0] = -1.6f + 0.9f * rs * rl; A[s][1] = (s == 0 ? 1 : -1) * 0.3f; A[s][3] = 0.8f; A[s][5] = aw; a2p[s] = -1.2f + 0.8f * rs * rl;
                    }
                    crouch += 1.5f * aw;
                }
                case MULTI_STAB -> {
                    a2w = aw;
                    for (int s = 0; s < 2; s++) {
                        float sg = s == 0 ? 1 : -1, st0 = Math.max(0, Mth.sin((t - 6) * 1.05f - s * Mth.PI)) * kf(t, 6, 0, 8, 1, 26, 1, 30, 0);
                        float st2 = Math.max(0, Mth.sin((t - 6) * 1.05f - s * Mth.PI + 1.57f)) * kf(t, 6, 0, 8, 1, 26, 1, 30, 0);
                        A[s][0] = -1.0f - 0.7f * st0; A[s][1] = sg * (0.3f - 0.3f * st0); A[s][3] = 1.2f - 1.0f * st0; A[s][5] = aw; a2p[s] = -0.7f - 0.9f * st2;
                    }
                    chestX += 0.1f * Mth.sin(t * 1.05f) * aw; crouch += aw; jawOpen += 0.6f * aw;
                }
                case EXECUTE -> {                                                          // knees and claws on the prey, lips peel back, the jaw opens by degrees, one thrust
                    float on = kf(t, 5, 0, 12, 1, 62, 1, 70, 0), near = kf(t, 14, 0, 34, 1, 50, 0.7f, 54, 1.25f, 60, 0.6f, 66, 0), shiver = Mth.sin(t * 2.6f) * kf(t, 20, 0, 34, 1, 52, 1, 54, 0);
                    P = Mth.lerp(on, P, 1.18f); crouch += 3.2f * on; hipZ -= kf(t, 0, 0, 5, 1.2f, 10, -3f, 62, -2f, 76, 0);
                    chestX += -0.12f * on + kf(t, 0, 0, 6, -0.4f, 10, 0.25f, 50, 0, 52, -0.22f, 54, 0.3f, 60, 0, 66, -0.5f, 76, 0); neckX += 0.3f * near + kf(t, 48, 0, 52, -0.35f, 54, 0.3f, 60, 0, 66, -0.4f, 76, 0); headX += 0.42f * near + kf(t, 62, 0, 67, -0.6f, 72, -0.4f, 76, 0);
                    headZ += 0.3f * Mth.sin(t * 0.16f) * kf(t, 14, 0, 20, 1, 44, 0.6f, 50, 0) + shiver * 0.02f; headY += shiver * 0.02f;
                    jawOpen += kf(t, 0, 0.3f, 8, 1.0f, 16, 0.15f, 24, 0.2f, 48, 1.35f, 53, 1.45f, 56, 0.9f, 62, 0.2f, 67, 1.3f, 76, 0.1f); innerExt += kf(t, 30, 0, 46, 2.6f, 51, 0.4f, 53.5f, 0.2f, 54.5f, 9f, 57, 8.6f, 61, 0);
                    for (int s = 0; s < 2; s++) { float sg = s == 0 ? 1 : -1; A[s][0] = kf(t, 0, -0.8f, 6, -2.2f, 10, -0.95f, 62, -0.9f, 76, -0.6f); A[s][1] = sg * kf(t, 0, -0.2f, 6, -0.7f, 10, -0.15f, 76, -0.2f); A[s][3] = kf(t, 0, 0.9f, 6, 1.2f, 10, 0.25f, 62, 0.3f, 76, 0.9f); A[s][4] = kf(t, 0, 0.3f, 10, -0.5f, 62, -0.5f, 76, 0.3f); A[s][5] = aw; }
                    for (int i = 0; i < TAIL; i++) { tailPitch[i] -= (0.05f + 0.05f * i) * on; tailYaw[i] += 0.12f * Mth.sin(t * 0.2f - i * 0.6f) * on; }
                }
                case DRAG_UNDER, ABDUCT -> {                                               // both claws sunk in; the abductor runs with one arm trailing its catch behind
                    boolean haul = at == Attack.ABDUCT; float in = kf(t, 0, 0, 5, 1, 8, 1, 14, 0), lug = kf(t, 8, 0, 16, 1, dur - 4, 1, dur, 0);
                    jawOpen += 0.8f * in + 0.25f * lug; chestX += 0.2f * in; hipZ -= 1.6f * in;
                    for (int s = 0; s < 2; s++) { float sg = s == 0 ? 1 : -1; A[s][0] = Mth.lerp(in, haul ? 1.15f : -1.35f + 0.25f * Mth.sin(t * 0.7f + s * 2), -1.8f); A[s][1] = sg * (haul ? Mth.lerp(in, -0.3f, -0.4f) : 0.25f); A[s][3] = Mth.lerp(in, haul ? 0.25f : 0.8f, 0.2f); A[s][4] = -0.4f; A[s][5] = haul && s == 0 ? aw * in : aw; }
                    if (haul) { chestY += -0.22f * lug; headY += 0.2f * lug; crouch += 0.8f * lug; } else { headZ += 0.3f * Mth.sin(t * 0.8f) * lug; bodyY += 0.2f * Mth.sin(t * 0.8f) * lug; }
                }
                case ACID_GASH -> {                                                        // raises one forearm, rakes it open, flings the blood
                    float up = kf(t, 0, 0, 10, 1, 19, 1, 22, 0), out = kf(t, 19, 0, 22, 1, 32, 0.9f, 44, 0), rake = kf(t, 10, 0, 13, 1, 18, -0.6f, 22, 0);
                    chestY += -0.25f * up + 0.7f * out; chestX += 0.2f * up - 0.25f * out; neckX += 0.2f * up - 0.3f * out; headX += 0.25f * up - 0.55f * out; headY -= 0.25f * up; jawOpen += 0.3f * up + 1.3f * out; crouch += 1.5f * up + 0.6f * out;
                    A[0][0] = kf(t, 0, -0.6f, 10, -1.45f, 19, -1.4f, 22, -1.7f, 32, -1.6f, 44, -0.6f); A[0][1] = kf(t, 0, -0.2f, 10, 0.7f, 19, 0.7f, 23, -1.3f, 32, -1.1f, 44, -0.2f); A[0][3] = kf(t, 0, 0.9f, 10, 1.7f, 19, 1.7f, 22, 0.1f, 32, 0.2f, 44, 0.9f); A[0][4] = 0.2f; A[0][5] = aw;
                    A[1][0] = -1.3f + 0.35f * rake; A[1][1] = kf(t, 0, 0.2f, 10, -0.85f, 18, -0.6f, 24, 0.7f, 44, 0.2f); A[1][3] = 1.6f - 0.5f * rake; A[1][4] = 0.5f; A[1][5] = aw;
                    for (int i = 0; i < TAIL; i++) tailPitch[i] -= 0.05f * i * out;
                }
                case DIVE -> {                                                             // rears back on the wings, stoops, talons forward, then hauls the catch up
                    float rear = kf(t, 0, 0, 9, 1, 13, 0), stoop = kf(t, 11, 0, 15, 1, 40, 1, 46, 0), grip = kf(t, 40, 0, 46, 1, 64, 1, 68, 0);
                    P = Mth.lerp(rear, Mth.lerp(stoop, P, 1.55f), 0.5f); chestX += -0.25f * rear; headX += -0.3f * rear + 0.2f * grip; jawOpen += 0.5f * rear + 1.2f * stoop + 0.2f * grip; legOv[0] = 1; legOv[1] = Mth.lerp(grip, Mth.lerp(rear, 9, -4), -0.5f); legOv[2] = Mth.lerp(grip, 10, 14);
                    for (int s = 0; s < 2; s++) { float sg = s == 0 ? 1 : -1; A[s][0] = kf(t, 0, -0.35f, 9, -1.4f, 15, -0.5f, 28, -1.9f, 44, -1.0f, 64, -0.6f, 70, -0.35f); A[s][1] = sg * kf(t, 0, -0.2f, 9, -0.9f, 28, -0.3f, 46, 0.25f, 68, -0.7f, 80, -0.2f); A[s][3] = kf(t, 0, 1.7f, 9, 1.0f, 15, 1.5f, 28, 0.2f, 46, 0.7f, 68, 0.3f, 80, 1.7f); A[s][4] = 0.1f; A[s][5] = aw; }
                }
                case WALL_KICK -> {                                                        // two bounds up, a beat clinging sideways, then off
                    float on = kf(t, 0, 0, 4, 1, 9, 1, 10, 0.8f);
                    hRoll += -wallSide * 0.85f * on; crouch += 4.5f * on; chestX += 0.25f * on; jawOpen += 0.6f * on; headZ += wallSide * 0.5f * on;
                    for (int s = 0; s < 2; s++) { float sg = s == 0 ? 1 : -1; A[s][0] = -1.6f; A[s][1] = sg * -0.6f; A[s][3] = 1.1f; A[s][4] = -0.3f; A[s][5] = aw; }
                    for (int i = 0; i < TAIL; i++) tailPitch[i] -= 0.05f * i * on;
                }
                case CREST_RAM -> {
                    headX += kf(t, 0, 0, 5, -0.7f, 8, -0.8f, 11, 0.55f, 18, 0.3f, 26, 0); neckX += kf(t, 0, 0, 8, -0.5f, 11, 0.5f, 26, 0);
                    chestX += kf(t, 0, 0, 8, -0.35f, 11, 0.5f, 18, 0.2f, 26, 0); crouch += kf(t, 0, 0, 8, 2f, 11, -0.3f, 26, 0); hipZ += kf(t, 0, 0, 8, 1.6f, 11, -2.2f, 26, 0);
                    for (int s = 0; s < 2; s++) { float sg = s == 0 ? 1 : -1; A[s][0] = kf(t, 0, -0.6f, 8, -0.8f, 26, -0.6f); A[s][1] = sg * kf(t, 0, -0.2f, 8, -0.7f, 11, -0.4f, 26, -0.2f); A[s][3] = 0.9f; A[s][5] = aw * 0.8f; }
                }
                default -> {}
            }
            // footwork: the lead foot lifts and steps into the strike, the rear foot pushes off (skipped for leaps / rolls / flips that pose the legs themselves)
            if (legOv[0] < 0.01f && at != Attack.POUNCE && at != Attack.LEAP_SLASH && at != Attack.DEATH_ROLL && at != Attack.DROP_STRIKE && at != Attack.SHADOW_STRIKE) {
                int lead = at == Attack.CLAW_R || ((at == Attack.DOUBLE_CLAW || at == Attack.FRENZY || at == Attack.BLADE_FLURRY) && Mth.sin(t * 0.4f) > 0) ? 1 : 0;
                float lift = kf(t, Math.max(0, hit - 7), 0, hit - 3, 1, hit, 0), plant = kf(t, Math.max(0, hit - 3), 0, hit, 1, hit + 10, 0.7f, dur, 0);
                stepTz[lead] = -3.2f * plant; stepLift[lead] = 2.4f * lift * aw;
                stepTz[1 - lead] = 1.6f * plant;
            }
            // secondary motion for every attack: tail counter-swings against the torso twist, head lags behind, body lunges into the impact
            {
                float imp2 = kf(t, Math.max(0, hit - 2), 0, hit, 1, hit + 5, 0);
                for (int i = 0; i < TAIL; i++) tailYaw[i] -= chestY * 0.5f * (1 + i * 0.15f) * aw;
                headY -= chestY * 0.35f * aw; neckY -= chestY * 0.2f * aw;
                hipZ -= imp2 * 0.8f; chestX += imp2 * 0.08f; headX += imp2 * 0.05f;
            }
            // heavy bodies: impact squash, quake
            if (wt > 1.2f) {
                float imp = kf(t, Math.max(0, hit - 1), 0, hit, 1, hit + 8, 0);
                crouch += imp * (wt - 1) * 1.6f; chestX += imp * 0.12f * (wt - 1); bodyX += Mth.sin(t * 4.5f) * imp * 0.05f * (wt - 1);
            }
        }
        // temper: twitchy, hunched idle
        headY += Mth.sin(age * 0.8f) * 0.07f * fer * (1 - aw); jawOpen += fer * 0.07f * (1 - aw); crouch += 0.5f * fer * (1 - aw);
        if (false) {
            switch (at) {
                default -> {}
            }
        }

        // ---------- apply stance/pose to parts
        float hAct = H - crouch;
        hAct = Mth.lerp(hg, hAct, 4.5f);
        hAct = Mth.lerp(cl, hAct, 12f);
        hAct = Mth.lerp(low, hAct, 4.3f);
        if (kick) hRoll += -wallSide * 0.85f * kf(t, 14, 1, 17, 0) * (at == Attack.POUNCE ? 1 : 0);
        hips.y = 24 - hAct + bob;
        hips.z = 1 + hipZ + (1 - b) * -1.5f;
        hips.x = 0.7f * Mth.sin(ph) * spd * (1 - gal); hips.yRot = hipYaw;
        hips.zRot = walkRoll + hRoll; hips.xRot = flip - pitch;
        // quad body is long: shorten "bipedal" crouch effect on hips height etc handled by IK
        float side = drift * moving * (1 - Math.max(cl, Math.max(hg, Math.max(aloft, wet)))) * (at == Attack.NONE ? 1 : 0); hips.yRot += side * 0.85f; bodyY -= side * 0.45f; chestY -= side * 0.35f;     // legs walk where the body goes, the torso stays on the prey
        body.xRot = P + bodyX; body.yRot = bodyY; body.zRot = walkRoll * -1.5f;
        float aim = P - Mth.lerp(b, 0.15f, 0.42f);                    // how much the head must tilt back up
        chest.xRot = chestX - aim * 0.22f; chest.yRot = chestY; chest.zRot = chestZ;
        neck.xRot = neckX - aim * 0.42f; neck.yRot = neckY + Mth.clamp(headYaw, -60, 60) * Mth.DEG_TO_RAD * 0.35f;
        head.xRot = headX - aim * 0.34f - 0.22f * b + Mth.clamp(headPitch, -45, 45) * Mth.DEG_TO_RAD * 0.7f;
        head.yRot = headY + Mth.clamp(headYaw, -60, 60) * Mth.DEG_TO_RAD * 0.3f; head.zRot = headZ;
        neck.yRot = Mth.clamp(neck.yRot, -0.55f, 0.55f); head.yRot = Mth.clamp(head.yRot, -0.6f, 0.6f);          // glance, idle sweep and banking may add up to more than a neck can turn
        float gaze = body.xRot + chest.xRot + neck.xRot + head.xRot, over = (gaze - Mth.clamp(gaze, -1.2f, 0.6f)) * (1 - Math.max(Math.max(cl, hg), guard * 0.5f)) * (flip == 0 ? 1 : 0);   // a hunter keeps its face on the prey: however far the torso dives, the skull never points at its own feet
        neck.xRot -= over * 0.5f; head.xRot -= over * 0.5f;
        jaw.xRot = Mth.clamp(jawOpen, 0, 1.5f);
        float reach = Mth.clamp(innerExt * 0.5f, 0, 1);                                     // folded inside the mouth at rest, telescopes about 12 units out on a bite
        inner.zScale = 0.5f + 0.5f * reach; inner.z = 1.0f + 4.0f * reach - innerExt * 1.6f; inner.xRot = jaw.xRot * 0.15f;
        float br = Mth.sin(age * 0.11f), iw = (1 - aw) * (1 - Mth.clamp(amt * 3f, 0, 1));   // idle breathing: chest swell, neck and head drift
        chest.xScale = chestScale * (1 + 0.03f * br * iw); chest.yScale = chestScale * (1 + 0.02f * br * iw); chest.zScale = chestScale * (1 + 0.04f * br * iw);
        neck.xRot += 0.035f * br * iw; head.xRot -= 0.025f * br * iw; head.yRot += 0.05f * Mth.sin(age * 0.047f) * iw;
        neck.xScale = neck.zScale = neckScale;
        root.yRot = rootSpin;
        tubeL.xRot = Mth.lerp(b, -0.45f, 0.35f) + breathe * 0.03f - und * 0.2f; tubeR.xRot = tubeL.xRot;     // canon: the dorsal pipes rise up and away from the back
        if (low > 0) { tubeL.xRot = Mth.lerp(low, tubeL.xRot, -1.3f); tubeR.xRot = tubeL.xRot; }
        tubeL.yRot = Mth.lerp(b, 0.1f, 0.34f) + und * 0.3f; tubeR.yRot = -tubeL.yRot;

        // extra Queen arms flutter
        for (int s = 0; s < 2; s++) {
            float sg = s == 0 ? 1 : -1;
            arm2[s].xRot = Mth.lerp(a2w, -0.9f + Mth.sin(age * 0.07f + s * 2) * 0.12f + (at == Attack.NONE ? 0 : -0.6f * aw), a2p[s]);
            arm2[s].zRot = sg * -0.25f; fore2[s].xRot = -1.0f + Mth.sin(age * 0.09f + s) * 0.15f;
        }

        if (c == Caste.SPIKER) {                       // quills flare on the volley wind-up, then hang spent and short until they regrow
            float fl = 0;
            if (at == Attack.VOLLEY) fl = kf(t, 0, 0, Math.max(1, at.hit - 4), 1, at.hit, 1, at.hit + 3, -0.5f, at.duration, -0.2f);
            ModelPart q = chest.getChild("quills"); q.xScale = 1 + 0.3f * fl; q.yScale = 1 + 0.35f * fl; q.zScale = 1 + 0.4f * fl;
        }
        // tail counter-motion on every melee strike: tip cocks up on wind-up, then a whip wave runs down the tail after impact
        if (at != Attack.NONE && at.hit > 0 && at != Attack.TAIL_STAB && at != Attack.TAIL_SWEEP && !climbing && !hang) {
            for (int i = 1; i < TAIL; i++) {
                float tt = t - i * 0.7f, ht = at.hit;
                tailPitch[i] -= 0.03f * i * aw * kf(t, 0, 0, Math.max(1, ht - 6), 1, ht, 0.4f, ht + 3, 0);
                tailPitch[i] += 0.035f * i * aw * kf(tt, ht - 1, 0, ht + 1, 1, ht + 6, -0.4f, ht + 12, 0);
                tailYaw[i] += 0.07f * aw * Mth.sin((t - ht) * 0.5f - i * 0.6f) * kf(t, ht, 0, ht + 2, 1, ht + 14, 0);
            }
        }

        // tail
        // authored with negative = raise; model +xRot lifts the tip, so flip here
        tail0.xRot = -(tailBaseX + tailPitch[0]); tail0.yRot = tailYaw[0];
        for (int i = 1; i < TAIL; i++) { tail[i].xRot = -tailPitch[i]; tail[i].yRot = tailYaw[i]; }

        if (ovi != null) {
            float ov = at == Attack.LAY ? kf(t, 0, 0, 12, 1, 56, 1, 68, 0) : 0;
            ovi.visible = ov > 0.02f;
            ovi.zScale = ov; ovi.xScale = ovi.yScale = 0.6f + 0.4f * ov;
            if (at == Attack.LAY) { float ps = Mth.sin(t * 0.55f) * kf(t, 12, 0, 20, 1, 50, 1, 60, 0); ovi.xScale *= 1 + 0.18f * ps; ovi.yScale *= 1 + 0.18f * ps; ovi.xRot = -0.75f + 0.12f * ps; }
        }
        // ---------- legs via IK
        float footH = Mth.lerp(hg, hAct - 1.6f, 14.5f);
        for (int s = 0; s < 2; s++) {
            float u = ((ph * legSpeed / Mth.TWO_PI) + (s == 0 ? 0 : Mth.lerp(gal, 0.5f, 0.1f))) % 1f; if (u < 0) u += 1;
            float stride = Math.min(7.8f * sp.legK, Math.max(stridePlant, 7f * runK)) * moving;
            float tz, lift, roll = 0;                                               // roll: heel peels off at the end of the stance, toes come up before landing
            if (u < duty) { float k = u / duty; tz = Mth.lerp(k, -stride, stride); lift = 0; roll = 0.55f * smooth((k - 0.55f) / 0.45f); }
            else { float k = (u - duty) / (1 - duty); roll = kf(k, 0, 0.55f, 0.35f, 0.7f, 0.85f, -0.25f, 1, 0); tz = Mth.lerp(smooth(k), stride, -stride); lift = Mth.sin(k * Mth.PI) * (1.6f + 1.8f * spd + 1.6f * runK) * (1 - 0.3f * heavyK + 0.35f * lightK); }
            roll *= moving * (1 - legOv[0]); float rest = 0.62f * b * (1 - legOv[0]) * (c == Caste.PATHOGEN_HUSK ? 0 : 1);                // a husk still walks on its soles
            tz += Mth.lerp(b, 0.5f, 1.0f) + stepTz[s];                // keep feet slightly forward of hip, plus attack footwork
            float ty = footH - lift - stepLift[s] - 2.2f * b * (1 - legOv[0]) - 5.5f * (Mth.sin(rest + Math.max(0, roll)) - Mth.sin(rest));   // ankle held high: digitigrade stance
            tz = Mth.lerp(legOv[0], tz, legOv[1]); ty = Mth.lerp(legOv[0], ty, legOv[2] + legOv[3] * Mth.sin(cph + s * Mth.PI));
            float lk = sp.legK;
            float splay = 1.05f * low * (1 - maim); ty = Mth.lerp(low * (1 - maim), ty, Math.max(4.5f, ty / Mth.cos(splay)));                                                          // crawling: legs fold out sideways like a lizard's
            float[] a = ik(tz, ty, 8f * lk, 8f * lk, true);
            thigh[s].yScale = lk;
            thigh[s].xRot = Mth.clamp(a[0], -2.2f, 2.2f); shin[s].xRot = Mth.clamp(a[1] - a[0], -2.7f, 2.7f);   // knee never folds the shin flat against the thigh
            foot[s].xRot = -a[1] + Mth.lerp(legOv[0], 0.0f, 0.9f) + lift * 0.04f + rest + roll;   // heel lifted: toe-walking stance like the film suit
            thigh[s].zRot = (s == 0 ? -1 : 1) * (splay + 0.06f + (c.attacks.contains(Attack.LAY) ? 0.2f * b : 0f)); 
        }

        // ---------- arms: quad -> IK to ground, biped -> authored pose; attack weight overrides
        float t1 = body.xRot, t2 = t1 + chest.xRot, c1 = Mth.cos(t1), s1 = Mth.sin(t1), c2 = Mth.cos(t2), s2 = Mth.sin(t2);      // true shoulder position, so the palms meet the ground however the spine bends
        float shoulderUp = -(body.y + chest.y * c1 - chest.z * s1 + arm[0].y * c2 - arm[0].z * s2), shoulderZ = body.z + chest.y * s1 + chest.z * c1 + arm[0].y * s2 + arm[0].z * c2;
        for (int s = 0; s < 2; s++) {
            joints(A[s]);
            float u = ((ph / Mth.TWO_PI) + (s == 0 ? 0.5f : Mth.lerp(gal, 1f, 0.62f))) % 1f; if (u < 0) u += 1;
            float stride = Math.min(7.5f * sp.armK, Math.max(stridePlant, 7.5f * runK)) * moving;
            float gz, lift;
            if (u < duty) { gz = Mth.lerp(u / duty, -stride, stride); lift = 0; }
            else { float k = (u - duty) / (1 - duty); gz = Mth.lerp(smooth(k), stride, -stride); lift = Mth.sin(k * Mth.PI) * (2f + 2f * spd + 2f * runK); }
            float wz = shoulderZ - 3.5f + gz;                                // hand ground contact (hips frame z)
            float armOut = 0.95f * low;
            float[] q = ik(wz - shoulderZ, Math.max(1f, hAct + shoulderUp - 1.6f - lift) / Mth.cos(armOut), 8.5f * sp.armK, 10f * sp.armK, false);
            float qPitch = q[0], qEl = q[1] - q[0], qHand = -q[1];
            float wq = 1 - b;
            float pitch = Mth.lerp(wq, A[s][0], qPitch);        // A[][0] is world pitch; IK result is world too
            float el = Mth.lerp(wq, A[s][3], Math.max(qEl, -2.55f));   // never fold the forearm past ~146 degrees (low crouches used to double it back on itself)
            float hnd = Mth.lerp(wq, A[s][4], qHand);
            float yaw = Mth.lerp(wq, A[s][1], (s == 0 ? 1 : -1) * (-0.05f - armOut));
            float roll = Mth.lerp(wq, A[s][2], 0);
            // attack override (world values)
            float w = A[s][5];
            if (at != Attack.NONE || climbing || hang || free > 0.01f) {
                pitch = Mth.lerp(w, pitch, A[s][0]); el = Mth.lerp(w, el, A[s][3]); hnd = Mth.lerp(w, hnd, A[s][4]);
                yaw = Mth.lerp(w, yaw, A[s][1]); roll = Mth.lerp(w, roll, A[s][2]);
            }
            if (c == Caste.HULK_XENO || c == Caste.HUSK_XENO || c == Caste.HOG_XENO || c == Caste.FROZEN_XENO) { hand[s].xScale = hand[s].yScale = hand[s].zScale = 1.55f; fore[s].xScale = fore[s].zScale = 1.18f; }   // hammer fists
            if (c == Caste.VOID_XENO || c == Caste.WITHER_XENO) { fore[s].yScale = 1.25f; }                                                                       // longer forearms
            if (c == Caste.PATHOGEN_BRUTE || (c == Caste.PATHOGEN_QUEEN && s == 1)) { hand[s].xScale = hand[s].yScale = hand[s].zScale = 1.9f; fore[s].xScale = fore[s].zScale = 1.25f; }
            arm[s].yScale = sp.armK;
            arm[s].xRot = pitch - body.xRot - chest.xRot; arm[s].yRot = yaw; arm[s].zRot = roll;
            fore[s].xRot = el; hand[s].xRot = hnd;
            // finger curl: relaxed hook at rest, spread open on wind-up, clench on impact
            float curl = 0.35f + 0.15f * Mth.sin(age * 0.08f + s * 2f);
            if (at != Attack.NONE && !climbing && !hang) {
                float ht = at.hit, tt = t;
                float cc = kf(tt, 0, 0.35f, Math.max(1, ht - 6), -0.25f, ht, 1.0f, ht + 8, 0.7f, Math.max(ht + 9, at.duration), 0.35f);
                curl = Mth.lerp(w, curl, cc);
            } else if (climbing || hang) curl = 0.9f;
            for (int k = 0; k < 4; k++) { ModelPart fp = hand[s].getChild("f" + k); fp.xRot = 0.1f + curl * 0.5f; fp.getChild("d").xRot = curl * 0.9f + 0.15f; }
        }
        if (c.mutant() && climbAmt < 0.3f && hangAmt < 0.3f) mutantMotion(c, at, t, age, aw);
        if (c.attacks.contains(Attack.LAY) && climbAmt < 0.3f && hangAmt < 0.3f && b > 0.5f) {   // Aliens (1986) queen: the great arms rise and spread in the threat display
            float th = (float) Math.pow(Math.max(0, Mth.sin(age * 0.045f + c.ordinal())), 12) * (1 - aw) * (1 - Mth.clamp(amt * 3f, 0, 1));
            for (int s = 0; s < 2; s++) { arm[s].xRot -= 1.6f * th; arm[s].zRot += (s == 0 ? 1 : -1) * 0.75f * th; fore[s].xRot -= 0.35f * th; }
        }
    }

    @Override
    public void renderToBuffer(PoseStack ps, VertexConsumer vc, int light, int overlay, float r, float g, float bl, float a) {
        sculpt.render(ps, vc, light, overlay, Mth.clamp(r * tintR, 0, 1), Mth.clamp(g * tintG, 0, 1), Mth.clamp(bl * tintB, 0, 1), a * veil, lod);   // vertex colour is a byte: anything over 1.0 wraps round to black
    }
}
