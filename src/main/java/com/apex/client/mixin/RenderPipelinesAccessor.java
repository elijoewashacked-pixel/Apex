package com.apex.client.mixin;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.renderer.RenderPipelines;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Reuses vanilla pipeline snippets for APEX's custom cosmetic aura pipeline. */
@Mixin(RenderPipelines.class)
public interface RenderPipelinesAccessor {
    @Accessor("GUI_TEXTURED_SNIPPET")
    static RenderPipeline.Snippet apex$getGuiTexturedSnippet() {
        throw new AssertionError("Accessor mixin not applied");
    }

    @Accessor("DEBUG_FILLED_SNIPPET")
    static RenderPipeline.Snippet apex$getDebugFilledSnippet() {
        throw new AssertionError("Accessor mixin not applied");
    }

    @Invoker("register")
    static RenderPipeline apex$register(RenderPipeline pipeline) {
        throw new AssertionError("Invoker mixin not applied");
    }
}
