package com.apex.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.IntBuffer;

/**
 * Optional VulkanMod compatibility recovery.
 *
 * VulkanMod 0.6.8 can receive VK_ERROR_OUT_OF_DATE_KHR during swap-chain
 * acquisition (commonly after a window/display change) and then still read
 * the undefined image-index output buffer. Apex discards that frame, lets
 * VulkanMod recreate the swap chain at the next frame boundary, and keeps
 * rendering accessors on the last valid image until recreation completes.
 */
@Pseudo
@Mixin(targets = "net.vulkanmod.vulkan.Renderer", remap = false)
public abstract class VulkanRendererCompatMixin {
    @Unique
    private static final int APEX_VK_SUCCESS = 0;
    @Unique
    private static final int APEX_VK_SUBOPTIMAL_KHR = 1000001003;
    @Unique
    private static final int APEX_VK_ERROR_OUT_OF_DATE_KHR = -1000001004;

    @Unique
    private static boolean apex$swapChainAcquireFailed;
    @Unique
    private static int apex$lastValidImageIndex;

    @Redirect(
            method = "beginFrame",
            at = @At(
                    value = "INVOKE",
                    target = "Lorg/lwjgl/vulkan/KHRSwapchain;vkAcquireNextImageKHR(Lorg/lwjgl/vulkan/VkDevice;JJJJLjava/nio/IntBuffer;)I",
                    remap = false
            ),
            remap = false
    )
    private int apex$trackSwapChainAcquire(
            @Coerce Object device,
            long swapChainHandle,
            long timeout,
            long semaphore,
            long fence,
            IntBuffer imageIndex
    ) {
        int result = apex$invokeAcquire(device, swapChainHandle, timeout, semaphore, fence, imageIndex);
        if (result == APEX_VK_ERROR_OUT_OF_DATE_KHR) {
            apex$swapChainAcquireFailed = true;
        } else if (result == APEX_VK_SUCCESS || result == APEX_VK_SUBOPTIMAL_KHR) {
            int acquiredIndex = imageIndex.get(0);
            if (acquiredIndex >= 0) apex$lastValidImageIndex = acquiredIndex;
        }
        return result;
    }

    @Inject(
            method = "getCurrentImage",
            at = @At("HEAD"),
            cancellable = true,
            remap = false
    )
    private static void apex$useLastValidImage(CallbackInfoReturnable<Integer> callback) {
        if (apex$swapChainAcquireFailed) {
            callback.setReturnValue(apex$lastValidImageIndex);
        }
    }

    @Inject(
            method = "submitFrame",
            at = @At("HEAD"),
            cancellable = true,
            remap = false
    )
    private void apex$discardFrameWithoutAcquiredImage(CallbackInfo callback) {
        if (!apex$swapChainAcquireFailed) return;
        apex$setSwapChainAcquired(false);
        callback.cancel();
    }

    @Inject(
            method = "flushCmds",
            at = @At("HEAD"),
            cancellable = true,
            remap = false
    )
    private void apex$discardFlushWithoutAcquiredImage(CallbackInfo callback) {
        if (apex$swapChainAcquireFailed) callback.cancel();
    }

    @Inject(
            method = "beginFrame",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/vulkanmod/vulkan/Renderer;recreateSwapChain()V",
                    shift = At.Shift.AFTER,
                    remap = false
            ),
            remap = false
    )
    private void apex$clearRecoveryStateAfterRecreation(CallbackInfo callback) {
        if (apex$swapChainAcquireFailed) {
            apex$swapChainAcquireFailed = false;
            apex$lastValidImageIndex = 0;
        }
    }

    @Unique
    private static int apex$invokeAcquire(
            Object device,
            long swapChainHandle,
            long timeout,
            long semaphore,
            long fence,
            IntBuffer imageIndex
    ) {
        try {
            Class<?> api = Class.forName("org.lwjgl.vulkan.KHRSwapchain");
            for (Method method : api.getMethods()) {
                Class<?>[] parameters = method.getParameterTypes();
                if (!method.getName().equals("vkAcquireNextImageKHR")
                        || !Modifier.isStatic(method.getModifiers())
                        || parameters.length != 6
                        || !parameters[0].isInstance(device)
                        || parameters[1] != long.class
                        || parameters[2] != long.class
                        || parameters[3] != long.class
                        || parameters[4] != long.class
                        || parameters[5] != IntBuffer.class) {
                    continue;
                }
                Object value = method.invoke(null, device, swapChainHandle,
                        timeout, semaphore, fence, imageIndex);
                return ((Number) value).intValue();
            }
            throw new NoSuchMethodException("KHRSwapchain.vkAcquireNextImageKHR(VkDevice, long, long, long, long, IntBuffer)");
        } catch (InvocationTargetException exception) {
            Throwable cause = exception.getCause();
            if (cause instanceof RuntimeException runtime) throw runtime;
            if (cause instanceof Error error) throw error;
            throw new IllegalStateException("Vulkan swap-chain acquisition failed.", cause);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Could not call Vulkan swap-chain acquisition.", exception);
        }
    }

    @Unique
    private void apex$setSwapChainAcquired(boolean acquired) {
        try {
            Object swapChain = apex$getField(this, "swapChain");
            Method setter = swapChain.getClass().getMethod("setAcquired", boolean.class);
            setter.invoke(swapChain, acquired);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Could not reset VulkanMod's swap-chain acquired state.", exception);
        }
    }

    @Unique
    private static Object apex$getField(Object owner, String name) throws ReflectiveOperationException {
        Field field = owner.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(owner);
    }
}
