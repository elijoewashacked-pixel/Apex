package com.apex.client.gui;

import com.apex.client.ApexFlashbackIntegration;
import com.apex.client.rehearse.ApexRehearse;
import com.apex.client.rehearse.FlashbackReplayLibrary;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/** Apex-owned library for real Flashback replay ZIPs. Playback stays in Flashback. */
public final class ApexFlashbackLibraryScreen extends Screen {
    private static final int BG = 0xFF070A10;
    private static final int PANEL = 0xF20E141E;
    private static final int PANEL_ALT = 0xFF151D29;
    private static final int BORDER = 0xFF2A3545;
    private static final int TEXT = 0xFFF2F4F8;
    private static final int MUTED = 0xFF9AA7B8;
    private static final int RED = 0xFFE44250;
    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("MMM d, yyyy  HH:mm").withZone(ZoneId.systemDefault());

    private final Screen parent;
    private final Path directory;
    private CompletableFuture<List<FlashbackReplayLibrary.Entry>> scanFuture;
    private List<FlashbackReplayLibrary.Entry> entries = List.of();
    private FlashbackReplayLibrary.Entry selected;
    private String search = "";
    private boolean searchMode;
    private boolean renameMode;
    private String renameBuffer = "";
    private boolean confirmDelete;
    private int sortMode;
    private int listScroll;
    private String notice = "";
    private String error = "";

    public ApexFlashbackLibraryScreen(Screen parent) {
        super(Component.literal("Apex Rehearse"));
        this.parent = parent;
        this.directory = ApexFlashbackIntegration.replayFolder();
    }

    @Override
    protected void init() {
        refresh();
    }

    private void refresh() {
        scanFuture = CompletableFuture.supplyAsync(() -> {
            try {
                return FlashbackReplayLibrary.scan(directory);
            } catch (IOException failure) {
                throw new CompletionException(failure);
            }
        });
    }

    private void acceptScan() {
        if (scanFuture == null || !scanFuture.isDone()) return;
        try {
            entries = scanFuture.join();
            error = "";
        } catch (CompletionException failure) {
            entries = List.of();
            error = "Could not scan the Flashback replay folder.";
        }
        scanFuture = null;
        if (selected != null) {
            for (FlashbackReplayLibrary.Entry entry : entries) {
                if (entry.file().equals(selected.file())) {
                    selected = entry;
                    return;
                }
            }
            selected = null;
        }
    }

    private List<FlashbackReplayLibrary.Entry> filteredEntries() {
        List<FlashbackReplayLibrary.Entry> result = new ArrayList<>();
        for (FlashbackReplayLibrary.Entry entry : entries) {
            if (entry.title().toLowerCase(Locale.ROOT).contains(search.toLowerCase(Locale.ROOT))) {
                result.add(entry);
            }
        }
        Comparator<FlashbackReplayLibrary.Entry> comparator = switch (sortMode) {
            case 1 -> Comparator.comparing(FlashbackReplayLibrary.Entry::title, String.CASE_INSENSITIVE_ORDER);
            case 2 -> Comparator.comparingLong(FlashbackReplayLibrary.Entry::durationMillis).reversed();
            default -> Comparator.comparingLong(FlashbackReplayLibrary.Entry::modifiedMillis).reversed();
        };
        result.sort(comparator);
        return result;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, width, height, BG);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        acceptScan();
        g.fill(12, 12, width - 12, height - 12, PANEL);
        g.fill(12, 12, width - 12, 54, 0xFF111925);
        g.fill(12, 53, width - 12, 55, RED);
        g.drawString(font, "APEX", 26, 22, RED, false);
        g.drawString(font, "REHEARSE  /  FLASHBACK LIBRARY", 76, 22, TEXT, false);
        g.drawString(font, "NATIVE FLASHBACK REPLAYS  ·  PLAYBACK THROUGH FLASHBACK", 26, 37, MUTED, false);

        button(g, width - 80, 20, 58, 22, "CLOSE", mouseX, mouseY, true);
        button(g, width - 166, 20, 78, 22, "REFRESH", mouseX, mouseY, true);
        button(g, width - 262, 20, 88, 22, "OPEN FOLDER", mouseX, mouseY, true);
        button(g, width - 376, 20, 106, 22, "LEGACY APXR", mouseX, mouseY, true);

        int left = 22;
        int top = 68;
        int bottom = height - 24;
        int listWidth = Math.max(190, Math.min(316, width / 3));
        int right = left + listWidth + 12;
        g.fill(left, top, left + listWidth, bottom, PANEL_ALT);
        g.fill(right, top, width - 22, bottom, PANEL_ALT);
        g.drawString(font, "REPLAY LIBRARY", left + 12, top + 12, TEXT, false);
        g.drawString(font, "Search: " + (search.isEmpty() ? "/" : search + (searchMode ? "_" : "")),
                left + 12, top + 31, searchMode ? RED : MUTED, false);
        button(g, left + listWidth - 93, top + 8, 80, 21,
                sortMode == 0 ? "NEWEST" : sortMode == 1 ? "NAME" : "LONGEST", mouseX, mouseY, true);

        List<FlashbackReplayLibrary.Entry> visible = filteredEntries();
        int rowTop = top + 48;
        int rowHeight = 48;
        int visibleRows = Math.max(1, (bottom - rowTop - 12) / rowHeight);
        listScroll = Math.max(0, Math.min(listScroll, Math.max(0, visible.size() - visibleRows)));

        if (!ApexFlashbackIntegration.isInstalled()) {
            g.drawString(font, "Flashback mod missing", left + 14, rowTop + 22, TEXT, false);
            g.drawString(font, "Rehearse feature off", left + 14, rowTop + 41, RED, false);
        } else if (!ApexFlashbackIntegration.isCompatible()) {
            g.drawString(font, "Flashback installed", left + 14, rowTop + 22, TEXT, false);
            g.drawString(font, "Incompatible API · Rehearse off", left + 14, rowTop + 41, RED, false);
        } else if (visible.isEmpty()) {
            g.drawString(font, scanFuture != null ? "Scanning Flashback replays…" : "No Flashback .zip replays found",
                    left + 14, rowTop + 22, MUTED, false);
        } else {
            int rows = Math.min(visibleRows, visible.size() - listScroll);
            for (int i = 0; i < rows; i++) {
                FlashbackReplayLibrary.Entry entry = visible.get(listScroll + i);
                int y = rowTop + i * rowHeight;
                boolean active = selected != null && selected.file().equals(entry.file());
                g.fill(left + 7, y, left + listWidth - 7, y + rowHeight - 4,
                        active ? 0xFF38212A : 0xFF101722);
                if (active) g.fill(left + 7, y + 5, left + 10, y + rowHeight - 9, RED);
                g.drawString(font, truncate(entry.title(), listWidth - 30),
                        left + 15, y + 7, active ? TEXT : 0xFFD8E0E9, false);
                String detail = entry.status() == FlashbackReplayLibrary.Status.READY
                        ? duration(entry.durationMillis()) + "  ·  " + bytes(entry.fileSize())
                        : "CORRUPT  ·  " + bytes(entry.fileSize());
                g.drawString(font, truncate(detail, listWidth - 30),
                        left + 15, y + 25, entry.status() == FlashbackReplayLibrary.Status.READY ? MUTED : RED, false);
            }
        }
        g.drawString(font, visible.size() + " REPLAYS", left + 12, bottom - 18, MUTED, false);

        g.drawString(font, "REPLAY DETAILS", right + 16, top + 14, TEXT, false);
        if (selected == null) {
            center(g, ApexFlashbackIntegration.isInstalled()
                    ? "SELECT A FLASHBACK REPLAY"
                    : "Flashback mod missing\nRehearse feature off",
                    right, top + 104, width - right - 22, MUTED);
        } else {
            g.drawString(font, truncate(selected.title(), width - right - 58),
                    right + 16, top + 45, TEXT, false);
            g.drawString(font, "FILE  " + truncate(selected.file().getFileName().toString(), width - right - 58),
                    right + 16, top + 71, MUTED, false);
            g.drawString(font, "CREATED  " + DATE.format(Instant.ofEpochMilli(selected.modifiedMillis())),
                    right + 16, top + 92, MUTED, false);
            g.drawString(font, "DURATION  " + duration(selected.durationMillis()),
                    right + 16, top + 113, MUTED, false);
            g.drawString(font, "SIZE  " + bytes(selected.fileSize()),
                    right + 16, top + 134, MUTED, false);
            g.drawString(font, "FORMAT  FLASHBACK ZIP", right + 16, top + 155, MUTED, false);
            g.drawString(font, selected.status() == FlashbackReplayLibrary.Status.READY
                    ? "ARCHIVE VALIDATED" : truncate(selected.detail(), width - right - 36),
                    right + 16, top + 182,
                    selected.status() == FlashbackReplayLibrary.Status.READY ? 0xFF85D6A1 : RED, false);

            int actionY = bottom - 68;
            int openW = Math.max(118, (width - right - 58) / 3);
            button(g, right + 14, actionY, openW, 30, "OPEN REPLAY", mouseX, mouseY,
                    selected.status() == FlashbackReplayLibrary.Status.READY && ApexRehearse.isFeatureAvailable());
            button(g, right + 20 + openW, actionY, 76, 30,
                    renameMode ? "SAVE" : "RENAME", mouseX, mouseY,
                    selected.status() == FlashbackReplayLibrary.Status.READY);
            button(g, right + 104 + openW, actionY, 76, 30,
                    confirmDelete ? "CONFIRM" : "DELETE", mouseX, mouseY, true);

            if (renameMode) {
                g.fill(right + 16, top + 220, width - 38, top + 246, 0xFF080D14);
                g.drawString(font, truncate(renameBuffer + "_", width - right - 66),
                        right + 22, top + 229, TEXT, false);
            }
        }

        String status = !error.isBlank() ? error : !notice.isBlank() ? notice : ApexRehearse.statusText();
        g.drawString(font, truncate(status, width - 50), 24, height - 39,
                !error.isBlank() ? RED : MUTED, false);
        super.render(g, mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) return super.mouseClicked(event, doubleClick);
        double mx = event.x();
        double my = event.y();

        if (inside(mx, my, width - 80, 20, 58, 22)) { onClose(); return true; }
        if (inside(mx, my, width - 166, 20, 78, 22)) { refresh(); notice = "Refreshing Flashback library…"; return true; }
        if (inside(mx, my, width - 262, 20, 88, 22)) {
            if (!ApexFlashbackIntegration.openReplayFolder()) notice = "Could not open Flashback replay folder.";
            return true;
        }
        if (inside(mx, my, width - 376, 20, 106, 22)) {
            minecraft.setScreen(new ApexRehearseScreen(this));
            return true;
        }

        int left = 22, top = 68, bottom = height - 24;
        int listWidth = Math.max(190, Math.min(316, width / 3));
        int right = left + listWidth + 12;
        if (inside(mx, my, left + listWidth - 93, top + 8, 80, 21)) {
            sortMode = (sortMode + 1) % 3;
            return true;
        }

        int rowTop = top + 48;
        int rowHeight = 48;
        if (mx >= left && mx <= left + listWidth && my >= rowTop && my < bottom - 24) {
            int row = (int) ((my - rowTop) / rowHeight) + listScroll;
            List<FlashbackReplayLibrary.Entry> visible = filteredEntries();
            if (row >= 0 && row < visible.size()) {
                selected = visible.get(row);
                confirmDelete = false;
                renameMode = false;
                notice = selected.detail();
            }
            return true;
        }

        if (selected != null) {
            int actionY = bottom - 68;
            int openW = Math.max(118, (width - right - 58) / 3);
            int renameX = right + 20 + openW;
            int deleteX = right + 104 + openW;
            if (inside(mx, my, right + 14, actionY, openW, 30)) {
                if (selected.status() != FlashbackReplayLibrary.Status.READY) {
                    notice = selected.detail();
                } else if (!ApexRehearse.openReplay(selected.file())) {
                    notice = ApexRehearse.lastNotice();
                }
                return true;
            }
            if (inside(mx, my, renameX, actionY, 76, 30)) {
                if (renameMode) saveRename();
                else {
                    renameMode = true;
                    renameBuffer = selected.title();
                }
                return true;
            }
            if (inside(mx, my, deleteX, actionY, 76, 30)) {
                if (!confirmDelete) {
                    confirmDelete = true;
                    notice = "Click CONFIRM to delete this replay permanently.";
                } else {
                    try {
                        FlashbackReplayLibrary.delete(selected, directory);
                        selected = null;
                        confirmDelete = false;
                        notice = "Replay deleted.";
                        refresh();
                    } catch (IOException failure) {
                        notice = failure.getMessage() == null ? "Could not delete replay." : failure.getMessage();
                    }
                }
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    private void saveRename() {
        try {
            Path renamed = FlashbackReplayLibrary.rename(selected, directory, renameBuffer);
            selected = FlashbackReplayLibrary.inspect(renamed);
            renameMode = false;
            renameBuffer = "";
            confirmDelete = false;
            notice = "Replay renamed.";
            refresh();
        } catch (IOException failure) {
            notice = failure.getMessage() == null ? "Could not rename replay." : failure.getMessage();
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (renameMode) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                renameMode = false;
                renameBuffer = "";
                return true;
            }
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                saveRename();
                return true;
            }
            if (key == GLFW.GLFW_KEY_BACKSPACE && !renameBuffer.isEmpty()) {
                renameBuffer = renameBuffer.substring(0, renameBuffer.length() - 1);
                return true;
            }
            return true;
        }
        if (searchMode && key == GLFW.GLFW_KEY_ESCAPE) {
            searchMode = false;
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) { onClose(); return true; }
        if (key == GLFW.GLFW_KEY_SLASH) { searchMode = true; return true; }
        if (key == GLFW.GLFW_KEY_ENTER && selected != null) {
            if (selected.status() == FlashbackReplayLibrary.Status.READY) ApexRehearse.openReplay(selected.file());
            return true;
        }
        if (key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_DOWN) {
            List<FlashbackReplayLibrary.Entry> visible = filteredEntries();
            if (!visible.isEmpty()) {
                int current = selected == null ? -1 : visible.indexOf(selected);
                current = Math.max(0, Math.min(visible.size() - 1,
                        current + (key == GLFW.GLFW_KEY_DOWN ? 1 : -1)));
                selected = visible.get(current);
            }
            return true;
        }
        if (key == GLFW.GLFW_KEY_R) { refresh(); return true; }
        if (key == GLFW.GLFW_KEY_BACKSPACE && searchMode && !search.isEmpty()) {
            search = search.substring(0, search.length() - 1);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        String value = event.codepointAsString();
        if (value == null || value.isEmpty()) return super.charTyped(event);
        if (renameMode && renameBuffer.length() < 56
                && value.codePoints().allMatch(cp -> Character.isLetterOrDigit(cp)
                || cp == ' ' || cp == '_' || cp == '-' || cp == '.')) {
            renameBuffer += value;
            return true;
        }
        if (searchMode && search.length() < 48
                && value.codePoints().allMatch(cp -> Character.isLetterOrDigit(cp)
                || cp == ' ' || cp == '_' || cp == '-')) {
            search += value;
            listScroll = 0;
            return true;
        }
        return super.charTyped(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        int listWidth = Math.max(190, Math.min(316, width / 3));
        if (mouseX <= 22 + listWidth) {
            int visible = Math.max(1, (height - 24 - (68 + 48) - 12) / 48);
            listScroll = Math.max(0, Math.min(Math.max(0, filteredEntries().size() - visible),
                    listScroll - (int) Math.signum(verticalAmount) * 2));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    private void button(GuiGraphics g, int x, int y, int w, int h, String text,
                        int mouseX, int mouseY, boolean enabled) {
        boolean hover = enabled && inside(mouseX, mouseY, x, y, w, h);
        int fill = !enabled ? 0xFF171C25 : hover ? 0xFF48212A : 0xFF202A38;
        g.fill(x, y, x + w, y + h, fill);
        g.fill(x, y, x + w, y + 1, hover ? RED : BORDER);
        center(g, text, x, y + (h - 9) / 2, w, enabled ? TEXT : 0xFF6B7481);
    }

    private void center(GuiGraphics g, String text, int x, int y, int w, int color) {
        String[] lines = text.split("\\n");
        for (int i = 0; i < lines.length; i++) {
            String line = truncate(lines[i], w - 18);
            g.drawString(font, line, x + (w - font.width(line)) / 2, y + i * 14, color, false);
        }
    }

    private String truncate(String text, int maxWidth) {
        if (text == null || maxWidth <= 4) return "";
        if (font.width(text) <= maxWidth) return text;
        String value = text;
        while (!value.isEmpty() && font.width(value + "…") > maxWidth) {
            value = value.substring(0, value.length() - 1);
        }
        return value + "…";
    }

    private static boolean inside(double x, double y, int left, int top, int w, int h) {
        return x >= left && y >= top && x <= left + w && y <= top + h;
    }

    private static String duration(long millis) {
        long seconds = Math.max(0L, millis / 1000L);
        return String.format(Locale.ROOT, "%02d:%02d:%02d",
                seconds / 3600L, (seconds / 60L) % 60L, seconds % 60L);
    }

    private static String bytes(long value) {
        if (value < 1024L) return value + " B";
        if (value < 1024L * 1024L) return String.format(Locale.ROOT, "%.1f KB", value / 1024.0);
        return String.format(Locale.ROOT, "%.1f MB", value / (1024.0 * 1024.0));
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}
