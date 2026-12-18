package com.apex.client;

/** Independent layout and appearance configuration for one telemetry HUD element. */
public final class HudElementSettings {
    public boolean enabled;
    public int x;
    public int y;
    /** Text scale also determines this content's rendered width and height. */
    public float scale;
    public float opacity;
    public boolean backgroundEnabled;
    public float backgroundOpacity;
    public boolean useThemeColor;
    public boolean dynamicColor;
    public int textColor;
    public boolean fade;
    /** 0 = left anchor, 1 = center anchor, 2 = right anchor. */
    public int alignment;

    public HudElementSettings(HudElementId id) {
        reset(id);
    }

    public void reset(HudElementId id) {
        enabled = id.enabledByDefault();
        x = id.defaultX();
        y = id.defaultY();
        scale = 1.0f;
        opacity = 0.72f;
        backgroundEnabled = false;
        backgroundOpacity = 0.72f;
        useThemeColor = true;
        dynamicColor = true;
        textColor = 0xFF8BE9FF;
        fade = true;
        alignment = 0;
    }

    public void sanitize() {
        x = Math.max(0, Math.min(10000, x));
        y = Math.max(0, Math.min(10000, y));
        scale = VisualSettings.clamp(scale, 0.5f, 2.5f);
        opacity = VisualSettings.clamp(opacity, 0.0f, 1.0f);
        backgroundOpacity = VisualSettings.clamp(backgroundOpacity, 0.0f, 1.0f);
        textColor |= 0xFF000000;
        alignment = Math.max(0, Math.min(2, alignment));
    }
}
