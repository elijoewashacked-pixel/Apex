package com.apex.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;

/**
 * The only style that alters the local player model is Glass Form.
 * All other auras are world-space effects, so they must never paint a second
 * full-body texture over the player's real skin.
 */
public final class ApexPlayerAuraLayer extends RenderLayer<AvatarRenderState, PlayerModel> {

    public static void register() {
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register(
                (entityType, entityRenderer, registrationHelper, context) -> {
                    if (entityRenderer instanceof AvatarRenderer<?> avatarRenderer) {
                        @SuppressWarnings({"rawtypes", "unchecked"})
                        RenderLayerParent<AvatarRenderState, PlayerModel> parent =
                                (RenderLayerParent) avatarRenderer;
                        registrationHelper.register(new ApexPlayerAuraLayer(parent));
                    }
                });
    }

    private ApexPlayerAuraLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
        super(parent);
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int packedLight,
                       AvatarRenderState state, float yRot, float xRot) {
        if (!VisualSettings.selfAuraEnabled || state == null
                || state.isInvisibleToPlayer || state.isSpectator) {
            return;
        }

        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.options.getCameraType().isFirstPerson()
                || state.id != client.player.getId()) return;

        ApexAuraStyle style = ApexAuraStyle.fromIndex(VisualSettings.selfAuraStyle);
        // Rings, ribbons, smoke and sparks are drawn around the player in world space.
        // Do not add a full-body overlay for those effects.
        if (style != ApexAuraStyle.GLASS_FORM) return;

        PlayerModel source = getParentModel();
        Identifier texture = ApexAuraSkinTexture.update(
                style, VisualSettings.accentColor, VisualSettings.secondaryColor);
        boolean slim = state.skin != null && state.skin.model() == PlayerModelType.SLIM;

        ApexRoundedGlassGeometry.submit(
                source, poseStack, collector,
                RenderTypes.entityTranslucent(texture), packedLight, slim);
    }
}
