package com.apex.client.gui;

import com.apex.client.CustomHudModule;
import com.apex.client.CustomHudRegistry;
import com.apex.client.CustomHudTextParser;
import com.apex.client.VisualSettings;
import com.apex.client.config.ClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Safe, variable-driven custom text widget editor. */
public final class ApexCustomHudCreatorScreen extends Screen {
    private static final int[] COLORS = {
            0xFFFFFFFF, 0xFF8BE9FF, 0xFFB9A4FF, 0xFFFFA6C9,
            0xFF7EE7A9, 0xFFFFC98B, 0xFF8CAEFF, 0xFF72E3D5
    };
    private final Screen parent;
    private String selectedId;
    private String lastValidTemplate = "";
    private EditBox nameField, templateField, searchField, xField, yField, scaleField;
    private final List<VariableRow> visibleVariables = new ArrayList<>();
    private int panelX, panelY, panelW, panelH, leftX, editorX, rightX;
    private boolean nameChanging, templateChanging, positionChanging;

    private record VariableRow(String key, int x, int y, int width, int height) {}

    public ApexCustomHudCreatorScreen(Screen parent) {
        super(Component.literal("Apex Custom HUD Creator"));
        this.parent = parent;
        if (!CustomHudRegistry.all().isEmpty()) selectedId = CustomHudRegistry.all().get(0).id;
    }

    private CustomHudModule selected() {
        return selectedId == null ? null : CustomHudRegistry.find(selectedId);
    }

    @Override
    protected void init() {
        clearWidgets();
        panelW = Math.min(980, width - 16);
        panelH = Math.min(560, height - 16);
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;
        leftX = panelX + 16;
        editorX = panelX + 222;
        rightX = panelX + panelW - 254;

        int nameWidth = editorColumnWidth();
        nameField = new EditBox(font, editorX, panelY + 89, nameWidth, 22,
                Component.literal("Module name"));
        templateField = new EditBox(font, editorX, panelY + 139, nameWidth, 24,
                Component.literal("Template"));
        searchField = new EditBox(font, rightX, panelY + 89, 232, 22,
                Component.literal("Search variables"));
        int positionWidth = positionFieldWidth();
        xField = new EditBox(font, positionFieldX(0), panelY + 202, positionWidth, 22, Component.literal("X"));
        yField = new EditBox(font, positionFieldX(1), panelY + 202, positionWidth, 22, Component.literal("Y"));
        scaleField = new EditBox(font, positionFieldX(2), panelY + 202, positionWidth, 22, Component.literal("Scale"));
        nameField.setMaxLength(32);
        templateField.setMaxLength(512);
        searchField.setMaxLength(64);
        xField.setMaxLength(6);
        yField.setMaxLength(6);
        scaleField.setMaxLength(5);
        addRenderableWidget(nameField);
        addRenderableWidget(templateField);
        addRenderableWidget(searchField);
        addRenderableWidget(xField);
        addRenderableWidget(yField);
        addRenderableWidget(scaleField);
        loadSelectedIntoFields();

        nameField.setResponder(value -> {
            CustomHudModule m = selected();
            if (m != null && !nameChanging) m.name = value;
        });
        templateField.setResponder(value -> {
            CustomHudModule m = selected();
            if (m == null || templateChanging) return;
            CustomHudTextParser.ParseResult parsed = CustomHudTextParser.parse(value, Minecraft.getInstance());
            if (parsed.valid()) {
                lastValidTemplate = value;
                m.template = value;
                m.cachedText = parsed.text();
            }
        });
        searchField.setResponder(value -> rebuildVariableRows());

        int buttonY = panelY + panelH - 38;
        addRenderableWidget(Button.builder(Component.literal("CREATE"), button -> createModule())
                .bounds(leftX, buttonY, 82, 25).build());
        addRenderableWidget(Button.builder(Component.literal("DELETE"), button -> deleteModule())
                .bounds(leftX + 90, buttonY, 82, 25).build());
        addRenderableWidget(Button.builder(Component.literal("SAVE"), button -> saveChanges())
                .bounds(panelX + panelW - 194, buttonY, 82, 25).build());
        addRenderableWidget(Button.builder(Component.literal("DONE"), button -> onClose())
                .bounds(panelX + panelW - 104, buttonY, 88, 25).build());
        rebuildVariableRows();
    }

    private void loadSelectedIntoFields() {
        CustomHudModule m = selected();
        nameChanging = true;
        templateChanging = true;
        positionChanging = true;
        if (m == null) {
            nameField.setValue("");
            templateField.setValue("");
            xField.setValue("");
            yField.setValue("");
            scaleField.setValue("");
            lastValidTemplate = "";
        } else {
            m.sanitize();
            nameField.setValue(m.name);
            templateField.setValue(m.template);
            xField.setValue(Integer.toString(m.x));
            yField.setValue(Integer.toString(m.y));
            scaleField.setValue(String.format(Locale.ROOT, "%.2f", m.scale));
            lastValidTemplate = m.template;
        }
        nameChanging = false;
        templateChanging = false;
        positionChanging = false;
    }

    private void createModule() {
        CustomHudModule m = CustomHudRegistry.create("Custom HUD",
                "XYZ ${player.x}, ${player.y}, ${player.z}");
        if (m == null) return;
        selectedId = m.id;
        ClientConfig.save();
        init();
    }

    private void deleteModule() {
        if (selectedId == null) return;
        CustomHudRegistry.remove(selectedId);
        selectedId = CustomHudRegistry.all().isEmpty() ? null : CustomHudRegistry.all().get(0).id;
        ClientConfig.save();
        init();
    }

    private void saveChanges() {
        persistPositionFields();
        CustomHudModule m = selected();
        if (m != null) {
            m.name = nameField.getValue();
            CustomHudTextParser.ParseResult parsed =
                    CustomHudTextParser.parse(templateField.getValue(), Minecraft.getInstance());
            if (parsed.valid()) {
                lastValidTemplate = templateField.getValue();
                m.template = lastValidTemplate;
                m.cachedText = parsed.text();
            } else {
                templateField.setValue(lastValidTemplate);
                m.template = lastValidTemplate;
                m.cachedText = CustomHudTextParser.parse(lastValidTemplate, Minecraft.getInstance()).text();
            }
            m.sanitize();
        }
        ClientConfig.save();
    }

    private void persistPositionFields() {
        CustomHudModule m = selected();
        if (m == null || positionChanging) return;
        try {
            m.x = Integer.parseInt(xField.getValue().trim());
            m.y = Integer.parseInt(yField.getValue().trim());
            m.scale = Float.parseFloat(scaleField.getValue().trim());
            m.sanitize();
        } catch (NumberFormatException ignored) {
            // Leave the last valid layout intact while the user is typing.
        }
    }

    private void rebuildVariableRows() {
        visibleVariables.clear();
        String query = searchField == null ? "" : searchField.getValue().toLowerCase(Locale.ROOT);
        int y = panelY + 124;
        for (String key : CustomHudTextParser.variables()) {
            if (!query.isBlank() && !key.toLowerCase(Locale.ROOT).contains(query)) continue;
            visibleVariables.add(new VariableRow(key, rightX, y, 232, 18));
            y += 21;
            if (visibleVariables.size() >= 15) break;
        }
    }

    private void insertVariable(String key) {
        String text = templateField.getValue();
        String token = "${" + key + "}";
        if (text.length() + token.length() > 512) return;
        templateField.setValue(text + token);
        templateField.setFocused(true);
        templateField.setCursorPosition(templateField.getValue().length());
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        // Keep the world visible behind the editor preview.
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        ApexTheme theme = ApexTheme.current();
        ApexEditorComponents.drawGlassSurface(g, panelX, panelY, panelX + panelW, panelY + panelH,
                16, 0xE00A1422, 72, 42, VisualSettings.accentColor);
        ApexEditorComponents.drawTextScaled(g, font, "CUSTOM HUD CREATOR", panelX + 18,
                panelY + 16, 1.16f, theme.textPrimary(), theme);
        ApexEditorComponents.drawText(g, font,
                "SAFE VARIABLE TEMPLATES  ·  NO SCRIPT EXECUTION",
                panelX + 18, panelY + 40, theme.textSecondary(), theme);

        ApexEditorComponents.drawText(g, font, "YOUR MODULES", leftX, panelY + 72,
                theme.textPrimary(), theme);
        int moduleY = panelY + 98;
        for (CustomHudModule m : CustomHudRegistry.all()) {
            boolean active = m.id.equals(selectedId);
            ApexEditorComponents.drawPill(g, font, leftX, moduleY, 190, 24,
                    m.name, active, VisualSettings.accentColor);
            moduleY += 29;
        }
        if (CustomHudRegistry.all().isEmpty()) {
            ApexEditorComponents.drawText(g, font, "No custom widgets yet.",
                    leftX, moduleY, theme.textSecondary(), theme);
        }

        ApexEditorComponents.drawText(g, font, "MODULE SETTINGS", editorX, panelY + 72,
                theme.textPrimary(), theme);
        ApexEditorComponents.drawText(g, font, "Name", editorX, panelY + 82,
                theme.textSecondary(), theme);
        ApexEditorComponents.drawText(g, font, "Template", editorX, panelY + 124,
                theme.textSecondary(), theme);
        ApexEditorComponents.drawText(g, font, "POSITION / SCALE", editorX, panelY + 184,
                theme.textPrimary(), theme);
        ApexEditorComponents.drawText(g, font, "X", editorX, panelY + 228, theme.textMuted(), theme);
        ApexEditorComponents.drawText(g, font, "Y", positionFieldX(1), panelY + 228, theme.textMuted(), theme);
        ApexEditorComponents.drawText(g, font, "Scale", positionFieldX(2), panelY + 228,
                theme.textMuted(), theme);

        drawStyleControls(g, theme);
        drawPreview(g, theme);

        ApexEditorComponents.drawText(g, font, "VARIABLE LIBRARY", rightX, panelY + 72,
                theme.textPrimary(), theme);
        ApexEditorComponents.drawText(g, font, "Click a token to append it to the template.",
                rightX, panelY + 113, theme.textMuted(), theme);
        for (VariableRow row : visibleVariables) {
            boolean hovered = contains(mouseX, mouseY, row.x, row.y, row.width, row.height);
            ApexEditorComponents.drawRow(g, row.x, row.y, row.width, row.height, theme, hovered, false);
            ApexEditorComponents.drawText(g, font, row.key, row.x + 8, row.y + 5,
                    hovered ? theme.textPrimary() : theme.textSecondary(), theme);
        }
        ApexEditorComponents.drawText(g, font,
                "Modifiers: upper, lower, round:N, floor, ceil, abs, percent, fallback:text",
                editorX, panelY + panelH - 57, theme.textMuted(), theme);
        super.render(g, mouseX, mouseY, delta);
    }

    private int editorColumnWidth() {
        return Math.max(1, rightX - editorX - 14);
    }

    private int positionFieldWidth() {
        return Math.max(1, (editorColumnWidth() - 12) / 3);
    }

    private int positionFieldX(int index) {
        return editorX + index * (positionFieldWidth() + 6);
    }

    private int styleButtonWidth() {
        return Math.max(1, (editorColumnWidth() - 8) / 2);
    }

    private int styleButtonX(int index) {
        return editorX + index * (styleButtonWidth() + 8);
    }

    private int styleSwatchSize() {
        return Math.max(10, Math.min(20, (editorColumnWidth() - 14) / COLORS.length));
    }

    private int styleSwatchX(int index) {
        int size = styleSwatchSize();
        int gap = COLORS.length <= 1 ? 0
                : Math.max(0, (editorColumnWidth() - size * COLORS.length) / (COLORS.length - 1));
        return editorX + index * (size + gap);
    }

    private void drawStyleControls(GuiGraphics g, ApexTheme theme) {
        CustomHudModule m = selected();
        if (m == null) return;
        int x = editorX;
        int y = panelY + 261;
        ApexEditorComponents.drawPill(g, font, styleButtonX(0), y, styleButtonWidth(), 23,
                m.enabled ? "ENABLED" : "DISABLED", m.enabled, VisualSettings.accentColor);
        ApexEditorComponents.drawPill(g, font, styleButtonX(1), y, styleButtonWidth(), 23,
                "BACKGROUND", m.backgroundEnabled, VisualSettings.accentColor);
        int swatchSize = styleSwatchSize();
        for (int i = 0; i < COLORS.length; i++) {
            ApexEditorComponents.drawSwatch(g, styleSwatchX(i), y + 32, swatchSize, 16, COLORS[i],
                    theme, m.textColor == COLORS[i], false);
        }
    }

    private void drawPreview(GuiGraphics g, ApexTheme theme) {
        int x = editorX;
        int y = panelY + 333;
        int width = Math.max(1, rightX - editorX - 14);
        int height = Math.max(1, panelH - 387);
        ApexEditorComponents.drawCard(g, x, y, width, height, theme, false, false);
        ApexEditorComponents.drawText(g, font, "LIVE PREVIEW", x + 10, y + 9,
                theme.textPrimary(), theme);
        CustomHudModule m = selected();
        if (m == null) return;
        CustomHudTextParser.ParseResult result = CustomHudTextParser.parse(templateField.getValue(),
                Minecraft.getInstance());
        if (result.valid()) {
            ApexEditorComponents.drawText(g, font, result.text(), x + 12, y + 29,
                    m.textColor, theme);
        } else {
            ApexEditorComponents.drawText(g, font, result.error(), x + 12, y + 29,
                    theme.textWarning(), theme);
        }
    }

    private static boolean contains(double mx, double my, int x, int y, int w, int h) {
        return ApexEditorComponents.contains(mx, my, x, y, w, h);
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0) {
            double mx = event.x(), my = event.y();
            int moduleY = panelY + 98;
            for (CustomHudModule m : CustomHudRegistry.all()) {
                if (contains(mx, my, leftX, moduleY, 190, 24)) {
                    persistPositionFields();
                    selectedId = m.id;
                    loadSelectedIntoFields();
                    return true;
                }
                moduleY += 29;
            }
            for (VariableRow row : visibleVariables) {
                if (contains(mx, my, row.x, row.y, row.width, row.height)) {
                    insertVariable(row.key);
                    return true;
                }
            }
            CustomHudModule m = selected();
            if (m != null) {
                int styleY = panelY + 261;
                if (contains(mx, my, styleButtonX(0), styleY, styleButtonWidth(), 23)) {
                    m.enabled = !m.enabled;
                    return true;
                }
                if (contains(mx, my, styleButtonX(1), styleY, styleButtonWidth(), 23)) {
                    m.backgroundEnabled = !m.backgroundEnabled;
                    return true;
                }
                for (int i = 0; i < COLORS.length; i++) {
                    if (contains(mx, my, styleSwatchX(i), styleY + 32, styleSwatchSize(), 16)) {
                        m.textColor = COLORS[i];
                        return true;
                    }
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public void onClose() {
        saveChanges();
        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
