package com.apex.client.gui;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * Apex appearance presets. Each preset owns a full palette and a surface
 * treatment so selecting a theme changes more than just the accent color.
 */
public final class ApexClassicTheme {
    public static final int KAWAII = 0;
    public static final int GOTHIC = 1;
    public static final int APEX_TRIUMPH = 2;
    public static final int LIQUID_GLASS = 3;
    public static final int GLASSMORPHISM = 4;
    public static final int NEUMORPHIC = 5;
    public static final int SKEUOMORPHIC = 6;
    public static final int FLAT = 7;
    public static final int MATERIAL = 8;
    public static final int CLAYMORPHIC = 9;
    public static final int AURORA = 10;
    public static final int HOLOGRAPHIC = 11;
    public static final int FROSTED = 12;

    public record Palette(int overlay, int panel, int header,
            int navIdle, int navHover, int navSelected,
            int cardIdle, int cardHover, int cardEnabled,
            int search, int searchFocus,
            int accent, int accentBright, int accentSoft, int border,
            int text, int secondary, int muted,
            int toggleOn, int toggleOff, int toggleKnob,
            int logoPlate, int shadow) {}

    private static final Palette[] PALETTES = {
            // Kawaii
            new Palette(0x667B4B66, 0xFFFFF7FA, 0xFFFFE5EE,
                    0xFFF7EDF3, 0xFFFFEAF2, 0xFFFFEFF6,
                    0xFFFFFFFF, 0xFFFFF4F8, 0xFFFFEFF6,
                    0xFFFFF6FA, 0xFFFFEAF3,
                    0xFFE45C9B, 0xFFFF91C2, 0xFFF8C6DC, 0xFFE8A8C5,
                    0xFF4D3442, 0xFF765B6A, 0xFF987D8D,
                    0xFFE45C9B, 0xFFD9C9D2, 0xFFFFFFFF,
                    0xFFFFFFFF, 0x42000000),
            // Gothic
            new Palette(0xA6000000, 0xFF1A1820, 0xFF1A1820,
                    0xFF14131A, 0xFF201D27, 0xFF25212E,
                    0xFF17161D, 0xFF201D28, 0xFF25212E,
                    0xFF17161D, 0xFF24202D,
                    0xFF9C82B7, 0xFFC5ACD9, 0xFF5D4B6E, 0xFF51445D,
                    0xFFF2EEF5, 0xFFC4BBCB, 0xFF8E8598,
                    0xFF9479AE, 0xFF45414C, 0xFFF1EDF5,
                    0xFFE4DEE8, 0x88000000),
            // Apex Triumph
            new Palette(0xAA090306, 0xFF191418, 0xFF201116,
                    0xFF1D1017, 0xFF28161E, 0xFF251D23,
                    0xFF1A151A, 0xFF281A20, 0xFF251D23,
                    0xFF1A151A, 0xFF321920,
                    0xFFE33B49, 0xFFFF6872, 0xFF762632, 0xFF84313B,
                    0xFFF8F1F2, 0xFFC9B7BA, 0xFF927E84,
                    0xFFE33B49, 0xFF53444A, 0xFFFFFFFF,
                    0xFFF0E8E8, 0x88000000),
            // Liquid Glass — lighter, more transparent teal glass with a sea-glass rim.
            new Palette(0x76031923, 0xA2103B47, 0xB91C5964,
                    0x89183F4B, 0xA52A6470, 0xBD347E87,
                    0x8C194650, 0xA92B6972, 0xBA347B82,
                    0x87122F3A, 0xA62A5963,
                    0xFF48DCD1, 0xFFB5FFF2, 0x805CE6D9, 0xB887DAD5,
                    0xFFF2FFFF, 0xFFC5E8E7, 0xFF8EBDBD,
                    0xFF39CFC5, 0xFF36545B, 0xFFF4FFFF,
                    0xA9255962, 0x55000000),
            // Glassmorphism
            new Palette(0x990B1525, 0xD91B2B43, 0xE52A3D59,
                    0xB522354D, 0xD2354E6D, 0xE64A6686,
                    0xB6243850, 0xD23C5874, 0xE3486788,
                    0xB51A2A40, 0xD32C435F,
                    0xFF78A9FF, 0xFFB7D3FF, 0x806F9FE8, 0xA4A7C9E8,
                    0xFFF4F7FF, 0xFFC0CDE0, 0xFF8D9DB8,
                    0xFF78A9FF, 0xFF3B4A62, 0xFFFFFFFF,
                    0xB63F5A7C, 0x66000000),
            // Neumorphic
            new Palette(0xFFB8C3D2, 0xFFD4DCE8, 0xFFDCE4EF,
                    0xFFD1DAE6, 0xFFE1E8F1, 0xFFBECBDD,
                    0xFFD6DEEA, 0xFFE1E8F2, 0xFFC2D0E2,
                    0xFFCAD5E3, 0xFFBAC8DA,
                    0xFF657FBA, 0xFF8BA5DB, 0xFFB1C2E2, 0xFF9DADC5,
                    0xFF28364D, 0xFF53647D, 0xFF77879C,
                    0xFF718BC5, 0xFFAAB7C8, 0xFFF6F8FC,
                    0xFFE5EBF3, 0x44667891),
            // Skeuomorphic / Brass & Leather — muted antique brass with champagne highlights.
            new Palette(0xB30E0C08, 0xFF26231F, 0xFF322D25,
                    0xFF2C2923, 0xFF3C352A, 0xFF493B2B,
                    0xFF302B24, 0xFF40372A, 0xFF493C2D,
                    0xFF211F1A, 0xFF3B3328,
                    0xFFB58F59, 0xFFD9C397, 0xFF8A7552, 0xFF887653,
                    0xFFF2EBDD, 0xFFD2C7B3, 0xFFA99D89,
                    0xFFB28B56, 0xFF4A4134, 0xFFF5EEE0,
                    0xFF51422D, 0x99000000),
            // Flat / Solid
            new Palette(0xA20A0F18, 0xFF171D28, 0xFF202A38,
                    0xFF1B2431, 0xFF29384B, 0xFF324A63,
                    0xFF1C2633, 0xFF2B3B4F, 0xFF314D67,
                    0xFF131B25, 0xFF29394B,
                    0xFF38A6E8, 0xFF79CEFF, 0xFF245A84, 0xFF41647E,
                    0xFFF4F8FC, 0xFFBECBD8, 0xFF8495A6,
                    0xFF2599E0, 0xFF394653, 0xFFFFFFFF,
                    0xFF283B50, 0x88000000),
            // Material
            new Palette(0xA10A1020, 0xFF151B2D, 0xFF202B45,
                    0xFF1A243B, 0xFF2B3A5E, 0xFF364D7C,
                    0xFF1B2741, 0xFF2C3E65, 0xFF344E80,
                    0xFF121B30, 0xFF243653,
                    0xFF8C9EFF, 0xFFB7C3FF, 0xFF455AA5, 0xFF596B9D,
                    0xFFF4F5FF, 0xFFC4CBE5, 0xFF919AB8,
                    0xFF8196F8, 0xFF3C465D, 0xFFFFFFFF,
                    0xFF293858, 0x88000000),
            // Claymorphic
            new Palette(0xAA1B1525, 0xFF292338, 0xFF382D4A,
                    0xFF312841, 0xFF453657, 0xFF51406A,
                    0xFF352C49, 0xFF4B3C62, 0xFF594875,
                    0xFF211B31, 0xFF403354,
                    0xFFFF8FA3, 0xFFFFB7C2, 0xFF9B536E, 0xFFB76D83,
                    0xFFFFF4F6, 0xFFE1C5D0, 0xFFB69AAA,
                    0xFFF18BA0, 0xFF5B4A62, 0xFFFFFFFF,
                    0xFF473650, 0x99000000),
            // Aurora
            new Palette(0xBB06131D, 0xFF0D202B, 0xFF13343A,
                    0xFF102932, 0xFF17434A, 0xFF1B5555,
                    0xFF102A34, 0xFF1B414A, 0xFF20534F,
                    0xFF0A1A25, 0xFF17404A,
                    0xFF6CE6B5, 0xFFB4F6D6, 0xFF426EAC, 0xFF4C9B90,
                    0xFFEFFFF8, 0xFFB5DAD0, 0xFF82AAA1,
                    0xFF58D9A8, 0xFF34535A, 0xFFFFFFFF,
                    0xFF16434A, 0x99000000),
            // Holographic
            new Palette(0xA90D1425, 0xFF1B2234, 0xFF28334A,
                    0xFF222C42, 0xFF34425F, 0xFF425778,
                    0xFF242E45, 0xFF3A4968, 0xFF435B7F,
                    0xFF161F31, 0xFF2C3A55,
                    0xFF77E5F2, 0xFFFFA9E7, 0xFF9F9DF5, 0xFF8CBED5,
                    0xFFF7FBFF, 0xFFD0D8EC, 0xFF9AA8C3,
                    0xFF76DCEB, 0xFF47546C, 0xFFFFFFFF,
                    0xFF384664, 0x88000000),
            // Frosted Glass
            new Palette(0xAA142333, 0xE5DCE7EF, 0xF0ECF2F7,
                    0xDDE6EDF4, 0xF1F7FAFD, 0xFFE8F1F8,
                    0xDDEAF0F6, 0xF3F8FCFF, 0xFFE0EDF6,
                    0xD5D1DDE7, 0xEAE7EFF5,
                    0xFF4F8CAC, 0xFF79B9D9, 0xFFB8D3E2, 0xFFA5BDCC,
                    0xFF233849, 0xFF526B7C, 0xFF8095A4,
                    0xFF4F91B3, 0xFFB9C8D4, 0xFFFFFFFF,
                    0xFFEAF1F6, 0x55758B9E)
    };

    private static final Item[][] ORNAMENTS = {
            {Items.PINK_PETALS, Items.PINK_TULIP, Items.POPPY, Items.OXEYE_DAISY, Items.CORNFLOWER, Items.SPORE_BLOSSOM},
            {Items.WITHER_SKELETON_SKULL, Items.WITHER_ROSE, Items.SOUL_LANTERN, Items.OBSIDIAN, Items.COAL_BLOCK, Items.WITHER_ROSE},
            {Items.NETHER_STAR, Items.REDSTONE, Items.REDSTONE_BLOCK, Items.CRIMSON_FUNGUS, Items.REDSTONE_TORCH, Items.NETHER_STAR},
            {Items.PRISMARINE_CRYSTALS, Items.HEART_OF_THE_SEA, Items.PRISMARINE_SHARD, Items.CONDUIT, Items.SEA_LANTERN, Items.PRISMARINE_CRYSTALS},
            {Items.AMETHYST_SHARD, Items.PACKED_ICE, Items.LIGHT_BLUE_STAINED_GLASS, Items.QUARTZ, Items.SPYGLASS, Items.AMETHYST_SHARD},
            {Items.QUARTZ, Items.CALCITE, Items.SMOOTH_QUARTZ, Items.WHITE_CONCRETE, Items.AMETHYST_SHARD, Items.QUARTZ},
            {Items.COPPER_INGOT, Items.BRICK, Items.LEVER, Items.IRON_INGOT, Items.IRON_BARS, Items.COPPER_INGOT},
            {Items.IRON_BLOCK, Items.LIGHTNING_ROD, Items.BLUE_DYE, Items.IRON_INGOT, Items.CYAN_DYE, Items.IRON_BLOCK},
            {Items.LAPIS_LAZULI, Items.AMETHYST_SHARD, Items.BLUE_DYE, Items.CYAN_DYE, Items.LIGHT_BLUE_DYE, Items.LAPIS_LAZULI},
            {Items.PINK_CONCRETE, Items.PINK_GLAZED_TERRACOTTA, Items.PEONY, Items.PURPLE_DYE, Items.PINK_DYE, Items.PINK_CONCRETE},
            {Items.END_CRYSTAL, Items.GLOW_BERRIES, Items.SCULK_CATALYST, Items.ECHO_SHARD, Items.GLOW_INK_SAC, Items.END_CRYSTAL},
            {Items.PRISMARINE_CRYSTALS, Items.AMETHYST_CLUSTER, Items.DIAMOND, Items.PINK_DYE, Items.CYAN_DYE, Items.PRISMARINE_CRYSTALS},
            {Items.BLUE_ICE, Items.GLASS, Items.LIGHT_BLUE_STAINED_GLASS, Items.SNOW_BLOCK, Items.HEART_OF_THE_SEA, Items.BLUE_ICE}
    };

    private ApexClassicTheme() {}

    public static Palette get(int index) { return PALETTES[clamp(index, 0, PALETTES.length - 1)]; }
    // Keep legacy palette slots stable for saved configs; retired presets stay out of the library.
    private static final int[] SELECTABLE = {
            KAWAII, GOTHIC, APEX_TRIUMPH, LIQUID_GLASS, GLASSMORPHISM,
            NEUMORPHIC, FLAT, MATERIAL, AURORA, FROSTED
    };

    public static int count() { return PALETTES.length; }
    public static int selectableCount() { return SELECTABLE.length; }
    public static int selectableAt(int visibleIndex) {
        return SELECTABLE[clamp(visibleIndex, 0, SELECTABLE.length - 1)];
    }
    public static int normalizeSelectableIndex(int index) {
        return index == SKEUOMORPHIC || index == HOLOGRAPHIC || index == CLAYMORPHIC
                ? FLAT : clamp(index, 0, PALETTES.length - 1);
    }

    public static Palette withCustomColors(Palette base, int primary, int secondary) {
        int soft = blend(primary, secondary, 0.38f);
        return new Palette(base.overlay(), base.panel(), base.header(),
                base.navIdle(), base.navHover(), base.navSelected(),
                base.cardIdle(), base.cardHover(), base.cardEnabled(),
                base.search(), base.searchFocus(),
                primary | 0xFF000000, secondary | 0xFF000000, soft | 0xFF000000,
                secondary | 0xFF000000,
                base.text(), base.secondary(), base.muted(),
                primary | 0xFF000000, base.toggleOff(), base.toggleKnob(),
                base.logoPlate(), base.shadow());
    }

    private static int blend(int first, int second, float amount) {
        int r = Math.round(((first >>> 16) & 255) * (1.0f - amount) + ((second >>> 16) & 255) * amount);
        int g = Math.round(((first >>> 8) & 255) * (1.0f - amount) + ((second >>> 8) & 255) * amount);
        int b = Math.round((first & 255) * (1.0f - amount) + (second & 255) * amount);
        return (r << 16) | (g << 8) | b;
    }

    public static String name(int index) {
        return switch (clamp(index, 0, PALETTES.length - 1)) {
            case KAWAII -> "Petal";
            case GOTHIC -> "Midnight";
            case APEX_TRIUMPH -> "Crimson Edge";
            case LIQUID_GLASS -> "Teal Glass";
            case GLASSMORPHISM -> "Blue Glass";
            case NEUMORPHIC -> "Porcelain";
            case SKEUOMORPHIC -> "Brass & Leather";
            case FLAT -> "Slate";
            case MATERIAL -> "Elevation";
            case CLAYMORPHIC -> "Soft Clay";
            case AURORA -> "Northern Glow";
            case HOLOGRAPHIC -> "Prism";
            default -> "Frosted Mist";
        };
    }

    public static String subtitle(int index) {
        return switch (clamp(index, 0, PALETTES.length - 1)) {
            case KAWAII -> "Soft pink";
            case GOTHIC -> "Dark violet";
            case APEX_TRIUMPH -> "Crimson tech";
            case LIQUID_GLASS -> "Teal translucent";
            case GLASSMORPHISM -> "Layered blue glass";
            case NEUMORPHIC -> "Soft raised surfaces";
            case SKEUOMORPHIC -> "Warm tactile finish";
            case FLAT -> "Clean solid panels";
            case MATERIAL -> "Structured depth";
            case CLAYMORPHIC -> "Soft sculpted forms";
            case AURORA -> "Northern glow";
            case HOLOGRAPHIC -> "Prismatic accents";
            default -> "Cool frosted surfaces";
        };
    }

    /** Surface corner radius for this Apex preset. Preset labels describe the rendered look, not a claim of exact adherence to another design system. */
    public static int surfaceRadius(int index) {
        return switch (clamp(index, 0, PALETTES.length - 1)) {
            case FLAT -> 5;
            case SKEUOMORPHIC, MATERIAL -> 8;
            case GLASSMORPHISM, AURORA -> 11;
            case LIQUID_GLASS, NEUMORPHIC, CLAYMORPHIC, HOLOGRAPHIC, FROSTED -> 15;
            default -> 12;
        };
    }

    /** 0=soft outline, 1=animated glow, 2=high-contrast border, 3=minimal border. */
    public static int borderStyle(int index) {
        return switch (clamp(index, 0, PALETTES.length - 1)) {
            case APEX_TRIUMPH, LIQUID_GLASS, AURORA, HOLOGRAPHIC -> 1;
            case SKEUOMORPHIC, MATERIAL -> 2;
            case FLAT, NEUMORPHIC -> 3;
            default -> 0;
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
