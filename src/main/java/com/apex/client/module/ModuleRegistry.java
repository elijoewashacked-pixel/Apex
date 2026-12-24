package com.apex.client.module;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Small immutable module catalog with precomputed read-only views.
 * No gameplay automation or information-revealing overlays are registered.
 */
public final class ModuleRegistry {
    private static final List<Module> MODULES = new ArrayList<>();
    private static final List<Module> MODULES_VIEW = Collections.unmodifiableList(MODULES);
    private static final EnumMap<ModuleCategory, List<Module>> MODULES_BY_CATEGORY =
            new EnumMap<>(ModuleCategory.class);
    private static List<Module> ALPHABETICAL_VIEW = List.of();

    // HUD appearance and positioning.
    public static int hudAccentColor = 0xFFE33B49;
    public static int hudStyle = 0; // 0=Sleek, 1=Minimal, 2=Neon, 3=Compact.
    public static int uiTheme = 2;
    public static int uiPrimaryColor = 0xFFE33B49;
    public static int uiSecondaryColor = 0xFFFF6872;
    public static boolean hudAnimations = true;
    public static boolean hudVisible = false;
    public static boolean hudModuleListVisible = false;
    public static boolean hudModuleSortAlphabetically = true;
    public static boolean hudModuleBackground = true;
    public static boolean hudModuleCompact = false;
    public static boolean hudModuleTextShadow = true;
    public static int hudModuleMaxEntries = 5;
    public static int hudX = 12;
    public static int hudY = 12;
    public static float hudScale = 1.0f;

    // Local display preference; restored when Apex is inactive or the player leaves.
    public static double fullbrightGamma = 15.0;

    static {
        add("Fullbright", "Adjust local display brightness", ModuleCategory.VISUALS);
        add("FPS Display", "Show the current Minecraft frame rate", ModuleCategory.HUD);
        add("Coordinates", "Show your current block coordinates", ModuleCategory.HUD);
        add("Direction", "Show the direction your player is facing", ModuleCategory.HUD);
        add("Ping Display", "Show your connection latency to the current server", ModuleCategory.HUD);
        add("Keystrokes", "Show your own movement and jump key states", ModuleCategory.HUD);
        add("Adaptive Workload", "Adapt Apex HUD update cadence to measured frame pacing", ModuleCategory.PERFORMANCE, true);
        add("Low-Impact Rendering", "Reduce Apex-owned overlay animation work", ModuleCategory.PERFORMANCE);
        add("HUD Animation Throttling", "Cap Apex HUD transitions to reduce overlay overhead", ModuleCategory.PERFORMANCE, true);
        add("Performance Monitor", "Show FPS, frame time, heap use and stutter telemetry", ModuleCategory.PERFORMANCE);

        for (ModuleCategory category : ModuleCategory.values()) {
            List<Module> categoryModules = new ArrayList<>();
            for (Module module : MODULES) {
                if (module.category() == category) categoryModules.add(module);
            }
            MODULES_BY_CATEGORY.put(category, List.copyOf(categoryModules));
        }

        List<Module> alphabetical = new ArrayList<>(MODULES);
        alphabetical.sort(Comparator.comparing(Module::name, String.CASE_INSENSITIVE_ORDER));
        ALPHABETICAL_VIEW = List.copyOf(alphabetical);
    }

    private ModuleRegistry() {}

    private static void add(String name, String description, ModuleCategory category) {
        MODULES.add(new Module(name, description, category));
    }

    private static void add(String name, String description, ModuleCategory category, boolean enabled) {
        Module module = new Module(name, description, category);
        module.setEnabled(enabled);
        MODULES.add(module);
    }

    /** Stable, read-only live view; this method performs no per-call allocation. */
    public static List<Module> all() { return MODULES_VIEW; }

    /** Stable, precomputed alphabetical view for active-module HUD rendering. */
    public static List<Module> alphabetical() { return ALPHABETICAL_VIEW; }

    /** Precomputed category view; no stream or list allocation during UI rendering. */
    public static List<Module> in(ModuleCategory category) {
        return MODULES_BY_CATEGORY.getOrDefault(category, List.of());
    }

    /** Direct lookup avoids creating a stream for hot-path module checks. */
    public static Module get(String name) {
        for (Module module : MODULES) {
            if (module.name().equals(name)) return module;
        }
        return null;
    }
}
