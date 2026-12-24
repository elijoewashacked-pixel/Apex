package com.apex.client.gui;

import com.apex.client.ApexHud;
import com.apex.client.ApexArmorHud;
import com.apex.client.ArmorHudSlotId;
import com.apex.client.ArmorHudSlotSettings;
import com.apex.client.HudElementId;
import com.apex.client.HudElementSettings;
import com.apex.client.HudAnchorMode;
import com.apex.client.HudAnchorLayout;
import com.apex.client.VisualSettings;
import com.apex.client.config.ClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumMap;
import java.util.Map;

/**
 * Minimal live HUD inspector. Elements are selected directly from the rendered game HUD;
 * no separate element list or static preview is used.
 */
public final class ApexHudEditorScreen extends Screen {
    private static final int PANEL_WIDTH = 438;
    private static final int MAX_PANEL_HEIGHT = 660;
    private static final int SLIDER_HEIGHT = 36;
    private static final int SLIDER_STEP = 43;
    private static final int[] INPUT_IDLE_COLORS = {
            0xFF101810, 0xFF151B24, 0xFF202631, 0xFF303744,
            0xFF171717, 0xFF232323, 0xFF26332C, 0xFF343434
    };
    private static final int[] INPUT_PRESSED_COLORS = {
            0xFF22C55E, 0xFF16A34A, 0xFF06B6D4, 0xFF3B82F6,
            0xFFA855F7, 0xFFF59E0B, 0xFFEF4444, 0xFFFFFFFF
    };
    private static final int[] COLORS = {
            0xFF8BE9FF, 0xFFB9A4FF, 0xFFFFA6C9, 0xFF7EE7A9,
            0xFFFFC98B, 0xFF8CAEFF, 0xFF72E3D5, 0xFFFFFFFF
    };

    private enum Property { X, Y, SCALE, OPACITY, BACKGROUND_OPACITY, ARMOR_SPACING,
        ARMOR_VERTICAL_SPACING, ARMOR_ICON_SIZE, ARMOR_BAR_WIDTH, ARMOR_BAR_THICKNESS,
        ARMOR_TEXT_SCALE, MOUSE_SENSITIVITY }
    private enum Toggle { ENABLED, BACKGROUND, THEME, DYNAMIC, FADE }
    private enum BrowserType { ELEMENT, ARMOR_SLOT, FOOD, SCOREBOARD }
    private record BrowserEntry(BrowserType type, HudElementId element, ArmorHudSlotId armorSlot,
                                String key, String label, String group) {}
    private record Rect(int x, int y, int w, int h) {}

    private final Screen parent;
    private final boolean previousHideGui;
    private boolean guiStateRestored;
    private HudElementId selected = HudElementId.FPS;
    private boolean editingArmorHud;
    private boolean browsingModules;
    private boolean editingScoreboardHud;
    private boolean inspectorHidden = true;
    private int browserCategory;
    private EditBox browserSearchBox;
    private boolean draggingArmorHud;
    private boolean draggingArmorPiece;
    private ArmorHudSlotId selectedArmorPiece;
    private double armorPieceDragOffsetX, armorPieceDragOffsetY;
    private boolean draggingScoreboardHud;
    private double scoreboardDragOffsetX, scoreboardDragOffsetY;
    private int panelX, panelY, panelW, panelH;
    private int inspectorX, inspectorW;
    private int contentTop, viewportBottom, viewportHeight, contentHeight;
    private int scroll;
    private Property draggingProperty;
    private boolean draggingWorldElement;
    private boolean resizingWorldElement;
    private boolean resizingArmorHud;
    private float armorResizeStartScale;
    private double armorResizeStartMouseX, armorResizeStartMouseY;
    private int armorResizeStartWidth, armorResizeStartHeight;
    private float resizeStartScale;
    private double resizeStartMouseX, resizeStartMouseY;
    private int resizeStartWidth, resizeStartHeight;
    private double dragOffsetX, dragOffsetY;
    private int guideX = -1, guideY = -1;
    private final Map<Toggle, Float> toggleAnimations = new EnumMap<>(Toggle.class);
    private final Deque<String> undoHistory = new ArrayDeque<>();
    private final Deque<String> redoHistory = new ArrayDeque<>();
    private final String initialSnapshot;
    private String historyState;
    private static final int MAX_UNDO_STEPS = 64;
    private long lastToggleFrameNanos;
    private float toggleFrameDelta;

    public static ApexHudEditorScreen openModuleBrowser(Screen parent) {
        ApexHudEditorScreen screen = new ApexHudEditorScreen(parent);
        screen.browsingModules = true;
        screen.inspectorHidden = false;
        return screen;
    }

    public ApexHudEditorScreen(Screen parent) {
        this(parent, false);
    }

    public ApexHudEditorScreen(Screen parent, boolean editArmorHud) {
        super(Component.literal("Apex HUD Studio"));
        this.parent = parent;
        this.previousHideGui = Minecraft.getInstance().options.hideGui;
        this.editingArmorHud = editArmorHud;
        this.initialSnapshot = ClientConfig.captureSnapshot();
        this.historyState = initialSnapshot;
    }

    @Override
    protected void init() {
        clearWidgets();
        browserSearchBox = null;
        if (browsingModules) {
            panelW = Math.max(1, Math.min(1160, width - 16));
            panelH = Math.max(1, Math.min(760, height - 16));
        } else {
            panelW = Math.max(1, Math.min(PANEL_WIDTH, width - 16));
            panelH = (editingArmorHud || editingScoreboardHud)
                    ? Math.max(1, Math.min(460, height - 88))
                    : Math.max(1, Math.min(MAX_PANEL_HEIGHT, height - 16));
        }
        panelX = browsingModules ? Math.max(8, (width - panelW) / 2)
                : editingScoreboardHud ? 8 : Math.max(8, width - panelW - 8);
        panelY = browsingModules ? Math.max(8, (height - panelH) / 2)
                : (editingArmorHud || editingScoreboardHud)
                    ? Math.max(8, height - panelH - 8)
                    : Math.max(8, (height - panelH) / 2);
        inspectorX = panelX + 14;
        inspectorW = Math.max(1, panelW - 28);
        contentTop = panelY + (browsingModules
                ? (compactModuleBrowserHeader() ? 155 : 134) : 119);
        viewportBottom = panelY + panelH - 43;
        viewportHeight = Math.max(1, viewportBottom - contentTop);
        updateContentHeight();
        scroll = Math.max(0, Math.min(scroll, maxScroll()));
        if (browsingModules) {
            if (compactModuleBrowserHeader()) {
                int searchWidth = Math.max(1, panelW - 126);
                browserSearchBox = new EditBox(font, panelX + 14,
                        panelY + 78, searchWidth, 22, Component.empty());
            } else {
                int searchWidth = Math.max(160, Math.min(280, panelW - 420));
                browserSearchBox = new EditBox(font, panelX + panelW - searchWidth - 20,
                        panelY + 51, searchWidth, 22, Component.empty());
            }
            browserSearchBox.setHint(Component.literal("Search HUD modules"));
            browserSearchBox.setMaxLength(64);
            browserSearchBox.setBordered(false);
            browserSearchBox.setTextColor(0xFFE8EEF7);
            browserSearchBox.setResponder(value -> { scroll = 0; updateContentHeight(); });
            addRenderableWidget(browserSearchBox);
        }
        VisualSettings.hudEditorActive = true;
        // Canvas mode leaves the live Minecraft HUD and world visible.
        Minecraft.getInstance().options.hideGui = !editingScoreboardHud && !inspectorHidden;
    }

    private HudElementSettings settings() {
        return VisualSettings.hudElement(selected);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        // Keep the real world and live HUD visible behind the inspector.
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        long toggleNow = System.nanoTime();
        toggleFrameDelta = lastToggleFrameNanos == 0L ? 0.05f
                : Math.max(0.0f, Math.min(0.05f, (toggleNow - lastToggleFrameNanos) / 1_000_000_000.0f));
        lastToggleFrameNanos = toggleNow;
        if (editingScoreboardHud) {
            drawScoreboardSelection(g);
        } else {
            // The canvas is an editor preview, so it must remain editable even when the
            // global in-game HUD switch is off. Individual module switches stay intact.
            if (!editingArmorHud) ApexHud.renderEditorPreview(g, selected);
            if (editingArmorHud || VisualSettings.armorHudEnabled) ApexArmorHud.renderEditorPreview(g);
            drawWorldSelection(g);
        }

        if (inspectorHidden) {
            drawFocusToolbar(g, mouseX, mouseY);
            drawOpenGuiButton(g, mouseX, mouseY);
            super.render(g, mouseX, mouseY, delta);
            return;
        }

        ApexEditorComponents.drawGlassSurface(g, panelX, panelY, panelX + panelW,
                panelY + panelH, 16, 0xD50A1422, 66, 42, VisualSettings.accentColor);
        ApexEditorComponents.drawText(g, font, "APEX  /  HUD STUDIO", panelX + 15, panelY + 12,
                ApexTheme.current().textPrimary(), ApexTheme.current());
        ApexEditorComponents.drawText(g, font, panelW < 560
                        ? "LIVE HUD EDITOR  ·  DRAG TO POSITION"
                        : "LIVE ELEMENT EDITOR  ·  GTA-STYLE RADIAL NAVIGATION",
                panelX + 15, panelY + 29, ApexTheme.current().textSecondary(), ApexTheme.current());
        ApexEditorComponents.drawPill(g, font, panelX + panelW - 76,
                panelY + 10, 62, 22, "SAVE", false, VisualSettings.accentColor);
        ApexEditorComponents.drawPill(g, font, panelX + panelW - 145,
                panelY + 10, 62, 22, "DISCARD", false, VisualSettings.accentColor);
        Rect hidePanel = hideInspectorRect();
        ApexEditorComponents.drawPill(g, font, hidePanel.x(), hidePanel.y(), hidePanel.w(), hidePanel.h(),
                "CANVAS", false, VisualSettings.accentColor);

        g.fill(panelX + 12, panelY + 43, panelX + panelW - 12,
                panelY + 44, ApexEditorComponents.withAlpha(ApexTheme.current().specularColor(), Math.max(14, ApexTheme.current().specularAlpha() / 4)));
        if (browsingModules) {
            String[] tabs = {"ALL", "HUD", "VISUAL", "INFO", "FAVORITES"};
            for (int i = 0; i < tabs.length; i++) {
                Rect tab = browserCategoryRect(i);
                boolean hovered = ApexEditorComponents.contains(mouseX, mouseY,
                        tab.x(), tab.y(), tab.w(), tab.h());
                ApexEditorComponents.drawPill(g, font, tab.x(), tab.y(), tab.w(), tab.h(),
                        tabs[i], browserCategory == i || hovered, VisualSettings.accentColor);
            }
            Rect tintChoice = browserIconTintRect();
            ApexEditorComponents.drawPill(g, font, tintChoice.x(), tintChoice.y(), tintChoice.w(), tintChoice.h(),
                    VisualSettings.moduleIconColorMode == 0 ? "ICONS: WHITE" : "ICONS: GRAY",
                    false, VisualSettings.accentColor);
            if (browserSearchBox != null) {
                ApexEditorComponents.drawGlassSurface(g, browserSearchBox.getX() - 8,
                        browserSearchBox.getY() - 3,
                        browserSearchBox.getX() + browserSearchBox.getWidth() + 8,
                        browserSearchBox.getY() + browserSearchBox.getHeight() + 3, 7,
                        0xB90C1724, 42, 24, VisualSettings.accentColor);
            }
        }
        String inspectorHeading = editingScoreboardHud ? "SCOREBOARD"
                : editingArmorHud ? "ARMOR HUD" : selected.label();
        if (!browsingModules) {
            ApexEditorComponents.drawText(g, font, inspectorHeading,
                    inspectorX + 2, panelY + 70, ApexTheme.current().textPrimary(), ApexTheme.current());
        }
        if (!editingScoreboardHud && !browsingModules) {
            Rect enabled = toggleRect(Toggle.ENABLED);
            ApexEditorComponents.drawText(g, font, "VIS", enabled.x(), enabled.y() + 7,
                    ApexTheme.current().textPrimary(), ApexTheme.current());
            boolean targetEnabled = editingArmorHud
                    ? VisualSettings.armorHudEnabled : settings().enabled;
            ApexEditorComponents.drawSwitch(g, enabled.x() + enabled.w() - 38,
                    enabled.y() + 2, 34, 18, targetEnabled ? 1.0f : 0.0f);
        }

        if (!browsingModules) {
        ApexEditorComponents.drawPill(g, font, modeRect().x(), modeRect().y(),
                modeRect().w(), modeRect().h(), editingArmorHud ? "HUD WIDGETS" : "ARMOR HUD",
                false, VisualSettings.accentColor);
        ApexEditorComponents.drawPill(g, font, scoreboardRect().x(), scoreboardRect().y(),
                scoreboardRect().w(), scoreboardRect().h(), "SCOREBOARD",
                editingScoreboardHud, VisualSettings.accentColor);
        }

        drawQuickToggle(g, masterHudRect(), "ALL HUDS", VisualSettings.hudEnabled);
        drawQuickToggle(g, armorHudRect(), "ARMOR", VisualSettings.armorHudEnabled);
        Rect moduleBrowser = moduleBrowserRect();
        ApexEditorComponents.drawPill(g, font, moduleBrowser.x(), moduleBrowser.y(),
                moduleBrowser.w(), moduleBrowser.h(),
                browsingModules && panelW < 560 ? "MODULES" : "ALL MODULES  ·  " + browserModuleCount(),
                browsingModules, VisualSettings.accentColor);
        ApexEditorComponents.drawText(g, font, browsingModules
                        ? (panelW < 560 ? "Tap a card to edit." : "Choose any HUD element from the complete list.")
                        : "Drag an item to move it.  ·  TAB cycles widgets.",
                panelX + 215, browsingModules ? browserToolbarY() + 25 : panelY + 106,
                ApexTheme.current().textSecondary(), ApexTheme.current());
        int toolbarDividerY = browsingModules ? browserToolbarDividerY() : panelY + 113;
        g.fill(panelX + 12, toolbarDividerY, panelX + panelW - 12,
                toolbarDividerY + 1, ApexEditorComponents.withAlpha(ApexTheme.current().specularColor(), Math.max(12, ApexTheme.current().specularAlpha() / 5)));

        updateContentHeight();
        g.enableScissor(inspectorX + 2, contentTop,
                inspectorX + inspectorW - 2, viewportBottom);
        drawInspector(g, mouseX, mouseY);
        g.disableScissor();

        if (maxScroll() > 0) {
            ApexEditorComponents.drawScrollbar(g, panelX + panelW - 5,
                    contentTop + 2, viewportBottom - 2, viewportHeight,
                    contentHeight, scroll, VisualSettings.accentColor);
        }
        g.fill(panelX + 12, panelY + panelH - 33, panelX + panelW - 12,
                panelY + panelH - 32, ApexEditorComponents.withAlpha(ApexTheme.current().specularColor(), Math.max(14, ApexTheme.current().specularAlpha() / 4)));
        ApexEditorComponents.drawText(g, font, "CTRL+Z undo  ·  CTRL+Y redo  ·  ESC saves  ·  DISCARD restores session start",
                panelX + 15, panelY + panelH - 22, ApexTheme.current().textSecondary(), ApexTheme.current());

        Minecraft client = Minecraft.getInstance();
        if (client.player == null && !editingScoreboardHud) {
            ApexEditorComponents.drawText(g, font, "Join a world to see the live HUD.", panelX + 15, panelY + panelH - 50, ApexTheme.current().textWarning(), ApexTheme.current());
        } else if (editingScoreboardHud) {
            ApexEditorComponents.drawText(g, font, "Live server sidebar · drag the real scoreboard to move it.",
                    panelX + 15, panelY + panelH - 50, ApexTheme.current().textSecondary(), ApexTheme.current());
        } else if (!VisualSettings.hudEnabled) {
            ApexEditorComponents.drawText(g, font, "All HUD previews are hidden. Turn them back on to edit visually.", panelX + 15, panelY + panelH - 50, ApexTheme.current().textWarning(), ApexTheme.current());
        } else if (editingArmorHud && !VisualSettings.armorHudEnabled) {
            ApexEditorComponents.drawText(g, font, "Armor HUD is disabled. Its editor preview remains visible.", panelX + 15, panelY + panelH - 50, ApexTheme.current().textWarning(), ApexTheme.current());
        } else if (!editingArmorHud && !settings().enabled) {
            ApexEditorComponents.drawText(g, font, "This widget is hidden in-game. A dim preview is shown while editing.", panelX + 15, panelY + panelH - 50, ApexTheme.current().textWarning(), ApexTheme.current());
        }
        drawOpenGuiButton(g, mouseX, mouseY);
        super.render(g, mouseX, mouseY, delta);
    }

    private void drawInspector(GuiGraphics g, int mouseX, int mouseY) {
        ApexEditorComponents.drawGlassSurface(g, inspectorX, contentTop - 2,
                inspectorX + inspectorW, viewportBottom, 12,
                0x86101D2C, 48, 28, VisualSettings.accentColor);
        if (editingArmorHud) {
            drawArmorInspector(g, mouseX, mouseY);
            return;
        }
        if (editingScoreboardHud) {
            drawScoreboardInspector(g, mouseX, mouseY);
            return;
        }
        if (browsingModules) {
            drawModuleBrowser(g, mouseX, mouseY);
            return;
        }
        if (selected == HudElementId.INPUT_HUD) {
            drawInputHudInspector(g, mouseX, mouseY);
            return;
        }

        Property[] properties = activeProperties();
        for (int i = 0; i < properties.length; i++) {
            Property property = properties[i];
            Rect rect = sliderRect(property);
            double value = valueOf(property);
            boolean hovered = ApexEditorComponents.contains(mouseX, mouseY,
                    rect.x(), rect.y(), rect.w(), rect.h());
            ApexEditorComponents.drawSlider(g, font, propertyLabel(property),
                    rect.x(), rect.y(), rect.w(), rect.h(),
                    value, minOf(property), maxOf(property),
                    VisualSettings.accentColor, settings().enabled, hovered);
        }

        drawToggle(g, Toggle.BACKGROUND, "BACKGROUND", toggleRect(Toggle.BACKGROUND));
        drawToggle(g, Toggle.THEME, "THEME COLOR", toggleRect(Toggle.THEME));
        drawToggle(g, Toggle.DYNAMIC, "DYNAMIC COLOR", toggleRect(Toggle.DYNAMIC));
        drawToggle(g, Toggle.FADE, "FADE ANIMATION", toggleRect(Toggle.FADE));

        int alignY = alignmentY();
        ApexEditorComponents.drawText(g, font, "SCREEN POSITION ANCHORS",
                inspectorX + 10, alignY + 2,
                ApexTheme.current().textSecondary(), ApexTheme.current());
        Rect horizontalAnchor = horizontalAnchorRect();
        Rect verticalAnchor = verticalAnchorRect();
        ApexEditorComponents.drawPill(g, font, horizontalAnchor.x(), horizontalAnchor.y(),
                horizontalAnchor.w(), horizontalAnchor.h(),
                "HORIZONTAL  ·  " + anchorLabel(settings().horizontalAnchor,
                        settings().anchorSettingsConfigured, true),
                false, VisualSettings.accentColor);
        ApexEditorComponents.drawPill(g, font, verticalAnchor.x(), verticalAnchor.y(),
                verticalAnchor.w(), verticalAnchor.h(),
                "VERTICAL  ·  " + anchorLabel(settings().verticalAnchor,
                        settings().anchorSettingsConfigured, false),
                false, VisualSettings.accentColor);
        ApexEditorComponents.drawText(g, font,
                "AUTO snaps to the nearest edge or center when you drag.",
                inspectorX + 10, alignY + 44,
                ApexTheme.current().textMuted(), ApexTheme.current());

        int colorY = paletteY();
        boolean keystrokes = selected == HudElementId.KEYSTROKES;
        String mode = keystrokes
                ? (VisualSettings.keystrokesUseThemeColor ? "USING THEME" : "CUSTOM COLORS")
                : (settings().useThemeColor ? "USING THEME" : "CUSTOM COLOR");
        String colorLabel = keystrokes ? "PRESSED KEY COLOR"
                : selected == HudElementId.CPS ? "CLICK FLASH COLOR" : "TEXT COLOR";
        ApexEditorComponents.drawText(g, font, colorLabel, inspectorX + 10, colorY - 16,
                ApexTheme.current().textSecondary(), ApexTheme.current());
        ApexEditorComponents.drawText(g, font, mode,
                inspectorX + inspectorW - font.width(mode) - 10, colorY - 16,
                ApexTheme.current().textPrimary(), ApexTheme.current());
        drawColorPalette(g, colorY, mouseX, mouseY);
        if (keystrokes) {
            int idleY = idlePaletteY();
            ApexEditorComponents.drawText(g, font, "IDLE KEY COLOR", inspectorX + 10, idleY - 14,
                    ApexTheme.current().textSecondary(), ApexTheme.current());
            drawPaletteRow(g, idleY, mouseX, mouseY, VisualSettings.keystrokesIdleColor);
        }

        Rect reset = resetRect();
        ApexEditorComponents.drawPill(g, font, reset.x(), reset.y(),
                reset.w(), reset.h(), "RESET ELEMENT", false, VisualSettings.accentColor);
        ApexEditorComponents.drawText(g, font, "Only " + selected.label() + " is modified.", reset.x() + reset.w() + 9, reset.y() + 8, ApexTheme.current().textSecondary(), ApexTheme.current());
    }

    private int inputPartsY() {
        return baseY() + activeProperties().length * SLIDER_STEP + 10;
    }
    private Rect inputPartRect(int index) {
        int colW = Math.max(1, (inspectorW - 32) / 3);
        int row = index / 3, col = index % 3;
        return new Rect(inspectorX + 10 + col * (colW + 6), inputPartsY() + row * 29, colW, 24);
    }
    private int inputIdlePaletteY() { return inputPartsY() + 3 * 29 + 19; }
    private int inputPressedPaletteY() { return inputIdlePaletteY() + 37; }
    private int inputShapeY() { return inputPressedPaletteY() + 32; }
    private int inputShapeRows() { return (10 + 2) / 3; }
    private Rect inputShapeRect(int index) {
        int colW = Math.max(1, (inspectorW - 32) / 3);
        int row = index / 3, col = index % 3;
        return new Rect(inspectorX + 10 + col * (colW + 6), inputShapeY() + row * 29, colW, 24);
    }
    private static String shapeName(int shape) {
        return switch (shape) {
            case 1 -> "SQUARE";
            case 2 -> "SOFT";
            case 3 -> "PILL";
            case 4 -> "OUTLINE";
            default -> "CLASSIC";
        };
    }
    private static final String[] INPUT_SHAPE_LABELS = {
            "W KEY", "A KEY", "S KEY", "D KEY", "SPACE",
            "LMB", "RMB", "MOUSE FIELD", "MOUSE DOT", "CPS"
    };
    private int inputShapeValue(int index) {
        return switch (index) {
            case 0 -> VisualSettings.inputHudWShape;
            case 1 -> VisualSettings.inputHudAShape;
            case 2 -> VisualSettings.inputHudSShape;
            case 3 -> VisualSettings.inputHudDShape;
            case 4 -> VisualSettings.inputHudSpaceShape;
            case 5 -> VisualSettings.inputHudLmbShape;
            case 6 -> VisualSettings.inputHudRmbShape;
            case 7 -> VisualSettings.inputHudMouseSensorShape;
            case 8 -> VisualSettings.inputHudMouseDotShape;
            case 9 -> VisualSettings.inputHudCpsShape;
            default -> 0;
        };
    }
    private void cycleInputShape(int index) {
        int next = (inputShapeValue(index) + 1) % 5;
        switch (index) {
            case 0 -> VisualSettings.inputHudWShape = next;
            case 1 -> VisualSettings.inputHudAShape = next;
            case 2 -> VisualSettings.inputHudSShape = next;
            case 3 -> VisualSettings.inputHudDShape = next;
            case 4 -> VisualSettings.inputHudSpaceShape = next;
            case 5 -> VisualSettings.inputHudLmbShape = next;
            case 6 -> VisualSettings.inputHudRmbShape = next;
            case 7 -> VisualSettings.inputHudMouseSensorShape = next;
            case 8 -> VisualSettings.inputHudMouseDotShape = next;
            case 9 -> VisualSettings.inputHudCpsShape = next;
        }
    }
    private Rect inputColorCell(int index, int y) {
        int available = Math.max(1, inspectorW - 20), startX = inspectorX + 10;
        int left = startX + index * available / 8, right = startX + (index + 1) * available / 8;
        return new Rect(left + 1, y, Math.max(1, right - left - 2), 20);
    }
    private Rect inputResetRect() {
        return new Rect(inspectorX + 10, inputShapeY() + inputShapeRows() * 29 + 7,
                Math.min(112, Math.max(1, inspectorW - 20)), 24);
    }
    private static String[] inputPartLabels() {
        return new String[]{"W KEY", "A KEY", "S KEY", "D KEY", "SPACE", "LMB", "RMB", "CPS", "MOUSE SENSOR"};
    }
    private boolean inputPartEnabled(int index) {
        return switch (index) {
            case 0 -> VisualSettings.inputHudShowW;
            case 1 -> VisualSettings.inputHudShowA;
            case 2 -> VisualSettings.inputHudShowS;
            case 3 -> VisualSettings.inputHudShowD;
            case 4 -> VisualSettings.inputHudShowSpace;
            case 5 -> VisualSettings.inputHudShowLmb;
            case 6 -> VisualSettings.inputHudShowRmb;
            case 7 -> VisualSettings.inputHudShowCps;
            case 8 -> VisualSettings.inputHudShowMouseSensor;
            default -> false;
        };
    }
    private void toggleInputPart(int index) {
        switch (index) {
            case 0 -> VisualSettings.inputHudShowW = !VisualSettings.inputHudShowW;
            case 1 -> VisualSettings.inputHudShowA = !VisualSettings.inputHudShowA;
            case 2 -> VisualSettings.inputHudShowS = !VisualSettings.inputHudShowS;
            case 3 -> VisualSettings.inputHudShowD = !VisualSettings.inputHudShowD;
            case 4 -> VisualSettings.inputHudShowSpace = !VisualSettings.inputHudShowSpace;
            case 5 -> VisualSettings.inputHudShowLmb = !VisualSettings.inputHudShowLmb;
            case 6 -> VisualSettings.inputHudShowRmb = !VisualSettings.inputHudShowRmb;
            case 7 -> VisualSettings.inputHudShowCps = !VisualSettings.inputHudShowCps;
            case 8 -> VisualSettings.inputHudShowMouseSensor = !VisualSettings.inputHudShowMouseSensor;
        }
    }
    private void drawInputHudInspector(GuiGraphics g, int mouseX, int mouseY) {
        for (Property property : activeProperties()) {
            Rect rect = sliderRect(property);
            ApexEditorComponents.drawSlider(g, font, propertyLabel(property),
                    rect.x(), rect.y(), rect.w(), rect.h(), valueOf(property),
                    minOf(property), maxOf(property), VisualSettings.accentColor,
                    settings().enabled,
                    ApexEditorComponents.contains(mouseX, mouseY, rect.x(), rect.y(), rect.w(), rect.h()));
        }
        ApexEditorComponents.drawText(g, font, "VISIBLE COMPONENTS", inspectorX + 10,
                inputPartsY() - 13, ApexTheme.current().textSecondary(), ApexTheme.current());
        String[] labels = inputPartLabels();
        for (int i = 0; i < labels.length; i++) {
            Rect rect = inputPartRect(i);
            boolean enabled = inputPartEnabled(i);
            ApexEditorComponents.drawPill(g, font, rect.x(), rect.y(), rect.w(), rect.h(),
                    labels[i] + (enabled ? "  ON" : "  OFF"),
                    enabled || ApexEditorComponents.contains(mouseX, mouseY, rect.x(), rect.y(), rect.w(), rect.h()),
                    VisualSettings.accentColor);
        }
        ApexEditorComponents.drawText(g, font, "IDLE KEY COLOR", inspectorX + 10,
                inputIdlePaletteY() - 13, ApexTheme.current().textSecondary(), ApexTheme.current());
        for (int i = 0; i < 8; i++) {
            Rect cell = inputColorCell(i, inputIdlePaletteY());
            ApexEditorComponents.drawSwatch(g, cell.x(), cell.y() + 1, cell.w(), 18,
                    INPUT_IDLE_COLORS[i], ApexTheme.current(),
                    VisualSettings.inputHudIdleColor == INPUT_IDLE_COLORS[i],
                    ApexEditorComponents.contains(mouseX, mouseY, cell.x(), cell.y(), cell.w(), cell.h()));
        }
        ApexEditorComponents.drawText(g, font, "PRESSED KEY COLOR", inspectorX + 10,
                inputPressedPaletteY() - 13, ApexTheme.current().textSecondary(), ApexTheme.current());
        for (int i = 0; i < 8; i++) {
            Rect cell = inputColorCell(i, inputPressedPaletteY());
            ApexEditorComponents.drawSwatch(g, cell.x(), cell.y() + 1, cell.w(), 18,
                    INPUT_PRESSED_COLORS[i], ApexTheme.current(),
                    VisualSettings.inputHudPressedColor == INPUT_PRESSED_COLORS[i],
                    ApexEditorComponents.contains(mouseX, mouseY, cell.x(), cell.y(), cell.w(), cell.h()));
        }
        ApexEditorComponents.drawText(g, font, "COMPONENT SHAPES  ·  CLICK TO CYCLE",
                inspectorX + 10, inputShapeY() - 13,
                ApexTheme.current().textSecondary(), ApexTheme.current());
        for (int i = 0; i < INPUT_SHAPE_LABELS.length; i++) {
            Rect shape = inputShapeRect(i);
            boolean hovered = ApexEditorComponents.contains(mouseX, mouseY,
                    shape.x(), shape.y(), shape.w(), shape.h());
            ApexEditorComponents.drawPill(g, font, shape.x(), shape.y(), shape.w(), shape.h(),
                    INPUT_SHAPE_LABELS[i] + "  ·  " + shapeName(inputShapeValue(i)),
                    hovered || inputShapeValue(i) != 0, VisualSettings.accentColor);
        }
        Rect reset = inputResetRect();
        ApexEditorComponents.drawPill(g, font, reset.x(), reset.y(), reset.w(), reset.h(),
                "RESET INPUT HUD", false, VisualSettings.accentColor);
    }

    private void drawArmorInspector(GuiGraphics g, int mouseX, int mouseY) {
        for (Property property : activeProperties()) {
            Rect rect = sliderRect(property);
            ApexEditorComponents.drawSlider(g, font, propertyLabel(property),
                    rect.x(), rect.y(), rect.w(), rect.h(), valueOf(property), minOf(property),
                    maxOf(property), VisualSettings.accentColor, VisualSettings.armorHudEnabled,
                    ApexEditorComponents.contains(mouseX, mouseY, rect.x(), rect.y(), rect.w(), rect.h()));
        }
        int y = armorTogglesY();
        int colW = Math.max(1, (inspectorW - 38) / 3);
        drawQuickToggle(g, new Rect(inspectorX + 10, y, colW, 24), "DURABILITY BAR", VisualSettings.armorHudDurability);
        drawQuickToggle(g, new Rect(inspectorX + 19 + colW, y, colW, 24), "DURABILITY TEXT", VisualSettings.armorHudDurabilityNumbers);
        drawQuickToggle(g, new Rect(inspectorX + 28 + colW * 2, y, colW, 24), "ITEM ICONS", VisualSettings.armorHudShowItems);
        y += 29;
        drawQuickToggle(g, new Rect(inspectorX + 10, y, colW, 24), "MAIN HAND", VisualSettings.armorHudShowMainHand);
        drawQuickToggle(g, new Rect(inspectorX + 19 + colW, y, colW, 24), "OFFHAND", VisualSettings.armorHudShowOffhand);
        drawQuickToggle(g, new Rect(inspectorX + 28 + colW * 2, y, colW, 24), "HIDE EMPTY", VisualSettings.armorHudHideEmptySlots);
        y += 29;
        drawQuickToggle(g, new Rect(inspectorX + 10, y, colW, 24), "AUTO COLORS", VisualSettings.armorHudAutoColors);
        drawQuickToggle(g, new Rect(inspectorX + 19 + colW, y, colW, 24), "LOW WARNINGS", VisualSettings.armorHudLowWarnings);
        drawQuickToggle(g, new Rect(inspectorX + 28 + colW * 2, y, colW, 24), "BAR TRACK", VisualSettings.armorHudBarTrack);
        y += 29;
        int slotW = Math.max(1, (inspectorW - 48) / 4);
        drawQuickToggle(g, new Rect(inspectorX + 10, y, slotW, 24), "HELMET", VisualSettings.armorHudHelmetEnabled);
        drawQuickToggle(g, new Rect(inspectorX + 22 + slotW, y, slotW, 24), "CHEST", VisualSettings.armorHudChestEnabled);
        drawQuickToggle(g, new Rect(inspectorX + 34 + slotW * 2, y, slotW, 24), "LEGS", VisualSettings.armorHudLeggingsEnabled);
        drawQuickToggle(g, new Rect(inspectorX + 46 + slotW * 3, y, slotW, 24), "BOOTS", VisualSettings.armorHudBootsEnabled);
        y += 29;
        drawQuickToggle(g, new Rect(inspectorX + 10, y, colW, 24), "MAIN-HAND ROW", VisualSettings.armorHudMainHandEnabled);
        drawQuickToggle(g, new Rect(inspectorX + 19 + colW, y, colW, 24), "OFFHAND ROW", VisualSettings.armorHudOffhandEnabled);
        drawQuickToggle(g, new Rect(inspectorX + 28 + colW * 2, y, colW, 24),
                "MOVE PIECES", VisualSettings.armorHudIndependentPiecesEnabled);
        drawQuickToggle(g, armorBackgroundToggleRect(), "BACKGROUND", VisualSettings.armorHudBackground);
        drawQuickToggle(g, armorArrowsToggleRect(), "ARROWS", VisualSettings.armorHudShowArrows);

        if (VisualSettings.armorHudIndependentPiecesEnabled && selectedArmorPiece != null) {
            ArmorHudSlotSettings piece = VisualSettings.armorHudPiece(selectedArmorPiece);
            int pieceY = armorTogglesY() + 145;
            int pieceW = Math.max(1, (inspectorW - 38) / 3);
            drawQuickToggle(g, new Rect(inspectorX + 10, pieceY, pieceW, 23), "PIECE TEXT", piece.showDurabilityText);
            drawQuickToggle(g, new Rect(inspectorX + 19 + pieceW, pieceY, pieceW, 23), "PIECE BAR", piece.showDurabilityBar);
            drawQuickToggle(g, new Rect(inspectorX + 28 + pieceW * 2, pieceY, pieceW, 23), "PIECE ICON", piece.showItemIcon);
            String selectedName = selectedArmorPiece.name().replace('_', ' ');
            ApexEditorComponents.drawText(g, font, "EDITING PIECE  ·  " + selectedName,
                    inspectorX + 10, armorLayoutRect().y() - 14,
                    ApexTheme.current().textSecondary(), ApexTheme.current());
        }
        Rect layout = armorLayoutRect();
        ApexEditorComponents.drawPill(g, font, layout.x(), layout.y(), layout.w(), layout.h(),
                "LAYOUT  " + (VisualSettings.armorHudVerticalLayout ? "VERTICAL" : "HORIZONTAL"),
                false, VisualSettings.accentColor);
        Rect position = armorNumberPositionRect();
        String side = VisualSettings.armorHudVerticalLayout
                ? (VisualSettings.armorHudVerticalNumbersLeft ? "NUMBERS LEFT" : "NUMBERS RIGHT")
                : (VisualSettings.armorHudHorizontalNumbersAbove ? "NUMBERS ABOVE" : "NUMBERS BELOW");
        ApexEditorComponents.drawPill(g, font, position.x(), position.y(), position.w(), position.h(),
                side, false, VisualSettings.accentColor);
        drawArmorColorPalette(g, "BAR COLOR", armorColorRowY(0), VisualSettings.armorHudDurabilityColor);
        drawArmorColorPalette(g, "TEXT COLOR", armorColorRowY(1), VisualSettings.armorHudTextColor);
        drawArmorColorPalette(g, "BACKGROUND COLOR", armorColorRowY(2), VisualSettings.armorHudBackgroundColor);
        Rect reset = resetRect();
        ApexEditorComponents.drawPill(g, font, reset.x(), reset.y(), reset.w(), reset.h(),
                "RESET ARMOR HUD", false, VisualSettings.accentColor);
    }

    private void drawScoreboardInspector(GuiGraphics g, int mouseX, int mouseY) {
        for (Property property : activeProperties()) {
            Rect rect = sliderRect(property);
            boolean hovered = ApexEditorComponents.contains(mouseX, mouseY,
                    rect.x(), rect.y(), rect.w(), rect.h());
            ApexEditorComponents.drawSlider(g, font, propertyLabel(property),
                    rect.x(), rect.y(), rect.w(), rect.h(), valueOf(property),
                    minOf(property), maxOf(property), VisualSettings.accentColor,
                    true, hovered);
        }
        drawQuickToggle(g, scoreboardEnabledRect(), "SHOW VANILLA SCOREBOARD", VisualSettings.scoreboardEnabled);
        Rect reset = resetRect();
        ApexEditorComponents.drawPill(g, font, reset.x(), reset.y(),
                reset.w(), reset.h(), "RESET SCOREBOARD", false, VisualSettings.accentColor);
        ApexEditorComponents.drawText(g, font, "Drag the real sidebar at the right edge.",
                reset.x() + reset.w() + 9, reset.y() + 8,
                ApexTheme.current().textSecondary(), ApexTheme.current());
    }

    /** Minecraft renders the actual server objective; this overlay is only an edit outline. */
    private void drawScoreboardSelection(GuiGraphics g) {
        Rect b = scoreboardEditBounds();
        int color = ApexEditorComponents.withAlpha(VisualSettings.accentColor, 225);
        g.fill(b.x(), b.y(), b.x() + b.w(), b.y() + 1, color);
        g.fill(b.x(), b.y() + b.h() - 1, b.x() + b.w(), b.y() + b.h(), color);
        g.fill(b.x(), b.y(), b.x() + 1, b.y() + b.h(), color);
        g.fill(b.x() + b.w() - 1, b.y(), b.x() + b.w(), b.y() + b.h(), color);
        String label = "LIVE SCOREBOARD  ·  DRAG TO MOVE";
        int labelY = Math.max(3, b.y() - 14);
        ApexEditorComponents.drawGlassSurface(g, b.x(), labelY - 2,
                b.x() + font.width(label) + 10, labelY + 10, 4,
                0xD50A1422, 70, 36, VisualSettings.accentColor);
        ApexEditorComponents.drawText(g, font, label, b.x() + 5, labelY,
                ApexTheme.current().textPrimary(), ApexTheme.current());
    }

    private Rect scoreboardEnabledRect() {
        return new Rect(inspectorX + 10,
                baseY() + activeProperties().length * SLIDER_STEP + 8,
                Math.max(1, inspectorW - 20), 24);
    }

    private Rect scoreboardEditBounds() {
        Minecraft client = Minecraft.getInstance();
        int screenWidth = client.getWindow().getGuiScaledWidth();
        int screenHeight = client.getWindow().getGuiScaledHeight();
        float scale = VisualSettings.scoreboardScale;
        int unscaledWidth = Math.max(110, Math.min(220, screenWidth / 4));
        int unscaledHeight = Math.max(110, Math.min(300, screenHeight / 2));
        int left = Math.round(screenWidth * (1.0f - scale)
                + (screenWidth - unscaledWidth - 3) * scale + VisualSettings.scoreboardX);
        int top = Math.round((screenHeight - unscaledHeight) / 2.0f * scale + VisualSettings.scoreboardY);
        return new Rect(left, top, Math.round(unscaledWidth * scale), Math.round(unscaledHeight * scale));
    }

    private Property[] activeProperties() {
        if (editingScoreboardHud) return new Property[]{Property.X, Property.Y, Property.SCALE};
        if (editingArmorHud && selectedArmorPiece != null) {
            return new Property[]{Property.X, Property.Y, Property.SCALE, Property.ARMOR_ICON_SIZE};
        }
        if (editingArmorHud) return new Property[]{Property.X, Property.Y, Property.SCALE,
                Property.ARMOR_SPACING, Property.ARMOR_VERTICAL_SPACING, Property.ARMOR_ICON_SIZE,
                Property.ARMOR_BAR_WIDTH, Property.ARMOR_BAR_THICKNESS,
                Property.ARMOR_TEXT_SCALE, Property.BACKGROUND_OPACITY};
        if (selected == HudElementId.MOUSE_TRACKER)
            return new Property[]{Property.X, Property.Y, Property.SCALE, Property.OPACITY, Property.MOUSE_SENSITIVITY};
        if (selected == HudElementId.INPUT_HUD)
            return new Property[]{Property.X, Property.Y, Property.SCALE, Property.OPACITY};
        return settings().backgroundEnabled
                ? new Property[]{Property.X, Property.Y, Property.SCALE, Property.OPACITY, Property.BACKGROUND_OPACITY}
                : new Property[]{Property.X, Property.Y, Property.SCALE, Property.OPACITY};
    }

    private String propertyLabel(Property property) {
        if (editingScoreboardHud) return switch (property) {
            case X -> "SCOREBOARD X OFFSET";
            case Y -> "SCOREBOARD Y OFFSET";
            case SCALE -> "SCOREBOARD SCALE";
            default -> property.name();
        };
        if (editingArmorHud && selectedArmorPiece != null) return switch (property) {
            case X -> "COMPONENT X POSITION";
            case Y -> "COMPONENT Y POSITION";
            case SCALE -> "COMPONENT SCALE";
            case ARMOR_ICON_SIZE -> "COMPONENT ICON SIZE";
            default -> property.name();
        };
        return switch (property) {
            case X -> settings().anchorSettingsConfigured ? "X OFFSET" : "X POSITION";
            case Y -> settings().anchorSettingsConfigured ? "Y OFFSET" : "Y POSITION";
            case SCALE -> editingArmorHud ? "OVERALL SCALE" : "TEXT SIZE / SCALE";
            case OPACITY -> "TEXT OPACITY";
            case BACKGROUND_OPACITY -> "BACKGROUND OPACITY";
            case ARMOR_SPACING -> "HORIZONTAL SPACING";
            case ARMOR_VERTICAL_SPACING -> "VERTICAL SPACING";
            case ARMOR_ICON_SIZE -> "ITEM ICON SIZE";
            case ARMOR_BAR_WIDTH -> "DURABILITY BAR WIDTH";
            case ARMOR_BAR_THICKNESS -> "DURABILITY BAR THICKNESS";
            case ARMOR_TEXT_SCALE -> "DURABILITY TEXT SIZE";
            case MOUSE_SENSITIVITY -> "TRACKING SENSITIVITY";
        };
    }

    private int baseY() {
        return contentTop + 8 - scroll;
    }

    private Rect sliderRect(Property property) {
        Property[] properties = activeProperties();
        int index = 0;
        for (; index < properties.length; index++) if (properties[index] == property) break;
        return new Rect(inspectorX + 10, baseY() + index * SLIDER_STEP,
                Math.max(1, inspectorW - 20), SLIDER_HEIGHT);
    }

    private int toggleBaseY() {
        return baseY() + activeProperties().length * SLIDER_STEP + 6;
    }

    private int armorTogglesY() {
        return baseY() + activeProperties().length * SLIDER_STEP + 8;
    }

    private Rect armorDurabilityRect() {
        int columnW = Math.max(1, (inspectorW - 31) / 2);
        return new Rect(inspectorX + 10, armorTogglesY(), columnW, 24);
    }

    private Rect armorBackgroundRect() {
        int columnW = Math.max(1, (inspectorW - 31) / 2);
        return new Rect(inspectorX + 21 + columnW, armorTogglesY(), columnW, 24);
    }

    private Rect armorNumbersRect() {
        int columnW = Math.max(1, (inspectorW - 31) / 2);
        return new Rect(inspectorX + 10, armorTogglesY() + 28, columnW, 24);
    }

    private Rect armorBackgroundToggleRect() {
        int half = Math.max(1, (inspectorW - 25) / 2);
        return new Rect(inspectorX + 10, armorTogglesY() + (selectedArmorPiece == null ? 145 : 174), half, 23);
    }

    private Rect armorArrowsToggleRect() {
        int half = Math.max(1, (inspectorW - 25) / 2);
        return new Rect(inspectorX + 21 + half, armorTogglesY() + (selectedArmorPiece == null ? 145 : 174), half, 23);
    }

    private Rect armorLayoutRect() {
        return new Rect(inspectorX + 10, armorTogglesY() + (selectedArmorPiece == null ? 174 : 203), 180, 23);
    }

    private Rect armorNumberPositionRect() {
        return new Rect(inspectorX + 198, armorTogglesY() + (selectedArmorPiece == null ? 174 : 203),
                Math.max(1, inspectorW - 218), 23);
    }

    private int armorColorRowY(int row) {
        return armorTogglesY() + (selectedArmorPiece == null ? 203 : 232) + row * 28;
    }

    private void drawArmorColorPalette(GuiGraphics g, String label, int y, int selectedColor) {
        ApexEditorComponents.drawText(g, font, label, inspectorX + 10, y - 13,
                ApexTheme.current().textSecondary(), ApexTheme.current());
        int gap = 4;
        int cellW = Math.max(9, (inspectorW - 20 - gap * (COLORS.length - 1)) / COLORS.length);
        for (int i = 0; i < COLORS.length; i++) {
            int x = inspectorX + 10 + i * (cellW + gap);
            ApexEditorComponents.drawSwatch(g, x, y, cellW, 17, COLORS[i], ApexTheme.current(),
                    COLORS[i] == ((selectedColor & 0x00FFFFFF) | 0xFF000000), false);
        }
    }

    private Rect hideInspectorRect() { return new Rect(panelX + panelW - 214, panelY + 10, 62, 22); }
    private Rect focusToolbarRect() {
        return new Rect(8, 8, Math.min(310, Math.max(220, width - 16)), 38);
    }

    private Rect openGuiRect() {
        return new Rect(Math.max(8, width - 132), Math.max(8, height - 48), 124, 36);
    }

    private void drawFocusToolbar(GuiGraphics g, int mouseX, int mouseY) {
        Rect r = focusToolbarRect();
        ApexEditorComponents.drawGlassSurface(g, r.x(), r.y(), r.x() + r.w(), r.y() + r.h(),
                10, 0xC90A1422, 54, 30, VisualSettings.accentColor);
        ApexEditorComponents.drawText(g, font, "APEX  /  HUD CANVAS", r.x() + 12, r.y() + 8,
                ApexTheme.current().textPrimary(), ApexTheme.current());
        ApexEditorComponents.drawText(g, font, "DRAG TO MOVE  ·  DRAG CORNER TO RESIZE",
                r.x() + 12, r.y() + 22, ApexTheme.current().textSecondary(), ApexTheme.current());
    }

    /** The full GUI shortcut stays visible in both the focused canvas and inspector modes. */
    private void drawOpenGuiButton(GuiGraphics g, int mouseX, int mouseY) {
        Rect open = openGuiRect();
        boolean hovered = ApexEditorComponents.contains(mouseX, mouseY,
                open.x(), open.y(), open.w(), open.h());
        ApexEditorComponents.drawGlassSurface(g, open.x(), open.y(),
                open.x() + open.w(), open.y() + open.h(), 10,
                hovered ? 0xF02A3B50 : 0xDA111D2A, 82, 42, VisualSettings.accentColor);
        ApexEditorComponents.drawPill(g, font, open.x() + 6, open.y() + 6,
                open.w() - 12, open.h() - 12, "OPEN GUI",
                hovered, VisualSettings.accentColor);
    }

    private static int browserModuleCount() {
        // 38 core elements + 9 armor/equipment entries + food preview + scoreboard.
        return HudElementId.values().length + ArmorHudSlotId.values().length + 2;
    }

    private java.util.List<BrowserEntry> filteredHudElements() {
        String query = browserSearchBox == null ? ""
                : browserSearchBox.getValue().trim().toLowerCase(java.util.Locale.ROOT);
        java.util.List<BrowserEntry> result = new java.util.ArrayList<>(browserModuleCount());
        for (HudElementId id : HudElementId.values()) {
            BrowserEntry entry = new BrowserEntry(BrowserType.ELEMENT, id, null,
                    id.configKey(), id.label(), ApexHud.isLegacyInputElement(id)
                    ? "INPUT HUD PART" : id.section().label());
            addBrowserEntryIfMatched(result, entry, query);
        }
        for (ArmorHudSlotId id : ArmorHudSlotId.values()) {
            String label = id.name().replace('_', ' ');
            String group = id.name().startsWith("ARROW_") ? "ARMOR · ARROW SLOT" : "ARMOR HUD";
            BrowserEntry entry = new BrowserEntry(BrowserType.ARMOR_SLOT, null, id,
                    "armor:" + id.configKey(), label, group);
            addBrowserEntryIfMatched(result, entry, query);
        }
        addBrowserEntryIfMatched(result,
                new BrowserEntry(BrowserType.FOOD, null, null, "foodHud",
                        "FOOD PREVIEW", "VANILLA FOOD HUD"), query);
        addBrowserEntryIfMatched(result,
                new BrowserEntry(BrowserType.SCOREBOARD, null, null, "scoreboard",
                        "SCOREBOARD", "SERVER SIDEBAR"), query);
        return result;
    }

    private void addBrowserEntryIfMatched(java.util.List<BrowserEntry> result,
                                          BrowserEntry entry, String query) {
        boolean hud = isHudCategory(entry);
        boolean visual = entry.type() == BrowserType.ELEMENT && isVisualCategory(entry.element());
        boolean accepted = switch (browserCategory) {
            case 1 -> hud;
            case 2 -> visual;
            case 3 -> !hud && !visual;
            case 4 -> VisualSettings.favoriteHudElements.contains(entry.key());
            default -> true;
        };
        if (!accepted) return;
        if (!query.isEmpty()) {
            String haystack = (entry.label() + " " + entry.key() + " " + entry.group())
                    .toLowerCase(java.util.Locale.ROOT);
            if (!haystack.contains(query)) return;
        }
        result.add(entry);
    }

    private static boolean isHudCategory(BrowserEntry entry) {
        return switch (entry.type()) {
            case ELEMENT -> isHudCategory(entry.element());
            case ARMOR_SLOT, FOOD, SCOREBOARD -> true;
        };
    }

    private static boolean isBrowserEntryEnabled(BrowserEntry entry) {
        return switch (entry.type()) {
            case ELEMENT -> switch (entry.element()) {
                case KEYSTROKES -> VisualSettings.inputHudShowW && VisualSettings.inputHudShowA
                        && VisualSettings.inputHudShowS && VisualSettings.inputHudShowD
                        && VisualSettings.inputHudShowSpace;
                case MOUSE_TRACKER -> VisualSettings.inputHudShowMouseSensor;
                case CPS -> VisualSettings.inputHudShowCps;
                case LMB -> VisualSettings.inputHudShowLmb;
                case RMB -> VisualSettings.inputHudShowRmb;
                default -> VisualSettings.hudElement(entry.element()).enabled;
            };
            case ARMOR_SLOT -> switch (entry.armorSlot()) {
                case HELMET -> VisualSettings.armorHudHelmetEnabled;
                case CHESTPLATE -> VisualSettings.armorHudChestEnabled;
                case LEGGINGS -> VisualSettings.armorHudLeggingsEnabled;
                case BOOTS -> VisualSettings.armorHudBootsEnabled;
                case MAIN_HAND -> VisualSettings.armorHudShowMainHand && VisualSettings.armorHudMainHandEnabled;
                case OFFHAND -> VisualSettings.armorHudShowOffhand && VisualSettings.armorHudOffhandEnabled;
                case ARROW_NORMAL -> VisualSettings.armorHudShowArrows && VisualSettings.armorHudNormalArrowsEnabled;
                case ARROW_SPECTRAL -> VisualSettings.armorHudShowArrows && VisualSettings.armorHudSpectralArrowsEnabled;
                case ARROW_TIPPED -> VisualSettings.armorHudShowArrows && VisualSettings.armorHudTippedArrowsEnabled;
            };
            case FOOD -> VisualSettings.foodHudEnabled;
            case SCOREBOARD -> VisualSettings.scoreboardEnabled;
        };
    }

    private static String browserEntryStatus(BrowserEntry entry) {
        if (entry.type() == BrowserType.ELEMENT && entry.element() == HudElementId.KEYSTROKES) {
            int enabled = (VisualSettings.inputHudShowW ? 1 : 0)
                    + (VisualSettings.inputHudShowA ? 1 : 0)
                    + (VisualSettings.inputHudShowS ? 1 : 0)
                    + (VisualSettings.inputHudShowD ? 1 : 0)
                    + (VisualSettings.inputHudShowSpace ? 1 : 0);
            return enabled == 5 ? "ENABLED" : enabled == 0 ? "DISABLED" : "PARTIAL";
        }
        return isBrowserEntryEnabled(entry) ? "ENABLED" : "DISABLED";
    }

    private static void setBrowserEntryEnabled(BrowserEntry entry, boolean enabled) {
        switch (entry.type()) {
            case ELEMENT -> {
                switch (entry.element()) {
                    case KEYSTROKES -> {
                        VisualSettings.inputHudShowW = enabled;
                        VisualSettings.inputHudShowA = enabled;
                        VisualSettings.inputHudShowS = enabled;
                        VisualSettings.inputHudShowD = enabled;
                        VisualSettings.inputHudShowSpace = enabled;
                    }
                    case MOUSE_TRACKER -> VisualSettings.inputHudShowMouseSensor = enabled;
                    case CPS -> VisualSettings.inputHudShowCps = enabled;
                    case LMB -> VisualSettings.inputHudShowLmb = enabled;
                    case RMB -> VisualSettings.inputHudShowRmb = enabled;
                    default -> VisualSettings.hudElement(entry.element()).enabled = enabled;
                }
            }
            case ARMOR_SLOT -> {
                switch (entry.armorSlot()) {
                    case HELMET -> VisualSettings.armorHudHelmetEnabled = enabled;
                    case CHESTPLATE -> VisualSettings.armorHudChestEnabled = enabled;
                    case LEGGINGS -> VisualSettings.armorHudLeggingsEnabled = enabled;
                    case BOOTS -> VisualSettings.armorHudBootsEnabled = enabled;
                    case MAIN_HAND -> {
                        VisualSettings.armorHudShowMainHand = enabled;
                        VisualSettings.armorHudMainHandEnabled = enabled;
                    }
                    case OFFHAND -> {
                        VisualSettings.armorHudShowOffhand = enabled;
                        VisualSettings.armorHudOffhandEnabled = enabled;
                    }
                    case ARROW_NORMAL -> {
                        if (enabled && !VisualSettings.armorHudShowArrows) {
                            VisualSettings.armorHudShowArrows = true;
                            VisualSettings.armorHudNormalArrowsEnabled = true;
                            VisualSettings.armorHudSpectralArrowsEnabled = false;
                            VisualSettings.armorHudTippedArrowsEnabled = false;
                        } else {
                            VisualSettings.armorHudNormalArrowsEnabled = enabled;
                        }
                    }
                    case ARROW_SPECTRAL -> {
                        if (enabled && !VisualSettings.armorHudShowArrows) {
                            VisualSettings.armorHudShowArrows = true;
                            VisualSettings.armorHudNormalArrowsEnabled = false;
                            VisualSettings.armorHudSpectralArrowsEnabled = true;
                            VisualSettings.armorHudTippedArrowsEnabled = false;
                        } else {
                            VisualSettings.armorHudSpectralArrowsEnabled = enabled;
                        }
                    }
                    case ARROW_TIPPED -> {
                        if (enabled && !VisualSettings.armorHudShowArrows) {
                            VisualSettings.armorHudShowArrows = true;
                            VisualSettings.armorHudNormalArrowsEnabled = false;
                            VisualSettings.armorHudSpectralArrowsEnabled = false;
                            VisualSettings.armorHudTippedArrowsEnabled = true;
                        } else {
                            VisualSettings.armorHudTippedArrowsEnabled = enabled;
                        }
                    }
                }
            }
            case FOOD -> VisualSettings.foodHudEnabled = enabled;
            case SCOREBOARD -> VisualSettings.scoreboardEnabled = enabled;
        }
    }

    private boolean isBrowserEntryActive(BrowserEntry entry) {
        return switch (entry.type()) {
            case ELEMENT -> ApexHud.isLegacyInputElement(entry.element())
                    ? selected == HudElementId.INPUT_HUD : !editingArmorHud
                    && !editingScoreboardHud && selected == entry.element();
            case ARMOR_SLOT -> editingArmorHud && selectedArmorPiece == entry.armorSlot();
            case FOOD -> false;
            case SCOREBOARD -> editingScoreboardHud;
        };
    }

    private void openBrowserEntry(BrowserEntry entry) {
        browsingModules = false;
        scroll = 0;
        draggingWorldElement = false;
        resizingWorldElement = false;
        draggingArmorHud = false;
        resizingArmorHud = false;
        draggingScoreboardHud = false;
        draggingProperty = null;
        switch (entry.type()) {
            case ELEMENT -> {
                selected = ApexHud.isLegacyInputElement(entry.element())
                        ? HudElementId.INPUT_HUD : entry.element();
                selectedArmorPiece = null;
                editingArmorHud = false;
                editingScoreboardHud = false;
                inspectorHidden = false;
                init();
                commitEdit();
            }
            case ARMOR_SLOT -> {
                selectedArmorPiece = entry.armorSlot();
                editingArmorHud = true;
                editingScoreboardHud = false;
                VisualSettings.armorHudIndependentPiecesEnabled = true;
                inspectorHidden = false;
                init();
                commitEdit();
            }
            case FOOD -> {
                inspectorHidden = true;
                ClientConfig.save();
                Minecraft.getInstance().setScreen(new ApexClientScreen(this));
            }
            case SCOREBOARD -> {
                selectedArmorPiece = null;
                editingArmorHud = false;
                editingScoreboardHud = true;
                inspectorHidden = false;
                init();
                commitEdit();
            }
        }
    }

    private static boolean isHudCategory(HudElementId id) {
        return switch (id) {
            case ARMOR_STATUS, KEYSTROKES, MOUSE_TRACKER, CPS, LMB, RMB,
                    ATTACK_COOLDOWN, HEALTH, HUNGER, POTION_EFFECTS,
                    INVENTORY_STATUS, INVENTORY_DISPLAY, SPRINT_STATUS, SNEAK_STATUS,
                    TOTEM_COUNTER, ITEM_COUNTER, SATURATION, BLOCK_INFO, INPUT_HUD -> true;
            default -> false;
        };
    }
    private static boolean isVisualCategory(HudElementId id) {
        return switch (id) {
            case BIOME, DIRECTION, DIMENSION, LIGHT_LEVEL, WEATHER, PITCH, COMPASS -> true;
            default -> false;
        };
    }
    private static boolean isInfoCategory(HudElementId id) { return !isHudCategory(id) && !isVisualCategory(id); }

    private boolean compactModuleBrowserHeader() { return panelW < 736; }

    private int browserToolbarY() {
        return panelY + (compactModuleBrowserHeader() ? 108 : 87);
    }

    private int browserToolbarDividerY() {
        return browserToolbarY() + 39;
    }

    private int moduleBrowserColumns() {
        return panelW < 360 ? 1 : panelW < 560 ? 2 : panelW < 850 ? 3 : 4;
    }

    private Rect browserCategoryRect(int index) {
        int[] widths = panelW < 358
                ? new int[]{36, 44, 54, 40, 66}
                : new int[]{48, 58, 68, 52, 80};
        int x = panelX + 14;
        for (int i = 0; i < index; i++) x += widths[i] + 6;
        return new Rect(x, panelY + 51, widths[index], 22);
    }
    private Rect browserIconTintRect() {
        int x = compactModuleBrowserHeader()
                ? panelX + panelW - 98
                : browserSearchBox == null ? panelX + panelW - 190 : browserSearchBox.getX() - 92;
        int y = panelY + (compactModuleBrowserHeader() ? 78 : 51);
        return new Rect(x, y, 84, 22);
    }
    private int currentModuleIconTint() {
        return VisualSettings.moduleIconColorMode == 0 ? 0xFFFFFFFF : 0xFF9CA3AF;
    }
    private void toggleModuleIconTint() {
        VisualSettings.moduleIconColorMode = VisualSettings.moduleIconColorMode == 0 ? 1 : 0;
        ClientConfig.save();
        commitEdit();
    }

    private Rect browserCardRect(int index) {
        int columns = moduleBrowserColumns(), gap = 8;
        int cardW = Math.max(1, (inspectorW - 20 - gap * (columns - 1)) / columns);
        int cardH = 78;
        return new Rect(inspectorX + 10 + (index % columns) * (cardW + gap),
                contentTop + 5 - scroll + (index / columns) * (cardH + gap), cardW, cardH);
    }
    private Rect browserFavoriteRect(Rect card) { return new Rect(card.x() + card.w() - 26, card.y() + 5, 20, 18); }
    private Rect browserSettingsRect(Rect card) { return new Rect(card.x() + card.w() - 48, card.y() + 5, 18, 18); }
    private Rect browserToggleRect(Rect card) { return new Rect(card.x() + card.w() - 60, card.y() + card.h() - 23, 52, 18); }

    private static int iconIndexFor(HudElementId id) {
        return switch (id) {
            case ARMOR_STATUS -> 0;
            case KEYSTROKES, LMB, RMB -> 1;
            case MOUSE_TRACKER, INPUT_HUD -> 2;
            case FPS -> 3;
            case CPS -> 4;
            case COORDINATES, NETHER_COORDINATES -> 5;
            case COMPASS, DIRECTION -> 7;
            case SPEED -> 8;
            case PING -> 9;
            case MEMORY_USAGE -> 11;
            case POTION_EFFECTS -> 12;
            case INVENTORY_DISPLAY -> 13;
            case TOTEM_COUNTER -> 32;
            case ITEM_COUNTER -> 13;
            case SATURATION -> 0;
            case BLOCK_INFO -> 18;
            case ATTACK_COOLDOWN -> 33;
            case HEALTH, HUNGER -> 0;
            case BIOME, DIMENSION -> 18;
            case LIGHT_LEVEL -> 17;
            case WEATHER -> 19;
            case PITCH -> 21;
            case INVENTORY_STATUS -> 22;
            case SERVER_ADDRESS -> 23;
            case DAY_COUNTER -> 25;
            case REAL_CLOCK -> 26;
            case WORLD_TIME -> 27;
            case PLAYTIME -> 29;
            case SPRINT_STATUS -> 30;
            case SNEAK_STATUS -> 31;
        };
    }
    private void drawModuleIcon(GuiGraphics g, HudElementId id, int x, int y, int size, int color) {
        drawModuleIconIndex(g, iconIndexFor(id), x, y, size, color);
    }
    private void drawModuleIconIndex(GuiGraphics g, int index, int x, int y, int size, int color) {
        int u = (index % 8) * 24, v = (index / 8) * 24;
        Identifier atlas = Identifier.fromNamespaceAndPath("apex", "textures/gui/apex_hud_icons.png");
        g.blit(RenderPipelines.GUI_TEXTURED, atlas, x, y, (float) u, (float) v,
                size, size, 24, 24, 192, 120, color);
    }
    private void toggleBrowserFavorite(BrowserEntry entry) {
        if (!VisualSettings.favoriteHudElements.remove(entry.key())) {
            VisualSettings.favoriteHudElements.add(entry.key());
        }
        ClientConfig.save();
        commitEdit();
    }

    private Rect moduleBrowserRect() {
        return new Rect(panelX + 215, browserToolbarY(), Math.max(1, panelW - 229), 21);
    }

    private static int browserIconIndex(BrowserEntry entry) {
        return switch (entry.type()) {
            case ELEMENT -> iconIndexFor(entry.element());
            case ARMOR_SLOT -> 0;
            case FOOD -> 0;
            case SCOREBOARD -> 22;
        };
    }

    private void drawModuleBrowser(GuiGraphics g, int mouseX, int mouseY) {
        java.util.List<BrowserEntry> modules = filteredHudElements();
        for (int i = 0; i < modules.size(); i++) {
            BrowserEntry entry = modules.get(i);
            Rect card = browserCardRect(i);
            boolean active = isBrowserEntryActive(entry);
            boolean hovered = ApexEditorComponents.contains(mouseX, mouseY,
                    card.x(), card.y(), card.w(), card.h());
            ApexEditorComponents.drawGlassSurface(g, card.x(), card.y(),
                    card.x() + card.w(), card.y() + card.h(), 9,
                    active ? 0xD82A4056 : hovered ? 0xB91D2B3A : 0x85121C29,
                    active ? 78 : hovered ? 48 : 25, 16, VisualSettings.accentColor);
            drawModuleIconIndex(g, browserIconIndex(entry), card.x() + 12, card.y() + 21,
                    32, currentModuleIconTint());
            String moduleName = entry.label();
            int moduleNameWidth = Math.max(24, card.w() - 84);
            if (font.width(moduleName) > moduleNameWidth) {
                moduleName = font.plainSubstrByWidth(moduleName, moduleNameWidth);
            }
            ApexEditorComponents.drawText(g, font, moduleName, card.x() + 53, card.y() + 17,
                    ApexTheme.current().textPrimary(), ApexTheme.current());
            String group = entry.group();
            if (font.width(group) > moduleNameWidth) {
                group = font.plainSubstrByWidth(group, moduleNameWidth);
            }
            ApexEditorComponents.drawText(g, font, group, card.x() + 53, card.y() + 34,
                    ApexTheme.current().textSecondary(), ApexTheme.current());

            Rect gear = browserSettingsRect(card);
            drawModuleIconIndex(g, 38, gear.x() + 2, gear.y() + 2, 14, currentModuleIconTint());
            Rect favorite = browserFavoriteRect(card);
            boolean isFavorite = VisualSettings.favoriteHudElements.contains(entry.key());
            g.drawString(font, isFavorite ? "♥" : "♡", favorite.x() + 4, favorite.y() + 3,
                    isFavorite ? 0xFFFFA7C7 : ApexTheme.current().textSecondary(), false);
            String state = browserEntryStatus(entry);
            Rect toggle = browserToggleRect(card);
            boolean enabled = isBrowserEntryEnabled(entry);
            ApexEditorComponents.drawPill(g, font, toggle.x(), toggle.y(), toggle.w(), toggle.h(),
                    state, enabled, VisualSettings.accentColor);
        }
        if (modules.isEmpty()) {
            String message = browserCategory == 4 ? "No favorites yet. Tap the heart on a module card."
                    : "No HUD modules match your search.";
            ApexEditorComponents.drawText(g, font, message, inspectorX + 14,
                    contentTop + 54, ApexTheme.current().textSecondary(), ApexTheme.current());
        }
    }

    private Rect modeRect() {
        return new Rect(panelX + 183, panelY + 51, 104, 22);
    }

    private Rect scoreboardRect() {
        return new Rect(panelX + 294, panelY + 51, 112, 22);
    }

    private Rect masterHudRect() {
        return new Rect(panelX + 14, browserToolbarY(), 88, 21);
    }

    private Rect armorHudRect() {
        return new Rect(panelX + 108, browserToolbarY(), 98, 21);
    }

    private void drawQuickToggle(GuiGraphics g, Rect rect, String label, boolean enabled) {
        ApexEditorComponents.drawGlassSurface(g, rect.x(), rect.y(),
                rect.x() + rect.w(), rect.y() + rect.h(), 6,
                enabled ? 0xD5233449 : 0xA51B2735, enabled ? 50 : 28, 18,
                VisualSettings.accentColor);
        ApexEditorComponents.drawText(g, font, label, rect.x() + 7, rect.y() + 7,
                ApexTheme.current().textPrimary(), ApexTheme.current());
        int switchW = 26;
        ApexEditorComponents.drawSwitch(g, rect.x() + rect.w() - switchW - 5,
                rect.y() + 3, switchW, 15, enabled ? 1.0f : 0.0f);
    }

    private Rect toggleRect(Toggle toggle) {
        int columnW = Math.max(1, (inspectorW - 31) / 2);
        int row1 = toggleBaseY();
        return switch (toggle) {
            case ENABLED -> new Rect(panelX + panelW - 76, panelY + 61, 62, 22);
            case BACKGROUND -> new Rect(inspectorX + 10, row1, columnW, 24);
            case THEME -> new Rect(inspectorX + 21 + columnW, row1, columnW, 24);
            case DYNAMIC -> new Rect(inspectorX + 10, row1 + 31, columnW, 24);
            case FADE -> new Rect(inspectorX + 21 + columnW, row1 + 31, columnW, 24);
        };
    }

    private void drawToggle(GuiGraphics g, Toggle toggle, String label, Rect rect) {
        ApexEditorComponents.drawText(g, font, label, rect.x() + 8, rect.y() + 7,
                ApexTheme.current().textPrimary(), ApexTheme.current());
        float target = toggleValue(toggle) ? 1.0f : 0.0f;
        float visual = toggleAnimations.getOrDefault(toggle, target);
        visual += (target - visual) * Math.min(1.0f, toggleFrameDelta * 16.0f);
        if (Math.abs(target - visual) < 0.003f) visual = target;
        toggleAnimations.put(toggle, visual);
        ApexEditorComponents.drawSwitch(g, rect.x() + rect.w() - 46, rect.y() + 3, 38, 18, visual);
    }

    private int alignmentY() {
        return toggleBaseY() + 62 + 6;
    }

    private Rect horizontalAnchorRect() {
        int columnW = Math.max(1, (inspectorW - 31) / 2);
        return new Rect(inspectorX + 10, alignmentY() + 17, columnW, 23);
    }

    private Rect verticalAnchorRect() {
        int columnW = Math.max(1, (inspectorW - 31) / 2);
        return new Rect(inspectorX + 21 + columnW, alignmentY() + 17, columnW, 23);
    }

    private String anchorLabel(HudAnchorMode mode, boolean configured, boolean horizontal) {
        if (!configured || mode == HudAnchorMode.AUTO) return "AUTO";
        return switch (mode) {
            case START -> horizontal ? "LEFT" : "TOP";
            case CENTER -> "CENTER";
            case END -> horizontal ? "RIGHT" : "BOTTOM";
            case AUTO -> "AUTO";
        };
    }

    private void initializeAnchorSettings() {
        HudElementSettings config = settings();
        if (config.anchorSettingsConfigured) return;
        Minecraft client = Minecraft.getInstance();
        ApexHud.HudBounds bounds = ApexHud.getBounds(client, selected);
        if (bounds == null) return;
        int screenW = client.getWindow().getGuiScaledWidth();
        int screenH = client.getWindow().getGuiScaledHeight();
        config.resolvedHorizontalAnchor = switch (config.alignment) {
            case 1 -> HudAnchorMode.CENTER;
            case 2 -> HudAnchorMode.END;
            default -> HudAnchorMode.START;
        };
        config.resolvedVerticalAnchor = HudAnchorMode.START;
        config.x = (int) Math.round(HudAnchorLayout.offset(bounds.x(),
                config.resolvedHorizontalAnchor, bounds.renderWidth(), screenW));
        config.y = bounds.y();
        config.horizontalAnchor = HudAnchorMode.AUTO;
        config.verticalAnchor = HudAnchorMode.AUTO;
        config.anchorSettingsConfigured = true;
        VisualSettings.sanitize();
    }

    private void cycleHorizontalAnchor() {
        initializeAnchorSettings();
        HudElementSettings config = settings();
        ApexHud.HudBounds bounds = ApexHud.getBounds(Minecraft.getInstance(), selected);
        if (bounds == null) return;
        HudAnchorMode[] modes = HudAnchorMode.values();
        HudAnchorMode next = modes[(config.horizontalAnchor.ordinal() + 1) % modes.length];
        int screenW = Minecraft.getInstance().getWindow().getGuiScaledWidth();
        config.horizontalAnchor = next;
        config.resolvedHorizontalAnchor = next == HudAnchorMode.AUTO
                ? HudAnchorLayout.nearest(bounds.x(), bounds.renderWidth(), screenW) : next;
        config.x = (int) Math.round(HudAnchorLayout.offset(bounds.x(),
                config.resolvedHorizontalAnchor, bounds.renderWidth(), screenW));
    }

    private void cycleVerticalAnchor() {
        initializeAnchorSettings();
        HudElementSettings config = settings();
        ApexHud.HudBounds bounds = ApexHud.getBounds(Minecraft.getInstance(), selected);
        if (bounds == null) return;
        HudAnchorMode[] modes = HudAnchorMode.values();
        HudAnchorMode next = modes[(config.verticalAnchor.ordinal() + 1) % modes.length];
        int screenH = Minecraft.getInstance().getWindow().getGuiScaledHeight();
        config.verticalAnchor = next;
        config.resolvedVerticalAnchor = next == HudAnchorMode.AUTO
                ? HudAnchorLayout.nearest(bounds.y(), bounds.renderHeight(), screenH) : next;
        config.y = (int) Math.round(HudAnchorLayout.offset(bounds.y(),
                config.resolvedVerticalAnchor, bounds.renderHeight(), screenH));
    }

    private int paletteY() {
        return alignmentY() + 74;
    }

    private int idlePaletteY() {
        return paletteY() + 34;
    }

    private Rect resetRect() {
        if (selected == HudElementId.INPUT_HUD && !editingArmorHud && !editingScoreboardHud) return inputResetRect();
        int y = editingScoreboardHud ? baseY() + activeProperties().length * SLIDER_STEP + 40
                : editingArmorHud ? armorTogglesY() + (selectedArmorPiece == null ? 287 : 316)
                : paletteY() + (selected == HudElementId.KEYSTROKES ? 61 : 29);
        int buttonWidth = (editingArmorHud || editingScoreboardHud)
                ? 124 : Math.min(112, Math.max(1, inspectorW - 20));
        return new Rect(inspectorX + 10, y, Math.min(buttonWidth, Math.max(1, inspectorW - 20)), 24);
    }

    private void updateContentHeight() {
        if (browsingModules) {
            int columns = moduleBrowserColumns();
            int rows = (filteredHudElements().size() + columns - 1) / columns;
            contentHeight = Math.max(1, rows * 86 + 12);
            return;
        }
        int end = resetRect().y() + resetRect().h() + 12;
        contentHeight = Math.max(1, end - contentTop + scroll);
    }

    private double valueOf(Property property) {
        if (editingArmorHud && selectedArmorPiece != null) {
            ArmorHudSlotSettings piece = VisualSettings.armorHudPiece(selectedArmorPiece);
            if (property == Property.SCALE) return piece.scale;
            if (property == Property.ARMOR_ICON_SIZE) return piece.iconSize > 0 ? piece.iconSize : VisualSettings.armorHudIconSize;
            ApexArmorHud.Bounds bounds = ApexArmorHud.getSlotBounds(Minecraft.getInstance(), selectedArmorPiece);
            if (!piece.positionConfigured && bounds != null) return property == Property.X ? bounds.x() : bounds.y();
            return property == Property.X ? piece.x : piece.y;
        }
        if (editingScoreboardHud) return switch (property) {
            case X -> VisualSettings.scoreboardX;
            case Y -> VisualSettings.scoreboardY;
            case SCALE -> VisualSettings.scoreboardScale;
            default -> 0.0;
        };
        if (editingArmorHud) return switch (property) {
            case X -> VisualSettings.armorHudX < 0
                    ? Math.max(0, (Minecraft.getInstance().getWindow().getGuiScaledWidth() - 100) / 2)
                    : VisualSettings.armorHudX;
            case Y -> VisualSettings.armorHudY;
            case SCALE -> VisualSettings.armorHudScale;
            case ARMOR_SPACING -> VisualSettings.armorHudSpacing;
            case BACKGROUND_OPACITY -> VisualSettings.armorHudBackgroundOpacity;
            case ARMOR_VERTICAL_SPACING -> VisualSettings.armorHudVerticalSpacing;
            case ARMOR_ICON_SIZE -> VisualSettings.armorHudIconSize;
            case ARMOR_BAR_WIDTH -> VisualSettings.armorHudBarWidth;
            case ARMOR_BAR_THICKNESS -> VisualSettings.armorHudBarThickness;
            case ARMOR_TEXT_SCALE -> VisualSettings.armorHudTextScale;
            default -> 0.0;
        };
        if (property == Property.MOUSE_SENSITIVITY) return VisualSettings.mouseTrackerSensitivity;
        return switch (property) {
            case X -> {
                if (!settings().anchorSettingsConfigured) {
                    ApexHud.HudBounds bounds = ApexHud.getBounds(Minecraft.getInstance(), selected);
                    yield bounds == null ? settings().x : bounds.x();
                }
                yield settings().x;
            }
            case Y -> {
                if (!settings().anchorSettingsConfigured) {
                    ApexHud.HudBounds bounds = ApexHud.getBounds(Minecraft.getInstance(), selected);
                    yield bounds == null ? settings().y : bounds.y();
                }
                yield settings().y;
            }
            case SCALE -> settings().scale;
            case OPACITY -> settings().opacity;
            case BACKGROUND_OPACITY -> settings().backgroundOpacity;
            default -> 0.0;
        };
    }

    private double minOf(Property property) {
        if (editingScoreboardHud && (property == Property.X || property == Property.Y)) return -1000.0;
        if (editingArmorHud && selectedArmorPiece != null && property == Property.ARMOR_ICON_SIZE) return 12.0;
        return property == Property.SCALE ? 0.5 : 0.0;
    }

    private double maxOf(Property property) {
        Minecraft client = Minecraft.getInstance();
        if (editingScoreboardHud) return switch (property) {
            case X -> client.getWindow().getGuiScaledWidth();
            case Y -> client.getWindow().getGuiScaledHeight();
            case SCALE -> 2.0;
            default -> 1.0;
        };
        return switch (property) {
            case X -> editingArmorHud ? Math.max(1, client.getWindow().getGuiScaledWidth() - 100)
                    : Math.max(1, client.getWindow().getGuiScaledWidth());
            case Y -> editingArmorHud ? Math.max(1, client.getWindow().getGuiScaledHeight() - 80)
                    : Math.max(1, client.getWindow().getGuiScaledHeight());
            case SCALE -> editingArmorHud ? 2.0 : 2.5;
            case OPACITY, BACKGROUND_OPACITY -> 1.0;
            case ARMOR_SPACING -> 12.0;
            case ARMOR_VERTICAL_SPACING -> 16.0;
            case ARMOR_ICON_SIZE -> 32.0;
            case ARMOR_BAR_WIDTH -> 32.0;
            case ARMOR_BAR_THICKNESS -> 5.0;
            case ARMOR_TEXT_SCALE -> 1.8;
            case MOUSE_SENSITIVITY -> 2.5;
        };
    }

    private void updateSlider(Property property, double mouseX) {
        Rect rect = sliderRect(property);
        double min = minOf(property), max = maxOf(property);
        double amount = Math.max(0.0, Math.min(1.0,
                (mouseX - rect.x() - 9) / Math.max(1, rect.w() - 18)));
        double value = min + (max - min) * amount;
        if (editingArmorHud && selectedArmorPiece != null) {
            ArmorHudSlotSettings piece = VisualSettings.armorHudPiece(selectedArmorPiece);
            if (property == Property.SCALE) {
                piece.scale = (float) value;
            } else if (property == Property.ARMOR_ICON_SIZE) {
                piece.iconSize = (int) Math.round(value);
            } else {
                if (!piece.positionConfigured) {
                    ApexArmorHud.Bounds current = ApexArmorHud.getSlotBounds(Minecraft.getInstance(), selectedArmorPiece);
                    if (current != null) {
                        piece.x = current.x();
                        piece.y = current.y();
                    }
                    piece.positionConfigured = true;
                    piece.horizontalAnchor = HudAnchorMode.START;
                    piece.verticalAnchor = HudAnchorMode.START;
                    piece.resolvedHorizontalAnchor = HudAnchorMode.START;
                    piece.resolvedVerticalAnchor = HudAnchorMode.START;
                }
                if (property == Property.X) piece.x = (int) Math.round(value);
                if (property == Property.Y) piece.y = (int) Math.round(value);
            }
            piece.sanitize();
            VisualSettings.sanitize();
            return;
        }
        if (editingScoreboardHud) {
            switch (property) {
                case X -> VisualSettings.scoreboardX = (int) Math.round(value);
                case Y -> VisualSettings.scoreboardY = (int) Math.round(value);
                case SCALE -> VisualSettings.scoreboardScale = (float) value;
                default -> { }
            }
        } else if (editingArmorHud) {
            switch (property) {
                case X -> VisualSettings.armorHudX = (int) Math.round(value);
                case Y -> VisualSettings.armorHudY = (int) Math.round(value);
                case SCALE -> VisualSettings.armorHudScale = (float) value;
                case ARMOR_SPACING -> VisualSettings.armorHudSpacing = (int) Math.round(value);
                case BACKGROUND_OPACITY -> VisualSettings.armorHudBackgroundOpacity = (float) value;
                case ARMOR_VERTICAL_SPACING -> VisualSettings.armorHudVerticalSpacing = (int) Math.round(value);
                case ARMOR_ICON_SIZE -> VisualSettings.armorHudIconSize = (int) Math.round(value);
                case ARMOR_BAR_WIDTH -> VisualSettings.armorHudBarWidth = (int) Math.round(value);
                case ARMOR_BAR_THICKNESS -> VisualSettings.armorHudBarThickness = (int) Math.round(value);
                case ARMOR_TEXT_SCALE -> VisualSettings.armorHudTextScale = (float) value;
                default -> { }
            }
        } else {
            if ((property == Property.X || property == Property.Y) && !settings().anchorSettingsConfigured) {
                initializeAnchorSettings();
            }
            switch (property) {
                case X -> settings().x = (int) Math.round(value);
                case Y -> settings().y = (int) Math.round(value);
                case SCALE -> settings().scale = (float) value;
                case OPACITY -> settings().opacity = (float) value;
                case BACKGROUND_OPACITY -> settings().backgroundOpacity = (float) value;
                case MOUSE_SENSITIVITY -> VisualSettings.mouseTrackerSensitivity = (float) value;
                default -> { }
            }
            settings().sanitize();
        }
        VisualSettings.sanitize();
    }

    private boolean toggleValue(Toggle toggle) {
        return switch (toggle) {
            case ENABLED -> settings().enabled;
            case BACKGROUND -> settings().backgroundEnabled;
            case THEME -> selected == HudElementId.KEYSTROKES
                    ? VisualSettings.keystrokesUseThemeColor : settings().useThemeColor;
            case DYNAMIC -> settings().dynamicColor;
            case FADE -> settings().fade;
        };
    }

    private void toggle(Toggle toggle) {
        switch (toggle) {
            case ENABLED -> settings().enabled = !settings().enabled;
            case BACKGROUND -> settings().backgroundEnabled = !settings().backgroundEnabled;
            case THEME -> {
                if (selected == HudElementId.KEYSTROKES) {
                    VisualSettings.keystrokesUseThemeColor = !VisualSettings.keystrokesUseThemeColor;
                } else {
                    settings().useThemeColor = !settings().useThemeColor;
                }
            }
            case DYNAMIC -> settings().dynamicColor = !settings().dynamicColor;
            case FADE -> settings().fade = !settings().fade;
        }
        settings().sanitize();
        updateContentHeight();
    }

    private void drawColorPalette(GuiGraphics g, int y, int mouseX, int mouseY) {
        int selectedColor = selected == HudElementId.KEYSTROKES
                ? VisualSettings.keystrokesPressedColor : settings().textColor;
        boolean customColor = selected == HudElementId.KEYSTROKES
                ? !VisualSettings.keystrokesUseThemeColor : !settings().useThemeColor;
        drawPaletteRow(g, y, mouseX, mouseY, selectedColor, customColor);
    }

    private void drawPaletteRow(GuiGraphics g, int y, int mouseX, int mouseY, int selectedColor) {
        drawPaletteRow(g, y, mouseX, mouseY, selectedColor, true);
    }

    private Rect paletteCell(int index, int y) {
        int count = COLORS.length;
        int available = Math.max(1, inspectorW - 20);
        int startX = inspectorX + 10;
        int left = startX + index * available / count;
        int right = startX + (index + 1) * available / count;
        return new Rect(left + 1, y, Math.max(1, right - left - 2), 20);
    }

    private void drawPaletteRow(GuiGraphics g, int y, int mouseX, int mouseY,
                                int selectedColor, boolean customColor) {
        int count = COLORS.length;
        int available = Math.max(1, inspectorW - 20);
        int startX = inspectorX + 10;
        for (int i = 0; i < count; i++) {
            int left = startX + i * available / count;
            int right = startX + (i + 1) * available / count;
            int x = left + 1;
            int cellW = Math.max(1, right - left - 2);
            int color = COLORS[i];
            boolean active = customColor && selectedColor == color;
            boolean hovered = ApexEditorComponents.contains(mouseX, mouseY, x, y, cellW, 20);
            ApexEditorComponents.drawSwatch(g, x, y + 1, cellW, 18,
                    color, ApexTheme.current(), active, hovered);
        }
    }

    private int maxScroll() {
        return Math.max(0, contentHeight - viewportHeight);
    }

    private void drawWorldSelection(GuiGraphics g) {
        if (editingScoreboardHud || (!editingArmorHud && !VisualSettings.hudEnabled && !inspectorHidden)) return;
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) {
            drawAlignmentGuides(g);
            return;
        }
        int boundsX, boundsY, boundsWidth, boundsHeight;
        if (editingArmorHud && VisualSettings.armorHudIndependentPiecesEnabled) {
            for (ArmorHudSlotId id : ArmorHudSlotId.values()) {
                ApexArmorHud.Bounds bounds = ApexArmorHud.getSlotBounds(client, id);
                if (bounds == null) continue;
                int line = ApexEditorComponents.withAlpha(VisualSettings.accentColor,
                        id == selectedArmorPiece ? 230 : 90);
                drawSelectionOutline(g, bounds.x(), bounds.y(), bounds.renderWidth(), bounds.renderHeight(), line);
                if (id == selectedArmorPiece) {
                    String label = id.name().replace('_', ' ') + "  ·  DRAG TO MOVE";
                    int labelY = Math.max(3, bounds.y() - 13);
                    ApexEditorComponents.drawGlassSurface(g, bounds.x(), labelY - 2,
                            bounds.x() + font.width(label) + 10, labelY + 10, 4,
                            0xD50A1422, 70, 36, VisualSettings.accentColor);
                    ApexEditorComponents.drawText(g, font, label, bounds.x() + 5, labelY,
                            ApexTheme.current().textPrimary(), ApexTheme.current());
                }
            }
            drawAlignmentGuides(g);
            return;
        }
        if (editingArmorHud) {
            ApexArmorHud.Bounds bounds = ApexArmorHud.getBounds(client);
            if (bounds == null) { drawAlignmentGuides(g); return; }
            boundsX = bounds.x();
            boundsY = bounds.y();
            boundsWidth = bounds.renderWidth();
            boundsHeight = bounds.renderHeight();
        } else {
            ApexHud.HudBounds bounds = ApexHud.getBounds(client, selected);
            if (bounds == null) { drawAlignmentGuides(g); return; }
            boundsX = bounds.x();
            boundsY = bounds.y();
            boundsWidth = bounds.renderWidth();
            boundsHeight = bounds.renderHeight();
        }
        int left = boundsX - 2;
        int top = boundsY - 2;
        int right = boundsX + boundsWidth + 2;
        int bottom = boundsY + boundsHeight + 2;
        int line = ApexEditorComponents.withAlpha(VisualSettings.accentColor, 220);
        drawSelectionOutline(g, boundsX, boundsY, boundsWidth, boundsHeight, line);
        ApexEditorComponents.drawRounded(g, left - 1, top - 1, left + 3, top + 3, 1, ApexTheme.current().sliderKnob());
        ApexEditorComponents.drawRounded(g, right - 3, top - 1, right + 1, top + 3, 1, ApexTheme.current().sliderKnob());
        ApexEditorComponents.drawRounded(g, left - 1, bottom - 3, left + 3, bottom + 1, 1, ApexTheme.current().sliderKnob());
        ApexEditorComponents.drawRounded(g, right - 3, bottom - 3, right + 1, bottom + 1, 1, ApexTheme.current().sliderKnob());
        String label = (editingArmorHud ? "ARMOR HUD" : selected.label()) + "  ·  MOVE / RESIZE CORNER";
        int labelY = Math.max(3, top - 13);
        ApexEditorComponents.drawGlassSurface(g, left, labelY - 2,
                left + font.width(label) + 10, labelY + 10, 4,
                0xD50A1422, 70, 36, VisualSettings.accentColor);
        ApexEditorComponents.drawText(g, font, label, left + 5, labelY, ApexTheme.current().textPrimary(), ApexTheme.current());
        drawAlignmentGuides(g);
    }

    private void drawSelectionOutline(GuiGraphics g, int x, int y, int w, int h, int color) {
        int left = x - 2, top = y - 2, right = x + w + 2, bottom = y + h + 2;
        g.fill(left, top, right, top + 1, color);
        g.fill(left, bottom - 1, right, bottom, color);
        g.fill(left, top, left + 1, bottom, color);
        g.fill(right - 1, top, right, bottom, color);
    }

    private void drawAlignmentGuides(GuiGraphics g) {
        if (guideX >= 0) g.fill(guideX, 0, guideX + 1, height,
                ApexEditorComponents.withAlpha(VisualSettings.accentColor, 120));
        if (guideY >= 0) g.fill(0, guideY, width, guideY + 1,
                ApexEditorComponents.withAlpha(VisualSettings.accentColor, 120));
    }

    private HudElementId hitTestHud(double mx, double my) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || (!VisualSettings.hudEnabled && !inspectorHidden)) return null;
        HudElementId[] all = HudElementId.values();
        for (int i = all.length - 1; i >= 0; i--) {
            HudElementId id = all[i];
            if (ApexHud.isLegacyInputElement(id)) continue;
            if (VisualSettings.combineMouseButtonsWithKeystrokes
                    && (id == HudElementId.LMB || id == HudElementId.RMB)) continue;
            HudElementSettings config = VisualSettings.hudElement(id);
            if (id != selected && (!VisualSettings.hudEnabled || !config.enabled)) continue;
            if (id != selected && config.opacity <= 0.01f) continue;
            ApexHud.HudBounds b = ApexHud.getBounds(client, id);
            if (b != null && ApexEditorComponents.contains(mx, my,
                    b.x(), b.y(), b.renderWidth(), b.renderHeight())) return id;
        }
        return null;
    }

    private void beginWorldDrag(double mx, double my, HudElementId id) {
        selected = id;
        editingArmorHud = false;
        initializeAnchorSettings();
        draggingWorldElement = true;
        ApexHud.HudBounds bounds = ApexHud.getBounds(Minecraft.getInstance(), id);
        if (bounds == null) return;
        dragOffsetX = mx - bounds.x();
        dragOffsetY = my - bounds.y();
    }

    private boolean isWorldResizeHandle(double mx, double my) {
        Minecraft client = Minecraft.getInstance();
        ApexHud.HudBounds bounds = ApexHud.getBounds(client, selected);
        if (bounds == null) return false;
        int handleX = bounds.x() + bounds.renderWidth();
        int handleY = bounds.y() + bounds.renderHeight();
        return mx >= handleX - 7 && mx <= handleX + 7
                && my >= handleY - 7 && my <= handleY + 7;
    }

    private void beginWorldResize(double mx, double my) {
        Minecraft client = Minecraft.getInstance();
        ApexHud.HudBounds bounds = ApexHud.getBounds(client, selected);
        if (bounds == null) return;
        HudElementSettings config = settings();
        initializeAnchorSettings();
        // Keep the visible top-left fixed while its lower-right corner is dragged.
        config.anchorSettingsConfigured = true;
        config.horizontalAnchor = HudAnchorMode.START;
        config.verticalAnchor = HudAnchorMode.START;
        config.resolvedHorizontalAnchor = HudAnchorMode.START;
        config.resolvedVerticalAnchor = HudAnchorMode.START;
        config.x = bounds.x();
        config.y = bounds.y();
        resizeStartScale = config.scale;
        resizeStartMouseX = mx;
        resizeStartMouseY = my;
        resizeStartWidth = Math.max(1, bounds.renderWidth());
        resizeStartHeight = Math.max(1, bounds.renderHeight());
        resizingWorldElement = true;
        draggingWorldElement = false;
    }

    private void updateWorldResize(double mx, double my) {
        float diagonalMovement = (float) ((mx - resizeStartMouseX) + (my - resizeStartMouseY));
        float reference = Math.max(64.0f, Math.max(resizeStartWidth, resizeStartHeight) * 2.0f);
        settings().scale = VisualSettings.clamp(resizeStartScale + diagonalMovement / reference,
                0.5f, 2.5f);
        settings().sanitize(selected);
    }

    private void beginScoreboardDrag(double mx, double my) {
        draggingScoreboardHud = true;
        scoreboardDragOffsetX = mx - VisualSettings.scoreboardX;
        scoreboardDragOffsetY = my - VisualSettings.scoreboardY;
    }

    private void updateScoreboardDrag(double mx, double my) {
        VisualSettings.scoreboardX = (int) Math.round(mx - scoreboardDragOffsetX);
        VisualSettings.scoreboardY = (int) Math.round(my - scoreboardDragOffsetY);
        VisualSettings.sanitize();
    }

    private void beginArmorPieceDrag(double mx, double my, ArmorHudSlotId id) {
        selectedArmorPiece = id;
        ArmorHudSlotSettings piece = VisualSettings.armorHudPiece(id);
        ApexArmorHud.Bounds bounds = ApexArmorHud.getSlotBounds(Minecraft.getInstance(), id);
        if (bounds == null) return;
        if (!piece.positionConfigured) {
            piece.positionConfigured = true;
            piece.x = bounds.x();
            piece.y = bounds.y();
            piece.horizontalAnchor = HudAnchorMode.START;
            piece.verticalAnchor = HudAnchorMode.START;
            piece.resolvedHorizontalAnchor = HudAnchorMode.START;
            piece.resolvedVerticalAnchor = HudAnchorMode.START;
        }
        draggingArmorPiece = true;
        armorPieceDragOffsetX = mx - bounds.x();
        armorPieceDragOffsetY = my - bounds.y();
        updateContentHeight();
    }

    private void updateArmorPieceDrag(double mx, double my) {
        if (selectedArmorPiece == null) return;
        ArmorHudSlotSettings piece = VisualSettings.armorHudPiece(selectedArmorPiece);
        ApexArmorHud.Bounds bounds = ApexArmorHud.getSlotBounds(Minecraft.getInstance(), selectedArmorPiece);
        if (bounds == null) return;
        int screenW = Minecraft.getInstance().getWindow().getGuiScaledWidth();
        int screenH = Minecraft.getInstance().getWindow().getGuiScaledHeight();
        int left = snap((int) Math.round(mx - armorPieceDragOffsetX),
                Math.max(0, screenW - bounds.renderWidth()), screenW / 2, true);
        int top = snap((int) Math.round(my - armorPieceDragOffsetY),
                Math.max(0, screenH - bounds.renderHeight()), screenH / 2, false);
        piece.positionConfigured = true;
        piece.horizontalAnchor = HudAnchorMode.START;
        piece.verticalAnchor = HudAnchorMode.START;
        piece.resolvedHorizontalAnchor = HudAnchorMode.START;
        piece.resolvedVerticalAnchor = HudAnchorMode.START;
        piece.x = Math.max(0, Math.min(screenW - bounds.renderWidth(), left));
        piece.y = Math.max(0, Math.min(screenH - bounds.renderHeight(), top));
        piece.sanitize();
    }

    private boolean isArmorResizeHandle(double mx, double my, ApexArmorHud.Bounds bounds) {
        int handleX = bounds.x() + bounds.renderWidth();
        int handleY = bounds.y() + bounds.renderHeight();
        return mx >= handleX - 7 && mx <= handleX + 7
                && my >= handleY - 7 && my <= handleY + 7;
    }

    private void beginArmorWorldResize(double mx, double my) {
        if (!editingArmorHud) {
            editingArmorHud = true;
            init();
        }
        ApexArmorHud.Bounds bounds = ApexArmorHud.getBounds(Minecraft.getInstance());
        if (bounds == null) return;
        VisualSettings.armorHudX = bounds.x();
        VisualSettings.armorHudY = bounds.y();
        armorResizeStartScale = VisualSettings.armorHudScale;
        armorResizeStartMouseX = mx;
        armorResizeStartMouseY = my;
        armorResizeStartWidth = Math.max(1, bounds.renderWidth());
        armorResizeStartHeight = Math.max(1, bounds.renderHeight());
        resizingArmorHud = true;
        draggingArmorHud = false;
    }

    private void updateArmorWorldResize(double mx, double my) {
        float diagonalMovement = (float) ((mx - armorResizeStartMouseX) + (my - armorResizeStartMouseY));
        float reference = Math.max(64.0f, Math.max(armorResizeStartWidth, armorResizeStartHeight) * 2.0f);
        VisualSettings.armorHudScale = VisualSettings.clamp(
                armorResizeStartScale + diagonalMovement / reference, 0.5f, 2.0f);
        VisualSettings.sanitize();
    }

    private void beginArmorWorldDrag(double mx, double my) {
        if (!editingArmorHud) {
            editingArmorHud = true;
            init();
        }
        draggingArmorHud = true;
        ApexArmorHud.Bounds bounds = ApexArmorHud.getBounds(Minecraft.getInstance());
        if (bounds == null) return;
        dragOffsetX = mx - bounds.x();
        dragOffsetY = my - bounds.y();
    }

    private void updateArmorWorldDrag(double mx, double my) {
        Minecraft client = Minecraft.getInstance();
        ApexArmorHud.Bounds bounds = ApexArmorHud.getBounds(client);
        if (bounds == null) return;
        int screenW = client.getWindow().getGuiScaledWidth();
        int screenH = client.getWindow().getGuiScaledHeight();
        int maxLeft = Math.max(0, screenW - bounds.renderWidth());
        int left = snap((int) Math.round(mx - dragOffsetX), maxLeft, screenW / 2, true);
        int topMax = Math.max(0, screenH - bounds.renderHeight());
        int top = snap((int) Math.round(my - dragOffsetY), topMax, screenH / 2, false);
        VisualSettings.armorHudX = Math.max(0, Math.min(maxLeft, left));
        VisualSettings.armorHudY = Math.max(0, Math.min(topMax, top));
        VisualSettings.sanitize();
    }

    private void updateWorldDrag(double mx, double my) {
        Minecraft client = Minecraft.getInstance();
        ApexHud.HudBounds bounds = ApexHud.getBounds(client, selected);
        if (bounds == null) return;
        HudElementSettings config = settings();
        int screenW = client.getWindow().getGuiScaledWidth();
        int screenH = client.getWindow().getGuiScaledHeight();
        int maxLeft = Math.max(0, screenW - bounds.renderWidth());
        int left = snap((int) Math.round(mx - dragOffsetX), maxLeft, screenW / 2, true);
        left = Math.max(0, Math.min(maxLeft, left));
        HudAnchorMode horizontal = config.horizontalAnchor == HudAnchorMode.AUTO
                ? HudAnchorLayout.nearest(left, bounds.renderWidth(), screenW) : config.horizontalAnchor;
        config.resolvedHorizontalAnchor = horizontal;
        config.x = (int) Math.round(HudAnchorLayout.offset(left, horizontal, bounds.renderWidth(), screenW));

        int maxTop = Math.max(0, screenH - bounds.renderHeight());
        int top = snap((int) Math.round(my - dragOffsetY), maxTop, screenH / 2, false);
        top = Math.max(0, Math.min(maxTop, top));
        HudAnchorMode vertical = config.verticalAnchor == HudAnchorMode.AUTO
                ? HudAnchorLayout.nearest(top, bounds.renderHeight(), screenH) : config.verticalAnchor;
        config.resolvedVerticalAnchor = vertical;
        config.y = (int) Math.round(HudAnchorLayout.offset(top, vertical, bounds.renderHeight(), screenH));
        config.anchorSettingsConfigured = true;
        config.sanitize();
    }

    private int snap(int position, int max, int screenCenter, boolean horizontal) {
        if (Math.abs(position) <= 7) {
            if (horizontal) guideX = 0; else guideY = 0;
            return 0;
        }
        int centerPosition = max / 2;
        if (Math.abs(position - centerPosition) <= 7) {
            if (horizontal) guideX = screenCenter; else guideY = screenCenter;
            return centerPosition;
        }
        if (Math.abs(position - max) <= 7) {
            if (horizontal) guideX = Math.max(0, screenCenter * 2 - 1);
            else guideY = Math.max(0, screenCenter * 2 - 1);
            return max;
        }
        if (horizontal) guideX = -1; else guideY = -1;
        return position;
    }

    private boolean toggleArmorSettingAt(double mx, double my) {
        if (VisualSettings.armorHudIndependentPiecesEnabled && selectedArmorPiece != null) {
            int py = armorTogglesY() + 145;
            int cw = Math.max(1, (inspectorW - 38) / 3);
            ArmorHudSlotSettings piece = VisualSettings.armorHudPiece(selectedArmorPiece);
            Rect[] rr = {new Rect(inspectorX + 10, py, cw, 23),
                    new Rect(inspectorX + 19 + cw, py, cw, 23),
                    new Rect(inspectorX + 28 + cw * 2, py, cw, 23)};
            for (int i = 0; i < rr.length; i++) {
                Rect r = rr[i];
                if (ApexEditorComponents.contains(mx, my, r.x(), r.y(), r.w(), r.h())) {
                    if (i == 0) piece.showDurabilityText = !piece.showDurabilityText;
                    else if (i == 1) piece.showDurabilityBar = !piece.showDurabilityBar;
                    else piece.showItemIcon = !piece.showItemIcon;
                    return true;
                }
            }
        }
        int y = armorTogglesY();
        int colW = Math.max(1, (inspectorW - 38) / 3);
        Rect[][] rows = new Rect[5][];
        rows[0] = new Rect[]{new Rect(inspectorX + 10, y, colW, 24),
                new Rect(inspectorX + 19 + colW, y, colW, 24),
                new Rect(inspectorX + 28 + colW * 2, y, colW, 24)};
        y += 29;
        rows[1] = new Rect[]{new Rect(inspectorX + 10, y, colW, 24),
                new Rect(inspectorX + 19 + colW, y, colW, 24),
                new Rect(inspectorX + 28 + colW * 2, y, colW, 24)};
        y += 29;
        rows[2] = new Rect[]{new Rect(inspectorX + 10, y, colW, 24),
                new Rect(inspectorX + 19 + colW, y, colW, 24),
                new Rect(inspectorX + 28 + colW * 2, y, colW, 24)};
        y += 29;
        int slotW = Math.max(1, (inspectorW - 48) / 4);
        rows[3] = new Rect[]{new Rect(inspectorX + 10, y, slotW, 24),
                new Rect(inspectorX + 22 + slotW, y, slotW, 24),
                new Rect(inspectorX + 34 + slotW * 2, y, slotW, 24),
                new Rect(inspectorX + 46 + slotW * 3, y, slotW, 24)};
        y += 29;
        rows[4] = new Rect[]{new Rect(inspectorX + 10, y, colW, 24),
                new Rect(inspectorX + 19 + colW, y, colW, 24),
                new Rect(inspectorX + 28 + colW * 2, y, colW, 24)};
        for (int row = 0; row < rows.length; row++) {
            for (int col = 0; col < rows[row].length; col++) {
                Rect r = rows[row][col];
                if (!ApexEditorComponents.contains(mx, my, r.x(), r.y(), r.w(), r.h())) continue;
                switch (row) {
                    case 0 -> {
                        if (col == 0) VisualSettings.armorHudDurability = !VisualSettings.armorHudDurability;
                        else if (col == 1) VisualSettings.armorHudDurabilityNumbers = !VisualSettings.armorHudDurabilityNumbers;
                        else VisualSettings.armorHudShowItems = !VisualSettings.armorHudShowItems;
                    }
                    case 1 -> {
                        if (col == 0) VisualSettings.armorHudShowMainHand = !VisualSettings.armorHudShowMainHand;
                        else if (col == 1) VisualSettings.armorHudShowOffhand = !VisualSettings.armorHudShowOffhand;
                        else VisualSettings.armorHudHideEmptySlots = !VisualSettings.armorHudHideEmptySlots;
                    }
                    case 2 -> {
                        if (col == 0) VisualSettings.armorHudAutoColors = !VisualSettings.armorHudAutoColors;
                        else if (col == 1) VisualSettings.armorHudLowWarnings = !VisualSettings.armorHudLowWarnings;
                        else VisualSettings.armorHudBarTrack = !VisualSettings.armorHudBarTrack;
                    }
                    case 3 -> {
                        if (col == 0) VisualSettings.armorHudHelmetEnabled = !VisualSettings.armorHudHelmetEnabled;
                        else if (col == 1) VisualSettings.armorHudChestEnabled = !VisualSettings.armorHudChestEnabled;
                        else if (col == 2) VisualSettings.armorHudLeggingsEnabled = !VisualSettings.armorHudLeggingsEnabled;
                        else VisualSettings.armorHudBootsEnabled = !VisualSettings.armorHudBootsEnabled;
                    }
                    case 4 -> {
                        if (col == 0) VisualSettings.armorHudMainHandEnabled = !VisualSettings.armorHudMainHandEnabled;
                        else if (col == 1) VisualSettings.armorHudOffhandEnabled = !VisualSettings.armorHudOffhandEnabled;
                        else VisualSettings.armorHudIndependentPiecesEnabled = !VisualSettings.armorHudIndependentPiecesEnabled;
                    }
                }
                return true;
            }
        }
        return false;
    }

    private boolean clickArmorColorPalette(double mx, double my) {
        int gap = 4;
        int cellW = Math.max(9, (inspectorW - 20 - gap * (COLORS.length - 1)) / COLORS.length);
        for (int row = 0; row < 3; row++) {
            int y = armorColorRowY(row);
            for (int i = 0; i < COLORS.length; i++) {
                int x = inspectorX + 10 + i * (cellW + gap);
                if (!ApexEditorComponents.contains(mx, my, x, y, cellW, 17)) continue;
                if (row == 0) VisualSettings.armorHudDurabilityColor = COLORS[i];
                else if (row == 1) VisualSettings.armorHudTextColor = COLORS[i];
                else VisualSettings.armorHudBackgroundColor = (VisualSettings.armorHudBackgroundColor & 0xFF000000)
                        | (COLORS[i] & 0x00FFFFFF);
                return true;
            }
        }
        return false;
    }

    private boolean inPanel(double x, double y) {
        return ApexEditorComponents.contains(x, y, panelX, panelY, panelW, panelH);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) return super.mouseClicked(event, doubleClick);
        double mx = event.x();
        double my = event.y();

        Rect openGui = openGuiRect();
        if (ApexEditorComponents.contains(mx, my, openGui.x(), openGui.y(), openGui.w(), openGui.h())) {
            commitEdit();
            ClientConfig.save();
            Minecraft.getInstance().setScreen(new ApexClientScreen(this));
            return true;
        }

        if (inspectorHidden) {
            if (editingScoreboardHud) {
                Rect board = scoreboardEditBounds();
                if (ApexEditorComponents.contains(mx, my, board.x(), board.y(), board.w(), board.h())) beginScoreboardDrag(mx, my);
                return true;
            }
            if ((editingArmorHud || (VisualSettings.hudEnabled && VisualSettings.armorHudEnabled)) && VisualSettings.armorHudIndependentPiecesEnabled) {
                for (ArmorHudSlotId id : ArmorHudSlotId.values()) {
                    ApexArmorHud.Bounds piece = ApexArmorHud.getSlotBounds(Minecraft.getInstance(), id);
                    if (piece != null && ApexEditorComponents.contains(mx, my, piece.x(), piece.y(), piece.renderWidth(), piece.renderHeight())) { editingArmorHud = true; beginArmorPieceDrag(mx, my, id); return true; }
                }
            }
            if (editingArmorHud || (VisualSettings.hudEnabled && VisualSettings.armorHudEnabled)) {
                ApexArmorHud.Bounds armor = ApexArmorHud.getBounds(Minecraft.getInstance());
                if (armor != null && ApexEditorComponents.contains(mx, my,
                        armor.x(), armor.y(), armor.renderWidth(), armor.renderHeight())) {
                    if (isArmorResizeHandle(mx, my, armor)) beginArmorWorldResize(mx, my);
                    else beginArmorWorldDrag(mx, my);
                    return true;
                }
            }
            if (selected != null && isWorldResizeHandle(mx, my)) {
                beginWorldResize(mx, my);
                return true;
            }
            HudElementId hit = hitTestHud(mx, my);
            if (hit != null) { beginWorldDrag(mx, my, hit); return true; }
            return true;
        }

        int discardX = panelX + panelW - 145;
        if (ApexEditorComponents.contains(mx, my, discardX, panelY + 10, 62, 22)) {
            discardAndClose();
            return true;
        }
        int doneX = panelX + panelW - 76;
        if (ApexEditorComponents.contains(mx, my, doneX, panelY + 10, 62, 22)) {
            onClose();
            return true;
        }
        Rect hidePanel = hideInspectorRect();
        if (ApexEditorComponents.contains(mx, my, hidePanel.x(), hidePanel.y(), hidePanel.w(), hidePanel.h())) {
            inspectorHidden = true;
            Minecraft.getInstance().options.hideGui = false;
            return true;
        }
        if (browsingModules && browserSearchBox != null && ApexEditorComponents.contains(mx, my,
                browserSearchBox.getX(), browserSearchBox.getY(), browserSearchBox.getWidth(), browserSearchBox.getHeight())) {
            return super.mouseClicked(event, doubleClick);
        }
        if (ApexEditorComponents.contains(mx, my, masterHudRect().x(), masterHudRect().y(),
                masterHudRect().w(), masterHudRect().h())) {
            VisualSettings.hudEnabled = !VisualSettings.hudEnabled;
            commitEdit();
            return true;
        }
        if (ApexEditorComponents.contains(mx, my, armorHudRect().x(), armorHudRect().y(),
                armorHudRect().w(), armorHudRect().h())) {
            VisualSettings.armorHudEnabled = !VisualSettings.armorHudEnabled;
            commitEdit();
            return true;
        }
        Rect moduleBrowser = moduleBrowserRect();
        if (ApexEditorComponents.contains(mx, my, moduleBrowser.x(), moduleBrowser.y(),
                moduleBrowser.w(), moduleBrowser.h())) {
            browsingModules = !browsingModules;
            editingArmorHud = false;
            editingScoreboardHud = false;
            draggingWorldElement = false;
            draggingProperty = null;
            scroll = 0;
            init();
            return true;
        }
        if (browsingModules) {
            Rect tintChoice = browserIconTintRect();
            if (ApexEditorComponents.contains(mx, my, tintChoice.x(), tintChoice.y(), tintChoice.w(), tintChoice.h())) {
                toggleModuleIconTint();
                return true;
            }
            for (int tabIndex = 0; tabIndex < 5; tabIndex++) {
                Rect tab = browserCategoryRect(tabIndex);
                if (ApexEditorComponents.contains(mx, my, tab.x(), tab.y(), tab.w(), tab.h())) {
                    browserCategory = tabIndex;
                    scroll = 0;
                    updateContentHeight();
                    return true;
                }
            }
            if (inPanel(mx, my) && my >= contentTop && my < viewportBottom) {
                java.util.List<BrowserEntry> modules = filteredHudElements();
                for (int i = 0; i < modules.size(); i++) {
                    BrowserEntry entry = modules.get(i);
                    Rect card = browserCardRect(i);
                    if (!ApexEditorComponents.contains(mx, my, card.x(), card.y(), card.w(), card.h())) continue;
                    Rect favorite = browserFavoriteRect(card), settingsButton = browserSettingsRect(card), toggle = browserToggleRect(card);
                    if (ApexEditorComponents.contains(mx, my, favorite.x(), favorite.y(), favorite.w(), favorite.h())) {
                        toggleBrowserFavorite(entry);
                        updateContentHeight();
                        return true;
                    }
                    if (ApexEditorComponents.contains(mx, my, toggle.x(), toggle.y(), toggle.w(), toggle.h())) {
                        setBrowserEntryEnabled(entry, !isBrowserEntryEnabled(entry));
                        commitEdit();
                        return true;
                    }
                    if (ApexEditorComponents.contains(mx, my, settingsButton.x(), settingsButton.y(), settingsButton.w(), settingsButton.h())
                            || ApexEditorComponents.contains(mx, my, card.x(), card.y(), card.w(), card.h())) {
                        openBrowserEntry(entry);
                        return true;
                    }
                }
                return true;
            }
        }
        if (!browsingModules) {
        Rect scoreboard = scoreboardRect();
        if (ApexEditorComponents.contains(mx, my, scoreboard.x(), scoreboard.y(),
                scoreboard.w(), scoreboard.h())) {
            editingScoreboardHud = !editingScoreboardHud;
            editingArmorHud = false;
            draggingWorldElement = false;
            resizingWorldElement = false;
            draggingArmorHud = false;
            draggingProperty = null;
            scroll = 0;
            init();
            return true;
        }
        if (ApexEditorComponents.contains(mx, my, modeRect().x(), modeRect().y(),
                modeRect().w(), modeRect().h())) {
            editingArmorHud = !editingArmorHud;
            editingScoreboardHud = false;
            draggingWorldElement = false;
            draggingArmorHud = false;
            draggingProperty = null;
            scroll = 0;
            init();
            return true;
        }

        }

        if (inPanel(mx, my)) {
            if (editingScoreboardHud) {
                Rect showScoreboard = scoreboardEnabledRect();
                if (ApexEditorComponents.contains(mx, my, showScoreboard.x(), showScoreboard.y(),
                        showScoreboard.w(), showScoreboard.h())) {
                    VisualSettings.scoreboardEnabled = !VisualSettings.scoreboardEnabled;
                    commitEdit();
                    return true;
                }
                Rect scoreboardReset = resetRect();
                if (ApexEditorComponents.contains(mx, my, scoreboardReset.x(), scoreboardReset.y(),
                        scoreboardReset.w(), scoreboardReset.h())) {
                    VisualSettings.scoreboardScale = 1.0f;
                    VisualSettings.scoreboardX = 0;
                    VisualSettings.scoreboardY = 0;
                    VisualSettings.sanitize();
                    commitEdit();
                    updateContentHeight();
                    return true;
                }
                for (Property property : activeProperties()) {
                    Rect rect = sliderRect(property);
                    if (ApexEditorComponents.contains(mx, my, rect.x(), rect.y(), rect.w(), rect.h())
                            && rect.y() >= contentTop && rect.y() + rect.h() <= viewportBottom) {
                        draggingProperty = property;
                        updateSlider(property, mx);
                        return true;
                    }
                }
                return true;
            }
            if (selected == HudElementId.INPUT_HUD && !editingArmorHud && !editingScoreboardHud) {
                for (int i = 0; i < 9; i++) {
                    Rect rect = inputPartRect(i);
                    if (ApexEditorComponents.contains(mx, my, rect.x(), rect.y(), rect.w(), rect.h())) {
                        toggleInputPart(i); commitEdit(); updateContentHeight(); return true;
                    }
                }
                for (int i = 0; i < INPUT_SHAPE_LABELS.length; i++) {
                    Rect shape = inputShapeRect(i);
                    if (ApexEditorComponents.contains(mx, my, shape.x(), shape.y(), shape.w(), shape.h())) {
                        cycleInputShape(i);
                        commitEdit();
                        return true;
                    }
                }
                for (int i = 0; i < 8; i++) {
                    Rect idle = inputColorCell(i, inputIdlePaletteY());
                    if (ApexEditorComponents.contains(mx, my, idle.x(), idle.y(), idle.w(), idle.h())) {
                        VisualSettings.inputHudIdleColor = INPUT_IDLE_COLORS[i]; commitEdit(); return true;
                    }
                    Rect active = inputColorCell(i, inputPressedPaletteY());
                    if (ApexEditorComponents.contains(mx, my, active.x(), active.y(), active.w(), active.h())) {
                        VisualSettings.inputHudPressedColor = INPUT_PRESSED_COLORS[i]; commitEdit(); return true;
                    }
                }
                Rect reset = inputResetRect();
                if (ApexEditorComponents.contains(mx, my, reset.x(), reset.y(), reset.w(), reset.h())) {
                    settings().reset(HudElementId.INPUT_HUD);
                    VisualSettings.inputHudShowW = VisualSettings.inputHudShowA = VisualSettings.inputHudShowS = VisualSettings.inputHudShowD = true;
                    VisualSettings.inputHudShowSpace = VisualSettings.inputHudShowLmb = VisualSettings.inputHudShowRmb = true;
                    VisualSettings.inputHudShowCps = VisualSettings.inputHudShowMouseSensor = true;
                    VisualSettings.inputHudIdleColor = 0xFF101810;
                    VisualSettings.inputHudPressedColor = 0xFF22C55E;
                    VisualSettings.inputHudWShape = 0;
                    VisualSettings.inputHudAShape = 0;
                    VisualSettings.inputHudSShape = 0;
                    VisualSettings.inputHudDShape = 0;
                    VisualSettings.inputHudSpaceShape = 0;
                    VisualSettings.inputHudLmbShape = 0;
                    VisualSettings.inputHudRmbShape = 0;
                    VisualSettings.inputHudMouseSensorShape = 0;
                    VisualSettings.inputHudMouseDotShape = 0;
                    VisualSettings.inputHudCpsShape = 0;
                    commitEdit(); updateContentHeight(); return true;
                }
                for (Property property : activeProperties()) {
                    Rect rect = sliderRect(property);
                    if (ApexEditorComponents.contains(mx, my, rect.x(), rect.y(), rect.w(), rect.h())
                            && rect.y() >= contentTop && rect.y() + rect.h() <= viewportBottom) {
                        draggingProperty = property; updateSlider(property, mx); return true;
                    }
                }
                return true;
            }
            if (editingArmorHud) {
                Rect armorEnabled = toggleRect(Toggle.ENABLED);
                if (ApexEditorComponents.contains(mx, my, armorEnabled.x(), armorEnabled.y(),
                        armorEnabled.w(), armorEnabled.h())) {
                    VisualSettings.armorHudEnabled = !VisualSettings.armorHudEnabled;
                    commitEdit();
                    return true;
                }
                if (toggleArmorSettingAt(mx, my)) {
                    commitEdit();
                    updateContentHeight();
                    return true;
                }
                if (ApexEditorComponents.contains(mx, my, armorBackgroundToggleRect().x(),
                        armorBackgroundToggleRect().y(), armorBackgroundToggleRect().w(), armorBackgroundToggleRect().h())) {
                    VisualSettings.armorHudBackground = !VisualSettings.armorHudBackground;
                    commitEdit();
                    return true;
                }
                if (ApexEditorComponents.contains(mx, my, armorArrowsToggleRect().x(),
                        armorArrowsToggleRect().y(), armorArrowsToggleRect().w(), armorArrowsToggleRect().h())) {
                    VisualSettings.armorHudShowArrows = !VisualSettings.armorHudShowArrows;
                    // The parent ARROWS control remains a master switch; enabling it restores all three.
                    VisualSettings.armorHudNormalArrowsEnabled = VisualSettings.armorHudShowArrows;
                    VisualSettings.armorHudSpectralArrowsEnabled = VisualSettings.armorHudShowArrows;
                    VisualSettings.armorHudTippedArrowsEnabled = VisualSettings.armorHudShowArrows;
                    commitEdit();
                    return true;
                }
                if (ApexEditorComponents.contains(mx, my, armorLayoutRect().x(),
                        armorLayoutRect().y(), armorLayoutRect().w(), armorLayoutRect().h())) {
                    VisualSettings.armorHudVerticalLayout = !VisualSettings.armorHudVerticalLayout;
                    commitEdit();
                    updateContentHeight();
                    return true;
                }
                if (ApexEditorComponents.contains(mx, my, armorNumberPositionRect().x(),
                        armorNumberPositionRect().y(), armorNumberPositionRect().w(), armorNumberPositionRect().h())) {
                    if (VisualSettings.armorHudVerticalLayout) {
                        VisualSettings.armorHudVerticalNumbersLeft = !VisualSettings.armorHudVerticalNumbersLeft;
                    } else {
                        VisualSettings.armorHudHorizontalNumbersAbove = !VisualSettings.armorHudHorizontalNumbersAbove;
                    }
                    commitEdit();
                    return true;
                }
                if (clickArmorColorPalette(mx, my)) {
                    commitEdit();
                    return true;
                }
                Rect armorReset = resetRect();
                if (ApexEditorComponents.contains(mx, my, armorReset.x(), armorReset.y(),
                        armorReset.w(), armorReset.h())) {
                    VisualSettings.resetArmorHud();
                    commitEdit();
                    updateContentHeight();
                    return true;
                }
                for (Property property : activeProperties()) {
                    Rect rect = sliderRect(property);
                    if (ApexEditorComponents.contains(mx, my, rect.x(), rect.y(), rect.w(), rect.h())
                            && rect.y() >= contentTop && rect.y() + rect.h() <= viewportBottom) {
                        draggingProperty = property;
                        updateSlider(property, mx);
                        return true;
                    }
                }
                return true;
            }

            Rect enableRect = toggleRect(Toggle.ENABLED);
            if (ApexEditorComponents.contains(mx, my, enableRect.x(), enableRect.y(),
                    enableRect.w(), enableRect.h())) {
                if (editingArmorHud) {
                    VisualSettings.armorHudEnabled = !VisualSettings.armorHudEnabled;
                } else {
                    toggle(Toggle.ENABLED);
                }
                commitEdit();
                return true;
            }
            for (Toggle t : new Toggle[]{Toggle.BACKGROUND, Toggle.THEME, Toggle.DYNAMIC, Toggle.FADE}) {
                Rect rect = toggleRect(t);
                if (ApexEditorComponents.contains(mx, my, rect.x(), rect.y(), rect.w(), rect.h())) {
                    toggle(t);
                    commitEdit();
                    return true;
                }
            }

            Rect horizontalAnchor = horizontalAnchorRect();
            if (ApexEditorComponents.contains(mx, my, horizontalAnchor.x(), horizontalAnchor.y(),
                    horizontalAnchor.w(), horizontalAnchor.h())) {
                cycleHorizontalAnchor();
                commitEdit();
                return true;
            }
            Rect verticalAnchor = verticalAnchorRect();
            if (ApexEditorComponents.contains(mx, my, verticalAnchor.x(), verticalAnchor.y(),
                    verticalAnchor.w(), verticalAnchor.h())) {
                cycleVerticalAnchor();
                commitEdit();
                return true;
            }
            Rect reset = resetRect();
            if (ApexEditorComponents.contains(mx, my, reset.x(), reset.y(), reset.w(), reset.h())) {
                settings().reset(selected);
                if (selected == HudElementId.KEYSTROKES) {
                    VisualSettings.keystrokesIdleColor = 0xFF4B535F;
                    VisualSettings.keystrokesPressedColor = 0xFF22C55E;
                    VisualSettings.keystrokesUseThemeColor = false;
                }
                commitEdit();
                updateContentHeight();
                return true;
            }

            for (int i = 0; i < COLORS.length; i++) {
                Rect pressedSwatch = paletteCell(i, paletteY());
                if (ApexEditorComponents.contains(mx, my, pressedSwatch.x(), pressedSwatch.y(),
                        pressedSwatch.w(), pressedSwatch.h())) {
                    if (selected == HudElementId.KEYSTROKES) {
                        VisualSettings.keystrokesPressedColor = COLORS[i];
                        VisualSettings.keystrokesUseThemeColor = false;
                    } else {
                        settings().textColor = COLORS[i];
                        settings().useThemeColor = false;
                    }
                    commitEdit();
                    return true;
                }
                if (selected == HudElementId.KEYSTROKES) {
                    Rect idleSwatch = paletteCell(i, idlePaletteY());
                    if (ApexEditorComponents.contains(mx, my, idleSwatch.x(), idleSwatch.y(),
                            idleSwatch.w(), idleSwatch.h())) {
                        VisualSettings.keystrokesIdleColor = COLORS[i];
                        commitEdit();
                        return true;
                    }
                }
            }

            for (Property p : activeProperties()) {
                Rect rect = sliderRect(p);
                if (ApexEditorComponents.contains(mx, my, rect.x(), rect.y(), rect.w(), rect.h())
                        && rect.y() >= contentTop && rect.y() + rect.h() <= viewportBottom) {
                    draggingProperty = p;
                    updateSlider(p, mx);
                    return true;
                }
            }
            return true;
        }

        if (editingScoreboardHud) {
            Rect board = scoreboardEditBounds();
            if (ApexEditorComponents.contains(mx, my, board.x(), board.y(), board.w(), board.h())) {
                beginScoreboardDrag(mx, my);
                return true;
            }
        }
        if (editingArmorHud && VisualSettings.armorHudIndependentPiecesEnabled) {
            for (ArmorHudSlotId id : ArmorHudSlotId.values()) {
                ApexArmorHud.Bounds pieceBounds = ApexArmorHud.getSlotBounds(Minecraft.getInstance(), id);
                if (pieceBounds != null && ApexEditorComponents.contains(mx, my, pieceBounds.x(),
                        pieceBounds.y(), pieceBounds.renderWidth(), pieceBounds.renderHeight())) {
                    beginArmorPieceDrag(mx, my, id);
                    return true;
                }
            }
        }
        ApexArmorHud.Bounds armorBounds = editingArmorHud || (VisualSettings.hudEnabled && VisualSettings.armorHudEnabled)
                ? ApexArmorHud.getBounds(Minecraft.getInstance()) : null;
        if (armorBounds != null && ApexEditorComponents.contains(mx, my,
                armorBounds.x(), armorBounds.y(), armorBounds.renderWidth(), armorBounds.renderHeight())) {
            beginArmorWorldDrag(mx, my);
            return true;
        }
        HudElementId hit = hitTestHud(mx, my);
        if (hit != null) {
            editingArmorHud = false;
            beginWorldDrag(mx, my, hit);
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double offsetX, double offsetY) {
        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && draggingScoreboardHud) {
            updateScoreboardDrag(event.x(), event.y());
            return true;
        }
        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && draggingArmorPiece) {
            updateArmorPieceDrag(event.x(), event.y());
            return true;
        }
        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && resizingArmorHud) {
            updateArmorWorldResize(event.x(), event.y());
            return true;
        }
        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && draggingArmorHud) {
            updateArmorWorldDrag(event.x(), event.y());
            return true;
        }
        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && resizingWorldElement) {
            updateWorldResize(event.x(), event.y());
            return true;
        }
        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && draggingWorldElement) {
            updateWorldDrag(event.x(), event.y());
            return true;
        }
        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && draggingProperty != null) {
            updateSlider(draggingProperty, event.x());
            return true;
        }
        return super.mouseDragged(event, offsetX, offsetY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT
                && (draggingWorldElement || resizingWorldElement || resizingArmorHud
                    || draggingArmorHud || draggingArmorPiece || draggingScoreboardHud || draggingProperty != null)) {
            draggingWorldElement = false;
            resizingWorldElement = false;
            resizingArmorHud = false;
            draggingArmorHud = false;
            draggingArmorPiece = false;
            draggingScoreboardHud = false;
            draggingProperty = null;
            guideX = -1;
            guideY = -1;
            commitEdit();
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY,
                                 double horizontalAmount, double verticalAmount) {
        if (inspectorHidden) return true;
        if (ApexEditorComponents.contains(mouseX, mouseY,
                inspectorX + 2, contentTop, inspectorW - 4, viewportHeight)) {
            scroll = Math.max(0, Math.min(maxScroll(),
                    scroll - (int) Math.round(verticalAmount * 24.0)));
            return true;
        }
        return inPanel(mouseX, mouseY) || super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    private void commitEdit() {
        String next = ClientConfig.captureSnapshot();
        if (next == null) return;
        if (historyState != null && !historyState.equals(next)) {
            undoHistory.addLast(historyState);
            while (undoHistory.size() > MAX_UNDO_STEPS) undoHistory.removeFirst();
            redoHistory.clear();
        }
        historyState = next;
    }

    private void undoEdit() {
        if (undoHistory.isEmpty()) return;
        String previous = undoHistory.removeLast();
        String current = ClientConfig.captureSnapshot();
        if (current != null) redoHistory.addLast(current);
        if (ClientConfig.restoreSnapshot(previous)) {
            historyState = previous;
            scroll = Math.max(0, Math.min(scroll, maxScroll()));
            updateContentHeight();
        }
    }

    private void redoEdit() {
        if (redoHistory.isEmpty()) return;
        String next = redoHistory.removeLast();
        String current = ClientConfig.captureSnapshot();
        if (current != null) undoHistory.addLast(current);
        if (ClientConfig.restoreSnapshot(next)) {
            historyState = next;
            scroll = Math.max(0, Math.min(scroll, maxScroll()));
            updateContentHeight();
        }
    }

    private void discardAndClose() {
        if (initialSnapshot == null || !ClientConfig.restoreSnapshot(initialSnapshot)) {
            System.err.println("[Apex] Could not discard HUD editor changes because the saved snapshot was unavailable.");
            return;
        }
        undoHistory.clear();
        redoHistory.clear();
        draggingWorldElement = false;
        resizingWorldElement = false;
        resizingArmorHud = false;
        draggingArmorHud = false;
        draggingScoreboardHud = false;
        draggingProperty = null;
        guideX = -1;
        guideY = -1;
        VisualSettings.hudEditorActive = false;
        restoreGuiState();
        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (browsingModules && browserSearchBox != null && browserSearchBox.isFocused()) return super.keyPressed(event);
        if (event.key() == GLFW.GLFW_KEY_H) {
            inspectorHidden = !inspectorHidden;
            Minecraft.getInstance().options.hideGui = !editingScoreboardHud && !inspectorHidden;
            return true;
        }
        boolean control = (event.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0;
        boolean shift = (event.modifiers() & GLFW.GLFW_MOD_SHIFT) != 0;
        if (control && event.key() == GLFW.GLFW_KEY_Z) {
            if (shift) redoEdit(); else undoEdit();
            return true;
        }
        if (control && event.key() == GLFW.GLFW_KEY_Y) {
            redoEdit();
            return true;
        }
        if (event.key() == GLFW.GLFW_KEY_TAB) {
            if (editingArmorHud || editingScoreboardHud) {
                editingArmorHud = false;
                editingScoreboardHud = false;
            } else {
                int direction = (event.modifiers() & GLFW.GLFW_MOD_SHIFT) != 0 ? -1 : 1;
                HudElementId[] inSection = java.util.Arrays.stream(HudElementId.values())
                        .filter(id -> id.section() == selected.section())
                        .toArray(HudElementId[]::new);
                int current = 0;
                for (int i = 0; i < inSection.length; i++) {
                    if (inSection[i] == selected) { current = i; break; }
                }
                selected = inSection[Math.floorMod(current + direction, inSection.length)];
            }
            scroll = 0;
            updateContentHeight();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        draggingWorldElement = false;
        resizingWorldElement = false;
        resizingArmorHud = false;
        draggingArmorHud = false;
        draggingProperty = null;
        guideX = -1;
        guideY = -1;
        VisualSettings.hudEditorActive = false;
        restoreGuiState();
        commitEdit();
        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    public void removed() {
        draggingWorldElement = false;
        resizingWorldElement = false;
        resizingArmorHud = false;
        draggingArmorHud = false;
        draggingProperty = null;
        VisualSettings.hudEditorActive = false;
        restoreGuiState();
        super.removed();
    }

    private void restoreGuiState() {
        if (guiStateRestored) return;
        Minecraft client = Minecraft.getInstance();
        client.options.hideGui = previousHideGui;
        client.options.save();
        guiStateRestored = true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
