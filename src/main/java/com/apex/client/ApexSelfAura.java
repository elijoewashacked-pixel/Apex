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
    private static final int RIBBON_COUNT = 6;
    private static final int TRAIL_SAMPLES = 32;
    private static final int MAX_PARTICLES = 96;
    private static final int SOUND_BARS = 28;
    private static final float TAU = (float) (Math.PI * 2.0);
    private static final float[][][] TRAILS = new float[RIBBON_COUNT][TRAIL_SAMPLES][3];
    private static final int[] TRAIL_HEAD = new int[RIBBON_COUNT];
    private static final int[] TRAIL_COUNT = new int[RIBBON_COUNT];
    private static final Particle[] PARTICLES = new Particle[MAX_PARTICLES];
    private static final Random RANDOM = new Random(0xA9E5C0DEL);

    private static boolean failed;
    private static boolean wasEnabled;
    private static boolean errorLogged;
    private static boolean trailsSeeded;
    private static double previousSeconds;
    private static float lastTrailIntensity = 1.0f;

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
        WorldRenderEvents.AFTER_ENTITIES.register(ApexSelfAura::render);
    }

    private static void render(WorldRenderContext context) {
        if (!VisualSettings.selfAuraEnabled) {
            wasEnabled = false;
            failed = false;
            trailsSeeded = false;
            return;
        }
        if (!wasEnabled) {
            failed = false;
            errorLogged = false;
            wasEnabled = true;
            previousSeconds = 0.0;
            clearParticles();
            trailsSeeded = false;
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
        if (!ApexAuraPipelines.available()) ApexAuraPipelines.initialize();

        float intensity = VisualSettings.clamp(VisualSettings.selfAuraIntensity, 0.0f, 1.0f);
        if (intensity <= 0.001f) return;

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
            if (!firstPerson) updateParticles(seconds, dt, intensity, ApexAuraStyle.fromIndex(VisualSettings.selfAuraStyle));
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

            ApexAuraStyle style = ApexAuraStyle.fromIndex(VisualSettings.selfAuraStyle);
            if (!firstPerson && distance > 0.7) {
                updateTrails(seconds, intensity);
            }
            updateParticles(seconds, dt, intensity, style);

            switch (style) {
                case RINGS -> renderRings(glow, radial, star, pose, seconds,
                        drawIntensity, intensity, lx, ly, lz, ux, uy, uz, firstPerson);
                case GOLD_REDEMPTION -> renderGold(glow, radial, ribbon, star, pose, seconds,
                        drawIntensity, intensity, lx, ly, lz, ux, uy, uz, firstPerson);
                case DARK_CELESTIA -> renderDark(glow, radial, star, smoke, pose, seconds,
                        drawIntensity, intensity, lx, ly, lz, ux, uy, uz, firstPerson);
                case SOUNDPHILE_HEAVEN -> renderSound(glow, radial, star, pose, seconds,
                        drawIntensity, intensity, lx, ly, lz, ux, uy, uz, firstPerson);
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

    private static void renderGold(VertexConsumer glow, VertexConsumer radial, VertexConsumer ribbon,
                                   VertexConsumer star, PoseStack.Pose pose, double time, float alpha,
                                   float intensity, float lx, float ly, float lz,
                                   float ux, float uy, float uz, boolean firstPerson) {
        int gold = 0xFFFFC24D, orange = 0xFFFF7E25, white = 0xFFFFF4D8;
        float flicker = 0.92f + 0.08f * (float) Math.sin(time * 19.0);
        float expand = fract((float) (time * 0.42));
        drawFloorBloom(radial, pose, 0.74f, 0.20f, 0.022f,
                gold, Math.round(176 * alpha * flicker), lx, ly, lz, ux, uy, uz);
        drawCylinderRing(glow, pose, 0.74f, 0.038f, 0.045f,
                white, Math.round(248 * alpha * flicker), Math.round(92 * alpha));
        drawFloorBloom(radial, pose, 0.62f + expand * 0.86f, 0.13f, 0.032f,
                orange, Math.round(100 * alpha * (1.0f - expand)), lx, ly, lz, ux, uy, uz);
        if (firstPerson) return;

        for (int i = 0; i < RIBBON_COUNT; i++) {
            drawRibbonTrail(ribbon, glow, pose, i, alpha * flicker, gold, orange, white,
                    lx, ly, lz, ux, uy, uz);
        }
        drawCylinderRing(glow, pose, 0.47f, 0.026f, 2.14f,
                gold, Math.round(230 * alpha), Math.round(80 * alpha));
        drawTiltedHalo(glow, radial, pose, time, 0.48f, 2.18f,
                gold, orange, alpha, lx, ly, lz, ux, uy, uz);
        drawOrbitSparks(radial, star, pose, time, alpha, gold, white, 20,
                lx, ly, lz, ux, uy, uz);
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

    private static void updateTrails(double time, float intensity) {
        // Build the complete helixes on every frame. Their length is independent of frame rate
        // and they are visible immediately, with no slow history-buffer warm-up.
        lastTrailIntensity = intensity;
        for (int ribbon = 0; ribbon < RIBBON_COUNT; ribbon++) {
            float phase = ribbon * TAU / RIBBON_COUNT;
            for (int sample = 0; sample < TRAIL_SAMPLES; sample++) {
                float along = sample / (float) (TRAIL_SAMPLES - 1);
                float angle = (float) (time * 1.85 + phase - along * TAU * 1.42);
                float radius = 0.31f + 0.028f * (float) Math.sin(along * TAU * 2.0f + time * 1.35 + phase);
                // History traversal in drawRibbonTrail walks backward from head index 0.
                int slot = sample == 0 ? 0 : TRAIL_SAMPLES - sample;
                TRAILS[ribbon][slot][0] = (float) Math.cos(angle) * radius;
                TRAILS[ribbon][slot][1] = 2.08f - along * 1.94f;
                TRAILS[ribbon][slot][2] = (float) Math.sin(angle) * radius;
            }
            TRAIL_HEAD[ribbon] = 0;
            TRAIL_COUNT[ribbon] = TRAIL_SAMPLES;
        }
        trailsSeeded = true;
    }

    private static void drawRibbonTrail(VertexConsumer edge, VertexConsumer core, PoseStack.Pose pose,
                                        int ribbonIndex, float alpha, int gold, int orange, int white,
                                        float lx, float ly, float lz,
                                        float ux, float uy, float uz) {
        int count = TRAIL_COUNT[ribbonIndex];
        if (count < 2) return;
        int head = TRAIL_HEAD[ribbonIndex];
        boolean textured = ApexAuraPipelines.available();
        for (int step = 0; step < count - 1; step++) {
            int i0 = (head - step + TRAIL_SAMPLES) % TRAIL_SAMPLES;
            int i1 = (head - step - 1 + TRAIL_SAMPLES * 2) % TRAIL_SAMPLES;
            float x0 = TRAILS[ribbonIndex][i0][0], y0 = TRAILS[ribbonIndex][i0][1], z0 = TRAILS[ribbonIndex][i0][2];
            float x1 = TRAILS[ribbonIndex][i1][0], y1 = TRAILS[ribbonIndex][i1][1], z1 = TRAILS[ribbonIndex][i1][2];
            float tx = x0 - x1, ty = y0 - y1, tz = z0 - z1;
            float tLen = (float) Math.sqrt(tx * tx + ty * ty + tz * tz);
            if (tLen < 1.0e-4f) continue;
            tx /= tLen; ty /= tLen; tz /= tLen;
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
            if (sl < 1.0e-4f) { sx = 1.0f; sy = 0.0f; sz = 0.0f; sl = 1.0f; }
            sx /= sl; sy /= sl; sz /= sl;
            float tail = step / (float) (count - 1);
            float fade = (float) Math.pow(1.0f - tail, 1.18f);
            float nextTail = (step + 1.0f) / (count - 1.0f);
            float nextFade = (float) Math.pow(Math.max(0.0f, 1.0f - nextTail), 1.18f);
            float w0 = (0.012f + 0.060f * (1.0f - tail)) * fade;
            float w1 = (0.012f + 0.060f * (1.0f - nextTail)) * nextFade;
            int color = mix(white, orange, Math.min(1.0f, tail * 1.6f));
            int red = (color >>> 16) & 255, green = (color >>> 8) & 255, blue = color & 255;
            int a = clamp8(Math.round(alpha * (0.90f * fade + 0.025f)));
            if (textured) {
                ApexAuraPipelines.addTexturedQuad(edge, pose,
                        x0 - sx * w0, y0 - sy * w0, z0 - sz * w0, 0, tail,
                        x0 + sx * w0, y0 + sy * w0, z0 + sz * w0, 1, tail,
                        x1 + sx * w1, y1 + sy * w1, z1 + sz * w1, 1, tail + 1.0f / count,
                        x1 - sx * w1, y1 - sy * w1, z1 - sz * w1, 0, tail + 1.0f / count,
                        red, green, blue, a);
            } else {
                addColorQuad(edge, pose,
                        x0 - sx * w0, y0 - sy * w0, z0 - sz * w0,
                        x0 + sx * w0, y0 + sy * w0, z0 + sz * w0,
                        x1 + sx * w1, y1 + sy * w1, z1 + sz * w1,
                        x1 - sx * w1, y1 - sy * w1, z1 - sz * w1,
                        color, a);
            }
            float coreW0 = w0 * 0.18f, coreW1 = w1 * 0.18f;
            addColorQuad(core, pose,
                    x0 - sx * coreW0, y0 - sy * coreW0, z0 - sz * coreW0,
                    x0 + sx * coreW0, y0 + sy * coreW0, z0 + sz * coreW0,
                    x1 + sx * coreW1, y1 + sy * coreW1, z1 + sz * coreW1,
                    x1 - sx * coreW1, y1 - sy * coreW1, z1 - sz * coreW1,
                    white, clamp8(Math.round(alpha * fade)));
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
        if (!ApexAuraPipelines.available()) return;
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
        for (int i = 0; i < RIBBON_COUNT; i++) TRAIL_COUNT[i] = 0;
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
