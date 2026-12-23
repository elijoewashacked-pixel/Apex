package com.apex.client.module;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class ModuleRegistry {
    private static final List<Module> MODULES = new ArrayList<>();

    public static int blockEspColor = 0xFF38D9FF;
    public static int entityEspColor = 0xFFFF4D9D;
    public static int containerEspColor = 0xFFFFC857;
    public static float outlineWidth = 2.0f;
    /** Block ESP has its own range; this is separate from entity ESP render distance. */
    public static int blockEspRange = 128;
    public static int renderDistance = 48;
    /** Draw block-target tracers using the same color as the corresponding outline. */
    public static boolean blockEspTracers = true;

    /** Named Block ESP colors. The final entry is animated Rainbow. */
    public static final String[] BLOCK_ESP_COLOR_NAMES = {
            "Cyan", "Red", "Green", "Yellow", "Purple", "Orange", "White", "Rainbow"
    };
    public static final int[] BLOCK_ESP_COLORS = {
            0xFF38D9FF, 0xFFFF5555, 0xFF55DD77, 0xFFFFD34E,
            0xFFB58CFF, 0xFFFF9B45, 0xFFFFFFFF
    };
    public static int blockEspColorMode = 0;

    public static float speedMultiplier = 1.35f;
    public static double highJumpVelocity = 0.72;
    public static float flySpeed = 0.08f;
    public static float freecamSpeed = 0.65f;
    public static float noSlowMultiplier = 1.0f;
    public static float velocityMultiplier = 0.0f;

    public static double reachDistance = 6.0;
    public static double auraRange = 4.2;
    public static int auraDelayTicks = 2;
    public static int autoClickerDelayTicks = 2;
    public static float attackCooldownThreshold = 0.92f;
    public static float aimAssistStrength = 0.075f;
    public static float aimAssistFov = 28.0f;
    public static double aimAssistRange = 6.0;

    // HUD customization (ARGB accent, 0=Sleek, 1=Minimal, 2=Neon, 3=Compact).
    public static int hudAccentColor = 0xFF55DDF5;
    public static int hudStyle = 0;
    /** 0=Kawaii, 1=Gothic, 2=Apex Triumph. */
    public static int uiTheme = 2;
    public static int uiPrimaryColor = 0xFFE33B49;
    public static int uiSecondaryColor = 0xFFFF6872;
    public static boolean hudAnimations = true;
    public static boolean hudVisible = true;
    /** Controls the active-module stack independently from the main Apex HUD header. */
    public static boolean hudModuleListVisible = true;
    public static int hudX = 12;
    public static int hudY = 12;
    public static float hudScale = 1.0f;
    public static int blockScanSectionsPerTick = 12;
    public static int blockTargetCap = 256;
    public static int blockTracerCap = 96;
    public static double fullbrightGamma = 15.0;

    public static int triggerDelayMin = 1;
    public static int triggerDelayMax = 3;

    public static final Set<String> selectedBlocks = new LinkedHashSet<>(List.of(
            "minecraft:chest", "minecraft:trapped_chest", "minecraft:ender_chest",
            "minecraft:barrel", "minecraft:shulker_box", "minecraft:hopper",
            "minecraft:spawner", "minecraft:ancient_debris", "minecraft:diamond_ore",
            "minecraft:emerald_ore", "minecraft:gold_ore", "minecraft:iron_ore",
            "minecraft:deepslate_diamond_ore", "minecraft:deepslate_emerald_ore",
            "minecraft:deepslate_gold_ore", "minecraft:deepslate_iron_ore",
            "minecraft:nether_gold_ore", "minecraft:nether_quartz_ore"
    ));

    static {
        // Only cosmetic display settings and local performance controls are registered.
        // Gameplay automation, movement exploits, and information-revealing overlays
        // are intentionally not part of the visual-only client.
        add("Fullbright", "Adjust local display brightness", ModuleCategory.VISUALS);
        add("Adaptive Workload", "Adjust Apex overlay work using measured frame time", ModuleCategory.PERFORMANCE, true);
        add("Low-Impact Rendering", "Apply conservative rendering limits to prioritize frame consistency", ModuleCategory.PERFORMANCE);
        add("HUD Animation Throttling", "Update Apex HUD transitions at a capped cadence", ModuleCategory.PERFORMANCE, true);
        add("Performance Monitor", "Show live FPS, frame time and memory use in the HUD", ModuleCategory.PERFORMANCE);
    }

    private static void add(String name, String description, ModuleCategory category) {
        MODULES.add(new Module(name, description, category));
    }

    private static void add(String name, String description, ModuleCategory category, boolean enabled) {
        Module module = new Module(name, description, category);
        module.setEnabled(enabled);
        MODULES.add(module);
    }

    public static String blockEspColorName() {
        int mode = Math.max(0, Math.min(BLOCK_ESP_COLOR_NAMES.length - 1, blockEspColorMode));
        return BLOCK_ESP_COLOR_NAMES[mode];
    }

    public static int currentBlockEspColor() {
        if (blockEspColorMode >= BLOCK_ESP_COLORS.length) {
            return rainbowColor(System.nanoTime() / 8_000_000_000.0);
        }
        int mode = Math.max(0, Math.min(BLOCK_ESP_COLORS.length - 1, blockEspColorMode));
        return BLOCK_ESP_COLORS[mode];
    }

    private static int rainbowColor(double phase) {
        double hue = phase - Math.floor(phase);
        double scaled = hue * 6.0;
        int sector = (int) scaled;
        double fraction = scaled - sector;
        int rising = (int) Math.round(fraction * 255.0);
        int falling = 255 - rising;
        int red, green, blue;
        switch (sector) {
            case 0 -> { red = 255; green = rising; blue = 0; }
            case 1 -> { red = falling; green = 255; blue = 0; }
            case 2 -> { red = 0; green = 255; blue = rising; }
            case 3 -> { red = 0; green = falling; blue = 255; }
            case 4 -> { red = rising; green = 0; blue = 255; }
            default -> { red = 255; green = 0; blue = falling; }
        }
        return 0xFF000000 | (red << 16) | (green << 8) | blue;
    }

    public static List<Module> all() { return List.copyOf(MODULES); }
    public static List<Module> in(ModuleCategory category) {
        return MODULES.stream().filter(module -> module.category() == category).toList();
    }
    public static Module get(String name) {
        return MODULES.stream().filter(module -> module.name().equals(name)).findFirst().orElse(null);
    }
}
