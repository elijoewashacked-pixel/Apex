package com.apex.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Depth-tested cosmetic aura for the local player.
 *
 * DEBUG_QUADS uses the POSITION_COLOR quad format and translucent blending with depth writes
 * disabled; LINES uses POSITION_COLOR_NORMAL_LINE_WIDTH, so each submitted line vertex carries
 * its own line-width element for Minecraft 1.21.11.
 */
public final class ApexSelfAura {
    private static final int LINE_SEGMENTS = 48;
    private static final int GLOW_SEGMENTS = 36;
    private static final int GLOW_BANDS = 5;
    private static final int STREAKS = 10;

    private static boolean failed;
    private static boolean wasEnabled;
    private static boolean errorLogged;

    private ApexSelfAura() {}

    public static void register() {
        WorldRenderEvents.AFTER_ENTITIES.register(ApexSelfAura::render);
    }

    private static void render(WorldRenderContext context) {
        if (!VisualSettings.selfAuraEnabled) {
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
        if (client == null || player == null || client.level == null
                || !player.isAlive() || player.isSpectator() || player.isRemoved()) {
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
        Vec3 playerPosition = player.position();
        double distance = Math.sqrt(playerPosition.distanceToSqr(camera));
        // Lines are already screen-space sized, but this compensates for far-view readability.
        float distanceWidth = 3.4f + (float) Math.min(2.6, distance * 0.045);
        float lineWidth = Math.max(3.0f, distanceWidth * intensity);
        float size = intensity;

        PoseStack matrices = context.matrices();
        matrices.pushPose();
        try {
            matrices.translate(player.getX() - camera.x, player.getY() - camera.y,
                    player.getZ() - camera.z);
            PoseStack.Pose pose = matrices.last();
            VertexConsumer lines = context.consumers().getBuffer(RenderTypes.LINES);
            VertexConsumer quads = context.consumers().getBuffer(RenderTypes.debugQuads());

            double time = System.nanoTime() / 1_000_000_000.0;
            float pulse = 1.0f + 0.045f * (float) Math.sin(time * 2.25);
            float spin = (float) (time * 0.72);

            // Broad translucent halos are drawn first; each ring fades at both radial edges.
            drawGlowRing(quads, pose, 0.72f * size * pulse, 0.045f * size,
                    spin, VisualSettings.accentColor, intensity);
            drawGlowRing(quads, pose, 0.91f * size * (1.0f - 0.025f * (pulse - 1.0f)),
                    0.052f * size, -spin * 0.78f, VisualSettings.secondaryColor, intensity);
            drawGlowRing(quads, pose, 1.10f * size * pulse, 0.040f * size,
                    spin * 0.56f, VisualSettings.accentColor, intensity * 0.92f);

            // Three bright concentric rings sit just above the floor to avoid z-fighting.
            int accent = opaque(VisualSettings.accentColor);
            int secondary = opaque(VisualSettings.secondaryColor);
            drawRing(lines, pose, 0.72f * size * pulse, 0.038f * size,
                    spin, accent, Math.round(224.0f * intensity), lineWidth);
            drawRing(lines, pose, 0.91f * size, 0.082f * size,
                    -spin * 0.78f, secondary, Math.round(224.0f * intensity), lineWidth);
            drawRing(lines, pose, 1.10f * size * pulse, 0.13f * size,
                    spin * 0.56f, accent, Math.round(216.0f * intensity), lineWidth * 0.94f);

            // Rising moving streaks give the effect visible height from side-on camera angles.
            drawRisingStreaks(lines, pose, time, intensity, lineWidth, secondary);
        } finally {
            matrices.popPose();
        }
    }

    private static void drawGlowRing(VertexConsumer quads, PoseStack.Pose pose,
                                     float radius, float bandWidth, float rotation,
                                     int color, float intensity) {
        int red = (color >> 16) & 255;
        int green = (color >> 8) & 255;
        int blue = color & 255;
        float lift = 0.026f + bandWidth * 0.12f;
        for (int band = 0; band < GLOW_BANDS; band++) {
            float t0 = band / (float) GLOW_BANDS;
            float t1 = (band + 1) / (float) GLOW_BANDS;
            float mid = (t0 + t1) * 0.5f;
            float falloff = (float) Math.sin(Math.PI * mid);
            int alpha = Math.round(92.0f * falloff * intensity); // 0.36 peak alpha at full intensity.
            float inner = radius - bandWidth * 0.5f + bandWidth * t0;
            float outer = radius - bandWidth * 0.5f + bandWidth * t1;
            for (int segment = 0; segment < GLOW_SEGMENTS; segment++) {
                double a0 = rotation + Math.PI * 2.0 * segment / GLOW_SEGMENTS;
                double a1 = rotation + Math.PI * 2.0 * (segment + 1) / GLOW_SEGMENTS;
                float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
                float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
                quad(quads, pose,
                        inner * c0, lift, inner * s0,
                        inner * c1, lift, inner * s1,
                        outer * c1, lift, outer * s1,
                        outer * c0, lift, outer * s0,
                        red, green, blue, alpha);
            }
        }
    }

    private static void quad(VertexConsumer consumer, PoseStack.Pose pose,
                             float x0, float y0, float z0, float x1, float y1, float z1,
                             float x2, float y2, float z2, float x3, float y3, float z3,
                             int red, int green, int blue, int alpha) {
        consumer.addVertex(pose, x0, y0, z0).setColor(red, green, blue, alpha);
        consumer.addVertex(pose, x1, y1, z1).setColor(red, green, blue, alpha);
        consumer.addVertex(pose, x2, y2, z2).setColor(red, green, blue, alpha);
        consumer.addVertex(pose, x3, y3, z3).setColor(red, green, blue, alpha);
    }

    private static void drawRing(VertexConsumer lines, PoseStack.Pose pose,
                                 float radius, float y, float rotation,
                                 int color, int alpha, float lineWidth) {
        int red = (color >> 16) & 255;
        int green = (color >> 8) & 255;
        int blue = color & 255;
        for (int i = 0; i < LINE_SEGMENTS; i++) {
            double a0 = rotation + Math.PI * 2.0 * i / LINE_SEGMENTS;
            double a1 = rotation + Math.PI * 2.0 * (i + 1) / LINE_SEGMENTS;
            float x0 = (float) Math.cos(a0) * radius;
            float z0 = (float) Math.sin(a0) * radius;
            float x1 = (float) Math.cos(a1) * radius;
            float z1 = (float) Math.sin(a1) * radius;
            line(lines, pose, x0, y, z0, x1, y, z1, red, green, blue, alpha, lineWidth);
        }
    }

    private static void drawRisingStreaks(VertexConsumer lines, PoseStack.Pose pose,
                                          double time, float intensity, float lineWidth, int color) {
        int red = (color >> 16) & 255;
        int green = (color >> 8) & 255;
        int blue = color & 255;
        for (int i = 0; i < STREAKS; i++) {
            double angle = time * 0.62 + i * Math.PI * 2.0 / STREAKS;
            float phase = (float) ((time * 0.42 + i * 0.173) % 1.0);
            float height = 0.22f + phase * 1.05f;
            float radius = (0.78f + 0.12f * (float) Math.sin(time * 1.4 + i)) * intensity;
            float x = (float) Math.cos(angle) * radius;
            float z = (float) Math.sin(angle) * radius;
            float alphaFade = (float) Math.sin(Math.PI * phase);
            int alpha = Math.round(220.0f * intensity * (0.45f + 0.55f * alphaFade));
            line(lines, pose, x, 0.045f * intensity, z,
                    x * 0.94f, height, z * 0.94f,
                    red, green, blue, alpha, lineWidth);
        }
    }

    private static void line(VertexConsumer lines, PoseStack.Pose pose,
                             float x0, float y0, float z0, float x1, float y1, float z1,
                             int red, int green, int blue, int alpha, float width) {
        lines.addVertex(pose, x0, y0, z0).setColor(red, green, blue, alpha)
                .setNormal(pose, 0.0f, 1.0f, 0.0f).setLineWidth(width);
        lines.addVertex(pose, x1, y1, z1).setColor(red, green, blue, alpha)
                .setNormal(pose, 0.0f, 1.0f, 0.0f).setLineWidth(width);
    }

    private static int opaque(int color) {
        return color | 0xFF000000;
    }
}
