package com.apex.client.gui;

import com.apex.client.VisualSettings;
import com.apex.client.mixin.GuiGraphicsAccessor;
import com.apex.client.mixin.RenderPipelinesAccessor;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.state.BlitRenderState;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2f;

/**
 * Cached signed-distance-field GUI surface renderer.
 *
 * Each rounded component is submitted as one textured quad. The shader evaluates
 * the rounded-rectangle distance field and derives antialiasing from screen-space
 * derivatives, so corners remain smooth at every GUI scale and output resolution.
 */
public final class ApexSoftShapes {
    private static final Identifier PIPELINE_ID =
            Identifier.fromNamespaceAndPath("apex", "soft_shape");
    private static final Identifier MASK_ID =
            Identifier.fromNamespaceAndPath("apex", "textures/gui/soft_shape_mask");

    private static RenderPipeline pipeline;
    private static GpuTextureView maskView;
    private static GpuSampler maskSampler;
    private static boolean failed;

    private ApexSoftShapes() {
        throw new UnsupportedOperationException("Utility class");
    }

    public static void initialize() {
        if (pipeline != null || failed) return;
        try {
            pipeline = RenderPipelinesAccessor.apex$register(
                    RenderPipeline.builder(RenderPipelinesAccessor.apex$getGuiTexturedSnippet())
                            .withLocation(PIPELINE_ID)
                            .withFragmentShader(Identifier.fromNamespaceAndPath("apex", "core/soft_shape"))
                            .withBlend(BlendFunction.TRANSLUCENT)
                            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                            .withDepthWrite(false)
                            .withCull(false)
                            .build()
            );

            NativeImage pixel = new NativeImage(NativeImage.Format.RGBA, 1, 1, false);
            pixel.setPixelABGR(0, 0, 0xFFFFFFFF);
            DynamicTexture mask = new DynamicTexture(() -> "APEX Soft UI SDF mask", pixel);
            Minecraft.getInstance().getTextureManager().register(MASK_ID, mask);
            maskView = mask.getTextureView();
            maskSampler = RenderSystem.getSamplerCache().getSampler(
                    AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE,
                    FilterMode.LINEAR, FilterMode.LINEAR, true
            );
        } catch (Throwable throwable) {
            failed = true;
            pipeline = null;
            maskView = null;
            maskSampler = null;
            System.err.println("[Apex] Soft UI SDF initialization failed; using vanilla filled surfaces: "
                    + throwable.getMessage());
        }
    }

    public static void drawRounded(GuiGraphics graphics, int x1, int y1, int x2, int y2,
                                   int requestedRadius, int color) {
        if (graphics == null || x2 <= x1 || y2 <= y1 || (color >>> 24) == 0) return;
        initialize();
        if (pipeline == null || maskView == null || maskSampler == null || maskView.isClosed()) {
            graphics.fill(x1, y1, x2, y2, color);
            return;
        }

        int width = x2 - x1;
        int height = y2 - y1;
        int maxRadius = Math.max(0, Math.min(width, height) / 2);
        int radiusByPreference = switch (VisualSettings.cornerRadiusMode) {
            case 0 -> Math.min(3, maxRadius);
            case 2 -> maxRadius;
            default -> requestedRadius;
        };
        int radius = Math.max(0, Math.min(radiusByPreference, maxRadius));

        Matrix3x2f pose = new Matrix3x2f(graphics.pose());
        ScreenRectangle bounds = new ScreenRectangle(x1, y1, width, height)
                .transformAxisAligned(pose);
        // u0/u1 encode the pixel radius while preserving a unit-wide interpolated
        // coordinate. The fragment shader recovers the radius with floor(u).
        BlitRenderState state = new BlitRenderState(
                pipeline,
                TextureSetup.singleTexture(maskView, maskSampler),
                pose,
                x1, y1, x2, y2,
                (float) radius, (float) radius + 1.0f,
                0.0f, 1.0f,
                color,
                null,
                bounds
        );
        ((GuiGraphicsAccessor) graphics).apex$getGuiRenderState().submitBlitToCurrentLayer(state);
    }
}
