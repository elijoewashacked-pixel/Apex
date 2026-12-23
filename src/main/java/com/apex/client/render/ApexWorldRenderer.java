package com.apex.client.render;

/**
 * World-information overlays are intentionally disabled in the visual-only
 * client. Kept as a no-op registration class for source compatibility.
 */
public final class ApexWorldRenderer {
    private ApexWorldRenderer() {}

    public static void register() {
        // No ESP, tracers, block highlighting, container highlighting, or X-ray.
    }
}
