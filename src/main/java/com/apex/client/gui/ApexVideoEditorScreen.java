package com.apex.client.gui;

import com.apex.client.rehearse.ApexEditProject;
import com.apex.client.rehearse.ReplayCamera;
import com.apex.client.rehearse.ReplayDocument;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.FloatControl;
import javax.swing.JFileChooser;
import javax.swing.SwingUtilities;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.Desktop;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Non-destructive editing studio for one APXR source. Project data is saved to
 * a separate sidecar; the source recording is never rewritten.
 */
public final class ApexVideoEditorScreen extends Screen {
    private static final int PANEL = 0xEE101722;
    private static final int PANEL_ALT = 0xF016202D;
    private static final int BORDER = 0xFF344052;
    private static final int TEXT = 0xFFF2F4F7;
    private static final int MUTED = 0xFF9BA9B9;
    private static final int RED = 0xFFE53948;
    private static final int RED_DARK = 0xFF8D1F2B;
    private static final int BLUE = 0xFF55A6DE;
    private static final int TRACK_GREEN = 0xFF4AAE82;

    private final Screen parent;
    private final ReplayDocument document;
    private final Path sourceFile;
    private final ReplayCamera camera;
    private final AudioPreview audioPreview = new AudioPreview();

    private ApexEditProject project;
    private String error = "";
    private String notice = "Project edits are saved separately from the APXR recording.";
    private String activePanel = "CAMERA";
    private int selectedClipId = -1;
    private int selectedKeyframeId = -1;
    private int selectedTextId = -1;
    private int selectedAudioId = -1;
    private long playheadMillis;
    private long gameTimeMillis;
    private long cameraTimeMillis;
    private long lastClockNanos;
    private boolean gamePlaying;
    private boolean cameraPlaying;
    private double playbackSpeed = 1.0;
    private boolean timelineDragging;
    private int draggingKeyframeId = -1;
    private boolean textEditMode;
    private String textBuffer = "";
    private boolean timeEntryMode;
    private String timeBuffer = "";
    private long scrollMillis;
    private boolean snapOn = true;
    private CompletableFuture<AudioImport> audioImportFuture;
    private ReplayDocument.ReplayFrame previewFrame;
    private Map<Long, Integer> previewBlocks = new HashMap<>();
    private long lastPreviewSource = Long.MIN_VALUE;
    private long lastPreviewBuildNanos;
    private long previewSourceTime = -1L;

    public ApexVideoEditorScreen(Screen parent, ReplayDocument document,
                                 Path sourceFile, ReplayCamera camera) {
        super(Component.literal("Apex Video Studio"));
        this.parent = parent;
        this.document = document;
        this.sourceFile = sourceFile;
        this.camera = camera;
    }

    @Override
    protected void init() {
        try {
            project = ApexEditProject.open(sourceFile, document.durationMillis());
            snapOn = project.snapping();
            if (!project.videoClips().isEmpty()) selectedClipId = project.videoClips().get(0).id;
            if (!project.cameraKeyframes().isEmpty()) selectedKeyframeId = project.cameraKeyframes().get(0).id;
            gameTimeMillis = 0L;
            cameraTimeMillis = 0L;
            refreshPreview(true);
        } catch (IOException failure) {
            error = "Project could not be opened: " + messageOf(failure);
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        g.fill(0, 0, width, height, 0xF006090F);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        if (project == null) {
            drawPanel(g, 20, 20, width - 20, height - 20);
            centerText(g, error.isBlank() ? "PROJECT UNAVAILABLE" : error,
                    20, height / 2, width - 40, 0xFFFFB4B4);
            super.render(g, mouseX, mouseY, delta);
            return;
        }

        acceptAudioImport();
        advancePlayback();
        refreshPreview(false);
        audioPreview.tick(project.audioTracks(), playheadMillis, gamePlaying);

        g.fill(8, 8, width - 8, height - 8, PANEL);
        g.fill(8, 8, width - 8, 53, 0xFF111923);
        g.fill(8, 52, width - 8, 54, RED_DARK);
        g.drawString(font, "APEX", 22, 16, RED, false);
        g.drawString(font, "REHEARSE  /  VIDEO STUDIO", 70, 16, TEXT, false);
        g.drawString(font, truncate(sourceFile.getFileName().toString(), 230), 22, 32, MUTED, false);
        drawButton(g, width - 78, 17, 58, 24, "BACK", true);
        drawButton(g, width - 154, 17, 68, 24, "SAVE", true);
        drawButton(g, width - 230, 17, 68, 24, "REDO", project.canRedo());
        drawButton(g, width - 306, 17, 68, 24, "UNDO", project.canUndo());

        int timelineTop = height - 184;
        int left = 18;
        int leftWidth = 156;
        int rightWidth = Math.max(205, Math.min(236, width / 5));
        int right = width - rightWidth - 18;
        int centerX = left + leftWidth + 10;
        int centerRight = right - 10;
        int centerWidth = centerRight - centerX;

        drawPanel(g, left, 64, left + leftWidth, timelineTop - 10);
        drawProjectInfo(g, left, 64, leftWidth, timelineTop - 74);

        drawPanel(g, centerX, 64, centerRight, timelineTop - 10);
        g.drawString(font, "PREVIEW", centerX + 12, 74, TEXT, false);
        g.drawString(font, cameraPlaying ? "CINEMATIC CAMERA" : "MANUAL CAMERA",
                centerRight - 150, 74, cameraPlaying ? RED : MUTED, false);
        int previewX = centerX + 9;
        int previewY = 94;
        int previewW = Math.max(1, centerWidth - 18);
        int previewH = Math.max(1, timelineTop - previewY - 28);
        drawPreview(g, previewX, previewY, previewW, previewH);

        drawPanel(g, right, 64, width - 18, timelineTop - 10);
        drawContextPanel(g, right, 64, rightWidth, timelineTop - 74);

        drawPanel(g, centerX, timelineTop, centerRight, height - 17);
        drawTimeline(g, centerX, timelineTop, centerWidth);

        if (!error.isBlank()) {
            g.fill(18, height - 14, width - 18, height - 5, 0xFF76232D);
            g.drawString(font, truncate(error, width - 52), 24, height - 13, 0xFFFFC2C2, false);
        }
        super.render(g, mouseX, mouseY, delta);
    }

    private void drawProjectInfo(GuiGraphics g, int x, int y, int w, int h) {
        g.drawString(font, "PROJECT", x + 11, y + 12, TEXT, false);
        g.drawString(font, "NON-DESTRUCTIVE", x + 11, y + 29, TRACK_GREEN, false);
        g.drawString(font, project.videoClips().size() + " VIDEO CLIPS", x + 11, y + 54, MUTED, false);
        g.drawString(font, project.cameraKeyframes().size() + " CAMERA KEYS", x + 11, y + 70, MUTED, false);
        g.drawString(font, project.audioTracks().size() + " AUDIO TRACKS", x + 11, y + 86, MUTED, false);
        g.drawString(font, project.textOverlays().size() + " TEXT OVERLAYS", x + 11, y + 102, MUTED, false);
        g.drawString(font, "SOURCE", x + 11, y + 132, TEXT, false);
        g.drawString(font, truncate(sourceFile.getFileName().toString(), w - 20),
                x + 11, y + 149, MUTED, false);
        g.drawString(font, "PROJECT FILE", x + 11, y + 180, TEXT, false);
        g.drawString(font, truncate(project.projectFile().getFileName().toString(), w - 20),
                x + 11, y + 197, MUTED, false);
        g.fill(x + 9, y + 220, x + w - 9, y + 221, BORDER);
        g.drawString(font, "PLAYBACK", x + 11, y + 232, TEXT, false);
        drawButton(g, x + 8, y + 250, w - 16, 23,
                gamePlaying ? "PAUSE GAME" : "PLAY GAME", true);
        drawButton(g, x + 8, y + 278, w - 16, 23,
                cameraPlaying ? "STOP CAMERA" : "PLAY CAMERA", true);
        drawButton(g, x + 8, y + 306, w - 16, 23, "STEP -1s", true);
        drawButton(g, x + 8, y + 334, w - 16, 23, "STEP +1s", true);
        g.drawString(font, "GAME " + formatTime(gameTimeMillis), x + 11, y + 372, MUTED, false);
        g.drawString(font, "CAM  " + formatTime(cameraTimeMillis), x + 11, y + 388, MUTED, false);
    }

    private void drawContextPanel(GuiGraphics g, int x, int y, int w, int h) {
        String[] tabs = {"CAM", "CLIP", "COLOR", "TEXT", "AUDIO"};
        int tabW = (w - 20) / tabs.length;
        for (int i = 0; i < tabs.length; i++) {
            drawButton(g, x + 9 + i * tabW, y + 8, tabW - 3, 22,
                    tabs[i], activePanel.equals(panelName(tabs[i])));
        }
        int contentY = y + 42;
        switch (activePanel) {
            case "CLIPS" -> drawClipPanel(g, x, contentY, w);
            case "COLOR" -> drawColorPanel(g, x, contentY, w);
            case "TEXT" -> drawTextPanel(g, x, contentY, w);
            case "AUDIO" -> drawAudioPanel(g, x, contentY, w);
            default -> drawCameraPanel(g, x, contentY, w);
        }
    }

    private String panelName(String tab) {
        return switch (tab) {
            case "CAM" -> "CAMERA";
            case "CLIP" -> "CLIPS";
            default -> tab;
        };
    }

    private void drawCameraPanel(GuiGraphics g, int x, int y, int w) {
        ApexEditProject.CameraKeyframe key = project.findKeyframe(selectedKeyframeId);
        g.drawString(font, "CAMERA KEYFRAMES", x + 12, y + 8, TEXT, false);
        g.drawString(font, key == null ? "No selected keyframe" : "KEY #" + key.id,
                x + 12, y + 25, key == null ? MUTED : RED, false);
        g.drawString(font, "X " + number(camera.x()) + "  Y " + number(camera.y()),
                x + 12, y + 44, MUTED, false);
        g.drawString(font, "Z " + number(camera.z()) + "  FOV " + Math.round(camera.fov()),
                x + 12, y + 59, MUTED, false);
        g.drawString(font, "YAW " + Math.round(camera.yaw()) + "  PITCH " + Math.round(camera.pitch()),
                x + 12, y + 74, MUTED, false);
        drawButton(g, x + 10, y + 94, w - 20, 22, "ADD KEYFRAME", true);
        drawButton(g, x + 10, y + 120, w - 20, 22, "UPDATE SELECTED KEY", key != null);
        drawButton(g, x + 10, y + 146, w - 20, 22, "DELETE KEYFRAME", key != null);
        drawButton(g, x + 10, y + 172, w - 20, 22, "DUPLICATE KEYFRAME", key != null);
        drawButton(g, x + 10, y + 198, w - 20, 22,
                "INTERP: " + (key == null ? "SMOOTH" : key.interpolation.name()), key != null);
        drawButton(g, x + 10, y + 224, w - 20, 22, "KEY TIME - 0.1s", key != null);
        drawButton(g, x + 10, y + 250, w - 20, 22, "KEY TIME + 0.1s", key != null);
        drawButton(g, x + 10, y + 276, w - 20, 22, "CUSTOM CURVE TUNE", key != null);
        drawButton(g, x + 10, y + 302, w - 20, 22, "FOV - 5°", true);
        drawButton(g, x + 10, y + 328, w - 20, 22, "FOV + 5°", true);
        g.drawString(font, "WASD MOVE · Q/E ROLL", x + 12, y + 364, MUTED, false);
        g.drawString(font, "DRAG PREVIEW TO LOOK", x + 12, y + 380, MUTED, false);
    }

    private void drawClipPanel(GuiGraphics g, int x, int y, int w) {
        ApexEditProject.VideoClip clip = project.findVideoClip(selectedClipId);
        g.drawString(font, "VIDEO EDIT", x + 12, y + 8, TEXT, false);
        g.drawString(font, clip == null ? "No selected clip" : "CLIP #" + clip.id
                + "  ·  TRACK " + (clip.track + 1), x + 12, y + 25, clip == null ? MUTED : RED, false);
        g.drawString(font, clip == null ? "Select a timeline clip" :
                        "IN " + formatTime(clip.sourceInMillis) + "  OUT " + formatTime(clip.sourceOutMillis),
                x + 12, y + 44, MUTED, false);
        drawButton(g, x + 10, y + 66, w - 20, 22, "SET IN AT PLAYHEAD", clip != null);
        drawButton(g, x + 10, y + 92, w - 20, 22, "SET OUT AT PLAYHEAD", clip != null);
        drawButton(g, x + 10, y + 118, w - 20, 22, "SPLIT AT PLAYHEAD", clip != null);
        drawButton(g, x + 10, y + 144, w - 20, 22, "DUPLICATE CLIP", clip != null);
        drawButton(g, x + 10, y + 170, w - 20, 22, "MOVE EARLIER", clip != null);
        drawButton(g, x + 10, y + 196, w - 20, 22, "MOVE LATER", clip != null);
        drawButton(g, x + 10, y + 222, w - 20, 22, "TRACK UP", clip != null && clip.track > 0);
        drawButton(g, x + 10, y + 248, w - 20, 22, "TRACK DOWN", clip != null && clip.track < 3);
        drawButton(g, x + 10, y + 274, w - 20, 22, "COMBINE NEXT", clip != null);
        drawButton(g, x + 10, y + 300, w - 20, 22, "DELETE CLIP", clip != null);
        g.drawString(font, "Snapping: " + (snapOn ? "ON" : "OFF"), x + 12, y + 351, MUTED, false);
        drawButton(g, x + 10, y + 365, w - 20, 22, "TOGGLE SNAPPING", true);
    }

    private void drawColorPanel(GuiGraphics g, int x, int y, int w) {
        ApexEditProject.VisualSettings v = project.visual();
        g.drawString(font, "COLOR & FRAMING", x + 12, y + 8, TEXT, false);
        drawAdjust(g, x, y + 30, w, "BRIGHTNESS", v.brightness, "BRIGHT");
        drawAdjust(g, x, y + 59, w, "CONTRAST", v.contrast, "CONTRAST");
        drawAdjust(g, x, y + 88, w, "SATURATION", v.saturation, "SAT");
        drawAdjust(g, x, y + 117, w, "EXPOSURE", v.exposure, "EXPOSURE");
        drawAdjust(g, x, y + 146, w, "TEMPERATURE", v.temperature, "TEMP");
        drawAdjust(g, x, y + 175, w, "VIGNETTE", v.vignette, "VIGNETTE");
        drawAdjust(g, x, y + 204, w, "SHARPEN", v.sharpness, "SHARP");
        drawButton(g, x + 10, y + 238, w - 20, 23,
                "ASPECT: " + v.aspectRatio, true);
        drawButton(g, x + 10, y + 267, w - 20, 23, "FOV - 5°", true);
        drawButton(g, x + 10, y + 295, w - 20, 23, "FOV + 5°", true);
        g.drawString(font, "Sharpness is preview-local edge contrast.", x + 12, y + 330, MUTED, false);
    }

    private void drawAdjust(GuiGraphics g, int x, int y, int w,
                            String label, float value, String token) {
        g.drawString(font, label + "  " + String.format(Locale.ROOT, "%.2f", value),
                x + 12, y + 3, MUTED, false);
        drawButton(g, x + 10, y + 15, 42, 18, "-", true);
        drawButton(g, x + 58, y + 15, 42, 18, "+", true);
    }

    private void drawTextPanel(GuiGraphics g, int x, int y, int w) {
        ApexEditProject.TextOverlay overlay = project.findTextOverlay(selectedTextId);
        g.drawString(font, "TITLES & OVERLAYS", x + 12, y + 8, TEXT, false);
        g.drawString(font, overlay == null ? "No selected overlay" :
                truncate(overlay.text, w - 28), x + 12, y + 27, overlay == null ? MUTED : RED, false);
        drawButton(g, x + 10, y + 49, w - 20, 22, "ADD TITLE", true);
        drawButton(g, x + 10, y + 75, w - 20, 22, "EDIT TEXT", overlay != null);
        drawButton(g, x + 10, y + 101, w - 20, 22, "MOVE LEFT", overlay != null);
        drawButton(g, x + 10, y + 127, w - 20, 22, "MOVE RIGHT", overlay != null);
        drawButton(g, x + 10, y + 153, w - 20, 22, "MOVE UP", overlay != null);
        drawButton(g, x + 10, y + 179, w - 20, 22, "MOVE DOWN", overlay != null);
        drawButton(g, x + 10, y + 205, w - 20, 22, "COLOR CYCLE", overlay != null);
        drawButton(g, x + 10, y + 231, w - 20, 22,
                "ANIMATION: " + (overlay == null ? "FADE" : overlay.animation.name()), overlay != null);
        drawButton(g, x + 10, y + 257, w - 20, 22, "WATERMARK TOGGLE", overlay != null);
        drawButton(g, x + 10, y + 283, w - 20, 22, "DELETE OVERLAY", overlay != null);
        if (textEditMode) g.drawString(font, "EDIT: " + truncate(textBuffer + "_", w - 24),
                x + 12, y + 322, TEXT, false);
        else g.drawString(font, "Uses Minecraft's bundled font.", x + 12, y + 322, MUTED, false);
    }

    private void drawAudioPanel(GuiGraphics g, int x, int y, int w) {
        ApexEditProject.AudioTrack audio = project.findAudioTrack(selectedAudioId);
        g.drawString(font, "AUDIO TRACKS", x + 12, y + 8, TEXT, false);
        g.drawString(font, audio == null ? "No selected audio" :
                (audio.file.isBlank() ? "Missing audio path"
                        : truncate(Path.of(audio.file).getFileName().toString(), w - 28)),
                x + 12, y + 27, audio == null ? MUTED : BLUE, false);
        if (audio != null) {
            g.drawString(font, "VOL " + Math.round(audio.volume * 100) + "%  ·  "
                    + (audio.muted ? "MUTED" : "ACTIVE"), x + 12, y + 44, MUTED, false);
            g.drawString(font, "IN " + formatTime(audio.sourceInMillis)
                    + "  OUT " + formatTime(audio.sourceOutMillis), x + 12, y + 60, MUTED, false);
        }
        drawButton(g, x + 10, y + 82, w - 20, 22, "IMPORT AUDIO (WAV/AIFF/AU)", true);
        drawButton(g, x + 10, y + 108, w - 20, 22, "TRIM IN AT PLAYHEAD", audio != null);
        drawButton(g, x + 10, y + 134, w - 20, 22, "TRIM OUT AT PLAYHEAD", audio != null);
        drawButton(g, x + 10, y + 160, w - 20, 22, "SYNC - 0.1s", audio != null);
        drawButton(g, x + 10, y + 186, w - 20, 22, "SYNC + 0.1s", audio != null);
        drawButton(g, x + 10, y + 212, w - 20, 22, "VOLUME -", audio != null);
        drawButton(g, x + 10, y + 238, w - 20, 22, "VOLUME +", audio != null);
        drawButton(g, x + 10, y + 264, w - 20, 22,
                audio == null ? "MUTE" : (audio.muted ? "UNMUTE" : "MUTE"), audio != null);
        drawButton(g, x + 10, y + 290, w - 20, 22, "REMOVE AUDIO", audio != null);
        if (audioImportFuture != null) g.drawString(font, "Opening audio…", x + 12, y + 328, BLUE, false);
        else g.drawString(font, "Audio playback follows GAME playback.", x + 12, y + 328, MUTED, false);
    }

    private void drawTimeline(GuiGraphics g, int x, int y, int w) {
        g.drawString(font, "TIMELINE", x + 12, y + 8, TEXT, false);
        g.fill(x + 116, y + 4, x + Math.min(w - 236, 292), y + 24, 0xFF0A1119);
        String timeLabel = timeEntryMode ? "GO TO: " + timeBuffer + "_"
                : formatTime(playheadMillis) + " / " + formatTime(project.timelineDurationMillis())
                + " · " + String.format(Locale.ROOT, "%.2fx", playbackSpeed);
        g.drawString(font, truncate(timeLabel, Math.max(20, Math.min(w - 252, 170))),
                x + 122, y + 8, timeEntryMode ? RED : MUTED, false);
        drawButton(g, x + w - 224, y + 4, 48, 20, "ZOOM -", true);
        drawButton(g, x + w - 172, y + 4, 48, 20, "ZOOM +", true);
        drawButton(g, x + w - 118, y + 4, 48, 20, "SNAP", snapOn);
        drawButton(g, x + w - 64, y + 4, 54, 20, "GO TIME", true);

        int rulerY = y + 29;
        int trackX = x + 12;
        int trackW = Math.max(1, w - 24);
        g.fill(trackX, rulerY, trackX + trackW, rulerY + 1, BORDER);
        double scale = project.pixelsPerSecond() / 1000.0;
        long tickMs = scale > 0.075 ? 1_000L : 5_000L;
        long firstTick = Math.max(0L, (scrollMillis / tickMs) * tickMs);
        for (long t = firstTick; t <= project.timelineDurationMillis(); t += tickMs) {
            int px = trackX + (int) Math.round((t - scrollMillis) * scale);
            if (px < trackX || px > trackX + trackW) continue;
            g.fill(px, rulerY - 2, px + 1, rulerY + 7, BORDER);
            g.drawString(font, formatTime(t), px + 3, rulerY - 10, MUTED, false);
        }

        int keyY = y + 43;
        int[] rowY = {y + 60, y + 81, y + 102, y + 123};
        for (int i = 0; i < rowY.length; i++) {
            g.fill(trackX, rowY[i], trackX + trackW, rowY[i] + 16, 0xFF0D141D);
            g.drawString(font, i == 3 ? "AUDIO" : "VIDEO " + (i + 1),
                    x + 14, rowY[i] + 4, i == 3 ? BLUE : MUTED, false);
        }
        g.fill(trackX, keyY, trackX + trackW, keyY + 12, 0xFF111A25);
        g.drawString(font, "CAM", x + 14, keyY + 2, RED, false);

        for (ApexEditProject.CameraKeyframe key : project.cameraKeyframes()) {
            int px = timeToX(trackX, scale, key.timeMillis);
            if (px < trackX || px > trackX + trackW) continue;
            boolean selected = key.id == selectedKeyframeId;
            g.fill(px - (selected ? 4 : 3), keyY + 2, px + (selected ? 5 : 4),
                    keyY + (selected ? 11 : 10), selected ? 0xFFFFE5E8 : RED);
        }

        for (ApexEditProject.VideoClip clip : project.videoClips()) {
            int track = Math.max(0, Math.min(2, clip.track));
            int left = timeToX(trackX, scale, clip.timelineStartMillis);
            int right = timeToX(trackX, scale, clip.timelineEndMillis());
            if (right < trackX || left > trackX + trackW) continue;
            left = Math.max(trackX, left);
            right = Math.max(left + 5, Math.min(trackX + trackW, right));
            boolean selected = clip.id == selectedClipId;
            g.fill(left, rowY[track] + 2, right, rowY[track] + 14,
                    selected ? 0xFF85303D : 0xFF394B60);
            g.fill(left, rowY[track] + 2, Math.min(right, left + 3), rowY[track] + 14,
                    selected ? RED : 0xFF6B8AA9);
            g.drawString(font, "CLIP " + clip.id, left + 5, rowY[track] + 4,
                    TEXT, false);
        }

        for (ApexEditProject.AudioTrack audio : project.audioTracks()) {
            int left = timeToX(trackX, scale, audio.timelineStartMillis);
            int right = timeToX(trackX, scale, audio.timelineEndMillis());
            if (right < trackX || left > trackX + trackW) continue;
            left = Math.max(trackX, left);
            right = Math.max(left + 5, Math.min(trackX + trackW, right));
            g.fill(left, rowY[3] + 2, right, rowY[3] + 14,
                    audio.id == selectedAudioId ? 0xFF28678F : 0xFF21465F);
            g.drawString(font, "AUDIO " + audio.id, left + 5, rowY[3] + 4, TEXT, false);
        }

        int playX = timeToX(trackX, scale, playheadMillis);
        if (playX >= trackX && playX <= trackX + trackW) {
            g.fill(playX - 1, keyY, playX + 1, rowY[3] + 16, 0xFFFFEDF0);
            g.fill(playX - 4, rulerY - 1, playX + 5, rulerY + 5, RED);
        }

        int controlsY = y + 146;
        drawButton(g, x + 12, controlsY, 72, 21, gamePlaying ? "GAME ||" : "GAME ▶", true);
        drawButton(g, x + 90, controlsY, 72, 21, cameraPlaying ? "CAM ||" : "CAM ▶", true);
        drawButton(g, x + 168, controlsY, 64, 21, "−1s", true);
        drawButton(g, x + 238, controlsY, 64, 21, "+1s", true);
        drawButton(g, x + 308, controlsY, 64, 21, "SPEED " + String.format(Locale.ROOT, "%.2fx", playbackSpeed), true);
        g.drawString(font, "Drag playhead or a keyframe · click a clip to select",
                x + 386, controlsY + 6, MUTED, false);
    }

    private int timeToX(int x, double scale, long time) {
        return x + (int) Math.round((time - scrollMillis) * scale);
    }

    private void drawPreview(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xFF070B11);
        double ratio = aspectRatio(project.visual().aspectRatio);
        int frameW = w;
        int frameH = (int) (w / ratio);
        if (frameH > h) {
            frameH = h;
            frameW = (int) (h * ratio);
        }
        int fx = x + (w - frameW) / 2;
        int fy = y + (h - frameH) / 2;
        g.fill(fx, fy, fx + frameW, fy + frameH, 0xFF0B111A);

        if (previewFrame != null) drawScene(g, fx, fy, frameW, frameH);
        else centerText(g, "NO CLIP AT PLAYHEAD", fx, fy + frameH / 2, frameW, MUTED);

        drawTextOverlays(g, fx, fy, frameW, frameH);
        drawGradeOverlay(g, fx, fy, frameW, frameH);
        g.fill(fx, fy, fx + frameW, fy + 1, RED_DARK);
        g.fill(fx, fy + frameH - 1, fx + frameW, fy + frameH, RED_DARK);
    }

    private void drawScene(GuiGraphics g, int x, int y, int w, int h) {
        if (previewFrame == null) return;
        List<Block> visible = new ArrayList<>();
        double cx = camera.viewX(previewFrame);
        double cy = camera.viewY(previewFrame);
        double cz = camera.viewZ(previewFrame);
        for (Map.Entry<Long, Integer> entry : previewBlocks.entrySet()) {
            long key = entry.getKey();
            double bx = ReplayDocument.unpackX(key) + 0.5;
            double by = ReplayDocument.unpackY(key) + 0.5;
            double bz = ReplayDocument.unpackZ(key) + 0.5;
            double dx = bx - cx, dy = by - cy, dz = bz - cz;
            if (dx * dx + dy * dy + dz * dz > 36.0 * 36.0) continue;
            double depth = cameraDepth(dx, dy, dz);
            if (depth > 0.2) visible.add(new Block(key, entry.getValue(), depth));
        }
        visible.sort(Comparator.comparingDouble(Block::depth).reversed());
        if (visible.size() > 2400) visible = visible.subList(0, 2400);
        for (Block block : visible) drawVoxel(g, x, y, w, h, block);
        drawMarker(g, x, y, w, h, previewFrame.player(), true);
        for (ReplayDocument.EntityState entity : previewFrame.entities()) {
            drawMarker(g, x, y, w, h, entity, false);
        }
        g.fill(x + 7, y + 7, x + 225, y + 25, 0x99000000);
        g.drawString(font, formatTime(gameTimeMillis) + "  ·  "
                + previewFrame.entities().size() + " ENTITIES", x + 13, y + 12, TEXT, false);
    }

    private void drawMarker(GuiGraphics g, int x, int y, int w, int h,
                            ReplayDocument.EntityState entity, boolean player) {
        float[] point = project(entity.x(), entity.y() + 0.9, entity.z(), x, y, w, h);
        if (point == null || point[0] < x || point[0] > x + w || point[1] < y || point[1] > y + h) return;
        int px = Math.round(point[0]), py = Math.round(point[1]);
        g.fill(px - 4, py - 4, px + 5, py + 5, player ? RED : BLUE);
        if (player) g.drawString(font, "PLAYER", px + 7, py - 3, TEXT, false);
    }

    private void drawVoxel(GuiGraphics g, int x, int y, int w, int h, Block block) {
        double bx = ReplayDocument.unpackX(block.key);
        double by = ReplayDocument.unpackY(block.key);
        double bz = ReplayDocument.unpackZ(block.key);
        double[][] corners = {{0,0,0},{1,0,0},{1,1,0},{0,1,0},
                {0,0,1},{1,0,1},{1,1,1},{0,1,1}};
        float[][] vertices = new float[8][];
        for (int i = 0; i < 8; i++) {
            vertices[i] = project(bx + corners[i][0], by + corners[i][1],
                    bz + corners[i][2], x, y, w, h);
            if (vertices[i] == null) return;
        }
        int base = gradeColor(blockColor(block.stateId));
        int[][] faces = {{3,2,6,7},{0,1,2,3},{1,5,6,2},{4,7,6,5},{0,4,5,1},{0,3,7,4}};
        int[] shades = {0,-44,-28,-10,-58,-35};
        for (int[] face : faces) {
            float depth = (vertices[face[0]][2] + vertices[face[1]][2]
                    + vertices[face[2]][2] + vertices[face[3]][2]) * 0.25f;
            if (depth <= 0.2f) continue;
            int shade = shades[0] + (int) (shades[1] * (1.0 - project.visual().sharpness));
            int color = shade(base, shade);
            float[][] polygon = {{vertices[face[0]][0],vertices[face[0]][1]},
                    {vertices[face[1]][0],vertices[face[1]][1]},
                    {vertices[face[2]][0],vertices[face[2]][1]},
                    {vertices[face[3]][0],vertices[face[3]][1]}};
            fillPolygon(g, polygon, color, x, y, x + w, y + h);
        }
    }

    private float[] project(double wx, double wy, double wz, int x, int y, int w, int h) {
        double dx = wx - camera.viewX(previewFrame);
        double dy = wy - camera.viewY(previewFrame);
        double dz = wz - camera.viewZ(previewFrame);
        double yaw = Math.toRadians(camera.yaw()), pitch = Math.toRadians(camera.pitch());
        double right = Math.cos(yaw) * dx + Math.sin(yaw) * dz;
        double up = Math.sin(yaw) * Math.sin(pitch) * dx + Math.cos(pitch) * dy
                - Math.cos(yaw) * Math.sin(pitch) * dz;
        double depth = -Math.sin(yaw) * Math.cos(pitch) * dx - Math.sin(pitch) * dy
                + Math.cos(yaw) * Math.cos(pitch) * dz;
        if (depth <= 0.2 || depth > 125.0) return null;
        double roll = Math.toRadians(camera.roll());
        double rolledRight = right * Math.cos(roll) + up * Math.sin(roll);
        double rolledUp = -right * Math.sin(roll) + up * Math.cos(roll);
        double focal = h / (2.0 * Math.tan(Math.toRadians(camera.fov()) * 0.5));
        return new float[] {(float) (x + w * 0.5 + rolledRight * focal / depth),
                (float) (y + h * 0.5 - rolledUp * focal / depth), (float) depth};
    }

    private double cameraDepth(double dx, double dy, double dz) {
        double yaw = Math.toRadians(camera.yaw()), pitch = Math.toRadians(camera.pitch());
        return -Math.sin(yaw) * Math.cos(pitch) * dx - Math.sin(pitch) * dy
                + Math.cos(yaw) * Math.cos(pitch) * dz;
    }

    private int gradeColor(int color) {
        ApexEditProject.VisualSettings v = project.visual();
        double exposure = Math.pow(2.0, v.exposure) * v.brightness;
        double r = ((color >>> 16) & 255) * exposure;
        double g = ((color >>> 8) & 255) * exposure;
        double b = (color & 255) * exposure;
        double luminance = r * 0.2126 + g * 0.7152 + b * 0.0722;
        r = luminance + (r - luminance) * v.saturation;
        g = luminance + (g - luminance) * v.saturation;
        b = luminance + (b - luminance) * v.saturation;
        r = (r - 128) * v.contrast + 128 + v.temperature * 22;
        g = (g - 128) * v.contrast + 128;
        b = (b - 128) * v.contrast + 128 - v.temperature * 22;
        return 0xFF000000 | clamp255(r) << 16 | clamp255(g) << 8 | clamp255(b);
    }

    private void drawTextOverlays(GuiGraphics g, int x, int y, int w, int h) {
        for (ApexEditProject.TextOverlay overlay : project.textOverlays()) {
            if (playheadMillis < overlay.startMillis || playheadMillis > overlay.endMillis) continue;
            double progress = (playheadMillis - overlay.startMillis)
                    / (double) Math.max(1L, overlay.endMillis - overlay.startMillis);
            int color = overlay.color;
            if (overlay.animation == ApexEditProject.TextAnimation.FADE) {
                int alpha = (int) (255 * Math.min(1.0, Math.min(progress * 5.0, (1.0 - progress) * 5.0)));
                color = (color & 0x00FFFFFF) | alpha << 24;
            }
            double slide = overlay.animation == ApexEditProject.TextAnimation.SLIDE
                    ? (1.0 - Math.min(1.0, progress * 5.0)) * 24.0 : 0.0;
            int textX = x + (int) (w * overlay.x) - font.width(overlay.text) / 2;
            int textY = y + (int) (h * overlay.y + slide);
            if (overlay.watermark) {
                textX = Math.max(x + 4, Math.min(x + w - font.width(overlay.text) - 4, textX));
                textY = Math.max(y + 4, Math.min(y + h - 12, textY));
            }
            g.drawString(font, overlay.text, textX + 1, textY + 1, 0xAA000000, false);
            g.drawString(font, overlay.text, textX, textY, color, false);
        }
    }

    private void drawGradeOverlay(GuiGraphics g, int x, int y, int w, int h) {
        float vignette = project.visual().vignette;
        if (vignette <= 0.01f) return;
        int alpha = Math.min(150, (int) (vignette * 150));
        int shade = alpha << 24;
        int bandX = Math.max(2, w / 14);
        int bandY = Math.max(2, h / 14);
        g.fill(x, y, x + w, y + bandY, shade);
        g.fill(x, y + h - bandY, x + w, y + h, shade);
        g.fill(x, y, x + bandX, y + h, shade);
        g.fill(x + w - bandX, y, x + w, y + h, shade);
    }

    private long activeSourceTime(long timelineMillis) {
        ApexEditProject.VideoClip selected = null;
        for (ApexEditProject.VideoClip clip : project.videoClips()) {
            if (timelineMillis >= clip.timelineStartMillis && timelineMillis < clip.timelineEndMillis()) {
                if (selected == null || clip.track > selected.track) selected = clip;
            }
        }
        return selected == null ? -1L
                : selected.sourceInMillis + Math.max(0L, timelineMillis - selected.timelineStartMillis);
    }

    private void refreshPreview(boolean force) {
        if (project == null) return;
        long sourceTime = activeSourceTime(gameTimeMillis);
        if (sourceTime < 0L) {
            previewSourceTime = -1L;
            lastPreviewSource = Long.MIN_VALUE;
            previewFrame = null;
            previewBlocks.clear();
            return;
        }
        boolean changed = sourceTime != lastPreviewSource;
        if (!force && (!changed || System.nanoTime() - lastPreviewBuildNanos < 250_000_000L)) {
            if (changed) previewFrame = document.frameAt(sourceTime);
            return;
        }
        previewSourceTime = sourceTime;
        lastPreviewSource = sourceTime;
        lastPreviewBuildNanos = System.nanoTime();
        previewFrame = document.frameAt(sourceTime);
        previewBlocks = document.buildWorldAt(sourceTime);
    }

    private void advancePlayback() {
        long now = System.nanoTime();
        if (lastClockNanos == 0L) lastClockNanos = now;
        double delta = Math.min(0.1, Math.max(0.0,
                (now - lastClockNanos) / 1_000_000_000.0));
        lastClockNanos = now;
        if (!gamePlaying && !cameraPlaying) return;
        long next = playheadMillis + Math.round(delta * 1000.0 * playbackSpeed);
        long duration = project.timelineDurationMillis();
        if (next >= duration) {
            next = duration;
            gamePlaying = false;
            cameraPlaying = false;
        }
        playheadMillis = next;
        if (gamePlaying) gameTimeMillis = next;
        if (cameraPlaying) {
            cameraTimeMillis = next;
            applyCinematicCamera();
        }
    }

    private void applyCinematicCamera() {
        ApexEditProject.CameraPose pose = project.cameraAt(cameraTimeMillis, camera);
        camera.setPose(pose.x(), pose.y(), pose.z(), pose.yaw(), pose.pitch(), pose.roll(), pose.fov());
    }

    private void seek(long timeMillis) {
        long target = Math.max(0L, Math.min(project.timelineDurationMillis(), timeMillis));
        playheadMillis = snapOn ? project.snap(target) : target;
        gameTimeMillis = playheadMillis;
        cameraTimeMillis = playheadMillis;
        int rightWidth = Math.max(205, Math.min(236, width / 5));
        int centerWidth = width - rightWidth - 212;
        long visibleMillis = Math.max(1_000L,
                Math.round(Math.max(1, centerWidth - 24) * 1000.0 / project.pixelsPerSecond()));
        if (playheadMillis < scrollMillis) scrollMillis = playheadMillis;
        else if (playheadMillis > scrollMillis + visibleMillis) {
            scrollMillis = Math.max(0L, playheadMillis - visibleMillis / 2L);
        }
        refreshPreview(false);
        if (cameraPlaying) applyCinematicCamera();
        lastClockNanos = System.nanoTime();
    }

    private void saveProject() {
        try {
            project.save();
            notice = "Saved project · " + project.projectFile().getFileName();
            error = "";
        } catch (IOException failure) {
            error = "Could not save project: " + messageOf(failure);
        }
    }

    private void acceptAudioImport() {
        if (audioImportFuture == null || !audioImportFuture.isDone()) return;
        try {
            AudioImport result = audioImportFuture.join();
            if (result.path != null) {
                ApexEditProject.AudioTrack track = project.addAudioTrack(result.path.toString(), result.durationMillis);
                track.timelineStartMillis = playheadMillis;
                selectedAudioId = track.id;
                project.save();
                notice = "Imported audio: " + result.path.getFileName();
            }
        } catch (CompletionException failure) {
            error = messageOf(failure.getCause());
        } catch (IOException failure) {
            error = messageOf(failure);
        } finally {
            audioImportFuture = null;
        }
    }

    private void beginAudioImport() {
        if (audioImportFuture != null) return;
        audioImportFuture = CompletableFuture.supplyAsync(() -> {
            try {
                Path selected = chooseAudioFile();
                if (selected == null) return new AudioImport(null, 0L);
                long duration = audioDurationMillis(selected);
                return new AudioImport(selected, duration);
            } catch (Exception failure) {
                throw new CompletionException(failure);
            }
        });
    }

    private static Path chooseAudioFile() throws Exception {
        AtomicReference<Path> selected = new AtomicReference<>();
        Runnable choose = () -> {
            JFileChooser chooser = new JFileChooser();
            chooser.setDialogTitle("Import audio for Apex Rehearse");
            chooser.setFileFilter(new FileNameExtensionFilter("Audio (WAV, AIFF, AU)", "wav", "aif", "aiff", "au"));
            if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                File file = chooser.getSelectedFile();
                if (file != null && file.isFile()) selected.set(file.toPath());
            }
        };
        if (SwingUtilities.isEventDispatchThread()) choose.run();
        else SwingUtilities.invokeAndWait(choose);
        return selected.get();
    }

    private static long audioDurationMillis(Path file) throws Exception {
        try (AudioInputStream stream = AudioSystem.getAudioInputStream(file.toFile())) {
            float rate = stream.getFormat().getFrameRate();
            long frames = stream.getFrameLength();
            if (rate <= 0 || frames <= 0) throw new IOException("Audio duration is unavailable.");
            return Math.max(1L, Math.round(frames * 1000.0 / rate));
        }
    }

    private void mutate(Runnable action) {
        if (project == null) return;
        project.checkpoint();
        action.run();
        persistProject();
        refreshPreview(true);
    }

    private void persistProject() {
        if (project == null) return;
        try {
            project.save();
            error = "";
        } catch (IOException failure) {
            error = "Could not save project: " + messageOf(failure);
        }
    }

    private ApexEditProject.VideoClip selectedClip() {
        return project == null ? null : project.findVideoClip(selectedClipId);
    }

    private ApexEditProject.CameraKeyframe selectedKeyframe() {
        return project == null ? null : project.findKeyframe(selectedKeyframeId);
    }

    private ApexEditProject.TextOverlay selectedOverlay() {
        return project == null ? null : project.findTextOverlay(selectedTextId);
    }

    private ApexEditProject.AudioTrack selectedAudio() {
        return project == null ? null : project.findAudioTrack(selectedAudioId);
    }

    private void addKeyframe() {
        ApexEditProject.CameraKeyframe key = project.addKeyframe(playheadMillis, camera);
        if (key != null) {
            selectedKeyframeId = key.id;
            persistProject();
        }
    }

    private void updateSelectedKeyframe() {
        ApexEditProject.CameraKeyframe key = selectedKeyframe();
        if (key == null) return;
        mutate(() -> {
            key.timeMillis = snapOn ? project.snap(playheadMillis) : playheadMillis;
            key.x = camera.x(); key.y = camera.y(); key.z = camera.z();
            key.yaw = camera.yaw(); key.pitch = camera.pitch();
            key.roll = camera.roll(); key.fov = camera.fov();
        });
        selectedKeyframeId = key.id;
        notice = "Updated selected camera keyframe.";
    }

    private void moveSelectedKeyframe(long amount) {
        ApexEditProject.CameraKeyframe key = selectedKeyframe();
        if (key == null) return;
        mutate(() -> key.timeMillis = snapOn ? project.snap(key.timeMillis + amount)
                : Math.max(0L, key.timeMillis + amount));
        sortProjectByKeyframes();
    }

    private void sortProjectByKeyframes() {
        project.cameraKeyframes().sort(Comparator.comparingLong(k -> k.timeMillis));
    }

    private void adjustVisual(String property, float amount) {
        mutate(() -> {
            ApexEditProject.VisualSettings v = project.visual();
            switch (property) {
                case "brightness" -> v.brightness = clamp(v.brightness + amount, 0, 2);
                case "contrast" -> v.contrast = clamp(v.contrast + amount, 0, 2);
                case "saturation" -> v.saturation = clamp(v.saturation + amount, 0, 2);
                case "exposure" -> v.exposure = clamp(v.exposure + amount, -2, 2);
                case "temperature" -> v.temperature = clamp(v.temperature + amount, -1, 1);
                case "vignette" -> v.vignette = clamp(v.vignette + amount, 0, 1);
                case "sharpness" -> v.sharpness = clamp(v.sharpness + amount, 0, 1);
                default -> { }
            }
        });
    }

    private void addTitle() {
        ApexEditProject.TextOverlay overlay = project.addTextOverlay(playheadMillis);
        selectedTextId = overlay.id;
        persistProject();
        notice = "Title overlay added.";
    }

    private void editTitle() {
        ApexEditProject.TextOverlay overlay = selectedOverlay();
        if (overlay == null) return;
        textEditMode = true;
        textBuffer = overlay.text;
    }

    private void commitTitle() {
        ApexEditProject.TextOverlay overlay = selectedOverlay();
        if (overlay != null) {
            mutate(() -> overlay.text = textBuffer.isBlank() ? " " : textBuffer);
        }
        textEditMode = false;
    }

    private void adjustAudioTrim(boolean start) {
        ApexEditProject.AudioTrack audio = selectedAudio();
        if (audio == null) return;
        mutate(() -> {
            long sourceNow = audio.sourceInMillis + Math.max(0L, playheadMillis - audio.timelineStartMillis);
            if (start) {
                audio.sourceInMillis = Math.min(audio.sourceOutMillis - 1L, sourceNow);
                audio.timelineStartMillis = playheadMillis;
            } else {
                audio.sourceOutMillis = Math.max(audio.sourceInMillis + 1L,
                        Math.min(audio.sourceOutMillis, sourceNow));
            }
        });
        audioPreview.stop(audio.id);
    }

    private void selectTimelineAt(double mouseX, double mouseY, int x, int y, int w) {
        double scale = project.pixelsPerSecond() / 1000.0;
        int trackX = x + 12;
        long target = Math.max(0L, scrollMillis + Math.round((mouseX - trackX) / scale));
        if (mouseY >= y + 43 && mouseY < y + 56) {
            ApexEditProject.CameraKeyframe closest = null;
            long closestDelta = Long.MAX_VALUE;
            for (ApexEditProject.CameraKeyframe key : project.cameraKeyframes()) {
                long d = Math.abs(key.timeMillis - target);
                if (d < closestDelta && d < Math.max(80L, (long) (14.0 / scale))) {
                    closest = key; closestDelta = d;
                }
            }
            if (closest != null) {
                project.checkpoint();
                selectedKeyframeId = closest.id;
                draggingKeyframeId = closest.id;
                camera.setPose(closest.x, closest.y, closest.z, closest.yaw,
                        closest.pitch, closest.roll, closest.fov);
                return;
            }
        }
        if (mouseY >= y + 60 && mouseY < y + 119) {
            int track = Math.max(0, Math.min(2, (int) ((mouseY - (y + 60)) / 21.0)));
            ApexEditProject.VideoClip hit = null;
            for (ApexEditProject.VideoClip clip : project.videoClips()) {
                if (clip.track == track && target >= clip.timelineStartMillis
                        && target < clip.timelineEndMillis()) { hit = clip; break; }
            }
            if (hit != null) {
                selectedClipId = hit.id;
                seek(target);
                return;
            }
        }
        if (mouseY >= y + 123 && mouseY < y + 139) {
            for (ApexEditProject.AudioTrack audio : project.audioTracks()) {
                if (target >= audio.timelineStartMillis && target < audio.timelineEndMillis()) {
                    selectedAudioId = audio.id;
                    seek(target);
                    return;
                }
            }
        }
        seek(target);
        timelineDragging = true;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT || project == null) {
            return super.mouseClicked(event, doubleClick);
        }
        double mx = event.x(), my = event.y();
        int timelineTop = height - 184;
        int rightWidth = Math.max(205, Math.min(236, width / 5));
        int right = width - rightWidth - 18;
        int centerX = 184;
        int centerRight = right - 10;
        int centerWidth = centerRight - centerX;

        if (inside(mx, my, width - 78, 17, 58, 24)) { saveProject(); audioPreview.close(); Minecraft.getInstance().setScreen(parent); return true; }
        if (inside(mx, my, width - 154, 17, 68, 24)) { saveProject(); return true; }
        if (inside(mx, my, width - 230, 17, 68, 24)) { if (project.canRedo()) mutateNoCheckpoint(project::redo); return true; }
        if (inside(mx, my, width - 306, 17, 68, 24)) { if (project.canUndo()) mutateNoCheckpoint(project::undo); return true; }

        if (inside(mx, my, 26, 314, 140, 23)) {
            gamePlaying = !gamePlaying; lastClockNanos = System.nanoTime(); return true;
        }
        if (inside(mx, my, 26, 342, 140, 23)) {
            cameraPlaying = !cameraPlaying; lastClockNanos = System.nanoTime();
            if (cameraPlaying) { cameraTimeMillis = playheadMillis; applyCinematicCamera(); }
            return true;
        }
        if (inside(mx, my, 26, 370, 140, 23)) { seek(playheadMillis - 1000L); return true; }
        if (inside(mx, my, 26, 398, 140, 23)) { seek(playheadMillis + 1000L); return true; }

        if (inside(mx, my, right + 9, 72, rightWidth - 18, 24)) {
            int tabW = (rightWidth - 20) / 5;
            int index = Math.max(0, Math.min(4, (int) ((mx - (right + 9)) / tabW)));
            activePanel = switch (index) { case 1 -> "CLIPS"; case 2 -> "COLOR"; case 3 -> "TEXT"; case 4 -> "AUDIO"; default -> "CAMERA"; };
            return true;
        }

        if (inside(mx, my, right, 106, rightWidth, timelineTop - 116)) {
            double localY = my - 106;
            switch (activePanel) {
                case "CAMERA" -> handleCameraPanel(mx, localY, right, rightWidth);
                case "CLIPS" -> handleClipPanel(mx, localY, right, rightWidth);
                case "COLOR" -> handleColorPanel(mx, localY, right, rightWidth);
                case "TEXT" -> handleTextPanel(mx, localY, right, rightWidth);
                case "AUDIO" -> handleAudioPanel(mx, localY, right, rightWidth);
                default -> { }
            }
            return true;
        }

        int centerW = centerRight - centerX;
        if (inside(mx, my, centerX + 12, timelineTop + 4, centerW - 236, 20)) return false;
        if (inside(mx, my, centerX + centerW - 224, timelineTop + 4, 48, 20)) {
            project.setPixelsPerSecond(project.pixelsPerSecond() / 1.25); persistProject(); return true;
        }
        if (inside(mx, my, centerX + centerW - 172, timelineTop + 4, 48, 20)) {
            project.setPixelsPerSecond(project.pixelsPerSecond() * 1.25); persistProject(); return true;
        }
        if (inside(mx, my, centerX + centerW - 118, timelineTop + 4, 48, 20)) {
            snapOn = !snapOn; project.setSnapping(snapOn); persistProject(); return true;
        }
        if (inside(mx, my, centerX + centerW - 64, timelineTop + 4, 54, 20)) {
            timeEntryMode = true; timeBuffer = formatTime(playheadMillis); return true;
        }
        if (inside(mx, my, centerX + 12, timelineTop + 146, 72, 21)) {
            gamePlaying = !gamePlaying; lastClockNanos = System.nanoTime(); return true;
        }
        if (inside(mx, my, centerX + 90, timelineTop + 146, 72, 21)) {
            cameraPlaying = !cameraPlaying; lastClockNanos = System.nanoTime();
            if (cameraPlaying) { cameraTimeMillis = playheadMillis; applyCinematicCamera(); }
            return true;
        }
        if (inside(mx, my, centerX + 168, timelineTop + 146, 64, 21)) { seek(playheadMillis - 1000L); return true; }
        if (inside(mx, my, centerX + 238, timelineTop + 146, 64, 21)) { seek(playheadMillis + 1000L); return true; }
        if (inside(mx, my, centerX + 308, timelineTop + 146, 64, 21)) {
            playbackSpeed = playbackSpeed >= 4.0 ? 0.25 : playbackSpeed * 2.0; return true;
        }

        if (inside(mx, my, centerX + 12, timelineTop + 29, centerW - 24, 110)) {
            timelineDragging = true;
            selectTimelineAt(mx, my, centerX, timelineTop, centerW);
            return true;
        }
        if (inside(mx, my, centerX + 9, 94, centerW - 18, timelineTop - 122)) {
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    private void mutateNoCheckpoint(java.util.function.BooleanSupplier action) {
        if (action.getAsBoolean()) {
            try { project.save(); refreshPreview(true); }
            catch (IOException failure) { error = messageOf(failure); }
        }
    }

    private void handleCameraPanel(double mx, double y, int x, int w) {
        int row = (int) ((y - 42) / 26.0);
        switch (row) {
            case 2 -> addKeyframe();
            case 3 -> updateSelectedKeyframe();
            case 4 -> {
                ApexEditProject.CameraKeyframe key = selectedKeyframe();
                if (key != null) { mutate(() -> project.cameraKeyframes().remove(key)); selectedKeyframeId = -1; }
            }
            case 5 -> {
                ApexEditProject.CameraKeyframe copy = project.duplicateKeyframe(selectedKeyframe());
                if (copy != null) { selectedKeyframeId = copy.id; persistProject(); }
            }
            case 6 -> {
                ApexEditProject.CameraKeyframe key = selectedKeyframe();
                if (key != null) mutate(() -> key.interpolation = key.interpolation.next());
            }
            case 7 -> moveSelectedKeyframe(-100L);
            case 8 -> moveSelectedKeyframe(100L);
            case 9 -> {
                ApexEditProject.CameraKeyframe key = selectedKeyframe();
                if (key != null) mutate(() -> {
                    key.interpolation = ApexEditProject.Interpolation.CUSTOM;
                    key.curveX1 = Math.max(0.05, Math.min(0.45, key.curveX1 - 0.05));
                    key.curveY1 = Math.max(0.0, Math.min(0.8, key.curveY1 + 0.05));
                    key.curveX2 = Math.max(0.55, Math.min(0.95, key.curveX2 + 0.05));
                    key.curveY2 = Math.max(0.2, Math.min(1.0, key.curveY2 - 0.05));
                });
            }
            case 10 -> camera.adjustFov(-5.0f);
            case 11 -> camera.adjustFov(5.0f);
            default -> { }
        }
    }

    private void handleClipPanel(double mx, double y, int x, int w) {
        ApexEditProject.VideoClip clip = selectedClip();
        if (clip == null) return;
        int row = (int) ((y - 16) / 26.0);
        long clipOffset = playheadMillis - clip.timelineStartMillis;
        boolean playheadInsideClip = clipOffset >= 0L && clipOffset <= clip.durationMillis();
        long sourceNow = clip.sourceInMillis
                + Math.max(0L, Math.min(clip.durationMillis(), clipOffset));
        switch (row) {
            case 1 -> {
                if (!playheadInsideClip) notice = "Place the playhead inside the selected clip to trim its start.";
                else if (sourceNow < clip.sourceOutMillis) mutate(() -> {
                    clip.sourceInMillis = Math.max(0L, sourceNow);
                    clip.timelineStartMillis = playheadMillis;
                });
            }
            case 2 -> {
                if (!playheadInsideClip) notice = "Place the playhead inside the selected clip to trim its end.";
                else if (sourceNow > clip.sourceInMillis && sourceNow <= clip.sourceOutMillis)
                    mutate(() -> clip.sourceOutMillis = sourceNow);
            }
            case 3 -> {
                ApexEditProject.VideoClip second = project.splitVideoClip(clip, playheadMillis);
                if (second != null) { selectedClipId = second.id; persistProject(); }
            }
            case 4 -> {
                ApexEditProject.VideoClip copy = project.duplicateVideoClip(clip);
                if (copy != null) { selectedClipId = copy.id; persistProject(); }
            }
            case 5 -> moveClip(clip, -1);
            case 6 -> moveClip(clip, 1);
            case 7 -> {
                if (clip.track > 0) mutate(() -> clip.track--);
            }
            case 8 -> {
                if (clip.track < 2) mutate(() -> clip.track++);
            }
            case 9 -> {
                if (project.combineWithNext(clip)) persistProject();
                else notice = "Combine requires adjacent clips from the same source and track.";
            }
            case 10 -> {
                mutate(() -> project.videoClips().remove(clip));
                selectedClipId = -1;
            }
            case 13 -> {
                snapOn = !snapOn;
                project.setSnapping(snapOn);
                saveProject();
            }
            default -> { }
        }
    }

    private void moveClip(ApexEditProject.VideoClip clip, int direction) {
        List<ApexEditProject.VideoClip> sameTrack = new ArrayList<>();
        for (ApexEditProject.VideoClip item : project.videoClips()) if (item.track == clip.track) sameTrack.add(item);
        sameTrack.sort(Comparator.comparingLong(c -> c.timelineStartMillis));
        int index = sameTrack.indexOf(clip);
        int other = index + direction;
        if (index < 0 || other < 0 || other >= sameTrack.size()) return;
        ApexEditProject.VideoClip adjacent = sameTrack.get(other);
        mutate(() -> {
            long temp = clip.timelineStartMillis;
            clip.timelineStartMillis = adjacent.timelineStartMillis;
            adjacent.timelineStartMillis = temp;
        });
    }

    private void handleColorPanel(double mx, double y, int x, int w) {
        int row = (int) ((y - 42) / 29.0);
        String[] props = {"brightness", "contrast", "saturation", "exposure",
                "temperature", "vignette", "sharpness"};
        if (y >= 42 && y < 228 && row >= 0 && row < props.length) {
            float step = row == 3 || row == 4 ? 0.1f : 0.05f;
            adjustVisual(props[row], mx < x + 55 ? -step : step);
        } else if (y >= 230 && y < 260) {
            String[] ratios = {"ORIGINAL", "16:9", "9:16", "1:1", "4:3"};
            mutate(() -> {
                String current = project.visual().aspectRatio;
                int index = 0;
                for (int i = 0; i < ratios.length; i++) if (ratios[i].equals(current)) index = i;
                project.visual().aspectRatio = ratios[(index + 1) % ratios.length];
            });
        } else if (y >= 260 && y < 290) camera.adjustFov(-5.0f);
        else if (y >= 290 && y < 320) camera.adjustFov(5.0f);
    }

    private void handleTextPanel(double mx, double y, int x, int w) {
        ApexEditProject.TextOverlay overlay = selectedOverlay();
        int row = (int) ((y - 23) / 26.0);
        if (row == 1) addTitle();
        else if (overlay == null) return;
        else switch (row) {
            case 2 -> editTitle();
            case 3 -> mutate(() -> overlay.x = Math.max(0.05, overlay.x - 0.05));
            case 4 -> mutate(() -> overlay.x = Math.min(0.95, overlay.x + 0.05));
            case 5 -> mutate(() -> overlay.y = Math.max(0.05, overlay.y - 0.05));
            case 6 -> mutate(() -> overlay.y = Math.min(0.95, overlay.y + 0.05));
            case 7 -> mutate(() -> overlay.color = switch (overlay.color) {
                case 0xFFFFFFFF -> 0xFFFF5968;
                case 0xFFFF5968 -> 0xFF62C7FF;
                case 0xFF62C7FF -> 0xFFFFD76A;
                default -> 0xFFFFFFFF;
            });
            case 8 -> mutate(() -> overlay.animation = ApexEditProject.TextAnimation.values()[
                    (overlay.animation.ordinal() + 1) % ApexEditProject.TextAnimation.values().length]);
            case 9 -> mutate(() -> overlay.watermark = !overlay.watermark);
            case 10 -> { mutate(() -> project.textOverlays().remove(overlay)); selectedTextId = -1; }
            default -> { }
        }
    }

    private void handleAudioPanel(double mx, double y, int x, int w) {
        ApexEditProject.AudioTrack audio = selectedAudio();
        int row = (int) ((y - 42) / 26.0);
        if (row == 1) { beginAudioImport(); return; }
        if (audio == null) return;
        switch (row) {
            case 2 -> adjustAudioTrim(true);
            case 3 -> adjustAudioTrim(false);
            case 4 -> mutate(() -> audio.timelineStartMillis = Math.max(0L, audio.timelineStartMillis - 100L));
            case 5 -> mutate(() -> audio.timelineStartMillis += 100L);
            case 6 -> mutate(() -> audio.volume = Math.max(0.0f, audio.volume - 0.1f));
            case 7 -> mutate(() -> audio.volume = Math.min(1.0f, audio.volume + 0.1f));
            case 8 -> mutate(() -> audio.muted = !audio.muted);
            case 9 -> {
                mutate(() -> project.audioTracks().remove(audio));
                audioPreview.stop(audio.id);
                selectedAudioId = -1;
            }
            default -> { }
        }
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) return super.mouseDragged(event, dx, dy);
        if (draggingKeyframeId >= 0 && project != null) {
            ApexEditProject.CameraKeyframe key = project.findKeyframe(draggingKeyframeId);
            if (key != null) {
                double scale = project.pixelsPerSecond() / 1000.0;
                long target = Math.max(0L, scrollMillis + Math.round((event.x() - 184 - 12) / scale));
                key.timeMillis = snapOn ? project.snap(target) : target;
                sortProjectByKeyframes();
            }
            return true;
        }
        int timelineTop = height - 184;
        int rightWidth = Math.max(205, Math.min(236, width / 5));
        int right = width - rightWidth - 18;
        int centerX = 184;
        int centerW = right - centerX - 10;
        if (timelineDragging) {
            selectTimelineAt(event.x(), event.y(), centerX, timelineTop, centerW);
            return true;
        }
        if (inside(event.x(), event.y(), centerX + 9, 94, centerW - 18, timelineTop - 122)) {
            camera.look(dx, dy);
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            timelineDragging = false;
            if (draggingKeyframeId >= 0 && project != null) {
                try { project.save(); } catch (IOException failure) { error = messageOf(failure); }
            }
            draggingKeyframeId = -1;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (project == null) return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
        int timelineTop = height - 184;
        if (mouseY >= timelineTop && mouseX > 175 && mouseX < width - 245) {
            if (horizontalAmount != 0.0) {
                long step = Math.max(250L, Math.round(1000.0 * 5.0
                        / project.pixelsPerSecond()));
                scrollMillis = Math.max(0L, scrollMillis
                        + (horizontalAmount > 0 ? -step : step));
            } else {
                project.setPixelsPerSecond(project.pixelsPerSecond()
                        * (verticalAmount > 0 ? 1.12 : 0.89));
                persistProject();
            }
            return true;
        }
        if (mouseY >= 90 && mouseY < timelineTop) {
            camera.dolly((float) verticalAmount * 0.8f, previewBlocks);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (textEditMode) {
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) { commitTitle(); return true; }
            if (key == GLFW.GLFW_KEY_ESCAPE) { textEditMode = false; return true; }
            if (key == GLFW.GLFW_KEY_BACKSPACE && !textBuffer.isEmpty()) {
                textBuffer = textBuffer.substring(0, textBuffer.length() - 1); return true;
            }
            return true;
        }
        if (timeEntryMode) {
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                seek(parseTime(timeBuffer)); timeEntryMode = false; return true;
            }
            if (key == GLFW.GLFW_KEY_ESCAPE) { timeEntryMode = false; return true; }
            if (key == GLFW.GLFW_KEY_BACKSPACE && !timeBuffer.isEmpty()) {
                timeBuffer = timeBuffer.substring(0, timeBuffer.length() - 1); return true;
            }
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            saveProject(); audioPreview.close(); Minecraft.getInstance().setScreen(parent); return true;
        }
        if (event.hasControlDown() && key == GLFW.GLFW_KEY_Z) { mutateNoCheckpoint(project::undo); return true; }
        if (event.hasControlDown() && (key == GLFW.GLFW_KEY_Y || (event.hasShiftDown() && key == GLFW.GLFW_KEY_Z))) {
            mutateNoCheckpoint(project::redo); return true;
        }
        if (key == GLFW.GLFW_KEY_SPACE) { gamePlaying = !gamePlaying; lastClockNanos = System.nanoTime(); return true; }
        if (key == GLFW.GLFW_KEY_C) { cameraPlaying = !cameraPlaying; lastClockNanos = System.nanoTime(); return true; }
        if (key == GLFW.GLFW_KEY_LEFT) { seek(playheadMillis - (event.hasShiftDown() ? 5000L : 1000L)); return true; }
        if (key == GLFW.GLFW_KEY_RIGHT) { seek(playheadMillis + (event.hasShiftDown() ? 5000L : 1000L)); return true; }
        if (key == GLFW.GLFW_KEY_A || key == GLFW.GLFW_KEY_D
                || key == GLFW.GLFW_KEY_W || key == GLFW.GLFW_KEY_S
                || key == GLFW.GLFW_KEY_Q || key == GLFW.GLFW_KEY_E
                || key == GLFW.GLFW_KEY_EQUAL || key == GLFW.GLFW_KEY_MINUS) {
            float d = 0.05f;
            switch (key) {
                case GLFW.GLFW_KEY_W -> camera.moveLocal(1, 0, 0, d, previewBlocks);
                case GLFW.GLFW_KEY_S -> camera.moveLocal(-1, 0, 0, d, previewBlocks);
                case GLFW.GLFW_KEY_A -> camera.moveLocal(0, -1, 0, d, previewBlocks);
                case GLFW.GLFW_KEY_D -> camera.moveLocal(0, 1, 0, d, previewBlocks);
                case GLFW.GLFW_KEY_Q -> camera.roll(-3.0f);
                case GLFW.GLFW_KEY_E -> camera.roll(3.0f);
                case GLFW.GLFW_KEY_EQUAL -> camera.adjustFov(-3.0f);
                case GLFW.GLFW_KEY_MINUS -> camera.adjustFov(3.0f);
                default -> { }
            }
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        String value = event.codepointAsString();
        if (value == null || value.isEmpty()) return super.charTyped(event);
        if (textEditMode) {
            if (textBuffer.length() < 64 && value.codePoints().noneMatch(Character::isISOControl)) textBuffer += value;
            return true;
        }
        if (timeEntryMode) {
            if (timeBuffer.length() < 12 && value.matches("[0-9:.]+")) timeBuffer += value;
            return true;
        }
        return super.charTyped(event);
    }

    private static long parseTime(String text) {
        try {
            String[] parts = text.split(":");
            double seconds = parts.length == 1 ? Double.parseDouble(parts[0])
                    : Integer.parseInt(parts[0]) * 60.0 + Double.parseDouble(parts[1]);
            return Math.max(0L, Math.round(seconds * 1000.0));
        } catch (RuntimeException ignored) { return 0L; }
    }

    private static double aspectRatio(String ratio) {
        return switch (ratio) {
            case "16:9" -> 16.0 / 9.0;
            case "9:16" -> 9.0 / 16.0;
            case "1:1" -> 1.0;
            case "4:3" -> 4.0 / 3.0;
            default -> 16.0 / 9.0;
        };
    }

    private static int clamp255(double value) { return Math.max(0, Math.min(255, (int) Math.round(value))); }
    private static float clamp(float v, float min, float max) { return Math.max(min, Math.min(max, v)); }

    private void drawPanel(GuiGraphics g, int left, int top, int right, int bottom) {
        g.fill(left, top, right, bottom, PANEL_ALT);
        g.fill(left, top, right, top + 1, BORDER);
        g.fill(left, bottom - 1, right, bottom, BORDER);
        g.fill(left, top, left + 1, bottom, BORDER);
        g.fill(right - 1, top, right, bottom, BORDER);
    }

    private void drawButton(GuiGraphics g, int x, int y, int w, int h, String text, boolean enabled) {
        g.fill(x, y, x + w, y + h, enabled ? 0xFF34232D : 0xFF202A36);
        g.fill(x, y, x + w, y + 1, enabled ? RED : BORDER);
        g.fill(x, y + h - 1, x + w, y + h, BORDER);
        int color = enabled ? TEXT : MUTED;
        g.drawString(font, truncate(text, w - 8), x + Math.max(4, (w - font.width(truncate(text, w - 8))) / 2),
                y + (h - 8) / 2, color, false);
    }

    private void centerText(GuiGraphics g, String text, int x, int y, int w, int color) {
        g.drawString(font, text, x + Math.max(0, (w - font.width(text)) / 2), y, color, false);
    }

    private static String truncate(String text, int maxWidth) {
        if (text == null) return "";
        Font font = Minecraft.getInstance().font;
        if (font.width(text) <= maxWidth) return text;
        return maxWidth <= 6 ? "" : font.plainSubstrByWidth(text, maxWidth - 5) + "…";
    }

    private static String formatTime(long millis) {
        long ms = Math.max(0L, millis);
        long seconds = ms / 1000L;
        return String.format(Locale.ROOT, "%d:%02d", seconds / 60L, seconds % 60L);
    }

    private static String number(double value) { return String.format(Locale.ROOT, "%.1f", value); }

    private static int blockColor(int stateId) {
        int hash = stateId * 0x45D9F3B;
        return 0xFF000000 | (86 + ((hash >>> 16) & 0x5F)) << 16
                | (88 + ((hash >>> 8) & 0x5F)) << 8 | (92 + (hash & 0x5F));
    }

    private static int shade(int color, int amount) {
        int r = Math.max(0, Math.min(255, ((color >>> 16) & 255) + amount));
        int g = Math.max(0, Math.min(255, ((color >>> 8) & 255) + amount));
        int b = Math.max(0, Math.min(255, (color & 255) + amount));
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    private static void fillPolygon(GuiGraphics g, float[][] points, int color,
                                    int clipLeft, int clipTop, int clipRight, int clipBottom) {
        float minY = Float.POSITIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
        for (float[] p : points) { minY = Math.min(minY, p[1]); maxY = Math.max(maxY, p[1]); }
        int first = Math.max(clipTop, (int) Math.floor(minY));
        int last = Math.min(clipBottom, (int) Math.ceil(maxY));
        float[] intersections = new float[points.length];
        for (int scanY = first; scanY < last; scanY++) {
            float sample = scanY + 0.5f;
            int count = 0;
            for (int i = 0; i < points.length; i++) {
                float[] a = points[i], b = points[(i + 1) % points.length];
                if ((a[1] <= sample && b[1] > sample) || (b[1] <= sample && a[1] > sample)) {
                    float t = (sample - a[1]) / (b[1] - a[1]);
                    intersections[count++] = a[0] + t * (b[0] - a[0]);
                }
            }
            java.util.Arrays.sort(intersections, 0, count);
            for (int i = 0; i + 1 < count; i += 2) {
                int l = Math.max(clipLeft, (int) Math.ceil(intersections[i] - 0.5f));
                int r = Math.min(clipRight, (int) Math.ceil(intersections[i + 1] - 0.5f));
                if (r > l) g.fill(l, scanY, r, scanY + 1, color);
            }
        }
    }

    private static boolean inside(double x, double y, int left, int top, int w, int h) {
        return x >= left && x <= left + w && y >= top && y <= top + h;
    }

    private static String messageOf(Throwable failure) {
        if (failure == null) return "Unknown error.";
        return failure.getMessage() == null ? failure.getClass().getSimpleName() : failure.getMessage();
    }

    private record Block(long key, int stateId, double depth) {}
    private record AudioImport(Path path, long durationMillis) {}

    private static final class AudioPreview {
        private final Map<Integer, javax.sound.sampled.Clip> open = new HashMap<>();
        private void tick(List<ApexEditProject.AudioTrack> tracks, long timelineMillis, boolean playing) {
            for (ApexEditProject.AudioTrack track : tracks) {
                long local = timelineMillis - track.timelineStartMillis;
                if (!playing || track.muted || local < 0 || local >= track.durationMillis()) {
                    stop(track.id);
                    continue;
                }
                try {
                    javax.sound.sampled.Clip clip = open.get(track.id);
                    if (clip == null || !clip.isOpen()) {
                        try (AudioInputStream stream = AudioSystem.getAudioInputStream(Path.of(track.file).toFile())) {
                            clip = AudioSystem.getClip();
                            clip.open(stream);
                            open.put(track.id, clip);
                        }
                    }
                    long sourceMs = track.sourceInMillis + local;
                    long targetMicros = sourceMs * 1000L;
                    if (Math.abs(clip.getMicrosecondPosition() - targetMicros) > 180_000L) {
                        clip.setMicrosecondPosition(Math.min(targetMicros, clip.getMicrosecondLength()));
                    }
                    if (clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                        FloatControl gain = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
                        float db = track.volume <= 0.001f ? gain.getMinimum()
                                : (float) (20.0 * Math.log10(track.volume));
                        gain.setValue(Math.max(gain.getMinimum(), Math.min(gain.getMaximum(), db)));
                    }
                    if (!clip.isRunning()) clip.start();
                } catch (Exception ignored) {
                    stop(track.id);
                }
            }
        }
        private void stop(int id) {
            javax.sound.sampled.Clip clip = open.get(id);
            if (clip != null && clip.isRunning()) clip.stop();
        }
        private void close() {
            for (javax.sound.sampled.Clip clip : open.values()) {
                try { clip.stop(); clip.close(); } catch (RuntimeException ignored) { }
            }
            open.clear();
        }
    }

    @Override
    public void onClose() {
        saveProject();
        audioPreview.close();
        Minecraft.getInstance().setScreen(parent);
    }
}