package com.apex.client;

/** Visual-only aura styles. The ordinal is persisted in apex-visuals.json. */
public enum ApexAuraStyle {
    RINGS("Rings"),
    GOLD_REDEMPTION("Gold Redemption"),
    DARK_CELESTIA("Dark Celestia"),
    SOUNDPHILE_HEAVEN("SoundPhile Heaven"),
    GLASS_FORM("Glass Form"),
    PRISM_SERAPH("Prism Seraph"),
    SOLAR_BLOOM("Solar Bloom"),
    NEBULA_DRIFT("Nebula Drift");

    private final String displayName;

    ApexAuraStyle(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }

    public int index() {
        return ordinal();
    }

    public static ApexAuraStyle fromIndex(int index) {
        ApexAuraStyle[] values = values();
        return values[Math.floorMod(index, values.length)];
    }

    public static int count() {
        return values().length;
    }

    public ApexAuraStyle next() {
        return fromIndex(ordinal() + 1);
    }
}
