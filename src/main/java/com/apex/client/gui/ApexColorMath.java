package com.apex.client.gui;

import java.util.Locale;

/** Small allocation-free color conversion helpers for the live Apex style editor. */
public final class ApexColorMath {
    private ApexColorMath() {}

    public record Hsv(float hue, float saturation, float value) {}

    public static Hsv fromRgb(int argb) {
        float r = ((argb >>> 16) & 255) / 255.0f;
        float g = ((argb >>> 8) & 255) / 255.0f;
        float b = (argb & 255) / 255.0f;
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float delta = max - min;
        float hue;
        if (delta <= 0.000001f) {
            hue = 0.0f;
        } else if (max == r) {
            hue = 60.0f * (((g - b) / delta) % 6.0f);
        } else if (max == g) {
            hue = 60.0f * (((b - r) / delta) + 2.0f);
        } else {
            hue = 60.0f * (((r - g) / delta) + 4.0f);
        }
        if (hue < 0.0f) hue += 360.0f;
        float saturation = max <= 0.000001f ? 0.0f : delta / max;
        return new Hsv(hue, saturation, max);
    }

    public static int toRgb(float hue, float saturation, float value) {
        float h = ((hue % 360.0f) + 360.0f) % 360.0f;
        float s = clamp(saturation, 0.0f, 1.0f);
        float v = clamp(value, 0.0f, 1.0f);
        float chroma = v * s;
        float x = chroma * (1.0f - Math.abs((h / 60.0f) % 2.0f - 1.0f));
        float m = v - chroma;
        float r, g, b;
        if (h < 60.0f) { r = chroma; g = x; b = 0.0f; }
        else if (h < 120.0f) { r = x; g = chroma; b = 0.0f; }
        else if (h < 180.0f) { r = 0.0f; g = chroma; b = x; }
        else if (h < 240.0f) { r = 0.0f; g = x; b = chroma; }
        else if (h < 300.0f) { r = x; g = 0.0f; b = chroma; }
        else { r = chroma; g = 0.0f; b = x; }
        int red = Math.round((r + m) * 255.0f);
        int green = Math.round((g + m) * 255.0f);
        int blue = Math.round((b + m) * 255.0f);
        return 0xFF000000 | (red << 16) | (green << 8) | blue;
    }

    /** Accepts either RRGGBB or #RRGGBB. Returns -1 for invalid input. */
    public static int parseHex(String input) {
        if (input == null) return -1;
        String value = input.trim();
        if (value.startsWith("#")) value = value.substring(1);
        if (value.length() != 6) return -1;
        for (int i = 0; i < value.length(); i++) {
            char digit = value.charAt(i);
            boolean valid = (digit >= '0' && digit <= '9')
                    || (digit >= 'A' && digit <= 'F')
                    || (digit >= 'a' && digit <= 'f');
            if (!valid) return -1;
        }
        try {
            return 0xFF000000 | Integer.parseInt(value, 16);
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    public static String toHex(int argb) {
        return String.format(Locale.ROOT, "%06X", argb & 0x00FFFFFF);
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
