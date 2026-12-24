package com.apex.client.gui;

import com.apex.client.config.ClientConfig;
import com.apex.client.hud.HudShareManager;
import com.apex.client.performance.PerformanceController;
import com.apex.client.module.Module;
import com.apex.client.module.ModuleCategory;
import com.apex.client.module.ModuleRegistry;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class ApexClientScreen extends Screen {
    private static final List<ModuleCategory> VISIBLE_CATEGORIES = List.of(
            ModuleCategory.VISUALS, ModuleCategory.HUD, ModuleCategory.CUSTOMIZE,
            ModuleCategory.THEMES, ModuleCategory.PERFORMANCE);
    private static final Identifier APEX_LOGO = Identifier.fromNamespaceAndPath("apex", "textures/gui/apex_logo.png");
    private static final int[][] ROUND_CORNER_INSETS = createRoundCornerInsets();

    private ModuleCategory selected = ModuleCategory.CUSTOMIZE;
    private final List<Row> rows = new ArrayList<>();
    private final List<CategoryRow> categoryRows = new ArrayList<>();
    private final Map<String, Float> hoverAmounts = new HashMap<>();
    private final Map<String, Float> clickAmounts = new HashMap<>();
    private int panelX, panelY, panelW, panelH;
    private float uiScale = 1.0f;
    private float uiOffsetX, uiOffsetY;
    private double pointerX, pointerY;
    private String hudShareStatus = "Shares contain HUD appearance and layout only.";
    private ApexTheme.Palette theme = ApexTheme.get(2);
    private boolean draggingHudPreview;
    private double hudDragPointerX, hudDragPointerY;
    private int hudDragOffsetX, hudDragOffsetY;
    private int hudPreviewCanvasX, hudPreviewCanvasY, hudPreviewCanvasW, hudPreviewCanvasH;
    private int hudPreviewBoxX, hudPreviewBoxY, hudPreviewBoxW, hudPreviewBoxH;
    private int draggingColorSlider = -1;

    private record Row(Module module, int x, int y, int w, int h) {}
    private record CategoryRow(ModuleCategory category, int x, int y, int w, int h) {}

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
        // All UI geometry is authored against a 760×470 logical canvas. Uniform scaling
        // keeps every panel, label, footer and hitbox inside shorter or narrower windows.
        float availableWidth = Math.max(1.0f, width - 24.0f);
        float availableHeight = Math.max(1.0f, height - 24.0f);
        uiScale = Math.min(1.0f, Math.min(availableWidth / 760.0f, availableHeight / 470.0f));
        if (!Float.isFinite(uiScale) || uiScale <= 0.0f) uiScale = 0.1f;
        panelW = 760;
        panelH = 470;
        panelX = 0;
        panelY = 0;
        uiOffsetX = Math.round((width - panelW * uiScale) * 0.5f);
        uiOffsetY = Math.round((height - panelH * uiScale) * 0.5f);

    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        // Paint the dim layer in screen coordinates, then switch to logical UI coordinates.
        g.fill(0, 0, width, height, ApexTheme.get(ModuleRegistry.uiTheme).overlay());
        mouseX = (int) Math.floor(toUiX(mouseX));
        mouseY = (int) Math.floor(toUiY(mouseY));
        pointerX = mouseX;
        pointerY = mouseY;
        theme = ApexTheme.withCustomColors(ApexTheme.get(ModuleRegistry.uiTheme),
                ModuleRegistry.uiPrimaryColor, ModuleRegistry.uiSecondaryColor);
        // Do not call renderBackground or super.render: both can request Minecraft's global blur.
        rows.clear();
        categoryRows.clear();
        g.pose().pushMatrix();
        g.pose().translate(uiOffsetX, uiOffsetY);
        g.pose().scale(uiScale, uiScale);
        long now = System.currentTimeMillis();
        float rgbPhase = (now % 7000L) / 7000.0f;
        float rgbPulse = 0.82f + 0.18f * (0.5f + 0.5f * (float) Math.sin(now / 420.0));

        rounded(g, panelX, panelY, panelX + panelW, panelY + panelH, theme.panel());
        rounded(g, panelX, panelY, panelX + panelW, panelY + 54, theme.header());
        rgbGlowFrame(g, panelX, panelY, panelX + panelW, panelY + 54, rgbPhase, 0.78f * rgbPulse);
        rounded(g, panelX + 13, panelY + 7, panelX + 55, panelY + 47, theme.logoPlate());
        rgbGlowFrame(g, panelX + 13, panelY + 7, panelX + 55, panelY + 47, rgbPhase + 0.09f, 0.62f * rgbPulse);
        g.blit(RenderPipelines.GUI_TEXTURED, APEX_LOGO,
                panelX + 17, panelY + 9, 0.0f, 0.0f, 34, 36, 64, 64);
        g.drawString(font, "APEX", panelX + 63, panelY + 10, theme.text(), false);
        g.drawString(font, "CLIENT  /  0.9.6 ALPHA", panelX + 63, panelY + 28, theme.accent(), false);
        g.drawString(font, "RIGHT SHIFT  ·  CLOSE", panelX + panelW - 160, panelY + 20, theme.muted(), false);

        int sideX = panelX + 16;
        int sideY = panelY + 70;
        int categoryIndex = 0;
        for (ModuleCategory category : VISIBLE_CATEGORIES) {
            boolean activeCategory = category == selected;
            float hover = animateHover("category:" + category.name(),
                    inside(mouseX, mouseY, sideX, sideY, 132, 30));
            int yOffset = (int) Math.round(-hover * 2.0f - animateClick("category:" + category.name()) * 3.0f);
            int drawY = sideY + yOffset;
            int color = activeCategory ? theme.navSelected() : (hover > 0.05f ? theme.navHover() : theme.navIdle());
            rounded(g, sideX, drawY, sideX + 132, drawY + 30, color);
            rgbGlowFrame(g, sideX, drawY, sideX + 132, drawY + 30,
                    rgbPhase + categoryIndex * 0.115f, (activeCategory ? 0.95f : 0.38f + hover * 0.28f) * rgbPulse);
            g.drawString(font, category.title, sideX + 12, drawY + 10,
                    activeCategory ? theme.accentBright() : theme.secondary(), false);
            categoryRows.add(new CategoryRow(category, sideX, drawY, 132, 30));
            sideY += 38;
            categoryIndex++;
        }

        int contentX = panelX + 164;
        int contentY = panelY + 72;
        int contentW = panelX + panelW - 18 - contentX;
        int[] moduleWidths = splitWidths(contentW, 2, 10);
        int index = 0;
        for (Module module : ModuleRegistry.in(selected)) {
            int col = index % 2;
            int row = index / 2;
            int cardW = moduleWidths[col];
            int x = contentX + (col == 0 ? 0 : moduleWidths[0] + 10);
            int y = contentY + row * 62;
            float hover = animateHover("module:" + module.name(), inside(mouseX, mouseY, x, y, cardW, 52));
            int yOffset = (int) Math.round(-hover * 2.0f - animateClick("module:" + module.name()) * 3.0f);
            int drawY = y + yOffset;
            int cardColor = module.enabled() ? theme.cardEnabled() : (hover > 0.05f ? theme.cardHover() : theme.cardIdle());
            rounded(g, x, drawY, x + cardW, drawY + 52, cardColor);
            rgbGlowFrame(g, x, drawY, x + cardW, drawY + 52,
                    rgbPhase + (index * 0.071f), (module.enabled() ? 0.92f : 0.34f + hover * 0.3f) * rgbPulse);
            g.drawString(font, module.name(), x + 12, drawY + 9, theme.text(), false);
            String desc = module.description();
            // Reserve space for the toggle at the right so descriptions never run beneath it.
            int descriptionWidth = Math.max(36, cardW - 84);
            if (font.width(desc) > descriptionWidth) {
                desc = font.plainSubstrByWidth(desc, descriptionWidth - 8) + "…";
            }
            g.drawString(font, desc, x + 12, drawY + 27, theme.secondary(), false);
            rounded(g, x + cardW - 42, drawY + 17, x + cardW - 14, drawY + 34,
                    module.enabled() ? theme.toggleOn() : theme.toggleOff());
            rgbGlowFrame(g, x + cardW - 42, drawY + 17, x + cardW - 14, drawY + 34,
                    rgbPhase + (index * 0.071f) + 0.2f, module.enabled() ? 0.95f : 0.28f);
            g.fill(x + cardW - (module.enabled() ? 24 : 40), drawY + 19,
                    x + cardW - (module.enabled() ? 16 : 32), drawY + 32, theme.toggleKnob());
            rows.add(new Row(module, x, drawY, cardW, 52));
            index++;
        }

        if (selected == ModuleCategory.CUSTOMIZE) {
            renderCustomize(g, contentX, rgbPhase, rgbPulse);
        } else if (selected == ModuleCategory.THEMES) {
            renderThemes(g, contentX, rgbPhase, rgbPulse);
        } else if (selected == ModuleCategory.PERFORMANCE) {
            renderPerformance(g, contentX, rgbPhase, rgbPulse);
        }

        // Draw the main frame last so the animated RGB edge remains visible above the header.
        rgbGlowFrame(g, panelX, panelY, panelX + panelW, panelY + panelH, rgbPhase, 1.0f * rgbPulse);
        drawThemeDecorations(g);
        g.pose().popMatrix();
    }

    private static final String[] HUD_STYLE_NAMES = {"SLEEK", "MINIMAL", "NEON", "COMPACT"};
    private static boolean isPerformanceMonitorEnabled() {
        Module monitor = ModuleRegistry.get("Performance Monitor");
        return monitor != null && monitor.enabled();
    }


    private void renderCustomize(GuiGraphics g, int contentX, float rgbPhase, float rgbPulse) {
        int contentW = panelX + panelW - 18 - contentX;
        int previewY = panelY + 94;
        g.drawString(font, "HUD EDITOR", contentX, panelY + 74, theme.text(), false);
        g.drawString(font, "Edit the in-game HUD. Choose visible widgets in HUD Widgets, then style and place the module panel here.",
                contentX, panelY + 84, theme.muted(), false);

        rounded(g, contentX, previewY, contentX + contentW, previewY + 112, theme.search());
        rgbGlowFrame(g, contentX, previewY, contentX + contentW, previewY + 112, rgbPhase, 0.48f * rgbPulse);
        g.drawString(font, "DRAG THE HUD PREVIEW TO REPOSITION IT", contentX + 14,
                previewY + 8, theme.secondary(), false);

        hudPreviewCanvasX = contentX + 12;
        hudPreviewCanvasY = previewY + 25;
        hudPreviewCanvasW = Math.max(1, contentW - 24);
        hudPreviewCanvasH = 75;
        rounded(g, hudPreviewCanvasX, hudPreviewCanvasY,
                hudPreviewCanvasX + hudPreviewCanvasW, hudPreviewCanvasY + hudPreviewCanvasH, theme.search());
        int gridColor = withAlpha(theme.border(), 46);
        for (int i = 1; i < 5; i++) {
            int gx = hudPreviewCanvasX + hudPreviewCanvasW * i / 5;
            g.fill(gx, hudPreviewCanvasY + 2, gx + 1, hudPreviewCanvasY + hudPreviewCanvasH - 2, gridColor);
        }
        for (int i = 1; i < 3; i++) {
            int gy = hudPreviewCanvasY + hudPreviewCanvasH * i / 3;
            g.fill(hudPreviewCanvasX + 2, gy, hudPreviewCanvasX + hudPreviewCanvasW - 2, gy + 1, gridColor);
        }

        hudPreviewBoxW = Math.min(164, Math.max(72, hudPreviewCanvasW - 4));
        hudPreviewBoxH = 42;
        double normalizedX = Math.max(0.0, Math.min(1.0,
                ModuleRegistry.hudX / (double) Math.max(1, width - 190)));
        double normalizedY = Math.max(0.0, Math.min(1.0,
                ModuleRegistry.hudY / (double) Math.max(1, height - 120)));
        int availablePreviewX = Math.max(0, hudPreviewCanvasW - hudPreviewBoxW);
        int availablePreviewY = Math.max(0, hudPreviewCanvasH - hudPreviewBoxH);
        hudPreviewBoxX = hudPreviewCanvasX + (int) Math.round(normalizedX * availablePreviewX);
        hudPreviewBoxY = hudPreviewCanvasY + (int) Math.round(normalizedY * availablePreviewY);

        int accent = theme.accent();
        rounded(g, hudPreviewBoxX + 1, hudPreviewBoxY + 2,
                hudPreviewBoxX + hudPreviewBoxW + 1, hudPreviewBoxY + hudPreviewBoxH + 2, theme.shadow());
        rounded(g, hudPreviewBoxX, hudPreviewBoxY,
                hudPreviewBoxX + hudPreviewBoxW, hudPreviewBoxY + hudPreviewBoxH, theme.cardIdle());
        g.fill(hudPreviewBoxX, hudPreviewBoxY, hudPreviewBoxX + 3, hudPreviewBoxY + hudPreviewBoxH, accent);
        g.drawString(font, "APEX", hudPreviewBoxX + 9, hudPreviewBoxY + 7, accent, false);
        g.drawString(font, "ACTIVE MODULES", hudPreviewBoxX + 48, hudPreviewBoxY + 7, theme.secondary(), false);
        g.fill(hudPreviewBoxX + 9, hudPreviewBoxY + 25,
                hudPreviewBoxX + Math.max(24, hudPreviewBoxW - 10), hudPreviewBoxY + 27, theme.border());
        g.fill(hudPreviewBoxX + 9, hudPreviewBoxY + 31,
                hudPreviewBoxX + Math.max(24, hudPreviewBoxW - 28), hudPreviewBoxY + 33, accent);
        g.drawString(font, "STYLE: " + HUD_STYLE_NAMES[Math.max(0, Math.min(3, ModuleRegistry.hudStyle))]
                        + "  ·  " + (ModuleRegistry.hudAnimations ? "ANIMATED" : "STATIC"),
                contentX + 14, previewY + 101, theme.muted(), false);

        int controlsY = panelY + 218;
        int buttonGap = 7;
        int[] primaryWidths = splitWidths(contentW, 5, buttonGap);
        int styleX = contentX;
        int animationsX = styleX + primaryWidths[0] + buttonGap;
        int fullbrightX = animationsX + primaryWidths[1] + buttonGap;
        int modulesX = fullbrightX + primaryWidths[2] + buttonGap;
        int monitorX = modulesX + primaryWidths[3] + buttonGap;
        drawSettingButton(g, styleX, controlsY, primaryWidths[0], 30,
                "Style: " + HUD_STYLE_NAMES[Math.max(0, Math.min(3, ModuleRegistry.hudStyle))],
                rgbPhase + 0.04f, rgbPulse);
        drawSettingButton(g, animationsX, controlsY, primaryWidths[1], 30,
                "Animations: " + (ModuleRegistry.hudAnimations ? "ON" : "OFF"),
                rgbPhase + 0.14f, rgbPulse);
        drawSettingButton(g, fullbrightX, controlsY, primaryWidths[2], 30,
                "Brightness: " + String.format(Locale.ROOT, "%.1f×", ModuleRegistry.fullbrightGamma),
                rgbPhase + 0.24f, rgbPulse);
        drawSettingButton(g, modulesX, controlsY, primaryWidths[3], 30,
                "Modules: " + (ModuleRegistry.hudModuleListVisible ? "ON" : "OFF"),
                rgbPhase + 0.34f, rgbPulse);
        drawSettingButton(g, monitorX, controlsY, primaryWidths[4], 30,
                "Monitor: " + (isPerformanceMonitorEnabled() ? "ON" : "OFF"),
                rgbPhase + 0.44f, rgbPulse);

        g.drawString(font, "ACTIVE MODULE LIST", contentX, panelY + 289, theme.text(), false);
        int listOptionsY = panelY + 304;
        int listGap = 6;
        int[] listWidths = splitWidths(contentW, 5, listGap);
        int[] listX = new int[5];
        listX[0] = contentX;
        for (int i = 1; i < listX.length; i++) listX[i] = listX[i - 1] + listWidths[i - 1] + listGap;
        drawSettingButton(g, listX[0], listOptionsY, listWidths[0], 26,
                "Sort: " + (ModuleRegistry.hudModuleSortAlphabetically ? "A-Z" : "Default"), rgbPhase + 0.06f, rgbPulse);
        drawSettingButton(g, listX[1], listOptionsY, listWidths[1], 26,
                "BG: " + (ModuleRegistry.hudModuleBackground ? "ON" : "OFF"), rgbPhase + 0.15f, rgbPulse);
        drawSettingButton(g, listX[2], listOptionsY, listWidths[2], 26,
                "Compact: " + (ModuleRegistry.hudModuleCompact ? "ON" : "OFF"), rgbPhase + 0.24f, rgbPulse);
        drawSettingButton(g, listX[3], listOptionsY, listWidths[3], 26,
                "Max: " + ModuleRegistry.hudModuleMaxEntries, rgbPhase + 0.33f, rgbPulse);
        drawSettingButton(g, listX[4], listOptionsY, listWidths[4], 26,
                "Shadow: " + (ModuleRegistry.hudModuleTextShadow ? "ON" : "OFF"), rgbPhase + 0.42f, rgbPulse);

        int positionY = panelY + 350;
        int quickGap = 6;
        int[] quickWidths = splitWidths(contentW, 4, quickGap);
        int quickX0 = contentX;
        int quickX1 = quickX0 + quickWidths[0] + quickGap;
        int quickX2 = quickX1 + quickWidths[1] + quickGap;
        int quickX3 = quickX2 + quickWidths[2] + quickGap;
        drawSettingButton(g, quickX0, positionY, quickWidths[0], 26, "HUD: " + (ModuleRegistry.hudVisible ? "ON" : "OFF"), rgbPhase + 0.42f, rgbPulse);
        drawSettingButton(g, quickX1, positionY, quickWidths[1], 26, "X: " + ModuleRegistry.hudX, rgbPhase + 0.52f, rgbPulse);
        drawSettingButton(g, quickX2, positionY, quickWidths[2], 26, "Y: " + ModuleRegistry.hudY, rgbPhase + 0.62f, rgbPulse);
        drawSettingButton(g, quickX3, positionY, quickWidths[3], 26,
                "Scale: " + String.format(Locale.ROOT, "%.2f×", ModuleRegistry.hudScale), rgbPhase + 0.72f, rgbPulse);
        int shareY = panelY + 387;
        int shareGap = 8;
        int[] shareWidths = splitWidths(contentW, 2, shareGap);
        int shareW = shareWidths[0];
        drawSettingButton(g, contentX, shareY, shareWidths[0], 26, "COPY HUD SHARE", rgbPhase + 0.20f, rgbPulse);
        drawSettingButton(g, contentX + shareW + shareGap, shareY, shareWidths[1], 26, "IMPORT HUD SHARE", rgbPhase + 0.36f, rgbPulse);
        String status = font.width(hudShareStatus) > contentW ? font.plainSubstrByWidth(hudShareStatus, contentW - 8) + "…" : hudShareStatus;
        g.drawString(font, status, contentX, panelY + 421, theme.muted(), false);
    }

    private void renderThemes(GuiGraphics g, int contentX, float rgbPhase, float rgbPulse) {
        int contentW = panelX + panelW - 18 - contentX;
        g.drawString(font, "APPEARANCE LIBRARY", contentX, panelY + 74, theme.text(), false);
        g.drawString(font, "Thirteen distinct interface treatments. Accent colors remain editable.",
                contentX, panelY + 84, theme.muted(), false);

        int columns = 3, gap = 8, cardH = 48, rowGap = 7;
        int[] widths = splitWidths(contentW, columns, gap);
        int gridY = panelY + 96;
        for (int i = 0; i < ApexTheme.count(); i++) {
            int col = i % columns, row = i / columns;
            int x = contentX;
            for (int c = 0; c < col; c++) x += widths[c] + gap;
            int y = gridY + row * (cardH + rowGap);
            ApexTheme.Palette preview = ApexTheme.get(i);
            boolean active = ModuleRegistry.uiTheme == i;
            float hover = animateHover("theme:" + i, inside(pointerX, pointerY, x, y, widths[col], cardH));
            int radius = ApexTheme.surfaceRadius(i);
            roundedWithRadius(g, x, y + 2, x + widths[col], y + cardH + 2,
                    preview.shadow(), radius);
            roundedWithRadius(g, x, y, x + widths[col], y + cardH,
                    preview.border(), radius);
            roundedWithRadius(g, x + 1, y + 1, x + widths[col] - 1, y + cardH - 1,
                    active ? preview.cardEnabled() : (hover > 0.05f ? preview.cardHover() : preview.cardIdle()),
                    Math.max(1, radius - 1));
            g.renderItem(new ItemStack(ApexTheme.iconItem(i)), x + 8, y + 8);
            g.drawString(font, ApexTheme.name(i), x + 31, y + 8,
                    active ? preview.accentBright() : preview.text(), false);
            String subtitle = ApexTheme.subtitle(i);
            int labelWidth = Math.max(20, widths[col] - 42);
            if (font.width(subtitle) > labelWidth) {
                subtitle = font.plainSubstrByWidth(subtitle, Math.max(1, labelWidth - 8)) + "…";
            }
            g.drawString(font, subtitle, x + 31, y + 25, preview.muted(), false);

            // Four live swatches make each appearance preset identifiable before selection.
            int swatchX = x + 31;
            int swatchY = y + 39;
            int swatchW = 15;
            int swatchGap = 4;
            int[] swatches = {preview.panel(), preview.header(), preview.accent(), preview.accentBright()};
            for (int swatch = 0; swatch < swatches.length; swatch++) {
                int sx = swatchX + swatch * (swatchW + swatchGap);
                roundedWithRadius(g, sx, swatchY, sx + swatchW, swatchY + 5,
                        swatches[swatch], 2);
            }
            if (active) g.fill(x + widths[col] - 13, y + 7, x + widths[col] - 7, y + 13, preview.accentBright());
        }

        int colorGap = 12;
        int[] colorWidths = splitWidths(contentW, 2, colorGap);
        int secondaryX = contentX + colorWidths[0] + colorGap;
        int colorTitleY = panelY + 369;
        g.drawString(font, "PRIMARY ACCENT", contentX, colorTitleY, theme.text(), false);
        g.fill(contentX + 93, colorTitleY - 1, contentX + 105, colorTitleY + 11,
                ModuleRegistry.uiPrimaryColor | 0xFF000000);
        g.drawString(font, "SECONDARY ACCENT", secondaryX, colorTitleY, theme.text(), false);
        g.fill(secondaryX + 111, colorTitleY - 1, secondaryX + 123, colorTitleY + 11,
                ModuleRegistry.uiSecondaryColor | 0xFF000000);
        for (int channel = 0; channel < 3; channel++) {
            drawColorSlider(g, contentX, panelY + 383 + channel * 17,
                    colorWidths[0], ModuleRegistry.uiPrimaryColor, channel, "RGB".charAt(channel));
            drawColorSlider(g, secondaryX, panelY + 383 + channel * 17,
                    colorWidths[1], ModuleRegistry.uiSecondaryColor, channel, "RGB".charAt(channel));
        }
        g.drawString(font, "Drag each channel to fine-tune both accent colors.",
                contentX, panelY + 439, theme.muted(), false);
    }

    private void drawColorSlider(GuiGraphics g, int x, int y, int width,
                                 int color, int channel, char channelName) {
        int shift = 16 - channel * 8;
        int value = (color >>> shift) & 0xFF;
        g.drawString(font, channelName + " " + value, x + 3, y + 3, theme.secondary(), false);
        int trackX = x + 46;
        int trackWidth = Math.max(8, width - 56);
        int filled = Math.round(trackWidth * (value / 255.0f));
        rounded(g, trackX, y + 5, trackX + trackWidth, y + 11, theme.search());
        if (filled > 0) {
            int shade = switch (channel) {
                case 0 -> 0xFFE45E5E;
                case 1 -> 0xFF55C878;
                default -> 0xFF5B9BEE;
            };
            rounded(g, trackX, y + 5, trackX + filled, y + 11, shade);
        }
        int knobX = trackX + filled;
        rounded(g, knobX - 3, y + 2, knobX + 3, y + 14, theme.accentBright());
    }

    private int colorSliderX(int index, int contentX, int contentW) {
        int gap = 12;
        int firstWidth = (contentW - gap) / 2;
        return index < 3 ? contentX : contentX + firstWidth + gap;
    }

    private int colorSliderWidth(int contentW) {
        return (contentW - 12) / 2;
    }

    private int colorSliderY(int index) {
        return panelY + 383 + (index % 3) * 17;
    }

    private void updateColorSlider(int index, double mouseX, int contentX, int contentW) {
        int sliderX = colorSliderX(index, contentX, contentW);
        int sliderWidth = colorSliderWidth(contentW);
        int trackX = sliderX + 46;
        int trackWidth = Math.max(8, sliderWidth - 56);
        int value = (int) Math.round(Math.max(0.0, Math.min(1.0,
                (mouseX - trackX) / trackWidth)) * 255.0);
        int channel = index % 3;
        int shift = 16 - channel * 8;
        if (index < 3) {
            int current = ModuleRegistry.uiPrimaryColor;
            ModuleRegistry.uiPrimaryColor = (current & ~(0xFF << shift)) | (value << shift) | 0xFF000000;
            ModuleRegistry.hudAccentColor = ModuleRegistry.uiPrimaryColor;
        } else {
            int current = ModuleRegistry.uiSecondaryColor;
            ModuleRegistry.uiSecondaryColor = (current & ~(0xFF << shift)) | (value << shift) | 0xFF000000;
        }
    }

    private void renderPerformance(GuiGraphics g, int contentX, float rgbPhase, float rgbPulse) {
        int y = panelY + 270;
        g.drawString(font, "APEX-OWNED PERFORMANCE", contentX, y, theme.text(), false);
        g.drawString(font, "These options reduce Apex HUD overhead only.", contentX, y + 20, theme.muted(), false);
        String telemetry = PerformanceController.hasFrameSamples()
                ? String.format(Locale.ROOT, "Average: %.0f FPS  ·  1%% low: %.0f FPS",
                        PerformanceController.averageFps(), PerformanceController.onePercentLowFps())
                : "Collecting frame-time samples…";
        String stability = PerformanceController.hasFrameSamples()
                ? String.format(Locale.ROOT, "Worst frame: %.1f ms  ·  Stutters in last minute: %d",
                        PerformanceController.worstFrameMillis(), PerformanceController.stuttersLastMinute())
                : "Stutter tracking starts after a few frame samples.";
        g.drawString(font, telemetry, contentX, y + 55, theme.secondary(), false);
        g.drawString(font, stability, contentX, y + 73, theme.secondary(), false);
        g.drawString(font, "Adaptive Workload adjusts HUD animation cadence using recent frame pacing.", contentX, y + 105, theme.muted(), false);
        g.drawString(font, "Low-Impact Rendering caps Apex HUD animation updates to reduce overlay work.", contentX, y + 123, theme.muted(), false);
        g.drawString(font, "HUD Animation Throttling limits transition updates to 30 Hz.", contentX, y + 141, theme.muted(), false);
        g.drawString(font, "No game ticks, movement, combat, or other mods are modified.", contentX, y + 168, theme.muted(), false);
    }

    private static int nextValue(int[] values, int current) {
        // HUD dragging can produce coordinates between the quick-step values.
        // Advance to the next larger stop instead of unexpectedly jumping to the first.
        for (int value : values) if (value > current) return value;
        return values[0];
    }

    private static float nextFloatValue(float[] values, float current) {
        for (float value : values) if (value > current + 0.001f) return value;
        return values[0];
    }

    private String settingKey(int x, int y) { return "setting:" + x + ":" + y; }

    private void drawSettingButton(GuiGraphics g, int x, int y, int w, int h,
                                   String label, float rgbPhase, float rgbPulse) {
        String key = settingKey(x, y);
        float hover = animateHover(key, inside(pointerX, pointerY, x, y, w, h));
        float click = animateClick(key);
        int drawY = y;
        rounded(g, x, drawY + 2, x + w, drawY + h + 2, theme.shadow());
        rounded(g, x, drawY, x + w, drawY + h,
                hover > 0.05f ? theme.navHover() : theme.navIdle());
        rgbGlowFrame(g, x, drawY, x + w, drawY + h,
                rgbPhase, (0.48f + hover * 0.24f + Math.max(0.0f, click) * 0.08f) * rgbPulse);
        int labelWidth = Math.max(1, w - 18);
        String clipped = label;
        if (font.width(clipped) > labelWidth) {
            String ellipsis = "…";
            int textBudget = Math.max(1, labelWidth - font.width(ellipsis));
            clipped = font.plainSubstrByWidth(label, textBudget) + ellipsis;
        }
        g.drawString(font, clipped, x + 9, drawY + Math.max(5, (h - 9) / 2), theme.text(), false);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = toUiX(event.x());
        double mouseY = toUiY(event.y());
        pointerX = mouseX;
        pointerY = mouseY;
        if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return super.mouseClicked(event, doubleClick);
        }

        for (CategoryRow row : categoryRows) {
            if (inside(mouseX, mouseY, row.x, row.y, row.w, row.h)) {
                selected = row.category;
                triggerClick("category:" + row.category.name());
                return true;
            }
        }

        for (Row row : rows) {
            if (inside(mouseX, mouseY, row.x, row.y, row.w, row.h)) {
                row.module.toggle();
                triggerClick("module:" + row.module.name());
                ClientConfig.save();
                return true;
            }
        }

        int contentX = panelX + 164;
        int contentW = panelX + panelW - 18 - contentX;

        if (selected == ModuleCategory.THEMES) {
            int columns = 3, gap = 8, cardH = 48, rowGap = 7;
            int[] widths = splitWidths(contentW, columns, gap);
            int gridY = panelY + 96;
            for (int i = 0; i < ApexTheme.count(); i++) {
                int col = i % columns, row = i / columns;
                int x = contentX;
                for (int c = 0; c < col; c++) x += widths[c] + gap;
                int y = gridY + row * (cardH + rowGap);
                if (inside(mouseX, mouseY, x, y, widths[col], cardH)) {
                    triggerClick("theme:" + i);
                    ModuleRegistry.uiTheme = i;
                    ModuleRegistry.uiPrimaryColor = ApexTheme.get(i).accent();
                    ModuleRegistry.uiSecondaryColor = ApexTheme.get(i).accentBright();
                    ModuleRegistry.hudAccentColor = ModuleRegistry.uiPrimaryColor;
                    ClientConfig.save();
                    return true;
                }
            }
            for (int slider = 0; slider < 6; slider++) {
                int sliderX = colorSliderX(slider, contentX, contentW);
                int sliderY = colorSliderY(slider);
                int sliderW = colorSliderWidth(contentW);
                if (inside(mouseX, mouseY, sliderX, sliderY, sliderW, 16)) {
                    draggingColorSlider = slider;
                    updateColorSlider(slider, mouseX, contentX, contentW);
                    triggerClick("color:" + slider);
                    return true;
                }
            }
            return true;
        }

        if (selected == ModuleCategory.CUSTOMIZE) {
            if (inside(mouseX, mouseY, hudPreviewBoxX, hudPreviewBoxY,
                    hudPreviewBoxW, hudPreviewBoxH)) {
                draggingHudPreview = true;
                hudDragPointerX = mouseX;
                hudDragPointerY = mouseY;
                hudDragOffsetX = (int) Math.round(mouseX - hudPreviewBoxX);
                hudDragOffsetY = (int) Math.round(mouseY - hudPreviewBoxY);
                return true;
            }

            int controlsY = panelY + 218;
            int buttonGap = 7;
            int[] primaryWidths = splitWidths(contentW, 5, buttonGap);
            int styleX = contentX;
            int animationsX = styleX + primaryWidths[0] + buttonGap;
            int fullbrightX = animationsX + primaryWidths[1] + buttonGap;
            int modulesX = fullbrightX + primaryWidths[2] + buttonGap;
            int monitorX = modulesX + primaryWidths[3] + buttonGap;
            if (inside(mouseX, mouseY, styleX, controlsY, primaryWidths[0], 30)) {
                ModuleRegistry.hudStyle = (ModuleRegistry.hudStyle + 1) % HUD_STYLE_NAMES.length;
            } else if (inside(mouseX, mouseY, animationsX, controlsY, primaryWidths[1], 30)) {
                ModuleRegistry.hudAnimations = !ModuleRegistry.hudAnimations;
            } else if (inside(mouseX, mouseY, fullbrightX, controlsY, primaryWidths[2], 30)) {
                double[] levels = {8.0, 10.0, 12.5, 15.0};
                int current = 0;
                for (int i = 0; i < levels.length; i++) {
                    if (Math.abs(levels[i] - ModuleRegistry.fullbrightGamma) < 0.01) current = i;
                }
                ModuleRegistry.fullbrightGamma = levels[(current + 1) % levels.length];
            } else if (inside(mouseX, mouseY, modulesX, controlsY, primaryWidths[3], 30)) {
                ModuleRegistry.hudModuleListVisible = !ModuleRegistry.hudModuleListVisible;
            } else if (inside(mouseX, mouseY, monitorX, controlsY, primaryWidths[4], 30)) {
                Module monitor = ModuleRegistry.get("Performance Monitor");
                if (monitor != null) monitor.setEnabled(!monitor.enabled());
            } else {
                int listOptionsY = panelY + 304;
                int listGap = 6;
                int[] listWidths = splitWidths(contentW, 5, listGap);
                int[] listX = new int[5];
                listX[0] = contentX;
                for (int i = 1; i < listX.length; i++) listX[i] = listX[i - 1] + listWidths[i - 1] + listGap;
                boolean listOptionHandled = true;
                if (inside(mouseX, mouseY, listX[0], listOptionsY, listWidths[0], 26)) {
                    ModuleRegistry.hudModuleSortAlphabetically = !ModuleRegistry.hudModuleSortAlphabetically;
                } else if (inside(mouseX, mouseY, listX[1], listOptionsY, listWidths[1], 26)) {
                    ModuleRegistry.hudModuleBackground = !ModuleRegistry.hudModuleBackground;
                } else if (inside(mouseX, mouseY, listX[2], listOptionsY, listWidths[2], 26)) {
                    ModuleRegistry.hudModuleCompact = !ModuleRegistry.hudModuleCompact;
                } else if (inside(mouseX, mouseY, listX[3], listOptionsY, listWidths[3], 26)) {
                    ModuleRegistry.hudModuleMaxEntries = ModuleRegistry.hudModuleMaxEntries >= 10
                            ? 1 : ModuleRegistry.hudModuleMaxEntries + 1;
                } else if (inside(mouseX, mouseY, listX[4], listOptionsY, listWidths[4], 26)) {
                    ModuleRegistry.hudModuleTextShadow = !ModuleRegistry.hudModuleTextShadow;
                } else {
                    listOptionHandled = false;
                }

                if (!listOptionHandled) {
                    int positionY = panelY + 350, quickGap = 6;
                    int[] quickWidths = splitWidths(contentW, 4, quickGap);
                    int quickX0 = contentX;
                    int quickX1 = quickX0 + quickWidths[0] + quickGap;
                    int quickX2 = quickX1 + quickWidths[1] + quickGap;
                    int quickX3 = quickX2 + quickWidths[2] + quickGap;
                    if (inside(mouseX, mouseY, quickX0, positionY, quickWidths[0], 26)) {
                        ModuleRegistry.hudVisible = !ModuleRegistry.hudVisible;
                    } else if (inside(mouseX, mouseY, quickX1, positionY, quickWidths[1], 26)) {
                        ModuleRegistry.hudX = nextValue(new int[]{8, 12, 20, 28, 40, 56, 72}, ModuleRegistry.hudX);
                    } else if (inside(mouseX, mouseY, quickX2, positionY, quickWidths[2], 26)) {
                        ModuleRegistry.hudY = nextValue(new int[]{8, 12, 20, 28, 40, 56, 72}, ModuleRegistry.hudY);
                    } else if (inside(mouseX, mouseY, quickX3, positionY, quickWidths[3], 26)) {
                        ModuleRegistry.hudScale = nextFloatValue(
                                new float[]{0.60f, 0.75f, 0.85f, 1.0f, 1.10f, 1.20f, 1.35f, 1.50f},
                                ModuleRegistry.hudScale);
                    } else {
                        int shareY = panelY + 387, shareGap = 8;
                        int[] shareWidths = splitWidths(contentW, 2, shareGap);
                        if (inside(mouseX, mouseY, contentX, shareY, shareWidths[0], 26)) {
                            hudShareStatus = HudShareManager.copyAndSaveShare();
                        } else if (inside(mouseX, mouseY,
                                contentX + shareWidths[0] + shareGap, shareY, shareWidths[1], 26)) {
                            hudShareStatus = HudShareManager.importFromClipboardOrNewestFile();
                        } else {
                            return super.mouseClicked(event, doubleClick);
                        }
                    }
                }
            }
            ClientConfig.save();
            return true;
        }

        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (draggingColorSlider >= 0 && selected == ModuleCategory.THEMES) {
            pointerX += dragX / uiScale;
            pointerY += dragY / uiScale;
            updateColorSlider(draggingColorSlider, pointerX, panelX + 164,
                    panelX + panelW - 18 - (panelX + 164));
            return true;
        }
        if (draggingHudPreview && selected == ModuleCategory.CUSTOMIZE) {
            hudDragPointerX += dragX / uiScale;
            hudDragPointerY += dragY / uiScale;
            int maxPreviewX = Math.max(hudPreviewCanvasX,
                    hudPreviewCanvasX + hudPreviewCanvasW - hudPreviewBoxW);
            int maxPreviewY = Math.max(hudPreviewCanvasY,
                    hudPreviewCanvasY + hudPreviewCanvasH - hudPreviewBoxH);
            int previewX = Math.max(hudPreviewCanvasX, Math.min(maxPreviewX,
                    (int) Math.round(hudDragPointerX - hudDragOffsetX)));
            int previewY = Math.max(hudPreviewCanvasY, Math.min(maxPreviewY,
                    (int) Math.round(hudDragPointerY - hudDragOffsetY)));
            int travelX = Math.max(1, hudPreviewCanvasW - hudPreviewBoxW);
            int travelY = Math.max(1, hudPreviewCanvasH - hudPreviewBoxH);
            ModuleRegistry.hudX = (int) Math.round(
                    (previewX - hudPreviewCanvasX) / (double) travelX * Math.max(0, width - 190));
            ModuleRegistry.hudY = (int) Math.round(
                    (previewY - hudPreviewCanvasY) / (double) travelY * Math.max(0, height - 120));
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (draggingColorSlider >= 0) {
            draggingColorSlider = -1;
            ClientConfig.save();
            return true;
        }
        if (draggingHudPreview) {
            draggingHudPreview = false;
            ClientConfig.save();
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public void onClose() {
        ClientConfig.save();
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() { return false; }

    private double toUiX(double screenX) {
        return (screenX - uiOffsetX) / Math.max(0.001f, uiScale);
    }

    private double toUiY(double screenY) {
        return (screenY - uiOffsetY) / Math.max(0.001f, uiScale);
    }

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

    /** Keeps one consistent frame style and lets the active theme supply its colors. */
    private void rgbGlowFrame(GuiGraphics g, int x1, int y1, int x2, int y2,
                               float phase, float strength) {
        if (x2 <= x1 || y2 <= y1 || strength <= 0.0f) return;
        float level = Math.max(0.0f, Math.min(1.0f, strength));
        int style = ApexTheme.borderStyle(ModuleRegistry.uiTheme);
        if (style == 3) {
            drawThemeBorder(g, x1, y1, x2, y2, 1, withAlpha(theme.border(), Math.round(82 + 35 * level)));
            return;
        }
        if (style == 2) {
            drawThemeBorder(g, x1, y1, x2, y2, 1, withAlpha(theme.border(), Math.round(150 + 75 * level)));
            if (x2 - x1 > 20 && y2 - y1 > 14) {
                drawThemeBorder(g, x1 + 1, y1 + 1, x2 - 1, y2 - 1, 1, withAlpha(theme.accentBright(), 42));
            }
            return;
        }
        float pulse = style == 1 ? 0.92f + 0.08f * (float) Math.sin(phase * Math.PI * 2.0) : 1.0f;
        int baseAlpha = style == 1 ? 72 : 46;
        drawThemeBorder(g, x1, y1, x2, y2, 1,
                withAlpha(theme.accent(), Math.round(baseAlpha + (style == 1 ? 150 : 64) * level * pulse)));
        if (x2 - x1 > 20 && y2 - y1 > 14 && level > 0.35f) {
            drawThemeBorder(g, x1 + 2, y1 + 2, x2 - 2, y2 - 2, 1,
                    withAlpha(theme.accentBright(), Math.round(style == 1 ? 12 + 36 * level * pulse : 20 + 26 * level)));
        }
    }

    private void drawThemeBorder(GuiGraphics g, int x1, int y1, int x2, int y2,
                                 int thickness, int color) {
        if ((color >>> 24) == 0 || x2 <= x1 || y2 <= y1 || thickness <= 0) return;
        int width = x2 - x1;
        int height = y2 - y1;
        thickness = Math.min(thickness, Math.min(width, height) / 2);
        if (thickness <= 0) return;

        int radius = Math.min(ApexTheme.surfaceRadius(ModuleRegistry.uiTheme), Math.min(width, height) / 2);
        int innerWidth = width - thickness * 2;
        int innerHeight = height - thickness * 2;
        int innerRadius = Math.max(0, radius - thickness);
        for (int row = 0; row < height; row++) {
            int outerInset = roundedInset(radius, row, height);
            int innerRow = row - thickness;
            if (innerWidth <= 0 || innerHeight <= 0 || innerRow < 0 || innerRow >= innerHeight) {
                g.fill(x1 + outerInset, y1 + row, x2 - outerInset, y1 + row + 1, color);
                continue;
            }

            int innerInset = thickness + roundedInset(innerRadius, innerRow, innerHeight);
            int leftStart = outerInset;
            int leftEnd = Math.min(width, Math.max(outerInset, innerInset));
            int rightStart = Math.max(0, Math.min(width - outerInset, width - innerInset));
            int rightEnd = width - outerInset;
            if (leftEnd > leftStart) g.fill(x1 + leftStart, y1 + row, x1 + leftEnd, y1 + row + 1, color);
            if (rightEnd > rightStart) g.fill(x1 + rightStart, y1 + row, x1 + rightEnd, y1 + row + 1, color);
        }
    }

    private static int[][] createRoundCornerInsets() {
        int[][] insets = new int[16][16];
        for (int radius = 1; radius < insets.length; radius++) {
            for (int edge = 0; edge < radius; edge++) {
                double dy = radius - edge - 0.5;
                double dx = Math.sqrt(Math.max(0.0, radius * radius - dy * dy));
                insets[radius][edge] = Math.max(0, radius - (int) Math.floor(dx));
            }
        }
        return insets;
    }

    private static int roundedInset(int radius, int row, int height) {
        if (radius <= 0 || height <= 0) return 0;
        int safeRadius = Math.min(15, radius);
        int edge = Math.min(row, height - 1 - row);
        return edge >= safeRadius ? 0 : ROUND_CORNER_INSETS[safeRadius][edge];
    }

    private static int[] splitWidths(int totalWidth, int columns, int gap) {
        int count = Math.max(1, columns);
        int available = Math.max(count, totalWidth - gap * (count - 1));
        int base = available / count;
        int remainder = available % count;
        int[] widths = new int[count];
        for (int i = 0; i < count; i++) widths[i] = base + (i < remainder ? 1 : 0);
        return widths;
    }

    private static int withAlpha(int color, int alpha) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (color & 0x00FFFFFF);
    }

    /** Minecraft item icons frame the UI and change with the selected theme. */
    private void drawThemeDecorations(GuiGraphics g) {
        int id = ModuleRegistry.uiTheme;
        // Float the item ornaments just beyond the frame. The logical canvas keeps
        // a 12px screen margin, so these remain fully visible without covering controls.
        int topY = panelY - 7;
        int bottomY = panelY + panelH - 9;
        int sideY = panelY + panelH / 2 - 8;
        int count = id == ApexTheme.KAWAII ? 4 : 2;
        for (int i = 0; i < count; i++) {
            int x = panelX + panelW * (i + 1) / (count + 1) - 8;
            g.renderItem(new ItemStack(ApexTheme.ornamentItem(id, i)), x, topY);
            g.renderItem(new ItemStack(ApexTheme.ornamentItem(id, i + count)), x, bottomY);
        }
        g.renderItem(new ItemStack(ApexTheme.ornamentItem(id, count * 2)), panelX - 8, sideY);
        g.renderItem(new ItemStack(ApexTheme.ornamentItem(id, count * 2 + 1)), panelX + panelW - 8, sideY);
    }

    private void rounded(GuiGraphics g, int x1, int y1, int x2, int y2, int color) {
        roundedWithRadius(g, x1, y1, x2, y2, color,
                ApexTheme.surfaceRadius(ModuleRegistry.uiTheme));
    }

    private static void roundedWithRadius(GuiGraphics g, int x1, int y1,
                                          int x2, int y2, int color, int requestedRadius) {
        int width = x2 - x1;
        int height = y2 - y1;
        if (width <= 0 || height <= 0) return;
        int radius = Math.min(Math.max(0, requestedRadius), Math.min(width / 2, height / 2));
        if (radius <= 1) {
            g.fill(x1, y1, x2, y2, color);
            return;
        }
        g.fill(x1, y1 + radius, x2, y2 - radius, color);
        for (int row = 0; row < radius; row++) {
            int inset = ROUND_CORNER_INSETS[radius][row];
            g.fill(x1 + inset, y1 + row, x2 - inset, y1 + row + 1, color);
            g.fill(x1 + inset, y2 - row - 1, x2 - inset, y2 - row, color);
        }
    }
}
