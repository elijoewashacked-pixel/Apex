package com.apex.client;

import com.apex.client.mixin.GuiGraphicsAccessor;
import com.apex.client.mixin.RenderPipelinesAccessor;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.BlendFunction;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.GpuSampler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.state.TexturedQuadGuiElementRenderState;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2f;

/**
 * Shader-backed liquid glass using a per-frame GPU copy of the live scene.
 * Each large panel applies rounded masking, lens refraction, local frost blur,
 * restrained chromatic separation and specular edge lighting. No CPU pixel readback.
 */
public final class ApexLiquidGlass {
    private static final Identifier PIPELINE_ID = Identifier.fromNamespaceAndPath("apex", "liquid_glass");
    private static final Identifier FRAGMENT_SHADER = Identifier.fromNamespaceAndPath("apex", "core/liquid_glass");

    private static RenderPipeline pipeline;
    private static GpuTexture backdropTexture;
    private static GpuTextureView backdropView;
    private static GpuSampler backdropSampler;
    private static int backdropWidth;
    private static int backdropHeight;
    private static boolean warningLogged;

    private ApexLiquidGlass() {}

    public static void initialize() {
        if (pipeline != null) return;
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

    /** Capture the world framebuffer before any glass surfaces are submitted. */
    public static void captureBackdrop() {
        if (!VisualSettings.liquidGlassEnabled || pipeline == null || !RenderSystem.isOnRenderThread()) return;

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
                        "APEX liquid glass scene snapshot",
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
                System.err.println("[Apex] Liquid Glass capture unavailable; using regular glass fallback: "
                        + exception.getMessage());
            }
            releaseBackdrop();
        }
    }

    /** Queues a custom textured GUI quad; false tells the caller to use its fallback surface. */
    public static boolean draw(GuiGraphics graphics, int x1, int y1, int x2, int y2,
                               float strength) {
        if (pipeline == null || backdropView == null || backdropSampler == null
                || backdropView.isClosed() || x2 - x1 < 8 || y2 - y1 < 8) return false;

        float level = VisualSettings.clamp(strength, 0.25f, 1.35f);
        int alpha = Math.max(1, Math.min(255, Math.round((0.70f + 0.22f * level) * 255.0f)));
        Matrix3x2f pose = new Matrix3x2f(graphics.pose());
        ScreenRectangle bounds = new ScreenRectangle(x1, y1, x2 - x1, y2 - y1)
                .transformAxisAligned(pose);
        TexturedQuadGuiElementRenderState state = new TexturedQuadGuiElementRenderState(
                pipeline, TextureSetup.of(backdropView, backdropSampler), pose,
                x1, y1, x2, y2, 0.0f, 1.0f, 0.0f, 1.0f,
                (alpha << 24) | 0x00FFFFFF, null, bounds
        );
        ((GuiGraphicsAccessor) graphics).apex$getGuiRenderState().addSimpleElement(state);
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
