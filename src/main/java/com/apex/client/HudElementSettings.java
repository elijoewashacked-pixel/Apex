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
    /** Legacy horizontal alignment retained for existing configurations. */
    public int alignment;
    public HudAnchorMode horizontalAnchor = HudAnchorMode.AUTO;
    public HudAnchorMode verticalAnchor = HudAnchorMode.AUTO;
    public HudAnchorMode resolvedHorizontalAnchor = HudAnchorMode.START;
    public HudAnchorMode resolvedVerticalAnchor = HudAnchorMode.START;
    /** False until the user changes anchors; keeps pre-anchor coordinates pixel-identical. */
    public boolean anchorSettingsConfigured;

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
        horizontalAnchor = HudAnchorMode.AUTO;
        verticalAnchor = HudAnchorMode.AUTO;
        resolvedHorizontalAnchor = HudAnchorMode.START;
        resolvedVerticalAnchor = HudAnchorMode.START;
        anchorSettingsConfigured = false;
    }

    public void sanitize() { sanitize(null); }

    public void sanitize(HudElementId id) {
        int min = anchorSettingsConfigured ? -10000 : id == HudElementId.MOUSE_TRACKER ? -1 : 0;
        x = Math.max(min, Math.min(10000, x));
        y = Math.max(min, Math.min(10000, y));
        scale = VisualSettings.clamp(scale, 0.5f, 2.5f);
        opacity = VisualSettings.clamp(opacity, 0.0f, 1.0f);
        backgroundOpacity = VisualSettings.clamp(backgroundOpacity, 0.0f, 1.0f);
        textColor |= 0xFF000000;
        alignment = Math.max(0, Math.min(2, alignment));
        if (horizontalAnchor == null) horizontalAnchor = HudAnchorMode.AUTO;
        if (verticalAnchor == null) verticalAnchor = HudAnchorMode.AUTO;
        if (resolvedHorizontalAnchor == null || resolvedHorizontalAnchor == HudAnchorMode.AUTO)
            resolvedHorizontalAnchor = HudAnchorMode.START;
        if (resolvedVerticalAnchor == null || resolvedVerticalAnchor == HudAnchorMode.AUTO)
            resolvedVerticalAnchor = HudAnchorMode.START;
    }
}
