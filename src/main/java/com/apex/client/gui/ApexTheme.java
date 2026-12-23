package com.apex.client.gui;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Three color-and-decoration presets sharing the same Apex interface layout. */
public final class ApexTheme {
    public static final int KAWAII = 0;
    public static final int GOTHIC = 1;
    public static final int APEX_TRIUMPH = 2;

    public record Palette(int overlay, int panel, int header,
            int navIdle, int navHover, int navSelected,
            int cardIdle, int cardHover, int cardEnabled,
            int search, int searchFocus,
            int accent, int accentBright, int accentSoft, int border,
            int text, int secondary, int muted,
            int toggleOn, int toggleOff, int toggleKnob,
            int logoPlate, int shadow) {}

    private static final Palette[] PALETTES = {
            new Palette(0x667B4B66, 0xFFF9F0F5, 0xFFFFE5EF,
                    0xFFFFF6FA, 0xFFFFE9F2, 0xFFFFD8E9,
                    0xFFFFFFFF, 0xFFFFF0F6, 0xFFFFDFEC,
                    0xFFFFF5F9, 0xFFFFE8F1,
                    0xFFE45C9B, 0xFFFF91C2, 0xFFF8C6DC, 0xFFE8A8C5,
                    0xFF4D3442, 0xFF765B6A, 0xFF987D8D,
                    0xFFE45C9B, 0xFFD9C9D2, 0xFFFFFFFF,
                    0xFFFFFFFF, 0x42000000),
            new Palette(0xA6000000, 0xFF111116, 0xFF191820,
                    0xFF18181F, 0xFF25232D, 0xFF312B3A,
                    0xFF1A1921, 0xFF28242F, 0xFF332C3C,
                    0xFF17161D, 0xFF24212B,
                    0xFF9C82B7, 0xFFC5ACD9, 0xFF5D4B6E, 0xFF51445D,
                    0xFFF2EEF5, 0xFFC4BBCB, 0xFF8E8598,
                    0xFF9479AE, 0xFF45414C, 0xFFF1EDF5,
                    0xFFE4DEE8, 0x88000000),
            new Palette(0xAA090306, 0xFF131014, 0xFF1E1015,
                    0xFF191419, 0xFF2B171E, 0xFF461C25,
                    0xFF1A151A, 0xFF2B1A20, 0xFF3D1C24,
                    0xFF1A151A, 0xFF321920,
                    0xFFE33B49, 0xFFFF6872, 0xFF762632, 0xFF84313B,
                    0xFFF8F1F2, 0xFFC9B7BA, 0xFF927E84,
                    0xFFE33B49, 0xFF53444A, 0xFFFFFFFF,
                    0xFFF0E8E8, 0x88000000)
    };

    private static final Item[][] ORNAMENTS = {
            {Items.PINK_PETALS, Items.PINK_TULIP, Items.POPPY, Items.OXEYE_DAISY,
                    Items.CORNFLOWER, Items.SPORE_BLOSSOM},
            {Items.WITHER_SKELETON_SKULL, Items.WITHER_ROSE, Items.SOUL_LANTERN,
                    Items.OBSIDIAN, Items.COAL_BLOCK, Items.WITHER_ROSE},
            {Items.NETHER_STAR, Items.REDSTONE, Items.REDSTONE_BLOCK,
                    Items.CRIMSON_FUNGUS, Items.REDSTONE_TORCH, Items.NETHER_STAR}
    };

    private ApexTheme() {}

    public static Palette get(int index) { return PALETTES[clamp(index, 0, PALETTES.length - 1)]; }
    public static int count() { return PALETTES.length; }

    public static String name(int index) {
        return switch (clamp(index, 0, 2)) {
            case KAWAII -> "Kawaii";
            case GOTHIC -> "Gothic";
            default -> "Apex Triumph";
        };
    }

    public static String subtitle(int index) {
        return switch (clamp(index, 0, 2)) {
            case KAWAII -> "Pink • white • flowers";
            case GOTHIC -> "Black • ash • wither";
            default -> "Crimson • black • redstone";
        };
    }

    public static Item iconItem(int index) { return ornamentItem(index, 0); }

    public static Item ornamentItem(int theme, int index) {
        Item[] icons = ORNAMENTS[clamp(theme, 0, ORNAMENTS.length - 1)];
        return icons[Math.floorMod(index, icons.length)];
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
