package com.apex.client.gui;

import com.apex.client.rehearse.ReplayCamera;
import com.apex.client.rehearse.ReplayDocument;
import com.apex.client.rehearse.ReplayFileReader;
import com.apex.client.rehearse.ReplayLibrary;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.awt.Desktop;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/**
 * Apex Rehearse library and reconstructed replay preview.
 *
 * The preview uses only APXR snapshots and never swaps or mutates Minecraft's
 * live ClientLevel or the player's entity. Its detached camera is a render-space
 * camera over the reconstructed voxel/entity model.
 */
public final class ApexRehearseScreen extends Screen {
    private static final int PANEL = 0xE90C111A;
    private static final int PANEL_ALT = 0xD2141C28;
    private static final int BORDER = 0xFF303B4D;
    private static final int TEXT = 0xFFF1F4F8;
    private static final int MUTED = 0xFF9AA8B8;
    private static final int RED = 0xFFE53948;
    private static final int RED_DARK = 0xFF8F1C2A;
    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("MMM d, yyyy  HH:mm").withZone(ZoneId.systemDefault());

    private final Screen parent;
    private final ReplayCamera camera = new ReplayCamera();
    private CompletableFuture<List<ReplayLibrary.Entry>> scanFuture;
    private CompletableFuture<ReplayDocument> loadFuture;
    private List<ReplayLibrary.Entry> entries = List.of();
    private ReplayLibrary.Entry selectedEntry;
    private ReplayDocument document;
    private String error = "";
    private String notice = "APXR library · select a recording to preview";
    private String search = "";
    private boolean searchMode;
    private boolean renameMode;
    private String renameBuffer = "";
    private boolean confirmDelete;
    private int sortMode;
    private int listScroll;
    private boolean previewDragging;
    private boolean timelineDragging;
    private long currentTimeMillis;
    private long lastClockNanos;
    private boolean playing;
    private double playbackSpeed = 1.0;
    private int eventCursor;
    private Map<Long, Integer> worldBlocks = new HashMap<>();
    private ReplayDocument.ReplayFrame currentFrame;

    public ApexRehearseScreen(Screen parent) {
        super(Component.literal("Apex Rehearse"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        refreshLibrary();
    }

    private void refreshLibrary() {
        scanFuture = CompletableFuture.supplyAsync(() -> {
            try {
                return ReplayLibrary.scan();
            } catch (IOException error) {
                throw new CompletionException(error);
            }
        });
    }

    private void acceptLibraryScan() {
        if (scanFuture == null || !scanFuture.isDone()) return;
        try {
            entries = scanFuture.join();
            error = "";
        } catch (CompletionException failure) {
            error = messageOf(failure.getCause());
            entries = List.of();
        }
        scanFuture = null;
        if (selectedEntry != null) {
            for (ReplayLibrary.Entry entry : entries) {
                if (entry.file().equals(selectedEntry.file())) {
                    selectedEntry = entry;
                    return;
                }
            }
            selectedEntry = null;
            closeDocument();
        }
    }

    private void loadEntry(ReplayLibrary.Entry entry) {
        if (entry == null || entry.status() == ReplayLibrary.Status.CORRUPT
                || entry.status() == ReplayLibrary.Status.INCOMPLETE) {
            notice = entry == null ? "Select a replay first." : entry.detail();
            return;
        }
        selectedEntry = entry;
        document = null;
        currentFrame = null;
        worldBlocks.clear();
        eventCursor = 0;
        currentTimeMillis = 0L;
        playing = false;
        error = "";
        camera.reset(null);
        notice = "Reading " + entry.title() + "…";
        loadFuture = CompletableFuture.supplyAsync(() -> {
            try {
                return ReplayFileReader.load(entry.file());
            } catch (IOException failure) {
                throw new CompletionException(failure);
            }
        });
    }

    private void acceptLoadedReplay() {
        if (loadFuture == null || !loadFuture.isDone()) return;
        try {
            document = loadFuture.join();
            if (!document.frames().isEmpty()) {
                currentFrame = document.frameAt(0L);
                camera.reset(currentFrame.camera());
            }
            rebuildWorld(0L);
            notice = "Loaded · APXR v" + document.formatVersion()
                    + " · " + document.loadedFrameCount() + " frames";
            error = "";
        } catch (CompletionException failure) {
            document = null;
            error = messageOf(failure.getCause());
            notice = "Replay could not be opened.";
        }
        loadFuture = null;
    }

    private void closeDocument() {
        playing = false;
        document = null;
        currentFrame = null;
        worldBlocks.clear();
        eventCursor = 0;
        currentTimeMillis = 0L;
        loadFuture = null;
    }

    private void rebuildWorld(long timeMillis) {
        if (document == null) return;
        worldBlocks = document.buildWorldAt(timeMillis);
        eventCursor = 0;
        List<ReplayDocument.WorldEvent> events = document.worldEvents();
        while (eventCursor < events.size() && events.get(eventCursor).timeMillis() <= timeMillis) {
            eventCursor++;
        }
        currentFrame = document.frameAt(timeMillis);
    }

    private void applyWorldEventsUntil(long timeMillis) {
        if (document == null) return;
        List<ReplayDocument.WorldEvent> events = document.worldEvents();
        while (eventCursor < events.size()) {
            ReplayDocument.WorldEvent event = events.get(eventCursor);
            if (event.timeMillis() > timeMillis) break;
            applyWorldEvent(event);
            eventCursor++;
        }
        currentFrame = document.frameAt(timeMillis);
    }

    private void applyWorldEvent(ReplayDocument.WorldEvent event) {
        if (event instanceof ReplayDocument.ChunkSnapshot chunk) {
            int index = 0;
            for (int y = chunk.minY(); y < chunk.maxY(); y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        int stateId = chunk.stateIds()[index++];
                        long key = ReplayDocument.packBlockPos(
                                (chunk.chunkX() << 4) + x, y, (chunk.chunkZ() << 4) + z);
                        if (stateId == 0) worldBlocks.remove(key);
                        else if (worldBlocks.containsKey(key)
                                || worldBlocks.size() < ReplayDocument.MAX_RECONSTRUCTED_BLOCKS) {
                            worldBlocks.put(key, stateId);
                        }
                    }
                }
            }
        } else if (event instanceof ReplayDocument.BlockChange change) {
            long key = ReplayDocument.packBlockPos(change.x(), change.y(), change.z());
            if (change.newStateId() == 0) worldBlocks.remove(key);
            else if (worldBlocks.containsKey(key)
                    || worldBlocks.size() < ReplayDocument.MAX_RECONSTRUCTED_BLOCKS) {
                worldBlocks.put(key, change.newStateId());
            }
        }
    }

    private void seek(long timeMillis) {
        if (document == null) return;
        long target = Math.max(0L, Math.min(document.durationMillis(), timeMillis));
        if (target < currentTimeMillis) {
            currentTimeMillis = target;
            rebuildWorld(target);
        } else {
            currentTimeMillis = target;
            applyWorldEventsUntil(target);
        }
        lastClockNanos = System.nanoTime();
    }

    private void advancePlayback() {
        long now = System.nanoTime();
        if (lastClockNanos == 0L) lastClockNanos = now;
        double delta = Math.max(0.0, Math.min(0.1,
                (now - lastClockNanos) / 1_000_000_000.0));
        lastClockNanos = now;
        if (!playing || document == null) return;
        long next = currentTimeMillis + Math.round(delta * 1000.0 * playbackSpeed);
        if (next >= document.durationMillis()) {
            playing = false;
            next = document.durationMillis();
        }
        currentTimeMillis = next;
        applyWorldEventsUntil(next);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, width, height, 0xF006090F);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        acceptLibraryScan();
        acceptLoadedReplay();
        advancePlayback();

        g.fill(10, 10, width - 10, height - 10, PANEL);
        g.fill(10, 10, width - 10, 48, 0xFF111823);
        g.fill(10, 47, width - 10, 49, RED_DARK);
        g.drawString(font, "APEX", 24, 19, RED, false);
        g.drawString(font, "REHEARSE  /  REPLAY STUDIO", 72, 19, TEXT, false);
        g.drawString(font, "WORLD DATA · DETACHED CAMERA · LOCAL APXR", 24, 34, MUTED, false);

        int closeX = width - 82;
        drawButton(g, closeX, 17, 58, 23, "CLOSE", false);
        drawButton(g, closeX - 94, 17, 86, 23, "OPEN FOLDER", false);
        drawButton(g, closeX - 188, 17, 86, 23, "REFRESH", false);
        drawButton(g, closeX - 282, 17, 86, 23, "EDIT STUDIO", document != null);

        int left = 20;
        int top = 61;
        int leftW = Math.max(170, Math.min(208, width / 5));
        int panelBottom = height - 105;
        drawPanel(g, left, top, left + leftW, panelBottom);
        g.drawString(font, "REPLAY LIBRARY", left + 12, top + 11, TEXT, false);
        g.drawString(font, "Search: " + (search.isEmpty() ? "/" : search), left + 12,
                top + 29, searchMode ? RED : MUTED, false);
        String[] sorts = {"NEWEST", "OLDEST", "NAME", "DURATION"};
        drawButton(g, left + leftW - 83, top + 8, 72, 22, sorts[sortMode], false);

        List<ReplayLibrary.Entry> visibleEntries = filteredEntries();
        int listTop = top + 49;
        int rowH = 42;
        int visibleRows = Math.max(1, (panelBottom - listTop - 10) / rowH);
        listScroll = Math.max(0, Math.min(listScroll, Math.max(0, visibleEntries.size() - visibleRows)));
        if (visibleEntries.isEmpty()) {
            g.drawString(font, scanFuture != null ? "Scanning…" : "No APXR recordings",
                    left + 12, listTop + 14, MUTED, false);
        } else {
            for (int i = 0; i < Math.min(visibleRows, visibleEntries.size() - listScroll); i++) {
                ReplayLibrary.Entry entry = visibleEntries.get(listScroll + i);
                int y = listTop + i * rowH;
                boolean selected = selectedEntry != null
                        && selectedEntry.file().equals(entry.file());
                int background = selected ? 0xFF39212A : 0xFF171F2B;
                g.fill(left + 7, y, left + leftW - 7, y + rowH - 3, background);
                if (selected) g.fill(left + 7, y + 4, left + 10, y + rowH - 7, RED);
                String title = truncate(entry.title(), leftW - 30);
                g.drawString(font, title, left + 15, y + 6,
                        selected ? TEXT : 0xFFD9E0E9, false);
                String detail = entry.durationMillis() > 0
                        ? formatTime(entry.durationMillis()) + " · " + formatBytes(entry.fileSize())
                        : entry.status().name() + " · " + formatBytes(entry.fileSize());
                g.drawString(font, truncate(detail, leftW - 30), left + 15, y + 22,
                        entry.status() == ReplayLibrary.Status.CORRUPT
                                || entry.status() == ReplayLibrary.Status.INCOMPLETE ? 0xFFFF9D78 : MUTED,
                        false);
            }
        }
        g.drawString(font, entries.size() + " RECORDINGS", left + 12, panelBottom + 9, MUTED, false);

        int rightW = Math.max(172, Math.min(208, width / 5));
        int right = width - rightW - 20;
        int previewX = left + leftW + 10;
        int previewRight = right - 10;
        int previewTop = top;
        int timelineTop = height - 94;
        drawPanel(g, previewX, previewTop, previewRight, timelineTop - 8);
        g.drawString(font, "REPLAY VIEWPORT", previewX + 12, previewTop + 11, TEXT, false);
        if (document == null) {
            String text = loadFuture != null ? "DECODING APXR DATA…"
                    : selectedEntry == null ? "SELECT A RECORDING FROM THE LIBRARY"
                    : "NO REPLAY LOADED";
            centerText(g, text, previewX, previewTop + 70, previewRight - previewX, MUTED);
        } else {
            drawReplayViewport(g, previewX + 8, previewTop + 35,
                    previewRight - previewX - 16, timelineTop - previewTop - 51);
        }

        drawPanel(g, right, top, width - 20, panelBottom);
        drawProperties(g, right, top, rightW, panelBottom - top);

        drawPanel(g, previewX, timelineTop, previewRight, height - 20);
        drawTimeline(g, previewX, timelineTop, previewRight - previewX);

        if (!error.isBlank()) {
            g.fill(20, height - 48, width - 20, height - 22, 0xFF481D25);
            g.drawString(font, truncate(error, width - 55), 30, height - 39, 0xFFFFB3B3, false);
        } else {
            g.drawString(font, truncate(notice, width - 55), 24, height - 39, MUTED, false);
        }
        super.render(g, mouseX, mouseY, delta);
    }

    private void drawProperties(GuiGraphics g, int x, int y, int w, int h) {
        g.drawString(font, "CAMERA", x + 12, y + 11, TEXT, false);
        g.drawString(font, "X  " + number(camera.viewX(currentFrame))
                + "   Y  " + number(camera.viewY(currentFrame)),
                x + 12, y + 34, MUTED, false);
        g.drawString(font, "Z  " + number(camera.viewZ(currentFrame)), x + 12, y + 49, MUTED, false);
        g.drawString(font, "YAW  " + Math.round(camera.yaw())
                + "°   PITCH  " + Math.round(camera.pitch()) + "°",
                x + 12, y + 64, MUTED, false);
        g.drawString(font, "FOV  " + Math.round(camera.fov()) + "°",
                x + 12, y + 83, TEXT, false);
        g.drawString(font, "SPEED  " + String.format(Locale.ROOT, "%.1f", camera.moveSpeed()),
                x + 12, y + 98, MUTED, false);
        g.drawString(font, "SENS  " + String.format(Locale.ROOT, "%.2f", camera.sensitivity()),
                x + 12, y + 113, MUTED, false);
        g.drawString(font, "FOCUS  " + String.format(Locale.ROOT, "%.1f", camera.focusDistance()),
                x + 12, y + 148, MUTED, false);
        g.drawString(font, camera.thirdPerson() ? "THIRD PERSON ORBIT" : "FREE CAMERA",
                x + 12, y + 133, RED, false);
        drawButton(g, x + 10, y + 151, w - 20, 23, "RESET TO RECORDED CAMERA", false);
        drawButton(g, x + 10, y + 179, w - 20, 23, "TOGGLE CAMERA MODE", false);

        g.fill(x + 8, y + 211, x + w - 8, y + 212, BORDER);
        g.drawString(font, "CLIP", x + 12, y + 221, TEXT, false);
        drawButton(g, x + 10, y + 240, w - 20, 23,
                renameMode ? "SAVE NAME" : "RENAME  [N]", selectedEntry != null);
        drawButton(g, x + 10, y + 267, w - 20, 23,
                confirmDelete ? "CONFIRM DELETE" : "DELETE  [D]", selectedEntry != null);
        drawButton(g, x + 10, y + 294, w - 20, 23, "DUPLICATE  [CTRL+D]",
                selectedEntry != null);
        if (renameMode) {
            g.fill(x + 10, y + 321, x + w - 10, y + 344, 0xFF080D14);
            g.drawString(font, truncate(renameBuffer + "_", w - 30), x + 15, y + 329, TEXT, false);
        }
        g.drawString(font, "WASD  MOVE", x + 12, y + h - 68, MUTED, false);
        g.drawString(font, "SPACE  PLAY / PAUSE", x + 12, y + h - 53, MUTED, false);
        g.drawString(font, "DRAG  LOOK · Q/E  ROLL", x + 12, y + h - 38, MUTED, false);
    }

    private void drawTimeline(GuiGraphics g, int x, int y, int w) {
        if (document == null) {
            g.drawString(font, "TIMELINE  ·  SELECT A REPLAY TO SCRUB", x + 12, y + 9, MUTED, false);
            return;
        }
        String time = formatTime(currentTimeMillis) + " / " + formatTime(document.durationMillis());
        g.drawString(font, (playing ? "PLAYING" : "PAUSED") + "   ·   "
                + String.format(Locale.ROOT, "%.2fx", playbackSpeed) + "   ·   " + time,
                x + 12, y + 9, TEXT, false);
        int trackX = x + 15;
        int trackY = y + 38;
        int trackW = Math.max(1, w - 30);
        g.fill(trackX, trackY, trackX + trackW, trackY + 5, 0xFF303B4D);
        float progress = document.durationMillis() <= 0 ? 0.0f
                : currentTimeMillis / (float) document.durationMillis();
        int markerX = trackX + Math.round(trackW * Math.max(0.0f, Math.min(1.0f, progress)));
        g.fill(trackX, trackY, markerX, trackY + 5, RED);
        g.fill(markerX - 2, trackY - 4, markerX + 3, trackY + 10, 0xFFFFE7EA);
        drawButton(g, trackX, y + 56, 74, 22, playing ? "PAUSE" : "PLAY", true);
        drawButton(g, trackX + 82, y + 56, 74, 22, "SPEED ×",
                true);
        drawButton(g, trackX + 164, y + 56, 74, 22, "STEP -1s", true);
        drawButton(g, trackX + 246, y + 56, 74, 22, "STEP +1s", true);
        if (document.droppedRecords() > 0) {
            g.drawString(font, "DROPPED RECORDS: " + document.droppedRecords(),
                    trackX + 335, y + 62, 0xFFFFB879, false);
        }
    }

    private void drawReplayViewport(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xFF080D14);
        g.fill(x, y + h - 1, x + w, y + h, 0xFF202C3B);
        if (document == null || currentFrame == null) return;

        List<BlockDraw> visible = new ArrayList<>();
        double cameraX = camera.viewX(currentFrame);
        double cameraY = camera.viewY(currentFrame);
        double cameraZ = camera.viewZ(currentFrame);
        double rangeSquared = 52.0 * 52.0;
        for (Map.Entry<Long, Integer> entry : worldBlocks.entrySet()) {
            long key = entry.getKey();
            double bx = ReplayDocument.unpackX(key) + 0.5;
            double by = ReplayDocument.unpackY(key) + 0.5;
            double bz = ReplayDocument.unpackZ(key) + 0.5;
            double dx = bx - cameraX;
            double dy = by - cameraY;
            double dz = bz - cameraZ;
            if (dx * dx + dy * dy + dz * dz > rangeSquared) continue;
            double depth = cameraDepth(dx, dy, dz);
            if (depth > 0.2) visible.add(new BlockDraw(key, entry.getValue(), depth));
        }
        visible.sort(Comparator.comparingDouble(BlockDraw::depth).reversed());
        if (visible.size() > 7000) visible = visible.subList(0, 7000);

        for (BlockDraw block : visible) {
            drawVoxel(g, x, y, w, h, block.key(), block.stateId());
        }

        ReplayDocument.EntityState player = currentFrame.player();
        drawEntityMarker(g, x, y, w, h, player, true);
        for (ReplayDocument.EntityState entity : currentFrame.entities()) {
            drawEntityMarker(g, x, y, w, h, entity, false);
        }

        g.fill(x + 8, y + 8, x + 264, y + 29, 0xA8000000);
        g.drawString(font, currentFrame.dimension() + "  ·  "
                + currentFrame.entities().size() + " ENTITIES  ·  "
                + worldBlocks.size() + " BLOCKS",
                x + 15, y + 15, 0xFFE5EAF0, false);
        g.fill(x + w - 160, y + 8, x + w - 8, y + 29, 0xA8000000);
        g.drawString(font, "CAMERA PREVIEW", x + w - 150, y + 15, RED, false);
        if (visible.isEmpty()) {
            g.drawString(font, "NO CAPTURED BLOCKS IN VIEW  ·  MOVE CAMERA WITH WASD",
                    x + 15, y + h - 20, MUTED, false);
        }
    }

    private void drawEntityMarker(GuiGraphics g, int x, int y, int w, int h,
                                  ReplayDocument.EntityState entity, boolean localPlayer) {
        float[] point = project(entity.x(), entity.y() + 0.9, entity.z(), x, y, w, h);
        if (point == null || point[0] < x || point[0] >= x + w
                || point[1] < y || point[1] >= y + h) return;
        int px = Math.round(point[0]);
        int py = Math.round(point[1]);
        int color = localPlayer ? 0xFFFF4856 : 0xFF70B9E8;
        g.fill(px - 4, py - 4, px + 5, py + 5, color);
        g.fill(px - 1, py - 8, px + 2, py + 9, 0xFF11151D);
        g.fill(px - 8, py - 1, px + 9, py + 2, 0xFF11151D);
        if (localPlayer) g.drawString(font, "PLAYER", px + 7, py - 3, TEXT, false);
    }

    private void drawVoxel(GuiGraphics g, int x, int y, int w, int h, long key, int stateId) {
        double bx = ReplayDocument.unpackX(key);
        double by = ReplayDocument.unpackY(key);
        double bz = ReplayDocument.unpackZ(key);
        float[][] v = new float[8][];
        double[][] corners = {
                {0,0,0},{1,0,0},{1,1,0},{0,1,0},
                {0,0,1},{1,0,1},{1,1,1},{0,1,1}
        };
        for (int i = 0; i < 8; i++) {
            v[i] = project(bx + corners[i][0], by + corners[i][1],
                    bz + corners[i][2], x, y, w, h);
            if (v[i] == null) return;
        }
        int base = blockColor(stateId);
        int[][] faces = {
                {3,2,6,7}, {0,1,2,3}, {1,5,6,2}, {4,7,6,5}, {0,4,5,1}, {0,3,7,4}
        };
        int[] shades = {0x00, -44, -28, -10, -58, -35};
        for (int i = 0; i < faces.length; i++) {
            int[] face = faces[i];
            float depth = (v[face[0]][2] + v[face[1]][2]
                    + v[face[2]][2] + v[face[3]][2]) * 0.25f;
            if (depth <= 0.2f) continue;
            int color = shade(base, shades[i]);
            float[][] poly = {
                    {v[face[0]][0], v[face[0]][1]},
                    {v[face[1]][0], v[face[1]][1]},
                    {v[face[2]][0], v[face[2]][1]},
                    {v[face[3]][0], v[face[3]][1]}
            };
            fillPolygon(g, poly, color, x, y, x + w, y + h);
        }
    }

    private float cameraDepth(double dx, double dy, double dz) {
        double yaw = Math.toRadians(camera.yaw());
        double pitch = Math.toRadians(camera.pitch());
        return (float) (-Math.sin(yaw) * Math.cos(pitch) * dx
                - Math.sin(pitch) * dy
                + Math.cos(yaw) * Math.cos(pitch) * dz);
    }

    private float[] project(double worldX, double worldY, double worldZ,
                            int x, int y, int w, int h) {
        double dx = worldX - camera.viewX(currentFrame);
        double dy = worldY - camera.viewY(currentFrame);
        double dz = worldZ - camera.viewZ(currentFrame);
        double yaw = Math.toRadians(camera.yaw());
        double pitch = Math.toRadians(camera.pitch());
        double cosYaw = Math.cos(yaw);
        double sinYaw = Math.sin(yaw);
        double cosPitch = Math.cos(pitch);
        double sinPitch = Math.sin(pitch);
        double right = cosYaw * dx + sinYaw * dz;
        double up = sinYaw * sinPitch * dx + cosPitch * dy - cosYaw * sinPitch * dz;
        double depth = -sinYaw * cosPitch * dx - sinPitch * dy + cosYaw * cosPitch * dz;
        if (depth <= 0.2 || depth > 160.0) return null;

        double roll = Math.toRadians(camera.roll());
        double rolledRight = right * Math.cos(roll) + up * Math.sin(roll);
        double rolledUp = -right * Math.sin(roll) + up * Math.cos(roll);
        double focal = h / (2.0 * Math.tan(Math.toRadians(camera.fov()) * 0.5));
        float screenX = (float) (x + w * 0.5 + rolledRight * focal / depth);
        float screenY = (float) (y + h * 0.5 - rolledUp * focal / depth);
        return new float[] {screenX, screenY, (float) depth};
    }

    private static void fillPolygon(GuiGraphics g, float[][] points, int color,
                                    int clipLeft, int clipTop, int clipRight, int clipBottom) {
        float minY = Float.POSITIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;
        for (float[] point : points) {
            minY = Math.min(minY, point[1]);
            maxY = Math.max(maxY, point[1]);
        }
        int firstY = Math.max(clipTop, (int) Math.floor(minY));
        int lastY = Math.min(clipBottom, (int) Math.ceil(maxY));
        float[] intersections = new float[points.length];
        for (int scanY = firstY; scanY < lastY; scanY++) {
            float sampleY = scanY + 0.5f;
            int count = 0;
            for (int i = 0; i < points.length; i++) {
                float[] a = points[i];
                float[] b = points[(i + 1) % points.length];
                if ((a[1] <= sampleY && b[1] > sampleY)
                        || (b[1] <= sampleY && a[1] > sampleY)) {
                    float t = (sampleY - a[1]) / (b[1] - a[1]);
                    intersections[count++] = a[0] + t * (b[0] - a[0]);
                }
            }
            java.util.Arrays.sort(intersections, 0, count);
            for (int i = 0; i + 1 < count; i += 2) {
                int left = Math.max(clipLeft, (int) Math.ceil(intersections[i] - 0.5f));
                int right = Math.min(clipRight, (int) Math.ceil(intersections[i + 1] - 0.5f));
                if (right > left) g.fill(left, scanY, right, scanY + 1, color);
            }
        }
    }

    private static int blockColor(int stateId) {
        int hash = stateId * 0x45D9F3B;
        int red = 86 + ((hash >>> 16) & 0x5F);
        int green = 88 + ((hash >>> 8) & 0x5F);
        int blue = 92 + (hash & 0x5F);
        return 0xFF000000 | red << 16 | green << 8 | blue;
    }

    private static int shade(int color, int amount) {
        int r = Math.max(0, Math.min(255, ((color >>> 16) & 255) + amount));
        int g = Math.max(0, Math.min(255, ((color >>> 8) & 255) + amount));
        int b = Math.max(0, Math.min(255, (color & 255) + amount));
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    private List<ReplayLibrary.Entry> filteredEntries() {
        ArrayList<ReplayLibrary.Entry> result = new ArrayList<>();
        String needle = search.toLowerCase(Locale.ROOT);
        for (ReplayLibrary.Entry entry : entries) {
            if (needle.isEmpty() || entry.title().toLowerCase(Locale.ROOT).contains(needle)
                    || entry.backend().toLowerCase(Locale.ROOT).contains(needle)) {
                result.add(entry);
            }
        }
        Comparator<ReplayLibrary.Entry> comparator = switch (sortMode) {
            case 1 -> Comparator.comparingLong(ReplayLibrary.Entry::createdAtEpochMs);
            case 2 -> Comparator.comparing(ReplayLibrary.Entry::title, String.CASE_INSENSITIVE_ORDER);
            case 3 -> Comparator.comparingLong(ReplayLibrary.Entry::durationMillis).reversed();
            default -> Comparator.comparingLong(ReplayLibrary.Entry::createdAtEpochMs).reversed();
        };
        result.sort(comparator);
        return result;
    }

    private void drawPanel(GuiGraphics g, int left, int top, int right, int bottom) {
        g.fill(left, top, right, bottom, PANEL_ALT);
        g.fill(left, top, right, top + 1, BORDER);
        g.fill(left, bottom - 1, right, bottom, BORDER);
        g.fill(left, top, left + 1, bottom, BORDER);
        g.fill(right - 1, top, right, bottom, BORDER);
    }

    private void drawButton(GuiGraphics g, int x, int y, int w, int h,
                            String label, boolean enabled) {
        g.fill(x, y, x + w, y + h, enabled ? 0xFF34202A : 0xFF202733);
        g.fill(x, y, x + w, y + 1, enabled ? RED : BORDER);
        g.fill(x, y + h - 1, x + w, y + h, BORDER);
        int color = enabled ? TEXT : MUTED;
        int textX = x + Math.max(5, (w - font.width(label)) / 2);
        g.drawString(font, truncate(label, w - 8), textX, y + (h - 8) / 2, color, false);
    }

    private void centerText(GuiGraphics g, String value, int x, int y, int w, int color) {
        g.drawString(font, value, x + Math.max(0, (w - font.width(value)) / 2), y, color, false);
    }

    private static String truncate(String value, int maxWidth) {
        if (value == null) return "";
        if (maxWidth <= 4) return "";
        Font font = Minecraft.getInstance().font;
        if (font.width(value) <= maxWidth) return value;
        return font.plainSubstrByWidth(value, maxWidth - 5) + "…";
    }

    private static String formatTime(long millis) {
        long seconds = Math.max(0L, millis / 1000L);
        return String.format(Locale.ROOT, "%d:%02d", seconds / 60L, seconds % 60L);
    }

    private static String formatBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024L * 1024L) return String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0);
        return String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0));
    }

    private static String number(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    private static String messageOf(Throwable error) {
        if (error == null) return "Unknown replay error.";
        return error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
    }

    private void selectByVisibleIndex(int index) {
        List<ReplayLibrary.Entry> visible = filteredEntries();
        if (index >= 0 && index < visible.size()) loadEntry(visible.get(index));
    }

    private void duplicateSelected() {
        if (selectedEntry == null) return;
        try {
            Path copy = ReplayLibrary.duplicate(selectedEntry);
            notice = "Duplicated to " + copy.getFileName();
            refreshLibrary();
        } catch (IOException failure) {
            error = failure.getMessage();
        }
    }

    private void renameSelected() {
        if (selectedEntry == null) return;
        try {
            Path renamed = ReplayLibrary.rename(selectedEntry, renameBuffer);
            notice = "Renamed replay.";
            renameMode = false;
            renameBuffer = "";
            closeDocument();
            selectedEntry = null;
            refreshLibrary();
        } catch (IOException failure) {
            error = failure.getMessage();
        }
    }

    private void deleteSelected() {
        if (selectedEntry == null) return;
        try {
            ReplayLibrary.delete(selectedEntry);
            notice = "Replay deleted.";
            confirmDelete = false;
            selectedEntry = null;
            closeDocument();
            refreshLibrary();
        } catch (IOException failure) {
            error = failure.getMessage();
        }
    }

    private void openFolder() {
        try {
            Files.createDirectories(ReplayLibrary.directory());
            if (Desktop.isDesktopSupported()) Desktop.getDesktop().open(ReplayLibrary.directory().toFile());
            else notice = "Replay folder: " + ReplayLibrary.directory();
        } catch (Exception failure) {
            error = "Cannot open library folder: " + failure.getClass().getSimpleName();
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return super.mouseClicked(event, doubleClick);
        }
        double mx = event.x();
        double my = event.y();

        if (inside(mx, my, width - 82, 17, 58, 23)) {
            onClose(); return true;
        }
        if (inside(mx, my, width - 176, 17, 86, 23)) {
            openFolder(); return true;
        }
        if (inside(mx, my, width - 270, 17, 86, 23)) {
            refreshLibrary(); return true;
        }
        if (inside(mx, my, width - 364, 17, 86, 23) && document != null) {
            Minecraft.getInstance().setScreen(new ApexVideoEditorScreen(this, document,
                    selectedEntry == null ? document.file() : selectedEntry.file(), camera));
            return true;
        }

        int left = 20;
        int top = 61;
        int leftW = Math.max(170, Math.min(208, width / 5));
        int panelBottom = height - 105;
        if (inside(mx, my, left + leftW - 83, top + 8, 72, 22)) {
            sortMode = (sortMode + 1) % 4; return true;
        }
        int listTop = top + 49;
        if (inside(mx, my, left + 7, listTop, leftW - 14, panelBottom - listTop - 6)) {
                int index = listScroll + (int) ((my - listTop) / 42.0);
            selectByVisibleIndex(index);
            return true;
        }

        int rightW = Math.max(172, Math.min(208, width / 5));
        int right = width - rightW - 20;
        int propY = top;
        if (inside(mx, my, right + 10, propY + 151, rightW - 20, 23)) {
            if (currentFrame != null) camera.reset(currentFrame.camera());
            return true;
        }
        if (inside(mx, my, right + 10, propY + 179, rightW - 20, 23)) {
            camera.toggleThirdPerson(); return true;
        }
        if (inside(mx, my, right + 10, propY + 240, rightW - 20, 23)) {
            if (renameMode) renameSelected();
            else if (selectedEntry != null) {
                renameMode = true;
                renameBuffer = selectedEntry.title();
                confirmDelete = false;
            }
            return true;
        }
        if (inside(mx, my, right + 10, propY + 267, rightW - 20, 23)) {
            if (confirmDelete) deleteSelected();
            else if (selectedEntry != null) {
                confirmDelete = true;
                renameMode = false;
            }
            return true;
        }
        if (inside(mx, my, right + 10, propY + 294, rightW - 20, 23)) {
            duplicateSelected(); return true;
        }

        int timelineTop = height - 94;
        int previewX = left + leftW + 10;
        int previewRight = right - 10;
        if (inside(mx, my, previewX + 15, timelineTop + 30, previewRight - previewX - 30, 18)
                && document != null) {
            timelineDragging = true;
            updateScrub(mx, previewX + 15, previewRight - previewX - 30);
            return true;
        }
        if (inside(mx, my, previewX + 15, timelineTop + 56, 74, 22)) {
            playing = !playing;
            lastClockNanos = System.nanoTime();
            return true;
        }
        if (inside(mx, my, previewX + 97, timelineTop + 56, 74, 22)) {
            playbackSpeed = playbackSpeed >= 4.0 ? 0.25 : playbackSpeed * 2.0;
            return true;
        }
        if (inside(mx, my, previewX + 179, timelineTop + 56, 74, 22)) {
            seek(currentTimeMillis - 1000L); return true;
        }
        if (inside(mx, my, previewX + 261, timelineTop + 56, 74, 22)) {
            seek(currentTimeMillis + 1000L); return true;
        }

        int viewportTop = top + 35;
        int viewportBottom = timelineTop - 8;
        if (inside(mx, my, previewX + 8, viewportTop, previewRight - previewX - 16,
                viewportBottom - viewportTop)) {
            previewDragging = true;
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    private void updateScrub(double mouseX, int trackX, int trackW) {
        if (document == null || trackW <= 0) return;
        double t = Math.max(0.0, Math.min(1.0, (mouseX - trackX) / trackW));
        seek(Math.round(document.durationMillis() * t));
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (previewDragging && event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            camera.look(dx, dy);
            return true;
        }
        if (timelineDragging && event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            int leftW = Math.max(170, Math.min(208, width / 5));
            int previewX = 20 + leftW + 10;
            int rightW = Math.max(172, Math.min(208, width / 5));
            int previewRight = width - rightW - 30;
            updateScrub(event.x(), previewX + 15, previewRight - previewX - 30);
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            previewDragging = false;
            timelineDragging = false;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount,
                                 double verticalAmount) {
        if (document == null) return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
        if (mouseX < Math.min(228, width / 5 + 20)) {
            listScroll = Math.max(0, Math.min(filteredEntries().size() - 1,
                    listScroll - (int) Math.signum(verticalAmount) * 2));
            return true;
        }
        if (mouseX > width * 0.2 && mouseX < width * 0.8) {
            camera.dolly((float) verticalAmount * 0.8f, worldBlocks);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (renameMode) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                renameMode = false; renameBuffer = ""; return true;
            }
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                renameSelected(); return true;
            }
            if (key == GLFW.GLFW_KEY_BACKSPACE && !renameBuffer.isEmpty()) {
                renameBuffer = renameBuffer.substring(0, renameBuffer.length() - 1);
                return true;
            }
            return true;
        }
        if (searchMode) {
            if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_ENTER) {
                searchMode = false; return true;
            }
            if (key == GLFW.GLFW_KEY_BACKSPACE && !search.isEmpty()) {
                search = search.substring(0, search.length() - 1); return true;
            }
        }

        if (key == GLFW.GLFW_KEY_ESCAPE) {
            onClose(); return true;
        }
        if (key == GLFW.GLFW_KEY_SLASH) {
            searchMode = true; search = ""; return true;
        }
        if (key == GLFW.GLFW_KEY_SPACE && document != null) {
            playing = !playing; lastClockNanos = System.nanoTime(); return true;
        }
        if (key == GLFW.GLFW_KEY_LEFT && document != null) {
            seek(currentTimeMillis - (event.hasShiftDown() ? 5000L : 1000L)); return true;
        }
        if (key == GLFW.GLFW_KEY_RIGHT && document != null) {
            seek(currentTimeMillis + (event.hasShiftDown() ? 5000L : 1000L)); return true;
        }
        if (key == GLFW.GLFW_KEY_N && selectedEntry != null) {
            renameMode = true; renameBuffer = selectedEntry.title(); confirmDelete = false; return true;
        }
        if (key == GLFW.GLFW_KEY_D && selectedEntry != null && event.hasControlDown()) {
            duplicateSelected(); return true;
        }
        if (key == GLFW.GLFW_KEY_DELETE && selectedEntry != null) {
            if (confirmDelete) deleteSelected(); else confirmDelete = true;
            return true;
        }
        if (document != null) {
            float movementDelta = 0.05f;
            switch (key) {
                case GLFW.GLFW_KEY_W -> camera.moveLocal(1, 0, 0, movementDelta, worldBlocks);
                case GLFW.GLFW_KEY_S -> camera.moveLocal(-1, 0, 0, movementDelta, worldBlocks);
                case GLFW.GLFW_KEY_A -> camera.moveLocal(0, -1, 0, movementDelta, worldBlocks);
                case GLFW.GLFW_KEY_D -> camera.moveLocal(0, 1, 0, movementDelta, worldBlocks);
                case GLFW.GLFW_KEY_SPACE -> camera.moveLocal(0, 0, 1, movementDelta, worldBlocks);
                case GLFW.GLFW_KEY_LEFT_SHIFT -> camera.moveLocal(0, 0, -1, movementDelta, worldBlocks);
                case GLFW.GLFW_KEY_Q -> camera.roll(-4.0f);
                case GLFW.GLFW_KEY_E -> camera.roll(4.0f);
                case GLFW.GLFW_KEY_EQUAL, GLFW.GLFW_KEY_KP_ADD -> camera.adjustFov(-3.0f);
                case GLFW.GLFW_KEY_MINUS, GLFW.GLFW_KEY_KP_SUBTRACT -> camera.adjustFov(3.0f);
                case GLFW.GLFW_KEY_LEFT_BRACKET -> camera.adjustSpeed(-1.0f);
                case GLFW.GLFW_KEY_RIGHT_BRACKET -> camera.adjustSpeed(1.0f);
                case GLFW.GLFW_KEY_COMMA -> camera.adjustSensitivity(-0.02f);
                case GLFW.GLFW_KEY_PERIOD -> camera.adjustSensitivity(0.02f);
                case GLFW.GLFW_KEY_R -> { if (currentFrame != null) camera.reset(currentFrame.camera()); }
                default -> { return super.keyPressed(event); }
            }
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (renameMode) {
            String value = event.codepointAsString();
            if (value != null && !value.isEmpty() && renameBuffer.length() < 48
                    && value.codePoints().allMatch(cp -> Character.isLetterOrDigit(cp)
                    || cp == ' ' || cp == '_' || cp == '-' || cp == '.')) {
                renameBuffer += value;
            }
            return true;
        }
        if (searchMode) {
            String value = event.codepointAsString();
            if (value != null && !value.isEmpty() && search.length() < 40) search += value;
            return true;
        }
        return super.charTyped(event);
    }

    private static boolean inside(double x, double y, int left, int top, int w, int h) {
        return x >= left && x <= left + w && y >= top && y <= top + h;
    }

    private record BlockDraw(long key, int stateId, double depth) {}

    @Override
    public void onClose() {
        playing = false;
        loadFuture = null;
        Minecraft.getInstance().setScreen(parent);
    }
}
