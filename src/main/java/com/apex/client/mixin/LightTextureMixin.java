package com.apex.client.mixin;

import com.apex.client.VisualSettings;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.renderer.LightTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Overrides only the gamma value supplied to the world lightmap shader.
 * It leaves the user's saved video-settings gamma untouched, so opening chat
 * or another GUI cannot reset the effect.
 */
@Mixin(LightTexture.class)
public abstract class LightTextureMixin {
    @Redirect(
            method = "updateLightTexture(F)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/OptionInstance;get()Ljava/lang/Object;"
            )
    )
    private Object apex$overrideLightmapGamma(OptionInstance<?> gammaOption) {
        if (VisualSettings.fullbrightEnabled) {
            return Double.valueOf(VisualSettings.fullbrightStrength);
        }
        return gammaOption.get();
    }
}
