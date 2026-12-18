package com.apex.client;

/** Stable identifiers shared by HUD rendering, editing, and persistent configuration. */
public enum HudElementId {
    FPS("fps", "FPS", 14, 14, true),
    COORDINATES("coordinates", "COORDINATES", 14, 34, true),
    PING("ping", "PING", 14, 54, true),
    WORLD_TIME("worldTime", "WORLD TIME", 14, 74, false),
    BIOME("biome", "BIOME", 14, 94, false);

    private final String configKey;
    private final String label;
    private final int defaultX;
    private final int defaultY;
    private final boolean enabledByDefault;

    HudElementId(String configKey, String label, int defaultX, int defaultY,
                 boolean enabledByDefault) {
        this.configKey = configKey;
        this.label = label;
        this.defaultX = defaultX;
        this.defaultY = defaultY;
        this.enabledByDefault = enabledByDefault;
    }

    public String configKey() { return configKey; }
    public String label() { return label; }
    public int defaultX() { return defaultX; }
    public int defaultY() { return defaultY; }
    public boolean enabledByDefault() { return enabledByDefault; }
}
