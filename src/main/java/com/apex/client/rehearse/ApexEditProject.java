package com.apex.client.rehearse;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

/**
 * Non-destructive Rehearse edit project. APXR source recordings are read-only;
 * all edits are stored in a separate JSON sidecar.
 */
public final class ApexEditProject {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final int HISTORY_LIMIT = 80;

    private final Path sourceFile;
    private final Path projectFile;
    private final ArrayList<VideoClip> videoClips = new ArrayList<>();
    private final ArrayList<CameraKeyframe> cameraKeyframes = new ArrayList<>();
    private final ArrayList<TextOverlay> textOverlays = new ArrayList<>();
    private final ArrayList<AudioTrack> audioTracks = new ArrayList<>();
    private final Deque<String> undo = new ArrayDeque<>();
    private final Deque<String> redo = new ArrayDeque<>();
    private VisualSettings visual = new VisualSettings();
    private boolean snapping = true;
    private double pixelsPerSecond = 42.0;
    private int nextId = 1;

    private ApexEditProject(Path sourceFile, Path projectFile) {
        this.sourceFile = sourceFile.toAbsolutePath().normalize();
        this.projectFile = projectFile.toAbsolutePath().normalize();
    }

    public static ApexEditProject open(Path sourceFile, long sourceDurationMillis) throws IOException {
        return openInDirectory(sourceFile, sourceDurationMillis,
                ReplayLibrary.directory().resolve("projects"));
    }

    /** Opens a sidecar project in the supplied directory (also useful for portable test fixtures). */
    public static ApexEditProject openInDirectory(Path sourceFile, long sourceDurationMillis,
                                                   Path projectDirectory) throws IOException {
        Path normalized = sourceFile.toAbsolutePath().normalize();
        Path directory = projectDirectory.toAbsolutePath().normalize();
        Files.createDirectories(directory);
        String filename = normalized.getFileName() == null ? "replay" : normalized.getFileName().toString();
        String base = filename.endsWith(".apxr")
                ? filename.substring(0, filename.length() - 5) : filename;
        Path projectPath = directory.resolve(base + ".apexedit.json");
        ApexEditProject project = new ApexEditProject(normalized, projectPath);
        if (Files.isRegularFile(projectPath)) {
            try {
                project.restore(GSON.fromJson(Files.readString(projectPath), JsonObject.class));
            } catch (RuntimeException | IOException failure) {
                project.videoClips.clear();
                project.cameraKeyframes.clear();
                project.textOverlays.clear();
                project.audioTracks.clear();
            }
        }
        if (project.videoClips.isEmpty()) {
            project.videoClips.add(new VideoClip(project.id(), normalized.toString(),
                    0L, Math.max(1L, sourceDurationMillis), 0L, 0));
        }
        project.sort();
        return project;
    }

    public Path sourceFile() { return sourceFile; }
    public Path projectFile() { return projectFile; }
    public List<VideoClip> videoClips() { return videoClips; }
    public List<CameraKeyframe> cameraKeyframes() { return cameraKeyframes; }
    public List<TextOverlay> textOverlays() { return textOverlays; }
    public List<AudioTrack> audioTracks() { return audioTracks; }
    public VisualSettings visual() { return visual; }
    public boolean snapping() { return snapping; }
    public void setSnapping(boolean value) { snapping = value; }
    public double pixelsPerSecond() { return pixelsPerSecond; }
    public void setPixelsPerSecond(double value) {
        pixelsPerSecond = Math.max(12.0, Math.min(120.0, value));
    }

    public long timelineDurationMillis() {
        long result = 1_000L;
        for (VideoClip clip : videoClips) result = Math.max(result, clip.timelineEndMillis());
        for (AudioTrack track : audioTracks) result = Math.max(result, track.timelineEndMillis());
        for (TextOverlay overlay : textOverlays) result = Math.max(result, overlay.endMillis);
        for (CameraKeyframe key : cameraKeyframes) result = Math.max(result, key.timeMillis);
        return result;
    }

    public long snap(long millis) {
        if (!snapping) return Math.max(0L, millis);
        return Math.max(0L, Math.round(millis / 100.0) * 100L);
    }

    public void checkpoint() {
        undo.addLast(GSON.toJson(toJson()));
        while (undo.size() > HISTORY_LIMIT) undo.removeFirst();
        redo.clear();
    }

    public boolean undo() {
        if (undo.isEmpty()) return false;
        redo.addLast(GSON.toJson(toJson()));
        restore(GSON.fromJson(undo.removeLast(), JsonObject.class));
        sort();
        return true;
    }

    public boolean redo() {
        if (redo.isEmpty()) return false;
        undo.addLast(GSON.toJson(toJson()));
        restore(GSON.fromJson(redo.removeLast(), JsonObject.class));
        sort();
        return true;
    }

    public boolean canUndo() { return !undo.isEmpty(); }
    public boolean canRedo() { return !redo.isEmpty(); }

    public void save() throws IOException {
        Files.createDirectories(projectFile.getParent());
        Files.writeString(projectFile, GSON.toJson(toJson()));
    }

    public VideoClip clipAt(long timelineMillis, int track) {
        for (VideoClip clip : videoClips) {
            if (clip.track == track && timelineMillis >= clip.timelineStartMillis
                    && timelineMillis < clip.timelineEndMillis()) return clip;
        }
        return null;
    }

    public long sourceTimeAt(long timelineMillis, int track) {
        VideoClip clip = clipAt(timelineMillis, track);
        return clip == null ? -1L
                : clip.sourceInMillis + Math.max(0L, timelineMillis - clip.timelineStartMillis);
    }

    public VideoClip findVideoClip(int id) {
        for (VideoClip clip : videoClips) if (clip.id == id) return clip;
        return null;
    }

    public CameraKeyframe findKeyframe(int id) {
        for (CameraKeyframe key : cameraKeyframes) if (key.id == id) return key;
        return null;
    }

    public TextOverlay findTextOverlay(int id) {
        for (TextOverlay overlay : textOverlays) if (overlay.id == id) return overlay;
        return null;
    }

    public AudioTrack findAudioTrack(int id) {
        for (AudioTrack track : audioTracks) if (track.id == id) return track;
        return null;
    }

    public VideoClip duplicateVideoClip(VideoClip source) {
        if (source == null) return null;
        checkpoint();
        VideoClip duplicate = new VideoClip(id(), source.source,
                source.sourceInMillis, source.sourceOutMillis,
                Math.max(timelineDurationMillis(), source.timelineEndMillis()), source.track);
        videoClips.add(duplicate);
        sort();
        return duplicate;
    }

    public VideoClip splitVideoClip(VideoClip source, long timelineMillis) {
        if (source == null || timelineMillis <= source.timelineStartMillis
                || timelineMillis >= source.timelineEndMillis()) return null;
        long sourceSplit = source.sourceInMillis + timelineMillis - source.timelineStartMillis;
        checkpoint();
        VideoClip second = new VideoClip(id(), source.source, sourceSplit,
                source.sourceOutMillis, timelineMillis, source.track);
        source.sourceOutMillis = sourceSplit;
        videoClips.add(second);
        sort();
        return second;
    }

    public boolean combineWithNext(VideoClip selected) {
        if (selected == null) return false;
        sort();
        VideoClip next = null;
        for (VideoClip clip : videoClips) {
            if (clip.track == selected.track && clip.timelineStartMillis >= selected.timelineEndMillis()) {
                if (next == null || clip.timelineStartMillis < next.timelineStartMillis) next = clip;
            }
        }
        if (next == null || !selected.source.equals(next.source)
                || selected.timelineEndMillis() != next.timelineStartMillis
                || selected.sourceOutMillis != next.sourceInMillis) return false;
        checkpoint();
        selected.sourceOutMillis = next.sourceOutMillis;
        videoClips.remove(next);
        return true;
    }

    public CameraKeyframe addKeyframe(long timeMillis, ReplayCamera camera) {
        if (camera == null) return null;
        checkpoint();
        CameraKeyframe key = new CameraKeyframe(id(), snap(timeMillis),
                camera.x(), camera.y(), camera.z(), camera.yaw(), camera.pitch(),
                camera.roll(), camera.fov(), Interpolation.SMOOTH);
        cameraKeyframes.add(key);
        sort();
        return key;
    }

    public CameraKeyframe duplicateKeyframe(CameraKeyframe source) {
        if (source == null) return null;
        checkpoint();
        CameraKeyframe copy = source.copy(id(), snap(source.timeMillis + 500L));
        cameraKeyframes.add(copy);
        sort();
        return copy;
    }

    public CameraPose cameraAt(long timeMillis, ReplayCamera fallback) {
        if (cameraKeyframes.isEmpty()) {
            return new CameraPose(fallback.x(), fallback.y(), fallback.z(), fallback.yaw(),
                    fallback.pitch(), fallback.roll(), fallback.fov());
        }
        ArrayList<CameraKeyframe> sorted = new ArrayList<>(cameraKeyframes);
        sorted.sort(Comparator.comparingLong(k -> k.timeMillis));
        if (timeMillis <= sorted.get(0).timeMillis) return sorted.get(0).pose();
        CameraKeyframe last = sorted.get(sorted.size() - 1);
        if (timeMillis >= last.timeMillis) return last.pose();
        for (int i = 0; i < sorted.size() - 1; i++) {
            CameraKeyframe a = sorted.get(i);
            CameraKeyframe b = sorted.get(i + 1);
            if (timeMillis < a.timeMillis || timeMillis > b.timeMillis) continue;
            if (b.timeMillis <= a.timeMillis) return b.pose();
            double raw = (timeMillis - a.timeMillis) / (double) (b.timeMillis - a.timeMillis);
            double t = ease(raw, a.interpolation, a.curveX1, a.curveY1, a.curveX2, a.curveY2);
            CameraPose p = a.pose();
            CameraPose q = b.pose();
            return new CameraPose(
                    lerp(p.x, q.x, t), lerp(p.y, q.y, t), lerp(p.z, q.z, t),
                    lerpAngle(p.yaw, q.yaw, t), lerp(p.pitch, q.pitch, t),
                    lerpAngle(p.roll, q.roll, t), lerp(p.fov, q.fov, t));
        }
        return last.pose();
    }

    private static double ease(double t, Interpolation mode,
                               double x1, double y1, double x2, double y2) {
        t = Math.max(0.0, Math.min(1.0, t));
        return switch (mode) {
            case LINEAR -> t;
            case SMOOTH -> t * t * (3.0 - 2.0 * t);
            case EASE_IN -> t * t;
            case EASE_OUT -> 1.0 - (1.0 - t) * (1.0 - t);
            case EASE_IN_OUT -> t < 0.5
                    ? 4.0 * t * t * t
                    : 1.0 - Math.pow(-2.0 * t + 2.0, 3.0) / 2.0;
            case CUSTOM -> cubicBezierYForX(t, x1, y1, x2, y2);
        };
    }

    private static double cubicBezierYForX(double x, double x1, double y1,
                                           double x2, double y2) {
        double low = 0.0;
        double high = 1.0;
        double parameter = x;
        for (int i = 0; i < 14; i++) {
            double estimate = cubic(0.0, x1, x2, 1.0, parameter);
            if (estimate < x) low = parameter;
            else high = parameter;
            parameter = (low + high) * 0.5;
        }
        return Math.max(0.0, Math.min(1.0, cubic(0.0, y1, y2, 1.0, parameter)));
    }

    private static double cubic(double a, double b, double c, double d, double t) {
        double u = 1.0 - t;
        return u * u * u * a + 3.0 * u * u * t * b
                + 3.0 * u * t * t * c + t * t * t * d;
    }

    private static double lerp(double a, double b, double t) { return a + (b - a) * t; }
    private static float lerp(float a, float b, double t) { return (float) (a + (b - a) * t); }
    private static float lerpAngle(float a, float b, double t) {
        float delta = (b - a) % 360.0f;
        if (delta >= 180.0f) delta -= 360.0f;
        if (delta < -180.0f) delta += 360.0f;
        return (float) (a + delta * t);
    }

    public TextOverlay addTextOverlay(long timeMillis) {
        checkpoint();
        TextOverlay overlay = new TextOverlay(id(), "APEX TITLE", Math.max(0L, timeMillis),
                Math.max(1_000L, timeMillis + 3_000L));
        textOverlays.add(overlay);
        sort();
        return overlay;
    }

    public AudioTrack addAudioTrack(String file, long durationMillis) {
        checkpoint();
        AudioTrack track = new AudioTrack(id(), file, 0L, Math.max(1L, durationMillis),
                0L, 1);
        audioTracks.add(track);
        sort();
        return track;
    }

    private int id() { return nextId++; }

    private void sort() {
        videoClips.sort(Comparator.comparingInt((VideoClip c) -> c.track)
                .thenComparingLong(c -> c.timelineStartMillis));
        cameraKeyframes.sort(Comparator.comparingLong(k -> k.timeMillis));
        textOverlays.sort(Comparator.comparingLong(o -> o.startMillis));
        audioTracks.sort(Comparator.comparingInt((AudioTrack a) -> a.track)
                .thenComparingLong(a -> a.timelineStartMillis));
    }

    private JsonObject toJson() {
        JsonObject root = new JsonObject();
        root.addProperty("schema", 1);
        root.addProperty("source", sourceFile.toString());
        root.addProperty("snapping", snapping);
        root.addProperty("pixelsPerSecond", pixelsPerSecond);
        root.addProperty("nextId", nextId);

        JsonArray clips = new JsonArray();
        for (VideoClip clip : videoClips) {
            JsonObject item = new JsonObject();
            item.addProperty("id", clip.id); item.addProperty("source", clip.source);
            item.addProperty("sourceIn", clip.sourceInMillis); item.addProperty("sourceOut", clip.sourceOutMillis);
            item.addProperty("timelineStart", clip.timelineStartMillis); item.addProperty("track", clip.track);
            clips.add(item);
        }
        root.add("videoClips", clips);

        JsonArray keys = new JsonArray();
        for (CameraKeyframe key : cameraKeyframes) {
            JsonObject item = new JsonObject();
            item.addProperty("id", key.id); item.addProperty("time", key.timeMillis);
            item.addProperty("x", key.x); item.addProperty("y", key.y); item.addProperty("z", key.z);
            item.addProperty("yaw", key.yaw); item.addProperty("pitch", key.pitch);
            item.addProperty("roll", key.roll); item.addProperty("fov", key.fov);
            item.addProperty("interpolation", key.interpolation.name());
            item.addProperty("curveX1", key.curveX1); item.addProperty("curveY1", key.curveY1);
            item.addProperty("curveX2", key.curveX2); item.addProperty("curveY2", key.curveY2);
            keys.add(item);
        }
        root.add("cameraKeyframes", keys);

        JsonArray overlays = new JsonArray();
        for (TextOverlay overlay : textOverlays) {
            JsonObject item = new JsonObject();
            item.addProperty("id", overlay.id); item.addProperty("text", overlay.text);
            item.addProperty("start", overlay.startMillis); item.addProperty("end", overlay.endMillis);
            item.addProperty("x", overlay.x); item.addProperty("y", overlay.y);
            item.addProperty("color", overlay.color); item.addProperty("scale", overlay.scale);
            item.addProperty("animation", overlay.animation.name());
            item.addProperty("watermark", overlay.watermark);
            overlays.add(item);
        }
        root.add("textOverlays", overlays);

        JsonArray audio = new JsonArray();
        for (AudioTrack track : audioTracks) {
            JsonObject item = new JsonObject();
            item.addProperty("id", track.id); item.addProperty("file", track.file);
            item.addProperty("sourceIn", track.sourceInMillis); item.addProperty("sourceOut", track.sourceOutMillis);
            item.addProperty("timelineStart", track.timelineStartMillis); item.addProperty("track", track.track);
            item.addProperty("volume", track.volume); item.addProperty("muted", track.muted);
            audio.add(item);
        }
        root.add("audioTracks", audio);

        JsonObject grade = new JsonObject();
        grade.addProperty("brightness", visual.brightness); grade.addProperty("contrast", visual.contrast);
        grade.addProperty("saturation", visual.saturation); grade.addProperty("exposure", visual.exposure);
        grade.addProperty("temperature", visual.temperature); grade.addProperty("vignette", visual.vignette);
        grade.addProperty("sharpness", visual.sharpness); grade.addProperty("aspectRatio", visual.aspectRatio);
        root.add("visual", grade);
        return root;
    }

    private void restore(JsonObject root) {
        if (root == null) return;
        videoClips.clear(); cameraKeyframes.clear(); textOverlays.clear(); audioTracks.clear();
        snapping = bool(root, "snapping", true);
        pixelsPerSecond = Math.max(12.0, Math.min(120.0, number(root, "pixelsPerSecond", 42.0)));
        nextId = integer(root, "nextId", 1);

        JsonArray clips = array(root, "videoClips");
        for (JsonElement element : clips) {
            if (!element.isJsonObject()) continue;
            JsonObject item = element.getAsJsonObject();
            long in = Math.max(0L, longValue(item, "sourceIn", 0L));
            long out = Math.max(in + 1L, longValue(item, "sourceOut", 1L));
            videoClips.add(new VideoClip(integer(item, "id", id()),
                    string(item, "source", sourceFile.toString()), in, out,
                    Math.max(0L, longValue(item, "timelineStart", 0L)),
                    Math.max(0, Math.min(3, integer(item, "track", 0)))));
        }

        for (JsonElement element : array(root, "cameraKeyframes")) {
            if (!element.isJsonObject()) continue;
            JsonObject item = element.getAsJsonObject();
            CameraKeyframe key = new CameraKeyframe(integer(item, "id", id()),
                    Math.max(0L, longValue(item, "time", 0L)),
                    number(item, "x", 0), number(item, "y", 0), number(item, "z", 0),
                    (float) number(item, "yaw", 0), (float) number(item, "pitch", 0),
                    (float) number(item, "roll", 0), (float) number(item, "fov", 72),
                    enumValue(Interpolation.class, string(item, "interpolation", "SMOOTH"), Interpolation.SMOOTH));
            key.curveX1 = number(item, "curveX1", 0.25); key.curveY1 = number(item, "curveY1", 0.1);
            key.curveX2 = number(item, "curveX2", 0.75); key.curveY2 = number(item, "curveY2", 0.9);
            cameraKeyframes.add(key);
        }

        for (JsonElement element : array(root, "textOverlays")) {
            if (!element.isJsonObject()) continue;
            JsonObject item = element.getAsJsonObject();
            TextOverlay overlay = new TextOverlay(integer(item, "id", id()),
                    string(item, "text", "APEX"), longValue(item, "start", 0),
                    Math.max(longValue(item, "start", 0) + 1, longValue(item, "end", 3000)));
            overlay.x = clamp(number(item, "x", 0.5), 0.0, 1.0);
            overlay.y = clamp(number(item, "y", 0.75), 0.0, 1.0);
            overlay.color = integer(item, "color", 0xFFFFFFFF);
            overlay.scale = (float) clamp(number(item, "scale", 1.0), 0.5, 3.0);
            overlay.animation = enumValue(TextAnimation.class,
                    string(item, "animation", "FADE"), TextAnimation.FADE);
            overlay.watermark = bool(item, "watermark", false);
            textOverlays.add(overlay);
        }

        for (JsonElement element : array(root, "audioTracks")) {
            if (!element.isJsonObject()) continue;
            JsonObject item = element.getAsJsonObject();
            AudioTrack track = new AudioTrack(integer(item, "id", id()),
                    string(item, "file", ""), Math.max(0L, longValue(item, "sourceIn", 0)),
                    Math.max(0L, longValue(item, "sourceOut", 1)),
                    Math.max(0L, longValue(item, "timelineStart", 0)),
                    Math.max(0, Math.min(3, integer(item, "track", 0))));
            track.volume = (float) clamp(number(item, "volume", 1), 0.0, 1.0);
            track.muted = bool(item, "muted", false);
            audioTracks.add(track);
        }

        JsonObject grade = root.has("visual") && root.get("visual").isJsonObject()
                ? root.getAsJsonObject("visual") : new JsonObject();
        visual = new VisualSettings();
        visual.brightness = (float) clamp(number(grade, "brightness", 1.0), 0.0, 2.0);
        visual.contrast = (float) clamp(number(grade, "contrast", 1.0), 0.0, 2.0);
        visual.saturation = (float) clamp(number(grade, "saturation", 1.0), 0.0, 2.0);
        visual.exposure = (float) clamp(number(grade, "exposure", 0.0), -2.0, 2.0);
        visual.temperature = (float) clamp(number(grade, "temperature", 0.0), -1.0, 1.0);
        visual.vignette = (float) clamp(number(grade, "vignette", 0.0), 0.0, 1.0);
        visual.sharpness = (float) clamp(number(grade, "sharpness", 0.0), 0.0, 1.0);
        visual.aspectRatio = string(grade, "aspectRatio", "ORIGINAL");
        sort();
        nextId = Math.max(nextId, maximumId() + 1);
    }

    private int maximumId() {
        int max = 0;
        for (VideoClip c : videoClips) max = Math.max(max, c.id);
        for (CameraKeyframe k : cameraKeyframes) max = Math.max(max, k.id);
        for (TextOverlay o : textOverlays) max = Math.max(max, o.id);
        for (AudioTrack a : audioTracks) max = Math.max(max, a.id);
        return max;
    }

    private static JsonArray array(JsonObject root, String key) {
        return root.has(key) && root.get(key).isJsonArray() ? root.getAsJsonArray(key) : new JsonArray();
    }
    private static String string(JsonObject o, String k, String d) {
        try { return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : d; }
        catch (RuntimeException ignored) { return d; }
    }
    private static boolean bool(JsonObject o, String k, boolean d) {
        try { return o.has(k) ? o.get(k).getAsBoolean() : d; }
        catch (RuntimeException ignored) { return d; }
    }
    private static int integer(JsonObject o, String k, int d) {
        try { return o.has(k) ? o.get(k).getAsInt() : d; }
        catch (RuntimeException ignored) { return d; }
    }
    private static long longValue(JsonObject o, String k, long d) {
        try { return o.has(k) ? o.get(k).getAsLong() : d; }
        catch (RuntimeException ignored) { return d; }
    }
    private static double number(JsonObject o, String k, double d) {
        try { return o.has(k) ? o.get(k).getAsDouble() : d; }
        catch (RuntimeException ignored) { return d; }
    }
    private static <E extends Enum<E>> E enumValue(Class<E> type, String value, E fallback) {
        try { return Enum.valueOf(type, value.toUpperCase(Locale.ROOT)); }
        catch (RuntimeException ignored) { return fallback; }
    }
    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    public enum Interpolation {
        LINEAR, SMOOTH, EASE_IN, EASE_OUT, EASE_IN_OUT, CUSTOM;
        public Interpolation next() { return values()[(ordinal() + 1) % values().length]; }
    }

    public enum TextAnimation { NONE, FADE, SLIDE }

    public static final class VideoClip {
        public final int id;
        public String source;
        public long sourceInMillis;
        public long sourceOutMillis;
        public long timelineStartMillis;
        public int track;
        public VideoClip(int id, String source, long in, long out, long start, int track) {
            this.id = id; this.source = source; this.sourceInMillis = in;
            this.sourceOutMillis = Math.max(in + 1, out);
            this.timelineStartMillis = start; this.track = track;
        }
        public long durationMillis() { return Math.max(1L, sourceOutMillis - sourceInMillis); }
        public long timelineEndMillis() { return timelineStartMillis + durationMillis(); }
    }

    public static final class CameraKeyframe {
        public final int id;
        public long timeMillis;
        public double x, y, z;
        public float yaw, pitch, roll, fov;
        public Interpolation interpolation;
        public double curveX1 = 0.25, curveY1 = 0.1, curveX2 = 0.75, curveY2 = 0.9;
        public CameraKeyframe(int id, long time, double x, double y, double z,
                              float yaw, float pitch, float roll, float fov,
                              Interpolation interpolation) {
            this.id = id; this.timeMillis = time; this.x = x; this.y = y; this.z = z;
            this.yaw = yaw; this.pitch = pitch; this.roll = roll; this.fov = fov;
            this.interpolation = interpolation;
        }
        public CameraPose pose() { return new CameraPose(x, y, z, yaw, pitch, roll, fov); }
        public CameraKeyframe copy(int newId, long newTime) {
            CameraKeyframe copy = new CameraKeyframe(newId, newTime, x, y, z, yaw, pitch, roll, fov, interpolation);
            copy.curveX1 = curveX1; copy.curveY1 = curveY1;
            copy.curveX2 = curveX2; copy.curveY2 = curveY2;
            return copy;
        }
    }

    public record CameraPose(double x, double y, double z,
                             float yaw, float pitch, float roll, float fov) {}

    public static final class TextOverlay {
        public final int id;
        public String text;
        public long startMillis;
        public long endMillis;
        public double x = 0.5, y = 0.75;
        public int color = 0xFFFFFFFF;
        public float scale = 1.0f;
        public TextAnimation animation = TextAnimation.FADE;
        public boolean watermark;
        public TextOverlay(int id, String text, long start, long end) {
            this.id = id; this.text = text; this.startMillis = Math.max(0L, start);
            this.endMillis = Math.max(this.startMillis + 1L, end);
        }
    }

    public static final class AudioTrack {
        public final int id;
        public String file;
        public long sourceInMillis;
        public long sourceOutMillis;
        public long timelineStartMillis;
        public int track;
        public float volume = 1.0f;
        public boolean muted;
        public AudioTrack(int id, String file, long in, long out, long start, int track) {
            this.id = id; this.file = file; this.sourceInMillis = in;
            this.sourceOutMillis = Math.max(in + 1L, out);
            this.timelineStartMillis = start; this.track = track;
        }
        public long durationMillis() { return Math.max(1L, sourceOutMillis - sourceInMillis); }
        public long timelineEndMillis() { return timelineStartMillis + durationMillis(); }
    }

    public static final class VisualSettings {
        public float brightness = 1.0f;
        public float contrast = 1.0f;
        public float saturation = 1.0f;
        public float exposure;
        public float temperature;
        public float vignette;
        public float sharpness;
        public String aspectRatio = "ORIGINAL";
    }
}