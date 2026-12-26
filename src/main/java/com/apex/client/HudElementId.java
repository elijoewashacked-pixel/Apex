package com.apex.client;

public enum HudElementId {
    FPS("fps", "FPS", 14, 14, true, Section.QUALITY_OF_LIFE),
    FRAME_TIME("frameTime", "FRAME TIME GRAPH", 14, 614, false, Section.QUALITY_OF_LIFE),
    COORDINATES("coordinates", "COORDINATES", 14, 34, true, Section.QUALITY_OF_LIFE),
    PING("ping", "PING", 14, 54, true, Section.QUALITY_OF_LIFE),
    WORLD_TIME("worldTime", "WORLD TIME", 14, 74, false, Section.QUALITY_OF_LIFE),
    BIOME("biome", "BIOME", 14, 94, false, Section.QUALITY_OF_LIFE),
    DIRECTION("direction", "DIRECTION", 14, 114, false, Section.QUALITY_OF_LIFE),
    ARMOR_STATUS("armorStatus", "ARMOR STATUS", 14, 138, false, Section.QUALITY_OF_LIFE),
    MOUSE_TRACKER("mouseTracker", "MOUSE TRACKER", -1, -1, true, Section.QUALITY_OF_LIFE),
    INPUT_HUD("inputHud", "INPUT HUD", 178, 44, true, Section.PVP),
    CPS("cps", "CPS", 178, 14, true, Section.PVP),
    KEYSTROKES("keystrokes", "KEYSTROKES", 178, 44, true, Section.PVP),
    LMB("lmb", "LMB INDICATOR", 178, 120, true, Section.PVP),
    RMB("rmb", "RMB INDICATOR", 220, 120, true, Section.PVP),
    ATTACK_COOLDOWN("attackCooldown", "ATTACK COOLDOWN", 178, 158, false, Section.PVP),
    HEALTH("health", "HEALTH", 14, 154, false, Section.QUALITY_OF_LIFE),
    HUNGER("hunger", "HUNGER", 14, 174, false, Section.QUALITY_OF_LIFE),
    MEMORY_USAGE("memoryUsage", "MEMORY USAGE", 14, 194, false, Section.QUALITY_OF_LIFE),
    DAY_COUNTER("dayCounter", "DAY COUNTER", 14, 214, false, Section.QUALITY_OF_LIFE),
    DIMENSION("dimension", "DIMENSION", 14, 234, false, Section.QUALITY_OF_LIFE),
    LIGHT_LEVEL("lightLevel", "LIGHT LEVEL", 14, 254, false, Section.QUALITY_OF_LIFE),
    WEATHER("weather", "WEATHER", 14, 274, false, Section.QUALITY_OF_LIFE),
    SPEED("speed", "SPEED", 14, 294, false, Section.QUALITY_OF_LIFE),
    PITCH("pitch", "PITCH", 14, 314, false, Section.QUALITY_OF_LIFE),
    NETHER_COORDINATES("netherCoordinates", "NETHER COORDINATES", 14, 334, false, Section.QUALITY_OF_LIFE),
    REAL_CLOCK("realClock", "REAL-WORLD CLOCK", 14, 354, false, Section.QUALITY_OF_LIFE),
    PLAYTIME("playtime", "PLAYTIME", 14, 374, false, Section.QUALITY_OF_LIFE),
    SERVER_ADDRESS("serverAddress", "SERVER ADDRESS", 14, 394, false, Section.QUALITY_OF_LIFE),
    POTION_EFFECTS("potionEffects", "POTION EFFECTS", 14, 158, false, Section.QUALITY_OF_LIFE),
    INVENTORY_STATUS("inventoryStatus", "INVENTORY STATUS", 14, 434, false, Section.QUALITY_OF_LIFE),
    SPRINT_STATUS("sprintStatus", "SPRINT STATUS", 14, 454, false, Section.QUALITY_OF_LIFE),
    SNEAK_STATUS("sneakStatus", "SNEAK STATUS", 14, 474, false, Section.QUALITY_OF_LIFE),
    COMPASS("compass", "COMPASS", 14, 494, false, Section.QUALITY_OF_LIFE),
    INVENTORY_DISPLAY("inventoryDisplay", "INVENTORY DISPLAY", 14, 514, false, Section.QUALITY_OF_LIFE),
    TOTEM_COUNTER("totemCounter", "TOTEM COUNTER", 14, 534, false, Section.QUALITY_OF_LIFE),
    ITEM_COUNTER("itemCounter", "HELD ITEM COUNTER", 14, 554, false, Section.QUALITY_OF_LIFE),
    SATURATION("saturation", "SATURATION", 14, 574, false, Section.QUALITY_OF_LIFE),
    BLOCK_INFO("blockInfo", "BLOCK INFO", 14, 594, false, Section.QUALITY_OF_LIFE);

    public enum Section {
        PVP("PVP HUD"), QUALITY_OF_LIFE("QUALITY OF LIFE");
        private final String label;
        Section(String label) { this.label = label; }
        public String label() { return label; }
    }

    private final String configKey, label;
    private final int defaultX, defaultY;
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
