package com.apex.client;

/** Stable per-equipment identifiers used by the independent Armor HUD editor. */
public enum ArmorHudSlotId {
    HELMET("helmet"),
    CHESTPLATE("chestplate"),
    LEGGINGS("leggings"),
    BOOTS("boots"),
    MAIN_HAND("mainHand"),
    OFFHAND("offhand");

    private final String configKey;
    ArmorHudSlotId(String configKey) { this.configKey = configKey; }
    public String configKey() { return configKey; }
}
