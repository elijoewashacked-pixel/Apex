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
            case NOT_INSTALLED -> "OPTIONAL · INSTALL FLASHBACK 0.39.1 FOR 1.21.11";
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

    public static boolean toggleRecording() {
        if (!isInstalled()) {
            lastError = "Flashback is not installed";
            return false;
        }
        try {
            Class<?> type = flashbackClass();
            Object activeRecorder = recorder(type);
            String methodName = activeRecorder == null
                    ? "startRecordingReplay" : "finishRecordingReplay";
            type.getMethod(methodName).invoke(null);
            lastError = "";
            return true;
        } catch (ReflectiveOperationException | LinkageError error) {
            lastError = error.getClass().getSimpleName();
            return false;
        }
    }

    public static boolean togglePause() {
        if (!isInstalled()) return false;
        try {
            Object activeRecorder = recorder();
            if (activeRecorder == null) return false;
            boolean paused = Boolean.TRUE.equals(
                    activeRecorder.getClass().getMethod("isPaused").invoke(activeRecorder));
            flashbackClass().getMethod("pauseRecordingReplay", boolean.class)
                    .invoke(null, !paused);
            lastError = "";
            return true;
        } catch (ReflectiveOperationException | LinkageError error) {
            lastError = error.getClass().getSimpleName();
            return false;
        }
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
