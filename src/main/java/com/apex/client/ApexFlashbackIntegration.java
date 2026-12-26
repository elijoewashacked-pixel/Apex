package com.apex.client;

import net.fabricmc.loader.api.FabricLoader;

import java.awt.Desktop;
import java.io.IOException;
import java.lang.reflect.Field;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/** Optional reflection-only bridge to a separately installed Flashback mod. */
public final class ApexFlashbackIntegration {
    private static final String MOD_ID = "flashback";
    private static final String FLASHBACK_CLASS = "com.moulberry.flashback.Flashback";
    private static final String PROJECT_URL = "https://modrinth.com/mod/flashback";
    private static volatile String lastError = "";
    private static volatile int compatibilityCache;

    public enum State { NOT_INSTALLED, READY, RECORDING, PAUSED, ERROR }

    private ApexFlashbackIntegration() {}

    public static boolean isInstalled() {
        return FabricLoader.getInstance().isModLoaded(MOD_ID);
    }

    public static State state() {
        if (!isInstalled()) return State.NOT_INSTALLED;
        try {
            Object recorder = recorder();
            if (recorder == null) return State.READY;
            boolean paused = Boolean.TRUE.equals(
                    recorder.getClass().getMethod("isPaused").invoke(recorder));
            return paused ? State.PAUSED : State.RECORDING;
        } catch (ReflectiveOperationException | LinkageError error) {
            lastError = error.getClass().getSimpleName();
            return State.ERROR;
        }
    }

    public static String versionText() {
        return FabricLoader.getInstance().getModContainer(MOD_ID)
                .map(container -> container.getMetadata().getVersion().getFriendlyString())
                .orElse("not installed");
    }

    /** Verify every public method Apex relies on before enabling Rehearse. */
    public static boolean isCompatible() {
        if (!isInstalled()) return false;
        int cached = compatibilityCache;
        if (cached != 0) return cached > 0;
        synchronized (ApexFlashbackIntegration.class) {
            cached = compatibilityCache;
            if (cached != 0) return cached > 0;
            try {
                Class<?> type = flashbackClass();
                Field recorderField = type.getField("RECORDER");
                type.getMethod("startRecordingReplay");
                type.getMethod("finishRecordingReplay");
                type.getMethod("pauseRecordingReplay", boolean.class);
                type.getMethod("getReplayFolder");
                type.getMethod("openReplayWorld", Path.class);
                recorderField.getType().getMethod("isPaused");
                lastError = "";
                compatibilityCache = 1;
                return true;
            } catch (ReflectiveOperationException | LinkageError error) {
                lastError = "incompatible public API (" + error.getClass().getSimpleName() + ")";
                compatibilityCache = -1;
                return false;
            }
        }
    }

    public static boolean hasActiveRecorder() {
        if (!isInstalled()) return false;
        try {
            return recorder() != null;
        } catch (ReflectiveOperationException | LinkageError error) {
            lastError = error.getClass().getSimpleName();
            return false;
        }
    }

    public static boolean startRecording() {
        if (!isInstalled() || !isCompatible() || state() != State.READY) return false;
        try {
            flashbackClass().getMethod("startRecordingReplay").invoke(null);
            boolean started = state() == State.RECORDING;
            lastError = started ? "" : "Flashback declined to start recording";
            return started;
        } catch (ReflectiveOperationException | LinkageError error) {
            lastError = error.getClass().getSimpleName();
            return false;
        }
    }

    public static boolean finishRecording() {
        if (!isInstalled() || !isCompatible()) return false;
        State current = state();
        if (current != State.RECORDING && current != State.PAUSED) return false;
        try {
            flashbackClass().getMethod("finishRecordingReplay").invoke(null);
            // Flashback may continue exporting or show its own save screen after handoff.
            boolean finished = state() == State.READY;
            lastError = finished ? "" : "Flashback did not finish cleanly";
            return finished;
        } catch (ReflectiveOperationException | LinkageError error) {
            lastError = error.getClass().getSimpleName();
            return false;
        }
    }

    public static boolean setPaused(boolean pause) {
        if (!isInstalled() || !isCompatible()) return false;
        State current = state();
        if (current != State.RECORDING && current != State.PAUSED) return false;
        if ((current == State.PAUSED) == pause) return true;
        try {
            flashbackClass().getMethod("pauseRecordingReplay", boolean.class).invoke(null, pause);
            boolean changed = state() == (pause ? State.PAUSED : State.RECORDING);
            lastError = changed ? "" : "Flashback did not change pause state";
            return changed;
        } catch (ReflectiveOperationException | LinkageError error) {
            lastError = error.getClass().getSimpleName();
            return false;
        }
    }

    /** Open an existing Flashback .zip through Flashback's replay-world loader. */
    public static boolean openReplay(Path replayFile) {
        if (!isInstalled() || !isCompatible() || replayFile == null) return false;
        Path normalized = replayFile.toAbsolutePath().normalize();
        if (!Files.isRegularFile(normalized)
                || !normalized.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".zip")) {
            lastError = "Select an existing Flashback .zip replay.";
            return false;
        }
        try {
            flashbackClass().getMethod("openReplayWorld", Path.class).invoke(null, normalized);
            lastError = "";
            return true;
        } catch (ReflectiveOperationException | LinkageError error) {
            lastError = error.getClass().getSimpleName();
            return false;
        }
    }

    public static boolean openReplayFolder() {
        try {
            Path folder = replayFolder();
            Files.createDirectories(folder);
            if (!Desktop.isDesktopSupported()) return false;
            Desktop.getDesktop().open(folder.toFile());
            return true;
        } catch (IOException | UnsupportedOperationException | SecurityException error) {
            lastError = error.getClass().getSimpleName();
            return false;
        }
    }

    public static boolean openProjectPage() {
        try {
            if (!Desktop.isDesktopSupported()) return false;
            Desktop.getDesktop().browse(URI.create(PROJECT_URL));
            return true;
        } catch (IOException | UnsupportedOperationException | SecurityException error) {
            lastError = error.getClass().getSimpleName();
            return false;
        }
    }

    public static Path replayFolder() {
        try {
            Object result = flashbackClass().getMethod("getReplayFolder").invoke(null);
            if (result instanceof Path path) return path;
        } catch (ReflectiveOperationException | LinkageError ignored) {
            // Retain the conventional location for indexing already-saved archives.
        }
        return FabricLoader.getInstance().getGameDir().resolve("flashback").resolve("replays");
    }

    public static String lastError() {
        return lastError;
    }

    private static Class<?> flashbackClass() throws ClassNotFoundException {
        return Class.forName(FLASHBACK_CLASS);
    }

    private static Object recorder() throws ReflectiveOperationException {
        Field field = flashbackClass().getField("RECORDER");
        return field.get(null);
    }
}
