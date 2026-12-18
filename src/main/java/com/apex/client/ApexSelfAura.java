package com.apex.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;

import java.util.Random;

/**
 * High-energy cosmetic aura renderer for the local player.
 *
 * The aura materials are independent of combat/module rendering. Glow uses an additive,
 * depth-tested/no-depth-write pipeline; only the black smoke shell uses normal alpha blending.
 * Trails and particles are stored in fixed-size arrays to keep the render callback allocation-light.
 */
public final class ApexSelfAura {
    private static final int RING_SEGMENTS = 48;
    private static final int MAX_PARTICLES = 96;
    private static final int SOUND_BARS = 28;
    private static final float TAU = (float) (Math.PI * 2.0);
    private static final Particle[] PARTICLES = new Particle[MAX_PARTICLES];
    private static final Random RANDOM = new Random(0xA9E5C0DEL);

    private static boolean failed;
    private static boolean wasEnabled;
    private static boolean errorLogged;
    private static double previousSeconds;

    private ApexSelfAura() {
        throw new UnsupportedOperationException("Utility class");
    }

    private static final class Particle {
        float x, y, z;
        float vx, vy, vz;
        float age, lifetime, size;
        int color;
        boolean active;
    }

    static {
        for (int i = 0; i < PARTICLES.length; i++) PARTICLES[i] = new Particle();
    }

    public static void register() {
        ApexAuraPipelines.initialize();
        ApexPlayerAuraLayer.register();
        WorldRenderEvents.AFTER_ENTITIES.register(ApexSelfAura::render);
    }

    private static void render(WorldRenderContext context) {
        if (!VisualSettings.selfAuraEnabled) {
            wasEnabled = false;
            failed = false;
            return;
        }
        if (!wasEnabled) {
            failed = false;
            errorLogged = false;
            wasEnabled = true;
            previousSeconds = 0.0;
            clearParticles();
            }
        if (failed) return;

        Minecraft client = Minecraft.getInstance();
        Player player = client.player;
        if (client.level == null || player == null || !player.isAlive()
                || player.isRemoved() || player.isSpectator()) return;

        try {
            renderAura(context, client, player);
        } catch (Throwable throwable) {
            failed = true;
            VisualSettings.selfAuraEnabled = false;
            wasEnabled = false;
            if (!errorLogged) {
                errorLogged = true;
                System.err.println("[Apex] Cosmetic aura failed safely and was disabled: " + throwable);
                throwable.printStackTrace(System.err);
            }
        }
    }

    private static void renderAura(WorldRenderContext context, Minecraft client, Player player) {
        if (context == null || context.matrices() == null || context.consumers() == null) return;

        float intensity = VisualSettings.clamp(VisualSettings.selfAuraIntensity, 0.0f, 1.0f);
        if (intensity <= 0.001f) return;

        ApexAuraStyle style = ApexAuraStyle.fromIndex(VisualSettings.selfAuraStyle);
        // Glass Form is a skin-following model shell only: deliberately no world rings or particles.
        if (style == ApexAuraStyle.GLASS_FORM) return;

        if (!ApexAuraPipelines.available()) ApexAuraPipelines.initialize();

        float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 world = player.getPosition(partial);
        Camera camera = client.gameRenderer.getMainCamera();
        Vec3 cameraWorld = camera.position();
        double distance = Math.sqrt(world.distanceToSqr(cameraWorld));
        boolean firstPerson = client.options.getCameraType().isFirstPerson();

        double seconds = System.nanoTime() * 1.0e-9;
        double dt = previousSeconds <= 0.0 ? 0.05 : Math.max(0.0, Math.min(0.05, seconds - previousSeconds));
        previousSeconds = seconds;
        float nearFade = smoothstep(0.45f, 0.95f, (float) distance);
        float drawIntensity = intensity * (firstPerson ? 0.58f : nearFade);
        if (drawIntensity <= 0.002f) {
            if (!firstPerson) updateParticles(seconds, dt, intensity, style);
            return;
        }

        PoseStack matrices = context.matrices();
        matrices.pushPose();
        try {
            matrices.translate(world.x - cameraWorld.x, world.y - cameraWorld.y, world.z - cameraWorld.z);
            float sizeScale = 0.58f + 0.42f * intensity;
            matrices.scale(sizeScale, sizeScale, sizeScale);
            PoseStack.Pose pose = matrices.last();
            Vector3fc cameraLeft = camera.leftVector();
            Vector3fc cameraUp = camera.upVector();
            float lx = cameraLeft.x(), ly = cameraLeft.y(), lz = cameraLeft.z();
            float ux = cameraUp.x(), uy = cameraUp.y(), uz = cameraUp.z();
            boolean additive = ApexAuraPipelines.available();

            RenderType glowType = additive ? ApexAuraPipelines.additiveQuads() : net.minecraft.client.renderer.rendertype.RenderTypes.debugQuads();
            VertexConsumer glow = context.consumers().getBuffer(glowType);
            VertexConsumer normal = context.consumers().getBuffer(net.minecraft.client.renderer.rendertype.RenderTypes.debugQuads());
            VertexConsumer radial = additive ? context.consumers().getBuffer(ApexAuraPipelines.additiveRadial()) : glow;
            VertexConsumer ribbon = additive ? context.consumers().getBuffer(ApexAuraPipelines.additiveRibbon()) : glow;
            VertexConsumer star = additive ? context.consumers().getBuffer(ApexAuraPipelines.additiveStar()) : radial;
            VertexConsumer smoke = additive && ApexAuraPipelines.smokeAvailable()
                    ? context.consumers().getBuffer(ApexAuraPipelines.normalSmoke()) : normal;

            updateParticles(seconds, dt, intensity, style);

            switch (style) {
                case RINGS -> renderRings(glow, radial, star, pose, seconds,
                        drawIntensity, intensity, lx, ly, lz, ux, uy, uz, firstPerson);
                case GOLD_REDEMPTION -> renderGold(glow, pose, seconds,
                        drawIntensity, lx, ly, lz, ux, uy, uz, firstPerson);
                case DARK_CELESTIA -> renderDark(glow, radial, star, smoke, pose, seconds,
                        drawIntensity, intensity, lx, ly, lz, ux, uy, uz, firstPerson);
                case SOUNDPHILE_HEAVEN -> renderSound(glow, radial, star, pose, seconds,
                        drawIntensity, intensity, lx, ly, lz, ux, uy, uz, firstPerson);
                case GLASS_FORM -> { /* handled by ApexPlayerAuraLayer */ }
            }
            drawParticles(radial, star, pose, seconds, drawIntensity, lx, ly, lz, ux, uy, uz, firstPerson, style);
        } finally {
            matrices.popPose();
        }
    }

    // -------------------------------------------------------------------------
    // Default: bright, thick rings with a floor halo, cylindrical side walls and sparks.
    // -------------------------------------------------------------------------

    private static void renderRings(VertexConsumer glow, VertexConsumer radial, VertexConsumer star,
                                    PoseStack.Pose pose, double time, float alpha,
                                    float intensity, float lx, float ly, float lz,
                                    float ux, float uy, float uz, boolean firstPerson) {
        float pulse = 1.0f + 0.07f * (float) Math.sin(time * 2.4);
        int accent = VisualSettings.accentColor | 0xFF000000;
        int secondary = VisualSettings.secondaryColor | 0xFF000000;
        drawFloorBloom(radial, pose, 0.88f * pulse, 0.30f, 0.018f,
                accent, Math.round(152 * alpha), lx, ly, lz, ux, uy, uz);
        drawCylinderRing(glow, pose, 0.68f * pulse, 0.045f, 0.035f,
                accent, Math.round(235 * alpha), Math.round(80 * alpha));
        drawCylinderRing(glow, pose, 0.93f, 0.055f, 0.055f,
                secondary, Math.round(230 * alpha), Math.round(72 * alpha));
        drawCylinderRing(glow, pose, 1.18f * pulse, 0.038f, 0.075f,
                accent, Math.round(224 * alpha), Math.round(70 * alpha));
        if (!firstPerson) {
            drawLightColumn(glow, pose, time, alpha, accent, secondary);
            drawRisingSparks(radial, star, pose, time, alpha,
                    accent, secondary, lx, ly, lz, ux, uy, uz);
        }
    }

    // -------------------------------------------------------------------------
    // Gold Redemption: eight stored-history ribbons, hot cores, head halo and embers.
    // -------------------------------------------------------------------------

    private static void renderGold(VertexConsumer glow, PoseStack.Pose pose, double time, float alpha,
                                   float lx, float ly, float lz, float ux, float uy, float uz,
                                   boolean firstPerson) {
        int gold = 0xFFFFC947;
        int orangeGold = 0xFFFF8B21;
        int neonGold = 0xFFFFE36A;
        int ivoryGold = 0xFFFFF7D0;
        float pulse = 1.0f + 0.045f * (float) Math.sin(time * 1.8);

        // Larger concentric aurora bands: their height and radius ripple like a gold northern-light curtain.
        drawGoldAuroraGroundBand(glow, pose, 0.86f * pulse, 0.092f, 0.032f,
                time, 0.0f, orangeGold, gold, Math.round(alpha * 132.0f));
        drawGoldAuroraGroundBand(glow, pose, 1.17f * pulse, 0.078f, 0.038f,
                time, 1.7f, gold, neonGold, Math.round(alpha * 104.0f));
        drawGoldAuroraGroundBand(glow, pose, 1.48f * pulse, 0.064f, 0.044f,
                time, 3.1f, orangeGold, neonGold, Math.round(alpha * 78.0f));

        // A low-intensity waist trace visually ties the ground aurora to the body.
        drawCylinderRing(glow, pose, 0.46f, 0.026f, 1.03f,
                gold, Math.round(96 * alpha), Math.round(30 * alpha));

        // Thick, high-energy gold neon halo above the head.
        if (!firstPerson) {
            drawGoldNeonHalo(glow, pose, time, 0.51f, 2.18f, alpha, neonGold, ivoryGold);
            drawGoldAuroraTrails(glow, pose, time, alpha,
                    gold, orangeGold, neonGold, ivoryGold,
                    lx, ly, lz, ux, uy, uz);
        }
    }

    private static void drawGoldAuroraGroundBand(VertexConsumer glow, PoseStack.Pose pose,
                                                    float radius, float width, float baseY,
                                                    double time, float phase, int lowColor,
                                                    int highColor, int alpha) {
        final int segments = 96;
        for (int i = 0; i < segments; i++) {
            float a0 = TAU * i / segments;
            float a1 = TAU * (i + 1) / segments;
            float wave0 = (float) Math.sin(a0 * 3.0f + time * 1.25 + phase)
                    + 0.34f * (float) Math.sin(a0 * 7.0f - time * 0.72 + phase * 1.7f);
            float wave1 = (float) Math.sin(a1 * 3.0f + time * 1.25 + phase)
                    + 0.34f * (float) Math.sin(a1 * 7.0f - time * 0.72 + phase * 1.7f);
            float r0 = radius + wave0 * 0.027f;
            float r1 = radius + wave1 * 0.027f;
            float y0 = baseY + 0.024f * (float) Math.sin(a0 * 4.0f - time * 1.05 + phase);
            float y1 = baseY + 0.024f * (float) Math.sin(a1 * 4.0f - time * 1.05 + phase);
            float inner0 = r0 - width * 0.5f, outer0 = r0 + width * 0.5f;
            float inner1 = r1 - width * 0.5f, outer1 = r1 + width * 0.5f;

            int color = mix(lowColor, highColor,
                    0.50f + 0.50f * (float) Math.sin(a0 * 2.0f + time * 0.95 + phase));
            int segmentAlpha = clamp8(Math.round(alpha * (0.58f
                    + 0.42f * (0.5f + 0.5f * (float) Math.sin(a0 * 5.0f - time * 1.4 + phase)))));
            addColorQuad(glow, pose,
                    inner0 * (float) Math.cos(a0), y0, inner0 * (float) Math.sin(a0),
                    outer0 * (float) Math.cos(a0), y0 + 0.010f, outer0 * (float) Math.sin(a0),
                    outer1 * (float) Math.cos(a1), y1 + 0.010f, outer1 * (float) Math.sin(a1),
                    inner1 * (float) Math.cos(a1), y1, inner1 * (float) Math.sin(a1),
                    color, segmentAlpha);
        }
    }

    private static void drawGoldNeonHalo(VertexConsumer glow, PoseStack.Pose pose,
                                            double time, float radius, float y, float alpha,
                                            int gold, int ivoryGold) {
        drawGoldHaloBand(glow, pose, time, radius, y, 0.085f, 0xFFFF8A16,
                clamp8(Math.round(alpha * 96.0f)));
        drawGoldHaloBand(glow, pose, time, radius, y, 0.058f, gold,
                clamp8(Math.round(alpha * 205.0f)));
        drawGoldHaloBand(glow, pose, time, radius, y, 0.027f, ivoryGold,
                clamp8(Math.round(alpha * 245.0f)));
        drawGoldHaloBand(glow, pose, time, radius * 1.075f, y + 0.018f, 0.010f, gold,
                clamp8(Math.round(alpha * 155.0f)));
    }

    private static void drawGoldHaloBand(VertexConsumer glow, PoseStack.Pose pose,
                                         double time, float radius, float y, float halfWidth,
                                         int color, int alpha) {
        final int segments = 72;
        final float tilt = 0.30f;
        for (int i = 0; i < segments; i++) {
            float a0 = (float) (time * 0.24 + TAU * i / segments);
            float a1 = (float) (time * 0.24 + TAU * (i + 1) / segments);
            float x0 = (float) Math.cos(a0) * radius;
            float z0 = (float) Math.sin(a0) * radius;
            float y0 = y + (float) Math.sin(a0) * radius * tilt;
            float x1 = (float) Math.cos(a1) * radius;
            float z1 = (float) Math.sin(a1) * radius;
            float y1 = y + (float) Math.sin(a1) * radius * tilt;

            float nx0 = (float) Math.cos(a0);
            float ny0 = (float) Math.sin(a0) * tilt;
            float nz0 = (float) Math.sin(a0);
            float nl0 = (float) Math.sqrt(nx0 * nx0 + ny0 * ny0 + nz0 * nz0);
            nx0 /= nl0; ny0 /= nl0; nz0 /= nl0;
            float nx1 = (float) Math.cos(a1);
            float ny1 = (float) Math.sin(a1) * tilt;
            float nz1 = (float) Math.sin(a1);
            float nl1 = (float) Math.sqrt(nx1 * nx1 + ny1 * ny1 + nz1 * nz1);
            nx1 /= nl1; ny1 /= nl1; nz1 /= nl1;

            addColorQuad(glow, pose,
                    x0 - nx0 * halfWidth, y0 - ny0 * halfWidth, z0 - nz0 * halfWidth,
                    x0 + nx0 * halfWidth, y0 + ny0 * halfWidth, z0 + nz0 * halfWidth,
                    x1 + nx1 * halfWidth, y1 + ny1 * halfWidth, z1 + nz1 * halfWidth,
                    x1 - nx1 * halfWidth, y1 - ny1 * halfWidth, z1 - nz1 * halfWidth,
                    color, alpha);
        }
    }

    private static void drawGoldAuroraTrails(VertexConsumer glow, PoseStack.Pose pose,
                                                double time, float alpha,
                                                int gold, int orangeGold, int neonGold, int ivoryGold,
                                                float lx, float ly, float lz,
                                                float ux, float uy, float uz) {
        final int ribbonCount = 3;
        final int samples = 72;

        for (int ribbon = 0; ribbon < ribbonCount; ribbon++) {
            float phase = ribbon * TAU / ribbonCount;
            for (int segment = 0; segment < samples - 1; segment++) {
                float along0 = segment / (float) (samples - 1);
                float along1 = (segment + 1.0f) / (samples - 1);
                float angle0 = (float) (time * 0.52 + phase + along0 * TAU * 1.62);
                float angle1 = (float) (time * 0.52 + phase + along1 * TAU * 1.62);

                float wave0 = (float) Math.sin(time * 1.1 + along0 * 8.0 + phase);
                float wave1 = (float) Math.sin(time * 1.1 + along1 * 8.0 + phase);
                float y0 = 0.06f + along0 * 2.28f + wave0 * 0.055f;
                float y1 = 0.06f + along1 * 2.28f + wave1 * 0.055f;
                float radius0 = 0.62f + 0.065f * (float) Math.sin(time * 0.72 + phase + along0 * 6.0f);
                float radius1 = 0.62f + 0.065f * (float) Math.sin(time * 0.72 + phase + along1 * 6.0f);
                float x0 = (float) Math.cos(angle0) * radius0;
                float z0 = (float) Math.sin(angle0) * radius0;
                float x1 = (float) Math.cos(angle1) * radius1;
                float z1 = (float) Math.sin(angle1) * radius1;

                float tx = x1 - x0, ty = y1 - y0, tz = z1 - z0;
                float tl = (float) Math.sqrt(tx * tx + ty * ty + tz * tz);
                if (tl < 1.0e-5f) continue;
                tx /= tl; ty /= tl; tz /= tl;

                float projection = lx * tx + ly * ty + lz * tz;
                float sx = lx - tx * projection;
                float sy = ly - ty * projection;
                float sz = lz - tz * projection;
                float sl = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
                if (sl < 1.0e-4f) {
                    projection = ux * tx + uy * ty + uz * tz;
                    sx = ux - tx * projection;
                    sy = uy - ty * projection;
                    sz = uz - tz * projection;
                    sl = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
                }
                if (sl < 1.0e-4f) continue;
                sx /= sl; sy /= sl; sz /= sl;

                float taper0 = (float) Math.pow(Math.max(0.0f, Math.sin(Math.PI * along0)), 0.42);
                float taper1 = (float) Math.pow(Math.max(0.0f, Math.sin(Math.PI * along1)), 0.42);
                float shimmer0 = 0.84f + 0.16f * (float) Math.sin(time * 2.4 + phase + along0 * 11.0f);
                float shimmer1 = 0.84f + 0.16f * (float) Math.sin(time * 2.4 + phase + along1 * 11.0f);
                float width0 = (0.018f + 0.092f * taper0) * shimmer0;
                float width1 = (0.018f + 0.092f * taper1) * shimmer1;

                float outer0 = width0;
                float outer1 = width1;
                float middle0 = width0 * 0.57f;
                float middle1 = width1 * 0.57f;
                float core0 = width0 * 0.16f;
                float core1 = width1 * 0.16f;

                float fade0 = 0.35f + 0.65f * taper0;
                float fade1 = 0.35f + 0.65f * taper1;
                int sheetColor = mix(orangeGold, gold,
                        0.50f + 0.50f * (float) Math.sin(time * 0.55 + phase + along0 * 5.0f));
                int sheetAlpha = clamp8(Math.round(alpha * 56.0f * fade0));
                int bodyAlpha = clamp8(Math.round(alpha * 135.0f * fade0));
                int coreAlpha = clamp8(Math.round(alpha * 232.0f * fade0));

                addColorQuad(glow, pose,
                        x0 - sx * outer0, y0 - sy * outer0, z0 - sz * outer0,
                        x0 + sx * outer0, y0 + sy * outer0, z0 + sz * outer0,
                        x1 + sx * outer1, y1 + sy * outer1, z1 + sz * outer1,
                        x1 - sx * outer1, y1 - sy * outer1, z1 - sz * outer1,
                        sheetColor, sheetAlpha);
                addColorQuad(glow, pose,
                        x0 - sx * middle0, y0 - sy * middle0, z0 - sz * middle0,
                        x0 + sx * middle0, y0 + sy * middle0, z0 + sz * middle0,
                        x1 + sx * middle1, y1 + sy * middle1, z1 + sz * middle1,
                        x1 - sx * middle1, y1 - sy * middle1, z1 - sz * middle1,
                        neonGold, bodyAlpha);
                addColorQuad(glow, pose,
                        x0 - sx * core0, y0 - sy * core0, z0 - sz * core0,
                        x0 + sx * core0, y0 + sy * core0, z0 + sz * core0,
                        x1 + sx * core1, y1 + sy * core1, z1 + sz * core1,
                        x1 - sx * core1, y1 - sy * core1, z1 - sz * core1,
                        ivoryGold, coreAlpha);

                // Two hairline aurora filaments give each translucent sheet its northern-light shimmer.
                if ((segment & 1) == 0) {
                    float offset0 = width0 * 0.27f;
                    float offset1 = width1 * 0.27f;
                    addColorQuad(glow, pose,
                            x0 - sx * offset0 - sx * 0.006f, y0 - sy * offset0 - sy * 0.006f, z0 - sz * offset0 - sz * 0.006f,
                            x0 - sx * offset0 + sx * 0.006f, y0 - sy * offset0 + sy * 0.006f, z0 - sz * offset0 + sz * 0.006f,
                            x1 - sx * offset1 + sx * 0.006f, y1 - sy * offset1 + sy * 0.006f, z1 - sz * offset1 + sz * 0.006f,
                            x1 - sx * offset1 - sx * 0.006f, y1 - sy * offset1 - sy * 0.006f, z1 - sz * offset1 - sz * 0.006f,
                            ivoryGold, clamp8(Math.round(alpha * 125.0f * fade0)));
                }
            }
        }
    }

    private static void drawGoldBodyRibbons(VertexConsumer glow, PoseStack.Pose pose, double time,
                                             float alpha, int gold, int orange, int warmWhite,
                                             float lx, float ly, float lz,
                                             float ux, float uy, float uz) {
        final int ribbons = 4;
        final int samples = 48;

        for (int ribbon = 0; ribbon < ribbons; ribbon++) {
            float phase = ribbon * TAU / ribbons;
            for (int segment = 0; segment < samples - 1; segment++) {
                float along0 = segment / (float) (samples - 1);
                float along1 = (segment + 1.0f) / (samples - 1);

                float angle0 = (float) (time * 0.62 + phase + along0 * TAU * 1.28);
                float angle1 = (float) (time * 0.62 + phase + along1 * TAU * 1.28);
                float y0 = 0.10f + along0 * 1.76f
                        + 0.035f * (float) Math.sin(time * 1.15 + along0 * TAU * 2.0 + phase);
                float y1 = 0.10f + along1 * 1.76f
                        + 0.035f * (float) Math.sin(time * 1.15 + along1 * TAU * 2.0 + phase);
                float radius0 = 0.405f + 0.025f * (float) Math.sin(time * 1.25 + phase + along0 * TAU * 1.7);
                float radius1 = 0.405f + 0.025f * (float) Math.sin(time * 1.25 + phase + along1 * TAU * 1.7);

                float x0 = (float) Math.cos(angle0) * radius0;
                float z0 = (float) Math.sin(angle0) * radius0;
                float x1 = (float) Math.cos(angle1) * radius1;
                float z1 = (float) Math.sin(angle1) * radius1;

                // Build a camera-facing ribbon normal that stays perpendicular to the curve.
                float tx = x1 - x0, ty = y1 - y0, tz = z1 - z0;
                float tangentLength = (float) Math.sqrt(tx * tx + ty * ty + tz * tz);
                if (tangentLength < 1.0e-5f) continue;
                tx /= tangentLength;
                ty /= tangentLength;
                tz /= tangentLength;

                float projection = lx * tx + ly * ty + lz * tz;
                float sx = lx - tx * projection;
                float sy = ly - ty * projection;
                float sz = lz - tz * projection;
                float sideLength = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
                if (sideLength < 1.0e-4f) {
                    projection = ux * tx + uy * ty + uz * tz;
                    sx = ux - tx * projection;
                    sy = uy - ty * projection;
                    sz = uz - tz * projection;
                    sideLength = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
                }
                if (sideLength < 1.0e-4f) continue;
                sx /= sideLength;
                sy /= sideLength;
                sz /= sideLength;

                float taper0 = (float) Math.pow(Math.max(0.0f, Math.sin(Math.PI * along0)), 0.72);
                float taper1 = (float) Math.pow(Math.max(0.0f, Math.sin(Math.PI * along1)), 0.72);
                float pulse0 = 0.88f + 0.12f * (float) Math.sin(time * 2.4 + phase + along0 * 5.0f);
                float pulse1 = 0.88f + 0.12f * (float) Math.sin(time * 2.4 + phase + along1 * 5.0f);

                float outer0 = (0.006f + 0.031f * taper0) * pulse0;
                float outer1 = (0.006f + 0.031f * taper1) * pulse1;
                float middle0 = outer0 * 0.57f;
                float middle1 = outer1 * 0.57f;
                float core0 = outer0 * 0.19f;
                float core1 = outer1 * 0.19f;

                float fade0 = 0.24f + 0.76f * taper0;
                float fade1 = 0.24f + 0.76f * taper1;
                int outerColor = mix(orange, gold,
                        0.45f + 0.25f * (float) Math.sin(time * 1.8 + phase + along0 * 4.0f));
                int outerAlpha = clamp8(Math.round(alpha * 42.0f * fade0));
                int middleAlpha = clamp8(Math.round(alpha * 105.0f * fade0));
                int coreAlpha = clamp8(Math.round(alpha * 168.0f * fade0));

                addColorQuad(glow, pose,
                        x0 - sx * outer0, y0 - sy * outer0, z0 - sz * outer0,
                        x0 + sx * outer0, y0 + sy * outer0, z0 + sz * outer0,
                        x1 + sx * outer1, y1 + sy * outer1, z1 + sz * outer1,
                        x1 - sx * outer1, y1 - sy * outer1, z1 - sz * outer1,
                        outerColor, outerAlpha);

                addColorQuad(glow, pose,
                        x0 - sx * middle0, y0 - sy * middle0, z0 - sz * middle0,
                        x0 + sx * middle0, y0 + sy * middle0, z0 + sz * middle0,
                        x1 + sx * middle1, y1 + sy * middle1, z1 + sz * middle1,
                        x1 - sx * middle1, y1 - sy * middle1, z1 - sz * middle1,
                        gold, middleAlpha);

                addColorQuad(glow, pose,
                        x0 - sx * core0, y0 - sy * core0, z0 - sz * core0,
                        x0 + sx * core0, y0 + sy * core0, z0 + sz * core0,
                        x1 + sx * core1, y1 + sy * core1, z1 + sz * core1,
                        x1 - sx * core1, y1 - sy * core1, z1 - sz * core1,
                        warmWhite, coreAlpha);
            }
        }
    }

    // -------------------------------------------------------------------------
    // Dark Celestia: normal-alpha smoke and additive violet silhouette/glints.
    // -------------------------------------------------------------------------

    private static void renderDark(VertexConsumer glow, VertexConsumer radial, VertexConsumer star,
                                   VertexConsumer smoke, PoseStack.Pose pose, double time, float alpha,
                                   float intensity, float lx, float ly, float lz,
                                   float ux, float uy, float uz, boolean firstPerson) {
        int violet = 0xFF40324F, white = 0xFFB8ADCB, black = 0xFF030208;
        drawCylinderRing(glow, pose, 0.58f, 0.04f, 0.034f,
                violet, Math.round(124 * alpha), Math.round(38 * alpha));
        if (firstPerson) {
            drawFloorBloom(radial, pose, 0.66f, 0.24f, 0.025f,
                    violet, Math.round(105 * alpha), lx, ly, lz, ux, uy, uz);
            return;
        }
        drawSmokeShell(smoke, pose, time, alpha, black, violet);
        drawCylinderRing(glow, pose, 0.46f, 0.02f, 2.13f,
                0xFF756488, Math.round(132 * alpha), Math.round(42 * alpha));
        drawTiltedHalo(glow, radial, pose, -time * 0.25, 0.46f, 2.16f,
                black, violet, alpha, lx, ly, lz, ux, uy, uz);
        drawFloorBloom(radial, pose, 0.84f, 0.24f, 0.022f,
                violet, Math.round(54 * alpha), lx, ly, lz, ux, uy, uz);
        drawOrbitSparks(radial, star, pose, time, alpha, violet, white, 8,
                lx, ly, lz, ux, uy, uz);
    }

    // -------------------------------------------------------------------------
    // SoundPhile Heaven: expanding waves and 360-degree four-face equalizer prisms.
    // -------------------------------------------------------------------------

    private static void renderSound(VertexConsumer glow, VertexConsumer radial, VertexConsumer star,
                                    PoseStack.Pose pose, double time, float alpha,
                                    float intensity, float lx, float ly, float lz,
                                    float ux, float uy, float uz, boolean firstPerson) {
        int cyan = 0xFF48E5FF, magenta = 0xFFFF72D6, white = 0xFFFFFFFF;
        for (int i = 0; i < 3; i++) {
            float phase = fract((float) (time * 2.0 + i / 3.0));
            float radius = 0.22f + phase * 1.44f;
            int color = mix(cyan, magenta, i / 2.0f);
            drawFloorBloom(radial, pose, radius, 0.12f + phase * 0.06f, 0.026f,
                    color, Math.round(150 * alpha * (1.0f - phase)), lx, ly, lz, ux, uy, uz);
            drawCylinderRing(glow, pose, radius, 0.026f + phase * 0.012f, 0.034f,
                    color, Math.round(232 * alpha * (1.0f - phase)), Math.round(100 * alpha * (1.0f - phase)));
        }
        if (!firstPerson) {
            drawEqualizerPrisms(glow, radial, pose, time, alpha, cyan, magenta, white);
            drawMusicNotes(radial, star, pose, time, alpha, cyan, magenta, lx, ly, lz, ux, uy, uz);
        }
    }

    // -------------------------------------------------------------------------
    // Stored ribbon head histories: two additive layers (wide textured edge + white-hot core).
    // -------------------------------------------------------------------------



    private static void drawFloorBloom(VertexConsumer radial, PoseStack.Pose pose,
                                       float radius, float width, float y, int color, int alpha,
                                       float lx, float ly, float lz, float ux, float uy, float uz) {
        drawSpriteFromBasis(radial, pose, 0.0f, y, 0.0f, radius * 0.95f, radius * 0.95f,
                color, Math.round(alpha * 0.48f), 1.0f, 0.0f, 0.0f, 0.0f, 0.0f, 1.0f);
        for (int band = 0; band < 3; band++) {
            float inner = radius - width * 0.5f + width * band / 3.0f;
            float outer = radius - width * 0.5f + width * (band + 1) / 3.0f;
            int bandAlpha = Math.round(alpha * (float) Math.sin(Math.PI * (band + 0.5f) / 3.0f));
            drawHorizontalAnnulus(radial, pose, inner, outer, y, color, bandAlpha);
        }
    }

    private static void drawCylinderRing(VertexConsumer glow, PoseStack.Pose pose, float radius,
                                         float width, float y, int color, int topAlpha, int sideAlpha) {
        float inner = Math.max(0.02f, radius - width * 0.5f);
        float outer = radius + width * 0.5f;
        float bottom = Math.max(0.012f, y - 0.018f);
        for (int i = 0; i < RING_SEGMENTS; i++) {
            double a0 = TAU * i / RING_SEGMENTS, a1 = TAU * (i + 1) / RING_SEGMENTS;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            addColorQuad(glow, pose,
                    inner * c0, y, inner * s0,
                    inner * c1, y, inner * s1,
                    outer * c1, y, outer * s1,
                    outer * c0, y, outer * s0, color, topAlpha);
            addColorQuad(glow, pose,
                    outer * c0, bottom, outer * s0,
                    outer * c1, bottom, outer * s1,
                    outer * c1, y, outer * s1,
                    outer * c0, y, outer * s0, color, sideAlpha);
            addColorQuad(glow, pose,
                    inner * c1, bottom, inner * s1,
                    inner * c0, bottom, inner * s0,
                    inner * c0, y, inner * s0,
                    inner * c1, y, inner * s1, color, Math.round(sideAlpha * 0.7f));
        }
    }

    private static void drawHorizontalAnnulus(VertexConsumer out, PoseStack.Pose pose,
                                              float inner, float outer, float y, int color, int alpha) {
        for (int i = 0; i < RING_SEGMENTS; i++) {
            double a0 = TAU * i / RING_SEGMENTS, a1 = TAU * (i + 1) / RING_SEGMENTS;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            addColorQuad(out, pose, inner * c0, y, inner * s0,
                    inner * c1, y, inner * s1,
                    outer * c1, y, outer * s1,
                    outer * c0, y, outer * s0, color, alpha);
        }
    }

    private static void drawLightColumn(VertexConsumer glow, PoseStack.Pose pose,
                                        double time, float alpha, int first, int second) {
        for (int i = 0; i < 8; i++) {
            float a = (float) (time * 0.17 + i * Math.PI / 4.0);
            float x = (float) Math.cos(a) * 0.16f, z = (float) Math.sin(a) * 0.16f;
            float w = 0.025f + 0.012f * (float) Math.sin(time * 2.5 + i);
            int color = mix(first, second, i / 7.0f);
            addColorQuad(glow, pose, x - w, 0.04f, z, x + w, 0.04f, z,
                    x + w * 0.28f, 2.1f, z + 0.02f, x - w * 0.28f, 2.1f, z - 0.02f,
                    color, clamp8(Math.round(76 * alpha)));
        }
    }

    private static void drawOrbitSparks(VertexConsumer radial, VertexConsumer star,
                                         PoseStack.Pose pose, double time, float alpha,
                                         int first, int second, int count,
                                         float lx, float ly, float lz,
                                         float ux, float uy, float uz) {
        for (int i = 0; i < count; i++) {
            float phase = fract((float) (time * 0.23 + i / (float) count));
            float angle = (float) (time * 0.46 + i * TAU / count);
            float radius = 0.49f + 0.12f * (float) Math.sin(i * 2.37 + time * 0.6);
            float x = (float) Math.cos(angle) * radius;
            float z = (float) Math.sin(angle) * radius;
            float y = 0.34f + phase * 1.86f;
            int color = mix(first, second, i / (float) Math.max(1, count - 1));
            int alphaNow = clamp8(Math.round(alpha * 176 * (1.0f - phase * 0.42f)));
            float size = 0.038f + 0.018f * (float) Math.sin(time * 3.2 + i);
            drawSprite(radial, pose, x, y, z, size * 2.4f, size * 2.4f,
                    color, alphaNow, lx, ly, lz, ux, uy, uz);
            drawSprite(star, pose, x, y, z, size, size,
                    0xFFFFFFFF, clamp8(Math.round(alpha * 250 * (1.0f - phase))),
                    lx, ly, lz, ux, uy, uz);
        }
    }

    private static void drawRisingSparks(VertexConsumer radial, VertexConsumer star, PoseStack.Pose pose,
                                         double time, float alpha, int first, int second,
                                         float lx, float ly, float lz, float ux, float uy, float uz) {
        for (int i = 0; i < 12; i++) {
            float phase = fract((float) (time * 0.28 + i * 0.083));
            float angle = (float) (time * 0.55 + i * TAU / 12.0);
            float radius = 0.72f + 0.08f * (float) Math.sin(time + i);
            float x = (float) Math.cos(angle) * radius;
            float z = (float) Math.sin(angle) * radius;
            float y = 0.08f + phase * 1.65f;
            int color = mix(first, second, i / 11.0f);
            drawSprite(radial, pose, x, y, z, 0.10f, 0.10f,
                    color, clamp8(Math.round(120 * alpha * (1.0f - phase * 0.45f))),
                    lx, ly, lz, ux, uy, uz);
            drawSprite(star, pose, x, y, z, 0.042f, 0.042f,
                    0xFFFFFFFF, clamp8(Math.round(236 * alpha * (1.0f - phase))),
                    lx, ly, lz, ux, uy, uz);
        }
    }

    private static void drawTiltedHalo(VertexConsumer glow, VertexConsumer radial, PoseStack.Pose pose,
                                       double time, float radius, float y, int gold, int edge, float alpha,
                                       float lx, float ly, float lz, float ux, float uy, float uz) {
        float tilt = 0.28f;
        float planeNy = -tilt / (float) Math.sqrt(1.0f + tilt * tilt);
        float planeNz = 1.0f / (float) Math.sqrt(1.0f + tilt * tilt);
        float halfWidth = 0.014f;
        for (int i = 0; i < RING_SEGMENTS; i++) {
            float a0 = (float) (time * 0.34 + TAU * i / RING_SEGMENTS);
            float a1 = (float) (time * 0.34 + TAU * (i + 1) / RING_SEGMENTS);
            float x0 = (float) Math.cos(a0) * radius;
            float z0 = (float) Math.sin(a0) * radius;
            float y0 = y + (float) Math.sin(a0) * radius * tilt;
            float x1 = (float) Math.cos(a1) * radius;
            float z1 = (float) Math.sin(a1) * radius;
            float y1 = y + (float) Math.sin(a1) * radius * tilt;

            float tx0 = -(float) Math.sin(a0), ty0 = tilt * (float) Math.cos(a0), tz0 = (float) Math.cos(a0);
            float nx0 = ty0 * planeNz - tz0 * planeNy;
            float ny0 = -tx0 * planeNz;
            float nz0 = tx0 * planeNy;
            float n0 = (float) Math.sqrt(nx0 * nx0 + ny0 * ny0 + nz0 * nz0);
            nx0 /= n0; ny0 /= n0; nz0 /= n0;

            float tx1 = -(float) Math.sin(a1), ty1 = tilt * (float) Math.cos(a1), tz1 = (float) Math.cos(a1);
            float nx1 = ty1 * planeNz - tz1 * planeNy;
            float ny1 = -tx1 * planeNz;
            float nz1 = tx1 * planeNy;
            float n1 = (float) Math.sqrt(nx1 * nx1 + ny1 * ny1 + nz1 * nz1);
            nx1 /= n1; ny1 /= n1; nz1 /= n1;

            addColorQuad(glow, pose,
                    x0 - nx0 * halfWidth, y0 - ny0 * halfWidth, z0 - nz0 * halfWidth,
                    x0 + nx0 * halfWidth, y0 + ny0 * halfWidth, z0 + nz0 * halfWidth,
                    x1 + nx1 * halfWidth, y1 + ny1 * halfWidth, z1 + nz1 * halfWidth,
                    x1 - nx1 * halfWidth, y1 - ny1 * halfWidth, z1 - nz1 * halfWidth,
                    edge, clamp8(Math.round(190 * alpha)));
            if (i % 8 == 0) {
                drawSprite(radial, pose, x0, y0, z0, 0.028f, 0.028f,
                        gold, clamp8(Math.round(128 * alpha)), lx, ly, lz, ux, uy, uz);
            }
        }
    }

    private static void drawSmokeShell(VertexConsumer smoke, PoseStack.Pose pose,
                                       double time, float alpha, int black, int violet) {
        if (!ApexAuraPipelines.available() || !ApexAuraPipelines.smokeAvailable()) return;
        final int bands = 9;
        final int segments = 24;
        float scroll = fract((float) (time * 0.025)) * 0.055f;
        for (int yBand = 0; yBand < bands; yBand++) {
            float y0 = 0.08f + yBand * 0.205f;
            float y1 = y0 + 0.22f;
            float bandFade = (float) Math.sin(Math.PI * (yBand + 0.5f) / bands);
            float v0 = yBand / (float) bands + scroll;
            float v1 = (yBand + 1.0f) / bands + scroll;
            for (int segment = 0; segment < segments; segment++) {
                float a0 = (float) (TAU * segment / segments + time * 0.12 + yBand * 0.08);
                float a1 = (float) (TAU * (segment + 1) / segments + time * 0.12 + yBand * 0.08);
                float wobble0 = 0.035f * (float) Math.sin(time * 0.72 + segment * 0.56 + yBand * 0.74);
                float wobble1 = 0.035f * (float) Math.sin(time * 0.72 + (segment + 1) * 0.56 + yBand * 0.74);
                float r0 = (0.355f + wobble0) * (0.92f + 0.08f * bandFade);
                float r1 = (0.355f + wobble1) * (0.92f + 0.08f * bandFade);
                int c = mix(black, violet, 0.025f + 0.055f * (0.5f + 0.5f * (float) Math.sin(time + segment)));
                int a = clamp8(Math.round(alpha * 74.0f * bandFade));
                float x00 = r0 * (float) Math.cos(a0), z00 = r0 * (float) Math.sin(a0);
                float x01 = r1 * (float) Math.cos(a1), z01 = r1 * (float) Math.sin(a1);
                float u0 = segment / (float) segments;
                float u1 = (segment + 1.0f) / segments;
                if (ApexAuraPipelines.available() && ApexAuraPipelines.smokeAvailable()) {
                    ApexAuraPipelines.addTexturedQuad(smoke, pose,
                            x00, y0, z00, u0, v0,
                            x01, y0, z01, u1, v0,
                            x01, y1, z01, u1, v1,
                            x00, y1, z00, u0, v1,
                            red(c), green(c), blue(c), a);
                } else {
                    return;
                }
            }
        }
    }

    private static void drawEqualizerPrisms(VertexConsumer glow, VertexConsumer radial,
                                             PoseStack.Pose pose, double time, float alpha,
                                             int first, int second, int white) {
        for (int bar = 0; bar < SOUND_BARS; bar++) {
            float angle = TAU * bar / SOUND_BARS + (float) time * 0.12f;
            float ca = (float) Math.cos(angle), sa = (float) Math.sin(angle);
            float tx = -sa, tz = ca;
            float beat = (float) Math.sin(time * Math.PI * 4.0 + bar * 0.57);
            float overtone = (float) Math.sin(time * Math.PI * 2.0 + bar * 1.19 + 0.7);
            float level = Math.max(0.0f, 0.5f + 0.25f * beat + 0.16f * overtone);
            float height = 0.34f + level * 0.34f;
            float inner = 0.64f, outer = 0.75f;
            float halfWidth = 0.014f;
            float ix0 = ca * inner - tx * halfWidth, iz0 = sa * inner - tz * halfWidth;
            float ix1 = ca * inner + tx * halfWidth, iz1 = sa * inner + tz * halfWidth;
            float ox0 = ca * outer - tx * halfWidth, oz0 = sa * outer - tz * halfWidth;
            float ox1 = ca * outer + tx * halfWidth, oz1 = sa * outer + tz * halfWidth;
            int color = mix(first, second, bar / (float) (SOUND_BARS - 1));
            int a = clamp8(Math.round(alpha * 126));
            addColorQuad(glow, pose, ix0, 0.34f, iz0, ix1, 0.34f, iz1,
                    ix1, height, iz1, ix0, height, iz0, color, a);
            addColorQuad(glow, pose, ox1, 0.34f, oz1, ox0, 0.34f, oz0,
                    ox0, height, oz0, ox1, height, oz1, color, a);
            addColorQuad(glow, pose, ix1, 0.34f, iz1, ox1, 0.34f, oz1,
                    ox1, height, oz1, ix1, height, iz1, mix(color, white, 0.14f), a);
            addColorQuad(glow, pose, ox0, 0.34f, oz0, ix0, 0.34f, iz0,
                    ix0, height, iz0, ox0, height, oz0, color, a);
            addColorQuad(glow, pose, ix0, height, iz0, ix1, height, iz1,
                    ox1, height, oz1, ox0, height, oz0, white,
                    clamp8(Math.round(alpha * 176)));
            drawSpriteFromBasis(radial, pose, ca * 0.69f, 0.30f, sa * 0.69f,
                    0.046f, 0.026f, color, clamp8(Math.round(alpha * 82)),
                    tx, 0.0f, tz, 0.0f, 1.0f, 0.0f);
        }
    }

    private static void drawMusicNotes(VertexConsumer radial, VertexConsumer star,
                                       PoseStack.Pose pose, double time, float alpha,
                                       int first, int second, float lx, float ly, float lz,
                                       float ux, float uy, float uz) {
        for (int i = 0; i < 8; i++) {
            float phase = fract((float) (time * 0.16 + i * 0.13));
            float a = (float) (time * 0.21 + i * TAU / 8.0);
            float x = (float) Math.cos(a) * (0.75f + 0.08f * (float) Math.sin(i));
            float z = (float) Math.sin(a) * (0.75f + 0.08f * (float) Math.sin(i));
            float y = 0.12f + phase * 1.1f;
            int color = mix(first, second, i / 7.0f);
            drawSprite(radial, pose, x, y, z, 0.08f, 0.08f, color,
                    clamp8(Math.round(alpha * 135 * (1.0f - phase * 0.5f))),
                    lx, ly, lz, ux, uy, uz);
            drawSprite(star, pose, x, y + 0.10f, z, 0.033f, 0.033f,
                    0xFFFFFFFF, clamp8(Math.round(alpha * 220 * (1.0f - phase))),
                    lx, ly, lz, ux, uy, uz);
        }
    }

    // -------------------------------------------------------------------------
    // Reusable client particle pool and emissive billboard sprites.
    // -------------------------------------------------------------------------

    private static void updateParticles(double time, double dt, float intensity, ApexAuraStyle style) {
        if (style == ApexAuraStyle.GOLD_REDEMPTION || style == ApexAuraStyle.GLASS_FORM) {
            for (Particle particle : PARTICLES) particle.active = false;
            return;
        }
        int base = switch (style) {
            case GOLD_REDEMPTION -> 10;
            case DARK_CELESTIA -> 6;
            case SOUNDPHILE_HEAVEN -> 8;
            default -> 8;
        };
        int scale = switch (style) {
            case GOLD_REDEMPTION -> 48;
            case DARK_CELESTIA -> 16;
            case SOUNDPHILE_HEAVEN -> 34;
            default -> 26;
        };
        int desired = Math.min(MAX_PARTICLES, base + Math.round(intensity * scale));
        int active = 0;
        for (Particle particle : PARTICLES) {
            if (!particle.active) continue;
            particle.age += (float) dt;
            if (particle.age >= particle.lifetime) {
                particle.active = false;
                continue;
            }
            particle.vy -= 0.10f * (float) dt;
            particle.x += particle.vx * (float) dt;
            particle.y += particle.vy * (float) dt;
            particle.z += particle.vz * (float) dt;
            active++;
        }
        if (active >= desired || RANDOM.nextFloat() > Math.min(0.88f, dt * (36.0f + intensity * 112.0f))) return;
        int color = switch (style) {
            case GOLD_REDEMPTION -> RANDOM.nextBoolean() ? 0xFFFFC968 : 0xFFFFF0C8;
            case DARK_CELESTIA -> RANDOM.nextBoolean() ? 0xFF514568 : 0xFFB9B2D0;
            case SOUNDPHILE_HEAVEN -> RANDOM.nextBoolean() ? 0xFF58E9FF : 0xFFFF6DDA;
            default -> RANDOM.nextBoolean() ? VisualSettings.accentColor : VisualSettings.secondaryColor;
        };
        for (Particle particle : PARTICLES) {
            if (particle.active) continue;
            float angle = RANDOM.nextFloat() * TAU;
            float radius = 0.24f + RANDOM.nextFloat() * 0.52f;
            particle.x = (float) Math.cos(angle) * radius;
            particle.z = (float) Math.sin(angle) * radius;
            particle.y = 0.08f + RANDOM.nextFloat() * 0.5f;
            particle.vx = (float) Math.cos(angle + 1.3f) * (0.08f + RANDOM.nextFloat() * 0.15f);
            particle.vy = 0.34f + RANDOM.nextFloat() * 0.62f;
            particle.vz = (float) Math.sin(angle + 1.3f) * (0.08f + RANDOM.nextFloat() * 0.15f);
            particle.age = 0.0f;
            particle.lifetime = 0.85f + RANDOM.nextFloat() * 1.55f;
            particle.size = style == ApexAuraStyle.DARK_CELESTIA
                    ? 0.012f + RANDOM.nextFloat() * 0.018f
                    : 0.024f + RANDOM.nextFloat() * 0.030f;
            particle.color = color;
            particle.active = true;
            break;
        }
    }

    private static void drawParticles(VertexConsumer radial, VertexConsumer star, PoseStack.Pose pose,
                                      double time, float alpha,
                                      float lx, float ly, float lz, float ux, float uy, float uz,
                                      boolean firstPerson, ApexAuraStyle style) {
        if (style == ApexAuraStyle.GOLD_REDEMPTION || style == ApexAuraStyle.GLASS_FORM
                || !ApexAuraPipelines.available()) return;
        int limit = firstPerson ? 12 : MAX_PARTICLES;
        for (int i = 0; i < limit; i++) {
            Particle p = PARTICLES[i];
            if (!p.active) continue;
            float life = p.age / p.lifetime;
            float fade = (float) Math.sin(Math.PI * life);
            float darkScale = style == ApexAuraStyle.DARK_CELESTIA ? 0.58f : 1.0f;
            float size = p.size * (0.72f + 0.46f * (float) Math.sin(Math.PI * life));
            int glowAlpha = clamp8(Math.round(alpha * (style == ApexAuraStyle.DARK_CELESTIA ? 48 : 112) * fade));
            drawSprite(radial, pose, p.x, p.y, p.z, size * 2.25f, size * 2.25f,
                    p.color, clamp8(Math.round(glowAlpha * darkScale)),
                    lx, ly, lz, ux, uy, uz);
            if ((i % 5) == 0) {
                drawSprite(star, pose, p.x, p.y, p.z, size * 0.44f, size * 0.44f,
                        style == ApexAuraStyle.DARK_CELESTIA ? 0xFFB9B5C9 : 0xFFFFFFFF,
                        clamp8(Math.round(alpha * (style == ApexAuraStyle.DARK_CELESTIA ? 92 : 175) * fade)),
                        lx, ly, lz, ux, uy, uz);
            }
        }
    }

    private static void drawSprite(VertexConsumer sprite, PoseStack.Pose pose,
                                   float x, float y, float z, float width, float height,
                                   int color, int alpha,
                                   float lx, float ly, float lz, float ux, float uy, float uz) {
        float halfW = width * 0.5f, halfH = height * 0.5f;
        drawSpriteFromBasis(sprite, pose, x, y, z, halfW, halfH,
                color, alpha, lx, ly, lz, ux, uy, uz);
    }

    private static void drawSpriteFromBasis(VertexConsumer sprite, PoseStack.Pose pose,
                                            float x, float y, float z,
                                            float halfW, float halfH, int color, int alpha,
                                            float lx, float ly, float lz, float ux, float uy, float uz) {
        float leftX = x - lx * halfW - ux * halfH;
        float leftY = y - ly * halfW - uy * halfH;
        float leftZ = z - lz * halfW - uz * halfH;
        float rightX = x + lx * halfW - ux * halfH;
        float rightY = y + ly * halfW - uy * halfH;
        float rightZ = z + lz * halfW - uz * halfH;
        float topX = x + lx * halfW + ux * halfH;
        float topY = y + ly * halfW + uy * halfH;
        float topZ = z + lz * halfW + uz * halfH;
        float bottomX = x - lx * halfW + ux * halfH;
        float bottomY = y - ly * halfW + uy * halfH;
        float bottomZ = z - lz * halfW + uz * halfH;
        if (ApexAuraPipelines.available()) {
            int r = red(color), g = green(color), b = blue(color);
            ApexAuraPipelines.addTexturedQuad(sprite, pose,
                    leftX, leftY, leftZ, 0, 0,
                    rightX, rightY, rightZ, 1, 0,
                    topX, topY, topZ, 1, 1,
                    bottomX, bottomY, bottomZ, 0, 1,
                    r, g, b, alpha);
        }
    }

    // -------------------------------------------------------------------------
    // Geometry helpers. Every glow surface uses the additive material; smoke stays alpha blended.
    // -------------------------------------------------------------------------

    private static void drawEqualizerPrismBase(VertexConsumer glow, PoseStack.Pose pose,
                                               float x, float y, float z, float radius,
                                               int color, int alpha, double time, int index) {
        // This overload is deliberately reserved for the glow base and keeps it cylindrical.
        float pulse = 1.0f + 0.12f * (float) Math.sin(time * 4.0 + index * 0.52);
        drawCylinderRing(glow, pose, radius * pulse, 0.02f, y, color, alpha, Math.round(alpha * 0.4f));
    }

    private static void drawSprite(VertexConsumer glow, PoseStack.Pose pose,
                                   float x, float y, float z, float half, int color, int alpha) {
        addColorQuad(glow, pose, x - half, y - half, z, x + half, y - half, z,
                x + half, y + half, z, x - half, y + half, z, color, alpha);
    }

    private static void addColorQuad(VertexConsumer out, PoseStack.Pose pose,
                                     float x0, float y0, float z0, float x1, float y1, float z1,
                                     float x2, float y2, float z2, float x3, float y3, float z3,
                                     int color, int alpha) {
        int a = clamp8(alpha);
        out.addVertex(pose, x0, y0, z0).setColor(red(color), green(color), blue(color), a);
        out.addVertex(pose, x1, y1, z1).setColor(red(color), green(color), blue(color), a);
        out.addVertex(pose, x2, y2, z2).setColor(red(color), green(color), blue(color), a);
        out.addVertex(pose, x3, y3, z3).setColor(red(color), green(color), blue(color), a);
    }

    private static void clearParticles() {
        for (Particle p : PARTICLES) p.active = false;
    }

    private static float smoothstep(float edge0, float edge1, float x) {
        float t = Math.max(0.0f, Math.min(1.0f, (x - edge0) / (edge1 - edge0)));
        return t * t * (3.0f - 2.0f * t);
    }

    private static float fract(float value) { return value - (float) Math.floor(value); }
    private static int clamp8(int value) { return Math.max(0, Math.min(255, value)); }
    private static int red(int color) { return (color >>> 16) & 255; }
    private static int green(int color) { return (color >>> 8) & 255; }
    private static int blue(int color) { return color & 255; }

    private static int mix(int from, int to, float amount) {
        float t = Math.max(0.0f, Math.min(1.0f, amount));
        int r = Math.round(red(from) * (1.0f - t) + red(to) * t);
        int g = Math.round(green(from) * (1.0f - t) + green(to) * t);
        int b = Math.round(blue(from) * (1.0f - t) + blue(to) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }
}
