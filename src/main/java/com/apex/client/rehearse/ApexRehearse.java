package com.apex.client.rehearse;

import com.apex.client.ApexFlashbackIntegration;
import net.minecraft.client.Minecraft;

import java.nio.file.Path;

/** Apex-owned controls for the separately installed Flashback replay engine. */
public final class ApexRehearse {
    private static final ReplayBackend FLASHBACK = new FlashbackBackend();
    private static ReplayBackend activeBackend;
    private static String lastNotice = "";

    private ApexRehearse() {}

    public static synchronized boolean isFeatureAvailable() {
        return FLASHBACK.isAvailable() && FLASHBACK.isCompatible();
    }

    public static synchronized boolean toggleRecording() {
        refreshActiveBackend();
        if (!isFeatureAvailable()) {
            lastNotice = missingOrIncompatibleMessage();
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
        if (!isFeatureAvailable() || activeBackend == null || activeBackend.isSaving()) return false;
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
        if (!FLASHBACK.isCompatible()) return "Flashback is installed but incompatible\nRehearse feature off";
        return "";
    }

    public static synchronized boolean openReplay(Path replayFile) {
        if (!isFeatureAvailable()) {
            lastNotice = missingOrIncompatibleMessage();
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
        return ApexNativeReplayRecorder.getInstance().replayDirectory();
    }

    public static synchronized boolean openLegacyReplayFolder() {
        return ApexNativeReplayRecorder.getInstance().openReplayDirectory();
    }

    /** Flashback captures the live game through its own event pipeline. */
    public static void onClientTick(Minecraft client) {
        // Deliberately no APXR capture fallback.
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
