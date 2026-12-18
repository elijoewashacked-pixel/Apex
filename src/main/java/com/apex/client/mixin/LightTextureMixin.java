package com.apex.client.mixin;

import com.apex.client.VisualSettings;
import com.mojang.blaze3d.buffers.Std140Builder;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import net.minecraft.client.renderer.LightTexture;

/**
 * Forces the world lightmap's ambient contribution to white while enabled.
 * This is a true lightmap override, not a potion or a temporary gamma slider edit.
 * It does not alter options.txt and remains active behind chat and other GUIs.
 */
@Mixin(LightTexture.class)
public abstract class LightTextureMixin {
    @ModifyArg(
            method = "updateLightTexture(F)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/mojang/blaze3d/buffers/Std140Builder;putFloat(F)Lcom/mojang/blaze3d/buffers/Std140Builder;",
                    ordinal = 0
            ),
            index = 0
    )
    private float apex$forceAmbientLight(float original) {
        return VisualSettings.fullbrightEnabled ? 1.0F : original;
    }

    @ModifyArg(
            method = "updateLightTexture(F)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/mojang/blaze3d/buffers/Std140Builder;putVec3(Lorg/joml/Vector3fc;)Lcom/mojang/blaze3d/buffers/Std140Builder;",
                    ordinal = 1
            ),
            index = 0
    )
    private Vector3fc apex$forceAmbientColor(Vector3fc original) {
        return VisualSettings.fullbrightEnabled ? new Vector3f(1.0F) : original;
    }
}
