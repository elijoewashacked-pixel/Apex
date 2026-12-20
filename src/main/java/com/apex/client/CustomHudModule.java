package com.apex.client;

/** Persistent, user-created text widget. It only stores data; parsing is deliberately non-executable. */
public final class CustomHudModule {
    public final String id;
    public String name;
    public String template;
    public boolean enabled;
    public int x;
    public int y;
    public float scale;
    public float opacity;
    public int textColor;
    public boolean backgroundEnabled;
    public int backgroundColor;
    public float backgroundOpacity;

    public transient String cachedText = "";
    public transient long lastUpdateNanos;

    public CustomHudModule(String id, String name, String template) {
        this.id = id;
        this.name = name;
        this.template = template;
        this.enabled = true;
        this.x = 24;
        this.y = 120;
        this.scale = 1.0f;
        this.opacity = 1.0f;
        this.textColor = 0xFFFFFFFF;
        this.backgroundEnabled = false;
        this.backgroundColor = 0xB0101824;
        this.backgroundOpacity = 0.55f;
    }

    public void sanitize() {
        name = name == null || name.isBlank() ? "Custom HUD" : name.trim();
        if (name.length() > 32) name = name.substring(0, 32);
        template = template == null ? "" : template;
        if (template.length() > 512) template = template.substring(0, 512);
        x = Math.max(-10000, Math.min(10000, x));
        y = Math.max(-10000, Math.min(10000, y));
        scale = VisualSettings.clamp(scale, 0.5f, 2.5f);
        opacity = VisualSettings.clamp(opacity, 0.0f, 1.0f);
        textColor |= 0xFF000000;
        backgroundColor |= 0xFF000000;
        backgroundOpacity = VisualSettings.clamp(backgroundOpacity, 0.0f, 1.0f);
    }
}
