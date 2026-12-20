package com.apex.client;

public final class HudElementSettings {
    public boolean enabled;
    public int x, y;
    public float scale, opacity;
    public boolean backgroundEnabled;
    public float backgroundOpacity;
    public boolean useThemeColor, dynamicColor;
    public int textColor;
    public boolean fade;
    /** 0 = left anchor, 1 = center anchor, 2 = right anchor. */
    public int alignment;

    public HudElementSettings(HudElementId id) { reset(id); }

    public void reset(HudElementId id) {
        enabled = id.enabledByDefault();
        x = id.defaultX();
        y = id.defaultY();
        scale = 1.0f;
        opacity = 0.88f;
        backgroundEnabled = false;
        backgroundOpacity = 0.58f;
        useThemeColor = true;
        dynamicColor = false;
        textColor = 0xFFFFFFFF;
        fade = true;
        alignment = 0;
    }

    public void sanitize() { sanitize(null); }

    public void sanitize(HudElementId id) {
        int min = id == HudElementId.MOUSE_TRACKER ? -1 : 0;
        x = Math.max(min, Math.min(10000, x));
        y = Math.max(min, Math.min(10000, y));
        scale = VisualSettings.clamp(scale, 0.5f, 2.5f);
        opacity = VisualSettings.clamp(opacity, 0.0f, 1.0f);
        backgroundOpacity = VisualSettings.clamp(backgroundOpacity, 0.0f, 1.0f);
        textColor |= 0xFF000000;
        alignment = Math.max(0, Math.min(2, alignment));
    }
}
