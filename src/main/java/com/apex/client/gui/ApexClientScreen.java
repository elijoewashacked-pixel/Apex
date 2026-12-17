package com.apex.client.gui;

import com.apex.client.ApexHud;
import com.apex.client.config.ClientConfig;
import com.apex.client.module.Module;
import com.apex.client.module.ModuleCategory;
import com.apex.client.module.ModuleRegistry;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.PrioritizeChunkUpdates;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.EnumSet;
import java.util.Set;

public final class ApexClientScreen extends Screen {
    private static final int BLOCK_COLUMNS = 3;
    private static final int BLOCK_ITEM_HEIGHT = 31;
    private static final int BLOCK_ROW_STEP = 38;

    private ModuleCategory selected = ModuleCategory.MOVEMENT;
    private final List<Row> rows = new ArrayList<>();
    private final List<BlockRow> blockRows = new ArrayList<>();
    private final Map<String, Float> hoverAmounts = new HashMap<>();
    private final Map<String, Float> clickAmounts = new HashMap<>();
    private List<String> blockCatalog = List.of();
    private List<String> filteredBlockCache = List.of();
    private String lastFilteredQuery;
    private String blockSearch = "";
    private boolean blockSearchFocused;
    private final Set<ModuleCategory> expandedCategories = EnumSet.of(ModuleCategory.MOVEMENT);
    private int blockPage;
    private int panelX, panelY, panelW, panelH;
    private double pointerX, pointerY;

    private record Row(Module module, int x, int y, int w, int h) {}
    private record BlockRow(String id, int x, int y, int w, int h) {}
    private record EditorControl(String action, int x, int y, int w, int h) {}
    private record EditorSlider(String property, int x, int y, int w, int h,
                                int trackX, int trackW, float min, float max) {}
    private enum EditorPage { HUD, VIEWMODEL, OPTIMIZERS }
    private final List<EditorControl> editorControls = new ArrayList<>();
    private final List<EditorSlider> editorSliders = new ArrayList<>();
    private EditorSlider activeSlider;
    private EditorPage editorPage = EditorPage.HUD;
    private boolean editingOffhand;
    private boolean editorWorkspace;
    private boolean editorMenuOpen;
    private int selectedHudWidget = ApexHud.WIDGET_FPS;
    private int editorScroll;

    public ApexClientScreen() { super(Component.literal("Apex Client")); }

    /** Prevent Minecraft's default screen background from requesting blur. */
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        // Intentionally empty: this screen draws its own dim background in render().
    }

    /** Extra guard: never allow the vanilla blur pass to run for this screen. */
    @Override
    protected void renderBlurredBackground(GuiGraphics g) {
        // Intentionally empty.
    }

    @Override
    protected void init() {
        // The category panels float directly over the world; no enclosing window.
        panelX = 0;
        panelY = 0;
        panelW = width;
        panelH = height;

        // Use the live block registry, so vanilla blocks and blocks added by loaded mods
        // are all selectable without maintaining a manually curated list.
        blockCatalog = BuiltInRegistries.BLOCK.keySet().stream()
                .map(Object::toString)
                .filter(id -> !id.equals("minecraft:air")
                        && !id.equals("minecraft:cave_air")
                        && !id.equals("minecraft:void_air"))
                .sorted()
                .toList();
        lastFilteredQuery = null;
        clampBlockPage();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        pointerX = mouseX;
        pointerY = mouseY;
        // Do not call renderBackground or super.render: both can request Minecraft's global blur.
        // The menu intentionally has no full-screen tint or enclosing panel.
        rows.clear();
        blockRows.clear();
        editorControls.clear();
        editorSliders.clear();
        long now = System.currentTimeMillis();
        float rgbPhase = (now % 7000L) / 7000.0f;
        float rgbPulse = 0.82f + 0.18f * (0.5f + 0.5f * (float) Math.sin(now / 420.0));

        if (editorWorkspace) {
            renderEditorWorkspace(g, mouseX, mouseY, rgbPhase, rgbPulse);
            return;
        }

        int gridX = 16;
        int gridY = 16;
        int gap = 8;
        int categoryCount = ModuleCategory.values().length;
        int columnWidth = Math.max(112, (panelW - 32 - gap * (categoryCount - 1)) / categoryCount);
        int index = 0;
        for (ModuleCategory category : ModuleCategory.values()) {
            int x = gridX + index * (columnWidth + gap);
            int headerY = gridY;
            int moduleY = headerY + 38;
            List<Module> modules = ModuleRegistry.in(category);
            boolean expanded = expandedCategories.contains(category);
            int panelBottom = expanded ? moduleY + modules.size() * 29 + 6 : moduleY;
            rounded(g, x, headerY, x + columnWidth, headerY + 34, 0xFF172638);
            rgbGlowFrame(g, x, headerY, x + columnWidth, headerY + 34,
                    rgbPhase + index * 0.09f, 0.78f * rgbPulse);
            String title = category.title.toUpperCase(Locale.ROOT);
            g.drawString(font, title, x + 9, headerY + 12, 0xFFEAF4FC, false);
            g.drawString(font, expanded ? "−" : "+", x + columnWidth - 17,
                    headerY + 11, 0xFF65E4FF, false);
            if (expanded) {
                rounded(g, x, moduleY, x + columnWidth, panelBottom, 0xB91A2B3D);
                for (int moduleIndex = 0; moduleIndex < modules.size(); moduleIndex++) {
                    Module module = modules.get(moduleIndex);
                    int rowY = moduleY + moduleIndex * 29;
                    boolean hovered = inside(mouseX, mouseY, x + 2, rowY, columnWidth - 4, 27);
                    float hover = animateHover("module:" + module.name(), hovered);
                    int bg = module.enabled() ? 0xFF24505B
                            : (hover > 0.05f ? 0xFF263B50 : 0xFF1C3042);
                    rounded(g, x + 3, rowY, x + columnWidth - 3, rowY + 26, bg);
                    String label = module.name();
                    int maxLabelWidth = columnWidth - 42;
                    if (font.width(label) > maxLabelWidth) {
                        label = font.plainSubstrByWidth(label, maxLabelWidth - 8) + "…";
                    }
                    g.drawString(font, label, x + 10, rowY + 9, 0xFFF0F5FA, false);
                    int toggleColor = module.enabled() ? 0xFF55DDF5 : 0xFF566579;
                    rounded(g, x + columnWidth - 25, rowY + 7,
                            x + columnWidth - 10, rowY + 19, toggleColor);
                    rows.add(new Row(module, x + 3, rowY, columnWidth - 6, 26));
                }
            }
            index++;
        }

        // Category-specific configuration lives below the floating dropdowns.
        if (selected == ModuleCategory.BLOCKS) {
            renderBlockPicker(g, 16, rgbPhase, rgbPulse);
        } else if (selected == ModuleCategory.CUSTOMIZE) {
            renderCustomize(g, 16, rgbPhase, rgbPulse);
        }
        renderHamburgerMenu(g, rgbPhase, rgbPulse);
    }



    private int hamburgerX() { return Math.max(8, width - 48); }
    private int hamburgerY() { return 16; }

    private void renderHamburgerMenu(GuiGraphics g, float phase, float pulse) {
        int x = hamburgerX(), y = hamburgerY();
        rounded(g, x, y, x + 36, y + 36, editorMenuOpen ? 0xFFFF4D9D : 0xD91A1727);
        drawPinkBorder(g, x, y, x + 36, y + 36, editorMenuOpen ? 0xFFFFB5D9 : 0xCCFF4D9D);
        for (int line = 0; line < 3; line++) {
            int yy = y + 10 + line * 8;
            g.fill(x + 9, yy, x + 27, yy + 2, 0xFFF8F4FA);
        }
        editorControls.add(new EditorControl("launcher.toggle", x, y, 36, 36));
        if (!editorMenuOpen) return;
        int menuW = Math.min(196, Math.max(156, width - 24));
        int menuH = 42, gap = 7;
        int menuX = Math.max(12, width - menuW - 12), menuY = y + 44;
        drawLauncherOption(g, "launcher.hud", menuX, menuY, menuW, menuH,
                "HUD", "Independent screen widgets", "modules");
        drawLauncherOption(g, "launcher.viewmodel", menuX, menuY + menuH + gap, menuW, menuH,
                "VIEWMODELS", "Hand position and animation", "viewmodel");
        drawLauncherOption(g, "launcher.optimizers", menuX, menuY + (menuH + gap) * 2, menuW, menuH,
                "OPTIMIZERS", "Client performance", "settings");
    }

    private void drawLauncherOption(GuiGraphics g, String action, int x, int y, int w, int h,
                                    String title, String subtitle, String icon) {
        boolean hovered = inside(pointerX, pointerY, x, y, w, h);
        rounded(g, x, y, x + w, y + h, hovered ? 0xF02A1B31 : 0xE51A1727);
        g.fill(x, y + 5, x + 3, y + h - 5, 0xFFFF4D9D);
        drawVectorIcon(g, icon, x + 9, y + 10, 22, 0xFFFF78B6);
        g.drawString(font, title, x + 40, y + 8, 0xFFF8F4FA, false);
        g.drawString(font, subtitle, x + 40, y + 23, 0xFFBBAFC2, false);
        drawPinkBorder(g, x, y, x + w, y + h, hovered ? 0xFFFF74B6 : 0x88FF4D9D);
        editorControls.add(new EditorControl(action, x, y, w, h));
    }

    private void renderEditorWorkspace(GuiGraphics g, int mouseX, int mouseY, float phase, float pulse) {
        g.fill(0, 0, width, height, 0x85050913);
        int left = 18, top = 12, right = width - 18;
        rounded(g, left, top, right, top + 54, 0xD31D1728);
        drawPinkBorder(g, left, top, right, top + 54, 0xBBFF4D9D);
        rounded(g, 30, 22, 60, 44, 0xFFFF4D9D);
        drawVectorIcon(g, "apex", 34, 26, 22, 0xFFFFFFFF);
        g.drawString(font, "APEX", 70, 19, 0xFFFFF7FB, false);
        g.drawString(font, "CLIENT EDITOR", 70, 33, 0xFFBBAFC2, false);

        int tabGap = 7;
        int tabW = Math.min(132, Math.max(82, (width - 430) / 3));
        int tabX = Math.max(220, (width - (tabW * 3 + tabGap * 2)) / 2);
        drawWorkspaceTab(g, "workspace.hud", tabX, 23, tabW, "HUD",
                editorPage == EditorPage.HUD, "modules");
        drawWorkspaceTab(g, "workspace.viewmodel", tabX + tabW + tabGap, 23, tabW, "VIEWMODELS",
                editorPage == EditorPage.VIEWMODEL, "viewmodel");
        drawWorkspaceTab(g, "workspace.optimizers", tabX + (tabW + tabGap) * 2, 23, tabW, "OPTIMIZERS",
                editorPage == EditorPage.OPTIMIZERS, "settings");
        drawWorkspaceIconButton(g, "workspace.back", right - 34, 22, 26, "back");

        String title = switch (editorPage) {
            case HUD -> "HUD WIDGETS";
            case VIEWMODEL -> "VIEWMODEL STUDIO";
            case OPTIMIZERS -> "CLIENT OPTIMIZERS";
        };
        String subtitle = switch (editorPage) {
            case HUD -> "Enable, position and tune every widget independently.";
            case VIEWMODEL -> "Fine tune each hand and its swing animation.";
            case OPTIMIZERS -> "Change real Minecraft graphics and chunk settings.";
        };
        g.drawString(font, title, 28, 80, 0xFFFFF7FB, false);
        g.drawString(font, subtitle, 28, 95, 0xFFBCAFC2, false);

        int clipTop = 116;
        g.enableScissor(18, clipTop, width - 18, height - 14);
        int contentY = clipTop + 10 - editorScroll;
        if (editorPage == EditorPage.HUD) renderWorkspaceHud(g, contentY);
        else if (editorPage == EditorPage.VIEWMODEL) renderViewmodelEditor(g, 28, width - 56, contentY, 0, 1);
        else renderOptimizerEditor(g, 28, width - 56, contentY, 0, 1);
        g.disableScissor();
        if (workspaceMaxScroll() > 0) g.drawString(font, "SCROLL FOR MORE", 28, height - 10, 0xFFAA9BAF, false);
    }

    private void drawWorkspaceTab(GuiGraphics g, String action, int x, int y, int w, String label,
                                  boolean active, String icon) {
        rounded(g, x, y, x + w, y + 28, active ? 0xFFFF4D9D : 0xB52B2435);
        if (active) drawPinkBorder(g, x, y, x + w, y + 28, 0xFFFFB6D9);
        drawVectorIcon(g, icon, x + 7, y + 6, 16, active ? 0xFFFFFFFF : 0xFFD8C9D8);
        g.drawString(font, label, x + 28, y + 10, 0xFFF9F3F9, false);
        editorControls.add(new EditorControl(action, x, y, w, 28));
    }

    private void drawWorkspaceIconButton(GuiGraphics g, String action, int x, int y, int size, String icon) {
        rounded(g, x, y, x + size, y + size, 0xAA2A2031);
        drawVectorIcon(g, icon, x + 5, y + 5, size - 10, 0xFFFF80B9);
        editorControls.add(new EditorControl(action, x, y, size, size));
    }

    private int workspaceColumns() {
        if (width < 620) return 2;
        if (width < 900) return 3;
        if (width < 1160) return 4;
        return 5;
    }

    private int workspaceMaxScroll() {
        int cols = workspaceColumns();
        int contentHeight = editorPage == EditorPage.HUD
                ? ((ModuleRegistry.HUD_WIDGET_COUNT + cols - 1) / cols) * 86 + 106
                : editorPage == EditorPage.VIEWMODEL ? 420 : 380;
        return Math.max(0, contentHeight - Math.max(140, height - 160));
    }

    private void renderWorkspaceHud(GuiGraphics g, int y) {
        String[] titles = {"Active Modules", "FPS Counter", "Ping", "Coordinates",
                "Server TPS", "Direction", "Keystrokes", "Armor"};
        String[] descriptions = {"Show enabled modules", "Current client frame rate", "Connection latency",
                "Player XYZ position", "Estimate from server time packets", "Facing direction",
                "W / A / S / D display", "Current armor points"};
        String[] icons = {"modules", "fps", "ping", "coords", "tps", "direction", "keys", "armor"};
        int cols = workspaceColumns(), gap = 10, cardH = 76;
        int cardW = (width - 56 - gap * (cols - 1)) / cols;
        for (int widget = 0; widget < ModuleRegistry.HUD_WIDGET_COUNT; widget++) {
            int row = widget / cols, col = widget % cols;
            int x = 28 + col * (cardW + gap);
            int cardY = y + row * (cardH + 10);
            drawHudWidgetCard(g, x, cardY, cardW, cardH, widget,
                    titles[widget], descriptions[widget], icons[widget]);
        }
        int rows = (ModuleRegistry.HUD_WIDGET_COUNT + cols - 1) / cols;
        renderHudWidgetSettings(g, 28, y + rows * (cardH + 10) + 2, width - 56);
    }

    private void drawHudWidgetCard(GuiGraphics g, int x, int y, int w, int h, int widget,
                                   String title, String description, String icon) {
        boolean enabled = hudWidgetEnabled(widget);
        rounded(g, x, y, x + w, y + h, 0xD51D1828);
        drawPinkBorder(g, x, y, x + w, y + h, enabled ? 0xDFFF4D9D : 0x667F607B);
        rounded(g, x + 9, y + 10, x + 43, y + 44, enabled ? 0xFF5A2044 : 0xFF302536);
        drawVectorIcon(g, icon, x + 15, y + 16, 22, enabled ? 0xFFFF75B4 : 0xFFB7A5B7);
        g.drawString(font, title, x + 51, y + 11, 0xFFF8F3F8, false);
        String clipped = font.width(description) > w - 62
                ? font.plainSubstrByWidth(description, Math.max(20, w - 68)) + "…" : description;
        g.drawString(font, clipped, x + 51, y + 27, 0xFFBFB2C3, false);
        int tx = x + w - 43, ty = y + 13;
        rounded(g, tx, ty, tx + 32, ty + 17, enabled ? 0xFFFF4D9D : 0xFF55485A);
        int knobX = enabled ? tx + 18 : tx + 2;
        rounded(g, knobX, ty + 2, knobX + 13, ty + 15, 0xFFFFF8FC);
        int sx = x + w - 29, sy = y + h - 28;
        rounded(g, sx, sy, sx + 20, sy + 20, 0xFF392336);
        drawVectorIcon(g, "settings", sx + 3, sy + 3, 14, 0xFFFF8AC0);
        editorControls.add(new EditorControl("hud.widget.toggle." + widget, x, y, w, h));
        editorControls.add(new EditorControl("hud.widget.settings." + widget, sx, sy, 20, 20));
    }

    private boolean hudWidgetEnabled(int widget) {
        return switch (widget) {
            case ApexHud.WIDGET_MODULES -> ModuleRegistry.hudShowActiveModules;
            case ApexHud.WIDGET_FPS -> ModuleRegistry.hudShowFps;
            case ApexHud.WIDGET_PING -> ModuleRegistry.hudShowPing;
            case ApexHud.WIDGET_COORDS -> ModuleRegistry.hudShowCoordinates;
            case ApexHud.WIDGET_TPS -> ModuleRegistry.hudShowTps;
            case ApexHud.WIDGET_DIRECTION -> ModuleRegistry.hudShowDirection;
            case ApexHud.WIDGET_KEYS -> ModuleRegistry.hudShowKeystrokes;
            case ApexHud.WIDGET_ARMOR -> ModuleRegistry.hudShowArmor;
            default -> false;
        };
    }

    private void toggleHudWidget(int widget) {
        switch (widget) {
            case ApexHud.WIDGET_MODULES -> ModuleRegistry.hudShowActiveModules = !ModuleRegistry.hudShowActiveModules;
            case ApexHud.WIDGET_FPS -> ModuleRegistry.hudShowFps = !ModuleRegistry.hudShowFps;
            case ApexHud.WIDGET_PING -> ModuleRegistry.hudShowPing = !ModuleRegistry.hudShowPing;
            case ApexHud.WIDGET_COORDS -> ModuleRegistry.hudShowCoordinates = !ModuleRegistry.hudShowCoordinates;
            case ApexHud.WIDGET_TPS -> ModuleRegistry.hudShowTps = !ModuleRegistry.hudShowTps;
            case ApexHud.WIDGET_DIRECTION -> ModuleRegistry.hudShowDirection = !ModuleRegistry.hudShowDirection;
            case ApexHud.WIDGET_KEYS -> ModuleRegistry.hudShowKeystrokes = !ModuleRegistry.hudShowKeystrokes;
            case ApexHud.WIDGET_ARMOR -> ModuleRegistry.hudShowArmor = !ModuleRegistry.hudShowArmor;
        }
    }

    private int parseWidgetIndex(String action) {
        try { return Integer.parseInt(action.substring(action.lastIndexOf('.') + 1)); }
        catch (NumberFormatException ignored) { return -1; }
    }

    private void renderHudWidgetSettings(GuiGraphics g, int x, int y, int w) {
        int selected = Math.max(0, Math.min(ModuleRegistry.HUD_WIDGET_COUNT - 1, selectedHudWidget));
        String[] labels = {"Active Modules", "FPS", "Ping", "Coordinates", "Server TPS",
                "Direction", "Keystrokes", "Armor"};
        rounded(g, x, y, x + w, y + 82, 0xD51C1727);
        drawPinkBorder(g, x, y, x + w, y + 82, 0xAAFF4D9D);
        drawVectorIcon(g, "settings", x + 10, y + 10, 20, 0xFFFF75B4);
        g.drawString(font, labels[selected] + " POSITION", x + 38, y + 9, 0xFFFFF4FA, false);
        int buttonW = Math.min(72, Math.max(50, (w - 204) / 4));
        int gap = 7, bx = x + 38, by = y + 35;
        drawPositionButton(g, "hud.widget.pos." + selected + ".x.minus", bx, by, buttonW, "X −");
        drawPositionButton(g, "hud.widget.pos." + selected + ".x.plus", bx + buttonW + gap, by, buttonW, "X +");
        drawPositionButton(g, "hud.widget.pos." + selected + ".y.minus", bx + (buttonW + gap) * 2, by, buttonW, "Y −");
        drawPositionButton(g, "hud.widget.pos." + selected + ".y.plus", bx + (buttonW + gap) * 3, by, buttonW, "Y +");
        int dragW = Math.min(132, w / 3);
        drawWorkspaceAction(g, "hud.drag", x + w - dragW - 8, by, dragW, 28, "DRAG LAYOUT", "viewmodel");
        g.drawString(font, "X " + ModuleRegistry.hudWidgetX[selected] + "   Y " + ModuleRegistry.hudWidgetY[selected]
                + "  ·  Drag widgets directly in-game.", x + 38, y + 68, 0xFFBDAFC4, false);
    }

    private void drawPositionButton(GuiGraphics g, String action, int x, int y, int w, String label) {
        rounded(g, x, y, x + w, y + 28, 0xFF302236);
        drawPinkBorder(g, x, y, x + w, y + 28, 0x88FF4D9D);
        g.drawString(font, label, x + (w - font.width(label)) / 2, y + 9, 0xFFF6EDF5, false);
        editorControls.add(new EditorControl(action, x, y, w, 28));
    }

    private void drawWorkspaceAction(GuiGraphics g, String action, int x, int y, int w, int h,
                                     String label, String icon) {
        rounded(g, x, y, x + w, y + h, 0xFFFF4D9D);
        drawVectorIcon(g, icon, x + 7, y + 6, 16, 0xFFFFFFFF);
        g.drawString(font, label, x + 28, y + 10, 0xFFFFFFFF, false);
        editorControls.add(new EditorControl(action, x, y, w, h));
    }

    private void drawPinkBorder(GuiGraphics g, int x1, int y1, int x2, int y2, int color) {
        g.fill(x1 + 5, y1, x2 - 5, y1 + 1, color);
        g.fill(x1 + 5, y2 - 1, x2 - 5, y2, color);
        g.fill(x1, y1 + 5, x1 + 1, y2 - 5, color);
        g.fill(x2 - 1, y1 + 5, x2, y2 - 5, color);
        g.fill(x1 + 2, y1 + 2, x1 + 5, y1 + 3, color);
        g.fill(x2 - 5, y1 + 2, x2 - 2, y1 + 3, color);
        g.fill(x1 + 2, y2 - 3, x1 + 5, y2 - 2, color);
        g.fill(x2 - 5, y2 - 3, x2 - 2, y2 - 2, color);
    }

    private void drawVectorIcon(GuiGraphics g, String icon, int x, int y, int size, int color) {
        int cx = x + size / 2, cy = y + size / 2, t = Math.max(1, size / 10);
        switch (icon) {
            case "fps" -> {
                drawCircle(g, cx, cy + 2, size / 2 - 3, color, 18, t);
                drawIconLine(g, cx, cy + 2, cx + size / 4, cy - size / 5, color, t + 1);
            }
            case "coords" -> {
                drawIconLine(g, cx, y + 2, cx, y + size - 2, color, t);
                drawIconLine(g, x + 2, cy, x + size - 2, cy, color, t);
                drawIconLine(g, x + 5, y + 5, x + 9, y + 5, color, t);
                drawIconLine(g, x + 5, y + 5, x + 5, y + 9, color, t);
                drawIconLine(g, x + size - 5, y + size - 5, x + size - 9, y + size - 5, color, t);
                drawIconLine(g, x + size - 5, y + size - 5, x + size - 5, y + size - 9, color, t);
            }
            case "ping" -> {
                int bw = Math.max(2, size / 6), gap = Math.max(2, size / 12);
                for (int i = 0; i < 4; i++) {
                    int bh = 4 + i * Math.max(2, size / 6);
                    g.fill(x + 2 + i * (bw + gap), y + size - bh - 2,
                            x + 2 + i * (bw + gap) + bw, y + size - 2, color);
                }
            }
            case "tps" -> {
                drawCircle(g, cx, cy, size / 2 - 3, color, 20, t);
                drawIconLine(g, cx, cy, cx, y + 5, color, t);
                drawIconLine(g, cx, cy, x + size - 5, cy + 2, color, t);
            }
            case "direction", "back" -> {
                drawIconLine(g, cx, y + 2, x + size - 3, cy, color, t);
                drawIconLine(g, x + size - 3, cy, cx, y + size - 2, color, t);
                drawIconLine(g, cx, y + size - 2, x + 3, cy, color, t);
                drawIconLine(g, x + 3, cy, cx, y + 2, color, t);
            }
            case "keys" -> {
                drawPinkBorder(g, x + 1, y + 3, x + size - 1, y + size - 3, color);
                for (int r = 0; r < 2; r++) for (int c = 0; c < 3; c++) {
                    int bx = x + 4 + c * Math.max(4, size / 4);
                    int by = y + 6 + r * Math.max(5, size / 3);
                    g.fill(bx, by, bx + 3, by + 3, color);
                }
            }
            case "modules" -> {
                g.fill(x + 3, y + 4, x + size - 3, y + 7, color);
                g.fill(x + 3, y + 10, x + size - 3, y + 13, color);
                g.fill(x + 3, y + 16, x + size - 3, y + 19, color);
                g.fill(x + 3, y + 4, x + 6, y + 19, color);
            }
            case "armor" -> {
                drawIconLine(g, cx, y + 2, x + size - 4, y + 6, color, t + 1);
                drawIconLine(g, x + size - 4, y + 6, x + size - 6, y + size - 6, color, t + 1);
                drawIconLine(g, x + size - 6, y + size - 6, cx, y + size - 2, color, t + 1);
                drawIconLine(g, cx, y + size - 2, x + 6, y + size - 6, color, t + 1);
                drawIconLine(g, x + 6, y + size - 6, x + 4, y + 6, color, t + 1);
                drawIconLine(g, x + 4, y + 6, cx, y + 2, color, t + 1);
            }
            case "viewmodel", "hand" -> {
                g.fill(x + 3, y + size / 2, x + size - 5, y + size - 4, color);
                g.fill(x + size - 9, y + 3, x + size - 5, y + size / 2 + 3, color);
                g.fill(x + size - 13, y + 2, x + size - 10, y + size / 2, color);
                g.fill(x + size - 17, y + 4, x + size - 14, y + size / 2, color);
            }
            case "settings" -> {
                drawCircle(g, cx, cy, size / 3, color, 16, t + 1);
                drawCircle(g, cx, cy, Math.max(2, size / 7), color, 12, t);
                for (int a = 0; a < 8; a++) {
                    double angle = Math.PI * a / 4.0;
                    drawIconLine(g, cx + (int) (Math.cos(angle) * (size / 3 - 1)),
                            cy + (int) (Math.sin(angle) * (size / 3 - 1)),
                            cx + (int) (Math.cos(angle) * (size / 2 - 1)),
                            cy + (int) (Math.sin(angle) * (size / 2 - 1)), color, t + 1);
                }
            }
            case "apex" -> {
                drawIconLine(g, x + 2, y + size - 2, cx, y + 2, color, t + 2);
                drawIconLine(g, cx, y + 2, x + size - 2, y + size - 2, color, t + 2);
                drawIconLine(g, x + size / 3, cy, x + size * 2 / 3, cy, color, t);
            }
            default -> {
                drawCircle(g, cx, cy, size / 3, color, 16, t);
                g.fill(cx - 2, cy - 2, cx + 3, cy + 3, color);
            }
        }
    }

    private void drawCircle(GuiGraphics g, int cx, int cy, int radius, int color, int points, int thickness) {
        int lastX = cx + radius, lastY = cy;
        for (int i = 1; i <= points; i++) {
            double angle = Math.PI * 2.0 * i / points;
            int nx = cx + (int) Math.round(Math.cos(angle) * radius);
            int ny = cy + (int) Math.round(Math.sin(angle) * radius);
            drawIconLine(g, lastX, lastY, nx, ny, color, thickness);
            lastX = nx;
            lastY = ny;
        }
    }

    private void drawIconLine(GuiGraphics g, int x1, int y1, int x2, int y2, int color, int thickness) {
        int steps = Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1));
        if (steps == 0) {
            g.fill(x1, y1, x1 + thickness, y1 + thickness, color);
            return;
        }
        for (int i = 0; i <= steps; i++) {
            int px = x1 + (x2 - x1) * i / steps;
            int py = y1 + (y2 - y1) * i / steps;
            g.fill(px - thickness / 2, py - thickness / 2,
                    px + (thickness + 1) / 2, py + (thickness + 1) / 2, color);
        }
    }

    private int contentWidth(int contentX) {
        return Math.max(1, panelW - 34 - contentX);
    }

    /** Bottom edge of the currently expanded dropdown, including its module rows. */
    private int categoryPanelsBottom() {
        int bottom = 16 + 34;
        int moduleY = 16 + 38;
        for (ModuleCategory category : ModuleCategory.values()) {
            if (!expandedCategories.contains(category)) continue;
            bottom = Math.max(bottom, moduleY + ModuleRegistry.in(category).size() * 29 + 6);
        }
        return bottom;
    }

    private int blockSettingsY() { return categoryPanelsBottom() + 14; }
    private int blockSearchY() { return blockSettingsY() + 28; }
    private int blockListY() { return blockSearchY() + 61; }
    private int blockFooterY() { return panelY + panelH - 29; }

    private int[] blockControlWidths(int contentW) {
        int available = Math.max(4, contentW - 18);
        int gap = 6;
        int width = (available - gap * 3) / 4;
        int first = width;
        int second = width;
        int third = width;
        int fourth = available - first - second - third - gap * 3;
        return new int[]{first, second, third, Math.max(1, fourth)};
    }

    private void renderBlockPicker(GuiGraphics g, int contentX, float rgbPhase, float rgbPulse) {
        int contentW = contentWidth(contentX);
        int settingsY = blockSettingsY();

        int[] widths = blockControlWidths(contentW);
        int gap = 6;
        int colorX = contentX;
        int outlineX = colorX + widths[0] + gap;
        int rangeX = outlineX + widths[1] + gap;
        int linesX = rangeX + widths[2] + gap;
        drawSettingButton(g, colorX, settingsY, widths[0], 24,
                "Color: " + ModuleRegistry.blockEspColorName(), rgbPhase, rgbPulse);
        drawSettingButton(g, outlineX, settingsY, widths[1], 24,
                "Outline: " + String.format(Locale.ROOT, "%.1f", ModuleRegistry.outlineWidth), rgbPhase + 0.12f, rgbPulse);
        drawSettingButton(g, rangeX, settingsY, widths[2], 24,
                "Range: " + ModuleRegistry.blockEspRange + " / 128", rgbPhase + 0.24f, rgbPulse);
        drawSettingButton(g, linesX, settingsY, widths[3], 24,
                "Block Lines: " + (ModuleRegistry.blockEspTracers ? "On" : "Off"), rgbPhase + 0.36f, rgbPulse);

        int searchY = blockSearchY();
        rounded(g, contentX, searchY, contentX + contentW, searchY + 28,
                blockSearchFocused ? 0xFF24384D : 0xFF182536);
        rgbGlowFrame(g, contentX, searchY, contentX + contentW, searchY + 28,
                rgbPhase + 0.31f, blockSearchFocused ? 0.95f * rgbPulse : 0.42f * rgbPulse);
        String searchLabel = blockSearch.isEmpty() ? "Search every registered block..." : blockSearch;
        int searchColor = blockSearch.isEmpty() ? 0xFF8192A8 : 0xFFF0F6FC;
        String clippedSearch = font.width(searchLabel) > contentW - 46
                ? font.plainSubstrByWidth(searchLabel, contentW - 52) + "…" : searchLabel;
        g.drawString(font, clippedSearch, contentX + 10, searchY + 10, searchColor, false);
        g.drawString(font, "×", contentX + contentW - 20, searchY + 9, 0xFFB6C5D6, false);

        List<String> filtered = filteredBlockIds();
        int selectedCount = (int) blockCatalog.stream().filter(ModuleRegistry.selectedBlocks::contains).count();
        String status = filtered.size() + " shown / " + blockCatalog.size() + " blocks    ·    "
                + selectedCount + " selected    ·    " + ModuleRegistry.blockEspRange + " block range";
        g.drawString(font, status, contentX, searchY + 37, 0xFF9AAABD, false);
        g.drawString(font, "Block lines also require Tracers enabled in the Visuals tab · loaded chunks only",
                contentX, searchY + 50, 0xFF71869D, false);

        int listY = blockListY();
        int itemGap = 8;
        int itemW = (contentW - itemGap * (BLOCK_COLUMNS - 1)) / BLOCK_COLUMNS;
        int pageSize = blockPageSize();
        int start = blockPage * pageSize;
        int end = Math.min(filtered.size(), start + pageSize);
        for (int i = start; i < end; i++) {
            int local = i - start;
            int col = local % BLOCK_COLUMNS;
            int row = local / BLOCK_COLUMNS;
            int x = contentX + col * (itemW + itemGap);
            int y = listY + row * BLOCK_ROW_STEP;
            String id = filtered.get(i);
            boolean active = ModuleRegistry.selectedBlocks.contains(id);
            String key = "block:" + id;
            float hover = animateHover(key, inside(pointerX, pointerY, x, y, itemW, BLOCK_ITEM_HEIGHT));
            float click = animateClick(key);
            int drawY = y + (int) Math.round(-hover * 1.5f - click * 2.5f);
            rounded(g, x, drawY + 2, x + itemW, drawY + BLOCK_ITEM_HEIGHT + 2, 0x50000000);
            rounded(g, x, drawY, x + itemW, drawY + BLOCK_ITEM_HEIGHT,
                    active ? 0xFF1D3B3C : (hover > 0.05f ? 0xFF24364A : 0xFF1A2636));
            rgbGlowFrame(g, x, drawY, x + itemW, drawY + BLOCK_ITEM_HEIGHT,
                    rgbPhase + local * 0.027f, (active ? 0.86f : 0.24f + hover * 0.25f) * rgbPulse);

            String label = (active ? "✓ " : "· ") + displayBlockName(id);
            if (font.width(label) > itemW - 18) label = font.plainSubstrByWidth(label, itemW - 26) + "…";
            g.drawString(font, label, x + 9, drawY + 11, active ? 0xFF72E6C0 : 0xFFCBD5E1, false);
            blockRows.add(new BlockRow(id, x, drawY, itemW, BLOCK_ITEM_HEIGHT));
        }

        if (filtered.isEmpty()) {
            g.drawString(font, "No blocks match that search.", contentX + 8, listY + 18, 0xFFFFA4A4, false);
        }

        int pageCount = Math.max(1, (filtered.size() + pageSize - 1) / pageSize);
        int footerY = blockFooterY();
        int buttonW = 64;
        drawPagerButton(g, contentX, footerY, buttonW, "PREV", blockPage > 0,
                rgbPhase + 0.08f, rgbPulse);
        String pageLabel = "PAGE " + (blockPage + 1) + " / " + pageCount;
        int pageLabelX = contentX + (contentW - font.width(pageLabel)) / 2;
        g.drawString(font, pageLabel, pageLabelX, footerY + 8, 0xFFB7C5D6, false);
        drawPagerButton(g, contentX + contentW - buttonW, footerY, buttonW, "NEXT",
                blockPage + 1 < pageCount, rgbPhase + 0.46f, rgbPulse);
        g.drawString(font, "Scroll over the list or use the arrows to change pages",
                contentX, footerY - 15, 0xFF718197, false);
    }

    private static final int[] HUD_PALETTE = {
            0xFF55DDF5, 0xFFB58CFF, 0xFFFF5FA2, 0xFF75E6A5,
            0xFFFFC857, 0xFFFF6B5F, 0xFF6D9EFF, 0xFFFFFFFF
    };
    private static final String[] HUD_PALETTE_NAMES = {
            "CYAN", "VIOLET", "ROSE", "MINT", "AMBER", "CORAL", "BLUE", "WHITE"
    };
    private static final String[] HUD_STYLE_NAMES = {"SLEEK", "MINIMAL", "NEON", "COMPACT", "ULTRA LITE"};
    private static final int[][] TRIGGER_DELAY_PRESETS = {
            {1, 1}, {2, 2}, {3, 3}, {1, 3}, {2, 4}, {3, 5}
    };


    private void renderCustomize(GuiGraphics g, int contentX, float rgbPhase, float rgbPulse) {
        int contentW = contentWidth(contentX);
        int top = categoryPanelsBottom() + 14;
        g.drawString(font, "APEX CUSTOMIZE", contentX, top, 0xFFF1F5FA, false);
        g.drawString(font, "Live HUD and first-person viewmodel controls · changes save automatically",
                contentX, top + 12, 0xFF8D9CB0, false);

        int tabY = top + 29;
        int tabGap = 8;
        int tabW = (contentW - tabGap * 2) / 3;
        int thirdTabW = contentW - tabW * 2 - tabGap * 2;
        drawEditorActionButton(g, "editor.hud", contentX, tabY, tabW, 25,
                "HUD EDITOR" + (editorPage == EditorPage.HUD ? "  •" : ""),
                rgbPhase, rgbPulse);
        drawEditorActionButton(g, "editor.viewmodel", contentX + tabW + tabGap, tabY,
                tabW, 25, "VIEWMODEL" + (editorPage == EditorPage.VIEWMODEL ? "  •" : ""),
                rgbPhase + 0.18f, rgbPulse);
        drawEditorActionButton(g, "editor.optimizers", contentX + (tabW + tabGap) * 2, tabY,
                thirdTabW, 25, "OPTIMIZERS" + (editorPage == EditorPage.OPTIMIZERS ? "  •" : ""),
                rgbPhase + 0.34f, rgbPulse);

        if (editorPage == EditorPage.HUD) {
            renderHudEditor(g, contentX, contentW, top + 65, rgbPhase, rgbPulse);
        } else if (editorPage == EditorPage.VIEWMODEL) {
            renderViewmodelEditor(g, contentX, contentW, top + 65, rgbPhase, rgbPulse);
        } else {
            renderOptimizerEditor(g, contentX, contentW, top + 65, rgbPhase, rgbPulse);
        }
    }

    private void renderHudEditor(GuiGraphics g, int contentX, int contentW, int top,
                                 float rgbPhase, float rgbPulse) {
        int gap = 8;
        int w = (contentW - gap * 2) / 3;
        drawEditorActionButton(g, "hud.modules", contentX, top, w, 27,
                "Active Modules: " + (ModuleRegistry.hudShowActiveModules ? "ON" : "OFF"), rgbPhase, rgbPulse);
        drawEditorActionButton(g, "hud.fps", contentX + w + gap, top, w, 27,
                "FPS: " + (ModuleRegistry.hudShowFps ? "ON" : "OFF"), rgbPhase + 0.08f, rgbPulse);
        drawEditorActionButton(g, "hud.ping", contentX + (w + gap) * 2, top, w, 27,
                "Ping: " + (ModuleRegistry.hudShowPing ? "ON" : "OFF"), rgbPhase + 0.16f, rgbPulse);

        int row2 = top + 34;
        drawEditorActionButton(g, "hud.coords", contentX, row2, w, 27,
                "Coordinates: " + (ModuleRegistry.hudShowCoordinates ? "ON" : "OFF"), rgbPhase + 0.24f, rgbPulse);
        drawEditorActionButton(g, "hud.direction", contentX + w + gap, row2, w, 27,
                "Direction: " + (ModuleRegistry.hudShowDirection ? "ON" : "OFF"), rgbPhase + 0.32f, rgbPulse);
        drawEditorActionButton(g, "hud.keys", contentX + (w + gap) * 2, row2, w, 27,
                "Keystrokes: " + (ModuleRegistry.hudShowKeystrokes ? "ON" : "OFF"), rgbPhase + 0.40f, rgbPulse);

        int row2b = top + 64;
        drawEditorActionButton(g, "hud.tps", contentX, row2b, w, 27,
                "Server TPS: " + (ModuleRegistry.hudShowTps ? "ON" : "OFF"), rgbPhase + 0.44f, rgbPulse);
        drawEditorActionButton(g, "hud.armor", contentX + w + gap, row2b, w, 27,
                "Armor: " + (ModuleRegistry.hudShowArmor ? "ON" : "OFF"), rgbPhase + 0.52f, rgbPulse);

        int row3 = top + 98;
        int halfW = (contentW - gap) / 2;
        drawEditorActionButton(g, "hud.style", contentX, row3, halfW, 27,
                "Style: " + HUD_STYLE_NAMES[Math.max(0, Math.min(4, ModuleRegistry.hudStyle))],
                rgbPhase + 0.12f, rgbPulse);
        drawEditorActionButton(g, "hud.animations", contentX + halfW + gap, row3, halfW, 27,
                "Animations: " + (ModuleRegistry.hudAnimations ? "ON" : "OFF"),
                rgbPhase + 0.28f, rgbPulse);

        int posY = top + 104;
        int posW = (contentW - gap) / 2;
        drawAdjustControl(g, "hud.modules.x", contentX, posY, posW, 29,
                "Modules X", Integer.toString(ModuleRegistry.hudX), rgbPhase, rgbPulse);
        drawAdjustControl(g, "hud.modules.y", contentX + posW + gap, posY, posW, 29,
                "Modules Y", Integer.toString(ModuleRegistry.hudY), rgbPhase + 0.1f, rgbPulse);
        int infoY = posY + 36;
        drawAdjustControl(g, "hud.info.x", contentX, infoY, posW, 29,
                "Info X", Integer.toString(ModuleRegistry.hudInfoX), rgbPhase + 0.2f, rgbPulse);
        drawAdjustControl(g, "hud.info.y", contentX + posW + gap, infoY, posW, 29,
                "Info Y", Integer.toString(ModuleRegistry.hudInfoY), rgbPhase + 0.3f, rgbPulse);

        int paletteY = infoY + 39;
        g.drawString(font, "HUD ACCENT", contentX, paletteY, 0xFFDCE5EF, false);
        int swatchGap = 8;
        int swatchW = (contentW - swatchGap * 3) / 4;
        for (int i = 0; i < HUD_PALETTE.length; i++) {
            int col = i % 4;
            int row = i / 4;
            int x = contentX + col * (swatchW + swatchGap);
            int y = paletteY + 14 + row * 30;
            boolean active = (ModuleRegistry.hudAccentColor & 0xFFFFFF) == (HUD_PALETTE[i] & 0xFFFFFF);
            rounded(g, x, y, x + swatchW, y + 25, active ? 0xFF293D52 : 0xFF182536);
            g.fill(x + 6, y + 5, x + 20, y + 19, HUD_PALETTE[i]);
            g.drawString(font, HUD_PALETTE_NAMES[i], x + 26, y + 8, 0xFFE2EAF3, false);
            rgbGlowFrame(g, x, y, x + swatchW, y + 25, rgbPhase + i * 0.08f,
                    active ? 0.95f * rgbPulse : 0.20f * rgbPulse);
            editorControls.add(new EditorControl("hud.palette." + i, x, y, swatchW, 25));
        }
        g.drawString(font, "TPS is not shown: the client has no dependable server TPS reading.",
                contentX, paletteY + 79, 0xFF77889D, false);
    }

    private void renderViewmodelEditor(GuiGraphics g, int contentX, int contentW, int top,
                                       float rgbPhase, float rgbPulse) {
        int gap = 8;
        int halfW = (contentW - gap) / 2;
        drawEditorActionButton(g, "vm.hand.main", contentX, top, halfW, 27,
                editingOffhand ? "MAIN HAND" : "MAIN HAND  •", rgbPhase, rgbPulse);
        drawEditorActionButton(g, "vm.hand.off", contentX + halfW + gap, top, halfW, 27,
                editingOffhand ? "OFFHAND  •" : "OFFHAND", rgbPhase + 0.16f, rgbPulse);

        int presetY = top + 34;
        int presetGap = 6;
        int presetW = (contentW - presetGap * 3) / 4;
        String[] presets = {"Default", "Low", "Raised", "Centered"};
        for (int i = 0; i < presets.length; i++) {
            String key = presets[i].toLowerCase(Locale.ROOT);
            drawEditorActionButton(g, "vm.preset." + key,
                    contentX + i * (presetW + presetGap), presetY, presetW, 25,
                    presets[i], rgbPhase + i * 0.09f, rgbPulse);
        }

        int controlGap = 8;
        int controlW = (contentW - controlGap * 2) / 3;
        int positionY = top + 69;
        drawViewmodelSlider(g, "x", "POSITION X", positionY, contentX, controlW, rgbPhase, rgbPulse);
        drawViewmodelSlider(g, "y", "POSITION Y", positionY, contentX + controlW + controlGap,
                controlW, rgbPhase + 0.08f, rgbPulse);
        drawViewmodelSlider(g, "z", "POSITION Z", positionY,
                contentX + (controlW + controlGap) * 2, controlW, rgbPhase + 0.16f, rgbPulse);

        int rotationY = positionY + 45;
        drawViewmodelSlider(g, "pitch", "PITCH", rotationY, contentX, controlW, rgbPhase + 0.12f, rgbPulse);
        drawViewmodelSlider(g, "yaw", "YAW", rotationY, contentX + controlW + controlGap,
                controlW, rgbPhase + 0.24f, rgbPulse);
        drawViewmodelSlider(g, "roll", "ROLL", rotationY,
                contentX + (controlW + controlGap) * 2, controlW, rgbPhase + 0.36f, rgbPulse);

        int scaleY = rotationY + 45;
        drawViewmodelSlider(g, "scale", "SCALE", scaleY, contentX, controlW, rgbPhase + 0.30f, rgbPulse);
package com.apex.client.gui;

import com.apex.client.ApexHud;
import com.apex.client.config.ClientConfig;
import com.apex.client.module.Module;
import com.apex.client.module.ModuleCategory;
import com.apex.client.module.ModuleRegistry;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.PrioritizeChunkUpdates;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.EnumSet;
import java.util.Set;

public final class ApexClientScreen extends Screen {
    private static final int BLOCK_COLUMNS = 3;
    private static final int BLOCK_ITEM_HEIGHT = 31;
    private static final int BLOCK_ROW_STEP = 38;

    private ModuleCategory selected = ModuleCategory.MOVEMENT;
    private final List<Row> rows = new ArrayList<>();
    private final List<BlockRow> blockRows = new ArrayList<>();
    private final Map<String, Float> hoverAmounts = new HashMap<>();
    private final Map<String, Float> clickAmounts = new HashMap<>();
    private List<String> blockCatalog = List.of();
    private List<String> filteredBlockCache = List.of();
    private String lastFilteredQuery;
    private String blockSearch = "";
    private boolean blockSearchFocused;
    private final Set<ModuleCategory> expandedCategories = EnumSet.of(ModuleCategory.MOVEMENT);
    private int blockPage;
    private int panelX, panelY, panelW, panelH;
    private double pointerX, pointerY;

    private record Row(Module module, int x, int y, int w, int h) {}
    private record BlockRow(String id, int x, int y, int w, int h) {}
    private record EditorControl(String action, int x, int y, int w, int h) {}
    private record EditorSlider(String property, int x, int y, int w, int h,
                                int trackX, int trackW, float min, float max) {}
    private enum EditorPage { HUD, VIEWMODEL, OPTIMIZERS }
    private final List<EditorControl> editorControls = new ArrayList<>();
    private final List<EditorSlider> editorSliders = new ArrayList<>();
    private EditorSlider activeSlider;
    private EditorPage editorPage = EditorPage.HUD;
    private boolean editingOffhand;
    private boolean editorWorkspace;
    private boolean editorMenuOpen;
    private int selectedHudWidget = ApexHud.WIDGET_FPS;
    private int editorScroll;

    public ApexClientScreen() { super(Component.literal("Apex Client")); }

    /** Prevent Minecraft's default screen background from requesting blur. */
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        // Intentionally empty: this screen draws its own dim background in render().
    }

    /** Extra guard: never allow the vanilla blur pass to run for this screen. */
    @Override
    protected void renderBlurredBackground(GuiGraphics g) {
        // Intentionally empty.
    }

    @Override
    protected void init() {
        // The category panels float directly over the world; no enclosing window.
        panelX = 0;
        panelY = 0;
        panelW = width;
        panelH = height;

        // Use the live block registry, so vanilla blocks and blocks added by loaded mods
        // are all selectable without maintaining a manually curated list.
        blockCatalog = BuiltInRegistries.BLOCK.keySet().stream()
                .map(Object::toString)
                .filter(id -> !id.equals("minecraft:air")
                        && !id.equals("minecraft:cave_air")
                        && !id.equals("minecraft:void_air"))
                .sorted()
                .toList();
        lastFilteredQuery = null;
        clampBlockPage();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        pointerX = mouseX;
        pointerY = mouseY;
        // Do not call renderBackground or super.render: both can request Minecraft's global blur.
        // The menu intentionally has no full-screen tint or enclosing panel.
        rows.clear();
        blockRows.clear();
        editorControls.clear();
        editorSliders.clear();
        long now = System.currentTimeMillis();
        float rgbPhase = (now % 7000L) / 7000.0f;
        float rgbPulse = 0.82f + 0.18f * (0.5f + 0.5f * (float) Math.sin(now / 420.0));

        if (editorWorkspace) {
            renderEditorWorkspace(g, mouseX, mouseY, rgbPhase, rgbPulse);
            return;
        }

        int gridX = 16;
        int gridY = 16;
        int gap = 8;
        int categoryCount = ModuleCategory.values().length;
        int columnWidth = Math.max(112, (panelW - 32 - gap * (categoryCount - 1)) / categoryCount);
        int index = 0;
        for (ModuleCategory category : ModuleCategory.values()) {
            int x = gridX + index * (columnWidth + gap);
            int headerY = gridY;
            int moduleY = headerY + 38;
            List<Module> modules = ModuleRegistry.in(category);
            boolean expanded = expandedCategories.contains(category);
            int panelBottom = expanded ? moduleY + modules.size() * 29 + 6 : moduleY;
            rounded(g, x, headerY, x + columnWidth, headerY + 34, 0xFF172638);
            rgbGlowFrame(g, x, headerY, x + columnWidth, headerY + 34,
                    rgbPhase + index * 0.09f, 0.78f * rgbPulse);
            String title = category.title.toUpperCase(Locale.ROOT);
            g.drawString(font, title, x + 9, headerY + 12, 0xFFEAF4FC, false);
            g.drawString(font, expanded ? "−" : "+", x + columnWidth - 17,
                    headerY + 11, 0xFF65E4FF, false);
            if (expanded) {
                rounded(g, x, moduleY, x + columnWidth, panelBottom, 0xB91A2B3D);
                for (int moduleIndex = 0; moduleIndex < modules.size(); moduleIndex++) {
                    Module module = modules.get(moduleIndex);
                    int rowY = moduleY + moduleIndex * 29;
                    boolean hovered = inside(mouseX, mouseY, x + 2, rowY, columnWidth - 4, 27);
                    float hover = animateHover("module:" + module.name(), hovered);
                    int bg = module.enabled() ? 0xFF24505B
                            : (hover > 0.05f ? 0xFF263B50 : 0xFF1C3042);
                    rounded(g, x + 3, rowY, x + columnWidth - 3, rowY + 26, bg);
                    String label = module.name();
                    int maxLabelWidth = columnWidth - 42;
                    if (font.width(label) > maxLabelWidth) {
                        label = font.plainSubstrByWidth(label, maxLabelWidth - 8) + "…";
                    }
                    g.drawString(font, label, x + 10, rowY + 9, 0xFFF0F5FA, false);
                    int toggleColor = module.enabled() ? 0xFF55DDF5 : 0xFF566579;
                    rounded(g, x + columnWidth - 25, rowY + 7,
                            x + columnWidth - 10, rowY + 19, toggleColor);
                    rows.add(new Row(module, x + 3, rowY, columnWidth - 6, 26));
                }
            }
            index++;
        }

        // Category-specific configuration lives below the floating dropdowns.
        if (selected == ModuleCategory.BLOCKS) {
            renderBlockPicker(g, 16, rgbPhase, rgbPulse);
        } else if (selected == ModuleCategory.CUSTOMIZE) {
            renderCustomize(g, 16, rgbPhase, rgbPulse);
        }
        renderHamburgerMenu(g, rgbPhase, rgbPulse);
    }



    private int hamburgerX() { return Math.max(8, width - 48); }
    private int hamburgerY() { return 16; }

    private void renderHamburgerMenu(GuiGraphics g, float phase, float pulse) {
        int x = hamburgerX(), y = hamburgerY();
        rounded(g, x, y, x + 36, y + 36, editorMenuOpen ? 0xFFFF4D9D : 0xD91A1727);
        drawPinkBorder(g, x, y, x + 36, y + 36, editorMenuOpen ? 0xFFFFB5D9 : 0xCCFF4D9D);
        for (int line = 0; line < 3; line++) {
            int yy = y + 10 + line * 8;
            g.fill(x + 9, yy, x + 27, yy + 2, 0xFFF8F4FA);
        }
        editorControls.add(new EditorControl("launcher.toggle", x, y, 36, 36));
        if (!editorMenuOpen) return;
        int menuW = Math.min(196, Math.max(156, width - 24));
        int menuH = 42, gap = 7;
        int menuX = Math.max(12, width - menuW - 12), menuY = y + 44;
        drawLauncherOption(g, "launcher.hud", menuX, menuY, menuW, menuH,
                "HUD", "Independent screen widgets", "modules");
        drawLauncherOption(g, "launcher.viewmodel", menuX, menuY + menuH + gap, menuW, menuH,
                "VIEWMODELS", "Hand position and animation", "viewmodel");
        drawLauncherOption(g, "launcher.optimizers", menuX, menuY + (menuH + gap) * 2, menuW, menuH,
                "OPTIMIZERS", "Client performance", "settings");
    }

    private void drawLauncherOption(GuiGraphics g, String action, int x, int y, int w, int h,
                                    String title, String subtitle, String icon) {
        boolean hovered = inside(pointerX, pointerY, x, y, w, h);
        rounded(g, x, y, x + w, y + h, hovered ? 0xF02A1B31 : 0xE51A1727);
        g.fill(x, y + 5, x + 3, y + h - 5, 0xFFFF4D9D);
        drawVectorIcon(g, icon, x + 9, y + 10, 22, 0xFFFF78B6);
        g.drawString(font, title, x + 40, y + 8, 0xFFF8F4FA, false);
        g.drawString(font, subtitle, x + 40, y + 23, 0xFFBBAFC2, false);
        drawPinkBorder(g, x, y, x + w, y + h, hovered ? 0xFFFF74B6 : 0x88FF4D9D);
        editorControls.add(new EditorControl(action, x, y, w, h));
    }

    private void renderEditorWorkspace(GuiGraphics g, int mouseX, int mouseY, float phase, float pulse) {
        g.fill(0, 0, width, height, 0x85050913);
        int left = 18, top = 12, right = width - 18;
        rounded(g, left, top, right, top + 54, 0xD31D1728);
        drawPinkBorder(g, left, top, right, top + 54, 0xBBFF4D9D);
        rounded(g, 30, 22, 60, 44, 0xFFFF4D9D);
        drawVectorIcon(g, "apex", 34, 26, 22, 0xFFFFFFFF);
        g.drawString(font, "APEX", 70, 19, 0xFFFFF7FB, false);
        g.drawString(font, "CLIENT EDITOR", 70, 33, 0xFFBBAFC2, false);

        int tabGap = 7;
        int tabW = Math.min(132, Math.max(82, (width - 430) / 3));
        int tabX = Math.max(220, (width - (tabW * 3 + tabGap * 2)) / 2);
        drawWorkspaceTab(g, "workspace.hud", tabX, 23, tabW, "HUD",
                editorPage == EditorPage.HUD, "modules");
        drawWorkspaceTab(g, "workspace.viewmodel", tabX + tabW + tabGap, 23, tabW, "VIEWMODELS",
                editorPage == EditorPage.VIEWMODEL, "viewmodel");
        drawWorkspaceTab(g, "workspace.optimizers", tabX + (tabW + tabGap) * 2, 23, tabW, "OPTIMIZERS",
                editorPage == EditorPage.OPTIMIZERS, "settings");
        drawWorkspaceIconButton(g, "workspace.back", right - 34, 22, 26, "back");

        String title = switch (editorPage) {
            case HUD -> "HUD WIDGETS";
            case VIEWMODEL -> "VIEWMODEL STUDIO";
            case OPTIMIZERS -> "CLIENT OPTIMIZERS";
        };
        String subtitle = switch (editorPage) {
            case HUD -> "Enable, position and tune every widget independently.";
            case VIEWMODEL -> "Fine tune each hand and its swing animation.";
            case OPTIMIZERS -> "Change real Minecraft graphics and chunk settings.";
        };
        g.drawString(font, title, 28, 80, 0xFFFFF7FB, false);
        g.drawString(font, subtitle, 28, 95, 0xFFBCAFC2, false);

        int clipTop = 116;
        g.enableScissor(18, clipTop, width - 18, height - 14);
        int contentY = clipTop + 10 - editorScroll;
        if (editorPage == EditorPage.HUD) renderWorkspaceHud(g, contentY);
        else if (editorPage == EditorPage.VIEWMODEL) renderViewmodelEditor(g, 28, width - 56, contentY, 0, 1);
        else renderOptimizerEditor(g, 28, width - 56, contentY, 0, 1);
        g.disableScissor();
        if (workspaceMaxScroll() > 0) g.drawString(font, "SCROLL FOR MORE", 28, height - 10, 0xFFAA9BAF, false);
    }

    private void drawWorkspaceTab(GuiGraphics g, String action, int x, int y, int w, String label,
                                  boolean active, String icon) {
        rounded(g, x, y, x + w, y + 28, active ? 0xFFFF4D9D : 0xB52B2435);
        if (active) drawPinkBorder(g, x, y, x + w, y + 28, 0xFFFFB6D9);
        drawVectorIcon(g, icon, x + 7, y + 6, 16, active ? 0xFFFFFFFF : 0xFFD8C9D8);
        g.drawString(font, label, x + 28, y + 10, 0xFFF9F3F9, false);
        editorControls.add(new EditorControl(action, x, y, w, 28));
    }

    private void drawWorkspaceIconButton(GuiGraphics g, String action, int x, int y, int size, String icon) {
        rounded(g, x, y, x + size, y + size, 0xAA2A2031);
        drawVectorIcon(g, icon, x + 5, y + 5, size - 10, 0xFFFF80B9);
        editorControls.add(new EditorControl(action, x, y, size, size));
    }

    private int workspaceColumns() {
        if (width < 620) return 2;
        if (width < 900) return 3;
        if (width < 1160) return 4;
        return 5;
    }

    private int workspaceMaxScroll() {
        int cols = workspaceColumns();
        int contentHeight = editorPage == EditorPage.HUD
                ? ((ModuleRegistry.HUD_WIDGET_COUNT + cols - 1) / cols) * 86 + 106
                : editorPage == EditorPage.VIEWMODEL ? 420 : 380;
        return Math.max(0, contentHeight - Math.max(140, height - 160));
    }

    private void renderWorkspaceHud(GuiGraphics g, int y) {
        String[] titles = {"Active Modules", "FPS Counter", "Ping", "Coordinates",
                "Server TPS", "Direction", "Keystrokes", "Armor"};
        String[] descriptions = {"Show enabled modules", "Current client frame rate", "Connection latency",
                "Player XYZ position", "Estimate from server time packets", "Facing direction",
                "W / A / S / D display", "Current armor points"};
        String[] icons = {"modules", "fps", "ping", "coords", "tps", "direction", "keys", "armor"};
        int cols = workspaceColumns(), gap = 10, cardH = 76;
        int cardW = (width - 56 - gap * (cols - 1)) / cols;
        for (int widget = 0; widget < ModuleRegistry.HUD_WIDGET_COUNT; widget++) {
            int row = widget / cols, col = widget % cols;
            int x = 28 + col * (cardW + gap);
            int cardY = y + row * (cardH + 10);
            drawHudWidgetCard(g, x, cardY, cardW, cardH, widget,
                    titles[widget], descriptions[widget], icons[widget]);
        }
        int rows = (ModuleRegistry.HUD_WIDGET_COUNT + cols - 1) / cols;
        renderHudWidgetSettings(g, 28, y + rows * (cardH + 10) + 2, width - 56);
    }

    private void drawHudWidgetCard(GuiGraphics g, int x, int y, int w, int h, int widget,
                                   String title, String description, String icon) {
        boolean enabled = hudWidgetEnabled(widget);
        rounded(g, x, y, x + w, y + h, 0xD51D1828);
        drawPinkBorder(g, x, y, x + w, y + h, enabled ? 0xDFFF4D9D : 0x667F607B);
        rounded(g, x + 9, y + 10, x + 43, y + 44, enabled ? 0xFF5A2044 : 0xFF302536);
        drawVectorIcon(g, icon, x + 15, y + 16, 22, enabled ? 0xFFFF75B4 : 0xFFB7A5B7);
        g.drawString(font, title, x + 51, y + 11, 0xFFF8F3F8, false);
        String clipped = font.width(description) > w - 62
                ? font.plainSubstrByWidth(description, Math.max(20, w - 68)) + "…" : description;
        g.drawString(font, clipped, x + 51, y + 27, 0xFFBFB2C3, false);
        int tx = x + w - 43, ty = y + 13;
        rounded(g, tx, ty, tx + 32, ty + 17, enabled ? 0xFFFF4D9D : 0xFF55485A);
        int knobX = enabled ? tx + 18 : tx + 2;
        rounded(g, knobX, ty + 2, knobX + 13, ty + 15, 0xFFFFF8FC);
        int sx = x + w - 29, sy = y + h - 28;
        rounded(g, sx, sy, sx + 20, sy + 20, 0xFF392336);
        drawVectorIcon(g, "settings", sx + 3, sy + 3, 14, 0xFFFF8AC0);
        editorControls.add(new EditorControl("hud.widget.toggle." + widget, x, y, w, h));
        editorControls.add(new EditorControl("hud.widget.settings." + widget, sx, sy, 20, 20));
    }

    private boolean hudWidgetEnabled(int widget) {
        return switch (widget) {
            case ApexHud.WIDGET_MODULES -> ModuleRegistry.hudShowActiveModules;
            case ApexHud.WIDGET_FPS -> ModuleRegistry.hudShowFps;
            case ApexHud.WIDGET_PING -> ModuleRegistry.hudShowPing;
            case ApexHud.WIDGET_COORDS -> ModuleRegistry.hudShowCoordinates;
            case ApexHud.WIDGET_TPS -> ModuleRegistry.hudShowTps;
            case ApexHud.WIDGET_DIRECTION -> ModuleRegistry.hudShowDirection;
            case ApexHud.WIDGET_KEYS -> ModuleRegistry.hudShowKeystrokes;
            case ApexHud.WIDGET_ARMOR -> ModuleRegistry.hudShowArmor;
            default -> false;
        };
    }

    private void toggleHudWidget(int widget) {
        switch (widget) {
            case ApexHud.WIDGET_MODULES -> ModuleRegistry.hudShowActiveModules = !ModuleRegistry.hudShowActiveModules;
            case ApexHud.WIDGET_FPS -> ModuleRegistry.hudShowFps = !ModuleRegistry.hudShowFps;
            case ApexHud.WIDGET_PING -> ModuleRegistry.hudShowPing = !ModuleRegistry.hudShowPing;
            case ApexHud.WIDGET_COORDS -> ModuleRegistry.hudShowCoordinates = !ModuleRegistry.hudShowCoordinates;
            case ApexHud.WIDGET_TPS -> ModuleRegistry.hudShowTps = !ModuleRegistry.hudShowTps;
            case ApexHud.WIDGET_DIRECTION -> ModuleRegistry.hudShowDirection = !ModuleRegistry.hudShowDirection;
            case ApexHud.WIDGET_KEYS -> ModuleRegistry.hudShowKeystrokes = !ModuleRegistry.hudShowKeystrokes;
            case ApexHud.WIDGET_ARMOR -> ModuleRegistry.hudShowArmor = !ModuleRegistry.hudShowArmor;
        }
    }

    private int parseWidgetIndex(String action) {
        try { return Integer.parseInt(action.substring(action.lastIndexOf('.') + 1)); }
        catch (NumberFormatException ignored) { return -1; }
    }

    private void renderHudWidgetSettings(GuiGraphics g, int x, int y, int w) {
        int selected = Math.max(0, Math.min(ModuleRegistry.HUD_WIDGET_COUNT - 1, selectedHudWidget));
        String[] labels = {"Active Modules", "FPS", "Ping", "Coordinates", "Server TPS",
                "Direction", "Keystrokes", "Armor"};
        rounded(g, x, y, x + w, y + 82, 0xD51C1727);
        drawPinkBorder(g, x, y, x + w, y + 82, 0xAAFF4D9D);
        drawVectorIcon(g, "settings", x + 10, y + 10, 20, 0xFFFF75B4);
        g.drawString(font, labels[selected] + " POSITION", x + 38, y + 9, 0xFFFFF4FA, false);
        int buttonW = Math.min(72, Math.max(50, (w - 204) / 4));
        int gap = 7, bx = x + 38, by = y + 35;
        drawPositionButton(g, "hud.widget.pos." + selected + ".x.minus", bx, by, buttonW, "X −");
        drawPositionButton(g, "hud.widget.pos." + selected + ".x.plus", bx + buttonW + gap, by, buttonW, "X +");
        drawPositionButton(g, "hud.widget.pos." + selected + ".y.minus", bx + (buttonW + gap) * 2, by, buttonW, "Y −");
        drawPositionButton(g, "hud.widget.pos." + selected + ".y.plus", bx + (buttonW + gap) * 3, by, buttonW, "Y +");
        int dragW = Math.min(132, w / 3);
        drawWorkspaceAction(g, "hud.drag", x + w - dragW - 8, by, dragW, 28, "DRAG LAYOUT", "viewmodel");
        g.drawString(font, "X " + ModuleRegistry.hudWidgetX[selected] + "   Y " + ModuleRegistry.hudWidgetY[selected]
                + "  ·  Drag widgets directly in-game.", x + 38, y + 68, 0xFFBDAFC4, false);
    }

    private void drawPositionButton(GuiGraphics g, String action, int x, int y, int w, String label) {
        rounded(g, x, y, x + w, y + 28, 0xFF302236);
        drawPinkBorder(g, x, y, x + w, y + 28, 0x88FF4D9D);
        g.drawString(font, label, x + (w - font.width(label)) / 2, y + 9, 0xFFF6EDF5, false);
        editorControls.add(new EditorControl(action, x, y, w, 28));
    }

    private void drawWorkspaceAction(GuiGraphics g, String action, int x, int y, int w, int h,
                                     String label, String icon) {
        rounded(g, x, y, x + w, y + h, 0xFFFF4D9D);
        drawVectorIcon(g, icon, x + 7, y + 6, 16, 0xFFFFFFFF);
        g.drawString(font, label, x + 28, y + 10, 0xFFFFFFFF, false);
        editorControls.add(new EditorControl(action, x, y, w, h));
    }

    private void drawPinkBorder(GuiGraphics g, int x1, int y1, int x2, int y2, int color) {
        g.fill(x1 + 5, y1, x2 - 5, y1 + 1, color);
        g.fill(x1 + 5, y2 - 1, x2 - 5, y2, color);
        g.fill(x1, y1 + 5, x1 + 1, y2 - 5, color);
        g.fill(x2 - 1, y1 + 5, x2, y2 - 5, color);
        g.fill(x1 + 2, y1 + 2, x1 + 5, y1 + 3, color);
        g.fill(x2 - 5, y1 + 2, x2 - 2, y1 + 3, color);
        g.fill(x1 + 2, y2 - 3, x1 + 5, y2 - 2, color);
        g.fill(x2 - 5, y2 - 3, x2 - 2, y2 - 2, color);
    }

    private void drawVectorIcon(GuiGraphics g, String icon, int x, int y, int size, int color) {
        int cx = x + size / 2, cy = y + size / 2, t = Math.max(1, size / 10);
        switch (icon) {
            case "fps" -> {
                drawCircle(g, cx, cy + 2, size / 2 - 3, color, 18, t);
                drawIconLine(g, cx, cy + 2, cx + size / 4, cy - size / 5, color, t + 1);
            }
            case "coords" -> {
                drawIconLine(g, cx, y + 2, cx, y + size - 2, color, t);
                drawIconLine(g, x + 2, cy, x + size - 2, cy, color, t);
                drawIconLine(g, x + 5, y + 5, x + 9, y + 5, color, t);
                drawIconLine(g, x + 5, y + 5, x + 5, y + 9, color, t);
                drawIconLine(g, x + size - 5, y + size - 5, x + size - 9, y + size - 5, color, t);
                drawIconLine(g, x + size - 5, y + size - 5, x + size - 5, y + size - 9, color, t);
            }
            case "ping" -> {
                int bw = Math.max(2, size / 6), gap = Math.max(2, size / 12);
                for (int i = 0; i < 4; i++) {
                    int bh = 4 + i * Math.max(2, size / 6);
                    g.fill(x + 2 + i * (bw + gap), y + size - bh - 2,
                            x + 2 + i * (bw + gap) + bw, y + size - 2, color);
                }
            }
            case "tps" -> {
                drawCircle(g, cx, cy, size / 2 - 3, color, 20, t);
                drawIconLine(g, cx, cy, cx, y + 5, color, t);
                drawIconLine(g, cx, cy, x + size - 5, cy + 2, color, t);
            }
            case "direction", "back" -> {
                drawIconLine(g, cx, y + 2, x + size - 3, cy, color, t);
                drawIconLine(g, x + size - 3, cy, cx, y + size - 2, color, t);
                drawIconLine(g, cx, y + size - 2, x + 3, cy, color, t);
                drawIconLine(g, x + 3, cy, cx, y + 2, color, t);
            }
            case "keys" -> {
                drawPinkBorder(g, x + 1, y + 3, x + size - 1, y + size - 3, color);
                for (int r = 0; r < 2; r++) for (int c = 0; c < 3; c++) {
                    int bx = x + 4 + c * Math.max(4, size / 4);
                    int by = y + 6 + r * Math.max(5, size / 3);
                    g.fill(bx, by, bx + 3, by + 3, color);
                }
            }
            case "modules" -> {
                g.fill(x + 3, y + 4, x + size - 3, y + 7, color);
                g.fill(x + 3, y + 10, x + size - 3, y + 13, color);
                g.fill(x + 3, y + 16, x + size - 3, y + 19, color);
                g.fill(x + 3, y + 4, x + 6, y + 19, color);
            }
            case "armor" -> {
                drawIconLine(g, cx, y + 2, x + size - 4, y + 6, color, t + 1);
                drawIconLine(g, x + size - 4, y + 6, x + size - 6, y + size - 6, color, t + 1);
                drawIconLine(g, x + size - 6, y + size - 6, cx, y + size - 2, color, t + 1);
                drawIconLine(g, cx, y + size - 2, x + 6, y + size - 6, color, t + 1);
                drawIconLine(g, x + 6, y + size - 6, x + 4, y + 6, color, t + 1);
                drawIconLine(g, x + 4, y + 6, cx, y + 2, color, t + 1);
            }
            case "viewmodel", "hand" -> {
                g.fill(x + 3, y + size / 2, x + size - 5, y + size - 4, color);
                g.fill(x + size - 9, y + 3, x + size - 5, y + size / 2 + 3, color);
                g.fill(x + size - 13, y + 2, x + size - 10, y + size / 2, color);
                g.fill(x + size - 17, y + 4, x + size - 14, y + size / 2, color);
            }
            case "settings" -> {
                drawCircle(g, cx, cy, size / 3, color, 16, t + 1);
                drawCircle(g, cx, cy, Math.max(2, size / 7), color, 12, t);
                for (int a = 0; a < 8; a++) {
                    double angle = Math.PI * a / 4.0;
                    drawIconLine(g, cx + (int) (Math.cos(angle) * (size / 3 - 1)),
                            cy + (int) (Math.sin(angle) * (size / 3 - 1)),
                            cx + (int) (Math.cos(angle) * (size / 2 - 1)),
                            cy + (int) (Math.sin(angle) * (size / 2 - 1)), color, t + 1);
                }
            }
            case "apex" -> {
                drawIconLine(g, x + 2, y + size - 2, cx, y + 2, color, t + 2);
                drawIconLine(g, cx, y + 2, x + size - 2, y + size - 2, color, t + 2);
                drawIconLine(g, x + size / 3, cy, x + size * 2 / 3, cy, color, t);
            }
            default -> {
                drawCircle(g, cx, cy, size / 3, color, 16, t);
                g.fill(cx - 2, cy - 2, cx + 3, cy + 3, color);
            }
        }
    }

    private void drawCircle(GuiGraphics g, int cx, int cy, int radius, int color, int points, int thickness) {
        int lastX = cx + radius, lastY = cy;
        for (int i = 1; i <= points; i++) {
            double angle = Math.PI * 2.0 * i / points;
            int nx = cx + (int) Math.round(Math.cos(angle) * radius);
            int ny = cy + (int) Math.round(Math.sin(angle) * radius);
            drawIconLine(g, lastX, lastY, nx, ny, color, thickness);
            lastX = nx;
            lastY = ny;
        }
    }

    private void drawIconLine(GuiGraphics g, int x1, int y1, int x2, int y2, int color, int thickness) {
        int steps = Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1));
        if (steps == 0) {
            g.fill(x1, y1, x1 + thickness, y1 + thickness, color);
            return;
        }
        for (int i = 0; i <= steps; i++) {
            int px = x1 + (x2 - x1) * i / steps;
            int py = y1 + (y2 - y1) * i / steps;
            g.fill(px - thickness / 2, py - thickness / 2,
                    px + (thickness + 1) / 2, py + (thickness + 1) / 2, color);
        }
    }

    private int contentWidth(int contentX) {
        return Math.max(1, panelW - 34 - contentX);
    }

    /** Bottom edge of the currently expanded dropdown, including its module rows. */
    private int categoryPanelsBottom() {
        int bottom = 16 + 34;
        int moduleY = 16 + 38;
        for (ModuleCategory category : ModuleCategory.values()) {
            if (!expandedCategories.contains(category)) continue;
            bottom = Math.max(bottom, moduleY + ModuleRegistry.in(category).size() * 29 + 6);
        }
        return bottom;
    }

    private int blockSettingsY() { return categoryPanelsBottom() + 14; }
    private int blockSearchY() { return blockSettingsY() + 28; }
    private int blockListY() { return blockSearchY() + 61; }
    private int blockFooterY() { return panelY + panelH - 29; }

    private int[] blockControlWidths(int contentW) {
        int available = Math.max(4, contentW - 18);
        int gap = 6;
        int width = (available - gap * 3) / 4;
        int first = width;
        int second = width;
        int third = width;
        int fourth = available - first - second - third - gap * 3;
        return new int[]{first, second, third, Math.max(1, fourth)};
    }

    private void renderBlockPicker(GuiGraphics g, int contentX, float rgbPhase, float rgbPulse) {
        int contentW = contentWidth(contentX);
        int settingsY = blockSettingsY();

        int[] widths = blockControlWidths(contentW);
        int gap = 6;
        int colorX = contentX;
        int outlineX = colorX + widths[0] + gap;
        int rangeX = outlineX + widths[1] + gap;
        int linesX = rangeX + widths[2] + gap;
        drawSettingButton(g, colorX, settingsY, widths[0], 24,
                "Color: " + ModuleRegistry.blockEspColorName(), rgbPhase, rgbPulse);
        drawSettingButton(g, outlineX, settingsY, widths[1], 24,
                "Outline: " + String.format(Locale.ROOT, "%.1f", ModuleRegistry.outlineWidth), rgbPhase + 0.12f, rgbPulse);
        drawSettingButton(g, rangeX, settingsY, widths[2], 24,
                "Range: " + ModuleRegistry.blockEspRange + " / 128", rgbPhase + 0.24f, rgbPulse);
        drawSettingButton(g, linesX, settingsY, widths[3], 24,
                "Block Lines: " + (ModuleRegistry.blockEspTracers ? "On" : "Off"), rgbPhase + 0.36f, rgbPulse);

        int searchY = blockSearchY();
        rounded(g, contentX, searchY, contentX + contentW, searchY + 28,
                blockSearchFocused ? 0xFF24384D : 0xFF182536);
        rgbGlowFrame(g, contentX, searchY, contentX + contentW, searchY + 28,
                rgbPhase + 0.31f, blockSearchFocused ? 0.95f * rgbPulse : 0.42f * rgbPulse);
        String searchLabel = blockSearch.isEmpty() ? "Search every registered block..." : blockSearch;
        int searchColor = blockSearch.isEmpty() ? 0xFF8192A8 : 0xFFF0F6FC;
        String clippedSearch = font.width(searchLabel) > contentW - 46
                ? font.plainSubstrByWidth(searchLabel, contentW - 52) + "…" : searchLabel;
        g.drawString(font, clippedSearch, contentX + 10, searchY + 10, searchColor, false);
        g.drawString(font, "×", contentX + contentW - 20, searchY + 9, 0xFFB6C5D6, false);

        List<String> filtered = filteredBlockIds();
        int selectedCount = (int) blockCatalog.stream().filter(ModuleRegistry.selectedBlocks::contains).count();
        String status = filtered.size() + " shown / " + blockCatalog.size() + " blocks    ·    "
                + selectedCount + " selected    ·    " + ModuleRegistry.blockEspRange + " block range";
        g.drawString(font, status, contentX, searchY + 37, 0xFF9AAABD, false);
        g.drawString(font, "Block lines also require Tracers enabled in the Visuals tab · loaded chunks only",
                contentX, searchY + 50, 0xFF71869D, false);

        int listY = blockListY();
        int itemGap = 8;
        int itemW = (contentW - itemGap * (BLOCK_COLUMNS - 1)) / BLOCK_COLUMNS;
        int pageSize = blockPageSize();
        int start = blockPage * pageSize;
        int end = Math.min(filtered.size(), start + pageSize);
        for (int i = start; i < end; i++) {
            int local = i - start;
            int col = local % BLOCK_COLUMNS;
            int row = local / BLOCK_COLUMNS;
            int x = contentX + col * (itemW + itemGap);
            int y = listY + row * BLOCK_ROW_STEP;
            String id = filtered.get(i);
            boolean active = ModuleRegistry.selectedBlocks.contains(id);
            String key = "block:" + id;
            float hover = animateHover(key, inside(pointerX, pointerY, x, y, itemW, BLOCK_ITEM_HEIGHT));
            float click = animateClick(key);
            int drawY = y + (int) Math.round(-hover * 1.5f - click * 2.5f);
            rounded(g, x, drawY + 2, x + itemW, drawY + BLOCK_ITEM_HEIGHT + 2, 0x50000000);
            rounded(g, x, drawY, x + itemW, drawY + BLOCK_ITEM_HEIGHT,
                    active ? 0xFF1D3B3C : (hover > 0.05f ? 0xFF24364A : 0xFF1A2636));
            rgbGlowFrame(g, x, drawY, x + itemW, drawY + BLOCK_ITEM_HEIGHT,
                    rgbPhase + local * 0.027f, (active ? 0.86f : 0.24f + hover * 0.25f) * rgbPulse);

            String label = (active ? "✓ " : "· ") + displayBlockName(id);
            if (font.width(label) > itemW - 18) label = font.plainSubstrByWidth(label, itemW - 26) + "…";
            g.drawString(font, label, x + 9, drawY + 11, active ? 0xFF72E6C0 : 0xFFCBD5E1, false);
            blockRows.add(new BlockRow(id, x, drawY, itemW, BLOCK_ITEM_HEIGHT));
        }

        if (filtered.isEmpty()) {
            g.drawString(font, "No blocks match that search.", contentX + 8, listY + 18, 0xFFFFA4A4, false);
        }

        int pageCount = Math.max(1, (filtered.size() + pageSize - 1) / pageSize);
        int footerY = blockFooterY();
        int buttonW = 64;
        drawPagerButton(g, contentX, footerY, buttonW, "PREV", blockPage > 0,
                rgbPhase + 0.08f, rgbPulse);
        String pageLabel = "PAGE " + (blockPage + 1) + " / " + pageCount;
        int pageLabelX = contentX + (contentW - font.width(pageLabel)) / 2;
        g.drawString(font, pageLabel, pageLabelX, footerY + 8, 0xFFB7C5D6, false);
        drawPagerButton(g, contentX + contentW - buttonW, footerY, buttonW, "NEXT",
                blockPage + 1 < pageCount, rgbPhase + 0.46f, rgbPulse);
        g.drawString(font, "Scroll over the list or use the arrows to change pages",
                contentX, footerY - 15, 0xFF718197, false);
    }

    private static final int[] HUD_PALETTE = {
            0xFF55DDF5, 0xFFB58CFF, 0xFFFF5FA2, 0xFF75E6A5,
            0xFFFFC857, 0xFFFF6B5F, 0xFF6D9EFF, 0xFFFFFFFF
    };
    private static final String[] HUD_PALETTE_NAMES = {
            "CYAN", "VIOLET", "ROSE", "MINT", "AMBER", "CORAL", "BLUE", "WHITE"
    };
    private static final String[] HUD_STYLE_NAMES = {"SLEEK", "MINIMAL", "NEON", "COMPACT", "ULTRA LITE"};
    private static final int[][] TRIGGER_DELAY_PRESETS = {
            {1, 1}, {2, 2}, {3, 3}, {1, 3}, {2, 4}, {3, 5}
    };


    private void renderCustomize(GuiGraphics g, int contentX, float rgbPhase, float rgbPulse) {
        int contentW = contentWidth(contentX);
        int top = categoryPanelsBottom() + 14;
        g.drawString(font, "APEX CUSTOMIZE", contentX, top, 0xFFF1F5FA, false);
        g.drawString(font, "Live HUD and first-person viewmodel controls · changes save automatically",
                contentX, top + 12, 0xFF8D9CB0, false);

        int tabY = top + 29;
        int tabGap = 8;
        int tabW = (contentW - tabGap * 2) / 3;
        int thirdTabW = contentW - tabW * 2 - tabGap * 2;
        drawEditorActionButton(g, "editor.hud", contentX, tabY, tabW, 25,
                "HUD EDITOR" + (editorPage == EditorPage.HUD ? "  •" : ""),
                rgbPhase, rgbPulse);
        drawEditorActionButton(g, "editor.viewmodel", contentX + tabW + tabGap, tabY,
                tabW, 25, "VIEWMODEL" + (editorPage == EditorPage.VIEWMODEL ? "  •" : ""),
                rgbPhase + 0.18f, rgbPulse);
        drawEditorActionButton(g, "editor.optimizers", contentX + (tabW + tabGap) * 2, tabY,
                thirdTabW, 25, "OPTIMIZERS" + (editorPage == EditorPage.OPTIMIZERS ? "  •" : ""),
                rgbPhase + 0.34f, rgbPulse);

        if (editorPage == EditorPage.HUD) {
            renderHudEditor(g, contentX, contentW, top + 65, rgbPhase, rgbPulse);
        } else if (editorPage == EditorPage.VIEWMODEL) {
            renderViewmodelEditor(g, contentX, contentW, top + 65, rgbPhase, rgbPulse);
        } else {
            renderOptimizerEditor(g, contentX, contentW, top + 65, rgbPhase, rgbPulse);
        }
    }

    private void renderHudEditor(GuiGraphics g, int contentX, int contentW, int top,
                                 float rgbPhase, float rgbPulse) {
        int gap = 8;
        int w = (contentW - gap * 2) / 3;
        drawEditorActionButton(g, "hud.modules", contentX, top, w, 27,
                "Active Modules: " + (ModuleRegistry.hudShowActiveModules ? "ON" : "OFF"), rgbPhase, rgbPulse);
        drawEditorActionButton(g, "hud.fps", contentX + w + gap, top, w, 27,
                "FPS: " + (ModuleRegistry.hudShowFps ? "ON" : "OFF"), rgbPhase + 0.08f, rgbPulse);
        drawEditorActionButton(g, "hud.ping", contentX + (w + gap) * 2, top, w, 27,
                "Ping: " + (ModuleRegistry.hudShowPing ? "ON" : "OFF"), rgbPhase + 0.16f, rgbPulse);

        int row2 = top + 34;
        drawEditorActionButton(g, "hud.coords", contentX, row2, w, 27,
                "Coordinates: " + (ModuleRegistry.hudShowCoordinates ? "ON" : "OFF"), rgbPhase + 0.24f, rgbPulse);
        drawEditorActionButton(g, "hud.direction", contentX + w + gap, row2, w, 27,
                "Direction: " + (ModuleRegistry.hudShowDirection ? "ON" : "OFF"), rgbPhase + 0.32f, rgbPulse);
        drawEditorActionButton(g, "hud.keys", contentX + (w + gap) * 2, row2, w, 27,
                "Keystrokes: " + (ModuleRegistry.hudShowKeystrokes ? "ON" : "OFF"), rgbPhase + 0.40f, rgbPulse);

        int row2b = top + 64;
        drawEditorActionButton(g, "hud.tps", contentX, row2b, w, 27,
                "Server TPS: " + (ModuleRegistry.hudShowTps ? "ON" : "OFF"), rgbPhase + 0.44f, rgbPulse);
        drawEditorActionButton(g, "hud.armor", contentX + w + gap, row2b, w, 27,
                "Armor: " + (ModuleRegistry.hudShowArmor ? "ON" : "OFF"), rgbPhase + 0.52f, rgbPulse);

        int row3 = top + 98;
        int halfW = (contentW - gap) / 2;
        drawEditorActionButton(g, "hud.style", contentX, row3, halfW, 27,
                "Style: " + HUD_STYLE_NAMES[Math.max(0, Math.min(4, ModuleRegistry.hudStyle))],
                rgbPhase + 0.12f, rgbPulse);
        drawEditorActionButton(g, "hud.animations", contentX + halfW + gap, row3, halfW, 27,
                "Animations: " + (ModuleRegistry.hudAnimations ? "ON" : "OFF"),
                rgbPhase + 0.28f, rgbPulse);

        int posY = top + 104;
        int posW = (contentW - gap) / 2;
        drawAdjustControl(g, "hud.modules.x", contentX, posY, posW, 29,
                "Modules X", Integer.toString(ModuleRegistry.hudX), rgbPhase, rgbPulse);
        drawAdjustControl(g, "hud.modules.y", contentX + posW + gap, posY, posW, 29,
                "Modules Y", Integer.toString(ModuleRegistry.hudY), rgbPhase + 0.1f, rgbPulse);
        int infoY = posY + 36;
        drawAdjustControl(g, "hud.info.x", contentX, infoY, posW, 29,
                "Info X", Integer.toString(ModuleRegistry.hudInfoX), rgbPhase + 0.2f, rgbPulse);
        drawAdjustControl(g, "hud.info.y", contentX + posW + gap, infoY, posW, 29,
                "Info Y", Integer.toString(ModuleRegistry.hudInfoY), rgbPhase + 0.3f, rgbPulse);

        int paletteY = infoY + 39;
        g.drawString(font, "HUD ACCENT", contentX, paletteY, 0xFFDCE5EF, false);
        int swatchGap = 8;
        int swatchW = (contentW - swatchGap * 3) / 4;
        for (int i = 0; i < HUD_PALETTE.length; i++) {
            int col = i % 4;
            int row = i / 4;
            int x = contentX + col * (swatchW + swatchGap);
            int y = paletteY + 14 + row * 30;
            boolean active = (ModuleRegistry.hudAccentColor & 0xFFFFFF) == (HUD_PALETTE[i] & 0xFFFFFF);
            rounded(g, x, y, x + swatchW, y + 25, active ? 0xFF293D52 : 0xFF182536);
            g.fill(x + 6, y + 5, x + 20, y + 19, HUD_PALETTE[i]);
            g.drawString(font, HUD_PALETTE_NAMES[i], x + 26, y + 8, 0xFFE2EAF3, false);
            rgbGlowFrame(g, x, y, x + swatchW, y + 25, rgbPhase + i * 0.08f,
                    active ? 0.95f * rgbPulse : 0.20f * rgbPulse);
            editorControls.add(new EditorControl("hud.palette." + i, x, y, swatchW, 25));
        }
        g.drawString(font, "TPS is not shown: the client has no dependable server TPS reading.",
                contentX, paletteY + 79, 0xFF77889D, false);
    }

    private void renderViewmodelEditor(GuiGraphics g, int contentX, int contentW, int top,
                                       float rgbPhase, float rgbPulse) {
        int gap = 8;
        int halfW = (contentW - gap) / 2;
        drawEditorActionButton(g, "vm.hand.main", contentX, top, halfW, 27,
                editingOffhand ? "MAIN HAND" : "MAIN HAND  •", rgbPhase, rgbPulse);
        drawEditorActionButton(g, "vm.hand.off", contentX + halfW + gap, top, halfW, 27,
                editingOffhand ? "OFFHAND  •" : "OFFHAND", rgbPhase + 0.16f, rgbPulse);

        int presetY = top + 34;
        int presetGap = 6;
        int presetW = (contentW - presetGap * 3) / 4;
        String[] presets = {"Default", "Low", "Raised", "Centered"};
        for (int i = 0; i < presets.length; i++) {
            String key = presets[i].toLowerCase(Locale.ROOT);
            drawEditorActionButton(g, "vm.preset." + key,
                    contentX + i * (presetW + presetGap), presetY, presetW, 25,
                    presets[i], rgbPhase + i * 0.09f, rgbPulse);
        }

        int controlGap = 8;
        int controlW = (contentW - controlGap * 2) / 3;
        int positionY = top + 69;
        drawViewmodelSlider(g, "x", "POSITION X", positionY, contentX, controlW, rgbPhase, rgbPulse);
        drawViewmodelSlider(g, "y", "POSITION Y", positionY, contentX + controlW + controlGap,
                controlW, rgbPhase + 0.08f, rgbPulse);
        drawViewmodelSlider(g, "z", "POSITION Z", positionY,
                contentX + (controlW + controlGap) * 2, controlW, rgbPhase + 0.16f, rgbPulse);

        int rotationY = positionY + 45;
        drawViewmodelSlider(g, "pitch", "PITCH", rotationY, contentX, controlW, rgbPhase + 0.12f, rgbPulse);
        drawViewmodelSlider(g, "yaw", "YAW", rotationY, contentX + controlW + controlGap,
                controlW, rgbPhase + 0.24f, rgbPulse);
        drawViewmodelSlider(g, "roll", "ROLL", rotationY,
                contentX + (controlW + controlGap) * 2, controlW, rgbPhase + 0.36f, rgbPulse);

        int scaleY = rotationY + 45;
        drawViewmodelSlider(g, "scale", "SCALE", scaleY, contentX, controlW, rgbPhase + 0.30f, rgbPulse);
        int swingY = scaleY + 45;
        drawViewmodelSlider(g, "swing", "SWING SPEED", swingY, contentX, halfW, rgbPhase + 0.38f, rgbPulse);
        drawEditorActionButton(g, "vm.slowSwing", contentX + halfW + gap, swingY, halfW, 36,
                "SLOW SWING: " + (ModuleRegistry.viewmodelSlowSwing ? "ON" : "OFF"),
                rgbPhase + 0.48f, rgbPulse);
        int resetY = swingY + 44;
        drawEditorActionButton(g, "vm.reset", contentX, resetY, contentW, 30,
                "RESET " + (editingOffhand ? "OFFHAND" : "MAIN HAND") + " + SWING",
                rgbPhase + 0.42f, rgbPulse);
        g.drawString(font, "Slow Swing extends the local first-person animation only; attack cooldown is unchanged.",
                contentX, resetY + 39, 0xFF77889D, false);
    }

    private float viewmodelValue(String property) {
        return switch (property) {
            case "x" -> editingOffhand ? ModuleRegistry.viewmodelOffX : ModuleRegistry.viewmodelMainX;
            case "y" -> editingOffhand ? ModuleRegistry.viewmodelOffY : ModuleRegistry.viewmodelMainY;
            case "z" -> editingOffhand ? ModuleRegistry.viewmodelOffZ : ModuleRegistry.viewmodelMainZ;
            case "pitch" -> editingOffhand ? ModuleRegistry.viewmodelOffPitch : ModuleRegistry.viewmodelMainPitch;
            case "yaw" -> editingOffhand ? ModuleRegistry.viewmodelOffYaw : ModuleRegistry.viewmodelMainYaw;
            case "roll" -> editingOffhand ? ModuleRegistry.viewmodelOffRoll : ModuleRegistry.viewmodelMainRoll;
            case "scale" -> editingOffhand ? ModuleRegistry.viewmodelOffScale : ModuleRegistry.viewmodelMainScale;
            case "swing" -> ModuleRegistry.viewmodelSwingSpeed;
            default -> 0.0f;
        };
    }

    private void setViewmodelValue(String property, float value) {
        switch (property) {
            case "x" -> { if (editingOffhand) ModuleRegistry.viewmodelOffX = value; else ModuleRegistry.viewmodelMainX = value; }
            case "y" -> { if (editingOffhand) ModuleRegistry.viewmodelOffY = value; else ModuleRegistry.viewmodelMainY = value; }
            case "z" -> { if (editingOffhand) ModuleRegistry.viewmodelOffZ = value; else ModuleRegistry.viewmodelMainZ = value; }
            case "pitch" -> { if (editingOffhand) ModuleRegistry.viewmodelOffPitch = value; else ModuleRegistry.viewmodelMainPitch = value; }
            case "yaw" -> { if (editingOffhand) ModuleRegistry.viewmodelOffYaw = value; else ModuleRegistry.viewmodelMainYaw = value; }
            case "roll" -> { if (editingOffhand) ModuleRegistry.viewmodelOffRoll = value; else ModuleRegistry.viewmodelMainRoll = value; }
            case "scale" -> { if (editingOffhand) ModuleRegistry.viewmodelOffScale = value; else ModuleRegistry.viewmodelMainScale = value; }
            case "swing" -> ModuleRegistry.viewmodelSwingSpeed = value;
        }
    }

    private void drawViewmodelSlider(GuiGraphics g, String property, String label, int y, int x, int w,
                                     float rgbPhase, float rgbPulse) {
        float min = property.equals("scale") ? 0.5f
                : property.equals("swing") ? 0.25f
                : property.equals("pitch") || property.equals("yaw") || property.equals("roll") ? -180.0f : -1.5f;
        float max = property.equals("scale") ? 2.0f
                : property.equals("swing") ? 3.0f
                : property.equals("pitch") || property.equals("yaw") || property.equals("roll") ? 180.0f : 1.5f;
        float value = viewmodelValue(property);
        int h = 36;
        rounded(g, x, y, x + w, y + h, 0xD0182638);
        rgbGlowFrame(g, x, y, x + w, y + h, rgbPhase, 0.42f * rgbPulse);
        String display = property.equals("pitch") || property.equals("yaw") || property.equals("roll")
                ? String.format(Locale.ROOT, "%.0f°", value)
                : property.equals("swing") ? String.format(Locale.ROOT, "%.2fx", value)
                : String.format(Locale.ROOT, "%.2f", value);
        g.drawString(font, label, x + 8, y + 5, 0xFFE2EAF3, false);
        g.drawString(font, display, x + w - font.width(display) - 8, y + 5, 0xFF9FE7F4, false);

        int trackX = x + 9;
        int trackW = Math.max(12, w - 18);
        int trackY = y + 25;
        int knobX = trackX + Math.round(((value - min) / (max - min)) * trackW);
        rounded(g, trackX, trackY, trackX + trackW, trackY + 5, 0xFF46566C);
        rounded(g, trackX, trackY, Math.max(trackX + 1, knobX), trackY + 5, 0xFF9867FF);
        rounded(g, knobX - 5, trackY - 4, knobX + 5, trackY + 9, 0xFFF2ECFF);
        editorSliders.add(new EditorSlider(property, x, y, w, h, trackX, trackW, min, max));
    }

    private void updateViewmodelSlider(EditorSlider slider, double mouseX) {
        double ratio = Math.max(0.0, Math.min(1.0, (mouseX - slider.trackX) / slider.trackW));
        float value = (float) (slider.min + ratio * (slider.max - slider.min));
        float step = slider.property.equals("pitch") || slider.property.equals("yaw")
                || slider.property.equals("roll") ? 1.0f : slider.property.equals("swing") ? 0.05f : 0.01f;
        value = Math.round(value / step) * step;
        value = Math.max(slider.min, Math.min(slider.max, value));
        setViewmodelValue(slider.property, value);
    }

    private void renderOptimizerEditor(GuiGraphics g, int contentX, int contentW, int top,
                                       float rgbPhase, float rgbPulse) {
        Minecraft client = Minecraft.getInstance();
        var options = client.options;
        g.drawString(font, "CLIENT PERFORMANCE", contentX, top, 0xFFF1F5FA, false);
        g.drawString(font, "These presets change real vanilla graphics options and save to options.txt.",
                contentX, top + 12, 0xFF8D9CB0, false);

        int gap = 8;
        int presetY = top + 30;
        int presetW = (contentW - gap * 2) / 3;
        drawEditorActionButton(g, "opt.preset.balanced", contentX, presetY, presetW, 30,
                "BALANCED", rgbPhase, rgbPulse);
        drawEditorActionButton(g, "opt.preset.fps", contentX + presetW + gap, presetY, presetW, 30,
                "FPS FOCUS", rgbPhase + 0.15f, rgbPulse);
        drawEditorActionButton(g, "opt.preset.quality", contentX + (presetW + gap) * 2, presetY,
                presetW, 30, "VISUAL QUALITY", rgbPhase + 0.30f, rgbPulse);

        int controlGap = 8;
        int controlW = (contentW - controlGap * 3) / 4;
        int rowOne = presetY + 42;
        drawEditorActionButton(g, "opt.render", contentX, rowOne, controlW, 31,
                "Render: " + options.renderDistance().get() + " chunks", rgbPhase + 0.05f, rgbPulse);
        drawEditorActionButton(g, "opt.simulation", contentX + controlW + controlGap, rowOne,
                controlW, 31, "Simulation: " + options.simulationDistance().get(),
                rgbPhase + 0.12f, rgbPulse);
        drawEditorActionButton(g, "opt.entities", contentX + (controlW + controlGap) * 2, rowOne,
                controlW, 31, "Entity Range: " + Math.round(options.entityDistanceScaling().get() * 100.0) + "%",
                rgbPhase + 0.21f, rgbPulse);
        drawEditorActionButton(g, "opt.particles", contentX + (controlW + controlGap) * 3, rowOne,
                controlW, 31, "Particles: " + options.particles().get().name(),
                rgbPhase + 0.30f, rgbPulse);

        int rowTwo = rowOne + 40;
        drawEditorActionButton(g, "opt.shadows", contentX, rowTwo, controlW, 31,
                "Entity Shadows: " + (options.entityShadows().get() ? "ON" : "OFF"),
                rgbPhase + 0.08f, rgbPulse);
        drawEditorActionButton(g, "opt.ao", contentX + controlW + controlGap, rowTwo,
                controlW, 31, "Ambient Occlusion: " + (options.ambientOcclusion().get() ? "ON" : "OFF"),
                rgbPhase + 0.18f, rgbPulse);
        drawEditorActionButton(g, "opt.clouds", contentX + (controlW + controlGap) * 2, rowTwo,
                controlW, 31, "Clouds: " + options.cloudStatus().get().name(),
                rgbPhase + 0.28f, rgbPulse);
        drawEditorActionButton(g, "opt.weather", contentX + (controlW + controlGap) * 3, rowTwo,
                controlW, 31, "Weather Radius: " + options.weatherRadius().get(),
                rgbPhase + 0.38f, rgbPulse);

        int rowThree = rowTwo + 40;
        drawEditorActionButton(g, "opt.chunkpriority", contentX, rowThree, controlW, 31,
                "Chunk Priority: " + options.prioritizeChunkUpdates().get().name(),
                rgbPhase + 0.07f, rgbPulse);
        drawEditorActionButton(g, "opt.biome", contentX + controlW + controlGap, rowThree,
                controlW, 31, "Biome Blend: " + options.biomeBlendRadius().get(),
                rgbPhase + 0.17f, rgbPulse);
        drawEditorActionButton(g, "opt.mipmap", contentX + (controlW + controlGap) * 2, rowThree,
                controlW, 31, "Mipmaps: " + options.mipmapLevels().get(),
                rgbPhase + 0.27f, rgbPulse);
        drawEditorActionButton(g, "opt.cloudrange", contentX + (controlW + controlGap) * 3, rowThree,
                controlW, 31, "Cloud Range: " + options.cloudRange().get(),
                rgbPhase + 0.37f, rgbPulse);

        g.drawString(font, "Real vanilla settings: chunk scheduling, biome blending, texture mipmaps and cloud range.",
                contentX, rowThree + 42, 0xFF77889D, false);
        g.drawString(font, "Lower settings trade visual detail or chunk-loading behavior for reduced work.",
                contentX, rowThree + 55, 0xFF77889D, false);
    }

    private void applyOptimizerPreset(String preset) {
        var options = Minecraft.getInstance().options;
        switch (preset) {
            case "fps" -> {
                options.renderDistance().set(8);
                options.simulationDistance().set(5);
                options.entityDistanceScaling().set(0.5);
                options.particles().set(ParticleStatus.MINIMAL);
                options.entityShadows().set(false);
                options.ambientOcclusion().set(false);
                options.cloudStatus().set(CloudStatus.OFF);
                options.weatherRadius().set(0);
                options.prioritizeChunkUpdates().set(PrioritizeChunkUpdates.NONE);
                options.biomeBlendRadius().set(0);
                options.mipmapLevels().set(1);
                options.cloudRange().set(32);
                options.cutoutLeaves().set(false);
                options.chunkSectionFadeInTime().set(0.0);
            }
            case "quality" -> {
                options.renderDistance().set(16);
                options.simulationDistance().set(10);
                options.entityDistanceScaling().set(1.0);
                options.particles().set(ParticleStatus.ALL);
                options.entityShadows().set(true);
                options.ambientOcclusion().set(true);
                options.cloudStatus().set(CloudStatus.FANCY);
                options.weatherRadius().set(8);
                options.prioritizeChunkUpdates().set(PrioritizeChunkUpdates.NEARBY);
                options.biomeBlendRadius().set(4);
                options.mipmapLevels().set(4);
                options.cloudRange().set(128);
                options.cutoutLeaves().set(true);
                options.chunkSectionFadeInTime().set(0.75);
            }
            default -> {
                options.renderDistance().set(12);
                options.simulationDistance().set(8);
                options.entityDistanceScaling().set(0.75);
                options.particles().set(ParticleStatus.DECREASED);
                options.entityShadows().set(false);
                options.ambientOcclusion().set(false);
                options.cloudStatus().set(CloudStatus.FAST);
                options.weatherRadius().set(4);
                options.prioritizeChunkUpdates().set(PrioritizeChunkUpdates.PLAYER_AFFECTED);
                options.biomeBlendRadius().set(2);
                options.mipmapLevels().set(2);
                options.cloudRange().set(64);
                options.cutoutLeaves().set(true);
                options.chunkSectionFadeInTime().set(0.5);
            }
        }
        options.save();
    }

    private void applyOptimizerAction(String action) {
        var options = Minecraft.getInstance().options;
        switch (action) {
            case "opt.render" -> options.renderDistance().set(nextIntPreset(
                    options.renderDistance().get(), new int[]{6, 8, 10, 12, 16, 20, 24, 32}));
            case "opt.simulation" -> options.simulationDistance().set(nextIntPreset(
                    options.simulationDistance().get(), new int[]{4, 5, 6, 8, 10, 12, 16, 20}));
            case "opt.entities" -> options.entityDistanceScaling().set(nextDoublePreset(
                    options.entityDistanceScaling().get(), new double[]{0.5, 0.65, 0.75, 1.0, 1.25, 1.5, 2.0}));
            case "opt.particles" -> options.particles().set(switch (options.particles().get()) {
                case ALL -> ParticleStatus.DECREASED;
                case DECREASED -> ParticleStatus.MINIMAL;
                case MINIMAL -> ParticleStatus.ALL;
            });
            case "opt.shadows" -> options.entityShadows().set(!options.entityShadows().get());
            case "opt.ao" -> options.ambientOcclusion().set(!options.ambientOcclusion().get());
            case "opt.clouds" -> options.cloudStatus().set(switch (options.cloudStatus().get()) {
                case OFF -> CloudStatus.FAST;
                case FAST -> CloudStatus.FANCY;
                case FANCY -> CloudStatus.OFF;
            });
            case "opt.weather" -> options.weatherRadius().set(nextIntPreset(
                    options.weatherRadius().get(), new int[]{0, 2, 4, 8, 12, 16}));
            case "opt.chunkpriority" -> {
                PrioritizeChunkUpdates[] modes = PrioritizeChunkUpdates.values();
                int current = java.util.Arrays.asList(modes).indexOf(options.prioritizeChunkUpdates().get());
                options.prioritizeChunkUpdates().set(modes[(current + 1 + modes.length) % modes.length]);
            }
            case "opt.biome" -> options.biomeBlendRadius().set(nextIntPreset(
                    options.biomeBlendRadius().get(), new int[]{0, 1, 2, 3, 4, 5, 6, 7}));
            case "opt.mipmap" -> options.mipmapLevels().set(nextIntPreset(
                    options.mipmapLevels().get(), new int[]{0, 1, 2, 3, 4}));
            case "opt.cloudrange" -> options.cloudRange().set(nextIntPreset(
                    options.cloudRange().get(), new int[]{32, 64, 128}));
            default -> { return; }
        }
        options.save();
    }

    private static int nextIntPreset(int current, int[] presets) {
        int selected = 0;
        for (int i = 0; i < presets.length; i++) {
            if (presets[i] <= current) selected = i;
        }
        return presets[(selected + 1) % presets.length];
    }

    private static double nextDoublePreset(double current, double[] presets) {
        int selected = 0;
        double best = Double.MAX_VALUE;
        for (int i = 0; i < presets.length; i++) {
            double distance = Math.abs(presets[i] - current);
            if (distance < best) {
                best = distance;
                selected = i;
            }
        }
        return presets[(selected + 1) % presets.length];
    }

    private void drawEditorActionButton(GuiGraphics g, String action, int x, int y, int w, int h,
                                        String label, float rgbPhase, float rgbPulse) {
        boolean hovered = inside(pointerX, pointerY, x, y, w, h);
        rounded(g, x, y, x + w, y + h, hovered ? 0xFF372238 : 0xFF251B2C);
        drawPinkBorder(g, x, y, x + w, y + h, hovered ? 0xDDFF72B6 : 0x77FF4D9D);
        String icon = action.startsWith("vm.") ? "viewmodel"
                : action.startsWith("hud.") ? "modules"
                : action.startsWith("opt.") ? "settings" : "direction";
        drawVectorIcon(g, icon, x + 7, y + Math.max(4, (h - 20) / 2), 20, 0xFFFF78B8);
        String clipped = font.width(label) > w - 38
                ? font.plainSubstrByWidth(label, Math.max(8, w - 44)) + "…" : label;
        g.drawString(font, clipped, x + 34, y + Math.max(5, (h - 9) / 2), 0xFFF6F0F6, false);
        editorControls.add(new EditorControl(action, x, y, w, h));
    }

    private void drawAdjustControl(GuiGraphics g, String action, int x, int y, int w, int h,
                                   String label, String value, float rgbPhase, float rgbPulse) {
        drawSettingButton(g, x, y, w, h, label + ": " + value, rgbPhase, rgbPulse);
        g.drawString(font, "−", x + 8, y + (h - 9) / 2, 0xFF9FE7F4, false);
        g.drawString(font, "+", x + w - 15, y + (h - 9) / 2, 0xFF9FE7F4, false);
        editorControls.add(new EditorControl(action + ".minus", x, y, 27, h));
        editorControls.add(new EditorControl(action + ".plus", x + w - 27, y, 27, h));
    }

    private void applyEditorAction(String action) {
        if (action.startsWith("hud.widget.toggle.")) {
            int widget = parseWidgetIndex(action);
            if (widget >= 0) toggleHudWidget(widget);
            return;
        }
        if (action.startsWith("hud.widget.settings.")) {
            int widget = parseWidgetIndex(action);
            if (widget >= 0) selectedHudWidget = widget;
            return;
        }
        switch (action) {
            case "editor.hud" -> { editorPage = EditorPage.HUD; activeSlider = null; }
            case "editor.viewmodel" -> { editorPage = EditorPage.VIEWMODEL; activeSlider = null; }
            case "editor.optimizers" -> { editorPage = EditorPage.OPTIMIZERS; activeSlider = null; }
            case "launcher.toggle" -> editorMenuOpen = !editorMenuOpen;
            case "launcher.hud" -> { editorWorkspace = true; editorMenuOpen = false; editorPage = EditorPage.HUD; editorScroll = 0; }
            case "launcher.viewmodel" -> { editorWorkspace = true; editorMenuOpen = false; editorPage = EditorPage.VIEWMODEL; editorScroll = 0; }
            case "launcher.optimizers" -> { editorWorkspace = true; editorMenuOpen = false; editorPage = EditorPage.OPTIMIZERS; editorScroll = 0; }
            case "workspace.hud" -> { editorPage = EditorPage.HUD; editorScroll = 0; }
            case "workspace.viewmodel" -> { editorPage = EditorPage.VIEWMODEL; editorScroll = 0; }
            case "workspace.optimizers" -> { editorPage = EditorPage.OPTIMIZERS; editorScroll = 0; }
            case "workspace.back" -> { editorWorkspace = false; editorMenuOpen = false; editorScroll = 0; }
            case "hud.drag" -> {
                Minecraft client = Minecraft.getInstance();
                client.setScreen(null);
                ApexHud.toggleEditMode(client);
            }
            case "opt.preset.balanced" -> applyOptimizerPreset("balanced");
            case "opt.preset.fps" -> applyOptimizerPreset("fps");
            case "opt.preset.quality" -> applyOptimizerPreset("quality");
            case "hud.modules" -> ModuleRegistry.hudShowActiveModules = !ModuleRegistry.hudShowActiveModules;
            case "hud.fps" -> ModuleRegistry.hudShowFps = !ModuleRegistry.hudShowFps;
            case "hud.ping" -> ModuleRegistry.hudShowPing = !ModuleRegistry.hudShowPing;
            case "hud.coords" -> ModuleRegistry.hudShowCoordinates = !ModuleRegistry.hudShowCoordinates;
            case "hud.direction" -> ModuleRegistry.hudShowDirection = !ModuleRegistry.hudShowDirection;
            case "hud.keys" -> ModuleRegistry.hudShowKeystrokes = !ModuleRegistry.hudShowKeystrokes;
            case "hud.tps" -> ModuleRegistry.hudShowTps = !ModuleRegistry.hudShowTps;
            case "hud.armor" -> ModuleRegistry.hudShowArmor = !ModuleRegistry.hudShowArmor;
            case "hud.style" -> ModuleRegistry.hudStyle = (ModuleRegistry.hudStyle + 1) % HUD_STYLE_NAMES.length;
            case "hud.animations" -> ModuleRegistry.hudAnimations = !ModuleRegistry.hudAnimations;
            case "vm.hand.main" -> editingOffhand = false;
            case "vm.hand.off" -> editingOffhand = true;
            case "vm.slowSwing" -> ModuleRegistry.viewmodelSlowSwing = !ModuleRegistry.viewmodelSlowSwing;
            case "vm.reset" -> {
                setViewmodelPreset("default");
                ModuleRegistry.viewmodelSlowSwing = false;
            }
            case "vm.preset.default" -> setViewmodelPreset("default");
            case "vm.preset.low" -> setViewmodelPreset("low");
            case "vm.preset.raised" -> setViewmodelPreset("raised");
            case "vm.preset.centered" -> setViewmodelPreset("centered");
            default -> {
                if (action.startsWith("opt.")) applyOptimizerAction(action);
                else applyAdjustAction(action);
            }
        }
    }


    private void applyAdjustAction(String action) {
        if (action.startsWith("hud.palette.")) {
            try {
                int index = Integer.parseInt(action.substring("hud.palette.".length()));
                if (index >= 0 && index < HUD_PALETTE.length) ModuleRegistry.hudAccentColor = HUD_PALETTE[index];
            } catch (NumberFormatException ignored) { }
            return;
        }
        if (action.startsWith("hud.widget.pos.")) {
            String[] parts = action.split("\\.");
            if (parts.length == 6) {
                try {
                    int widget = Integer.parseInt(parts[3]);
                    String axis = parts[4];
                    int direction = parts[5].equals("plus") ? 1 : -1;
                    if (widget >= 0 && widget < ModuleRegistry.HUD_WIDGET_COUNT) {
                        if (axis.equals("x")) ModuleRegistry.hudWidgetX[widget] =
                                Math.max(0, Math.min(width - 24, ModuleRegistry.hudWidgetX[widget] + direction * 4));
                        if (axis.equals("y")) ModuleRegistry.hudWidgetY[widget] =
                                Math.max(0, Math.min(height - 24, ModuleRegistry.hudWidgetY[widget] + direction * 4));
                    }
                } catch (NumberFormatException ignored) { }
            }
            return;
        }
        if (action.startsWith("hud.")) {
            boolean minus = action.endsWith(".minus");
            int direction = minus ? -1 : 1;
            if (action.startsWith("hud.modules.x.")) ModuleRegistry.hudX = Math.max(0, Math.min(width - 32, ModuleRegistry.hudX + direction * 4));
            else if (action.startsWith("hud.modules.y.")) ModuleRegistry.hudY = Math.max(0, Math.min(height - 32, ModuleRegistry.hudY + direction * 4));
            else if (action.startsWith("hud.info.x.")) ModuleRegistry.hudInfoX = Math.max(0, Math.min(width - 32, ModuleRegistry.hudInfoX + direction * 4));
            else if (action.startsWith("hud.info.y.")) ModuleRegistry.hudInfoY = Math.max(0, Math.min(height - 32, ModuleRegistry.hudInfoY + direction * 4));
            return;
        }
        if (action.startsWith("vm.")) {
            int suffix = action.lastIndexOf('.');
            if (suffix <= 3) return;
            String property = action.substring(3, suffix);
            String direction = action.substring(suffix + 1);
            float step = switch (property) {
                case "x", "y", "z" -> 0.05f;
                case "pitch", "yaw", "roll" -> 5.0f;
                case "scale" -> 0.05f;
                default -> 0.0f;
            };
            if (step == 0.0f) return;
            float next = viewmodelValue(property) + (direction.equals("minus") ? -step : step);
            if (property.equals("scale")) next = Math.max(0.5f, Math.min(2.0f, next));
            else if (property.equals("pitch") || property.equals("yaw") || property.equals("roll")) next = Math.max(-180.0f, Math.min(180.0f, next));
            else next = Math.max(-1.5f, Math.min(1.5f, next));
            setViewmodelValue(property, next);
        }
    }

    private void setViewmodelPreset(String preset) {
        float x = 0.0f, y = 0.0f, z = 0.0f;
        float pitch = 0.0f, yaw = 0.0f, roll = 0.0f, scale = 1.0f;
        switch (preset) {
            case "low" -> { y = -0.18f; z = -0.12f; }
            case "raised" -> { y = 0.18f; z = 0.08f; }
            case "centered" -> { x = editingOffhand ? -0.12f : 0.12f; y = 0.06f; z = 0.15f; scale = 0.92f; }
            default -> { }
        }
        setViewmodelValue("x", x);
        setViewmodelValue("y", y);
        setViewmodelValue("z", z);
        setViewmodelValue("pitch", pitch);
        setViewmodelValue("yaw", yaw);
        setViewmodelValue("roll", roll);
        setViewmodelValue("scale", scale);
        ModuleRegistry.viewmodelSwingSpeed = 1.0f;
    }

    private void renderCombatTuning(GuiGraphics g, int contentX, float rgbPhase, float rgbPulse) {
        int contentW = panelX + panelW - 18 - contentX;
        int settingsY = panelY + 270;
        String delayLabel = ModuleRegistry.triggerDelayMin == ModuleRegistry.triggerDelayMax
                ? "TriggerBot test interval: " + ModuleRegistry.triggerDelayMin + " tick(s)"
                : "TriggerBot test interval: " + ModuleRegistry.triggerDelayMin + "–"
                    + ModuleRegistry.triggerDelayMax + " ticks";
        drawSettingButton(g, contentX, settingsY, contentW, 26,
                delayLabel + "  ·  click to cycle", rgbPhase + 0.42f, rgbPulse);
        g.drawString(font, "Deterministic midpoint delay · line-of-sight required · normal attack cooldown",
                contentX, settingsY + 34, 0xFF77889D, false);
    }

    private String settingKey(int x, int y) { return "setting:" + x + ":" + y; }

    private void drawSettingButton(GuiGraphics g, int x, int y, int w, int h,
                                   String label, float rgbPhase, float rgbPulse) {
        String key = settingKey(x, y);
        float hover = animateHover(key, inside(pointerX, pointerY, x, y, w, h));
        float click = animateClick(key);
        int drawY = y + (int) Math.round(-hover * 2.0f - click * 3.0f);
        rounded(g, x, drawY + 2, x + w, drawY + h + 2, 0x55000000);
        rounded(g, x, drawY, x + w, drawY + h,
                hover > 0.05f ? 0xFF372238 : 0xFF251B2C);
        drawPinkBorder(g, x, drawY, x + w, drawY + h,
                hover > 0.05f ? 0xCCFF72B6 : 0x66FF4D9D);
        String clipped = font.width(label) > w - 12 ? font.plainSubstrByWidth(label, w - 16) + "…" : label;
        g.drawString(font, clipped, x + 7, drawY + Math.max(5, (h - 9) / 2), 0xFFE1EAF4, false);
    }

    private void drawPagerButton(GuiGraphics g, int x, int y, int w, String label,
                                 boolean enabled, float rgbPhase, float rgbPulse) {
        String key = "pager:" + x + ":" + y;
        float hover = animateHover(key, enabled && inside(pointerX, pointerY, x, y, w, 20));
        float click = animateClick(key);
        int drawY = y + (int) Math.round(-hover * 1.5f - click * 2.5f);
        rounded(g, x, drawY + 2, x + w, drawY + 22, 0x50000000);
        rounded(g, x, drawY, x + w, drawY + 20,
                enabled ? (hover > 0.05f ? 0xFF2A425A : 0xFF24384D) : 0xFF182231);
        rgbGlowFrame(g, x, drawY, x + w, drawY + 20, rgbPhase,
                enabled ? (0.58f + hover * 0.22f) * rgbPulse : 0.16f);
        int textColor = enabled ? 0xFFE2EDF8 : 0xFF657387;
        g.drawString(font, label, x + (w - font.width(label)) / 2, drawY + 6, textColor, false);
    }

    private List<String> filteredBlockIds() {
        String query = blockSearch.toLowerCase(Locale.ROOT).trim();
        if (query.equals(lastFilteredQuery)) return filteredBlockCache;
        lastFilteredQuery = query;
        if (query.isEmpty()) {
            filteredBlockCache = blockCatalog;
        } else {
            filteredBlockCache = blockCatalog.stream()
                    .filter(id -> id.toLowerCase(Locale.ROOT).contains(query)
                            || displayBlockName(id).toLowerCase(Locale.ROOT).contains(query))
                    .toList();
        }
        return filteredBlockCache;
    }

    private static String displayBlockName(String id) {
        int separator = id.indexOf(':');
        if (separator < 0) return id.replace('_', ' ');
        String namespace = id.substring(0, separator);
        String path = id.substring(separator + 1).replace('_', ' ');
        return namespace.equals("minecraft") ? path : namespace + " / " + path;
    }

    private void renderMovementTuning(GuiGraphics g, int contentX, float rgbPhase, float rgbPulse) {
        int contentW = panelX + panelW - 18 - contentX;
        int settingsY = panelY + panelH - 43;
        drawSettingButton(g, contentX, settingsY, contentW, 26,
                "Freecam speed: " + String.format(Locale.ROOT, "%.2f", ModuleRegistry.freecamSpeed)
                        + "  ·  click to cycle  ·  F6 toggles Freecam",
                rgbPhase + 0.36f, rgbPulse);
    }

    private int blockRowsPerPage() {
        int available = blockFooterY() - blockListY() - 24;
        return Math.max(1, Math.min(5, available / BLOCK_ROW_STEP));
    }

    private int blockPageSize() { return BLOCK_COLUMNS * blockRowsPerPage(); }

    private void clampBlockPage() {
        int total = filteredBlockIds().size();
        int maxPage = Math.max(0, (total - 1) / blockPageSize());
        blockPage = Math.max(0, Math.min(blockPage, maxPage));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();
        if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return super.mouseClicked(event, doubleClick);
        }
        if (editorWorkspace) {
            for (int i = editorControls.size() - 1; i >= 0; i--) {
                EditorControl control = editorControls.get(i);
                if (inside(mouseX, mouseY, control.x, control.y, control.w, control.h)) {
                    applyEditorAction(control.action);
                    ClientConfig.save();
                    return true;
                }
            }
            for (EditorSlider slider : editorSliders) {
                if (inside(mouseX, mouseY, slider.x, slider.y, slider.w, slider.h)) {
                    activeSlider = slider;
                    updateViewmodelSlider(slider, mouseX);
                    return true;
                }
            }
            return true;
        }
        for (int i = editorControls.size() - 1; i >= 0; i--) {
            EditorControl control = editorControls.get(i);
            if (inside(mouseX, mouseY, control.x, control.y, control.w, control.h)) {
                applyEditorAction(control.action);
                ClientConfig.save();
                return true;
            }
        }

        int gridX = 16;
        int gridY = 16;
        int categoryGap = 8;
        int categoryCount = ModuleCategory.values().length;
        int columnWidth = Math.max(112, (panelW - 32 - categoryGap * (categoryCount - 1)) / categoryCount);
        int categoryIndex = 0;
        for (ModuleCategory category : ModuleCategory.values()) {
            int x = gridX + categoryIndex * (columnWidth + categoryGap);
            if (inside(mouseX, mouseY, x, gridY, columnWidth, 34)) {
                boolean wasExpanded = expandedCategories.contains(category);
                expandedCategories.clear();
                if (wasExpanded) {
                    selected = null;
                    activeSlider = null;
                } else {
                    expandedCategories.add(category);
                    selected = category;
                }
                blockPage = 0;
                blockSearchFocused = false;
                triggerClick("category:" + category.name());
                return true;
            }
            categoryIndex++;
        }

        if (selected == ModuleCategory.BLOCKS) {
            int searchX = 16;
            int searchY = blockSearchY();
            int searchW = panelW - 34 - searchX;
            if (!inside(mouseX, mouseY, searchX, searchY, searchW, 28)) blockSearchFocused = false;
        }

        for (Row row : rows) {
            if (inside(mouseX, mouseY, row.x, row.y, row.w, row.h)) {
                row.module.toggle();
                triggerClick("module:" + row.module.name());
                ClientConfig.save();
                return true;
            }
        }

        if (selected == ModuleCategory.CUSTOMIZE) {
            for (EditorSlider slider : editorSliders) {
                if (inside(mouseX, mouseY, slider.x, slider.y, slider.w, slider.h)) {
                    activeSlider = slider;
                    updateViewmodelSlider(slider, mouseX);
                    return true;
                }
            }
            for (EditorControl control : editorControls) {
                if (inside(mouseX, mouseY, control.x, control.y, control.w, control.h)) {
                    applyEditorAction(control.action);
                    ClientConfig.save();
                    return true;
                }
            }
        }

        if (selected == ModuleCategory.BLOCKS) {
            int contentX = 16;
            int contentW = contentWidth(contentX);
            int settingsY = blockSettingsY();
            int searchY = blockSearchY();
            int footerY = blockFooterY();

            if (inside(mouseX, mouseY, contentX, searchY, contentW, 28)) {
                blockSearchFocused = true;
                if (mouseX >= contentX + contentW - 26) {
                    blockSearch = "";
                    blockPage = 0;
                }
                return true;
            }
            blockSearchFocused = false;

            int[] widths = blockControlWidths(contentW);
            int gap = 6;
            int colorX = contentX;
            int outlineX = colorX + widths[0] + gap;
            int rangeX = outlineX + widths[1] + gap;
            int linesX = rangeX + widths[2] + gap;
            if (inside(mouseX, mouseY, colorX, settingsY - 5, widths[0], 32)) {
                triggerClick(settingKey(colorX, settingsY));
                ModuleRegistry.blockEspColorMode = (ModuleRegistry.blockEspColorMode + 1)
                        % ModuleRegistry.BLOCK_ESP_COLOR_NAMES.length;
                ClientConfig.save();
                return true;
            }
            if (inside(mouseX, mouseY, outlineX, settingsY - 5, widths[1], 32)) {
                triggerClick(settingKey(outlineX, settingsY));
                ModuleRegistry.outlineWidth = ModuleRegistry.outlineWidth >= 4.0f
                        ? 1.0f : ModuleRegistry.outlineWidth + 0.5f;
                ClientConfig.save();
                return true;
            }
            if (inside(mouseX, mouseY, rangeX, settingsY - 5, widths[2], 32)) {
                triggerClick(settingKey(rangeX, settingsY));
                int[] ranges = {16, 32, 48, 64, 80, 96, 112, 128};
                int current = 0;
                for (int i = 0; i < ranges.length; i++) {
                    if (ranges[i] == ModuleRegistry.blockEspRange) current = i;
                }
                ModuleRegistry.blockEspRange = ranges[(current + 1) % ranges.length];
                ClientConfig.save();
                return true;
            }
            if (inside(mouseX, mouseY, linesX, settingsY - 5, widths[3], 32)) {
                triggerClick(settingKey(linesX, settingsY));
                ModuleRegistry.blockEspTracers = !ModuleRegistry.blockEspTracers;
                ClientConfig.save();
                return true;
            }
            for (BlockRow row : blockRows) {
                if (inside(mouseX, mouseY, row.x, row.y, row.w, row.h)) {
                    if (!ModuleRegistry.selectedBlocks.remove(row.id)) ModuleRegistry.selectedBlocks.add(row.id);
                    triggerClick("block:" + row.id);
                    ClientConfig.save();
                    return true;
                }
            }

            if (inside(mouseX, mouseY, contentX, footerY - 4, 64, 28)) {
                triggerClick("pager:" + contentX + ":" + footerY);
                blockPage = Math.max(0, blockPage - 1);
                return true;
            }
            if (inside(mouseX, mouseY, contentX + contentW - 64, footerY - 4, 64, 28)) {
                triggerClick("pager:" + (contentX + contentW - 64) + ":" + footerY);
                int pageCount = Math.max(1, (filteredBlockIds().size() + blockPageSize() - 1) / blockPageSize());
                blockPage = Math.min(pageCount - 1, blockPage + 1);
                return true;
            }
        } else if (selected == ModuleCategory.MOVEMENT) {
            blockSearchFocused = false;
            int contentX = panelX + 164;
            int contentW = panelX + panelW - 18 - contentX;
            int settingsY = panelY + panelH - 43;
            if (inside(mouseX, mouseY, contentX, settingsY - 5, contentW, 34)) {
                triggerClick(settingKey(contentX, settingsY));
                float[] speeds = {0.25f, 0.45f, 0.65f, 0.90f, 1.25f, 1.75f, 2.50f};
                int current = 0;
                for (int i = 0; i < speeds.length; i++) {
                    if (Math.abs(speeds[i] - ModuleRegistry.freecamSpeed) < 0.01f) current = i;
                }
                ModuleRegistry.freecamSpeed = speeds[(current + 1) % speeds.length];
                ClientConfig.save();
                return true;
            }
        } else if (selected == ModuleCategory.COMBAT) {
            blockSearchFocused = false;
            int contentX = panelX + 164;
            int contentW = panelX + panelW - 18 - contentX;
            int settingsY = panelY + 270;
            if (inside(mouseX, mouseY, contentX, settingsY - 5, contentW, 34)) {
                triggerClick(settingKey(contentX, settingsY));
                int current = 0;
                for (int i = 0; i < TRIGGER_DELAY_PRESETS.length; i++) {
                    if (TRIGGER_DELAY_PRESETS[i][0] == ModuleRegistry.triggerDelayMin
                            && TRIGGER_DELAY_PRESETS[i][1] == ModuleRegistry.triggerDelayMax) {
                        current = i;
                        break;
                    }
                }
                int next = (current + 1) % TRIGGER_DELAY_PRESETS.length;
                ModuleRegistry.triggerDelayMin = TRIGGER_DELAY_PRESETS[next][0];
                ModuleRegistry.triggerDelayMax = TRIGGER_DELAY_PRESETS[next][1];
                ClientConfig.save();
                return true;
            }
        } else {
            blockSearchFocused = false;
        }
        return super.mouseClicked(event, doubleClick);
    }


    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (activeSlider != null && event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            updateViewmodelSlider(activeSlider, event.x() + deltaX);
            return true;
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (activeSlider != null && event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            activeSlider = null;
            ClientConfig.save();
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (editorWorkspace && verticalAmount != 0.0) {
            editorScroll = Math.max(0, Math.min(workspaceMaxScroll(),
                    editorScroll + (verticalAmount > 0 ? -42 : 42)));
            return true;
        }
        if (selected == ModuleCategory.BLOCKS && verticalAmount != 0.0) {
            int contentX = 16;
            int contentRight = contentX + contentWidth(contentX);
            int listTop = blockListY();
            int listBottom = blockFooterY() - 24;
            if (mouseX >= contentX && mouseX <= contentRight && mouseY >= listTop && mouseY <= listBottom) {
                int pageCount = Math.max(1, (filteredBlockIds().size() + blockPageSize() - 1) / blockPageSize());
                blockPage = Math.max(0, Math.min(pageCount - 1,
                        blockPage + (verticalAmount > 0 ? -1 : 1)));
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == GLFW.GLFW_KEY_ESCAPE && editorWorkspace) {
            editorWorkspace = false;
            editorMenuOpen = false;
            editorScroll = 0;
            return true;
        }
        if (event.key() == GLFW.GLFW_KEY_ESCAPE && editorMenuOpen) {
            editorMenuOpen = false;
            return true;
        }
        if (selected == ModuleCategory.BLOCKS && blockSearchFocused) {
            if (event.key() == GLFW.GLFW_KEY_BACKSPACE) {
                if (!blockSearch.isEmpty()) {
                    int end = blockSearch.offsetByCodePoints(blockSearch.length(), -1);
                    blockSearch = blockSearch.substring(0, end);
                    blockPage = 0;
                }
                return true;
            }
            if (event.key() == GLFW.GLFW_KEY_ENTER || event.key() == GLFW.GLFW_KEY_KP_ENTER
                    || event.key() == GLFW.GLFW_KEY_ESCAPE) {
                blockSearchFocused = false;
                return true;
            }
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (selected == ModuleCategory.BLOCKS && blockSearchFocused) {
            int codePoint = event.codepoint();
            if (Character.isValidCodePoint(codePoint) && !Character.isISOControl(codePoint)
                    && blockSearch.length() < 80) {
                blockSearch += new String(Character.toChars(codePoint));
                blockPage = 0;
                return true;
            }
        }
        return super.charTyped(event);
    }

    @Override
    public void onClose() {
        ClientConfig.save();
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() { return false; }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private float animateHover(String key, boolean hovered) {
        float current = hoverAmounts.getOrDefault(key, 0.0f);
        float target = hovered ? 1.0f : 0.0f;
        float next = current + (target - current) * 0.28f;
        if (Math.abs(target - next) < 0.01f) next = target;
        hoverAmounts.put(key, next);
        return next;
    }

    private void triggerClick(String key) {
        clickAmounts.put(key, 0.0f);
    }

    /** A short damped spring gives click feedback a little bounce without shifting hitboxes. */
    private float animateClick(String key) {
        Float storedAge = clickAmounts.get(key);
        if (storedAge == null) return 0.0f;
        float age = storedAge;
        float bounce = (float) (Math.cos(age * Math.PI * 4.0) * Math.exp(-age * 4.0));
        age += 0.085f;
        if (age >= 1.0f) clickAmounts.remove(key);
        else clickAmounts.put(key, age);
        return bounce;
    }

    /** Draws a softly glowing, continuously animated rainbow frame around a GUI element. */
    private static void rgbGlowFrame(GuiGraphics g, int x1, int y1, int x2, int y2,
                                     float phase, float strength) {
        if (x2 <= x1 || y2 <= y1 || strength <= 0.0f) return;
        float level = Math.max(0.0f, Math.min(1.0f, strength));
        drawRgbBorder(g, x1 - 4, y1 - 4, x2 + 4, y2 + 4, 4, phase, Math.round(24 * level));
        drawRgbBorder(g, x1 - 2, y1 - 2, x2 + 2, y2 + 2, 2, phase + 0.025f, Math.round(58 * level));
        drawRgbBorder(g, x1, y1, x2, y2, 1, phase, Math.round(230 * level));
    }

    /**
     * Draws a low-cost RGB frame. The previous implementation generated a point for
     * nearly every pixel on every edge, allocating thousands of tiny arrays per frame.
     * Eight solid edge/corner fills preserve the animated RGB look without per-pixel work.
     */
    private static void drawRgbBorder(GuiGraphics g, int x1, int y1, int x2, int y2,
                                      int thickness, float phase, int alpha) {
        if (alpha <= 0 || x2 <= x1 || y2 <= y1) return;
        int width = x2 - x1;
        int height = y2 - y1;
        int radius = Math.min(10, Math.min(width / 2, height / 2));
        int top = rainbowColor(phase, alpha);
        int right = rainbowColor(phase + 0.25f, alpha);
        int bottom = rainbowColor(phase + 0.5f, alpha);
        int left = rainbowColor(phase + 0.75f, alpha);

        // Straight portions meet the rounded corners exactly at their tangent points.
        g.fill(x1 + radius, y1, x2 - radius, y1 + thickness, top);
        g.fill(x2 - thickness, y1 + radius, x2, y2 - radius, right);
        g.fill(x1 + radius, y2 - thickness, x2 - radius, y2, bottom);
        g.fill(x1, y1 + radius, x1 + thickness, y2 - radius, left);

        // Rasterize four quarter-circle arcs; no square corner caps.
        double outer = radius;
        double inner = Math.max(0.0, radius - thickness);
        for (int row = 0; row < radius; row++) {
            double dy = radius - row - 0.5;
            int outerX = (int) Math.ceil(Math.sqrt(Math.max(0.0, outer * outer - dy * dy)));
            int innerX = inner <= 0.0 ? 0
                    : (int) Math.floor(Math.sqrt(Math.max(0.0, inner * inner - dy * dy)));
            int span = Math.max(1, outerX - innerX);
            // top-left and top-right
            g.fill(x1 + radius - outerX, y1 + row, x1 + radius - innerX, y1 + row + 1, top);
            g.fill(x2 - radius + innerX, y1 + row, x2 - radius + outerX, y1 + row + 1, right);
            // bottom-left and bottom-right
            g.fill(x1 + radius - outerX, y2 - row - 1, x1 + radius - innerX, y2 - row, left);
            g.fill(x2 - radius + innerX, y2 - row - 1, x2 - radius + outerX, y2 - row, bottom);
        }
    }

    private static int rainbowColor(float hue, int alpha) {
        float normalized = hue - (float) Math.floor(hue);
        float scaled = normalized * 6.0f;
        int sector = (int) scaled;
        float fraction = scaled - sector;
        int rising = Math.round(fraction * 255.0f);
        int falling = 255 - rising;
        int red, green, blue;
        switch (sector) {
            case 0 -> { red = 255; green = rising; blue = 0; }
            case 1 -> { red = falling; green = 255; blue = 0; }
            case 2 -> { red = 0; green = 255; blue = rising; }
            case 3 -> { red = 0; green = falling; blue = 255; }
            case 4 -> { red = rising; green = 0; blue = 255; }
            default -> { red = 255; green = 0; blue = falling; }
        }
        int a = Math.max(0, Math.min(255, alpha));
        return (a << 24) | (red << 16) | (green << 8) | blue;
    }

    private static void rounded(GuiGraphics g, int x1, int y1, int x2, int y2, int color) {
        int width = x2 - x1;
        int height = y2 - y1;
        if (width <= 0 || height <= 0) return;
        int radius = Math.min(14, Math.min(width / 2, height / 2));
        if (radius <= 1) {
            g.fill(x1, y1, x2, y2, color);
            return;
        }
        g.fill(x1, y1 + radius, x2, y2 - radius, color);
        for (int row = 0; row < radius; row++) {
            double dy = radius - row - 0.5;
            int inset = radius - (int) Math.floor(Math.sqrt(radius * radius - dy * dy));
            g.fill(x1 + inset, y1 + row, x2 - inset, y1 + row + 1, color);
            g.fill(x1 + inset, y2 - row - 1, x2 - inset, y2 - row, color);
        }
    }
}
