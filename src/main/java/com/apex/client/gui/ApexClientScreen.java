package com.apex.client.gui;

import com.apex.client.config.ClientConfig;
import com.apex.client.hud.HudShareManager;
import com.apex.client.performance.PerformanceController;
import com.apex.client.module.Module;
import com.apex.client.module.ModuleCategory;
import com.apex.client.module.ModuleRegistry;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class ApexClientScreen extends Screen {
    private static final List<ModuleCategory> VISIBLE_CATEGORIES = List.of(
            ModuleCategory.VISUALS, ModuleCategory.CUSTOMIZE, ModuleCategory.PERFORMANCE);
    private static final int BLOCK_COLUMNS = 3;
    private static final int BLOCK_ITEM_HEIGHT = 31;
    private static final int BLOCK_ROW_STEP = 38;
    private static final Identifier APEX_LOGO = Identifier.fromNamespaceAndPath("apex", "textures/gui/apex_logo.png");

    private ModuleCategory selected = ModuleCategory.VISUALS;
    private final List<Row> rows = new ArrayList<>();
    private final List<CategoryRow> categoryRows = new ArrayList<>();
    private final List<BlockRow> blockRows = new ArrayList<>();
    private final Map<String, Float> hoverAmounts = new HashMap<>();
    private final Map<String, Float> clickAmounts = new HashMap<>();
    private List<String> blockCatalog = List.of();
    private List<String> filteredBlockCache = List.of();
    private String lastFilteredQuery;
    private String blockSearch = "";
    private boolean blockSearchFocused;
    private int blockPage;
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

    private record Row(Module module, int x, int y, int w, int h) {}
    private record CategoryRow(ModuleCategory category, int x, int y, int w, int h) {}
    private record BlockRow(String id, int x, int y, int w, int h) {}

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
        // Paint the dim layer in screen coordinates, then switch to logical UI coordinates.
        g.fill(0, 0, width, height, ApexTheme.get(ModuleRegistry.uiTheme).overlay());
        mouseX = (int) Math.floor(toUiX(mouseX));
        mouseY = (int) Math.floor(toUiY(mouseY));
        pointerX = mouseX;
        pointerY = mouseY;
        theme = ApexTheme.get(ModuleRegistry.uiTheme);
        // Do not call renderBackground or super.render: both can request Minecraft's global blur.
        rows.clear();
        categoryRows.clear();
        blockRows.clear();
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
        g.drawString(font, "CLIENT  /  0.9.3 ALPHA", panelX + 63, panelY + 28, theme.accent(), false);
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

        if (selected == ModuleCategory.BLOCKS) {
            renderBlockPicker(g, contentX, rgbPhase, rgbPulse);
        } else if (selected == ModuleCategory.CUSTOMIZE) {
            renderCustomize(g, contentX, rgbPhase, rgbPulse);
        } else if (selected == ModuleCategory.COMBAT) {
            renderCombatTuning(g, contentX, rgbPhase, rgbPulse);
        } else if (selected == ModuleCategory.MOVEMENT) {
            renderMovementTuning(g, contentX, rgbPhase, rgbPulse);
        } else if (selected == ModuleCategory.PERFORMANCE) {
            renderPerformance(g, contentX, rgbPhase, rgbPulse);
        }

        // Draw the main frame last so the animated RGB edge remains visible above the header.
        rgbGlowFrame(g, panelX, panelY, panelX + panelW, panelY + panelH, rgbPhase, 1.0f * rgbPulse);
        drawThemeDecorations(g);
        g.pose().popMatrix();
    }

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
        int contentW = panelX + panelW - 18 - contentX;
        int settingsY = panelY + 126;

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

        int searchY = panelY + 154;
        rounded(g, contentX, searchY, contentX + contentW, searchY + 28,
                blockSearchFocused ? theme.searchFocus() : theme.search());
        rgbGlowFrame(g, contentX, searchY, contentX + contentW, searchY + 28,
                rgbPhase + 0.31f, blockSearchFocused ? 0.95f * rgbPulse : 0.42f * rgbPulse);
        String searchLabel = blockSearch.isEmpty() ? "Search every registered block..." : blockSearch;
        int searchColor = blockSearch.isEmpty() ? theme.muted() : theme.text();
        String clippedSearch = font.width(searchLabel) > contentW - 46
                ? font.plainSubstrByWidth(searchLabel, contentW - 52) + "…" : searchLabel;
        g.drawString(font, clippedSearch, contentX + 10, searchY + 10, searchColor, false);
        g.drawString(font, "×", contentX + contentW - 20, searchY + 9, theme.secondary(), false);

        List<String> filtered = filteredBlockIds();
        int selectedCount = (int) blockCatalog.stream().filter(ModuleRegistry.selectedBlocks::contains).count();
        String status = filtered.size() + " shown / " + blockCatalog.size() + " blocks    ·    "
                + selectedCount + " selected    ·    " + ModuleRegistry.blockEspRange + " block range";
        g.drawString(font, status, contentX, searchY + 37, theme.secondary(), false);
        g.drawString(font, "Block lines also require Tracers enabled in the Visuals tab · loaded chunks only",
                contentX, searchY + 50, theme.muted(), false);

        int listY = panelY + 215;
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
            rounded(g, x, drawY + 2, x + itemW, drawY + BLOCK_ITEM_HEIGHT + 2, theme.shadow());
            rounded(g, x, drawY, x + itemW, drawY + BLOCK_ITEM_HEIGHT,
                    active ? theme.cardEnabled() : (hover > 0.05f ? theme.cardHover() : theme.cardIdle()));
            rgbGlowFrame(g, x, drawY, x + itemW, drawY + BLOCK_ITEM_HEIGHT,
                    rgbPhase + local * 0.027f, (active ? 0.86f : 0.24f + hover * 0.25f) * rgbPulse);

            String label = (active ? "✓ " : "· ") + displayBlockName(id);
            if (font.width(label) > itemW - 18) label = font.plainSubstrByWidth(label, itemW - 26) + "…";
            g.drawString(font, label, x + 9, drawY + 11, active ? theme.accentBright() : theme.secondary(), false);
            blockRows.add(new BlockRow(id, x, drawY, itemW, BLOCK_ITEM_HEIGHT));
        }

        if (filtered.isEmpty()) {
            g.drawString(font, "No blocks match that search.", contentX + 8, listY + 18, theme.accentBright(), false);
        }

        int pageCount = Math.max(1, (filtered.size() + pageSize - 1) / pageSize);
        int footerY = panelY + panelH - 29;
        int buttonW = 64;
        drawPagerButton(g, contentX, footerY, buttonW, "PREV", blockPage > 0,
                rgbPhase + 0.08f, rgbPulse);
        String pageLabel = "PAGE " + (blockPage + 1) + " / " + pageCount;
        int pageLabelX = contentX + (contentW - font.width(pageLabel)) / 2;
        g.drawString(font, pageLabel, pageLabelX, footerY + 8, theme.secondary(), false);
        drawPagerButton(g, contentX + contentW - buttonW, footerY, buttonW, "NEXT",
                blockPage + 1 < pageCount, rgbPhase + 0.46f, rgbPulse);
        g.drawString(font, "Scroll over the list or use the arrows to change pages",
                contentX, footerY - 15, theme.muted(), false);
    }

    private static final String[] HUD_STYLE_NAMES = {"SLEEK", "MINIMAL", "NEON", "COMPACT"};
    private static final int[][] TRIGGER_DELAY_PRESETS = {
            {1, 1}, {2, 2}, {3, 3}, {1, 3}, {2, 4}, {3, 5}
    };

    private void renderCustomize(GuiGraphics g, int contentX, float rgbPhase, float rgbPulse) {
        int contentW = panelX + panelW - 18 - contentX;
        int previewY = panelY + 94;
        g.drawString(font, "HUD CUSTOMIZATION", contentX, panelY + 74, theme.text(), false);
        g.drawString(font, "Choose one visual theme; the interface layout stays the same.",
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
        int buttonGap = 8;
        int[] primaryWidths = splitWidths(contentW, 4, buttonGap);
        int styleX = contentX;
        int animationsX = styleX + primaryWidths[0] + buttonGap;
        int fullbrightX = animationsX + primaryWidths[1] + buttonGap;
        int modulesX = fullbrightX + primaryWidths[2] + buttonGap;
        drawSettingButton(g, styleX, controlsY, primaryWidths[0], 30,
                "Style: " + HUD_STYLE_NAMES[Math.max(0, Math.min(3, ModuleRegistry.hudStyle))],
                rgbPhase + 0.04f, rgbPulse);
        drawSettingButton(g, animationsX, controlsY, primaryWidths[1], 30,
                "Animations: " + (ModuleRegistry.hudAnimations ? "ON" : "OFF"),
                rgbPhase + 0.18f, rgbPulse);
        drawSettingButton(g, fullbrightX, controlsY, primaryWidths[2], 30,
                "Fullbright: " + String.format(Locale.ROOT, "%.1f×", ModuleRegistry.fullbrightGamma),
                rgbPhase + 0.32f, rgbPulse);
        drawSettingButton(g, modulesX, controlsY, primaryWidths[3], 30,
                "Modules: " + (ModuleRegistry.hudModuleListVisible ? "ON" : "OFF"),
                rgbPhase + 0.46f, rgbPulse);

        g.drawString(font, "UI THEME", contentX, controlsY + 45, theme.text(), false);
        int themeY = controlsY + 61;
        int themeGap = 8;
        int[] themeCardWidths = splitWidths(contentW, ApexTheme.count(), themeGap);
        for (int i = 0; i < ApexTheme.count(); i++) {
            int themeCardW = themeCardWidths[i];
            int cardX = contentX;
            for (int previous = 0; previous < i; previous++) cardX += themeCardWidths[previous] + themeGap;
            boolean selectedTheme = ModuleRegistry.uiTheme == i;
            rounded(g, cardX, themeY + 2, cardX + themeCardW, themeY + 54, theme.shadow());
            rounded(g, cardX, themeY, cardX + themeCardW, themeY + 52,
                    selectedTheme ? theme.cardEnabled() : theme.cardIdle());
            rgbGlowFrame(g, cardX, themeY, cardX + themeCardW, themeY + 52,
                    rgbPhase + i * 0.13f, selectedTheme ? 0.92f * rgbPulse : 0.25f * rgbPulse);
            g.renderItem(new ItemStack(ApexTheme.iconItem(i)), cardX + 7, themeY + 8);
            g.drawString(font, ApexTheme.name(i), cardX + 29, themeY + 9,
                    selectedTheme ? theme.accentBright() : theme.text(), false);
            String subtitle = ApexTheme.subtitle(i);
            int subtitleWidth = Math.max(24, themeCardW - 37);
            if (font.width(subtitle) > subtitleWidth) {
                subtitle = font.plainSubstrByWidth(subtitle, subtitleWidth - 6) + "…";
            }
            g.drawString(font, subtitle, cardX + 29, themeY + 26, theme.muted(), false);
            if (selectedTheme) {
                g.fill(cardX + 29, themeY + 42,
                        cardX + 29 + Math.min(42, themeCardW - 38), themeY + 44, theme.accent());
            }
        }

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

    private void renderCombatTuning(GuiGraphics g, int contentX, float rgbPhase, float rgbPulse) {
        int contentW = panelX + panelW - 18 - contentX;
        int settingsY = panelY + 270;
        String delayLabel = ModuleRegistry.triggerDelayMin == ModuleRegistry.triggerDelayMax
                ? "TriggerBot test interval: " + ModuleRegistry.triggerDelayMin + " tick(s)"
                : "TriggerBot test interval: " + ModuleRegistry.triggerDelayMin + "–"
                    + ModuleRegistry.triggerDelayMax + " ticks";
        drawSettingButton(g, contentX, settingsY, contentW, 26, delayLabel + "  ·  click to cycle", rgbPhase + 0.42f, rgbPulse);
        int aimY = panelY + 310;
        drawSettingButton(g, contentX, aimY, contentW, 26,
                "Aim Assist smoothing: " + String.format(Locale.ROOT, "%.3f", ModuleRegistry.aimAssistStrength) + "  ·  click to cycle",
                rgbPhase + 0.56f, rgbPulse);
        g.drawString(font, "TriggerBot uses line-of-sight and attack cooldown checks.", contentX, aimY + 35, theme.muted(), false);
    }

    private void renderPerformance(GuiGraphics g, int contentX, float rgbPhase, float rgbPulse) {
        int contentW = panelX + panelW - 18 - contentX;
        int y = panelY + 270;
        drawSettingButton(g, contentX, y, contentW, 26, "Scan budget: " + ModuleRegistry.blockScanSectionsPerTick + " sections / tick", rgbPhase + 0.08f, rgbPulse);
        drawSettingButton(g, contentX, y + 36, contentW, 26, "Block overlay cap: " + ModuleRegistry.blockTargetCap, rgbPhase + 0.20f, rgbPulse);
        drawSettingButton(g, contentX, y + 72, contentW, 26, "Block tracer cap: " + ModuleRegistry.blockTracerCap, rgbPhase + 0.32f, rgbPulse);
        drawSettingButton(g, contentX, y + 108, contentW, 26, "Entity overlay range: " + ModuleRegistry.renderDistance, rgbPhase + 0.44f, rgbPulse);
        String telemetry = PerformanceController.hasFrameSamples()
                ? String.format(Locale.ROOT, "Average: %.0f FPS  ·  1%% low: %.0f FPS",
                        PerformanceController.averageFps(), PerformanceController.onePercentLowFps())
                : "Collecting frame-time samples…";
        String stability = PerformanceController.hasFrameSamples()
                ? String.format(Locale.ROOT, "Worst frame: %.1f ms  ·  Stutters in last minute: %d",
                        PerformanceController.worstFrameMillis(), PerformanceController.stuttersLastMinute())
                : "Stutter tracking starts after a few frame samples.";
        g.drawString(font, telemetry, contentX, y + 151, theme.secondary(), false);
        g.drawString(font, stability, contentX, y + 166, theme.secondary(), false);
        g.drawString(font, "Adaptive Workload also considers low-percentile frame pacing.", contentX, y + 181, theme.muted(), false);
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

    private void drawPagerButton(GuiGraphics g, int x, int y, int w, String label,
                                 boolean enabled, float rgbPhase, float rgbPulse) {
        String key = "pager:" + x + ":" + y;
        float hover = animateHover(key, enabled && inside(pointerX, pointerY, x, y, w, 20));
        float click = animateClick(key);
        int drawY = y;
        rounded(g, x, drawY + 2, x + w, drawY + 22, theme.shadow());
        rounded(g, x, drawY, x + w, drawY + 20,
                enabled ? (hover > 0.05f ? theme.navHover() : theme.navSelected()) : theme.navIdle());
        rgbGlowFrame(g, x, drawY, x + w, drawY + 20, rgbPhase,
                enabled ? (0.58f + hover * 0.22f + Math.max(0.0f, click) * 0.08f) * rgbPulse : 0.16f);
        int textColor = enabled ? theme.text() : theme.muted();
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
        if (panelH >= 440) return 5;
        if (panelH >= 410) return 4;
        return 3;
    }

    private int blockPageSize() { return BLOCK_COLUMNS * blockRowsPerPage(); }

    private void clampBlockPage() {
        int total = filteredBlockIds().size();
        int maxPage = Math.max(0, (total - 1) / blockPageSize());
        blockPage = Math.max(0, Math.min(blockPage, maxPage));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = toUiX(event.x());
        double mouseY = toUiY(event.y());
        if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return super.mouseClicked(event, doubleClick);
        }

        for (CategoryRow row : categoryRows) {
            if (inside(mouseX, mouseY, row.x, row.y, row.w, row.h)) {
                selected = row.category;
                blockSearchFocused = false;
                triggerClick("category:" + row.category.name());
                return true;
            }
        }
        if (selected == ModuleCategory.BLOCKS) {
            int searchX = panelX + 164;
            int searchY = panelY + 154;
            int searchW = panelX + panelW - 18 - searchX;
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

        if (selected == ModuleCategory.BLOCKS) {
            int contentX = panelX + 164;
            int contentW = panelX + panelW - 18 - contentX;
            int settingsY = panelY + 126;
            int searchY = panelY + 154;
            int footerY = panelY + panelH - 29;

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
            if (inside(mouseX, mouseY, colorX, settingsY, widths[0], 24)) {
                triggerClick(settingKey(colorX, settingsY));
                ModuleRegistry.blockEspColorMode = (ModuleRegistry.blockEspColorMode + 1)
                        % ModuleRegistry.BLOCK_ESP_COLOR_NAMES.length;
                ClientConfig.save();
                return true;
            }
            if (inside(mouseX, mouseY, outlineX, settingsY, widths[1], 24)) {
                triggerClick(settingKey(outlineX, settingsY));
                ModuleRegistry.outlineWidth = ModuleRegistry.outlineWidth >= 4.0f
                        ? 1.0f : ModuleRegistry.outlineWidth + 0.5f;
                ClientConfig.save();
                return true;
            }
            if (inside(mouseX, mouseY, rangeX, settingsY, widths[2], 24)) {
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
            if (inside(mouseX, mouseY, linesX, settingsY, widths[3], 24)) {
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

            if (inside(mouseX, mouseY, contentX, footerY, 64, 20)) {
                triggerClick("pager:" + contentX + ":" + footerY);
                blockPage = Math.max(0, blockPage - 1);
                return true;
            }
            if (inside(mouseX, mouseY, contentX + contentW - 64, footerY, 64, 20)) {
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
                            && TRIGGER_DELAY_PRESETS[i][1] == ModuleRegistry.triggerDelayMax) { current = i; break; }
                }
                int next = (current + 1) % TRIGGER_DELAY_PRESETS.length;
                ModuleRegistry.triggerDelayMin = TRIGGER_DELAY_PRESETS[next][0];
                ModuleRegistry.triggerDelayMax = TRIGGER_DELAY_PRESETS[next][1];
                ClientConfig.save();
                return true;
            }
            int aimY = panelY + 310;
            if (inside(mouseX, mouseY, contentX, aimY - 5, contentW, 34)) {
                triggerClick(settingKey(contentX, aimY));
                float[] strengths = {0.045f, 0.060f, 0.075f, 0.090f};
                int current = 0;
                for (int i = 0; i < strengths.length; i++) if (Math.abs(strengths[i] - ModuleRegistry.aimAssistStrength) < 0.002f) current = i;
                ModuleRegistry.aimAssistStrength = strengths[(current + 1) % strengths.length];
                ClientConfig.save();
                return true;
            }
        } else if (selected == ModuleCategory.PERFORMANCE) {
            blockSearchFocused = false;
            int contentX = panelX + 164;
            int contentW = panelX + panelW - 18 - contentX;
            int y = panelY + 270;
            int[] scans = {4, 6, 8, 12, 16, 20, 24, 32};
            int[] caps = {64, 96, 128, 192, 256, 384, 512};
            int[] tracers = {8, 16, 24, 32, 48, 64, 96, 128};
            int[] ranges = {16, 24, 32, 48, 64, 96, 128};
            if (inside(mouseX, mouseY, contentX, y, contentW, 26)) {
                triggerClick(settingKey(contentX, y));
                ModuleRegistry.blockScanSectionsPerTick = nextValue(scans, ModuleRegistry.blockScanSectionsPerTick);
            } else if (inside(mouseX, mouseY, contentX, y + 36, contentW, 26)) {
                triggerClick(settingKey(contentX, y + 36));
                ModuleRegistry.blockTargetCap = nextValue(caps, ModuleRegistry.blockTargetCap);
            } else if (inside(mouseX, mouseY, contentX, y + 72, contentW, 26)) {
                triggerClick(settingKey(contentX, y + 72));
                ModuleRegistry.blockTracerCap = nextValue(tracers, ModuleRegistry.blockTracerCap);
            } else if (inside(mouseX, mouseY, contentX, y + 108, contentW, 26)) {
                triggerClick(settingKey(contentX, y + 108));
                ModuleRegistry.renderDistance = nextValue(ranges, ModuleRegistry.renderDistance);
            } else return super.mouseClicked(event, doubleClick);
            ClientConfig.save();
            return true;
        } else if (selected == ModuleCategory.CUSTOMIZE) {
            blockSearchFocused = false;
            int contentX = panelX + 164;
            int contentW = panelX + panelW - 18 - contentX;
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
            int buttonGap = 8;
            int[] primaryWidths = splitWidths(contentW, 4, buttonGap);
            int styleX = contentX;
            int animationsX = styleX + primaryWidths[0] + buttonGap;
            int fullbrightX = animationsX + primaryWidths[1] + buttonGap;
            int modulesX = fullbrightX + primaryWidths[2] + buttonGap;

            if (inside(mouseX, mouseY, styleX, controlsY, primaryWidths[0], 30)) {
                triggerClick(settingKey(styleX, controlsY));
                ModuleRegistry.hudStyle = (ModuleRegistry.hudStyle + 1) % HUD_STYLE_NAMES.length;
                ClientConfig.save();
                return true;
            }
            if (inside(mouseX, mouseY, animationsX, controlsY, primaryWidths[1], 30)) {
                triggerClick(settingKey(animationsX, controlsY));
                ModuleRegistry.hudAnimations = !ModuleRegistry.hudAnimations;
                ClientConfig.save();
                return true;
            }
            if (inside(mouseX, mouseY, fullbrightX, controlsY, primaryWidths[2], 30)) {
                triggerClick(settingKey(fullbrightX, controlsY));
                double[] levels = {8.0, 10.0, 12.5, 15.0};
                int current = 0;
                for (int i = 0; i < levels.length; i++) if (Math.abs(levels[i] - ModuleRegistry.fullbrightGamma) < 0.01) current = i;
                ModuleRegistry.fullbrightGamma = levels[(current + 1) % levels.length];
                ClientConfig.save();
                return true;
            }
            if (inside(mouseX, mouseY, modulesX, controlsY, primaryWidths[3], 30)) {
                triggerClick(settingKey(modulesX, controlsY));
                ModuleRegistry.hudModuleListVisible = !ModuleRegistry.hudModuleListVisible;
                ClientConfig.save();
                return true;
            }

            int themeY = controlsY + 61;
            int themeGap = 8;
            int[] themeCardWidths = splitWidths(contentW, ApexTheme.count(), themeGap);
            for (int i = 0; i < ApexTheme.count(); i++) {
                int cardX = contentX;
                for (int previous = 0; previous < i; previous++) cardX += themeCardWidths[previous] + themeGap;
                int themeCardW = themeCardWidths[i];
                if (inside(mouseX, mouseY, cardX, themeY, themeCardW, 52)) {
                    triggerClick("theme:" + i);
                    ModuleRegistry.uiTheme = i;
                    ModuleRegistry.hudAccentColor = ApexTheme.get(i).accent();
                    ClientConfig.save();
                    return true;
                }
            }

            int positionY = panelY + 350, quickGap = 6;
            int[] quickWidths = splitWidths(contentW, 4, quickGap);
            int quickX0 = contentX;
            int quickX1 = quickX0 + quickWidths[0] + quickGap;
            int quickX2 = quickX1 + quickWidths[1] + quickGap;
            int quickX3 = quickX2 + quickWidths[2] + quickGap;
            if (inside(mouseX, mouseY, quickX0, positionY, quickWidths[0], 26)) {
                triggerClick(settingKey(quickX0, positionY));
                ModuleRegistry.hudVisible = !ModuleRegistry.hudVisible;
            } else if (inside(mouseX, mouseY, quickX1, positionY, quickWidths[1], 26)) {
                triggerClick(settingKey(quickX1, positionY));
                ModuleRegistry.hudX = nextValue(new int[]{8, 12, 20, 28, 40, 56, 72}, ModuleRegistry.hudX);
            } else if (inside(mouseX, mouseY, quickX2, positionY, quickWidths[2], 26)) {
                triggerClick(settingKey(quickX2, positionY));
                ModuleRegistry.hudY = nextValue(new int[]{8, 12, 20, 28, 40, 56, 72}, ModuleRegistry.hudY);
            } else if (inside(mouseX, mouseY, quickX3, positionY, quickWidths[3], 26)) {
                triggerClick(settingKey(quickX3, positionY));
                ModuleRegistry.hudScale = nextFloatValue(new float[]{0.60f, 0.75f, 0.85f, 1.0f, 1.10f, 1.20f, 1.35f, 1.50f}, ModuleRegistry.hudScale);
            } else {
                int shareY = panelY + 387, shareGap = 8;
                int[] shareWidths = splitWidths(contentW, 2, shareGap);
                int shareW = shareWidths[0];
                if (inside(mouseX, mouseY, contentX, shareY, shareWidths[0], 26)) {
                    triggerClick(settingKey(contentX, shareY));
                    hudShareStatus = HudShareManager.copyAndSaveShare();
                } else if (inside(mouseX, mouseY, contentX + shareW + shareGap, shareY, shareWidths[1], 26)) {
                    triggerClick(settingKey(contentX + shareW + shareGap, shareY));
                    hudShareStatus = HudShareManager.importFromClipboardOrNewestFile();
                } else return super.mouseClicked(event, doubleClick);
            }
            ClientConfig.save();
            return true;
        } else {
            blockSearchFocused = false;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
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
        if (draggingHudPreview) {
            draggingHudPreview = false;
            ClientConfig.save();
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        mouseX = toUiX(mouseX);
        mouseY = toUiY(mouseY);
        if (selected == ModuleCategory.BLOCKS && verticalAmount != 0.0) {
            int contentX = panelX + 164;
            int contentRight = panelX + panelW - 18;
            int listTop = panelY + 215;
            int listBottom = panelY + panelH - 48;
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
        float pulse = 0.92f + 0.08f * (float) Math.sin(phase * Math.PI * 2.0);
        drawThemeBorder(g, x1, y1, x2, y2, 1,
                withAlpha(theme.accent(), Math.round(72 + 150 * level * pulse)));
        if (x2 - x1 > 20 && y2 - y1 > 14 && level > 0.35f) {
            drawThemeBorder(g, x1 + 2, y1 + 2, x2 - 2, y2 - 2, 1,
                    withAlpha(theme.accentBright(), Math.round(12 + 36 * level * pulse)));
        }
    }

    private static void drawThemeBorder(GuiGraphics g, int x1, int y1, int x2, int y2,
                                        int thickness, int color) {
        if ((color >>> 24) == 0 || x2 <= x1 || y2 <= y1 || thickness <= 0) return;
        int width = x2 - x1;
        int height = y2 - y1;
        thickness = Math.min(thickness, Math.min(width, height) / 2);
        if (thickness <= 0) return;

        int radius = Math.min(14, Math.min(width, height) / 2);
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

    private static int roundedInset(int radius, int row, int height) {
        if (radius <= 0 || height <= 0) return 0;
        int edge = Math.min(row, height - 1 - row);
        if (edge >= radius) return 0;
        double dy = radius - edge - 0.5;
        double dx = Math.sqrt(Math.max(0.0, radius * radius - dy * dy));
        return Math.max(0, radius - (int) Math.floor(dx));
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
