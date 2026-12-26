package com.apex.client;

import net.fabricmc.loader.api.FabricLoader;

import java.awt.Desktop;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Optional reflection-only bridge to Flashback. Apex stays fully usable without the
 * separately licensed Flashback mod and never bundles or links against its JAR.
 */
public final class ApexFlashbackIntegration {
    private static final String MOD_ID = "flashback";
    private static final String FLASHBACK_CLASS = "com.moulberry.flashback.Flashback";
    private static final String PROJECT_URL = "https://modrinth.com/mod/flashback";
    private static volatile String lastError = "";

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

    public static String statusText() {
        return switch (state()) {
            case NOT_INSTALLED -> "OPTIONAL · INSTALL FLASHBACK FOR MC 1.21.11";
            case READY -> "READY · NO ACTIVE RECORDING";
            case RECORDING -> "RECORDING · GAMEPLAY IS BEING RECORDED";
            case PAUSED -> "PAUSED · RECORDING CAN BE RESUMED";
            case ERROR -> "FLASHBACK FOUND · API ERROR " + lastError;
        };
    }

    public static String recordButtonText() {
        State current = state();
        return current == State.RECORDING || current == State.PAUSED ? "FINISH" : "START";
    }

    public static String pauseButtonText() {
        return state() == State.PAUSED ? "RESUME" : "PAUSE";
    }

    public static String versionText() {
        return FabricLoader.getInstance().getModContainer(MOD_ID)
                .map(container -> container.getMetadata().getVersion().getFriendlyString())
                .orElse("not installed");
    }

    /**
     * Verify the exact public entry points Apex calls before declaring Flashback
     * compatible. Presence of the mod ID alone is not an integration.
     */
    public static boolean isCompatible() {
        if (!isInstalled()) return false;
        try {
            Class<?> type = flashbackClass();
            Field recorderField = type.getField("RECORDER");
            type.getMethod("startRecordingReplay");
            type.getMethod("finishRecordingReplay");
            type.getMethod("pauseRecordingReplay", boolean.class);
            type.getMethod("getReplayFolder");
            recorderField.getType().getMethod("isPaused");
            lastError = "";
            return true;
        } catch (ReflectiveOperationException | LinkageError error) {
            lastError = "incompatible public API (" + error.getClass().getSimpleName() + ")";
            return false;
        }
    }

    public static boolean isRecording() {
        State current = state();
        return current == State.RECORDING || current == State.PAUSED;
    }

    /** True when Flashback has a live recorder object, even if its API is incompatible. */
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
        if (!isInstalled() || !isCompatible()) return false;
        if (state() != State.READY) return false;
        try {
            flashbackClass().getMethod("startRecordingReplay").invoke(null);
            boolean started = isRecording();
            lastError = started ? "" : "Flashback declined to start recording";
            return started;
        } catch (ReflectiveOperationException | LinkageError error) {
            lastError = error.getClass().getSimpleName();
            return false;
        }
    }

    public static boolean finishRecording() {
        if (!isInstalled() || !isCompatible() || !isRecording()) return false;
        try {
            flashbackClass().getMethod("finishRecordingReplay").invoke(null);
            boolean finished = state() == State.READY;
            lastError = finished ? "" : "Flashback did not finish cleanly";
            return finished;
        } catch (ReflectiveOperationException | LinkageError error) {
            lastError = error.getClass().getSimpleName();
            return false;
        }
    }

    public static boolean setPaused(boolean pause) {
        if (!isInstalled() || !isCompatible() || !isRecording()) return false;
        try {
            Object activeRecorder = recorder();
            if (activeRecorder == null) return false;
            boolean currentlyPaused = Boolean.TRUE.equals(
                    activeRecorder.getClass().getMethod("isPaused").invoke(activeRecorder));
            if (currentlyPaused != pause) {
                flashbackClass().getMethod("pauseRecordingReplay", boolean.class)
                        .invoke(null, pause);
            }
            boolean changed = state() == (pause ? State.PAUSED : State.RECORDING);
            lastError = changed ? "" : "Flashback did not change pause state";
            return changed;
        } catch (ReflectiveOperationException | LinkageError error) {
            lastError = error.getClass().getSimpleName();
            return false;
        }
    }

    public static boolean toggleRecording() {
        return isRecording() ? finishRecording() : startRecording();
    }

    public static boolean togglePause() {
        State current = state();
        if (current != State.RECORDING && current != State.PAUSED) return false;
        return setPaused(current != State.PAUSED);
    }

    public static boolean openReplayFolder() {
        if (!isInstalled()) return false;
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
            // Use Flashback's standard default folder if its public helper changes.
        }
        return FabricLoader.getInstance().getGameDir().resolve("flashback").resolve("replays");
    }

    private static Class<?> flashbackClass() throws ClassNotFoundException {
        return Class.forName(FLASHBACK_CLASS);
    }

    private static Object recorder() throws ReflectiveOperationException {
        return recorder(flashbackClass());
    }

    private static Object recorder(Class<?> type) throws ReflectiveOperationException {
        Field field = type.getField("RECORDER");
        return field.get(null);
    }
}
