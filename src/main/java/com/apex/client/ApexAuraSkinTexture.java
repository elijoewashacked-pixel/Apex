package com.apex.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/**
 * Small animated UV-space material used by the player-model aura shell.
 *
 * The texture is generated in-place and uploaded at a capped cadence. It does not
 * allocate a new NativeImage every frame, and it is shared by the local player's
 * two possible skin-model variants.
 */
final class ApexAuraSkinTexture {
    private static final int SIZE = 64;
    private static final long UPDATE_INTERVAL_NANOS = 16_666_667L;
    private static final Identifier TEXTURE_ID =
            Identifier.fromNamespaceAndPath("apex", "textures/aura/player_shell");

    private static DynamicTexture texture;
    private static long lastUploadNanos;
    private static int lastStyle = -1;
    private static int lastAccent;
    private static int lastSecondary;

    private ApexAuraSkinTexture() {
        throw new UnsupportedOperationException("Utility class");
    }

    static Identifier update(ApexAuraStyle style, int accent, int secondary) {
        ensureTexture();

        long now = System.nanoTime();
        int styleIndex = style.ordinal();
        if (styleIndex == lastStyle && accent == lastAccent && secondary == lastSecondary
                && now - lastUploadNanos < UPDATE_INTERVAL_NANOS) {
            return TEXTURE_ID;
        }

        NativeImage pixels = texture.getPixels();
        double time = now * 1.0e-9;
        for (int y = 0; y < SIZE; y++) {
            float v = y / (float) (SIZE - 1);
            for (int x = 0; x < SIZE; x++) {
                float u = x / (float) (SIZE - 1);
                pixels.setPixelABGR(x, y, pixel(style, u, v, time, accent, secondary));
            }
        }

        texture.upload();
        lastStyle = styleIndex;
        lastAccent = accent;
        lastSecondary = secondary;
        lastUploadNanos = now;
        return TEXTURE_ID;
    }

    private static void ensureTexture() {
        if (texture != null) return;

        Minecraft client = Minecraft.getInstance();
        NativeImage pixels = new NativeImage(NativeImage.Format.RGBA, SIZE, SIZE, false);
        texture = new DynamicTexture(() -> "APEX animated player aura shell", pixels);
        client.getTextureManager().register(TEXTURE_ID, texture);
        texture.upload();
    }

    private static int pixel(ApexAuraStyle style, float u, float v, double time,
                             int accent, int secondary) {
        return switch (style) {
            case GOLD_REDEMPTION -> goldPixel(u, v, time);
            case DARK_CELESTIA -> darkPixel(u, v, time);
            case SOUNDPHILE_HEAVEN -> soundPixel(u, v, time);
            case RINGS -> ringPixel(u, v, time, accent, secondary);
            case GLASS_FORM -> glassPixel(u, v, time);
        };
    }

    /**
     * Flowing vertical curtains and narrow hot filaments, like aurora ribbons
     * moving over a golden translucent shell.
     */
    private static int goldPixel(float u, float v, double time) {
        float broadWave = (float) Math.sin(v * 13.5f
                + Math.sin(u * 9.0f + time * 0.78) * 1.75f + time * 1.05);
        float secondWave = (float) Math.sin(v * 24.0f
                - u * 7.5f + Math.sin(u * 13.0f + time * 0.52) * 1.1f - time * 1.42);
        float aurora = (float) Math.exp(-Math.abs(broadWave) * 2.8f);
        float filament = (float) Math.pow(Math.max(0.0f, 0.5f + 0.5f * secondWave), 8.0f);
        float shimmer = 0.5f + 0.5f * (float) Math.sin(u * 18.0f - v * 8.0f + time * 1.9);

        int amber = rgb(192, 82, 13);
        int gold = rgb(255, 157, 27);
        int paleGold = rgb(255, 207, 83);
        int ivory = rgb(255, 246, 194);
        int color = mix(amber, gold, clamp01(0.28f + aurora * 0.78f));
        color = mix(color, paleGold, clamp01(aurora * 0.48f + shimmer * 0.16f));
        color = mix(color, ivory, clamp01(filament * 0.82f));

        int alpha = clamp8(Math.round(62.0f + aurora * 92.0f + filament * 92.0f));
        return packAbgr(color, alpha);
    }

    /**
     * Nebula-like shadow coating with violet vapor and fine drifting star-veins.
     */
    private static int darkPixel(float u, float v, double time) {
        float cloudA = (float) Math.sin(u * 12.0f + Math.sin(v * 8.0f + time * 0.22) * 2.0f);
        float cloudB = (float) Math.cos(v * 15.0f - u * 7.0f + time * 0.31);
        float cloud = clamp01(0.5f + 0.25f * cloudA + 0.25f * cloudB);
        float veinWave = (float) Math.sin(u * 7.0f + Math.sin(v * 10.0f + time * 0.42) * 1.7f + v * 17.0f);
        float vein = (float) Math.exp(-Math.abs(veinWave) * 11.0f);
        float glow = clamp01(cloud * 0.56f + vein * 0.58f);

        int deep = rgb(8, 5, 17);
        int violet = rgb(44, 29, 73);
        int lavender = rgb(132, 105, 174);
        int color = mix(deep, violet, clamp01(0.36f + cloud * 0.72f));
        color = mix(color, lavender, clamp01(vein * 0.72f));

        int alpha = clamp8(Math.round(84.0f + glow * 104.0f));
        return packAbgr(color, alpha);
    }

    /**
     * Cyan/magenta spectral bands that travel across the model like an equalizer.
     */
    private static int soundPixel(float u, float v, double time) {
        float carrier = (float) Math.sin(v * 42.0f
                + Math.sin(u * 19.0f + time * 1.8) * 2.6f
                - time * 2.25);
        float band = (float) Math.exp(-Math.abs(carrier) * 5.8f);
        float secondary = (float) Math.pow(
                Math.max(0.0f, 0.5f + 0.5f * Math.sin(v * 25.0f - u * 11.0f + time * 1.35)),
                5.0f);
        float gradient = clamp01(0.5f + 0.5f * (float) Math.sin(u * 7.5f + v * 4.0f - time * 0.35));

        int cyan = rgb(22, 173, 213);
        int blue = rgb(51, 92, 214);
        int magenta = rgb(222, 65, 189);
        int white = rgb(220, 250, 255);
        int color = mix(cyan, magenta, gradient);
        color = mix(color, blue, clamp01(secondary * 0.48f));
        color = mix(color, white, clamp01(band * 0.7f));

        int alpha = clamp8(Math.round(66.0f + band * 110.0f + secondary * 50.0f));
        return packAbgr(color, alpha);
    }

    /**
     * Orbit-like contour bands across a clean accent-colored coating.
     */
    private static int ringPixel(float u, float v, double time, int accent, int secondary) {
        float contour = (float) Math.sin(v * 57.0f
                + Math.sin(u * 8.0f + time * 0.75) * 2.2f
                - time * 1.2);
        float line = (float) Math.pow(Math.max(0.0f, 0.5f + 0.5f * contour), 8.0f);
        float glow = 0.5f + 0.5f * (float) Math.sin(u * 10.0f - v * 6.0f + time * 0.65);

        int color = mix(accent, secondary, clamp01(0.22f + glow * 0.60f));
        color = mix(color, rgb(236, 249, 255), clamp01(line * 0.74f));
        int alpha = clamp8(Math.round(60.0f + glow * 39.0f + line * 145.0f));
        return packAbgr(color, alpha);
    }

    /**
     * Clear liquid-glass coating: a cool transparent body tint, broad curved reflections,
     * razor-thin specular streaks and faint prismatic refraction. No ring motifs are used.
     */
    private static int glassPixel(float u, float v, double time) {
        float flowA = (float) Math.sin(v * 8.5f + Math.sin(u * 7.0f + time * 0.34) * 1.25f);
        float flowB = (float) Math.sin(v * 13.0f - u * 5.5f - time * 0.48
                + Math.sin(u * 11.0f + time * 0.22) * 0.55f);
        float curveA = u - (0.26f + v * 0.25f + 0.075f * flowA);
        float curveB = u - (0.73f - v * 0.17f + 0.055f * flowB);
        float broadReflection = (float) Math.exp(-curveA * curveA * 210.0f);
        float sharpHighlight = (float) Math.exp(-curveA * curveA * 1500.0f);
        float secondaryHighlight = (float) Math.exp(-curveB * curveB * 620.0f);
        float caustic = (float) Math.pow(
                Math.max(0.0f, 0.5f + 0.5f * Math.sin(u * 21.0f + v * 15.0f - time * 1.15)),
                7.0f);
        float iridescence = 0.5f + 0.5f * (float) Math.sin(u * 10.0f - v * 12.0f + time * 0.42);

        int deepGlass = rgb(26, 63, 82);
        int blueGlass = rgb(83, 153, 177);
        int aquaGlass = rgb(145, 220, 232);
        int pearl = rgb(235, 252, 255);
        int color = mix(deepGlass, blueGlass, clamp01(0.30f + iridescence * 0.34f));
        color = mix(color, aquaGlass, clamp01(broadReflection * 0.58f + secondaryHighlight * 0.18f));
        color = mix(color, pearl, clamp01(sharpHighlight * 0.94f + caustic * 0.30f));

        int alpha = clamp8(Math.round(25.0f + broadReflection * 44.0f
                + secondaryHighlight * 29.0f + sharpHighlight * 116.0f + caustic * 24.0f));
        return packAbgr(color, alpha);
    }

    private static int rgb(int red, int green, int blue) {
        return (red << 16) | (green << 8) | blue;
    }

    private static int packAbgr(int rgb, int alpha) {
        return (clamp8(alpha) << 24)
                | ((rgb & 0xFF) << 16)
                | (rgb & 0xFF00)
                | ((rgb >>> 16) & 0xFF);
    }

    private static int mix(int from, int to, float amount) {
        float t = clamp01(amount);
        int r = Math.round(((from >>> 16) & 255) * (1.0f - t) + ((to >>> 16) & 255) * t);
        int g = Math.round(((from >>> 8) & 255) * (1.0f - t) + ((to >>> 8) & 255) * t);
        int b = Math.round((from & 255) * (1.0f - t) + (to & 255) * t);
        return rgb(r, g, b);
    }

    private static float clamp01(float value) {
        return Math.max(0.0f, Math.min(1.0f, value));
    }

    private static int clamp8(int value) {
        return Math.max(0, Math.min(255, value));
    }
}
