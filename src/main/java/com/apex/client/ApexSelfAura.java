package com.apex.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Optional depth-tested cosmetic rings around the local player only. */
public final class ApexSelfAura {
    private static final int SEGMENTS = 48;

    private static boolean failed;
    private static boolean wasEnabled;
    private static boolean errorLogged;

    private ApexSelfAura() {}

    public static void register() {
        WorldRenderEvents.AFTER_ENTITIES.register(ApexSelfAura::render);
    }

    private static void render(WorldRenderContext context) {
        if (!VisualSettings.selfAuraEnabled) {
            // An off -> on transition is the user's explicit retry after a failure.
            wasEnabled = false;
            return;
        }

        if (!wasEnabled) {
            failed = false;
            errorLogged = false;
            wasEnabled = true;
        }
        if (failed) return;

        Minecraft client = Minecraft.getInstance();
        Player player = client.player;
        if (player == null || client.level == null || !player.isAlive()
                || player.isSpectator() || player.isRemoved()) {
            return;
        }

        try {
            renderAura(context, client, player);
        } catch (Throwable throwable) {
            failed = true;
            VisualSettings.selfAuraEnabled = false;
            wasEnabled = false;
            if (!errorLogged) {
                errorLogged = true;
                System.err.println("[Apex] Self aura disabled after render error: " + throwable);
                throwable.printStackTrace(System.err);
            }
        }
    }

    private static void renderAura(WorldRenderContext context, Minecraft client, Player player) {
        if (context == null || context.matrices() == null || context.consumers() == null) return;

        float intensity = VisualSettings.clamp(VisualSettings.selfAuraIntensity, 0.0f, 1.0f);
        if (intensity <= 0.01f) return;

        Vec3 camera = client.gameRenderer.getMainCamera().position();
        PoseStack matrices = context.matrices();
        matrices.pushPose();
        try {
            matrices.translate(player.getX() - camera.x, player.getY() - camera.y,
                    player.getZ() - camera.z);
            PoseStack.Pose pose = matrices.last();
            VertexConsumer lines = context.consumers().getBuffer(RenderTypes.LINES);

            double time = System.nanoTime() / 1_000_000_000.0;
            float spin = (float) (time * 0.62);
            drawRing(lines, pose, 0.82f, 0.035f, spin,
                    VisualSettings.accentColor, Math.round(180.0f * intensity), 1.35f);
            drawRing(lines, pose, 1.02f, 0.12f, -spin * 0.72f,
                    VisualSettings.secondaryColor, Math.round(125.0f * intensity), 1.10f);
            drawOrbitSparks(lines, pose, time, intensity);
        } finally {
            matrices.popPose();
        }
    }

    private static void drawRing(VertexConsumer lines, PoseStack.Pose pose,
                                 float radius, float y, float rotation,
                                 int color, int alpha, float lineWidth) {
        int red = (color >> 16) & 255;
        int green = (color >> 8) & 255;
        int blue = color & 255;
        for (int i = 0; i < SEGMENTS; i++) {
            double a0 = rotation + (Math.PI * 2.0 * i / SEGMENTS);
            double a1 = rotation + (Math.PI * 2.0 * (i + 1) / SEGMENTS);
            float x0 = (float) Math.cos(a0) * radius;
            float z0 = (float) Math.sin(a0) * radius;
            float x1 = (float) Math.cos(a1) * radius;
            float z1 = (float) Math.sin(a1) * radius;
            lines.addVertex(pose, x0, y, z0).setColor(red, green, blue, alpha)
                    .setNormal(pose, 0.0f, 1.0f, 0.0f).setLineWidth(lineWidth);
            lines.addVertex(pose, x1, y, z1).setColor(red, green, blue, alpha)
                    .setNormal(pose, 0.0f, 1.0f, 0.0f).setLineWidth(lineWidth);
        }
    }

    private static void drawOrbitSparks(VertexConsumer lines, PoseStack.Pose pose,
                                        double time, float intensity) {
        int red = (VisualSettings.accentColor >> 16) & 255;
        int green = (VisualSettings.accentColor >> 8) & 255;
        int blue = VisualSettings.accentColor & 255;
        float lineWidth = 1.25f;
        for (int i = 0; i < 8; i++) {
            double angle = time * 0.9 + i * (Math.PI / 4.0);
            float radius = 0.91f + 0.035f * (float) Math.sin(time * 1.7 + i);
            float x = (float) Math.cos(angle) * radius;
            float z = (float) Math.sin(angle) * radius;
            float y0 = 0.08f + 0.035f * (float) Math.sin(time * 1.6 + i * 0.7);
            float y1 = y0 + 0.075f + 0.045f * (float) Math.sin(time * 2.2 + i);
            int alpha = Math.round(205.0f * intensity);
            lines.addVertex(pose, x, y0, z).setColor(red, green, blue, alpha)
                    .setNormal(pose, 0.0f, 1.0f, 0.0f).setLineWidth(lineWidth);
            lines.addVertex(pose, x * 1.015f, y1, z * 1.015f).setColor(red, green, blue, alpha)
                    .setNormal(pose, 0.0f, 1.0f, 0.0f).setLineWidth(lineWidth);
        }
    }
}
