package com.apex.client.rehearse;

import com.apex.client.ApexFlashbackIntegration;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import java.nio.file.Path;

/**
 * Selects a verified replay backend and owns one active Rehearse session.
 * Flashback is preferred when its public API is compatible; otherwise Apex's
 * independent APXR recorder is used. ReplayMod is detected but not treated as
 * compatible until a real, versioned adapter is available.
 */
public final class ApexRehearse {
    private static final ApexNativeReplayRecorder NATIVE =
            ApexNativeReplayRecorder.getInstance();
    private static final ReplayBackend FLASHBACK = new FlashbackBackend();

    private static ReplayBackend activeBackend;
    private static String lastNotice = "";

    private ApexRehearse() {}

    public static synchronized boolean toggleRecording() {
        refreshActiveBackend();
        if (activeBackend != null) {
            if (activeBackend.isSaving()) return false;
            if (activeBackend.isRecording() || activeBackend.isPaused()) {
                boolean finished = activeBackend.finish();
                if (!finished) lastNotice = activeBackend.displayName() + " could not finish recording.";
                return finished;
            }
        }

        // Do not silently start a second capture alongside a Flashback session
        // that the user started through Flashback's own controls.
        if (activeBackend == null && ApexFlashbackIntegration.hasActiveRecorder()) {
            lastNotice = "Flashback is already recording outside Rehearse.";
            return false;
        }

        Minecraft client = Minecraft.getInstance();
        if (FLASHBACK.isAvailable() && FLASHBACK.isCompatible()) {
            if (FLASHBACK.start(client)) {
                activeBackend = FLASHBACK;
                lastNotice = "";
                return true;
            }
            lastNotice = "Flashback start was rejected; using Apex Native instead.";
        } else if (FLASHBACK.isAvailable()) {
            lastNotice = "Flashback API incompatible; using Apex Native.";
        }

        if (NATIVE.start(client)) {
            activeBackend = NATIVE;
            return true;
        }
        if (lastNotice.isBlank()) lastNotice = NATIVE.lastError();
        return false;
    }

    public static synchronized boolean togglePause() {
        refreshActiveBackend();
        if (activeBackend == null || activeBackend.isSaving()) return false;
        if (!activeBackend.isRecording() && !activeBackend.isPaused()) return false;
        boolean changed = activeBackend.setPaused(!activeBackend.isPaused());
        if (!changed) lastNotice = activeBackend.displayName() + " could not change pause state.";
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
        return activeBackend != null
                && (activeBackend.isRecording() || activeBackend.isPaused())
                && !activeBackend.isSaving();
    }

    public static synchronized String recordButtonText() {
        refreshActiveBackend();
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
        if (activeBackend != null) return activeBackend.statusText();
        if (ApexFlashbackIntegration.hasActiveRecorder()) {
            return "FLASHBACK SESSION ACTIVE · CONTROL IT FROM FLASHBACK";
        }
        boolean replayModLoaded = FabricLoader.getInstance().isModLoaded("replaymod");
        String replayModVersion = FabricLoader.getInstance().getModContainer("replaymod")
                .map(mod -> mod.getMetadata().getVersion().getFriendlyString())
                .orElse("unknown");
        if (FLASHBACK.isAvailable() && FLASHBACK.isCompatible()) {
            if (replayModLoaded) {
                return "AUTO · FLASHBACK " + FLASHBACK.versionText()
                        + " SELECTED · REPLAYMOD " + replayModVersion + " HAS NO VERIFIED ADAPTER";
            }
            return "AUTO · FLASHBACK " + FLASHBACK.versionText()
                    + " AVAILABLE · APEX NATIVE FALLBACK READY";
        }
        if (FLASHBACK.isAvailable() && replayModLoaded) {
            return "FLASHBACK " + FLASHBACK.versionText()
                    + " INCOMPATIBLE · REPLAYMOD " + replayModVersion
                    + " UNVERIFIED · APEX NATIVE SELECTED";
        }
        if (FLASHBACK.isAvailable()) {
            return "FLASHBACK " + FLASHBACK.versionText()
                    + " API INCOMPATIBLE · APEX NATIVE SELECTED";
        }
        if (replayModLoaded) {
            return "REPLAYMOD " + replayModVersion
                    + " DETECTED · NO VERIFIED ADAPTER · APEX NATIVE SELECTED";
        }
        return NATIVE.statusText();
    }

    public static synchronized String activeBackendName() {
        refreshActiveBackend();
        return activeBackend == null ? "AUTO" : activeBackend.displayName();
    }

    public static synchronized boolean openReplayFolder() {
        refreshActiveBackend();
        ReplayBackend target = activeBackend == null ? NATIVE : activeBackend;
        boolean opened = target.openReplayDirectory();
        if (!opened) lastNotice = "Could not open " + target.displayName() + " replay folder.";
        return opened;
    }

    public static synchronized Path replayDirectory() {
        refreshActiveBackend();
        return activeBackend == null ? NATIVE.replayDirectory() : activeBackend.replayDirectory();
    }

    public static void onClientTick(Minecraft client) {
        NATIVE.captureClientTick(client);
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
            return isCompatible() ? "Verified public start/finish/pause and replay-folder methods."
                    : "Flashback is missing one or more verified public adapter methods.";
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
