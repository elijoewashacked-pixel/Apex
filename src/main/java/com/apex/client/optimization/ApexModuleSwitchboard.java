package com.apex.client.optimization;

import com.apex.client.VisualSettings;

import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Live controls for optional APEX-owned features.
 *
 * This deliberately does not unload arbitrary Fabric mods. Fabric mods may register
 * mixins, event listeners, render layers, resources, and callbacks that are not safe
 * to detach after startup. APEX can safely toggle its own render/update paths instead.
 */
public final class ApexModuleSwitchboard {
    public enum Module {
        HUD("APEX · HUD", () -> VisualSettings.hudEnabled,
                enabled -> VisualSettings.hudEnabled = enabled),
        CUSTOM_CROSSHAIR("APEX · CUSTOM CROSSHAIR", () -> VisualSettings.customCrosshairEnabled,
                enabled -> VisualSettings.customCrosshairEnabled = enabled),
        SELF_AURA("APEX · SELF AURA", () -> VisualSettings.selfAuraEnabled,
                enabled -> VisualSettings.selfAuraEnabled = enabled),
        FROSTED_BLUR("APEX · FROSTED / SCENE BLUR", () -> VisualSettings.glassBlur,
                enabled -> VisualSettings.glassBlur = enabled),
        LIQUID_GLASS("APEX · LIQUID GLASS SHADERS", () -> VisualSettings.liquidGlassEnabled,
                enabled -> VisualSettings.liquidGlassEnabled = enabled),
        UI_ANIMATIONS("APEX · UI ANIMATIONS", () -> VisualSettings.animationsEnabled,
                enabled -> VisualSettings.animationsEnabled = enabled);

        private final String label;
        private final Supplier<Boolean> getter;
        private final Consumer<Boolean> setter;

        Module(String label, Supplier<Boolean> getter, Consumer<Boolean> setter) {
            this.label = label;
            this.getter = getter;
            this.setter = setter;
        }

        public String label() {
            return label;
        }

        public boolean isEnabled() {
            return getter.get();
        }

        public void setEnabled(boolean enabled) {
            setter.accept(enabled);
        }
    }

    /** Enables or disables every optional APEX-owned visual module in one action. */
    public static void setAllEnabled(boolean enabled) {
        for (Module module : Module.values()) {
            module.setEnabled(enabled);
        }
    }

    private ApexModuleSwitchboard() {
        throw new UnsupportedOperationException("Utility class");
    }
}
