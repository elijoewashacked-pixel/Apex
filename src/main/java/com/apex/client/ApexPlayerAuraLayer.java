package com.apex.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.ArmorRenderer;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;

/**
 * Model-following aura overlay for the local avatar.
 *
 * This deliberately uses the same renderer feature-layer path as armor, rather than
 * approximating the player with a world-space cylinder. The shell model is slightly
 * expanded and copies the live player model's part transforms every render.
 */
public final class ApexPlayerAuraLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    private static final float SHELL_DEFORMATION = 0.022f;

    private final PlayerModel wideShell;
    private final PlayerModel slimShell;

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
        wideShell = createShell(false);
        slimShell = createShell(true);
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int packedLight,
                       AvatarRenderState state, float yRot, float xRot) {
        if (!VisualSettings.selfAuraEnabled || state == null || state.isInvisibleToPlayer || state.isSpectator) {
            return;
        }

        Minecraft client = Minecraft.getInstance();
        if (client.player == null || state.id != client.player.getId()) {
            return;
        }

        ApexAuraStyle style = ApexAuraStyle.fromIndex(VisualSettings.selfAuraStyle);
        PlayerModel source = getParentModel();
        Identifier texture = ApexAuraSkinTexture.update(
                style, VisualSettings.accentColor, VisualSettings.secondaryColor);

        if (style == ApexAuraStyle.GLASS_FORM) {
            boolean slim = state.skin != null && state.skin.model() == PlayerModelType.SLIM;
            ApexRoundedGlassGeometry.submit(
                    source, poseStack, collector,
                    RenderTypes.entityTranslucent(texture), packedLight, slim);
            return;
        }

        PlayerModel shell = state.skin != null && state.skin.model() == PlayerModelType.SLIM
                ? slimShell : wideShell;
        copyVisibleParts(source, shell);

        ArmorRenderer.submitTransformCopyingModel(
                source, state,
                shell, state,
                false,
                collector,
                poseStack,
                RenderTypes.entityTranslucentEmissive(texture),
                packedLight,
                OverlayTexture.NO_OVERLAY,
                0xFFFFFFFF,
                null,
                0,
                null
        );
    }

    private static PlayerModel createShell(boolean slim) {
        var mesh = PlayerModel.createMesh(new CubeDeformation(SHELL_DEFORMATION), slim);
        var root = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        PlayerModel model = new PlayerModel(root, slim);
        model.setAllVisible(true);
        return model;
    }

    private static void copyVisibleParts(PlayerModel source, PlayerModel target) {
        target.setAllVisible(true);
        target.head.visible = source.head.visible;
        target.hat.visible = source.hat.visible;
        target.body.visible = source.body.visible;
        target.rightArm.visible = source.rightArm.visible;
        target.leftArm.visible = source.leftArm.visible;
        target.rightLeg.visible = source.rightLeg.visible;
        target.leftLeg.visible = source.leftLeg.visible;
        target.jacket.visible = source.jacket.visible;
        target.rightSleeve.visible = source.rightSleeve.visible;
        target.leftSleeve.visible = source.leftSleeve.visible;
        target.rightPants.visible = source.rightPants.visible;
        target.leftPants.visible = source.leftPants.visible;
    }
}
