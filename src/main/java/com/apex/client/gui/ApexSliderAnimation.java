package com.apex.client.gui;

/** Deterministic time-based motion for the shared slider reflection. */
public final class ApexSliderAnimation {
    private static final double CYCLE_SECONDS = 2.8;

    private ApexSliderAnimation() {}

    /**
     * Samples a smooth left-to-right-to-left reflection.
     * One complete period is a back-and-forth trip, not a one-way sweep.
     */
    public static double position(double elapsedSeconds, double animationSpeed, boolean reducedMotion) {
        if (reducedMotion) return 0.5;
        double elapsed = Double.isFinite(elapsedSeconds) ? Math.max(0.0, elapsedSeconds) : 0.0;
        double speed = Double.isFinite(animationSpeed)
                ? Math.max(0.15, Math.min(2.5, animationSpeed)) : 1.0;
        double phase = elapsed * (Math.PI * 2.0 / CYCLE_SECONDS) * speed;
        return 0.5 - 0.5 * Math.cos(phase);
    }
}
