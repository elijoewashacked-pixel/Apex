package com.apex.client;

/** Independent layout and visual overrides for one Armor HUD equipment component. */
public final class ArmorHudSlotSettings {
    /** Coordinates are offsets from the selected screen anchors when configured. */
    public int x;
    public int y;
    public float scale;
    public boolean positionConfigured;
    public HudAnchorMode horizontalAnchor;
    public HudAnchorMode verticalAnchor;
    public HudAnchorMode resolvedHorizontalAnchor;
    public HudAnchorMode resolvedVerticalAnchor;
    /** False means inherit the parent Armor HUD option. */
    public boolean showDurabilityText;
    public boolean showDurabilityBar;
    public boolean showItemIcon;
    /** 0 inherits the global Armor HUD icon size. */
    public int iconSize;
    /** 0 means inherit the parent color. */
    public int textColor;
    public int barColor;
    /** 0 means inherit the parent width/thickness. */
    public int barWidth;
    public int barThickness;

    public ArmorHudSlotSettings() { reset(); }

    public void reset() {
        x = 0;
        y = 0;
        scale = 1.0f;
        positionConfigured = false;
        horizontalAnchor = HudAnchorMode.AUTO;
        verticalAnchor = HudAnchorMode.AUTO;
        resolvedHorizontalAnchor = HudAnchorMode.START;
        resolvedVerticalAnchor = HudAnchorMode.START;
        showDurabilityText = true;
        showDurabilityBar = true;
        showItemIcon = true;
        iconSize = 0;
        textColor = 0;
        barColor = 0;
        barWidth = 0;
        barThickness = 0;
    }

    public void sanitize() {
        x = Math.max(-10000, Math.min(10000, x));
        y = Math.max(-10000, Math.min(10000, y));
        scale = VisualSettings.clamp(scale, 0.5f, 2.0f);
        if (horizontalAnchor == null) horizontalAnchor = HudAnchorMode.AUTO;
        if (verticalAnchor == null) verticalAnchor = HudAnchorMode.AUTO;
        if (resolvedHorizontalAnchor == null || resolvedHorizontalAnchor == HudAnchorMode.AUTO)
            resolvedHorizontalAnchor = HudAnchorMode.START;
        if (resolvedVerticalAnchor == null || resolvedVerticalAnchor == HudAnchorMode.AUTO)
            resolvedVerticalAnchor = HudAnchorMode.START;
        if (textColor != 0) textColor |= 0xFF000000;
        if (barColor != 0) barColor |= 0xFF000000;
        barWidth = Math.max(0, Math.min(32, barWidth));
        barThickness = Math.max(0, Math.min(5, barThickness));
        iconSize = Math.max(0, Math.min(32, iconSize));
    }
}
