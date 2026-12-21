package com.apex.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Client-only cinematic camera path recorder.
 *
 * It stores camera yaw/pitch samples only. It never changes player position,
 * velocity, input, or packets, so playback is a visual camera operation.
 */
public final class ApexCinematicCamera {
    private static final long SAMPLE_INTERVAL_NANOS = 50_000_000L;
    private static final int MAX_FRAMES = 6000; // five minutes at 20 samples per second
    private static final List<Keyframe> KEYFRAMES = new ArrayList<>();

    private static boolean recording;
    private static boolean playing;
    private static long recordingStartNanos;
    private static long playbackStartNanos;
    private static long lastSampleNanos;
    private static float playbackYaw;
    private static float playbackPitch;
    private static float smoothYaw;
    private static float smoothPitch;
    private static boolean smoothingInitialized;
    private static int originalFov = -1;
    private static float smoothedFov;
    private static long lastFovTickNanos;

    private record Keyframe(long timeMs, float yaw, float pitch) {}

    private ApexCinematicCamera() {}

    public static void tick(Minecraft client) {
        if (client == null || client.player == null || client.level == null) {
            stopPlayback();
            recording = false;
            smoothingInitialized = false;
            restoreFov(client);
            return;
        }

        long now = System.nanoTime();
        float targetYaw = ApexFreeLook.isActive() ? ApexFreeLook.cameraYaw() : client.player.getYRot();
        float targetPitch = ApexFreeLook.isActive() ? ApexFreeLook.cameraPitch() : client.player.getXRot();

        if (!smoothingInitialized) {
            smoothYaw = targetYaw;
            smoothPitch = targetPitch;
            smoothingInitialized = true;
        } else if (VisualSettings.cinematicSmoothingEnabled && !playing) {
            float amount = VisualSettings.cinematicSmoothing;
            smoothYaw = approachAngle(smoothYaw, targetYaw, amount);
            smoothPitch += (targetPitch - smoothPitch) * amount;
        } else {
            smoothYaw = targetYaw;
            smoothPitch = targetPitch;
        }

        if (recording && now - lastSampleNanos >= SAMPLE_INTERVAL_NANOS) {
            if (KEYFRAMES.size() >= MAX_FRAMES) {
                recording = false;
            } else {
                long elapsed = Math.max(0L, (now - recordingStartNanos) / 1_000_000L);
                KEYFRAMES.add(new Keyframe(elapsed, targetYaw, targetPitch));
                lastSampleNanos = now;
            }
        }

        if (playing) {
            updatePlayback(now);
        }

        updateFov(client, now);
    }

    public static boolean startRecording() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null) return false;
        stopPlayback();
        KEYFRAMES.clear();
        recordingStartNanos = System.nanoTime();
        lastSampleNanos = recordingStartNanos;
        recording = true;
        float yaw = ApexFreeLook.isActive() ? ApexFreeLook.cameraYaw() : client.player.getYRot();
        float pitch = ApexFreeLook.isActive() ? ApexFreeLook.cameraPitch() : client.player.getXRot();
        KEYFRAMES.add(new Keyframe(0L, yaw, pitch));
        return true;
    }

    public static void stopRecording() {
        recording = false;
    }

    public static boolean toggleRecording() {
        if (recording) {
            stopRecording();
            return true;
        }
        return startRecording();
    }

    public static boolean startPlayback() {
        if (recording) stopRecording();
        if (KEYFRAMES.size() < 2) return false;
        KEYFRAMES.sort(Comparator.comparingLong(Keyframe::timeMs));
        playbackStartNanos = System.nanoTime();
        playing = true;
        ApexFreeLook.stop();
        updatePlayback(playbackStartNanos);
        return true;
    }

    public static void stopPlayback() {
        playing = false;
        restoreFov(Minecraft.getInstance());
    }

    public static void togglePlayback() {
        if (playing) stopPlayback();
        else startPlayback();
    }

    public static void clearPath() {
        recording = false;
        stopPlayback();
        KEYFRAMES.clear();
    }

    private static void updatePlayback(long now) {
        if (KEYFRAMES.isEmpty()) {
            playing = false;
            return;
        }
        long elapsedMs = Math.max(0L, (now - playbackStartNanos) / 1_000_000L);
        Keyframe first = KEYFRAMES.get(0);
        Keyframe last = KEYFRAMES.get(KEYFRAMES.size() - 1);
        if (elapsedMs >= last.timeMs()) {
            playbackYaw = last.yaw();
            playbackPitch = last.pitch();
            playing = false;
            return;
        }

        int upper = 1;
        while (upper < KEYFRAMES.size() && KEYFRAMES.get(upper).timeMs() < elapsedMs) upper++;
        Keyframe a = KEYFRAMES.get(Math.max(0, upper - 1));
        Keyframe b = KEYFRAMES.get(Math.min(KEYFRAMES.size() - 1, upper));
        long span = Math.max(1L, b.timeMs() - a.timeMs());
        float t = Math.max(0.0f, Math.min(1.0f, (elapsedMs - a.timeMs()) / (float) span));
        if (VisualSettings.cinematicSmoothingEnabled) {
            // Smoothstep eases transitions without overshooting recorded camera points.
            t = t * t * (3.0f - 2.0f * t);
        }
        playbackYaw = interpolateAngle(a.yaw(), b.yaw(), t);
        playbackPitch = a.pitch() + (b.pitch() - a.pitch()) * t;
    }

    public static float cameraYaw(Entity entity, float partialTick, float fallback) {
        if (playing) return playbackYaw;
        if (VisualSettings.cinematicSmoothingEnabled && smoothingInitialized
                && entity == Minecraft.getInstance().player) return smoothYaw;
        if (ApexFreeLook.isActive() && entity == Minecraft.getInstance().player) {
            return ApexFreeLook.cameraYaw();
        }
        return fallback;
    }

    public static float cameraPitch(Entity entity, float partialTick, float fallback) {
        if (playing) return playbackPitch;
        if (VisualSettings.cinematicSmoothingEnabled && smoothingInitialized
                && entity == Minecraft.getInstance().player) return smoothPitch;
        if (ApexFreeLook.isActive() && entity == Minecraft.getInstance().player) {
            return ApexFreeLook.cameraPitch();
        }
        return fallback;
    }

    public static boolean isPlaybackActive() {
        return playing;
    }

    public static boolean isRecording() {
        return recording;
    }

    public static String statusText() {
        if (recording) return "RECORDING CAMERA PATH";
        if (playing) return "PLAYING CAMERA PATH";
        if (KEYFRAMES.size() >= 2) return "PATH READY";
        return "NO CAMERA PATH";
    }

    public static int frameCount() {
        return KEYFRAMES.size();
    }

    public static long durationMillis() {
        return KEYFRAMES.isEmpty() ? 0L : KEYFRAMES.get(KEYFRAMES.size() - 1).timeMs();
    }

    public static String durationLabel() {
        long seconds = durationMillis() / 1000L;
        return String.format(java.util.Locale.ROOT, "%d:%02d", seconds / 60L, seconds % 60L);
    }

    private static void updateFov(Minecraft client, long now) {
        if (!VisualSettings.cinematicFovEnabled) {
            restoreFov(client);
            return;
        }
        if (originalFov < 0) {
            originalFov = client.options.fov().get();
            smoothedFov = originalFov;
            lastFovTickNanos = now;
        }
        float delta = lastFovTickNanos == 0L ? 0.05f
                : Math.max(0.0f, Math.min(0.1f, (now - lastFovTickNanos) / 1_000_000_000.0f));
        lastFovTickNanos = now;
        float amount = Math.min(1.0f, delta * (2.0f + VisualSettings.cinematicSmoothing * 10.0f));
        smoothedFov += (VisualSettings.cinematicFov - smoothedFov) * amount;
        int next = Math.max(70, Math.min(110, Math.round(smoothedFov)));
        if (client.options.fov().get() != next) client.options.fov().set(next);
    }

    private static void restoreFov(Minecraft client) {
        if (originalFov < 0) return;
        if (client != null) client.options.fov().set(originalFov);
        originalFov = -1;
        lastFovTickNanos = 0L;
    }

    private static float approachAngle(float current, float target, float amount) {
        return current + wrapDegrees(target - current) * amount;
    }

    private static float interpolateAngle(float from, float to, float amount) {
        return from + wrapDegrees(to - from) * amount;
    }

    private static float wrapDegrees(float value) {
        float wrapped = value % 360.0f;
        if (wrapped >= 180.0f) wrapped -= 360.0f;
        if (wrapped < -180.0f) wrapped += 360.0f;
        return wrapped;
    }

    public static JsonArray toJsonArray() {
        JsonArray result = new JsonArray();
        for (Keyframe frame : KEYFRAMES) {
            JsonObject item = new JsonObject();
            item.addProperty("timeMs", frame.timeMs());
            item.addProperty("yaw", frame.yaw());
            item.addProperty("pitch", frame.pitch());
            result.add(item);
        }
        return result;
    }

    public static void loadKeyframes(JsonArray saved) {
        recording = false;
        stopPlayback();
        KEYFRAMES.clear();
        if (saved == null) return;
        for (JsonElement element : saved) {
            if (!element.isJsonObject() || KEYFRAMES.size() >= MAX_FRAMES) continue;
            JsonObject item = element.getAsJsonObject();
            try {
                long time = Math.max(0L, item.get("timeMs").getAsLong());
                float yaw = item.get("yaw").getAsFloat();
                float pitch = item.get("pitch").getAsFloat();
                if (Float.isFinite(yaw) && Float.isFinite(pitch)) {
                    KEYFRAMES.add(new Keyframe(time, yaw, Math.max(-90.0f, Math.min(90.0f, pitch))));
                }
            } catch (RuntimeException ignored) {
                // Ignore malformed individual keyframes and retain the rest of the path.
            }
        }
        KEYFRAMES.sort(Comparator.comparingLong(Keyframe::timeMs));
        if (!KEYFRAMES.isEmpty() && KEYFRAMES.get(0).timeMs() != 0L) {
            Keyframe first = KEYFRAMES.get(0);
            KEYFRAMES.add(0, new Keyframe(0L, first.yaw(), first.pitch()));
        }
    }
}