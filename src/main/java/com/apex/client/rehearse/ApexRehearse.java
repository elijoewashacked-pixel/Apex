package com.apex.client.rehearse;

import com.apex.client.ApexFlashbackIntegration;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.awt.Desktop;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Apex-owned controls for the separately installed Flashback replay engine. */
public final class ApexRehearse {
    private static final ReplayBackend FLASHBACK = new FlashbackBackend();
    private static ReplayBackend activeBackend;
    private static String lastNotice = "";
    private static volatile long availabilityToastStartedAt;
    private static final long AVAILABILITY_TOAST_NANOS = 3_000_000_000L;

    private ApexRehearse() {}

    public static synchronized boolean isFeatureAvailable() {
        return FLASHBACK.isAvailable() && FLASHBACK.isCompatible();
    }

    public static synchronized boolean toggleRecording() {
        refreshActiveBackend();
        if (!isFeatureAvailable()) {
            notifyUnavailable();
            return false;
        }
        if (activeBackend != null) {
            if (activeBackend.isSaving()) return false;
            if (activeBackend.isRecording() || activeBackend.isPaused()) {
                boolean finished = activeBackend.finish();
                lastNotice = finished ? "Recording finished. Flashback is saving the replay."
                        : "Flashback could not finish recording.";
                return finished;
            }
        }
        if (ApexFlashbackIntegration.hasActiveRecorder()) {
            lastNotice = "Flashback is already recording outside Apex.";
            return false;
        }
        Minecraft client = Minecraft.getInstance();
        if (FLASHBACK.start(client)) {
            activeBackend = FLASHBACK;
            lastNotice = "";
            return true;
        }
        lastNotice = ApexFlashbackIntegration.lastError().isBlank()
                ? "Flashback declined to start recording."
                : "Flashback could not start: " + ApexFlashbackIntegration.lastError();
        return false;
    }

    public static synchronized boolean togglePause() {
        refreshActiveBackend();
        if (!isFeatureAvailable()) { notifyUnavailable(); return false; }
        if (activeBackend == null || activeBackend.isSaving()) return false;
        if (!activeBackend.isRecording() && !activeBackend.isPaused()) return false;
        boolean changed = activeBackend.setPaused(!activeBackend.isPaused());
        if (!changed) lastNotice = "Flashback could not change the recording pause state.";
        return changed;
    }

    public static synchronized boolean isRecording() {
        refreshActiveBackend();
        return activeBackend != null && activeBackend.isRecording();
    }

    public static synchronized boolean isPaused() {
        refreshActiveBackend();
        return activeBackend != null && activeBackend.isPaused();
    }

    public static synchronized boolean isSaving() {
        refreshActiveBackend();
        return activeBackend != null && activeBackend.isSaving();
    }

    public static synchronized boolean canPause() {
        refreshActiveBackend();
        return isFeatureAvailable() && activeBackend != null
                && (activeBackend.isRecording() || activeBackend.isPaused())
                && !activeBackend.isSaving();
    }

    public static synchronized String recordButtonText() {
        refreshActiveBackend();
        if (!isFeatureAvailable()) return "DISABLED";
        if (activeBackend != null && activeBackend.isSaving()) return "SAVING";
        if (activeBackend != null
                && (activeBackend.isRecording() || activeBackend.isPaused())) return "FINISH";
        if (activeBackend == null && ApexFlashbackIntegration.hasActiveRecorder()) return "EXTERNAL";
        return "RECORD";
    }

    public static synchronized String pauseButtonText() {
        refreshActiveBackend();
        return activeBackend != null && activeBackend.isPaused() ? "RESUME" : "PAUSE";
    }

    public static synchronized String statusText() {
        refreshActiveBackend();
        if (!FLASHBACK.isAvailable()) return "FLASHBACK MOD MISSING · REHEARSE FEATURE OFF";
        if (!FLASHBACK.isCompatible()) return "FLASHBACK FOUND · INCOMPATIBLE API · REHEARSE FEATURE OFF";
        if (activeBackend != null) return activeBackend.statusText();
        if (ApexFlashbackIntegration.hasActiveRecorder()) {
            return "FLASHBACK SESSION ACTIVE · CONTROLLED OUTSIDE APEX";
        }
        return "FLASHBACK " + FLASHBACK.versionText() + " · READY";
    }

    public static synchronized String lastNotice() {
        return lastNotice;
    }

    public static synchronized String missingOrIncompatibleMessage() {
        if (!FLASHBACK.isAvailable()) return "Flashback mod missing\nRehearse feature off";
        if (!FLASHBACK.isCompatible()) return "Flashback incompatible\nRehearse feature off";
        return "";
    }

    public static synchronized void notifyUnavailable() {
        if (isFeatureAvailable()) return;
        long now = System.nanoTime();
        if (availabilityToastStartedAt != 0L
                && now - availabilityToastStartedAt < AVAILABILITY_TOAST_NANOS) return;
        lastNotice = missingOrIncompatibleMessage();
        availabilityToastStartedAt = now;
    }

    /** Draws one compact top-right notice for three seconds after an unavailable attempt. */
    public static void renderAvailabilityToast(GuiGraphics graphics) {
        long started = availabilityToastStartedAt;
        if (started == 0L) return;
        long elapsed = System.nanoTime() - started;
        if (elapsed < 0L || elapsed >= AVAILABILITY_TOAST_NANOS) return;

        boolean missing = !ApexFlashbackIntegration.isInstalled();
        String title = missing ? "Flashback mod missing" : "Flashback incompatible";
        String detail = "Rehearse feature off";
        Minecraft client = Minecraft.getInstance();
        int toastWidth = Math.max(190, Math.min(260,
                Math.max(client.font.width(title), client.font.width(detail)) + 52));
        int toastHeight = 46;
        float fadeIn = Math.min(1.0f, elapsed / 180_000_000.0f);
        float fadeOut = Math.min(1.0f,
                (AVAILABILITY_TOAST_NANOS - elapsed) / 280_000_000.0f);
        float opacity = Math.max(0.0f, Math.min(fadeIn, fadeOut));
        int slide = Math.round((1.0f - fadeIn) * 16.0f);
        int x = client.getWindow().getGuiScaledWidth() - toastWidth - 14 + slide;
        int y = 14;

        graphics.fill(x, y, x + toastWidth, y + toastHeight, withAlpha(0xF20D131D, opacity));
        graphics.fill(x, y, x + 3, y + toastHeight, withAlpha(0xFFE44250, opacity));
        graphics.fill(x + 13, y + 12, x + 18, y + 18, withAlpha(0xFFE44250, opacity));
        graphics.fill(x + 19, y + 8, x + 24, y + 14, withAlpha(0xFFE44250, opacity));
        graphics.fill(x + 25, y + 12, x + 30, y + 18, withAlpha(0xFFE44250, opacity));
        graphics.fill(x + 19, y + 18, x + 24, y + 24, withAlpha(0xFFE44250, opacity));
        graphics.fill(x + 20, y + 14, x + 23, y + 17, withAlpha(0xFFFFDCE0, opacity));
        graphics.drawString(client.font, title, x + 38, y + 10,
                withAlpha(0xFFF3F5F8, opacity), false);
        graphics.drawString(client.font, detail, x + 38, y + 25,
                withAlpha(0xFFB8C1CE, opacity), false);
    }

    private static int withAlpha(int color, float opacity) {
        int alpha = Math.max(0, Math.min(255,
                Math.round(((color >>> 24) & 0xFF) * opacity)));
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    public static synchronized boolean openReplay(Path replayFile) {
        if (!isFeatureAvailable()) {
            notifyUnavailable();
            return false;
        }
        boolean opened = ApexFlashbackIntegration.openReplay(replayFile);
        if (!opened) {
            lastNotice = ApexFlashbackIntegration.lastError().isBlank()
                    ? "Flashback could not open that replay." : ApexFlashbackIntegration.lastError();
        } else {
            lastNotice = "";
        }
        return opened;
    }

    public static synchronized boolean openReplayFolder() {
        boolean opened = ApexFlashbackIntegration.openReplayFolder();
        if (!opened) lastNotice = "Could not open the Flashback replay folder.";
        return opened;
    }

    public static synchronized Path replayDirectory() {
        if (FLASHBACK.isAvailable()) return ApexFlashbackIntegration.replayFolder();
        return legacyReplayDirectory();
    }

    /** Opens the preserved APXR archive location without starting a legacy recorder. */
    public static synchronized boolean openLegacyReplayFolder() {
        try {
            Path directory = legacyReplayDirectory();
            Files.createDirectories(directory);
            if (!Desktop.isDesktopSupported()) return false;
            Desktop.getDesktop().open(directory.toFile());
            return true;
        } catch (IOException | UnsupportedOperationException | SecurityException error) {
            lastNotice = "Could not open the legacy APXR replay folder.";
            return false;
        }
    }

    private static Path legacyReplayDirectory() {
        return FabricLoader.getInstance().getGameDir()
                .resolve("apex-rehearse").resolve("replays");
    }

    private static void refreshActiveBackend() {
        if (activeBackend != null && !activeBackend.isRecording()
                && !activeBackend.isPaused() && !activeBackend.isSaving()) {
            activeBackend = null;
        }
    }

    private static final class FlashbackBackend implements ReplayBackend {
        @Override public String id() { return "flashback"; }
        @Override public String displayName() { return "Flashback"; }
        @Override public String versionText() { return ApexFlashbackIntegration.versionText(); }
        @Override public boolean isAvailable() { return ApexFlashbackIntegration.isInstalled(); }
        @Override public boolean isCompatible() { return ApexFlashbackIntegration.isCompatible(); }
        @Override public String compatibilityReason() {
            return isCompatible() ? "Verified public recording and replay-opening API."
                    : ApexFlashbackIntegration.lastError();
        }
        @Override public boolean start(Minecraft client) {
            return client != null && client.player != null && client.level != null
                    && ApexFlashbackIntegration.startRecording();
        }
        @Override public boolean finish() { return ApexFlashbackIntegration.finishRecording(); }
        @Override public boolean setPaused(boolean paused) {
            return ApexFlashbackIntegration.setPaused(paused);
        }
        @Override public boolean isRecording() {
            return ApexFlashbackIntegration.state() == ApexFlashbackIntegration.State.RECORDING;
        }
        @Override public boolean isPaused() {
            return ApexFlashbackIntegration.state() == ApexFlashbackIntegration.State.PAUSED;
        }
        @Override public boolean isSaving() { return false; }
        @Override public Path replayDirectory() { return ApexFlashbackIntegration.replayFolder(); }
        @Override public boolean openReplayDirectory() { return ApexFlashbackIntegration.openReplayFolder(); }
        @Override public String statusText() {
            return "FLASHBACK " + versionText() + " · "
                    + (isPaused() ? "PAUSED" : isRecording() ? "RECORDING" : "READY");
        }
    }
}
