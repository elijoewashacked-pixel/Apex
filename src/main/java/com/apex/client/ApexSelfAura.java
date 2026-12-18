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
 * Four local-player cosmetic auras. All quads use the 1.21.11 DEBUG_QUADS pipeline
 * (POSITION_COLOR, translucent blend, depth testing, no depth writes). All outlines use
 * LINES_TRANSLUCENT (POSITION_COLOR_NORMAL_LINE_WIDTH); every submitted line vertex sets
 * its own line-width element, as required by the 1.21.11 vertex format.
 */
public final class ApexSelfAura {
    private static final int RING_SEGMENTS = 56;
    private static final int GLOW_BANDS = 5;
    private static final int GOLD_RIBBONS = 4;
    private static final int GOLD_RIBBON_SEGMENTS = 28;
    private static final int SHELL_SEGMENTS = 24;
    private static final int SOUND_BARS = 32;
    private static final int SPARKLES = 12;

    private static boolean failed;
    private static boolean wasEnabled;
    private static boolean errorLogged;

    private ApexSelfAura() {}

    public static void register() {
        WorldRenderEvents.AFTER_ENTITIES.register(ApexSelfAura::render);
    }

    private static void render(WorldRenderContext context) {
        if (!VisualSettings.selfAuraEnabled) {
            // Toggling off clears the failure latch; the next on transition is a clean retry.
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
        if (client.level == null || player == null || !player.isAlive()
                || player.isRemoved() || player.isSpectator()) {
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
        if (intensity <= 0.001f) return;

        float partialTick = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 position = player.getPosition(partialTick);
        Vec3 camera = client.gameRenderer.getMainCamera().position();
        double distance = Math.sqrt(position.distanceToSqr(camera));
        // Screen-space line width cannot collapse to a one-pixel hairline at long distances.
        float lineWidth = Math.max(3.2f, Math.min(6.2f, 3.35f + (float) distance * 0.035f));
        float size = intensity;
        double gameSeconds = (client.level.getGameTime() + partialTick) / 20.0;
        boolean firstPerson = client.options.getCameraType().isFirstPerson();

        PoseStack matrices = context.matrices();
        matrices.pushPose();
        try {
            matrices.translate(position.x - camera.x, position.y - camera.y, position.z - camera.z);
            PoseStack.Pose pose = matrices.last();
            VertexConsumer quads = context.consumers().getBuffer(RenderTypes.debugQuads());
            VertexConsumer lines = context.consumers().getBuffer(RenderTypes.linesTranslucent());

            ApexAuraStyle style = ApexAuraStyle.fromIndex(VisualSettings.selfAuraStyle);
            switch (style) {
                case RINGS -> renderRings(quads, lines, pose, gameSeconds, intensity, size,
                        lineWidth, firstPerson);
                case GOLD_REDEMPTION -> renderGoldRedemption(quads, lines, pose, position, camera,
                        gameSeconds, intensity, size, lineWidth, firstPerson);
                case DARK_CELESTIA -> renderDarkCelestia(quads, lines, pose, gameSeconds,
                        intensity, size, lineWidth, firstPerson);
                case SOUNDPHILE_HEAVEN -> renderSoundPhileHeaven(quads, lines, pose, gameSeconds,
                        intensity, size, lineWidth);
            }
        } finally {
            matrices.popPose();
        }
    }

    // -------------------------------------------------------------------------
    // 1. Rings: three bright concentric floor rings, radial glow, and rising streaks.
    // -------------------------------------------------------------------------

    private static void renderRings(VertexConsumer quads, VertexConsumer lines, PoseStack.Pose pose,
                                    double time, float intensity, float size,
                                    float lineWidth, boolean firstPerson) {
        float pulse = 1.0f + 0.045f * (float) Math.sin(time * 2.25);
        float spin = (float) (time * 0.72);
        int accent = opaque(VisualSettings.accentColor);
        int secondary = opaque(VisualSettings.secondaryColor);

        drawGlowRing(quads, pose, 0.66f * size * pulse, 0.13f * size, spin,
                accent, Math.round(92.0f * intensity), 0.028f);
        drawGlowRing(quads, pose, 0.88f * size, 0.15f * size, -spin * 0.78f,
                secondary, Math.round(88.0f * intensity), 0.032f);
        drawGlowRing(quads, pose, 1.10f * size * pulse, 0.12f * size, spin * 0.56f,
                accent, Math.round(82.0f * intensity), 0.036f);

        drawRingLines(lines, pose, 0.66f * size * pulse, 0.042f, spin,
                accent, Math.round(226.0f * intensity), lineWidth);
        drawRingLines(lines, pose, 0.88f * size, 0.064f, -spin * 0.78f,
                secondary, Math.round(224.0f * intensity), lineWidth);
        drawRingLines(lines, pose, 1.10f * size * pulse, 0.086f, spin * 0.56f,
                accent, Math.round(220.0f * intensity), lineWidth);

        if (!firstPerson) {
            drawRisingStreaks(quads, lines, pose, time, intensity, size, lineWidth,
                    VisualSettings.secondaryColor);
        }
    }

    // -------------------------------------------------------------------------
    // 2. Gold Redemption: four flowing gold ribbons, tilted head halo, and sparkles.
    // -------------------------------------------------------------------------

    private static void renderGoldRedemption(VertexConsumer quads, VertexConsumer lines,
                                             PoseStack.Pose pose, Vec3 playerPosition, Vec3 camera,
                                             double time, float intensity, float size,
                                             float lineWidth, boolean firstPerson) {
        final int gold = 0xFFFFD36B;
        final int paleGold = 0xFFFFF2B0;
        final int orange = 0xFFFF963D;

        // First-person view only receives the foot halo, never the body-wrapping ribbons.
        drawGlowRing(quads, pose, 0.82f * size, 0.18f * size,
                (float) time * 0.34f, gold, Math.round(92.0f * intensity), 0.035f);
        drawRingLines(lines, pose, 0.82f * size, 0.038f, (float) time * 0.34f,
                paleGold, Math.round(228.0f * intensity), lineWidth);
        if (firstPerson) return;

        Vec3 cameraDirection = camera.subtract(playerPosition).normalize();
        for (int ribbon = 0; ribbon < GOLD_RIBBONS; ribbon++) {
            drawGoldRibbon(quads, pose, cameraDirection, time, intensity, size,
                    ribbon, gold, paleGold, orange);
        }

        // Tilted, floating halo and its soft outer glow.
        float haloRotation = (float) (time * 0.42);
        drawTiltedGlowRing(quads, pose, 0.48f * size, 0.11f * size,
                2.08f, haloRotation, 0.20f, gold, Math.round(88.0f * intensity));
        drawTiltedRingLines(lines, pose, 0.48f * size, 2.105f,
                haloRotation, 0.20f, paleGold,
                Math.round(236.0f * intensity), Math.max(lineWidth, 3.6f));
        drawGoldSparkles(quads, pose, time, intensity, size, gold, paleGold);
    }

    private static void drawGoldRibbon(VertexConsumer quads, PoseStack.Pose pose, Vec3 cameraDirection,
                                       double time, float intensity, float size, int ribbon,
                                       int gold, int paleGold, int orange) {
        float head = fract((float) (time * 0.28 + ribbon * 0.25));
        float length = 0.34f;
        float phase = (float) (time * 0.72 + ribbon * Math.PI * 0.5);
        float previousX = 0.0f, previousY = 0.0f, previousZ = 0.0f;

        for (int segment = 0; segment < GOLD_RIBBON_SEGMENTS; segment++) {
            float along0 = segment / (float) GOLD_RIBBON_SEGMENTS;
            float along1 = (segment + 1) / (float) GOLD_RIBBON_SEGMENTS;
            // A ribbon occupies a moving segment of the player's height; clipping the tail
            // at the floor avoids a discontinuous jump when the animated head completes a turn.
            float tailStart = Math.max(0.0f, head - length);
            float tailLength = Math.max(0.001f, head - tailStart);
            float t0 = tailStart + along0 * tailLength;
            float t1 = tailStart + along1 * tailLength;
            float y0 = 0.12f + (t0 * 1.72f * size);
            float y1 = 0.12f + (t1 * 1.72f * size);
            float a0 = (float) (Math.PI * 2.0 * (t0 * 1.7 + ribbon * 0.25)) + phase;
            float a1 = (float) (Math.PI * 2.0 * (t1 * 1.7 + ribbon * 0.25)) + phase;
            float r0 = (0.29f + 0.035f * (float) Math.sin(t0 * 12.0 + phase)) * size;
            float r1 = (0.29f + 0.035f * (float) Math.sin(t1 * 12.0 + phase)) * size;
            float x0 = (float) Math.cos(a0) * r0;
            float z0 = (float) Math.sin(a0) * r0;
            float x1 = (float) Math.cos(a1) * r1;
            float z1 = (float) Math.sin(a1) * r1;

            Vec3 tangent = new Vec3(x1 - x0, y1 - y0, z1 - z0).normalize();
            Vec3 side = tangent.cross(cameraDirection);
            if (side.lengthSqr() < 1.0e-5) side = tangent.cross(new Vec3(0.0, 1.0, 0.0));
            side = side.normalize();
            float taper0 = 0.027f + 0.032f * along0;
            float taper1 = 0.027f + 0.032f * along1;
            // The ribbon is broad at its trailing end and narrows to a pointed leading head.
            float half0 = (0.012f + 0.054f * (1.0f - along0)) * size;
            float half1 = (0.012f + 0.054f * (1.0f - along1)) * size;
            float fade0 = (float) Math.sin(Math.PI * along0);
            float fade1 = (float) Math.sin(Math.PI * along1);
            int alpha0 = Math.round((82.0f + 156.0f * fade0) * intensity);
            int alpha1 = Math.round((82.0f + 156.0f * fade1) * intensity);
            int color0 = mixColor(orange, gold, along0);
            int color1 = mixColor(gold, paleGold, along1);

            quads.addVertex(pose, x0 - (float) side.x * half0, y0 - (float) side.y * half0,
                            z0 - (float) side.z * half0)
                    .setColor(red(color0), green(color0), blue(color0), alpha0);
            quads.addVertex(pose, x0 + (float) side.x * half0, y0 + (float) side.y * half0,
                            z0 + (float) side.z * half0)
                    .setColor(red(color0), green(color0), blue(color0), alpha0);
            quads.addVertex(pose, x1 + (float) side.x * half1, y1 + (float) side.y * half1,
                            z1 + (float) side.z * half1)
                    .setColor(red(color1), green(color1), blue(color1), alpha1);
            quads.addVertex(pose, x1 - (float) side.x * half1, y1 - (float) side.y * half1,
                            z1 - (float) side.z * half1)
                    .setColor(red(color1), green(color1), blue(color1), alpha1);

            previousX = x1; previousY = y1; previousZ = z1;
        }
    }

    private static void drawGoldSparkles(VertexConsumer quads, PoseStack.Pose pose,
                                         double time, float intensity, float size,
                                         int gold, int paleGold) {
        for (int i = 0; i < SPARKLES; i++) {
            double seed = i * 17.137;
            float phase = fract((float) (time * 0.19 + i * 0.083));
            float angle = (float) (seed + time * (0.13 + i * 0.001));
            float radius = (0.38f + 0.13f * (float) Math.sin(seed)) * size;
            float x = (float) Math.cos(angle) * radius;
            float z = (float) Math.sin(angle) * radius;
            float y = 0.18f + phase * 1.82f * size;
            float half = (0.018f + 0.018f * phase) * size;
            int color = (i & 1) == 0 ? gold : paleGold;
            int alpha = Math.round(190.0f * intensity * (1.0f - phase * 0.5f));
            quad(quads, pose,
                    x - half, y, z, x, y + half * 1.9f, z,
                    x + half, y, z, x, y - half * 1.9f, z,
                    color, alpha);
        }
    }

    // -------------------------------------------------------------------------
    // 3. Dark Celestia: alpha-blended body shell, violet rim, halo and dissolving wisps.
    // -------------------------------------------------------------------------

    private static void renderDarkCelestia(VertexConsumer quads, VertexConsumer lines,
                                           PoseStack.Pose pose, double time, float intensity,
                                           float size, float lineWidth, boolean firstPerson) {
        int black = 0xFF090712;
        int violet = 0xFF9A79D8;
        int paleViolet = 0xFFD7CBFF;

        drawGlowRing(quads, pose, 0.58f * size, 0.20f * size,
                (float) time * 0.22f, violet, Math.round(62.0f * intensity), 0.03f);
        drawRingLines(lines, pose, 0.58f * size, 0.045f, (float) time * 0.22f,
                paleViolet, Math.round(186.0f * intensity), lineWidth);
        if (firstPerson) return;

        drawDarkBodyShell(quads, pose, time, intensity, size, black, violet);
        drawDarkWisps(quads, pose, time, intensity, size, violet);
        drawGlowRing(quads, pose, 0.46f * size, 0.105f * size,
                (float) -time * 0.31f, black, Math.round(104.0f * intensity), 2.08f);
        drawRingLines(lines, pose, 0.46f * size, 2.095f,
                (float) -time * 0.31f, paleViolet,
                Math.round(204.0f * intensity), lineWidth);
        drawDarkParticles(quads, pose, time, intensity, size, violet);
    }

    private static void drawDarkBodyShell(VertexConsumer quads, PoseStack.Pose pose,
                                          double time, float intensity, float size,
                                          int black, int violet) {
        for (int vertical = 0; vertical < 8; vertical++) {
            float y0 = 0.08f + vertical * 0.235f * size;
            float y1 = y0 + 0.24f * size;
            float verticalFade = (float) Math.sin(Math.PI * (vertical + 0.5) / 8.0);
            for (int segment = 0; segment < SHELL_SEGMENTS; segment++) {
                float a0 = (float) (Math.PI * 2.0 * segment / SHELL_SEGMENTS)
                        + (float) time * 0.045f + vertical * 0.04f;
                float a1 = (float) (Math.PI * 2.0 * (segment + 1) / SHELL_SEGMENTS)
                        + (float) time * 0.045f + vertical * 0.04f;
                float wobble0 = 0.43f + 0.035f * (float) Math.sin(time * 0.9 + segment * 0.8);
                float wobble1 = 0.43f + 0.035f * (float) Math.sin(time * 0.9 + (segment + 1) * 0.8);
                float r0 = wobble0 * size;
                float r1 = wobble1 * size;
                float alphaFade = 0.54f + 0.46f * (float) Math.sin(segment * 0.63 + time * 0.8);
                int alpha = Math.round(144.0f * intensity * verticalFade * alphaFade);
                int color = mixColor(black, violet, 0.14f + 0.14f * alphaFade);
                quad(quads, pose,
                        r0 * (float) Math.cos(a0), y0, r0 * (float) Math.sin(a0),
                        r1 * (float) Math.cos(a1), y0, r1 * (float) Math.sin(a1),
                        r1 * (float) Math.cos(a1), y1, r1 * (float) Math.sin(a1),
                        r0 * (float) Math.cos(a0), y1, r0 * (float) Math.sin(a0),
                        color, alpha);
            }
        }
    }

    private static void drawDarkWisps(VertexConsumer quads, PoseStack.Pose pose,
                                      double time, float intensity, float size, int violet) {
        for (int i = 0; i < 9; i++) {
            float phase = fract((float) (time * 0.14 + i * 0.173));
            float angle = (float) (i * Math.PI * 2.0 / 9.0 + time * 0.18);
            float baseR = (0.36f + 0.07f * (float) Math.sin(i * 3.1)) * size;
            float topR = baseR + 0.10f * (float) Math.sin(time + i);
            float x0 = baseR * (float) Math.cos(angle);
            float z0 = baseR * (float) Math.sin(angle);
            float x1 = topR * (float) Math.cos(angle + 0.20f);
            float z1 = topR * (float) Math.sin(angle + 0.20f);
            float y0 = 0.45f + phase * 0.88f;
            float y1 = y0 + 0.30f + 0.20f * (float) Math.sin(time * 0.8 + i);
            int alpha = Math.round(72.0f * intensity * (1.0f - phase));
            float width = 0.055f * size;
            quad(quads, pose,
                    x0 - width, y0, z0,
                    x0 + width, y0, z0,
                    x1 + width * 0.25f, y1, z1,
                    x1 - width * 0.25f, y1, z1,
                    violet, alpha);
        }
    }

    private static void drawDarkParticles(VertexConsumer quads, PoseStack.Pose pose,
                                          double time, float intensity, float size, int violet) {
        for (int i = 0; i < 7; i++) {
            float phase = fract((float) (time * 0.11 + i * 0.197));
            float angle = (float) (i * 2.39996 + time * 0.07);
            float radius = (0.48f + 0.10f * (float) Math.sin(i * 4.2)) * size;
            float x = radius * (float) Math.cos(angle);
            float z = radius * (float) Math.sin(angle);
            float y = 0.28f + phase * 1.9f;
            float half = 0.018f * size;
            quad(quads, pose,
                    x - half, y, z, x, y + half * 2.4f, z,
                    x + half, y, z, x, y - half * 2.4f, z,
                    violet, Math.round(105.0f * intensity * (1.0f - phase)));
        }
    }

    // -------------------------------------------------------------------------
    // 4. SoundPhile Heaven: rhythmic expanding waves and a lower-leg equalizer ring.
    // -------------------------------------------------------------------------

    private static void renderSoundPhileHeaven(VertexConsumer quads, VertexConsumer lines,
                                               PoseStack.Pose pose, double time,
                                               float intensity, float size, float lineWidth) {
        // Two cycles per second = a 120 BPM pulse. Three phases create 1-3 overlapping waves.
        for (int wave = 0; wave < 3; wave++) {
            float phase = fract((float) (time * 2.0 + wave / 3.0));
            float radius = (0.22f + phase * 1.12f) * size;
            float alphaFade = (1.0f - phase) * (0.72f + 0.28f * (float) Math.sin(phase * Math.PI));
            float thickness = (0.075f + phase * 0.035f) * size;
            int color = mixColor(VisualSettings.accentColor, VisualSettings.secondaryColor,
                    wave / 2.0f);
            drawGlowRing(quads, pose, radius, thickness * 2.3f,
                    (float) (time * 0.12 + wave), color,
                    Math.round(84.0f * intensity * alphaFade), 0.032f);
            drawRingLines(lines, pose, radius, 0.035f, (float) (time * 0.12 + wave),
                    opaque(color), Math.round(222.0f * intensity * alphaFade), lineWidth);
        }

        for (int bar = 0; bar < SOUND_BARS; bar++) {
            float angle = (float) (Math.PI * 2.0 * bar / SOUND_BARS + time * 0.16);
            float beat = (float) Math.sin(time * Math.PI * 4.0 + bar * 0.58);
            float overtone = (float) Math.sin(time * Math.PI * 2.0 + bar * 1.31 + 0.8);
            float sub = (float) Math.sin(time * Math.PI * 6.0 + bar * 0.23);
            float normalized = 0.5f + 0.22f * beat + 0.16f * overtone + 0.12f * sub;
            float height = (0.10f + Math.max(0.0f, normalized) * 0.34f) * size;
            float radius = 0.68f * size;
            float inner = radius - 0.027f * size;
            float outer = radius + 0.027f * size;
            float ca = (float) Math.cos(angle);
            float sa = (float) Math.sin(angle);
            int color = mixColor(VisualSettings.accentColor, VisualSettings.secondaryColor,
                    bar / (float) (SOUND_BARS - 1));
            int alpha = Math.round(220.0f * intensity);
            quad(quads, pose,
                    inner * ca, 0.035f, inner * sa,
                    outer * ca, 0.035f, outer * sa,
                    outer * ca, 0.035f + height, outer * sa,
                    inner * ca, 0.035f + height, inner * sa,
                    color, alpha);
            // Thin bright cap for definition at a distance.
            line(lines, pose,
                    inner * ca, 0.035f + height, inner * sa,
                    outer * ca, 0.035f + height, outer * sa,
                    red(color), green(color), blue(color), alpha, Math.max(3.0f, lineWidth * 0.85f),
                    0.0f, 1.0f, 0.0f);
        }
    }

    // -------------------------------------------------------------------------
    // Shared geometry helpers. DEBUG_QUADS are translucent and never write depth.
    // -------------------------------------------------------------------------

    private static void drawRingLines(VertexConsumer lines, PoseStack.Pose pose,
                                      float radius, float y, float rotation,
                                      int color, int alpha, float lineWidth) {
        for (int segment = 0; segment < RING_SEGMENTS; segment++) {
            double a0 = rotation + Math.PI * 2.0 * segment / RING_SEGMENTS;
            double a1 = rotation + Math.PI * 2.0 * (segment + 1) / RING_SEGMENTS;
            line(lines, pose,
                    (float) Math.cos(a0) * radius, y, (float) Math.sin(a0) * radius,
                    (float) Math.cos(a1) * radius, y, (float) Math.sin(a1) * radius,
                    red(color), green(color), blue(color), alpha, lineWidth,
                    0.0f, 1.0f, 0.0f);
        }
    }

    private static void drawGlowRing(VertexConsumer quads, PoseStack.Pose pose,
                                     float radius, float bandWidth, float rotation,
                                     int color, int peakAlpha, float lift) {
        for (int band = 0; band < GLOW_BANDS; band++) {
            float t0 = band / (float) GLOW_BANDS;
            float t1 = (band + 1) / (float) GLOW_BANDS;
            float mid = (t0 + t1) * 0.5f;
            float falloff = (float) Math.sin(Math.PI * mid);
            int alpha = Math.round(peakAlpha * falloff);
            float inner = Math.max(0.01f, radius - bandWidth * 0.5f + bandWidth * t0);
            float outer = radius - bandWidth * 0.5f + bandWidth * t1;
            drawHorizontalAnnulus(quads, pose, inner, outer, rotation, lift, color, alpha);
        }
    }

    private static void drawHorizontalAnnulus(VertexConsumer quads, PoseStack.Pose pose,
                                              float inner, float outer, float rotation,
                                              float y, int color, int alpha) {
        for (int segment = 0; segment < RING_SEGMENTS; segment++) {
            double a0 = rotation + Math.PI * 2.0 * segment / RING_SEGMENTS;
            double a1 = rotation + Math.PI * 2.0 * (segment + 1) / RING_SEGMENTS;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            quad(quads, pose,
                    inner * c0, y, inner * s0,
                    inner * c1, y, inner * s1,
                    outer * c1, y, outer * s1,
                    outer * c0, y, outer * s0,
                    color, alpha);
        }
    }

    private static void drawTiltedGlowRing(VertexConsumer quads, PoseStack.Pose pose,
                                           float radius, float bandWidth, float centerY,
                                           float rotation, float tilt, int color, int peakAlpha) {
        for (int band = 0; band < GLOW_BANDS; band++) {
            float t0 = band / (float) GLOW_BANDS;
            float t1 = (band + 1) / (float) GLOW_BANDS;
            float falloff = (float) Math.sin(Math.PI * (t0 + t1) * 0.5f);
            int alpha = Math.round(peakAlpha * falloff);
            float inner = radius - bandWidth * 0.5f + bandWidth * t0;
            float outer = radius - bandWidth * 0.5f + bandWidth * t1;
            for (int segment = 0; segment < RING_SEGMENTS; segment++) {
                double a0 = rotation + Math.PI * 2.0 * segment / RING_SEGMENTS;
                double a1 = rotation + Math.PI * 2.0 * (segment + 1) / RING_SEGMENTS;
                Vec3 p00 = tiltedPoint(inner, a0, centerY, tilt);
                Vec3 p01 = tiltedPoint(inner, a1, centerY, tilt);
                Vec3 p11 = tiltedPoint(outer, a1, centerY, tilt);
                Vec3 p10 = tiltedPoint(outer, a0, centerY, tilt);
                quad(quads, pose, p00, p01, p11, p10, color, alpha);
            }
        }
    }

    private static void drawTiltedRingLines(VertexConsumer lines, PoseStack.Pose pose,
                                            float radius, float centerY, float rotation,
                                            float tilt, int color, int alpha, float lineWidth) {
        for (int segment = 0; segment < RING_SEGMENTS; segment++) {
            double a0 = rotation + Math.PI * 2.0 * segment / RING_SEGMENTS;
            double a1 = rotation + Math.PI * 2.0 * (segment + 1) / RING_SEGMENTS;
            Vec3 p0 = tiltedPoint(radius, a0, centerY, tilt);
            Vec3 p1 = tiltedPoint(radius, a1, centerY, tilt);
            line(lines, pose, (float) p0.x, (float) p0.y, (float) p0.z,
                    (float) p1.x, (float) p1.y, (float) p1.z,
                    red(color), green(color), blue(color), alpha, lineWidth,
                    0.0f, 1.0f, -tilt);
        }
    }

    private static Vec3 tiltedPoint(float radius, double angle, float centerY, float tilt) {
        float x = (float) Math.cos(angle) * radius;
        float z = (float) Math.sin(angle) * radius;
        float y = centerY + (float) Math.sin(angle) * radius * tilt;
        return new Vec3(x, y, z);
    }

    private static void drawRisingStreaks(VertexConsumer quads, VertexConsumer lines,
                                          PoseStack.Pose pose, double time, float intensity,
                                          float size, float lineWidth, int secondary) {
        for (int i = 0; i < 10; i++) {
            float phase = fract((float) (time * 0.38 + i * 0.173));
            float angle = (float) (time * 0.70 + i * Math.PI * 2.0 / 10.0);
            float radius = (0.80f + 0.10f * (float) Math.sin(time + i)) * size;
            float x = radius * (float) Math.cos(angle);
            float z = radius * (float) Math.sin(angle);
            float y0 = 0.05f * size;
            float y1 = 0.15f + phase * 0.95f * size;
            int alpha = Math.round(160.0f * intensity * (float) Math.sin(Math.PI * phase));
            float width = 0.026f * size;
            int color = mixColor(VisualSettings.accentColor, secondary, i / 9.0f);
            quad(quads, pose,
                    x - width, y0, z, x + width, y0, z,
                    x + width * 0.20f, y1, z + width * 0.20f,
                    x - width * 0.20f, y1, z - width * 0.20f,
                    color, alpha);
            line(lines, pose, x, y0, z, x, y1, z,
                    red(color), green(color), blue(color),
                    Math.round(222.0f * intensity * (float) Math.sin(Math.PI * phase)),
                    lineWidth * 0.9f, 0.0f, 0.0f, 1.0f);
        }
    }

    private static void line(VertexConsumer lines, PoseStack.Pose pose,
                             float x0, float y0, float z0, float x1, float y1, float z1,
                             int red, int green, int blue, int alpha, float width,
                             float nx, float ny, float nz) {
        lines.addVertex(pose, x0, y0, z0).setColor(red, green, blue, alpha)
                .setNormal(pose, nx, ny, nz).setLineWidth(width);
        lines.addVertex(pose, x1, y1, z1).setColor(red, green, blue, alpha)
                .setNormal(pose, nx, ny, nz).setLineWidth(width);
    }

    private static void quad(VertexConsumer quads, PoseStack.Pose pose,
                             float x0, float y0, float z0, float x1, float y1, float z1,
                             float x2, float y2, float z2, float x3, float y3, float z3,
                             int color, int alpha) {
        int a = clampAlpha(alpha);
        quads.addVertex(pose, x0, y0, z0).setColor(red(color), green(color), blue(color), a);
        quads.addVertex(pose, x1, y1, z1).setColor(red(color), green(color), blue(color), a);
        quads.addVertex(pose, x2, y2, z2).setColor(red(color), green(color), blue(color), a);
        quads.addVertex(pose, x3, y3, z3).setColor(red(color), green(color), blue(color), a);
    }

    private static void quad(VertexConsumer quads, PoseStack.Pose pose,
                             Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, int color, int alpha) {
        quad(quads, pose,
                (float) p0.x, (float) p0.y, (float) p0.z,
                (float) p1.x, (float) p1.y, (float) p1.z,
                (float) p2.x, (float) p2.y, (float) p2.z,
                (float) p3.x, (float) p3.y, (float) p3.z,
                color, alpha);
    }

    private static int mixColor(int from, int to, float amount) {
        float t = Math.max(0.0f, Math.min(1.0f, amount));
        int r = Math.round(red(from) * (1.0f - t) + red(to) * t);
        int g = Math.round(green(from) * (1.0f - t) + green(to) * t);
        int b = Math.round(blue(from) * (1.0f - t) + blue(to) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static float fract(float value) {
        return value - (float) Math.floor(value);
    }

    private static int opaque(int color) { return color | 0xFF000000; }
    private static int red(int color) { return (color >>> 16) & 255; }
    private static int green(int color) { return (color >>> 8) & 255; }
    private static int blue(int color) { return color & 255; }
    private static int clampAlpha(int alpha) { return Math.max(0, Math.min(255, alpha)); }
}
