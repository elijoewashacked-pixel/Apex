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
            particleUpdateAccumulator = 0.0f;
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
        // Keep the existing reduced first-person rendering path; full effects remain visible in F5.
        if (context == null || context.matrices() == null || context.consumers() == null) return;

        float intensity = VisualSettings.clamp(VisualSettings.selfAuraIntensity, 0.0f, 1.0f);
        if (intensity <= 0.001f) return;

        ApexAuraStyle style = ApexAuraStyle.fromIndex(VisualSettings.selfAuraStyle);
        boolean glassForm = style == ApexAuraStyle.GLASS_FORM;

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
        int particleBudget = adaptiveParticleBudget(client.getFps());
        if (drawIntensity <= 0.002f) {
            if (!firstPerson) tickParticles(seconds, dt, intensity, style, particleBudget);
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
            VertexConsumer star = additive ? context.consumers().getBuffer(ApexAuraPipelines.additiveStar()) : radial;
            VertexConsumer smoke = additive && ApexAuraPipelines.smokeAvailable()
                    ? context.consumers().getBuffer(ApexAuraPipelines.normalSmoke()) : normal;

            tickParticles(seconds, dt, intensity, style, particleBudget);
            drawPaletteFootGlow(glow, radial, pose, seconds, drawIntensity, firstPerson,
                    lx, ly, lz, ux, uy, uz);
            if (glassForm) return;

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
                case PRISM_SERAPH -> renderPrismSeraph(glow, radial, star, pose, seconds,
                        drawIntensity, lx, ly, lz, ux, uy, uz, firstPerson);
                case SOLAR_BLOOM -> renderSolarBloom(glow, radial, star, pose, seconds,
                        drawIntensity, lx, ly, lz, ux, uy, uz, firstPerson);
                case NEBULA_DRIFT -> renderNebulaDrift(glow, radial, star, smoke, pose, seconds,
                        drawIntensity, lx, ly, lz, ux, uy, uz, firstPerson);
            }
            drawParticles(radial, star, pose, seconds, drawIntensity, lx, ly, lz, ux, uy, uz,
                    firstPerson, particleBudget, style);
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

        // The waist trace uses the same wavering aurora geometry instead of a plain metal ring.
        drawGoldAuroraGroundBand(glow, pose, 0.70f, 0.030f, 1.03f,
                time, 4.2f, orangeGold, gold, Math.round(alpha * 76.0f));

        // Thick, high-energy gold neon halo above the head.
        if (!firstPerson) {
            drawGoldNeonHalo(glow, pose, time, 0.51f, 2.13f, alpha, neonGold, ivoryGold);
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
        float nx = 0.055f + 0.018f * (float) Math.sin(time * 0.21);
        float ny = 0.997f;
        float nz = 0.045f + 0.018f * (float) Math.cos(time * 0.18);
        drawHaloTorus3D(glow, pose, time, radius, 0.062f, y,
                nx, ny, nz, 0.18f, 0xFFFF8A16, clamp8(Math.round(alpha * 96.0f)));
        drawHaloTorus3D(glow, pose, time, radius, 0.037f, y,
                nx, ny, nz, 0.18f, gold, clamp8(Math.round(alpha * 224.0f)));
        drawHaloTorus3D(glow, pose, time, radius, 0.014f, y,
                nx, ny, nz, 0.18f, ivoryGold, clamp8(Math.round(alpha * 250.0f)));
        drawHaloTorus3D(glow, pose, time, radius * 1.075f, 0.009f, y + 0.025f,
                0.035f, 0.998f, 0.045f, -0.36f, gold, clamp8(Math.round(alpha * 168.0f)));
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
                float radius0 = 0.82f + 0.035f * (float) Math.sin(time * 0.72 + phase + along0 * 6.0f);
                float radius1 = 0.82f + 0.035f * (float) Math.sin(time * 0.72 + phase + along1 * 6.0f);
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
                float width0 = (0.010f + 0.050f * taper0) * shimmer0;
                float width1 = (0.010f + 0.050f * taper1) * shimmer1;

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
                int bodyAlpha = clamp8(Math.round(alpha * 108.0f * fade0));
                int coreAlpha = clamp8(Math.round(alpha * 184.0f * fade0));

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
                            ivoryGold, clamp8(Math.round(alpha * 94.0f * fade0)));
                }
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



    // -------------------------------------------------------------------------
    // Prism Seraph: iridescent ribbons and a floating, multi-axis crystal halo.
    // -------------------------------------------------------------------------

    private static void renderPrismSeraph(VertexConsumer glow, VertexConsumer radial,
                                          VertexConsumer star, PoseStack.Pose pose, double time,
                                          float alpha, float lx, float ly, float lz,
                                          float ux, float uy, float uz, boolean firstPerson) {
        if (!firstPerson) {
            drawHelixRibbon(glow, pose, time, alpha, 0.25f, 1.38f, 0.79f, 0.042f,
                    0.08f, 2.16f, 0xFF55DFFF, 0xFF9B72FF, 0xFFF1FDFF);
            drawHelixRibbon(glow, pose, time, alpha, 2.34f, 1.38f, 0.83f, 0.038f,
                    0.08f, 2.16f, 0xFFFF72D8, 0xFF8A6BFF, 0xFFE8F8FF);
            drawHelixRibbon(glow, pose, time, alpha, 4.43f, 1.38f, 0.76f, 0.034f,
                    0.08f, 2.16f, 0xFF4C90FF, 0xFF55E8E7, 0xFFFFFFFF);
            float nx = 0.065f + 0.015f * (float) Math.sin(time * 0.24);
            float ny = 0.995f;
            float nz = 0.065f + 0.015f * (float) Math.cos(time * 0.20);
            drawHaloTorus3D(glow, pose, time, 0.50f, 0.070f, 2.14f,
                    nx, ny, nz, 0.24f, 0xFF7658FF, clamp8(Math.round(alpha * 62.0f)));
            drawHaloTorus3D(glow, pose, time, 0.50f, 0.034f, 2.14f,
                    nx, ny, nz, 0.24f, 0xFF9A78FF, clamp8(Math.round(alpha * 175.0f)));
            drawHaloTorus3D(glow, pose, time, 0.50f, 0.012f, 2.14f,
                    nx, ny, nz, 0.24f, 0xFFBDFBFF, clamp8(Math.round(alpha * 245.0f)));
            drawOrbitSparks(radial, star, pose, time, alpha,
                    0xFF64DDFF, 0xFFFF8CE4, 16, lx, ly, lz, ux, uy, uz);
        }
    }

    // -------------------------------------------------------------------------
    // Solar Bloom: broad flame-petals unfurl upward from the player's feet.
    // -------------------------------------------------------------------------

    private static void renderSolarBloom(VertexConsumer glow, VertexConsumer radial,
                                         VertexConsumer star, PoseStack.Pose pose, double time,
                                         float alpha, float lx, float ly, float lz,
                                         float ux, float uy, float uz, boolean firstPerson) {
        if (!firstPerson) {
            drawSolarPetals(glow, pose, time, alpha);
            float nx = 0.060f + 0.012f * (float) Math.sin(time * 0.17);
            float ny = 0.997f;
            float nz = 0.045f + 0.012f * (float) Math.cos(time * 0.19);
            drawHaloTorus3D(glow, pose, time, 0.52f, 0.074f, 2.14f,
                    nx, ny, nz, -0.18f, 0xFFFF7B1E, clamp8(Math.round(alpha * 66.0f)));
            drawHaloTorus3D(glow, pose, time, 0.52f, 0.050f, 2.14f,
                    nx, ny, nz, -0.18f, 0xFFFF8A21, clamp8(Math.round(alpha * 112.0f)));
            drawHaloTorus3D(glow, pose, time, 0.52f, 0.027f, 2.14f,
                    nx, ny, nz, -0.18f, 0xFFFFC64D, clamp8(Math.round(alpha * 220.0f)));
            drawHaloTorus3D(glow, pose, time, 0.52f, 0.010f, 2.14f,
                    nx, ny, nz, -0.18f, 0xFFFFF1B0, clamp8(Math.round(alpha * 248.0f)));
            drawOrbitSparks(radial, star, pose, time, alpha,
                    0xFFFF9E27, 0xFFFFF0A8, 18, lx, ly, lz, ux, uy, uz);
        }
    }

    // -------------------------------------------------------------------------
    // Nebula Drift: a soft volumetric cloud, star drift and intersecting 3D halo paths.
    // -------------------------------------------------------------------------

    private static void renderNebulaDrift(VertexConsumer glow, VertexConsumer radial,
                                          VertexConsumer star, VertexConsumer smoke,
                                          PoseStack.Pose pose, double time, float alpha,
                                          float lx, float ly, float lz,
                                          float ux, float uy, float uz, boolean firstPerson) {
        if (!firstPerson) {
            drawSmokeShell(smoke, pose, time, alpha, 0xFF080D27, 0xFF35216F);
            drawHelixRibbon(glow, pose, time, alpha, 0.12f, 0.92f, 0.77f, 0.030f,
                    0.12f, 2.14f, 0xFF694EFF, 0xFF3E85E9, 0xFFB7AEFF);
            drawHelixRibbon(glow, pose, time, alpha, 3.15f, -0.86f, 0.83f, 0.028f,
                    0.12f, 2.14f, 0xFF2BA9D8, 0xFF8760E8, 0xFFB8F5FF);
            drawHaloTorus3D(glow, pose, time, 0.49f, 0.066f, 2.14f,
                    0.055f, 0.997f, 0.055f, (float) (time * 0.06),
                    0xFF6147C6, clamp8(Math.round(alpha * 58.0f)));
            drawHaloTorus3D(glow, pose, time, 0.49f, 0.026f, 2.14f,
                    0.055f, 0.997f, 0.055f, (float) (time * 0.06),
                    0xFF7555D9, clamp8(Math.round(alpha * 180.0f)));
            drawHaloTorus3D(glow, pose, time, 0.49f, 0.009f, 2.14f,
                    0.055f, 0.997f, 0.055f, (float) (time * 0.06),
                    0xFFAABEFF, clamp8(Math.round(alpha * 224.0f)));
            drawOrbitSparks(radial, star, pose, time, alpha,
                    0xFF5A6FFF, 0xFFB7EDFF, 18, lx, ly, lz, ux, uy, uz);
        }
    }

    /**
     * Build a true 3D tube torus. The ring plane is defined by a 3D normal and
     * an orthonormal XYZ basis; the tube itself also has depth around that plane.
     */
    private static void drawHaloTorus3D(VertexConsumer glow, PoseStack.Pose pose,
                                        double time, float radius, float tubeRadius, float centerY,
                                        float normalX, float normalY, float normalZ, float spin,
                                        int color, int alpha) {
        float normalLength = (float) Math.sqrt(normalX * normalX
                + normalY * normalY + normalZ * normalZ);
        if (normalLength < 1.0e-5f) return;
        float nx = normalX / normalLength;
        float ny = normalY / normalLength;
        float nz = normalZ / normalLength;

        float refX = Math.abs(ny) < 0.88f ? 0.0f : 1.0f;
        float refY = Math.abs(ny) < 0.88f ? 1.0f : 0.0f;
        float refZ = 0.0f;
        float ux = refY * nz - refZ * ny;
        float uy = refZ * nx - refX * nz;
        float uz = refX * ny - refY * nx;
        float uLength = (float) Math.sqrt(ux * ux + uy * uy + uz * uz);
        ux /= uLength;
        uy /= uLength;
        uz /= uLength;
        float vx = ny * uz - nz * uy;
        float vy = nz * ux - nx * uz;
        float vz = nx * uy - ny * ux;

        float rotation = spin + (float) (time * 0.085);
        float cs = (float) Math.cos(rotation);
        float sn = (float) Math.sin(rotation);
        float rx = ux * cs + vx * sn;
        float ry = uy * cs + vy * sn;
        float rz = uz * cs + vz * sn;
        float sx = -ux * sn + vx * cs;
        float sy = -uy * sn + vy * cs;
        float sz = -uz * sn + vz * cs;

        final int majorSegments = 64;
        final int minorSegments = 8;
        for (int major = 0; major < majorSegments; major++) {
            float a0 = TAU * major / majorSegments;
            float a1 = TAU * (major + 1) / majorSegments;
            float ca0 = (float) Math.cos(a0), sa0 = (float) Math.sin(a0);
            float ca1 = (float) Math.cos(a1), sa1 = (float) Math.sin(a1);
            float radial0x = rx * ca0 + sx * sa0;
            float radial0y = ry * ca0 + sy * sa0;
            float radial0z = rz * ca0 + sz * sa0;
            float radial1x = rx * ca1 + sx * sa1;
            float radial1y = ry * ca1 + sy * sa1;
            float radial1z = rz * ca1 + sz * sa1;

            for (int minor = 0; minor < minorSegments; minor++) {
                float b0 = TAU * minor / minorSegments;
                float b1 = TAU * (minor + 1) / minorSegments;
                float cb0 = (float) Math.cos(b0), sb0 = (float) Math.sin(b0);
                float cb1 = (float) Math.cos(b1), sb1 = (float) Math.sin(b1);
                float rr0 = radius + tubeRadius * cb0;
                float rr1 = radius + tubeRadius * cb1;

                float x00 = radial0x * rr0 + nx * tubeRadius * sb0;
                float y00 = centerY + radial0y * rr0 + ny * tubeRadius * sb0;
                float z00 = radial0z * rr0 + nz * tubeRadius * sb0;
                float x10 = radial1x * rr0 + nx * tubeRadius * sb0;
                float y10 = centerY + radial1y * rr0 + ny * tubeRadius * sb0;
                float z10 = radial1z * rr0 + nz * tubeRadius * sb0;
                float x11 = radial1x * rr1 + nx * tubeRadius * sb1;
                float y11 = centerY + radial1y * rr1 + ny * tubeRadius * sb1;
                float z11 = radial1z * rr1 + nz * tubeRadius * sb1;
                float x01 = radial0x * rr1 + nx * tubeRadius * sb1;
                float y01 = centerY + radial0y * rr1 + ny * tubeRadius * sb1;
                float z01 = radial0z * rr1 + nz * tubeRadius * sb1;

                addColorQuad(glow, pose, x00, y00, z00, x10, y10, z10,
                        x11, y11, z11, x01, y01, z01, color, alpha);
            }
        }
    }

    /** Smooth, volumetric aurora ribbon that spirals from the feet to the head. */
    private static void drawHelixRibbon(VertexConsumer glow, PoseStack.Pose pose,
                                        double time, float alpha, float phase, float turns,
                                        float radius, float halfWidth, float startY, float endY,
                                        int edgeColor, int bodyColor, int coreColor) {
        final int samples = 64;
        for (int i = 0; i < samples; i++) {
            float t0 = i / (float) samples;
            float t1 = (i + 1.0f) / samples;
            float a0 = phase + (float) (time * 0.22) + t0 * TAU * turns;
            float a1 = phase + (float) (time * 0.22) + t1 * TAU * turns;
            float r0 = radius + 0.028f * (float) Math.sin(time * 0.75 + t0 * TAU * 2.0 + phase);
            float r1 = radius + 0.028f * (float) Math.sin(time * 0.75 + t1 * TAU * 2.0 + phase);
            float x0 = (float) Math.cos(a0) * r0;
            float z0 = (float) Math.sin(a0) * r0;
            float x1 = (float) Math.cos(a1) * r1;
            float z1 = (float) Math.sin(a1) * r1;
            float y0 = startY + (endY - startY) * t0
                    + 0.022f * (float) Math.sin(t0 * TAU * 2.0 + time + phase);
            float y1 = startY + (endY - startY) * t1
                    + 0.022f * (float) Math.sin(t1 * TAU * 2.0 + time + phase);
            float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
            float s0x = -(float) Math.sin(a0) * dy;
            float s0y = (float) Math.sin(a0) * dx - (float) Math.cos(a0) * dz;
            float s0z = (float) Math.cos(a0) * dy;
            float s1x = -(float) Math.sin(a1) * dy;
            float s1y = (float) Math.sin(a1) * dx - (float) Math.cos(a1) * dz;
            float s1z = (float) Math.cos(a1) * dy;
            float n0 = (float) Math.sqrt(s0x * s0x + s0y * s0y + s0z * s0z);
            float n1 = (float) Math.sqrt(s1x * s1x + s1y * s1y + s1z * s1z);
            if (n0 < 1.0e-5f || n1 < 1.0e-5f) continue;
            s0x /= n0; s0y /= n0; s0z /= n0;
            s1x /= n1; s1y /= n1; s1z /= n1;
            float taper = 0.30f + 0.70f * (float) Math.pow(Math.sin(Math.PI * t0), 0.45);
            float width = halfWidth * taper;

            addRibbonLayer(glow, pose, x0, y0, z0, s0x, s0y, s0z,
                    x1, y1, z1, s1x, s1y, s1z, width * 1.60f,
                    edgeColor, clamp8(Math.round(alpha * 54.0f * taper)));
            addRibbonLayer(glow, pose, x0, y0, z0, s0x, s0y, s0z,
                    x1, y1, z1, s1x, s1y, s1z, width * 0.78f,
                    bodyColor, clamp8(Math.round(alpha * 142.0f * taper)));
            addRibbonLayer(glow, pose, x0, y0, z0, s0x, s0y, s0z,
                    x1, y1, z1, s1x, s1y, s1z, width * 0.15f,
                    coreColor, clamp8(Math.round(alpha * 230.0f * taper)));
        }
    }

    /** Petal-shaped strips that open outward, curl upward and taper to a bright point. */
    private static void drawSolarPetals(VertexConsumer glow, PoseStack.Pose pose,
                                        double time, float alpha) {
        final int petals = 8;
        final int samples = 42;
        for (int petal = 0; petal < petals; petal++) {
            float phase = petal * TAU / petals;
            int outer = petal % 2 == 0 ? 0xFFFF7B19 : 0xFFFF9E26;
            int center = petal % 2 == 0 ? 0xFFFFBD42 : 0xFFFFD86A;
            for (int i = 0; i < samples; i++) {
                float t0 = i / (float) samples;
                float t1 = (i + 1.0f) / samples;
                float fan0 = (float) Math.sin(Math.PI * t0);
                float fan1 = (float) Math.sin(Math.PI * t1);
                float a0 = phase + (float) (time * 0.16) + 0.44f * fan0;
                float a1 = phase + (float) (time * 0.16) + 0.44f * fan1;
                float r0 = 0.70f + 0.24f * fan0 + 0.06f * t0;
                float r1 = 0.70f + 0.24f * fan1 + 0.06f * t1;
                float x0 = (float) Math.cos(a0) * r0;
                float z0 = (float) Math.sin(a0) * r0;
                float x1 = (float) Math.cos(a1) * r1;
                float z1 = (float) Math.sin(a1) * r1;
                float y0 = 0.10f + t0 * 2.12f;
                float y1 = 0.10f + t1 * 2.12f;
                float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
                float s0x = -(float) Math.sin(a0) * dy;
                float s0y = (float) Math.sin(a0) * dx - (float) Math.cos(a0) * dz;
                float s0z = (float) Math.cos(a0) * dy;
                float s1x = -(float) Math.sin(a1) * dy;
                float s1y = (float) Math.sin(a1) * dx - (float) Math.cos(a1) * dz;
                float s1z = (float) Math.cos(a1) * dy;
                float n0 = (float) Math.sqrt(s0x * s0x + s0y * s0y + s0z * s0z);
                float n1 = (float) Math.sqrt(s1x * s1x + s1y * s1y + s1z * s1z);
                if (n0 < 1.0e-5f || n1 < 1.0e-5f) continue;
                s0x /= n0; s0y /= n0; s0z /= n0;
                s1x /= n1; s1y /= n1; s1z /= n1;
                float width = 0.008f + 0.060f * (float) Math.pow(Math.max(0.0f, fan0), 0.82f);
                float taper = 0.24f + 0.76f * fan0;
                addRibbonLayer(glow, pose, x0, y0, z0, s0x, s0y, s0z,
                        x1, y1, z1, s1x, s1y, s1z, width * 1.55f,
                        outer, clamp8(Math.round(alpha * 46.0f * taper)));
                addRibbonLayer(glow, pose, x0, y0, z0, s0x, s0y, s0z,
                        x1, y1, z1, s1x, s1y, s1z, width * 0.78f,
                        center, clamp8(Math.round(alpha * 118.0f * taper)));
                addRibbonLayer(glow, pose, x0, y0, z0, s0x, s0y, s0z,
                        x1, y1, z1, s1x, s1y, s1z, width * 0.13f,
                        0xFFFFF0BA, clamp8(Math.round(alpha * 194.0f * taper)));
            }
        }
    }

    private static void addRibbonLayer(VertexConsumer glow, PoseStack.Pose pose,
                                       float x0, float y0, float z0,
                                       float sx0, float sy0, float sz0,
                                       float x1, float y1, float z1,
                                       float sx1, float sy1, float sz1,
                                       float halfWidth, int color, int alpha) {
        addColorQuad(glow, pose,
                x0 - sx0 * halfWidth, y0 - sy0 * halfWidth, z0 - sz0 * halfWidth,
                x0 + sx0 * halfWidth, y0 + sy0 * halfWidth, z0 + sz0 * halfWidth,
                x1 + sx1 * halfWidth, y1 + sy1 * halfWidth, z1 + sz1 * halfWidth,
                x1 - sx1 * halfWidth, y1 - sy1 * halfWidth, z1 - sz1 * halfWidth,
                color, alpha);
    }

    private static float particleUpdateAccumulator;
    private static final float PARTICLE_UPDATE_INTERVAL_SECONDS = 1.0f / 120.0f;

    private static void tickParticles(double time, double dt, float intensity,
                                      ApexAuraStyle style, int particleBudget) {
        if (style == ApexAuraStyle.GOLD_REDEMPTION || style == ApexAuraStyle.GLASS_FORM) {
            clearParticles();
            particleUpdateAccumulator = 0.0f;
            return;
        }
        particleUpdateAccumulator = Math.min(0.05f, particleUpdateAccumulator + (float) dt);
        if (particleUpdateAccumulator < PARTICLE_UPDATE_INTERVAL_SECONDS) return;

        float simulationDelta = particleUpdateAccumulator;
        particleUpdateAccumulator = 0.0f;
        updateParticles(time, simulationDelta, intensity, style, particleBudget);
    }

    private static int adaptiveParticleBudget(int fps) {
        if (fps < 30) return 12;
        if (fps < 45) return 20;
        if (fps < 60) return 32;
        if (fps < 90) return 48;
        if (fps < 120) return 64;
        if (fps < 165) return 80;
        return MAX_PARTICLES;
    }

    /**
     * Palette-matched ground glow: a soft core, two thin energy rings and a few
     * orbiting sparks. It is intentionally cheaper than the body ribbons.
     */
    private static void drawPaletteFootGlow(VertexConsumer glow, VertexConsumer radial,
                                            PoseStack.Pose pose, double time, float alpha,
                                            boolean firstPerson,
                                            float lx, float ly, float lz,
                                            float ux, float uy, float uz) {
        int primary = VisualSettings.accentColor | 0xFF000000;
        int secondary = VisualSettings.secondaryColor | 0xFF000000;
        float pulse = 1.0f + 0.045f * (float) Math.sin(time * 1.65);
        float shimmer = 0.5f + 0.5f * (float) Math.sin(time * 0.92 + 0.7);
        float viewScale = firstPerson ? 0.46f : 1.0f;
        int coreColor = mix(primary, secondary, 0.24f + shimmer * 0.34f);

        if (ApexAuraPipelines.available()) {
            drawSpriteFromBasis(radial, pose, 0.0f, 0.022f, 0.0f,
                    0.98f * pulse, 0.74f * pulse, coreColor,
                    clamp8(Math.round(alpha * 72.0f * viewScale)),
                    1.0f, 0.0f, 0.0f, 0.0f, 0.0f, 1.0f);
        }

        drawHorizontalAnnulus(glow, pose, 0.43f * pulse, 0.58f * pulse,
                0.028f, secondary, clamp8(Math.round(alpha * 78.0f * viewScale)));
        drawHorizontalAnnulus(glow, pose, 0.70f * pulse, 0.86f * pulse,
                0.018f, primary, clamp8(Math.round(alpha * 54.0f * viewScale)));

        if (!firstPerson && ApexAuraPipelines.available()) {
            for (int i = 0; i < 6; i++) {
                float angle = (float) (time * 0.24 + i * TAU / 6.0);
                float radius = 0.66f + 0.09f * (float) Math.sin(time * 0.78 + i * 1.4);
                float x = (float) Math.cos(angle) * radius;
                float z = (float) Math.sin(angle) * radius;
                float y = 0.045f + 0.025f * (float) Math.sin(time * 1.9 + i * 1.1);
                int color = mix(primary, secondary, i / 5.0f);
                drawSprite(radial, pose, x, y, z, 0.046f, 0.046f,
                        color, clamp8(Math.round(alpha * 142.0f)),
                        lx, ly, lz, ux, uy, uz);
            }
        }
    }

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
            float x = (float) Math.cos(a) * 0.76f, z = (float) Math.sin(a) * 0.76f;
            float w = 0.012f + 0.006f * (float) Math.sin(time * 2.5 + i);
            int color = mix(first, second, i / 7.0f);
            addColorQuad(glow, pose, x - w, 0.04f, z, x + w, 0.04f, z,
                    x + w * 0.28f, 2.1f, z + 0.02f, x - w * 0.28f, 2.1f, z - 0.02f,
                    color, clamp8(Math.round(48 * alpha)));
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
            float radius = 0.84f + 0.055f * (float) Math.sin(i * 2.37 + time * 0.6);
            float x = (float) Math.cos(angle) * radius;
            float z = (float) Math.sin(angle) * radius;
            float y = 0.34f + phase * 1.86f;
            int color = mix(first, second, i / (float) Math.max(1, count - 1));
            int alphaNow = clamp8(Math.round(alpha * 176 * (1.0f - phase * 0.42f)));
            float size = 0.026f + 0.010f * (float) Math.sin(time * 3.2 + i);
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
            float radius = 0.86f + 0.05f * (float) Math.sin(time + i);
            float x = (float) Math.cos(angle) * radius;
            float z = (float) Math.sin(angle) * radius;
            float y = 0.08f + phase * 1.65f;
            int color = mix(first, second, i / 11.0f);
            drawSprite(radial, pose, x, y, z, 0.065f, 0.065f,
                    color, clamp8(Math.round(120 * alpha * (1.0f - phase * 0.45f))),
                    lx, ly, lz, ux, uy, uz);
            drawSprite(star, pose, x, y, z, 0.030f, 0.030f,
                    0xFFFFFFFF, clamp8(Math.round(236 * alpha * (1.0f - phase))),
                    lx, ly, lz, ux, uy, uz);
        }
    }

    private static void drawTiltedHalo(VertexConsumer glow, VertexConsumer radial, PoseStack.Pose pose,
                                       double time, float radius, float y, int gold, int edge, float alpha,
                                       float lx, float ly, float lz, float ux, float uy, float uz) {
        float nx = 0.045f + 0.015f * (float) Math.sin(time * 0.23);
        float ny = 0.997f;
        float nz = 0.050f + 0.015f * (float) Math.cos(time * 0.19);
        drawHaloTorus3D(glow, pose, time, radius, 0.064f, y,
                nx, ny, nz, -0.24f, 0xFF241A38, clamp8(Math.round(58 * alpha)));
        drawHaloTorus3D(glow, pose, time, radius, 0.026f, y,
                nx, ny, nz, -0.24f, edge, clamp8(Math.round(190 * alpha)));
        drawHaloTorus3D(glow, pose, time, radius, 0.009f, y,
                nx, ny, nz, -0.24f, 0xFFD5C8FF, clamp8(Math.round(224 * alpha)));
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
                float wobble0 = 0.055f * (float) Math.sin(time * 0.72 + segment * 0.56 + yBand * 0.74);
                float wobble1 = 0.055f * (float) Math.sin(time * 0.72 + (segment + 1) * 0.56 + yBand * 0.74);
                float r0 = (0.78f + wobble0) * (0.92f + 0.08f * bandFade);
                float r1 = (0.78f + wobble1) * (0.92f + 0.08f * bandFade);
                int c = mix(black, violet, 0.025f + 0.055f * (0.5f + 0.5f * (float) Math.sin(time + segment)));
                int a = clamp8(Math.round(alpha * 34.0f * bandFade));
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
            float inner = 0.78f, outer = 0.88f;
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
            drawSpriteFromBasis(radial, pose, ca * 0.83f, 0.30f, sa * 0.83f,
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

    private static void updateParticles(double time, double dt, float intensity,
                                         ApexAuraStyle style, int particleBudget) {
        if (style == ApexAuraStyle.GOLD_REDEMPTION || style == ApexAuraStyle.GLASS_FORM) {
            clearParticles();
            return;
        }
        int budget = Math.max(0, Math.min(MAX_PARTICLES, particleBudget));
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
        int desired = Math.min(budget, base + Math.round(intensity * scale));
        int active = 0;
        for (int i = 0; i < PARTICLES.length; i++) {
            Particle particle = PARTICLES[i];
            if (i >= budget) {
                particle.active = false;
                continue;
            }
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
        if (active >= desired || budget == 0
                || RANDOM.nextFloat() > Math.min(0.88f, dt * (36.0f + intensity * 112.0f))) return;
        int color = switch (style) {
            case GOLD_REDEMPTION, SOLAR_BLOOM -> RANDOM.nextBoolean() ? 0xFFFFC968 : 0xFFFFF0C8;
            case DARK_CELESTIA, NEBULA_DRIFT -> RANDOM.nextBoolean() ? 0xFF514568 : 0xFFB9B2D0;
            case SOUNDPHILE_HEAVEN -> RANDOM.nextBoolean() ? 0xFF58E9FF : 0xFFFF6DDA;
            case PRISM_SERAPH -> RANDOM.nextBoolean() ? 0xFF64DFFF : 0xFFFF84E5;
            default -> RANDOM.nextBoolean() ? VisualSettings.accentColor : VisualSettings.secondaryColor;
        };
        for (int i = 0; i < budget; i++) {
            Particle particle = PARTICLES[i];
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
                                      boolean firstPerson, int particleBudget, ApexAuraStyle style) {
        if (style == ApexAuraStyle.GOLD_REDEMPTION || style == ApexAuraStyle.GLASS_FORM
                || !ApexAuraPipelines.available()) return;
        int limit = firstPerson ? Math.min(12, particleBudget)
                : Math.max(0, Math.min(MAX_PARTICLES, particleBudget));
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
