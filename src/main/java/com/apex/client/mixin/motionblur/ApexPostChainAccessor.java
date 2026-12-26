package com.apex.client.mixin.motionblur;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;
import java.util.Map;

@Mixin(PostChain.class)
public interface ApexPostChainAccessor {
    @Accessor("passes")
    List<PostPass> apex$getPasses();

    @Accessor("persistentTargets")
    Map<Identifier, RenderTarget> apex$getPersistentTargets();
}