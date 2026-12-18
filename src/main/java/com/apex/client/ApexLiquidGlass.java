package com.apex.client;

import com.apex.client.mixin.GuiGraphicsAccessor;
import com.apex.client.mixin.RenderPipelinesAccessor;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.GpuSampler;
import net.minecraft.client.Minecraft;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.state.BlitRenderState;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2f;

/** Shared GPU backdrop capture for Liquid Glass and true blurred Frosted Glass panels. */
public final class ApexLiquidGlass {
    private static final Identifier PIPELINE_ID = Identifier.fromNamespaceAndPath("apex", "liquid_glass");
    private static final Identifier FROSTED_PIPELINE_ID = Identifier.fromNamespaceAndPath("apex", "frosted_glass");
    private static final Identifier GLASSMORPHISM_PIPELINE_ID = Identifier.fromNamespaceAndPath("apex", "glassmorphism");
    private static final Identifier FRAGMENT_SHADER = Identifier.fromNamespaceAndPath("apex", "core/liquid_glass");
    private static final Identifier FROSTED_FRAGMENT_SHADER = Identifier.fromNamespaceAndPath("apex", "core/frosted_glass");
    private static final Identifier GLASSMORPHISM_FRAGMENT_SHADER = Identifier.fromNamespaceAndPath("apex", "core/glassmorphism");

    private static RenderPipeline pipeline;
    private static RenderPipeline frostedPipeline;
    private static RenderPipeline glassmorphismPipeline;
    private static GpuTexture backdropTexture;
    private static GpuTextureView backdropView;
    private static GpuSampler backdropSampler;
    private static int backdropWidth;
    private static int backdropHeight;
    private static boolean warningLogged;
    private static boolean vulkanSafeMode;

    private ApexLiquidGlass() {}

    public static void initialize() {
        if (FabricLoader.getInstance().isModLoaded("vulkanmod")) {
            vulkanSafeMode = true;
            System.out.println("[Apex] VulkanMod detected; shader-backed glass is disabled for backend-safe GUI rendering.");
            return;
        }
        if (pipeline == null) {
            pipeline = RenderPipelinesAccessor.apex$register(
                    RenderPipeline.builder(RenderPipelinesAccessor.apex$getGuiTexturedSnippet())
                            .withLocation(PIPELINE_ID)
                            .withFragmentShader(FRAGMENT_SHADER)
                            .withBlend(BlendFunction.TRANSLUCENT)
                            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                            .withDepthWrite(false)
                            .withCull(false)
                            .build()
            );
        }
        if (frostedPipeline == null) {
            frostedPipeline = RenderPipelinesAccessor.apex$register(
                    RenderPipeline.builder(RenderPipelinesAccessor.apex$getGuiTexturedSnippet())
                            .withLocation(FROSTED_PIPELINE_ID)
                            .withFragmentShader(FROSTED_FRAGMENT_SHADER)
                            .withBlend(BlendFunction.TRANSLUCENT)
                            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                            .withDepthWrite(false)
                            .withCull(false)
                            .build()
            );
        }
        if (glassmorphismPipeline == null) {
            glassmorphismPipeline = RenderPipelinesAccessor.apex$register(
                    RenderPipeline.builder(RenderPipelinesAccessor.apex$getGuiTexturedSnippet())
                            .withLocation(GLASSMORPHISM_PIPELINE_ID)
                            .withFragmentShader(GLASSMORPHISM_FRAGMENT_SHADER)
                            .withBlend(BlendFunction.TRANSLUCENT)
                            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                            .withDepthWrite(false)
                            .withCull(false)
                            .build()
            );
        }
    }

    /** Captures once per screen frame; both material previews sample the same scene snapshot. */
    public static void captureBackdrop() {
        if (vulkanSafeMode) return;
        if ((pipeline == null && frostedPipeline == null && glassmorphismPipeline == null)
                || (!VisualSettings.liquidGlassEnabled && !VisualSettings.glassBlur)) return;
        if (!RenderSystem.isOnRenderThread()) return;

        Minecraft client = Minecraft.getInstance();
        RenderTarget target = client.getMainRenderTarget();
        GpuTexture source = target.getColorTexture();
        int width = target.width;
        int height = target.height;
        if (source == null || width <= 0 || height <= 0) return;

        try {
            if (backdropTexture == null || backdropWidth != width || backdropHeight != height
                    || backdropTexture.isClosed()) {
                releaseBackdrop();
                var device = RenderSystem.getDevice();
                backdropTexture = device.createTexture(
                        "APEX liquid and frosted glass scene snapshot",
                        GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
                        source.getFormat(), width, height, 1, 1
                );
                backdropView = device.createTextureView(backdropTexture);
                backdropSampler = RenderSystem.getSamplerCache().getSampler(
                        AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE,
                        FilterMode.LINEAR, FilterMode.LINEAR, true
                );
                backdropWidth = width;
                backdropHeight = height;
            }
            CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
            encoder.copyTextureToTexture(source, backdropTexture, 0, 0, 0, 0, 0, width, height);
        } catch (RuntimeException exception) {
            if (!warningLogged) {
                warningLogged = true;
                System.err.println("[Apex] Glass backdrop capture unavailable; using translucent fallback: "
                        + exception.getMessage());
            }
            releaseBackdrop();
        }
    }

    /** Liquid Glass: refracted edge, compact blur, and bright specular highlights. */
    public static boolean draw(GuiGraphics graphics, int x1, int y1, int x2, int y2,
                               float strength) {
        float level = VisualSettings.clamp(strength, 0.25f, 1.35f);
        int alpha = Math.max(1, Math.min(255,
                Math.round((0.70f + 0.22f * level) * 255.0f)));
        return drawSnapshot(graphics, pipeline, x1, y1, x2, y2, alpha);
    }

    /** Frosted Glass: broad multi-tap blur with restrained 27% milky haze and no lensing. */
    public static boolean drawFrosted(GuiGraphics graphics, int x1, int y1, int x2, int y2,
                                      float blurStrength) {
        float amount = VisualSettings.clamp(blurStrength / 100.0f, 0.0f, 1.0f);
        int encodedStrength = Math.round((0.28f + amount * 0.72f) * 255.0f);
        return drawSnapshot(graphics, frostedPipeline, x1, y1, x2, y2, encodedStrength);
    }

    /** Glassmorphism: medium scene blur, restrained dark tint, no refraction or frosted haze. */
    public static boolean drawGlassmorphism(GuiGraphics graphics, int x1, int y1, int x2, int y2) {
        // The shader uses this amount for a medium-radius kernel; alpha remains deliberately lower
        // than Liquid Glass so the sharp world still contributes to the final translucent surface.
        return drawSnapshot(graphics, glassmorphismPipeline, x1, y1, x2, y2,
                Math.round(0.46f * 255.0f));
    }

    private static boolean drawSnapshot(GuiGraphics graphics, RenderPipeline selectedPipeline,
                                        int x1, int y1, int x2, int y2, int encodedStrength) {
        if (vulkanSafeMode || selectedPipeline == null || backdropView == null || backdropSampler == null
                || backdropView.isClosed() || x2 - x1 < 8 || y2 - y1 < 8) return false;

        Matrix3x2f pose = new Matrix3x2f(graphics.pose());
        ScreenRectangle bounds = new ScreenRectangle(x1, y1, x2 - x1, y2 - y1)
                .transformAxisAligned(pose);
        BlitRenderState state = new BlitRenderState(
                selectedPipeline, TextureSetup.singleTexture(backdropView, backdropSampler), pose,
                x1, y1, x2, y2, 0.0f, 1.0f, 0.0f, 1.0f,
                (encodedStrength << 24) | 0x00FFFFFF, null, bounds
        );
        ((GuiGraphicsAccessor) graphics).apex$getGuiRenderState().submitBlitToCurrentLayer(state);
        return true;
    }

    private static void releaseBackdrop() {
        if (backdropView != null && !backdropView.isClosed()) backdropView.close();
        if (backdropTexture != null && !backdropTexture.isClosed()) backdropTexture.close();
        backdropView = null;
        backdropTexture = null;
        backdropSampler = null;
        backdropWidth = 0;
        backdropHeight = 0;
    }
}
