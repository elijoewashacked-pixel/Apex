package com.apex.client;

/** Stable IDs shared by HUD rendering, editing, section filtering, and config persistence. */
public enum HudElementId {
    FPS("fps", "FPS", 14, 14, true, Section.QUALITY_OF_LIFE),
    COORDINATES("coordinates", "COORDINATES", 14, 34, true, Section.QUALITY_OF_LIFE),
    PING("ping", "PING", 14, 54, true, Section.QUALITY_OF_LIFE),
    WORLD_TIME("worldTime", "WORLD TIME", 14, 74, false, Section.QUALITY_OF_LIFE),
    BIOME("biome", "BIOME", 14, 94, false, Section.QUALITY_OF_LIFE),
    DIRECTION("direction", "DIRECTION", 14, 114, false, Section.QUALITY_OF_LIFE),
    ARMOR_STATUS("armorStatus", "ARMOR STATUS", 14, 138, false, Section.QUALITY_OF_LIFE),
    CPS("cps", "CPS", 178, 14, true, Section.PVP),
    KEYSTROKES("keystrokes", "KEYSTROKES", 178, 44, true, Section.PVP),
    ATTACK_COOLDOWN("attackCooldown", "ATTACK COOLDOWN", 178, 134, false, Section.PVP);

    public enum Section {
        PVP("PVP HUD"),
        QUALITY_OF_LIFE("QUALITY OF LIFE");

        private final String label;
        Section(String label) { this.label = label; }
        public String label() { return label; }
    }

    private final String configKey;
    private final String label;
    private final int defaultX;
    private final int defaultY;
    private final boolean enabledByDefault;
    private final Section section;

    HudElementId(String configKey, String label, int defaultX, int defaultY,
                 boolean enabledByDefault, Section section) {
        this.configKey = configKey;
        this.label = label;
        this.defaultX = defaultX;
        this.defaultY = defaultY;
        this.enabledByDefault = enabledByDefault;
        this.section = section;
    }

    public String configKey() { return configKey; }
    public String label() { return label; }
    public int defaultX() { return defaultX; }
    public int defaultY() { return defaultY; }
    public boolean enabledByDefault() { return enabledByDefault; }
    public Section section() { return section; }
}
