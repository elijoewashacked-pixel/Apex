package com.apex.client;

import com.apex.client.config.ClientConfig;
import com.apex.client.mixin.motionblur.ApexPostChainAccessor;
import com.apex.client.mixin.motionblur.ApexPostPassAccessor;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import java.util.Map;

/**
 * Optional temporal world blur. The scene is blended with the previous world
 * frame through Minecraft's post-processing/RHI path; HUD and GUI are rendered
 * afterwards and therefore remain sharp.
 */
public final class ApexMotionBlur {
    private static final Logger LOGGER = LoggerFactory.getLogger("Apex/MotionBlur");
    private static final Identifier EFFECT_ID =
            Identifier.fromNamespaceAndPath("apex", "motion_blur");
    private static final Identifier HISTORY_ID =
            Identifier.fromNamespaceAndPath("apex", "history");
    private static final String SETTINGS_UNIFORM = "ApexMotionBlurSettings";
    private static final ByteBuffer UNIFORM_DATA =
            ByteBuffer.allocateDirect(16).order(ByteOrder.nativeOrder());

    private static GpuBuffer uniformBuffer;
    private static ClientLevel lastLevel;
    private static String lastDimension = "";
    private static int lastWidth = -1;
    private static int lastHeight = -1;
    private static boolean wasActive;
    private static boolean historyNeedsReset = true;
    private static boolean failureReported;

    private ApexMotionBlur() {}

    /**
     * The temporal post-chain is only enabled on the standard Minecraft renderer.
     * VulkanMod supplies a different GPU backend, and this custom persistent-target
     * pass is not safe to assume compatible with it.
     */
    public static boolean isRendererSupported() {
        return !FabricLoader.getInstance().isModLoaded("vulkanmod");
    }

    /** Fail closed on Vulkan so an old saved ON setting cannot enter the custom post-chain. */
    public static void enforceRendererCompatibility() {
        if (isRendererSupported()) return;
        wasActive = false;
        historyNeedsReset = true;
        if (VisualSettings.motionBlurEnabled) {
            VisualSettings.motionBlurEnabled = false;
            LOGGER.warn("World motion blur was disabled because VulkanMod is installed; Apex's temporal post-chain is not enabled on the Vulkan renderer.");
            ClientConfig.save();
        }
    }

    public static void render(Minecraft client, GraphicsResourceAllocator allocator,
                              boolean renderWorld) {
        enforceRendererCompatibility();
        if (!isRendererSupported()) return;
        float strength = VisualSettings.clamp(VisualSettings.motionBlurStrength, 0.0f, 0.88f);
        boolean active = VisualSettings.motionBlurEnabled && strength > 0.001f
                && renderWorld && client.level != null && client.player != null
                && client.screen == null && !client.isPaused();

        if (!active) {
            if (wasActive) historyNeedsReset = true;
            wasActive = false;
            return;
        }

        RenderTarget mainTarget = client.getMainRenderTarget();
        if (mainTarget == null || mainTarget.getColorTexture() == null) {
            historyNeedsReset = true;
            wasActive = false;
            return;
        }

        String dimension = client.level.dimension().identifier().toString();
        boolean reset = historyNeedsReset || !wasActive || lastLevel != client.level
                || !lastDimension.equals(dimension)
                || lastWidth != mainTarget.width || lastHeight != mainTarget.height;

        try {
            ShaderManager shaderManager = client.getShaderManager();
            PostChain chain = shaderManager.getPostChain(EFFECT_ID, LevelTargetBundle.MAIN_TARGETS);
            if (chain == null) {
                historyNeedsReset = true;
                wasActive = false;
                return;
            }

            ensureUniformBuffer();
            installDynamicUniform(chain);
            uploadStrength(strength);

            if (reset) clearHistory(chain);
            chain.process(mainTarget, allocator);

            lastLevel = client.level;
            lastDimension = dimension;
            lastWidth = mainTarget.width;
            lastHeight = mainTarget.height;
            wasActive = true;
            historyNeedsReset = false;
            failureReported = false;
        } catch (RuntimeException | LinkageError failure) {
            wasActive = false;
            historyNeedsReset = true;
            if (!failureReported) {
                LOGGER.error("Apex motion blur could not run through Minecraft's post-processing renderer; disabling this optional effect for the session.", failure);
                failureReported = true;
            }
            VisualSettings.motionBlurEnabled = false;
        }
    }

    private static void ensureUniformBuffer() {
        if (uniformBuffer == null || uniformBuffer.isClosed()) {
            uniformBuffer = RenderSystem.getDevice().createBuffer(
                    () -> "Apex motion blur settings",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
                    16L);
        }
    }

    private static void installDynamicUniform(PostChain chain) {
        ensureUniformBuffer();
        List<PostPass> passes = ((ApexPostChainAccessor) chain).apex$getPasses();
        boolean found = false;

        for (PostPass pass : passes) {
            Map<String, GpuBuffer> uniforms =
                    ((ApexPostPassAccessor) pass).apex$getCustomUniforms();
            if (!uniforms.containsKey(SETTINGS_UNIFORM)) continue;

            GpuBuffer previous = uniforms.put(SETTINGS_UNIFORM, uniformBuffer);
            if (previous != null && previous != uniformBuffer && !previous.isClosed()) {
                previous.close();
            }
            found = true;
        }

        if (!found) {
            throw new IllegalStateException("The Apex motion-blur post effect is missing its settings uniform.");
        }
    }

    private static void uploadStrength(float strength) {
        ensureUniformBuffer();
        UNIFORM_DATA.clear();
        UNIFORM_DATA.putFloat(strength);
        UNIFORM_DATA.putFloat(0.0f);
        UNIFORM_DATA.putFloat(0.0f);
        UNIFORM_DATA.putFloat(0.0f);
        UNIFORM_DATA.flip();
        RenderSystem.getDevice().createCommandEncoder()
                .writeToBuffer(uniformBuffer.slice(), UNIFORM_DATA);
    }

    private static void clearHistory(PostChain chain) {
        Map<Identifier, RenderTarget> targets =
                ((ApexPostChainAccessor) chain).apex$getPersistentTargets();
        RenderTarget history = targets.get(HISTORY_ID);
        if (history == null || history.getColorTexture() == null) {
            // A newly allocated persistent target is cleared by its descriptor.
            return;
        }
        RenderSystem.getDevice().createCommandEncoder()
                .clearColorTexture(history.getColorTexture(), 0x00000000);
    }

    /** Marks the previous-frame image invalid after a settings/world transition. */
    public static void requestHistoryReset() {
        historyNeedsReset = true;
    }

    /** Called when Minecraft disposes the GameRenderer. PostPass owns the GPU buffer. */
    public static void onRendererClose() {
        uniformBuffer = null;
        lastLevel = null;
        lastDimension = "";
        lastWidth = -1;
        lastHeight = -1;
        wasActive = false;
        historyNeedsReset = true;
    }
}