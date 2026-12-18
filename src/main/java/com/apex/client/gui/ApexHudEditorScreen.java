package com.apex.client.gui;

import com.apex.client.ApexHud;
import com.apex.client.HudElementId;
import com.apex.client.HudElementSettings;
import com.apex.client.VisualSettings;
import com.apex.client.config.ClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Select-one-element editor for the real APEX telemetry HUD. */
public final class ApexHudEditorScreen extends Screen {
    private static final int MAX_PANEL_WIDTH = 590;
    private static final int MAX_PANEL_HEIGHT = 660;
    private static final int LIST_WIDTH = 138;
    private static final int SLIDER_HEIGHT = 36;
    private static final int SLIDER_STEP = 44;
    private static final int[] COLORS = {
            0xFF8BE9FF, 0xFFB9A4FF, 0xFFFFA6C9, 0xFF7EE7A9,
            0xFFFFC98B, 0xFF8CAEFF, 0xFF72E3D5, 0xFFFFFFFF
    };

    private enum Property { X, Y, SCALE, OPACITY, BACKGROUND_OPACITY }
    private enum Toggle { ENABLED, BACKGROUND, THEME, DYNAMIC, FADE }
    private record Rect(int x, int y, int w, int h) {}

    private final Screen parent;
    private HudElementId selected = HudElementId.FPS;
    private int panelX, panelY, panelW, panelH;
    private int listX, listY, listW, inspectorX, inspectorY, inspectorW;
    private int contentTop, viewportBottom, viewportHeight, contentHeight = 430;
    private int scroll;
    private double lastMouseX, lastMouseY;
    private Property draggingProperty;
    private boolean draggingWorldElement;
    private double dragOffsetX, dragOffsetY;
    private int guideX = -1, guideY = -1;

    public ApexHudEditorScreen(Screen parent) {
        super(Component.literal("Apex HUD Studio"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        panelW = Math.max(1, Math.min(MAX_PANEL_WIDTH, width - 16));
        panelH = Math.max(1, Math.min(MAX_PANEL_HEIGHT, height - 16));
        panelX = Math.max(8, width - panelW - 8);
        panelY = Math.max(8, (height - panelH) / 2);
        listW = Math.min(LIST_WIDTH, Math.max(96, (panelW - 230) / 3));
        listX = panelX + 14;
        listY = panelY + 104;
        inspectorX = listX + listW + 14;
        inspectorY = panelY + 82;
        inspectorW = Math.max(1, panelX + panelW - 14 - inspectorX);
        contentTop = inspectorY + 61;
        viewportBottom = panelY + panelH - 43;
        viewportHeight = Math.max(1, viewportBottom - contentTop);
        scroll = Math.max(0, Math.min(scroll, maxScroll()));
        VisualSettings.hudEditorActive = true;
    }

    private HudElementSettings settings() {
        return VisualSettings.hudElement(selected);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        // Intentionally transparent: do not cover the game's real HUD preview.
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        lastMouseX = mouseX;
        lastMouseY = mouseY;
        drawWorldSelection(g);

        ApexEditorComponents.drawGlassSurface(g, panelX, panelY, panelX + panelW, panelY + panelH,
                16, 0xD50A1422, 66, 42, VisualSettings.accentColor);
        g.drawString(font, "APEX  /  HUD STUDIO", panelX + 16, panelY + 12,
                0xFFF1F7FF, false);
        g.drawString(font, "INDIVIDUAL ELEMENT EDITOR  ·  LIVE GAME PREVIEW",
                panelX + 16, panelY + 29, 0xFF91A5BC, false);
        ApexEditorComponents.drawPill(g, font, panelX + panelW - 77, panelY + 10,
                63, 22, "DONE", false, VisualSettings.accentColor);

        g.drawString(font, "MASTER HUD", panelX + 16, panelY + 55, 0xFFB7C8DA, false);
        ApexEditorComponents.drawPill(g, font, panelX + 92, panelY + 49, 55, 21,
                VisualSettings.hudEnabled ? "ON" : "OFF",
                VisualSettings.hudEnabled, VisualSettings.accentColor);
        g.drawString(font, "Select one item, then edit its own properties.",
                panelX + 158, panelY + 55, 0xFF8296AD, false);
        g.fill(panelX + 12, panelY + 77, panelX + panelW - 12, panelY + 78,
                ApexEditorComponents.withAlpha(0xFFFFFFFF, 28));

        drawElementList(g, mouseX, mouseY);
        drawInspector(g, mouseX, mouseY);
        if (maxScroll() > 0) {
            ApexEditorComponents.drawScrollbar(g, inspectorX + inspectorW - 4,
                    contentTop + 2, viewportBottom - 2, viewportHeight,
                    contentHeight, scroll, VisualSettings.accentColor);
        }

        g.fill(panelX + 12, panelY + panelH - 33, panelX + panelW - 12,
                panelY + panelH - 32, ApexEditorComponents.withAlpha(0xFFFFFFFF, 28));
        g.drawString(font, "Drag a HUD item in the world to reposition it  ·  ESC to return",
                panelX + 16, panelY + panelH - 22, 0xFF8296AD, false);

        Minecraft client = Minecraft.getInstance();
        if (client.player == null) {
            g.drawString(font, "Join a world to see live HUD rendering.",
                    panelX + 16, panelY + panelH - 50, 0xFFFFD58F, false);
        } else if (client.options.hideGui) {
            g.drawString(font, "Hide GUI is enabled; disable it to edit visible HUD elements.",
                    panelX + 16, panelY + panelH - 50, 0xFFFFD58F, false);
        } else if (!VisualSettings.hudEnabled) {
            g.drawString(font, "Master HUD is off. Turn it on to use the live preview.",
                    panelX + 16, panelY + panelH - 50, 0xFFFFD58F, false);
        }
    }

    private void drawElementList(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, "ELEMENTS", listX + 1, panelY + 87, 0xFF8FA2BA, false);
        for (HudElementId id : HudElementId.values()) {
            int y = listY + id.ordinal() * 51;
            boolean active = id == selected;
            boolean hovered = ApexEditorComponents.contains(mouseX, mouseY, listX, y, listW, 44);
            HudElementSettings config = VisualSettings.hudElement(id);
            ApexEditorComponents.drawGlassSurface(g, listX, y, listX + listW, y + 44,
                    8, active ? 0x9B2A526C : (hovered ? 0x762D4358 : 0x64172232),
                    active ? 78 : (hovered ? 48 : 26), active ? 48 : 18,
                    VisualSettings.accentColor);
            if (active) g.fill(listX + 1, y + 9, listX + 3, y + 35, VisualSettings.accentColor);
            g.drawString(font, id.label(), listX + 10, y + 9,
                    active ? 0xFFF3FAFF : 0xFFD2DFED, false);
            g.drawString(font, config.enabled ? "VISIBLE" : "HIDDEN",
                    listX + 10, y + 25, config.enabled ? 0xFF9BE7BD : 0xFF7C8CA1, false);
            if (active) g.drawString(font, "EDITING",
                    listX + listW - font.width("EDITING") - 8, y + 25,
                    VisualSettings.accentColor, false);
        }
        int liveY = listY + 5 * 51 + 2;
        ApexEditorComponents.drawGlassSurface(g, listX, liveY, listX + listW,
                liveY + 44, 8, 0x63131F2D, 24, 16, VisualSettings.accentColor);
        g.drawString(font, "LIVE", listX + 10, liveY + 11, VisualSettings.accentColor, false);
        g.drawString(font, "Changes apply", listX + 10, liveY + 25, 0xFF8296AD, false);
    }

    private void drawInspector(GuiGraphics g, int mouseX, int mouseY) {
        ApexEditorComponents.drawGlassSurface(g, inspectorX, inspectorY,
                inspectorX + inspectorW, viewportBottom, 12,
                0x86101D2C, 48, 28, VisualSettings.accentColor);
        g.drawString(font, "SELECTED ELEMENT", inspectorX + 12, inspectorY + 9,
                0xFF8FA2BA, false);
        g.drawString(font, selected.label(), inspectorX + 12, inspectorY + 25,
                0xFFF1F7FF, false);
        Rect enabled = toggleRect(Toggle.ENABLED);
        ApexEditorComponents.drawPill(g, font, enabled.x(), enabled.y(), enabled.w(), enabled.h(),
                settings().enabled ? "VISIBLE" : "HIDDEN",
                settings().enabled, VisualSettings.accentColor);
        g.fill(inspectorX + 10, inspectorY + 49, inspectorX + inspectorW - 10,
                inspectorY + 50, ApexEditorComponents.withAlpha(0xFFFFFFFF, 26));

        g.enableScissor(inspectorX + 6, contentTop, inspectorX + inspectorW - 6, viewportBottom);
        drawSlider(g, Property.X, "X POSITION", mouseX, mouseY);
        drawSlider(g, Property.Y, "Y POSITION", mouseX, mouseY);
        drawSlider(g, Property.SCALE, "TEXT SCALE", mouseX, mouseY);
        drawSlider(g, Property.OPACITY, "TEXT OPACITY", mouseX, mouseY);
        drawSlider(g, Property.BACKGROUND_OPACITY, "BACKGROUND OPACITY", mouseX, mouseY);

        Rect bg = toggleRect(Toggle.BACKGROUND);
        Rect theme = toggleRect(Toggle.THEME);
        Rect dynamic = toggleRect(Toggle.DYNAMIC);
        Rect fade = toggleRect(Toggle.FADE);
        drawToggle(g, Toggle.BACKGROUND, "BACKGROUND", bg);
        drawToggle(g, Toggle.THEME, "THEME COLOR", theme);
        drawToggle(g, Toggle.DYNAMIC, "DYNAMIC COLOR", dynamic);
        drawToggle(g, Toggle.FADE, "FADE ANIMATION", fade);

        int alignY = alignmentY();
        g.drawString(font, "TEXT ALIGNMENT", inspectorX + 12, alignY + 4,
                0xFF9AAEC3, false);
        String alignLabel = switch (settings().alignment) {
            case 1 -> "CENTER";
            case 2 -> "RIGHT";
            default -> "LEFT";
        };
        Rect align = alignmentRect();
        ApexEditorComponents.drawPill(g, font, align.x(), align.y(), align.w(), align.h(),
                alignLabel, false, VisualSettings.accentColor);

        int paletteTop = paletteY();
        g.drawString(font, "TEXT COLOR", inspectorX + 12, paletteTop - 17,
                0xFF9AAEC3, false);
        String colorMode = settings().useThemeColor ? "USING THEME" : "CUSTOM COLOR";
        g.drawString(font, colorMode,
                inspectorX + inspectorW - font.width(colorMode) - 12, paletteTop - 17,
                VisualSettings.accentColor, false);
        drawColorPalette(g, paletteTop, mouseX, mouseY);

        Rect reset = resetRect();
        ApexEditorComponents.drawPill(g, font, reset.x(), reset.y(), reset.w(), reset.h(),
                "RESET ELEMENT", false, VisualSettings.accentColor);
        g.drawString(font, "Only " + selected.label() + " is modified.",
                reset.x() + reset.w() + 10, reset.y() + 8, 0xFF8296AD, false);
        g.disableScissor();
    }

    private void drawSlider(GuiGraphics g, Property property, String label, int mouseX, int mouseY) {
        Rect rect = sliderRect(property);
        double value = valueOf(property);
        boolean hovered = ApexEditorComponents.contains(mouseX, mouseY,
                rect.x(), rect.y(), rect.w(), rect.h());
        ApexEditorComponents.drawSlider(g, font, label, rect.x(), rect.y(), rect.w(), rect.h(),
                value, minOf(property), maxOf(property), VisualSettings.accentColor,
                settings().enabled, hovered);
    }

    private void drawToggle(GuiGraphics g, Toggle toggle, String label, Rect rect) {
        ApexEditorComponents.drawPill(g, font, rect.x(), rect.y(), rect.w(), rect.h(),
                label, toggleValue(toggle), VisualSettings.accentColor);
    }

    private void drawColorPalette(GuiGraphics g, int y, int mouseX, int mouseY) {
        int gap = 5;
        int cellW = Math.max(12, (inspectorW - 24 - gap * 7) / 8);
        int startX = inspectorX + 12;
        for (int i = 0; i < COLORS.length; i++) {
            int x = startX + i * (cellW + gap);
            int color = COLORS[i];
            boolean active = !settings().useThemeColor && settings().textColor == color;
            boolean hovered = ApexEditorComponents.contains(mouseX, mouseY, x, y, cellW, 20);
            if (active || hovered) {
                ApexEditorComponents.drawGlassSurface(g, x - 2, y - 2, x + cellW + 2, y + 22,
                        5, active ? 0xB5324E66 : 0x79314459,
                        active ? 82 : 44, 30, VisualSettings.accentColor);
            }
            ApexEditorComponents.drawRounded(g, x + 1, y + 1, x + cellW - 1, y + 19, 4, color);
            if (active) g.fill(x + cellW / 2 - 3, y + 8, x + cellW / 2 + 3, y + 12, 0xFFFFFFFF);
        }
    }

    private int baseY() {
        return contentTop + 8 - scroll;
    }

    private Rect sliderRect(Property property) {
        int index = property.ordinal();
        return new Rect(inspectorX + 12, baseY() + index * SLIDER_STEP,
                Math.max(1, inspectorW - 24), SLIDER_HEIGHT);
    }

    private Rect toggleRect(Toggle toggle) {
        int columnW = Math.max(1, (inspectorW - 34) / 2);
        int firstRow = baseY() + 5 * SLIDER_STEP;
        return switch (toggle) {
            case ENABLED -> new Rect(inspectorX + inspectorW - 68, inspectorY + 17, 56, 21);
            case BACKGROUND -> new Rect(inspectorX + 12, firstRow, columnW, 25);
            case THEME -> new Rect(inspectorX + 22 + columnW, firstRow, columnW, 25);
            case DYNAMIC -> new Rect(inspectorX + 12, firstRow + 33, columnW, 25);
            case FADE -> new Rect(inspectorX + 22 + columnW, firstRow + 33, columnW, 25);
        };
    }

    private int alignmentY() {
        return baseY() + 5 * SLIDER_STEP + 38;
    }

    private Rect alignmentRect() {
        return new Rect(inspectorX + inspectorW - 100, alignmentY() - 2, 88, 24);
    }

    private int paletteY() {
        return alignmentY() + 52;
    }

    private Rect resetRect() {
        return new Rect(inspectorX + 12, paletteY() + 34 + 3,
                Math.min(112, Math.max(1, inspectorW - 24)), 24);
    }

    private double valueOf(Property p) {
        return switch (p) {
            case X -> settings().x;
            case Y -> settings().y;
            case SCALE -> settings().scale;
            case OPACITY -> settings().opacity;
            case BACKGROUND_OPACITY -> settings().backgroundOpacity;
        };
    }

    private double minOf(Property p) {
        return switch (p) {
            case SCALE -> 0.5;
            default -> 0.0;
        };
    }

    private double maxOf(Property p) {
        Minecraft client = Minecraft.getInstance();
        return switch (p) {
            case X -> Math.max(1, client.getWindow().getGuiScaledWidth());
            case Y -> Math.max(1, client.getWindow().getGuiScaledHeight());
            case SCALE -> 2.5;
            case OPACITY, BACKGROUND_OPACITY -> 1.0;
        };
    }

    private void updateSlider(Property p, double mouseX) {
        Rect rect = sliderRect(p);
        double min = minOf(p);
        double max = maxOf(p);
        double amount = Math.max(0.0, Math.min(1.0,
                (mouseX - rect.x() - 9) / Math.max(1, rect.w() - 18)));
        double value = min + (max - min) * amount;
        switch (p) {
            case X -> settings().x = (int) Math.round(value);
            case Y -> settings().y = (int) Math.round(value);
            case SCALE -> settings().scale = (float) value;
            case OPACITY -> settings().opacity = (float) value;
            case BACKGROUND_OPACITY -> settings().backgroundOpacity = (float) value;
        }
        settings().sanitize();
    }

    private boolean toggleValue(Toggle t) {
        return switch (t) {
            case ENABLED -> settings().enabled;
            case BACKGROUND -> settings().backgroundEnabled;
            case THEME -> settings().useThemeColor;
            case DYNAMIC -> settings().dynamicColor;
            case FADE -> settings().fade;
        };
    }

    private void toggle(Toggle t) {
        switch (t) {
            case ENABLED -> settings().enabled = !settings().enabled;
            case BACKGROUND -> settings().backgroundEnabled = !settings().backgroundEnabled;
            case THEME -> settings().useThemeColor = !settings().useThemeColor;
            case DYNAMIC -> settings().dynamicColor = !settings().dynamicColor;
            case FADE -> settings().fade = !settings().fade;
        }
        settings().sanitize();
    }

    private Rect resetRect() {
        return new Rect(inspectorX + 12, paletteY() + 37,
                Math.min(112, Math.max(1, inspectorW - 24)), 24);
    }

    private int maxScroll() {
        return Math.max(0, contentHeight - viewportHeight);
    }

    private void drawWorldSelection(GuiGraphics g) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.options.hideGui || !VisualSettings.hudEnabled
                || !settings().enabled) {
            drawAlignmentGuides(g);
            return;
        }
        ApexHud.HudBounds bounds = ApexHud.getBounds(client, selected);
        if (bounds == null) return;
        int left = bounds.x() - 2;
        int top = bounds.y() - 2;
        int right = bounds.x() + bounds.width() + 2;
        int bottom = bounds.y() + bounds.height() + 2;
        int line = ApexEditorComponents.withAlpha(VisualSettings.accentColor, 220);
        g.fill(left, top, right, top + 1, line);
        g.fill(left, bottom - 1, right, bottom, line);
        g.fill(left, top, left + 1, bottom, line);
        g.fill(right - 1, top, right, bottom, line);
        ApexEditorComponents.drawRounded(g, left - 1, top - 1, left + 3, top + 3, 1, 0xFFF2FAFF);
        ApexEditorComponents.drawRounded(g, right - 3, top - 1, right + 1, top + 3, 1, 0xFFF2FAFF);
        ApexEditorComponents.drawRounded(g, left - 1, bottom - 3, left + 3, bottom + 1, 1, 0xFFF2FAFF);
        ApexEditorComponents.drawRounded(g, right - 3, bottom - 3, right + 1, bottom + 1, 1, 0xFFF2FAFF);
        String label = selected.label() + "  ·  DRAG TO MOVE";
        int labelY = Math.max(3, top - 13);
        ApexEditorComponents.drawGlassSurface(g, left, labelY - 2,
                left + font.width(label) + 10, labelY + 10, 4,
                0xD50A1422, 70, 36, VisualSettings.accentColor);
        g.drawString(font, label, left + 5, labelY, 0xFFF1F7FF, false);
        drawAlignmentGuides(g);
    }

    private void drawAlignmentGuides(GuiGraphics g) {
        if (guideX >= 0) g.fill(guideX, 0, guideX + 1, height,
                ApexEditorComponents.withAlpha(VisualSettings.accentColor, 120));
        if (guideY >= 0) g.fill(0, guideY, width, guideY + 1,
                ApexEditorComponents.withAlpha(VisualSettings.accentColor, 120));
    }

    private HudElementId hitTestHud(double mouseX, double mouseY) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.options.hideGui || !VisualSettings.hudEnabled) return null;
        HudElementId[] ids = HudElementId.values();
        for (int i = ids.length - 1; i >= 0; i--) {
            HudElementId id = ids[i];
            HudElementSettings config = VisualSettings.hudElement(id);
            if (!config.enabled || config.opacity <= 0.01f) continue;
            ApexHud.HudBounds bounds = ApexHud.getBounds(client, id);
            if (bounds != null && ApexEditorComponents.contains(mouseX, mouseY,
                    bounds.x(), bounds.y(), bounds.width(), bounds.height())) return id;
        }
        return null;
    }

    private void beginHudDrag(double mouseX, double mouseY, HudElementId id) {
        selected = id;
        draggingWorldElement = true;
        ApexHud.HudBounds bounds = ApexHud.getBounds(Minecraft.getInstance(), id);
        if (bounds == null) return;
        dragOffsetX = mouseX - bounds.anchorX();
        dragOffsetY = mouseY - bounds.anchorY();
        guideX = -1;
        guideY = -1;
    }

    private void updateHudDrag(double mouseX, double mouseY) {
        Minecraft client = Minecraft.getInstance();
        ApexHud.HudBounds bounds = ApexHud.getBounds(client, selected);
        if (bounds == null) return;
        HudElementSettings config = settings();
        int screenW = client.getWindow().getGuiScaledWidth();
        int screenH = client.getWindow().getGuiScaledHeight();
        int widthOnScreen = bounds.width();
        int heightOnScreen = bounds.height();
        int maxLeft = Math.max(0, screenW - widthOnScreen);

        int desiredAnchor = (int) Math.round(mouseX - dragOffsetX);
        int desiredLeft = switch (config.alignment) {
            case 1 -> desiredAnchor - widthOnScreen / 2;
            case 2 -> desiredAnchor - widthOnScreen;
            default -> desiredAnchor;
        };
        desiredLeft = snap(desiredLeft, maxLeft, screenW / 2, true);
        desiredLeft = Math.max(0, Math.min(maxLeft, desiredLeft));
        config.x = switch (config.alignment) {
            case 1 -> desiredLeft + widthOnScreen / 2;
            case 2 -> desiredLeft + widthOnScreen;
            default -> desiredLeft;
        };

        int maxTop = Math.max(0, screenH - heightOnScreen);
        int desiredTop = (int) Math.round(mouseY - dragOffsetY);
        desiredTop = snap(desiredTop, maxTop, screenH / 2, false);
        config.y = Math.max(0, Math.min(maxTop, desiredTop));
        config.sanitize();
    }

    private int snap(int position, int max, int screenCenter, boolean horizontal) {
        guideX = -1;
        guideY = -1;
        int centerPos = max / 2;
        if (Math.abs(position) <= 7) {
            if (horizontal) guideX = 0; else guideY = 0;
            return 0;
        }
        if (Math.abs(position - centerPos) <= 7) {
            if (horizontal) guideX = screenCenter; else guideY = screenCenter;
            return centerPos;
        }
        if (Math.abs(position - max) <= 7) {
            if (horizontal) guideX = Math.max(0, screenCenter * 2 - 1);
            else guideY = Math.max(0, screenCenter * 2 - 1);
            return max;
        }
        return position;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) return super.mouseClicked(event, doubleClick);
        double mx = event.x();
        double my = event.y();

        int doneX = panelX + panelW - 77;
        if (ApexEditorComponents.contains(mx, my, doneX, panelY + 10, 63, 22)) {
            onClose();
            return true;
        }
        if (ApexEditorComponents.contains(mx, my, panelX + 92, panelY + 49, 55, 21)) {
            VisualSettings.hudEnabled = !VisualSettings.hudEnabled;
            ClientConfig.save();
            return true;
        }
        for (HudElementId id : HudElementId.values()) {
            int y = listY + id.ordinal() * 51;
            if (ApexEditorComponents.contains(mx, my, listX, y, listW, 44)) {
                selected = id;
                scroll = 0;
                return true;
            }
        }

        if (ApexEditorComponents.contains(mx, my, inspectorX + 4, contentTop,
                inspectorW - 8, viewportHeight)) {
            Rect[] toggles = {toggleRect(Toggle.ENABLED), toggleRect(Toggle.BACKGROUND),
                    toggleRect(Toggle.THEME), toggleRect(Toggle.DYNAMIC), toggleRect(Toggle.FADE)};
            Toggle[] types = Toggle.values();
            for (int i = 0; i < toggles.length; i++) {
                Rect rect = toggles[i];
                if (ApexEditorComponents.contains(mx, my, rect.x(), rect.y(), rect.w(), rect.h())) {
                    toggle(types[i]);
                    ClientConfig.save();
                    return true;
                }
            }

            Rect alignment = alignmentRect();
            if (ApexEditorComponents.contains(mx, my, alignment.x(), alignment.y(),
                    alignment.w(), alignment.h())) {
                settings().alignment = (settings().alignment + 1) % 3;
                ClientConfig.save();
                return true;
            }

            int paletteY = paletteY();
            int gap = 5;
            int cellW = Math.max(12, (inspectorW - 24 - gap * 7) / 8);
            int startX = inspectorX + 12;
            for (int i = 0; i < COLORS.length; i++) {
                int x = startX + i * (cellW + gap);
                if (ApexEditorComponents.contains(mx, my, x, paletteY, cellW, 20)) {
                    settings().textColor = COLORS[i];
                    settings().useThemeColor = false;
                    ClientConfig.save();
                    return true;
                }
            }

            Rect reset = resetRect();
            if (ApexEditorComponents.contains(mx, my, reset.x(), reset.y(), reset.w(), reset.h())) {
                settings().reset(selected);
                ClientConfig.save();
                return true;
            }

            for (Property property : Property.values()) {
                Rect rect = sliderRect(property);
                if (ApexEditorComponents.contains(mx, my, rect.x(), rect.y(), rect.w(), rect.h())) {
                    draggingProperty = property;
                    updateSlider(property, mx);
                    return true;
                }
            }
            return true;
        }

        if (ApexEditorComponents.contains(mx, my, panelX, panelY, panelW, panelH)) return true;
        HudElementId hit = hitTestHud(mx, my);
        if (hit != null) {
            beginHudDrag(mx, my, hit);
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double offsetX, double offsetY) {
        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && draggingWorldElement) {
            updateHudDrag(event.x(), event.y());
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
                && (draggingWorldElement || draggingProperty != null)) {
            draggingWorldElement = false;
            draggingProperty = null;
            guideX = -1;
            guideY = -1;
            ClientConfig.save();
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY,
                                 double horizontalAmount, double verticalAmount) {
        if (ApexEditorComponents.contains(mouseX, mouseY,
                inspectorX + 4, contentTop, inspectorW - 8, viewportHeight)) {
            scroll = Math.max(0, Math.min(maxScroll(),
                    scroll - (int) Math.round(verticalAmount * 26.0)));
            return true;
        }
        return ApexEditorComponents.contains(mouseX, mouseY, panelX, panelY, panelW, panelH)
                || super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public void onClose() {
        draggingWorldElement = false;
        draggingProperty = null;
        guideX = -1;
        guideY = -1;
        VisualSettings.hudEditorActive = false;
        ClientConfig.save();
        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    public void removed() {
        draggingWorldElement = false;
        draggingProperty = null;
        VisualSettings.hudEditorActive = false;
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
