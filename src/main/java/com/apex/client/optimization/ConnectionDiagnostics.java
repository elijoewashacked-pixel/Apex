package com.apex.client.optimization;

import com.apex.client.VisualSettings;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Opt-in, read-only diagnostics for the Sodium/VulkanMod combination.
 *
 * This does not patch, replace, or connect either renderer. The renderer backends
 * are initialized by their owning mods, and APEX currently has no public backend
 * hand-off API to call. Keeping this class read-only avoids destabilizing startup.
 */
public final class ConnectionDiagnostics {
    private static Snapshot cachedDetection;

    private ConnectionDiagnostics() {
        throw new UnsupportedOperationException("Utility class");
    }

    public static Snapshot snapshot() {
        if (!VisualSettings.connectionEnabled) {
            return new Snapshot(false, "OFF", "—", "—",
                    "Off — APEX does not inspect the renderer combination.");
        }

        if (cachedDetection == null) {
            cachedDetection = detect();
        }
        return cachedDetection;
    }

    private static Snapshot detect() {
        FabricLoader loader = FabricLoader.getInstance();
        boolean sodium = loader.isModLoaded("sodium");
        boolean vulkan = loader.isModLoaded("vulkanmod");

        String sodiumVersion = version(loader, "sodium");
        String vulkanVersion = version(loader, "vulkanmod");

        String status;
        String note;
        if (sodium && vulkan) {
            status = "BOTH DETECTED · NOT BRIDGED";
            note = "Detection only — APEX does not hand off rendering yet.";
        } else if (sodium) {
            status = "SODIUM ONLY";
            note = "Sodium found; VulkanMod was not detected.";
        } else if (vulkan) {
            status = "VULKANMOD ONLY";
            note = "VulkanMod found; Sodium was not detected.";
        } else {
            status = "NEITHER FOUND";
            note = "Neither Sodium nor VulkanMod is loaded.";
        }

        return new Snapshot(true, status, sodiumVersion, vulkanVersion, note);
    }

    private static String version(FabricLoader loader, String modId) {
        return loader.getModContainer(modId)
                .map(container -> container.getMetadata().getVersion().getFriendlyString())
                .orElse("missing");
    }

    public record Snapshot(
            boolean enabled,
            String status,
            String sodiumVersion,
            String vulkanVersion,
            String note
    ) {}
}
