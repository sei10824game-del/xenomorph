package com.xenomorph.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.xenomorph.XenomorphMod;
import com.xenomorph.entity.*;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = XenomorphMod.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    static ModelLayerLocation hunterLayer(HunterEntity.Kind k) { return new ModelLayerLocation(new ResourceLocation(XenomorphMod.ID, k.name().toLowerCase()), "main"); }
    static ModelLayerLocation layer(Caste c) { return new ModelLayerLocation(new ResourceLocation(XenomorphMod.ID, c.id), "main"); }
    static final ModelLayerLocation HUGGER = new ModelLayerLocation(new ResourceLocation(XenomorphMod.ID, "facehugger"), "main");
    static final ModelLayerLocation BURSTER = new ModelLayerLocation(new ResourceLocation(XenomorphMod.ID, "chestburster"), "main");
    static final ModelLayerLocation EGG = new ModelLayerLocation(new ResourceLocation(XenomorphMod.ID, "egg"), "main");

    private static ResourceLocation tex(String n) { return new ResourceLocation(XenomorphMod.ID, "textures/entity/" + n + ".png"); }

    @SubscribeEvent
    public static void layers(EntityRenderersEvent.RegisterLayerDefinitions e) {
        for (Caste c : Caste.values()) e.registerLayerDefinition(layer(c), () -> XenoModel.create(c));
        for (HunterEntity.Kind k : HunterEntity.Kind.values()) e.registerLayerDefinition(hunterLayer(k), () -> HunterModel.create(k));
        e.registerLayerDefinition(HUGGER, SmallModels.Hugger::create);
        e.registerLayerDefinition(BURSTER, SmallModels.Burster::create);
        e.registerLayerDefinition(EGG, SmallModels.Egg::create);
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers e) {
        XenomorphMod.XENOS.forEach((c, t) -> e.registerEntityRenderer(t.get(), ctx -> new XenoRenderer(ctx, c)));
        e.registerEntityRenderer(XenomorphMod.FACEHUGGER.get(), ctx -> new MobRenderer<FacehuggerEntity, SmallModels.Hugger>(ctx, new SmallModels.Hugger(ctx.bakeLayer(HUGGER)), 0.3f) {
            { addLayer(new Slime<>(this, model.sculpt, 0.5f)); }
            @Override public ResourceLocation getTextureLocation(FacehuggerEntity x) { return tex(x.variant() == 3 ? "praeto_facehugger" : x.variant() == 4 ? "octo_facehugger" : x.variant() == 5 ? "flying_facehugger" : x.variant() == 6 ? "k_facehugger" : x.variant() > 0 ? "red_facehugger" : "facehugger"); }
            @Override protected void scale(FacehuggerEntity x, PoseStack ps, float pt) { if (x.variant() == 2) ps.scale(1.8f, 1.8f, 1.8f); else if (x.variant() == 4) ps.scale(1.25f, 1.25f, 1.25f); }
            @Override protected void setupRotations(FacehuggerEntity x, PoseStack ps, float a, float b, float pt) { super.setupRotations(x, ps, a, b, pt); }
        });
        e.registerEntityRenderer(XenomorphMod.BURSTER.get(), ctx -> new MobRenderer<ChestbursterEntity, SmallModels.Burster>(ctx, new SmallModels.Burster(ctx.bakeLayer(BURSTER)), 0.25f) {
            { addLayer(new Slime<>(this, model.sculpt, 0.6f)); }
            @Override public ResourceLocation getTextureLocation(ChestbursterEntity x) { return tex(x.form.red() ? "red_chestburster" : x.form.kSeries() ? "k_chestburster" : "chestburster"); }
        });
        XenomorphMod.HUNTERS.forEach((k, t) -> e.registerEntityRenderer(t.get(), ctx -> new net.minecraft.client.renderer.entity.HumanoidMobRenderer<HunterEntity, HunterModel>(ctx, new HunterModel(ctx.bakeLayer(hunterLayer(k)), k), 0.6f) {
            { addLayer(new Slime<>(this, model.sculpt, k == HunterEntity.Kind.PREDATOR ? 0.35f : 0.25f)); }
            @Override public ResourceLocation getTextureLocation(HunterEntity x) { return tex(k.name().toLowerCase()); }
            @Override protected void scale(HunterEntity x, PoseStack ps, float pt) { float s = k == HunterEntity.Kind.PREDATOR ? 1.25f : 1.4f; ps.scale(s, s, s); }
        }));
        e.registerEntityRenderer(XenomorphMod.SPIDER_PIG.get(), ctx -> new net.minecraft.client.renderer.entity.PigRenderer(ctx) { @Override public ResourceLocation getTextureLocation(net.minecraft.world.entity.animal.Pig p) { return tex("spider_pig"); } });
        e.registerEntityRenderer(XenomorphMod.EGG.get(), EggRenderer::new);
        e.registerEntityRenderer(XenomorphMod.SPIT.get(), NoopRenderer::new);
    }

    static class XenoRenderer extends MobRenderer<XenoEntity, XenoModel> {
        private final ResourceLocation texture;
        @Override protected net.minecraft.client.renderer.RenderType getRenderType(XenoEntity e, boolean seen, boolean ghost, boolean outline) { return e.caste == Caste.PATHOGEN_STALKER && e.isInvisible() ? net.minecraft.client.renderer.RenderType.entityTranslucentCull(texture) : super.getRenderType(e, seen, ghost, outline); }
        XenoRenderer(EntityRendererProvider.Context ctx, Caste c) {
            super(ctx, new XenoModel(ctx.bakeLayer(layer(c)), c), 0.6f * c.scale);
            texture = tex(c.id);
            float shine = c.sheen();
            addLayer(new net.minecraft.client.renderer.entity.layers.RenderLayer<XenoEntity, XenoModel>(this) {      // wet biomechanical sheen: a reflection sphere sliding over the hide, brighter in rain and dim in the dark
                @Override public void render(PoseStack ps, MultiBufferSource buf, int light, XenoEntity e, float ls, float lsa, float pt, float age, float yaw, float pitch) {
                    if (e.isInvisible() || getParentModel().lod == 2) return;
                    sheen(getParentModel().sculpt, ps, buf, light, e, shine * (e.isInWaterRainOrBubble() ? 1.45f : 0.9f + 0.2f * e.seed()), pt, getParentModel().lod);
                }
            });
            addLayer(new net.minecraft.client.renderer.entity.layers.RenderLayer<XenoEntity, XenoModel>(this) {      // battle damage: acid-corroded cracks glow through as health drops
                final net.minecraft.client.renderer.RenderType type = net.minecraft.client.renderer.RenderType.eyes(tex("wound"));
                @Override public void render(PoseStack ps, MultiBufferSource buf, int light, XenoEntity e, float ls, float lsa, float pt, float age, float yaw, float pitch) {
                    float hp = e.getHealth() / e.getMaxHealth();
                    float a = Math.max(hp > 0.7f ? 0f : Math.min(1f, (0.7f - hp) / 0.5f), 0.28f * e.veteran());   // battle damage plus the permanent scars of a veteran
                    if (a <= 0.01f || e.isInvisible()) return;
                    getParentModel().renderToBuffer(ps, buf.getBuffer(type), 0xF000F0, OverlayTexture.NO_OVERLAY, a, a, a, 1f);
                }
            });
            if (c == Caste.XENOBORG) addLayer(new net.minecraft.client.renderer.entity.layers.RenderLayer<XenoEntity, XenoModel>(this) {      // energy shield crawling over the armour while it holds
                @Override public void render(PoseStack ps, MultiBufferSource buf, int light, XenoEntity e, float ls, float lsa, float pt, float age, float yaw, float pitch) {
                    if (e.sig() <= 0 || e.isInvisible()) return;
                    float t = age * 0.01f, k = 0.35f + 0.65f * Math.min(1, e.sig() / 60f); ps.pushPose(); ps.translate(0, -0.02, 0); ps.scale(1.035f, 1.035f, 1.035f);
                    getParentModel().renderToBuffer(ps, buf.getBuffer(net.minecraft.client.renderer.RenderType.energySwirl(new ResourceLocation(XenomorphMod.ID, "textures/entity/shield.png"), t % 1, t % 1)), 0xF000F0, OverlayTexture.NO_OVERLAY, 0.2f * k, 0.55f * k, 0.9f * k, 1f); ps.popPose();
                }
            });
            if (c == Caste.INFECTOID) addLayer(new net.minecraft.client.renderer.entity.layers.RenderLayer<XenoEntity, XenoModel>(this) {      // whatever it picked up, held in the right fist
                @Override public void render(PoseStack ps, MultiBufferSource buf, int light, XenoEntity e, float ls, float lsa, float pt, float age, float yaw, float pitch) {
                    if (e.getMainHandItem().isEmpty()) return;
                    ps.pushPose(); getParentModel().toHand(ps); ps.mulPose(com.mojang.math.Axis.XP.rotationDegrees(180)); ps.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180)); ps.translate(0, 0.1, -0.2);          // vanilla grip, turned because this hand points along -z
                    ctx.getItemInHandRenderer().renderItem(e, e.getMainHandItem(), net.minecraft.world.item.ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, false, ps, buf, light); ps.popPose();
                }
            });
            if (c.glows() && c.mutant()) addLayer(new net.minecraft.client.renderer.entity.layers.RenderLayer<XenoEntity, XenoModel>(this) {      // breathing glow
                final net.minecraft.client.renderer.RenderType type = net.minecraft.client.renderer.RenderType.eyes(tex(c.id + "_glow"));
                @Override public void render(PoseStack ps, MultiBufferSource buf, int light, XenoEntity e, float ls, float lsa, float pt, float age, float yaw, float pitch) {
                    float a = 0.65f + 0.35f * net.minecraft.util.Mth.sin(age * 0.12f + e.getId());
                    float[] k = c == Caste.CHIMERA_QUEEN ? ASPECT[Math.floorMod(e.sig(), 5)] : ASPECT[5];                                                   // the Chimera's current mutation
                    getParentModel().renderToBuffer(ps, buf.getBuffer(type), 0xF000F0, OverlayTexture.NO_OVERLAY, a * k[0], a * k[1], a * k[2], 1f);
                }
            });
            else if (c == Caste.GODZILLAMORPH) addLayer(new net.minecraft.client.renderer.entity.layers.RenderLayer<XenoEntity, XenoModel>(this) {      // dorsal plates: smouldering at rest, lit one after the other for the ray
                final net.minecraft.client.renderer.RenderType type = net.minecraft.client.renderer.RenderType.eyes(tex(c.id + "_glow"));
                final java.util.Map<net.minecraft.client.model.geom.ModelPart, float[]> glow = new java.util.IdentityHashMap<>();
                @Override public void render(PoseStack ps, MultiBufferSource buf, int light, XenoEntity e, float ls, float lsa, float pt, float age, float yaw, float pitch) {
                    XenoModel m = getParentModel(); boolean on = AcidBeam.on(e); float t = e.attackTick + pt;
                    for (int i = 0; i < m.fins.size(); i++) {
                        float u = m.finAt.get(i), k = on ? AcidBeam.plate(t, u) : 0.4f + 0.12f * net.minecraft.util.Mth.sin(age * 0.06f - u * 3), hot = on ? net.minecraft.util.Mth.clamp((k - 0.4f) * 2.5f, 0, 1) : 0, white = net.minecraft.util.Mth.clamp((k - 1) * 0.6f, 0, 1); k = Math.min(1, k);      // pale blue embers, acid green under power, white at the crest of the wave
                        float[] c = glow.computeIfAbsent(m.fins.get(i), p -> new float[6]); c[0] = k * (1 - hot * (0.38f - 0.38f * white)); c[1] = k; c[2] = k * (1 - hot * (0.72f - 0.6f * white));
                    }
                    m.sculpt.glow = glow; var vc = buf.getBuffer(type); m.sculpt.render(ps, vc, 0xF000F0, OverlayTexture.NO_OVERLAY, 1, 1, 1, 1, m.lod); float day = ((net.minecraft.client.multiplayer.ClientLevel) e.level()).getSkyDarken(pt); if (on) m.sculpt.render(ps, vc, 0xF000F0, OverlayTexture.NO_OVERLAY, day, day, day, 1, m.lod); m.sculpt.glow = null;      // twice: the plates burn through broad daylight
                    if (!on || !m.sculpt.cull) return;
                    var rig = AcidBeam.rig(e); rig.seen = AcidBeam.clock; rig.plates.clear(); for (int i = 0; i < m.fins.size() - 6; i++) { float[] c = glow.get(m.fins.get(i)); rig.plates.add(home(c[3], c[4], c[5])); }
                    ps.pushPose(); m.toMouth(ps); var at = ps.last().pose().getTranslation(new org.joml.Vector3f()); rig.mouth = home(at.x, at.y, at.z); ps.popPose();
                }
                private net.minecraft.world.phys.Vec3 home(float x, float y, float z) { return new net.minecraft.world.phys.Vec3(toBody.transformPosition(new org.joml.Vector3f(x, y, z))); }
            });
            else if (c.glows()) addLayer(new net.minecraft.client.renderer.entity.layers.EyesLayer<XenoEntity, XenoModel>(this) {
                final net.minecraft.client.renderer.RenderType type = net.minecraft.client.renderer.RenderType.eyes(tex(c.id + "_glow"));
                @Override public net.minecraft.client.renderer.RenderType renderType() { return type; }
            });
        }
        private static final float[][] ASPECT = {{1f, 0.45f, 0.1f}, {0.45f, 0.85f, 1f}, {0.4f, 0.5f, 0.45f}, {1f, 0.1f, 0.12f}, {0.75f, 0.35f, 1f}, {1f, 1f, 1f}};
        private static long frame; private static int spent; private final org.joml.Matrix4f toBody = new org.joml.Matrix4f();   // from the eye's space back to the creature's feet
        @Override public void render(XenoEntity e, float yaw, float pt, PoseStack ps, MultiBufferSource buf, int light) {
            double d = entityRenderDispatcher.distanceToSqr(e) / Math.max(1, e.caste.scale * e.caste.scale);
            long f = net.minecraft.Util.getMillis() / 16; if (f != frame) { frame = f; spent = 0; }
            model.lod = Math.max(d < 100 ? 0 : d < 576 ? 1 : 2, spent > 45000 ? 2 : spent > 18000 ? 1 : 0);   // full sculpt within 10 blocks, plain hulls beyond 24 (scaled by body size), coarser once a horde has used up the frame's quads
            spent += model.sculpt.quads(model.lod);
            var at = ps.last().pose().getTranslation(new org.joml.Vector3f());                      // in the world the pose sits exactly as far away as the creature does; in a GUI it does not
            model.sculpt.cull = entityRenderDispatcher.camera != null && Math.abs(at.length() - e.getPosition(pt).distanceTo(entityRenderDispatcher.camera.getPosition())) < 0.75;
            toBody.set(ps.last().pose()).invert();
            super.render(e, yaw, pt, ps, buf, light);
        }
        @Override public ResourceLocation getTextureLocation(XenoEntity e) { return texture; }
        @Override protected void scale(XenoEntity e, PoseStack ps, float pt) { float s = e.caste.scale * e.growth() * (1 + (e.seed() - 0.5f) * 0.1f + 0.045f * e.veteran());   float melt = e.deathTime > 0 ? 1f - 0.75f * Math.min(1f, (e.deathTime + pt) / 20f) : 1f; ps.scale(s * (1 + (1 - melt) * 0.25f), s * melt, s * (1 + (1 - melt) * 0.25f)); }   // slump and spread as it dissolves
        @Override protected float getFlipDegrees(XenoEntity e) { return 0f; }
    }

    /** Additive pass of the reflection sphere, dimmed by whatever light reaches the creature. */
    static void sheen(Sculpt s, PoseStack ps, MultiBufferSource buf, int light, net.minecraft.world.entity.Entity e, float shine, float pt, int lod) {
        float sky = net.minecraft.client.renderer.LightTexture.sky(light) / 15f * ((net.minecraft.client.multiplayer.ClientLevel) e.level()).getSkyDarken(pt), lit = Math.max(net.minecraft.client.renderer.LightTexture.block(light) / 15f, sky);
        float a = Math.min(1f, shine * (0.12f + 0.88f * lit * lit));
        s.renderSheen(ps, buf.getBuffer(net.minecraft.client.renderer.RenderType.eyes(tex("sheen"))), a, a, a, lod);
    }
    /** Slimy highlight for the small creatures. */
    static class Slime<T extends net.minecraft.world.entity.LivingEntity, M extends net.minecraft.client.model.EntityModel<T>> extends net.minecraft.client.renderer.entity.layers.RenderLayer<T, M> {
        private final Sculpt sculpt; private final float shine;
        Slime(net.minecraft.client.renderer.entity.RenderLayerParent<T, M> p, Sculpt s, float shine) { super(p); sculpt = s; this.shine = shine; }
        @Override public void render(PoseStack ps, MultiBufferSource buf, int light, T e, float ls, float lsa, float pt, float age, float yaw, float pitch) { if (!e.isInvisible()) sheen(sculpt, ps, buf, light, e, shine, pt, 0); }
    }

    static class EggRenderer extends EntityRenderer<XenoEggEntity> {
        private final SmallModels.Egg model;
        EggRenderer(EntityRendererProvider.Context ctx) { super(ctx); model = new SmallModels.Egg(ctx.bakeLayer(EGG)); shadowRadius = 0.5f; }
        @Override public ResourceLocation getTextureLocation(XenoEggEntity e) { return tex(e.strain() == 1 ? "red_egg" : e.strain() == 2 ? "k_egg" : "egg"); }
        @Override public void render(XenoEggEntity e, float yaw, float pt, PoseStack ps, MultiBufferSource buf, int light) {
            ps.pushPose();
            ps.scale(-1, -1, 1); ps.translate(0, -1.501, 0);
            model.setupAnim(e, 0, 0, e.tickCount + pt, 0, 0);
            model.renderToBuffer(ps, buf.getBuffer(model.renderType(getTextureLocation(e))), light, OverlayTexture.NO_OVERLAY, 1, 1, 1, 1);
            sheen(model.sculpt, ps, buf, light, e, 0.55f, pt, 0);
            ps.popPose();
            super.render(e, yaw, pt, ps, buf, light);
        }
    }

    /** Victims pinned or dragged by a xeno lie down without a bed; the vanilla renderer then always points them west, so turn them along their body here. */
    @Mod.EventBusSubscriber(modid = XenomorphMod.ID, value = Dist.CLIENT)
    public static class Lying {
        private static boolean is(net.minecraft.world.entity.LivingEntity e) { return e.getPose() == net.minecraft.world.entity.Pose.SLEEPING && e.getSleepingPos().isEmpty(); }
        @SubscribeEvent public static void pre(net.minecraftforge.client.event.RenderLivingEvent.Pre<?, ?> e) { if (is(e.getEntity())) { e.getPoseStack().pushPose(); e.getPoseStack().mulPose(com.mojang.math.Axis.YP.rotationDegrees(e.getEntity().yBodyRot)); } }
        @SubscribeEvent public static void post(net.minecraftforge.client.event.RenderLivingEvent.Post<?, ?> e) { if (is(e.getEntity())) e.getPoseStack().popPose(); }
    }
}
