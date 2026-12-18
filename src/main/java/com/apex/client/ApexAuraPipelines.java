package com.apex.client;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.apex.client.mixin.RenderPipelinesAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

/**
 * Reusable world-aura materials. The generated textures are white masks so per-vertex
 * colors can tint them; all visible glow is blended additively over the depth-tested world.
 */
public final class ApexAuraPipelines {
    private static final Identifier RADIAL_ID = Identifier.fromNamespaceAndPath("apex", "textures/aura/radial_glow");
    private static final Identifier RIBBON_ID = Identifier.fromNamespaceAndPath("apex", "textures/aura/ribbon_energy");
    private static final Identifier STAR_ID = Identifier.fromNamespaceAndPath("apex", "textures/aura/star_sparkle");
    private static final Identifier SMOKE_ID = Identifier.fromNamespaceAndPath("apex", "textures/aura/smoke_noise");

    private static RenderType additiveQuads;
    private static RenderType additiveRadial;
    private static RenderType additiveRibbon;
    private static RenderType additiveStar;
    private static RenderType normalRadial;
    private static RenderType normalSmoke;
    private static boolean initializationAttempted;
    private static final AtomicBoolean WARNING_LOGGED = new AtomicBoolean();

    private ApexAuraPipelines() {}

    public static void initialize() {
        if (initializationAttempted) return;
        initializationAttempted = true;
        try {
            RenderPipeline additiveColor = RenderPipelinesAccessor.apex$register(
                    RenderPipeline.builder(RenderPipelinesAccessor.apex$getDebugFilledSnippet())
                            .withLocation(Identifier.fromNamespaceAndPath("apex", "pipeline/aura_additive_color"))
                            .withBlend(BlendFunction.ADDITIVE)
                            .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                            .withDepthWrite(false)
                            .withCull(false)
                            .build()
            );
            RenderPipeline additiveTexture = RenderPipelinesAccessor.apex$register(
                    RenderPipeline.builder(RenderPipelinesAccessor.apex$getGuiTexturedSnippet())
                            .withLocation(Identifier.fromNamespaceAndPath("apex", "pipeline/aura_additive_texture"))
                            .withBlend(BlendFunction.ADDITIVE)
                            .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                            .withDepthWrite(false)
                            .withCull(false)
                            .build()
            );
            RenderPipeline alphaTexture = RenderPipelinesAccessor.apex$register(
                    RenderPipeline.builder(RenderPipelinesAccessor.apex$getGuiTexturedSnippet())
                            .withLocation(Identifier.fromNamespaceAndPath("apex", "pipeline/aura_smoke_alpha"))
                            .withBlend(BlendFunction.TRANSLUCENT)
                            .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                            .withDepthWrite(false)
                            .withCull(false)
                            .build()
            );

            createTexture(RADIAL_ID, makeRadialImage());
            createTexture(RIBBON_ID, makeRibbonImage());
            createTexture(STAR_ID, makeStarImage());
            createTexture(SMOKE_ID, makeSmokeImage());

            additiveQuads = RenderType.create("apex_aura_additive_color",
                    RenderSetup.builder(additiveColor).createRenderSetup());
            additiveRadial = textured("apex_aura_additive_radial", additiveTexture, RADIAL_ID);
            additiveRibbon = textured("apex_aura_additive_ribbon", additiveTexture, RIBBON_ID);
            additiveStar = textured("apex_aura_additive_star", additiveTexture, STAR_ID);
            normalRadial = textured("apex_aura_smoke_radial", alphaTexture, RADIAL_ID);
            normalSmoke = textured("apex_aura_smoke_noise", alphaTexture, SMOKE_ID);
        } catch (Throwable throwable) {
            if (WARNING_LOGGED.compareAndSet(false, true)) {
                System.err.println("[Apex] Additive aura pipeline initialization failed; using vanilla translucent geometry: "
                        + throwable);
                throwable.printStackTrace(System.err);
            }
            // Keep null pipeline fields as a signal for the renderer's safe vanilla fallback.
        }
    }

    private static RenderType textured(String name, RenderPipeline pipeline, Identifier texture) {
        Supplier<GpuSampler> sampler = () -> RenderSystem.getSamplerCache().getSampler(
                AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE,
                FilterMode.LINEAR, FilterMode.LINEAR, true);
        return RenderType.create(name, RenderSetup.builder(pipeline)
                .withTexture("Sampler0", texture, sampler)
                .sortOnUpload()
                .createRenderSetup());
    }

    private static void createTexture(Identifier id, NativeImage image) {
        DynamicTexture texture = new DynamicTexture(() -> "APEX procedural aura texture " + id, image);
        Minecraft.getInstance().getTextureManager().register(id, texture);
        texture.upload();
    }

    private static NativeImage makeRadialImage() {
        int size = 64;
        NativeImage image = new NativeImage(NativeImage.Format.RGBA, size, size, false);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                double dx = (x + 0.5 - size * 0.5) / (size * 0.5);
                double dy = (y + 0.5 - size * 0.5) / (size * 0.5);
                double radius = Math.sqrt(dx * dx + dy * dy);
                double alpha = Math.exp(-radius * radius * 5.2) * Math.max(0.0, 1.0 - radius * 0.35);
                image.setPixelABGR(x, y, (clamp8((int) Math.round(alpha * 255.0)) << 24) | 0x00FFFFFF);
            }
        }
        return image;
    }

    private static NativeImage makeRibbonImage() {
        int width = 32, height = 128;
        NativeImage image = new NativeImage(NativeImage.Format.RGBA, width, height, false);
        for (int y = 0; y < height; y++) {
            float along = y / (float) (height - 1);
            float tailFade = (float) Math.pow(Math.max(0.0f, 1.0f - along), 0.72);
            for (int x = 0; x < width; x++) {
                float across = (x - (width - 1) * 0.5f) / (width * 0.5f);
                float core = (float) Math.exp(-across * across * 7.0);
                float edge = (float) Math.exp(-across * across * 2.0);
                float alpha = (0.22f * edge + 0.78f * core) * tailFade;
                image.setPixelABGR(x, y, (clamp8(Math.round(alpha * 255.0f)) << 24) | 0x00FFFFFF);
            }
        }
        return image;
    }

    private static NativeImage makeSmokeImage() {
        int size = 128;
        NativeImage image = new NativeImage(NativeImage.Format.RGBA, size, size, false);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                float fx = x / (float) size;
                float fy = y / (float) size;
                float broad = (float) Math.sin(fx * 8.5f + Math.sin(fy * 5.0f) * 1.7f)
                        * (float) Math.cos(fy * 7.0f - fx * 3.8f);
                float curl = (float) Math.sin(fx * 18.0f + Math.sin(fy * 11.0f + broad) * 2.2f)
                        * (float) Math.cos(fy * 16.0f - fx * 9.0f);
                float fine = (float) Math.sin(fx * 31.0f + fy * 19.0f + curl * 1.1f);
                float field = 0.50f + broad * 0.27f + curl * 0.16f + fine * 0.07f;
                float mask = Math.max(0.0f, Math.min(1.0f, (field - 0.38f) / 0.42f));
                mask = mask * mask * (3.0f - 2.0f * mask);
                int alpha = clamp8(Math.round((float) Math.pow(mask, 1.32f) * 92.0f));
                image.setPixelABGR(x, y, (alpha << 24) | 0x00FFFFFF);
            }
        }
        return image;
    }

    private static NativeImage makeStarImage() {
        int size = 32;
        NativeImage image = new NativeImage(NativeImage.Format.RGBA, size, size, false);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                float dx = (x + 0.5f - size * 0.5f) / (size * 0.5f);
                float dy = (y + 0.5f - size * 0.5f) / (size * 0.5f);
                float radius = (float) Math.sqrt(dx * dx + dy * dy);
                float core = (float) Math.exp(-radius * radius * 13.0f);
                float cross = (float) Math.max(Math.exp(-Math.abs(dx) * 16.0 - Math.abs(dy) * 1.7),
                        Math.exp(-Math.abs(dy) * 16.0 - Math.abs(dx) * 1.7));
                float alpha = Math.min(1.0f, core * 0.92f + cross * 0.42f) * Math.max(0.0f, 1.0f - radius);
                image.setPixelABGR(x, y, (clamp8(Math.round(alpha * 255.0f)) << 24) | 0x00FFFFFF);
            }
        }
        return image;
    }

    public static RenderType additiveQuads() { return additiveQuads; }
    public static RenderType additiveRadial() { return additiveRadial; }
    public static RenderType additiveRibbon() { return additiveRibbon; }
    public static RenderType additiveStar() { return additiveStar; }
    public static RenderType normalRadial() { return normalRadial; }
    public static RenderType normalSmoke() { return normalSmoke; }

    public static boolean available() {
        // Smoke is optional; the three additive texture consumers are required for the glow path.
        return additiveQuads != null && texturesAvailable();
    }

    public static boolean texturesAvailable() {
        return additiveRadial != null && additiveRibbon != null && additiveStar != null;
    }

    public static boolean smokeAvailable() {
        return normalSmoke != null;
    }

    public static void addTexturedQuad(VertexConsumer consumer, com.mojang.blaze3d.vertex.PoseStack.Pose pose,
                                       float x0, float y0, float z0, float u0, float v0,
                                       float x1, float y1, float z1, float u1, float v1,
                                       float x2, float y2, float z2, float u2, float v2,
                                       float x3, float y3, float z3, float u3, float v3,
                                       int red, int green, int blue, int alpha) {
        consumer.addVertex(pose, x0, y0, z0).setUv(u0, v0).setColor(red, green, blue, alpha);
        consumer.addVertex(pose, x1, y1, z1).setUv(u1, v1).setColor(red, green, blue, alpha);
        consumer.addVertex(pose, x2, y2, z2).setUv(u2, v2).setColor(red, green, blue, alpha);
        consumer.addVertex(pose, x3, y3, z3).setUv(u3, v3).setColor(red, green, blue, alpha);
    }

    private static int clamp8(int value) {
        return Math.max(0, Math.min(255, value));
    }
}
