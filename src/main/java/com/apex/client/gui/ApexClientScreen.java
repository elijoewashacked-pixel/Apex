package com.apex.client.gui;

import com.apex.client.ApexFreelook;
import com.apex.client.ApexAuraStyle;
import com.apex.client.gui.layout.ApexLayoutEngine;
import com.apex.client.gui.layout.ApexLayoutValidator;
import com.apex.client.VisualSettings;
import com.apex.client.HudElementId;
import com.apex.client.HudElementSettings;
import com.apex.client.ApexCrosshair;
import com.apex.client.config.ClientConfig;
import com.apex.client.optimization.PerformanceMonitor;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.CloudStatus;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.function.DoubleConsumer;

public final class ApexClientScreen extends Screen {
    private static final int SIDEBAR_WIDTH = 168;
    private static final int SIDEBAR_TOP = 72;
    private static final int SIDEBAR_ROW_HEIGHT = 44;
    private static final int SIDEBAR_ROW_GAP = 8;
    private static final int CONTENT_PADDING = 16;
    private static final int PERFORMANCE_BODY_TOP = 55;
    private static final int PERFORMANCE_CONTENT_TOP = 61;
    private static final int PERFORMANCE_PROFILE_TOP = 228;
    private static final int PERFORMANCE_CONTROLS_TOP = 280;
    private static final int PERFORMANCE_ROW_HEIGHT = 23;
    private static final int PERFORMANCE_ROW_GAP = ApexUiMetrics.DENSE_CONTROL_GAP;
    private static final int PERFORMANCE_CONTROL_COUNT = 13;
    private static final int HUD_CONTROL_TOP = 205;
    private static final int HUD_CONTROL_VIEW_TOP = 197;
    private static final int HUD_CONTROL_ROW_HEIGHT = 21;
    private static final int HUD_CONTROL_ROW_GAP = 1;
    private static final int HUD_CONTROL_COUNT = 14;
    private static final String[][] PERFORMANCE_MODS = {
            {"Sodium", "sodium"},
            {"Lithium", "lithium"},
            {"FerriteCore", "ferritecore"},
            {"ImmediatelyFast", "immediatelyfast"},
            {"EntityCulling", "entityculling"},
            {"ModernFix", "modernfix"},
            {"Dynamic FPS", "dynamic_fps"},
            {"VulkanMod", "vulkanmod"}
    };
    private static final boolean[] PERFORMANCE_MODS_INSTALLED = detectPerformanceMods();
    private static final int[] PALETTE = {
            0xFF8BE9FF, 0xFFB9A4FF, 0xFFFF9EC7, 0xFF83E6B2,
            0xFFFFCA7A, 0xFF86AFFF, 0xFF80E8E0, 0xFFFFFFFF
    };

    private static final Page[] PAGES = {
            new Page("HUD", "Customize heads-up display elements", Items.COMPASS),
            new Page("VIEWMODEL", "Tune the first-person hand and item", Items.SPYGLASS),
            new Page("MOTION", "Aura visuals and motion presentation", Items.CLOCK),
            new Page("FREELOOK", "Independent client-side camera rotation", Items.ENDER_EYE),
            new Page("PRESETS", "Save or restore your visual setup", Items.BOOK),
            new Page("PERFORMANCE", "Tune render load and inspect optimizations", Items.REDSTONE),
            new Page("STYLE", "Customize the Soft Neumorphic interface", Items.AMETHYST_SHARD)
    };

    private static final ItemStack[] PAGE_ICON_STACKS = createPageIconStacks();

    private static ItemStack[] createPageIconStacks() {
        ItemStack[] stacks = new ItemStack[PAGES.length];
        for (int i = 0; i < PAGES.length; i++) {
            stacks[i] = new ItemStack(PAGES[i].icon());
        }
        return stacks;
    }

    private record Page(String title, String subtitle, Item icon) {}
    private record Control(int x, int y, int w, int h, String label, String value,
                           double current, double min, double max,
                           DoubleConsumer slider, Runnable action) {}

    private final List<Control> controls = new ArrayList<>();
    private boolean controlsDirty = true;
    private int controlsPage = -1;
    private int selectedPage;
    private float uiScale = 1.0f;
    private int panelX, panelY, panelW, panelH;
    private int detailX, detailY, detailW, detailH;
    private int sidebarX, sidebarY, sidebarW;
    private int styleScroll;
    private int genericScroll;
    private ApexLayoutEngine.Layout activeLayout;
    private int cachedLayoutSignature = Integer.MIN_VALUE;
    private int layoutRowHeight = 28;
    private int layoutRowGap = 8;
    private boolean rebindingFreelookKey;
    private long lastFrameNanos;
    private int lastVisualStyleSignature = Integer.MIN_VALUE;
    private int lastRenderedSurfaceColor;
    private int lastRenderedAccentColor;
    private int previousSurfaceColor;
    private int previousAccentColor;
    private long styleCrossfadeStartedNanos;
    private float transition = 1.0f;
    private float pageTransition = 1.0f;
    private int lastSelectedPage = -1;
    private Control draggingControl;
    private double draggingMouseX;
    private float frameDeltaSeconds;
    private final Map<String, Float> toggleAnimations = new HashMap<>();
    private int hudPreviewCanvasX, hudPreviewCanvasY, hudPreviewCanvasW, hudPreviewCanvasH;
    private long nextHudPreviewUpdateNanos;
    private String hudPreviewFpsText = "FPS  --";
    private String hudPreviewCoordinatesText = "XYZ  --";
    private String hudPreviewPingText = "PING  --";
    private String hudPreviewTimeText = "TIME  --:--";
    private String hudPreviewBiomeText = "BIOME  --";
    private int performanceScroll;
    private int hudScroll;

    public ApexClientScreen() {
        super(Component.literal("The Apex"));
    }

    @Override
    protected void init() {
        refreshLayout(true);
        lastFrameNanos = System.nanoTime();
        transition = 0.0f;
    }

    /** Recalculate only when screen or layout settings change; no frame-by-frame layout allocation. */
    private void refreshLayout(boolean force) {
        int signature = layoutSignature();
        if (!force && activeLayout != null && signature == cachedLayoutSignature) return;

        ApexLayoutEngine.TextSize textSize = switch (VisualSettings.textSizeMode) {
            case 0 -> ApexLayoutEngine.TextSize.SMALL;
            case 2 -> ApexLayoutEngine.TextSize.LARGE;
            default -> ApexLayoutEngine.TextSize.MEDIUM;
        };
        ApexLayoutEngine.Density density = switch (VisualSettings.uiDensity) {
            case 0 -> ApexLayoutEngine.Density.COMPACT;
            case 2 -> ApexLayoutEngine.Density.ROOMY;
            default -> ApexLayoutEngine.Density.COMFORTABLE;
        };
        ApexLayoutEngine.Tab tab = ApexLayoutEngine.Tab.values()[Math.max(0,
                Math.min(ApexLayoutEngine.Tab.values().length - 1, selectedPage))];
        activeLayout = ApexLayoutEngine.layout(width, height,
                VisualSettings.uiScaleAuto, VisualSettings.uiScale,
                textSize, density, tab, new ApexLayoutEngine.FontMetrics() {
                    @Override public int width(String value) { return font.width(value); }
                    @Override public int lineHeight() { return font.lineHeight; }
                });
        cachedLayoutSignature = signature;

        uiScale = activeLayout.uiScale();
        panelX = activeLayout.panel().x();
        panelY = activeLayout.panel().y();
        panelW = activeLayout.panel().width();
        panelH = activeLayout.panel().height();
        sidebarX = activeLayout.sidebar().x();
        sidebarY = activeLayout.sidebar().y();
        sidebarW = activeLayout.sidebar().width();
        detailX = activeLayout.content().x();
        detailY = activeLayout.content().y();
        detailW = activeLayout.content().width();
        detailH = activeLayout.content().height();
        layoutRowHeight = activeLayout.rowHeight();
        layoutRowGap = activeLayout.rowGap();

        if (selectedPage == 0) hudScroll = Math.min(hudScroll, activeLayout.maxScroll());
        else if (selectedPage >= 1 && selectedPage <= 3) {
            genericScroll = Math.min(genericScroll, activeLayout.maxScroll());
        } else if (selectedPage == 5) {
            performanceScroll = Math.min(performanceScroll, activeLayout.maxScroll());
        } else if (selectedPage == 6) {
            styleScroll = Math.min(styleScroll, activeLayout.maxScroll());
        }

        controlsDirty = true;
        controlsPage = -1;
        ApexLayoutValidator.validateAndLog(activeLayout,
                new ApexLayoutEngine.FontMetrics() {
                    @Override public int width(String value) { return font.width(value); }
                    @Override public int lineHeight() { return font.lineHeight; }
                }, FabricLoader.getInstance().isDevelopmentEnvironment());
    }

    private int visualStyleSignature() {
        int value = VisualSettings.accentColor;
        value = 31 * value + VisualSettings.secondaryColor;
        value = 31 * value + VisualSettings.surfaceTone;
        value = 31 * value + Float.floatToIntBits(VisualSettings.surfaceHue);
        value = 31 * value + Float.floatToIntBits(VisualSettings.surfaceLightness);
        value = 31 * value + VisualSettings.cornerRadiusMode;
        value = 31 * value + Float.floatToIntBits(VisualSettings.shadowDepth);
        value = 31 * value + VisualSettings.textSizeMode;
        value = 31 * value + VisualSettings.uiDensity;
        value = 31 * value + Boolean.hashCode(VisualSettings.reducedMotion);
        return value;
    }

    private int layoutSignature() {
        int value = width;
        value = 31 * value + height;
        value = 31 * value + selectedPage;
        value = 31 * value + VisualSettings.textSizeMode;
        value = 31 * value + VisualSettings.uiDensity;
        value = 31 * value + Boolean.hashCode(VisualSettings.uiScaleAuto);
        value = 31 * value + Float.floatToIntBits(VisualSettings.uiScale);
        return value;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        // The Soft UI never adds blur or samples the scene; let Minecraft draw its normal background.
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        refreshLayout(false);
        int virtualMouseX = Math.round(mouseX / uiScale);
        int virtualMouseY = Math.round(mouseY / uiScale);
        graphics.pose().pushMatrix();
        graphics.pose().scale(uiScale, uiScale);

        long now = System.nanoTime();
        float frameDelta = Math.max(0.0f, Math.min(0.05f,
                (now - lastFrameNanos) / 1_000_000_000.0f));
        frameDeltaSeconds = frameDelta;
        lastFrameNanos = now;

        ApexTheme activeTheme = ApexTheme.current();
        int styleSignature = visualStyleSignature();
        if (lastVisualStyleSignature == Integer.MIN_VALUE) {
            lastVisualStyleSignature = styleSignature;
        } else if (styleSignature != lastVisualStyleSignature && draggingControl == null) {
            previousSurfaceColor = lastRenderedSurfaceColor;
            previousAccentColor = lastRenderedAccentColor;
            styleCrossfadeStartedNanos = now;
            lastVisualStyleSignature = styleSignature;
        }
        lastRenderedSurfaceColor = activeTheme.surfaceColor();
        lastRenderedAccentColor = VisualSettings.accentColor;
        float speed = (!VisualSettings.animationsEnabled || VisualSettings.reducedMotion)
                ? 100.0f : 9.0f * VisualSettings.animationSpeed;
        transition = Math.min(1.0f, transition + frameDelta * speed);

        if (lastSelectedPage != selectedPage) {
            if (lastSelectedPage >= 0 && VisualSettings.animationsEnabled
                    && !VisualSettings.reducedMotion) pageTransition = 0.0f;
            lastSelectedPage = selectedPage;
        }
        pageTransition = Math.min(1.0f, pageTransition + frameDelta
                * ((!VisualSettings.animationsEnabled || VisualSettings.reducedMotion)
                ? 100.0f : 8.5f * VisualSettings.animationSpeed));

        drawBackdrop(graphics, now);
        graphics.enableScissor(panelX, panelY, panelX + panelW, panelY + panelH);
        drawHeader(graphics, now);
        drawSidebar(graphics, virtualMouseX, virtualMouseY, frameDelta);
        drawDetailPanel(graphics, virtualMouseX, virtualMouseY, now);
        graphics.disableScissor();
        if (pageTransition < 1.0f) {
            int coverAlpha = Math.round((1.0f - pageTransition) * (1.0f - pageTransition) * 52.0f);
            ApexEditorComponents.drawRounded(graphics, detailX, detailY,
                    detailX + detailW, detailY + detailH, ApexTheme.current().cornerRadius(),
                    withAlpha(ApexTheme.current().surfaceColor(), coverAlpha));
        }
        if (styleCrossfadeStartedNanos > 0L) {
            float elapsed = (now - styleCrossfadeStartedNanos) / 1_000_000_000.0f;
            float progress = Math.max(0.0f, Math.min(1.0f, elapsed / 0.16f));
            if (progress >= 1.0f || VisualSettings.reducedMotion) {
                styleCrossfadeStartedNanos = 0L;
            } else {
                int alpha = Math.round((1.0f - progress) * 68.0f);
                ApexEditorComponents.drawRounded(graphics, panelX, panelY,
                        panelX + panelW, panelY + panelH, ApexTheme.current().cornerRadius(),
                        withAlpha(previousSurfaceColor, alpha));
                ApexEditorComponents.drawRounded(graphics, panelX + 2, panelY + 4,
                        panelX + 4, panelY + panelH - 4, 1,
                        withAlpha(previousAccentColor, alpha));
            }
        }
        drawFooter(graphics);
        graphics.pose().popMatrix();
    }

    private void drawBackdrop(GuiGraphics g, long now) {
        ApexTheme theme = ApexTheme.current();
        ApexEditorComponents.drawSurface(g, panelX, panelY, panelX + panelW, panelY + panelH,
                theme, VisualSettings.accentColor, VisualSettings.secondaryColor,
                false, false, false, true);
        int separator = withAlpha(theme.specularColor(), 80);
        g.fill(panelX + 20, panelY + 56, panelX + panelW - 20, panelY + 57, separator);
    }

    private void drawHeader(GuiGraphics g, long now) {
        ApexTheme theme = ApexTheme.current();
        ApexEditorComponents.drawTextScaled(g, font, "THE APEX", panelX + 20, panelY + 14,
                1.30f, theme.textPrimary(), theme);
        String version = "v" + FabricLoader.getInstance().getModContainer("apex")
                .map(container -> container.getMetadata().getVersion().getFriendlyString())
                .orElse("0.0.0");
        ApexEditorComponents.drawText(g, font, version,
                panelX + panelW - font.width(version) - 20, panelY + 22,
                theme.textPrimary(), theme);
    }

    private void drawSidebar(GuiGraphics g, int mouseX, int mouseY, float delta) {
        ApexTheme theme = ApexTheme.current();
        for (int i = 0; i < PAGES.length; i++) {
            int y = sidebarY + i * (SIDEBAR_ROW_HEIGHT + SIDEBAR_ROW_GAP);
            boolean selected = selectedPage == i;
            boolean hovered = inside(mouseX, mouseY, sidebarX, y, sidebarW, SIDEBAR_ROW_HEIGHT);
            ApexEditorComponents.drawSurface(g, sidebarX, y, sidebarX + sidebarW,
                    y + SIDEBAR_ROW_HEIGHT, theme, VisualSettings.accentColor,
                    VisualSettings.secondaryColor, hovered && !selected, selected, selected);
            int iconSize = 16;
            g.pose().pushMatrix();
            g.pose().translate(sidebarX + 12, y + (SIDEBAR_ROW_HEIGHT - iconSize) / 2);
            g.renderItem(PAGE_ICON_STACKS[i], 0, 0);
            g.pose().popMatrix();
            int textX = sidebarX + 38;
            int maxTextWidth = sidebarW - 48;
            String label = font.width(PAGES[i].title()) > maxTextWidth
                    ? font.plainSubstrByWidth(PAGES[i].title(), maxTextWidth)
                    : PAGES[i].title();
            ApexEditorComponents.drawText(g, font, label, textX,
                    y + (SIDEBAR_ROW_HEIGHT - font.lineHeight) / 2,
                    selected ? theme.textPrimary() : theme.textSecondary(), theme);
        }
    }

    private void drawDetailPanel(GuiGraphics g, int mouseX, int mouseY, long now) {
        ApexTheme theme = ApexTheme.current();
        ApexEditorComponents.drawSurface(g, detailX, detailY,
                detailX + detailW, detailY + detailH, theme,
                VisualSettings.accentColor, VisualSettings.secondaryColor, false, false, false);
        Page page = PAGES[selectedPage];
        ApexEditorComponents.drawText(g, font, page.title(), detailX + 18, detailY + 13,
                theme.textPrimary(), theme);
        ApexEditorComponents.drawText(g, font, page.subtitle(), detailX + 18, detailY + 30,
                theme.textSecondary(), theme);

        if (selectedPage == 0) {
            drawHudEditorPreview(g, mouseX, mouseY);
            ApexLayoutEngine.Rect viewport = activeLayout.contentViewport();
            g.enableScissor(viewport.x(), viewport.y(), viewport.right(), viewport.bottom());
            ensureControlsBuilt();
            drawControls(g, mouseX, mouseY);
            g.disableScissor();
            drawHudScrollbar(g);
        } else if (selectedPage == 1) {
            drawViewmodelPreview(g, mouseX, mouseY, now);
            ApexLayoutEngine.Rect viewport = activeLayout.contentViewport();
            g.enableScissor(viewport.x(), viewport.y(), viewport.right(), viewport.bottom());
            ensureControlsBuilt();
            drawControls(g, mouseX, mouseY);
            g.disableScissor();
            drawGenericScrollbar(g);
        } else if (selectedPage == 2) {
            drawAuraStylePreview(g, now);
            ApexLayoutEngine.Rect viewport = activeLayout.contentViewport();
            g.enableScissor(viewport.x(), viewport.y(), viewport.right(), viewport.bottom());
            ensureControlsBuilt();
            drawControls(g, mouseX, mouseY);
            g.disableScissor();
            drawGenericScrollbar(g);
        } else if (selectedPage == 3) {
            ApexLayoutEngine.Rect viewport = activeLayout.contentViewport();
            g.enableScissor(viewport.x(), viewport.y(), viewport.right(), viewport.bottom());
            ensureControlsBuilt();
            drawControls(g, mouseX, mouseY);
            g.disableScissor();
            drawGenericScrollbar(g);
            if (rebindingFreelookKey) {
                ApexEditorComponents.drawText(g, font, "PRESS A KEY TO ASSIGN APEX FREELOOK  ·  ESC TO CANCEL",
                        detailX + 16, detailY + detailH - 26, theme.textPrimary(), theme);
            }
        } else if (selectedPage == 4) {
            ensureControlsBuilt();
            drawPresets(g, mouseX, mouseY);
        } else if (selectedPage == 5) {
            ApexLayoutEngine.Rect viewport = activeLayout.contentViewport();
            g.enableScissor(viewport.x(), viewport.y(), viewport.right(), viewport.bottom());
            drawPerformance(g, mouseX, mouseY);
            ensureControlsBuilt();
            drawControls(g, mouseX, mouseY);
            g.disableScissor();
            drawPerformanceScrollbar(g);
        } else if (selectedPage == 6) {
            drawStylePalette(g, mouseX, mouseY);
            ApexLayoutEngine.Rect viewport = activeLayout.contentViewport();
            g.enableScissor(viewport.x(), viewport.y(), viewport.right(), viewport.bottom());
            ensureControlsBuilt();
            drawControls(g, mouseX, mouseY);
            g.disableScissor();
            drawStyleScrollbar(g);
        }
    }

    /** Small animated material preview; changing the cycle control also updates the in-world aura immediately. */
    private void drawAuraStylePreview(GuiGraphics g, long now) {
        ApexTheme theme = ApexTheme.current();
        int x = detailX + 14;
        int y = detailY + 54;
        int w = detailW - 28;
        int h = 60;
        ApexEditorComponents.drawCard(g, x, y, w, h, theme, false, false);
        ApexAuraStyle style = ApexAuraStyle.fromIndex(VisualSettings.selfAuraStyle);
        ApexEditorComponents.drawText(g, font, "LIVE AURA PREVIEW  ·  " + style.displayName(),
                x + 10, y + 7, theme.textPrimary(), theme);
        int cx = x + w - 58;
        int cy = y + 37;
        float phase = (now % 3000L) / 3000.0f;
        int accent = style == ApexAuraStyle.GOLD_REDEMPTION ? 0xFFFFD36B
                : style == ApexAuraStyle.DARK_CELESTIA ? 0xFF9A79D8 : VisualSettings.accentColor;
        int secondary = style == ApexAuraStyle.GOLD_REDEMPTION ? 0xFFFFF2B0
                : style == ApexAuraStyle.DARK_CELESTIA ? 0xFF3C285C : VisualSettings.secondaryColor;
        switch (style) {
            case RINGS -> {
                drawPreviewRing(g, cx, cy, 22, 2, withAlpha(accent, 215), phase);
                drawPreviewRing(g, cx, cy, 15, 2, withAlpha(secondary, 215), -phase);
                drawPreviewRing(g, cx, cy, 8, 2, withAlpha(accent, 220), phase * 0.7f);
            }
            case GOLD_REDEMPTION -> {
                for (int i = 0; i < 4; i++) {
                    float a = phase * 6.28f + i * 1.57f;
                    int x0 = cx + Math.round((float) Math.cos(a) * 8);
                    int x1 = cx + Math.round((float) Math.cos(a + 2.3f) * 14);
                    int y0 = cy - 16 + i * 4;
                    int y1 = y0 - 8;
                    g.fill(x0 - 1, y0, x0 + 2, y0 + 2, withAlpha(accent, 225));
                    g.fill(x1 - 1, y1, x1 + 2, y1 + 2, withAlpha(secondary, 220));
                }
                drawPreviewRing(g, cx, cy - 14, 18, 2, withAlpha(secondary, 240), phase);
            }
            case DARK_CELESTIA -> {
                ApexEditorComponents.drawRounded(g, cx - 12, cy - 23, cx + 12, cy + 18,
                        8, 0xE00A0714);
                drawPreviewRing(g, cx, cy - 16, 16, 2, withAlpha(accent, 225), phase);
                g.fill(cx - 14, cy + 17, cx + 14, cy + 19, withAlpha(secondary, 180));
            }
            case SOUNDPHILE_HEAVEN -> {
                drawPreviewRing(g, cx, cy + 9, 21, 2, withAlpha(accent, 205), phase);
                drawPreviewRing(g, cx, cy + 9, 13, 2, withAlpha(secondary, 220), -phase);
                for (int i = 0; i < 16; i++) {
                    int bx = cx - 22 + i * 3;
                    int height = 4 + Math.round(8 * (0.5f + 0.5f
                            * (float) Math.sin(phase * 6.28f * 2.0f + i * 0.75f)));
                    g.fill(bx, cy + 2 - height, bx + 2, cy + 3,
                            withAlpha(i % 2 == 0 ? accent : secondary, 225));
                }
            }
        }
        String sub = VisualSettings.selfAuraEnabled ? "ENABLED  ·  LIVE IN WORLD"
                : "PREVIEW  ·  ENABLE SELF COSMETIC AURA";
        ApexEditorComponents.drawText(g, font, sub, x + 10, y + 33,
                theme.textSecondary(), theme);
    }

    private void drawPreviewRing(GuiGraphics g, int cx, int cy, int radius,
                                 int thickness, int color, float rotation) {
        for (int i = 0; i < 56; i++) {
            double a = rotation * Math.PI * 2.0 + Math.PI * 2.0 * i / 56.0;
            int px = cx + (int) Math.round(Math.cos(a) * radius);
            int py = cy + (int) Math.round(Math.sin(a) * radius);
            g.fill(px - thickness / 2, py - thickness / 2,
                    px + (thickness + 1) / 2, py + (thickness + 1) / 2, color);
        }
    }

    private void drawHudEditorPreview(GuiGraphics g, int mouseX, int mouseY) {
        Minecraft client = Minecraft.getInstance();
        updateHudPreviewTelemetry(client);
        hudPreviewCanvasX = detailX + 14;
        hudPreviewCanvasY = detailY + 62;
        hudPreviewCanvasW = detailW - 28;
        hudPreviewCanvasH = 130;

        drawGlassSurface(g, hudPreviewCanvasX, hudPreviewCanvasY,
                hudPreviewCanvasX + hudPreviewCanvasW, hudPreviewCanvasY + hudPreviewCanvasH,
                9, 0x83071321, 46, 24);
        ApexEditorComponents.drawText(g, font, "LIVE HUD ELEMENTS",
                hudPreviewCanvasX + 9, hudPreviewCanvasY + 7,
                ApexTheme.current().textSecondary(), ApexTheme.current());
        ApexEditorComponents.drawText(g, font, "CLICK TO OPEN INDIVIDUAL EDITOR",
                hudPreviewCanvasX + 9, hudPreviewCanvasY + 20,
                ApexTheme.current().textSecondary(), ApexTheme.current());

        String[] values = {hudPreviewFpsText, hudPreviewCoordinatesText, hudPreviewPingText,
                hudPreviewTimeText, hudPreviewBiomeText};
        HudElementId[] ids = HudElementId.values();
        int rowY = hudPreviewCanvasY + 42;
        int maxWidth = Math.max(36, hudPreviewCanvasW - 24);
        for (int i = 0; i < ids.length; i++) {
            HudElementSettings element = VisualSettings.hudElement(ids[i]);
            if (!element.enabled) continue;
            drawMiniHudItem(g, ids[i].label(), values[i], rowY, maxWidth, element);
            rowY += 16;
        }
        if (rowY == hudPreviewCanvasY + 42) {
            ApexEditorComponents.drawText(g, font, "No HUD elements enabled.", hudPreviewCanvasX + 9, hudPreviewCanvasY + 52, ApexTheme.current().textSecondary(), ApexTheme.current());
        }
    }

    private void drawMiniHudItem(GuiGraphics g, String label, String value,
                                 int rowY, int maxWidth, HudElementSettings element) {
        int x = hudPreviewCanvasX + 9;
        String text = font.width(value) > maxWidth
                ? font.plainSubstrByWidth(value, maxWidth - 4) : value;
        int labelWidth = font.width(label);
        int available = Math.max(1, maxWidth - labelWidth - 20);
        if (font.width(text) > available) text = font.plainSubstrByWidth(text, available);
        int width = Math.min(maxWidth, labelWidth + font.width(text) + 18);
        if (element.backgroundEnabled) {
            drawGlassSurface(g, x, rowY - 2, x + width, rowY + 12,
                    4, withAlpha(0xFF0A1422, Math.round(element.backgroundOpacity * 188)),
                    38, 22);
        }
        int color = element.useThemeColor ? VisualSettings.accentColor : element.textColor;
        ApexEditorComponents.drawText(g, font, label, x + 5, rowY, ApexTheme.current().textMuted(), ApexTheme.current());
        ApexEditorComponents.drawText(g, font, text, x + width - font.width(text) - 5, rowY, withAlpha(color, Math.round(element.opacity * 255.0f)), ApexTheme.current());
    }

    private void updateHudPreviewTelemetry(Minecraft client) {
        long now = System.nanoTime();
        if (now < nextHudPreviewUpdateNanos) return;
        nextHudPreviewUpdateNanos = now + 100_000_000L;

        hudPreviewFpsText = "FPS  " + client.getFps();
        if (client.player != null) {
            hudPreviewCoordinatesText = "XYZ  "
                    + formatPreviewCoord(client.player.getX()) + " / "
                    + formatPreviewCoord(client.player.getY()) + " / "
                    + formatPreviewCoord(client.player.getZ());
        } else {
            hudPreviewCoordinatesText = "XYZ  --";
        }

        var connection = client.getConnection();
        var playerInfo = client.player == null || connection == null ? null
                : connection.getPlayerInfo(client.player.getUUID());
        hudPreviewPingText = playerInfo == null ? "PING  --"
                : "PING  " + playerInfo.getLatency() + " ms";

        if (client.level != null) {
            long ticks = Math.floorMod(client.level.getDayTime(), 24_000L);
            int hours = (int) ((ticks / 1_000L + 6L) % 24L);
            int minutes = (int) ((ticks % 1_000L) * 60L / 1_000L);
            hudPreviewTimeText = "TIME  " + (hours < 10 ? "0" : "") + hours
                    + ":" + (minutes < 10 ? "0" : "") + minutes;
        } else {
            hudPreviewTimeText = "TIME  --:--";
        }

        if (client.player != null && client.level != null) {
            String registeredName = client.level.getBiome(client.player.blockPosition()).getRegisteredName();
            int separator = registeredName.indexOf(':');
            String biomeName = separator >= 0 ? registeredName.substring(separator + 1) : registeredName;
            hudPreviewBiomeText = "BIOME  " + biomeName.replace('_', ' ').toUpperCase(java.util.Locale.ROOT);
        } else {
            hudPreviewBiomeText = "BIOME  --";
        }
    }

    private static String formatPreviewCoord(double value) {
        long tenths = Math.round(value * 10.0);
        long whole = tenths / 10L;
        int decimal = (int) Math.abs(tenths % 10L);
        return (tenths < 0 ? "-" : "") + Math.abs(whole) + "." + decimal;
    }

    private void ensureControlsBuilt() {
        if (!controlsDirty && controlsPage == selectedPage) return;
        controls.clear();
        controlsPage = selectedPage;
        controlsDirty = false;
        buildControls();
        applyMeasuredControlRows();
    }

    /** Repositions the real controls using the exact rectangles measured by ApexLayoutEngine. */
    private void applyMeasuredControlRows() {
        if (activeLayout == null || controls.isEmpty()) return;
        List<ApexLayoutEngine.Rect> rows = activeLayout.controlRows();
        if (rows.size() != controls.size()) {
            System.err.println("[ApexLayout] Control count mismatch on " + activeLayout.tab()
                    + ": " + controls.size() + " controls vs " + rows.size() + " measured rows");
            return;
        }

        int scrollOffset = switch (selectedPage) {
            case 0 -> hudScroll;
            case 1, 2, 3 -> genericScroll;
            case 5 -> performanceScroll;
            case 6 -> styleScroll;
            default -> 0;
        };
        List<Control> positioned = new ArrayList<>(controls.size());
        for (int i = 0; i < controls.size(); i++) {
            Control control = controls.get(i);
            ApexLayoutEngine.Rect rect = rows.get(i);
            positioned.add(new Control(rect.x(), rect.y() - scrollOffset,
                    rect.width(), rect.height(), control.label(), control.value(),
                    control.current(), control.min(), control.max(),
                    control.slider(), control.action()));
        }
        controls.clear();
        controls.addAll(positioned);
    }

    private void buildControls() {
        int x = detailX + 14;
        int w = detailW - 28;
        int y = selectedPage == 0 ? detailY + HUD_CONTROL_TOP - hudScroll
                : selectedPage == 1 ? detailY + 211
                : selectedPage == 2 ? detailY + 124
                : selectedPage == 5 ? detailY + PERFORMANCE_CONTROLS_TOP - performanceScroll
                : selectedPage == 6 ? detailY + 143 - styleScroll : detailY + 63;
        int h = Math.max(layoutRowHeight, selectedPage == 5 ? PERFORMANCE_ROW_HEIGHT
                : selectedPage == 0 ? HUD_CONTROL_ROW_HEIGHT : layoutRowHeight);
        int gap = Math.max(layoutRowGap, selectedPage == 5 ? PERFORMANCE_ROW_GAP
                : selectedPage == 0 ? HUD_CONTROL_ROW_GAP : layoutRowGap);

        switch (selectedPage) {
            case 0 -> {
                addToggle(x, y, w, h, "HUD visibility", VisualSettings.hudEnabled,
                        value -> VisualSettings.hudEnabled = value);
                y += h + gap;
                addToggle(x, y, w, h, "HUD fade animations", VisualSettings.hudFade,
                        value -> VisualSettings.hudFade = value);
                y += h + gap;
                addToggle(x, y, w, h, "Show FPS", VisualSettings.hudElement(HudElementId.FPS).enabled,
                        value -> VisualSettings.hudElement(HudElementId.FPS).enabled = value);
                y += h + gap;
                addToggle(x, y, w, h, "Show coordinates", VisualSettings.hudElement(HudElementId.COORDINATES).enabled,
                        value -> VisualSettings.hudElement(HudElementId.COORDINATES).enabled = value);
                y += h + gap;
                addToggle(x, y, w, h, "Show ping", VisualSettings.hudElement(HudElementId.PING).enabled,
                        value -> VisualSettings.hudElement(HudElementId.PING).enabled = value);
                y += h + gap;
                addToggle(x, y, w, h, "Show world time", VisualSettings.hudElement(HudElementId.WORLD_TIME).enabled,
                        value -> VisualSettings.hudElement(HudElementId.WORLD_TIME).enabled = value);
                y += h + gap;
                addToggle(x, y, w, h, "Show biome", VisualSettings.hudElement(HudElementId.BIOME).enabled,
                        value -> VisualSettings.hudElement(HudElementId.BIOME).enabled = value);
                y += h + gap;
                addToggle(x, y, w, h, "Custom crosshair", VisualSettings.customCrosshairEnabled,
                        value -> VisualSettings.customCrosshairEnabled = value);
                y += h + gap;
                addCycleControl(x, y, w, h, "Reticle style",
                        switch (VisualSettings.crosshairStyle) {
                            case 0 -> "DOT";
                            case 1 -> "PLUS";
                            case 2 -> "RING";
                            default -> "SQUARE";
                        },
                        () -> VisualSettings.crosshairStyle = (VisualSettings.crosshairStyle + 1) % 4);
                y += h + gap;
                addSlider(x, y, w, h, "Reticle size", VisualSettings.crosshairSize, 3, 14,
                        value -> VisualSettings.crosshairSize = (float) value);
                y += h + gap;
                addSlider(x, y, w, h, "Reticle gap", VisualSettings.crosshairGap, 0, 8,
                        value -> VisualSettings.crosshairGap = (float) value);
                y += h + gap;
                addSlider(x, y, w, h, "Reticle thickness", VisualSettings.crosshairThickness, 1, 4,
                        value -> VisualSettings.crosshairThickness = (float) value);
                y += h + gap;
                addSlider(x, y, w, h, "Reticle opacity", VisualSettings.crosshairOpacity, 0.1, 1.0,
                        value -> VisualSettings.crosshairOpacity = (float) value);
                y += h + gap;
                addActionControl(x, y, w, h, "EDIT HUD ELEMENTS",
                        () -> Minecraft.getInstance().setScreen(new ApexHudEditorScreen(this)));
            }
            case 1 -> {
                addSlider(x, y, w, h, "Position X", VisualSettings.viewmodelX, -0.5, 0.5,
                        value -> VisualSettings.viewmodelX = (float) value);
                y += h + gap;
                addSlider(x, y, w, h, "Position Y", VisualSettings.viewmodelY, -0.5, 0.5,
                        value -> VisualSettings.viewmodelY = (float) value);
                y += h + gap;
                addSlider(x, y, w, h, "Position Z", VisualSettings.viewmodelZ, -0.5, 0.5,
                        value -> VisualSettings.viewmodelZ = (float) value);
                y += h + gap;
                addSlider(x, y, w, h, "Rotation X", VisualSettings.viewmodelRotationX, -45, 45,
                        value -> VisualSettings.viewmodelRotationX = (float) value);
                y += h + gap;
                addSlider(x, y, w, h, "Rotation Y", VisualSettings.viewmodelRotationY, -45, 45,
                        value -> VisualSettings.viewmodelRotationY = (float) value);
                y += h + gap;
                addSlider(x, y, w, h, "Rotation Z", VisualSettings.viewmodelRotationZ, -45, 45,
                        value -> VisualSettings.viewmodelRotationZ = (float) value);
                y += h + gap;
                addSlider(x, y, w, h, "Viewmodel scale", VisualSettings.viewmodelScale, 0.5, 1.6,
                        value -> VisualSettings.viewmodelScale = (float) value);
            }
            case 2 -> {
                addToggle(x, y, w, h, "Interface animations", VisualSettings.animationsEnabled,
                        value -> VisualSettings.animationsEnabled = value);
                y += h + gap;
                addToggle(x, y, w, h, "Self cosmetic aura", VisualSettings.selfAuraEnabled,
                        value -> VisualSettings.selfAuraEnabled = value);
                y += h + gap;
                addCycleControl(x, y, w, h, "Aura style",
                        ApexAuraStyle.fromIndex(VisualSettings.selfAuraStyle).displayName(),
                        () -> VisualSettings.selfAuraStyle =
                                ApexAuraStyle.fromIndex(VisualSettings.selfAuraStyle).next().index());
                y += h + gap;
                addSlider(x, y, w, h, "Aura intensity", VisualSettings.selfAuraIntensity, 0.0, 1.0,
                        value -> VisualSettings.selfAuraIntensity = (float) value);
                y += h + gap;
                addSlider(x, y, w, h, "Aura animation speed", VisualSettings.auraAnimationSpeed, 0.5, 3.0,
                        value -> VisualSettings.auraAnimationSpeed = (float) value);
                y += h + gap;
                addSlider(x, y, w, h, "Interface animation speed", VisualSettings.animationSpeed, 0.15, 2.5,
                        value -> VisualSettings.animationSpeed = (float) value);
                y += h + gap;
                addSlider(x, y, w, h, "Front/back swing", VisualSettings.swingIntensity, 0.0, 1.5,
                        value -> VisualSettings.swingIntensity = (float) value);
            }
            case 3 -> {
                addCycleControl(x, y, w, h, "Apex Freelook keybind",
                        rebindingFreelookKey ? "PRESS A KEY" : ApexFreelook.keyLabel(),
                        () -> rebindingFreelookKey = true);
                y += h + gap;
                addToggle(x, y, w, h, "Freelook enabled", VisualSettings.freelookEnabled,
                        value -> VisualSettings.freelookEnabled = value);
                y += h + gap;
                addCycleControl(x, y, w, h, "Activation mode",
                        VisualSettings.freelookToggleMode ? "TOGGLE" : "HOLD",
                        () -> VisualSettings.freelookToggleMode = !VisualSettings.freelookToggleMode);
                y += h + gap;
                addSlider(x, y, w, h, "Camera sensitivity", VisualSettings.freelookSensitivity, 0.25, 2.0,
                        value -> VisualSettings.freelookSensitivity = (float) value);
                y += h + gap;
                addToggle(x, y, w, h, "Invert Y", VisualSettings.freelookInvertY,
                        value -> VisualSettings.freelookInvertY = value);
                y += h + gap;
                addCycleControl(x, y, w, h, "Return smoothing",
                        switch (VisualSettings.freelookReturnSmoothing) {
                            case 0 -> "OFF";
                            case 1 -> "FAST";
                            default -> "SMOOTH";
                        },
                        () -> VisualSettings.freelookReturnSmoothing =
                                (VisualSettings.freelookReturnSmoothing + 1) % 3);
                y += h + gap;
                addToggle(x, y, w, h, "Stay in third person", VisualSettings.freelookStayThirdPerson,
                        value -> VisualSettings.freelookStayThirdPerson = value);
            }
            case 6 -> {
                addCycleControl(x, y, w, h, "Surface tone",
                        switch (VisualSettings.surfaceTone) {
                            case 0 -> "SOFT LIGHT";
                            case 2 -> "CUSTOM";
                            default -> "SOFT DARK";
                        },
                        () -> VisualSettings.surfaceTone = (VisualSettings.surfaceTone + 1) % 3);
                y += h + gap;
                addSlider(x, y, w, h, "Custom hue", VisualSettings.surfaceHue, 0, 360,
                        value -> VisualSettings.surfaceHue = (float) value);
                y += h + gap;
                addSlider(x, y, w, h, "Surface lightness", VisualSettings.surfaceLightness, 0.10, 0.90,
                        value -> VisualSettings.surfaceLightness = (float) value);
                y += h + gap;
                addCycleControl(x, y, w, h, "Corner radius",
                        switch (VisualSettings.cornerRadiusMode) {
                            case 0 -> "SHARP";
                            case 2 -> "PILL";
                            default -> "SOFT";
                        },
                        () -> VisualSettings.cornerRadiusMode = (VisualSettings.cornerRadiusMode + 1) % 3);
                y += h + gap;
                addSlider(x, y, w, h, "Shadow depth", VisualSettings.shadowDepth, 0, 1,
                        value -> VisualSettings.shadowDepth = (float) value);
                y += h + gap;
                addCycleControl(x, y, w, h, "Text size",
                        switch (VisualSettings.textSizeMode) {
                            case 0 -> "SMALL";
                            case 2 -> "LARGE";
                            default -> "MEDIUM";
                        },
                        () -> VisualSettings.textSizeMode = (VisualSettings.textSizeMode + 1) % 3);
                y += h + gap;
                addCycleControl(x, y, w, h, "Density",
                        switch (VisualSettings.uiDensity) {
                            case 0 -> "COMPACT";
                            case 2 -> "ROOMY";
                            default -> "COMFORTABLE";
                        },
                        () -> VisualSettings.uiDensity = (VisualSettings.uiDensity + 1) % 3);
                y += h + gap;
                addToggle(x, y, w, h, "Automatic UI scale", VisualSettings.uiScaleAuto,
                        value -> VisualSettings.uiScaleAuto = value);
                y += h + gap;
                addSlider(x, y, w, h, "UI scale", VisualSettings.uiScale, 0.75, 1.50,
                        value -> {
                            VisualSettings.uiScale = (float) value;
                            VisualSettings.uiScaleAuto = false;
                        });
                y += h + gap;
                addSlider(x, y, w, h, "Animation speed", VisualSettings.animationSpeed, 0.15, 2.5,
                        value -> VisualSettings.animationSpeed = (float) value);
                y += h + gap;
                addSlider(x, y, w, h, "Accent hue", hueOf(VisualSettings.accentColor), 0, 360,
                        value -> VisualSettings.accentColor = withHue(VisualSettings.accentColor, (float) value));
                y += h + gap;
                addSlider(x, y, w, h, "Secondary hue", hueOf(VisualSettings.secondaryColor), 0, 360,
                        value -> VisualSettings.secondaryColor = withHue(VisualSettings.secondaryColor, (float) value));
                y += h + gap;
                addToggle(x, y, w, h, "Reduced motion", VisualSettings.reducedMotion,
                        value -> VisualSettings.reducedMotion = value);
            }
            case 5 -> {
                Minecraft client = Minecraft.getInstance();
                addSlider(x, y, w, h, "Render distance (chunks)",
                        client.options.renderDistance().get(), 2, 32,
                        value -> {
                            client.options.renderDistance().set((int) Math.round(value));
                        });
                y += h + gap;
                addSlider(x, y, w, h, "Simulation distance (chunks)",
                        client.options.simulationDistance().get(), 2, 32,
                        value -> {
                            client.options.simulationDistance().set((int) Math.round(value));
                        });
                y += h + gap;
                addSlider(x, y, w, h, "Entity distance scaling",
                        client.options.entityDistanceScaling().get(), 0.5, 2.0,
                        value -> {
                            client.options.entityDistanceScaling().set(value);
                        });
                y += h + gap;
                addSlider(x, y, w, h, "FPS limit",
                        client.options.framerateLimit().get(), 30, 260,
                        value -> client.options.framerateLimit().set((int) Math.round(value)));
                y += h + gap;
                addToggle(x, y, w, h, "Vertical sync (VSync)", client.options.enableVsync().get(),
                        value -> {
                            client.options.enableVsync().set(value);
                            client.options.save();
                        });
                y += h + gap;
                addToggle(x, y, w, h, "Entity shadows", client.options.entityShadows().get(),
                        value -> {
                            client.options.entityShadows().set(value);
                            client.options.save();
                        });
                y += h + gap;
                addToggle(x, y, w, h, "Ambient occlusion", client.options.ambientOcclusion().get(),
                        value -> {
                            client.options.ambientOcclusion().set(value);
                            client.options.save();
                        });
                y += h + gap;
                addCycleControl(x, y, w, h, "Cloud quality",
                        client.options.cloudStatus().get().name(),
                        () -> {
                            CloudStatus current = client.options.cloudStatus().get();
                            CloudStatus next = switch (current) {
                                case OFF -> CloudStatus.FAST;
                                case FAST -> CloudStatus.FANCY;
                                case FANCY -> CloudStatus.OFF;
                            };
                            client.options.cloudStatus().set(next);
                            client.options.save();
                        });
                y += h + gap;
                addCycleControl(x, y, w, h, "Particle density",
                        client.options.particles().get().name(),
                        () -> {
                            ParticleStatus current = client.options.particles().get();
                            ParticleStatus next = switch (current) {
                                case ALL -> ParticleStatus.DECREASED;
                                case DECREASED -> ParticleStatus.MINIMAL;
                                case MINIMAL -> ParticleStatus.ALL;
                            };
                            client.options.particles().set(next);
                            client.options.save();
                        });
                y += h + gap;
                addToggle(x, y, w, h, "Adaptive render distance",
                        VisualSettings.adaptiveRenderDistance,
                        value -> VisualSettings.adaptiveRenderDistance = value);
                y += h + gap;
                addSlider(x, y, w, h, "Adaptive target FPS",
                        VisualSettings.adaptiveTargetFps, 30, 360,
                        value -> VisualSettings.adaptiveTargetFps = (int) Math.round(value));
                y += h + gap;
                addSlider(x, y, w, h, "Minimum render distance",
                        VisualSettings.adaptiveMinRenderDistance, 2, 32,
                        value -> VisualSettings.adaptiveMinRenderDistance = (int) Math.round(value));
                y += h + gap;
                addSlider(x, y, w, h, "Maximum render distance",
                        VisualSettings.adaptiveMaxRenderDistance, 2, 32,
                        value -> VisualSettings.adaptiveMaxRenderDistance = (int) Math.round(value));
                VisualSettings.sanitize();
            }
            default -> { }
        }
    }

    private static boolean[] detectPerformanceMods() {
        boolean[] installed = new boolean[PERFORMANCE_MODS.length];
        for (int i = 0; i < PERFORMANCE_MODS.length; i++) {
            installed[i] = FabricLoader.getInstance().isModLoaded(PERFORMANCE_MODS[i][1]);
        }
        return installed;
    }

    private static float hueOf(int argb) {
        float r = ((argb >>> 16) & 255) / 255.0f;
        float g = ((argb >>> 8) & 255) / 255.0f;
        float b = (argb & 255) / 255.0f;
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float delta = max - min;
        if (delta <= 0.00001f) return 0.0f;
        float hue;
        if (max == r) hue = 60.0f * (((g - b) / delta) % 6.0f);
        else if (max == g) hue = 60.0f * ((b - r) / delta + 2.0f);
        else hue = 60.0f * ((r - g) / delta + 4.0f);
        return (hue + 360.0f) % 360.0f;
    }

    /** Changes hue while preserving the selected color's HSL saturation and lightness. */
    private static int withHue(int argb, float requestedHue) {
        float r = ((argb >>> 16) & 255) / 255.0f;
        float g = ((argb >>> 8) & 255) / 255.0f;
        float b = (argb & 255) / 255.0f;
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float lightness = (max + min) * 0.5f;
        float delta = max - min;
        float saturation = delta <= 0.00001f ? 0.0f
                : delta / (1.0f - Math.abs(2.0f * lightness - 1.0f));

        float hue = ((requestedHue % 360.0f) + 360.0f) % 360.0f;
        float chroma = (1.0f - Math.abs(2.0f * lightness - 1.0f)) * saturation;
        float sector = hue / 60.0f;
        float x = chroma * (1.0f - Math.abs((sector % 2.0f) - 1.0f));
        float rr, gg, bb;
        if (sector < 1.0f) { rr = chroma; gg = x; bb = 0.0f; }
        else if (sector < 2.0f) { rr = x; gg = chroma; bb = 0.0f; }
        else if (sector < 3.0f) { rr = 0.0f; gg = chroma; bb = x; }
        else if (sector < 4.0f) { rr = 0.0f; gg = x; bb = chroma; }
        else if (sector < 5.0f) { rr = x; gg = 0.0f; bb = chroma; }
        else { rr = chroma; gg = 0.0f; bb = x; }
        float m = lightness - chroma * 0.5f;
        int red = Math.max(0, Math.min(255, Math.round((rr + m) * 255.0f)));
        int green = Math.max(0, Math.min(255, Math.round((gg + m) * 255.0f)));
        int blue = Math.max(0, Math.min(255, Math.round((bb + m) * 255.0f)));
        return (argb & 0xFF000000) | (red << 16) | (green << 8) | blue;
    }

    private static int nextPaletteColor(int current) {
        for (int i = 0; i < PALETTE.length; i++) {
            if (PALETTE[i] == current) return PALETTE[(i + 1) % PALETTE.length];
        }
        return PALETTE[0];
    }

    private static String formatSliderValue(double value) {
        long hundredths = Math.round(value * 100.0);
        boolean negative = hundredths < 0;
        long absolute = Math.abs(hundredths);
        long whole = absolute / 100L;
        int fraction = (int) (absolute % 100L);
        return (negative ? "-" : "") + whole + "." + (fraction < 10 ? "0" : "") + fraction;
    }

    private void addActionControl(int x, int y, int w, int h, String label, Runnable action) {
        controls.add(new Control(x, y, w, h, label, "OPEN", 0.0, 0.0, 1.0,
                null, () -> {
                    action.run();
                    controlsDirty = true;
                }));
    }

    private void addCycleControl(int x, int y, int w, int h,
                                 String label, String current, Runnable cycle) {
        controls.add(new Control(x, y, w, h, label, current, 0.0, 0.0, 1.0,
                null, () -> {
                    cycle.run();
                    controlsDirty = true;
                    ClientConfig.save();
                }));
    }

    private void addToggle(int x, int y, int w, int h, String label, boolean current,
                           java.util.function.Consumer<Boolean> setter) {
        controls.add(new Control(x, y, w, h, label, current ? "ON" : "OFF",
                current ? 1.0 : 0.0, 0.0, 1.0, null,
                () -> {
                    setter.accept(!current);
                    controlsDirty = true;
                    ClientConfig.save();
                }));
    }

    private void addSlider(int x, int y, int w, int h, String label, double value,
                           double min, double max, DoubleConsumer setter) {
        boolean wholeNumber = label.equals("HUD X position") || label.equals("HUD Y position")
                || label.equals("Render distance (chunks)")
                || label.equals("Simulation distance (chunks)")
                || label.equals("FPS limit") || label.equals("Adaptive target FPS")
                || label.equals("Minimum render distance")
                || label.equals("Maximum render distance") || label.equals("Reticle size")
                || label.equals("Reticle gap") || label.equals("Reticle thickness");
        String displayValue = label.equals("FPS limit") && value >= 260.0
                ? "UNLIMITED"
                : wholeNumber ? Integer.toString((int) Math.round(value))
                : formatSliderValue(value);
        controls.add(new Control(x, y, w, h, label, displayValue,
                value, min, max, next -> {
                    setter.accept(next);
                    VisualSettings.sanitize();
                    controlsDirty = true;
                }, null));
    }

    private void drawControls(GuiGraphics g, int mouseX, int mouseY) {
        ApexTheme theme = ApexTheme.current();
        for (Control control : controls) {
            boolean hovered = inside(mouseX, mouseY, control.x(), control.y(), control.w(), control.h());
            if (control.slider() != null) {
                ApexEditorComponents.drawSlider(g, font, control.label(),
                        control.x(), control.y(), control.w(), control.h(),
                        control.current(), control.min(), control.max(), theme,
                        VisualSettings.accentColor, VisualSettings.secondaryColor, true, hovered);
                continue;
            }

            ApexEditorComponents.drawRow(g, control.x(), control.y(), control.w(), control.h(),
                    theme, hovered, false);
            int labelX = control.x() + 10;
            int textY = control.y() + Math.max(2, (control.h() - font.lineHeight) / 2);
            boolean isToggle = control.value().equals("ON") || control.value().equals("OFF");
            if (isToggle) {
                float target = control.value().equals("ON") ? 1.0f : 0.0f;
                float visual = toggleAnimations.getOrDefault(control.label(), target);
                if (!VisualSettings.animationsEnabled || VisualSettings.reducedMotion) {
                    visual = target;
                } else {
                    float ease = 1.0f - (float) Math.exp(
                            -16.0f * VisualSettings.animationSpeed * frameDeltaSeconds);
                    visual += (target - visual) * Math.max(0.0f, Math.min(1.0f, ease));
                }
                if (Math.abs(target - visual) < 0.003f) visual = target;
                toggleAnimations.put(control.label(), visual);
                int switchW = 42, switchH = 20;
                int switchX = control.x() + control.w() - switchW - 10;
                int switchY = control.y() + (control.h() - switchH) / 2;
                int labelMaxWidth = Math.max(24, switchX - labelX - 12);
                String label = font.width(control.label()) > labelMaxWidth
                        ? font.plainSubstrByWidth(control.label(), labelMaxWidth) : control.label();
                ApexEditorComponents.drawText(g, font, label, labelX, textY,
                        theme.textPrimary(), theme);
                ApexEditorComponents.drawToggle(g, switchX, switchY, switchW, switchH, theme, visual);
            } else {
                int chipW = Math.max(42, font.width(control.value()) + 12);
                int chipX = control.x() + control.w() - chipW - 9;
                int labelMaxWidth = Math.max(28, chipX - labelX - 12);
                String label = font.width(control.label()) > labelMaxWidth
                        ? font.plainSubstrByWidth(control.label(), labelMaxWidth) : control.label();
                ApexEditorComponents.drawButton(g, font, chipX, control.y() + 4,
                        chipW, Math.max(1, control.h() - 8), control.value(), theme,
                        VisualSettings.accentColor, VisualSettings.secondaryColor,
                        true, hovered, false);
                ApexEditorComponents.drawText(g, font, label, labelX, textY,
                        theme.textPrimary(), theme);
            }
        }
    }

    private void drawViewmodelPreview(GuiGraphics g, int mouseX, int mouseY, long now) {
        int x = detailX + 14;
        int y = detailY + 63;
        int w = detailW - 28;
        int h = 137;
        drawGlassSurface(g, x, y, x + w, y + h, 11, 0x840B1725, 50, 28);
        ApexEditorComponents.drawText(g, font, "PLAYER MODEL REFERENCE", x + 10, y + 9, 0xFFB9C8D9, ApexTheme.current());

        Minecraft client = Minecraft.getInstance();
        boolean canEditLive = client.player != null && client.options.getCameraType().isFirstPerson();
        int editX = x + w - 92;
        drawGlassSurface(g, editX, y + 5, editX + 82, y + 23, 6,
                canEditLive ? 0xA52A5267 : 0x71304050,
                canEditLive ? 72 : 30, canEditLive ? 55 : 16);
        String editLabel = canEditLive ? "EDIT LIVE" : "FIRST PERSON";
        ApexEditorComponents.drawText(g, font, editLabel, editX + (82 - font.width(editLabel)) / 2, y + 10, canEditLive ? 0xFFF2FAFF : 0xFF91A0B2, ApexTheme.current());

        // Reserve a real portrait-sized viewport instead of shrinking the entity into
        // a tiny thumbnail. The viewport stays wholly above the viewmodel slider stack.
        int previewWidth = Math.min(156, Math.max(128, w / 3));
        int previewX = x + w - previewWidth - 8;
        int previewTop = y + 26;
        int previewBottom = y + h - 6;
        drawGlassSurface(g, previewX, previewTop, previewX + previewWidth, previewBottom,
                8, 0x66101D2C, 42, 28);

        if (client.player != null) {
            g.enableScissor(previewX + 2, previewTop + 2,
                    previewX + previewWidth - 2, previewBottom - 2);
            boolean hoveringPreview = inside(mouseX, mouseY, previewX, previewTop,
                    previewWidth, previewBottom - previewTop);
            float previewMouseX = hoveringPreview ? mouseX : previewX + previewWidth / 2.0f;
            float previewMouseY = hoveringPreview ? mouseY : previewTop + (previewBottom - previewTop) * 0.55f;
            InventoryScreen.renderEntityInInventoryFollowsMouse(
                    g, previewX + 2, previewTop + 2,
                    previewX + previewWidth - 2, previewBottom - 2,
                    44, 0.0f, previewMouseX, previewMouseY, client.player
            );
            g.disableScissor();

            ItemStack held = client.player.getMainHandItem();
            String heldName = held.isEmpty() ? "Empty hand" : held.getHoverName().getString();
            ApexEditorComponents.drawText(g, font, "CURRENT HELD ITEM", x + 12, y + 43, ApexTheme.current().textSecondary(), ApexTheme.current());
            if (!held.isEmpty()) g.renderItem(held, x + 13, y + 57);
            int itemTextX = held.isEmpty() ? x + 13 : x + 34;
            int itemTextWidth = Math.max(24, previewX - itemTextX - 16);
            if (font.width(heldName) > itemTextWidth) {
                heldName = font.plainSubstrByWidth(heldName, Math.max(1, itemTextWidth - 4)) + "…";
            }
            ApexEditorComponents.drawText(g, font, heldName, itemTextX, y + 63, ApexTheme.current().textPrimary(), ApexTheme.current());
            ApexEditorComponents.drawText(g, font, "LIVE SKIN PREVIEW", x + 12, y + 91, 0xFF7E91A8, ApexTheme.current());
            ApexEditorComponents.drawText(g, font, "EDIT LIVE adjusts the first-person hand/item.", x + 12, y + 105, 0xFF7E91A8, ApexTheme.current());
        } else {
            ApexEditorComponents.drawText(g, font, "Join a world to preview your skin.", x + 12, y + 57, ApexTheme.current().textSecondary(), ApexTheme.current());
        }
    }

    private boolean clickHudEditorPreview(double mouseX, double mouseY) {
        if (!inside(mouseX, mouseY, hudPreviewCanvasX, hudPreviewCanvasY,
                hudPreviewCanvasW, hudPreviewCanvasH)) return false;
        Minecraft.getInstance().setScreen(new ApexHudEditorScreen(this));
        return true;
    }

    private boolean clickViewmodelEditor(double mouseX, double mouseY) {
        int x = detailX + 14;
        int y = detailY + 68;
        int buttonX = x + detailW - 28 - 92;
        if (!inside(mouseX, mouseY, buttonX, y, 82, 18)) return false;

        Minecraft client = Minecraft.getInstance();
        if (client.player != null && client.options.getCameraType().isFirstPerson()) {
            VisualSettings.viewmodelEditorActive = true;
            client.setScreen(new ApexViewmodelEditorScreen());
        }
        return true;
    }

    private void drawPaletteRow(GuiGraphics g, int mouseX, int mouseY,
                                int x, int y, int width, int selectedColor) {
        int count = PALETTE.length;
        for (int i = 0; i < count; i++) {
            int left = x + i * width / count;
            int right = x + (i + 1) * width / count;
            int cellX = left + 2;
            int cellW = Math.max(1, right - left - 4);
            int color = PALETTE[i];
            boolean selected = color == selectedColor;
            boolean hovered = inside(mouseX, mouseY, cellX, y, cellW, 22);
            ApexEditorComponents.drawSwatch(g, cellX, y + 2,
                    cellW, 18, color, ApexTheme.current(), selected, hovered);
        }
    }

    private void drawStylePalette(GuiGraphics g, int mouseX, int mouseY) {
        int x = detailX + 16;
        int width = detailW - 32;
        ApexTheme theme = ApexTheme.current();
        ApexEditorComponents.drawText(g, font, "ACCENT COLOR", x, detailY + 53,
                theme.textPrimary(), theme);
        drawPaletteRow(g, mouseX, mouseY, x, detailY + 68, width, VisualSettings.accentColor);
        ApexEditorComponents.drawText(g, font, "SECONDARY COLOR", x, detailY + 91,
                theme.textPrimary(), theme);
        drawPaletteRow(g, mouseX, mouseY, x, detailY + 106, width, VisualSettings.secondaryColor);
    }

    private boolean clickStylePalette(double mouseX, double mouseY) {
        int x = detailX + 16;
        int width = detailW - 32;
        int[] ys = {detailY + 68, detailY + 106};
        for (int row = 0; row < 2; row++) {
            for (int i = 0; i < PALETTE.length; i++) {
                int left = x + i * width / PALETTE.length;
                int right = x + (i + 1) * width / PALETTE.length;
                int cellX = left + 2;
                int cellW = Math.max(1, right - left - 4);
                if (inside(mouseX, mouseY, cellX, ys[row], cellW, 22)) {
                    if (row == 0) VisualSettings.accentColor = PALETTE[i];
                    else VisualSettings.secondaryColor = PALETTE[i];
                    ClientConfig.save();
                    return true;
                }
            }
        }
        return false;
    }

    private int maxStyleScroll() {
        return activeLayout != null && activeLayout.tab() == ApexLayoutEngine.Tab.STYLE
                ? activeLayout.maxScroll() : 0;
    }

    private int maxGenericScroll() {
        return activeLayout != null
                && (activeLayout.tab() == ApexLayoutEngine.Tab.VIEWMODEL
                || activeLayout.tab() == ApexLayoutEngine.Tab.MOTION
                || activeLayout.tab() == ApexLayoutEngine.Tab.FREELOOK)
                ? activeLayout.maxScroll() : 0;
    }

    private void drawStyleScrollbar(GuiGraphics g) {
        drawMeasuredScrollbar(g, styleScroll);
    }

    private void drawPresets(GuiGraphics g, int mouseX, int mouseY) {
        int x = detailX + 14;
        int y = detailY + 76;
        int w = detailW - 28;
        for (int slot = 1; slot <= 3; slot++) {
            int cardY = y + (slot - 1) * 72;
            boolean saved = ClientConfig.hasPreset(slot);
            drawGlassSurface(g, x, cardY, x + w, cardY + 60, 9,
                    saved ? 0x8B2A4054 : 0x75131F2D,
                    saved ? 58 : 34, saved ? 38 : 20);
            g.fill(x + 1, cardY + 1, x + w - 1, cardY + 2,
                    withAlpha(slot == 1 ? VisualSettings.accentColor : 0xFFFFFFFF,
                            slot == 1 ? 145 : 35));
            ApexEditorComponents.drawText(g, font, "VISUAL PRESET 0" + slot, x + 10, cardY + 9, ApexTheme.current().textPrimary(), ApexTheme.current());
            ApexEditorComponents.drawText(g, font, saved ? "SAVED SNAPSHOT" : "EMPTY SLOT", x + 10, cardY + 29, saved ? 0xFF9BE7BD : ApexTheme.current().textSecondary(), ApexTheme.current());

            int buttonW = 48;
            int saveX = x + w - buttonW * 2 - 18;
            int loadX = x + w - buttonW - 9;
            drawPresetButton(g, mouseX, mouseY, saveX, cardY + 18, buttonW, 25,
                    "SAVE", true);
            drawPresetButton(g, mouseX, mouseY, loadX, cardY + 18, buttonW, 25,
                    "LOAD", saved);
        }

        int resetY = y + 3 * 72 + 8;
        drawActionCard(g, x, resetY, w, 52, "RESET VISUAL SETTINGS",
                "Restore the default theme, HUD, motion and viewmodel values.", false);
        ApexEditorComponents.drawText(g, font, "Stored locally in config/apex-presets/", x + 2, resetY + 66, ApexTheme.current().textSecondary(), ApexTheme.current());
        ApexEditorComponents.drawText(g, font, "Your active settings continue to autosave.", x + 2, resetY + 81, ApexTheme.current().textSecondary(), ApexTheme.current());
    }

    private void drawPresetButton(GuiGraphics g, int mouseX, int mouseY,
                                  int x, int y, int w, int h, String label, boolean enabled) {
        boolean hovered = inside(mouseX, mouseY, x, y, w, h);
        ApexEditorComponents.drawButton(g, font, x, y, w, h, label, enabled, hovered, false);
    }

    private void drawPerformance(GuiGraphics g, int mouseX, int mouseY) {
        int x = detailX + 14;
        int y = detailY + PERFORMANCE_CONTENT_TOP - performanceScroll;
        int gap = 5;
        int columns = 4;
        int cardW = (detailW - 28 - gap * (columns - 1)) / columns;
        int cardH = 24;
        ApexEditorComponents.drawText(g, font, "OPTIONAL OPTIMIZATION MODS  ·  DETECTED LOCALLY",
                x + 1, y, ApexTheme.current().textSecondary(), ApexTheme.current());

        for (int i = 0; i < PERFORMANCE_MODS.length; i++) {
            int col = i % columns;
            int row = i / columns;
            int cardX = x + col * (cardW + gap);
            int cardY = y + 17 + row * (cardH + gap);
            boolean loaded = PERFORMANCE_MODS_INSTALLED[i];
            ApexEditorComponents.drawCard(g, cardX, cardY, cardW, cardH,
                    ApexTheme.current(), false, loaded);
            String name = PERFORMANCE_MODS[i][0];
            String status = loaded ? "ON" : "—";
            int statusW = font.width(status);
            int maxNameW = Math.max(16, cardW - statusW - 18);
            if (font.width(name) > maxNameW) name = font.plainSubstrByWidth(name, maxNameW);
            ApexEditorComponents.drawText(g, font, name, cardX + 6, cardY + 8,
                    ApexTheme.current().textPrimary(), ApexTheme.current());
            ApexEditorComponents.drawText(g, font, status, cardX + cardW - statusW - 6, cardY + 8,
                    loaded ? ApexTheme.current().textOnAccent() : ApexTheme.current().textSecondary(),
                    ApexTheme.current());
        }

        int current = PerformanceMonitor.latestFps();
        int average = PerformanceMonitor.averageFps();
        int low = PerformanceMonitor.minimumFps();
        String stats = "FPS  " + current + "     AVG  " + average + "     LOW  " + low;
        ApexEditorComponents.drawText(g, font, stats, x + 1, y + 76, ApexTheme.current().textSecondary(), ApexTheme.current());
        drawFpsHistory(g, x, y + 92, detailW - 28, 58);

        String adaptiveState = VisualSettings.adaptiveRenderDistance
                ? "ADAPTIVE DISTANCE: ON" : "ADAPTIVE DISTANCE: OFF";
        ApexEditorComponents.drawText(g, font, adaptiveState, x + 1, y + 155,
                ApexTheme.current().textPrimary(), ApexTheme.current());
        ApexEditorComponents.drawText(g, font, "Profiles adjust Minecraft graphics options; actual FPS gains vary by system.", x + 1, y + 168, ApexTheme.current().textSecondary(), ApexTheme.current());

        int profileY = detailY + PERFORMANCE_PROFILE_TOP - performanceScroll;
        int profileGap = 7;
        int profileW = (detailW - 28 - profileGap * 2) / 3;
        drawProfileCard(g, mouseX, mouseY, x, profileY, profileW, "MAX FPS", "6 / 4 chunks");
        drawProfileCard(g, mouseX, mouseY, x + profileW + profileGap, profileY, profileW,
                "BALANCED", "10 / 6 chunks");
        drawProfileCard(g, mouseX, mouseY, x + (profileW + profileGap) * 2, profileY, profileW,
                "VISUALS", "16 / 10 chunks");
    }

    private void drawFpsHistory(GuiGraphics g, int x, int y, int w, int h) {
        drawGlassSurface(g, x, y, x + w, y + h, 8, 0x78071321, 42, 22);
        ApexEditorComponents.drawText(g, font, "GAMEPLAY FPS HISTORY  ·  30s", x + 8, y + 5,
                ApexTheme.current().textSecondary(), ApexTheme.current());
        int plotX = x + 8;
        int plotY = y + 20;
        int plotW = Math.max(1, w - 16);
        int plotH = Math.max(1, h - 27);
        int count = PerformanceMonitor.sampleCount();
        int scaleMax = Math.max(120, Math.max(VisualSettings.adaptiveTargetFps + 25,
                PerformanceMonitor.maximumFps()));
        int targetY = plotY + plotH - Math.round(
                Math.min(scaleMax, VisualSettings.adaptiveTargetFps) / (float) scaleMax * plotH
        );
        g.fill(plotX, targetY, plotX + plotW, targetY + 1,
                withAlpha(VisualSettings.accentColor, 95));
        for (int i = 0; i < count; i++) {
            int left = plotX + i * plotW / count;
            int right = plotX + (i + 1) * plotW / count;
            int barW = Math.max(1, right - left - 1);
            int fps = PerformanceMonitor.sampleAt(i);
            int barH = Math.max(1, Math.round(Math.min(scaleMax, fps) / (float) scaleMax * (plotH - 2)));
            int color = fps >= VisualSettings.adaptiveTargetFps
                    ? 0xFF77DDB6 : 0xFFFFB66C;
            g.fill(left, plotY + plotH - barH, left + barW,
                    plotY + plotH, withAlpha(color, 210));
        }
    }

    private void drawProfileCard(GuiGraphics g, int mouseX, int mouseY, int x, int y, int w,
                                 String title, String subtitle) {
        boolean hovered = inside(mouseX, mouseY, x, y, w, 42);
        ApexEditorComponents.drawCard(g, x, y, w, 42, ApexTheme.current(), hovered, false);
        g.fill(x + 7, y + 5, x + 9, y + 37,
                withAlpha(VisualSettings.accentColor, hovered ? 230 : 130));
        ApexEditorComponents.drawText(g, font, title, x + 14, y + 8, ApexTheme.current().textPrimary(), ApexTheme.current());
        ApexEditorComponents.drawText(g, font, subtitle, x + 14, y + 23, ApexTheme.current().textSecondary(), ApexTheme.current());
    }

    private void drawActionCard(GuiGraphics g, int x, int y, int w, int h,
                                String title, String subtitle, boolean active) {
        drawGlassSurface(g, x, y, x + w, y + h, 9,
                active ? 0x91233B4F : 0x76192231,
                active ? 62 : 38, 26);
        g.fill(x + 1, y + 1, x + w - 1, y + 2,
                withAlpha(active ? VisualSettings.accentColor : 0xFFFFFFFF, 100));
        ApexEditorComponents.drawText(g, font, title, x + 10, y + 8, active ? ApexTheme.current().textPrimary() : ApexTheme.current().textPrimary(), ApexTheme.current());
        String clipped = font.width(subtitle) > w - 20
                ? font.plainSubstrByWidth(subtitle, w - 24) : subtitle;
        ApexEditorComponents.drawText(g, font, clipped, x + 10, y + 27, ApexTheme.current().textSecondary(), ApexTheme.current());
    }

    private void drawFooter(GuiGraphics g) {
        // The header is intentionally limited to THE APEX and its version.
    }

    private int maxHudScroll() {
        return activeLayout != null && activeLayout.tab() == ApexLayoutEngine.Tab.HUD
                ? activeLayout.maxScroll() : 0;
    }

    private void drawHudScrollbar(GuiGraphics g) {
        drawMeasuredScrollbar(g, hudScroll);
    }

    private int maxPerformanceScroll() {
        return activeLayout != null && activeLayout.tab() == ApexLayoutEngine.Tab.PERFORMANCE
                ? activeLayout.maxScroll() : 0;
    }

    private void drawPerformanceScrollbar(GuiGraphics g) {
        drawMeasuredScrollbar(g, performanceScroll);
    }

    private void drawGenericScrollbar(GuiGraphics g) {
        drawMeasuredScrollbar(g, genericScroll);
    }

    private void drawMeasuredScrollbar(GuiGraphics g, int scroll) {
        if (activeLayout == null || activeLayout.maxScroll() <= 0) return;
        ApexLayoutEngine.Rect viewport = activeLayout.contentViewport();
        ApexLayoutEngine.Rect content = activeLayout.scrollContent();
        ApexEditorComponents.drawScrollbar(g, detailX + detailW - 5,
                viewport.y(), viewport.bottom(), viewport.height(),
                content.height(), scroll, VisualSettings.accentColor);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (rebindingFreelookKey) {
            if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
                rebindingFreelookKey = false;
                controlsDirty = true;
                return true;
            }
            ApexFreelook.setKeyCode(event.key());
            rebindingFreelookKey = false;
            controlsDirty = true;
            Minecraft.getInstance().options.save();
            ClientConfig.save();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY,
                                 double horizontalAmount, double verticalAmount) {
        double virtualMouseX = mouseX / uiScale;
        double virtualMouseY = mouseY / uiScale;
        if (activeLayout == null) return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);

        ApexLayoutEngine.Rect viewport = activeLayout.contentViewport();
        if (!inside(virtualMouseX, virtualMouseY, viewport.x(), viewport.y(),
                viewport.width(), viewport.height())) {
            return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
        }

        int delta = (int) Math.round(verticalAmount * 24.0);
        switch (selectedPage) {
            case 0 -> hudScroll = Math.max(0, Math.min(maxHudScroll(), hudScroll - delta));
            case 1, 2, 3 -> genericScroll = Math.max(0, Math.min(maxGenericScroll(), genericScroll - delta));
            case 5 -> performanceScroll = Math.max(0, Math.min(maxPerformanceScroll(), performanceScroll - delta));
            case 6 -> styleScroll = Math.max(0, Math.min(maxStyleScroll(), styleScroll - delta));
            default -> { return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount); }
        }
        controlsDirty = true;
        return true;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return super.mouseClicked(event, doubleClick);
        }
        double mouseX = event.x() / uiScale;
        double mouseY = event.y() / uiScale;

        int page = pageAt(mouseX, mouseY);
        if (page >= 0) {
            selectedPage = page;
            return true;
        }

        if (selectedPage == 5 && !inside(mouseX, mouseY,
                detailX, detailY + 55, detailW, detailH - 64)) {
            return super.mouseClicked(event, doubleClick);
        }
        if (selectedPage == 1 && clickViewmodelEditor(mouseX, mouseY)) return true;
        if (selectedPage == 0 && clickHudEditorPreview(mouseX, mouseY)) return true;
        if (selectedPage == 0 && !inside(mouseX, mouseY,
                detailX, detailY + HUD_CONTROL_VIEW_TOP, detailW,
                detailH - (HUD_CONTROL_VIEW_TOP + 9))) {
            return super.mouseClicked(event, doubleClick);
        }
        if (selectedPage == 6 && clickStylePalette(mouseX, mouseY)) return true;
        if (selectedPage == 4 && clickPreset(mouseX, mouseY)) return true;
        if (selectedPage == 5 && clickPerformanceProfile(mouseX, mouseY)) return true;

        for (Control control : controls) {
            if (!inside(mouseX, mouseY, control.x(), control.y(), control.w(), control.h())) continue;
            if (control.slider() != null) {
                draggingControl = control;
                draggingMouseX = mouseX;
                updateDraggedSlider(control, draggingMouseX);
            } else if (control.action() != null) {
                control.action().run();
            }
            if (control.slider() == null) controlsDirty = true;
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double offsetX, double offsetY) {
        if (draggingControl != null && event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            draggingMouseX += offsetX / uiScale;
            updateDraggedSlider(draggingControl, draggingMouseX);
            return true;
        }
        return super.mouseDragged(event, offsetX, offsetY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && draggingControl != null) {
            draggingControl = null;
            controlsDirty = true;
            ClientConfig.save();
            Minecraft.getInstance().options.save();
            return true;
        }
        return super.mouseReleased(event);
    }

    private void updateDraggedSlider(Control control, double mouseX) {
        int trackX = control.x() + 147;
        int trackW = Math.max(16, control.w() - 194);
        double amount = Math.max(0.0, Math.min(1.0, (mouseX - trackX) / trackW));
        double value = control.min() + (control.max() - control.min()) * amount;
        control.slider().accept(value);

        // Replace the immutable row snapshot so the thumb/value follows the pointer
        // immediately rather than waiting for mouse release and a full rebuild.
        int index = controls.indexOf(control);
        if (index >= 0) {
            Control updated = new Control(control.x(), control.y(), control.w(), control.h(),
                    control.label(), formatSliderValue(value), value,
                    control.min(), control.max(), control.slider(), control.action());
            controls.set(index, updated);
            draggingControl = updated;
        }
    }

    private boolean clickPerformanceProfile(double mouseX, double mouseY) {
        int x = detailX + 14;
        int y = detailY + PERFORMANCE_PROFILE_TOP - performanceScroll;
        int gap = 7;
        int w = (detailW - 28 - gap * 2) / 3;
        int profile = -1;
        for (int i = 0; i < 3; i++) {
            int cardX = x + i * (w + gap);
            if (inside(mouseX, mouseY, cardX, y, w, 42)) {
                profile = i;
                break;
            }
        }
        if (profile < 0) return false;

        Minecraft client = Minecraft.getInstance();
        VisualSettings.adaptiveRenderDistance = false;
        switch (profile) {
            case 0 -> {
                client.options.renderDistance().set(6);
                client.options.simulationDistance().set(4);
                client.options.entityDistanceScaling().set(0.75);
                client.options.framerateLimit().set(260);
                client.options.enableVsync().set(false);
                client.options.cloudStatus().set(CloudStatus.OFF);
                client.options.particles().set(ParticleStatus.MINIMAL);
                client.options.entityShadows().set(false);
                client.options.ambientOcclusion().set(false);
            }
            case 1 -> {
                client.options.renderDistance().set(10);
                client.options.simulationDistance().set(6);
                client.options.entityDistanceScaling().set(1.0);
                client.options.framerateLimit().set(144);
                client.options.enableVsync().set(false);
                client.options.cloudStatus().set(CloudStatus.FAST);
                client.options.particles().set(ParticleStatus.DECREASED);
                client.options.entityShadows().set(false);
                client.options.ambientOcclusion().set(true);
            }
            case 2 -> {
                client.options.renderDistance().set(16);
                client.options.simulationDistance().set(10);
                client.options.entityDistanceScaling().set(1.5);
                client.options.framerateLimit().set(165);
                client.options.enableVsync().set(true);
                client.options.cloudStatus().set(CloudStatus.FANCY);
                client.options.particles().set(ParticleStatus.ALL);
                client.options.entityShadows().set(true);
                client.options.ambientOcclusion().set(true);
            }
            default -> { return false; }
        }
        client.options.save();
        ClientConfig.save();
        controlsDirty = true;
        return true;
    }

    private boolean clickPreset(double mouseX, double mouseY) {
        int x = detailX + 14;
        int y = detailY + 76;
        int w = detailW - 28;
        int buttonW = 48;
        for (int slot = 1; slot <= 3; slot++) {
            int cardY = y + (slot - 1) * 72;
            int saveX = x + w - buttonW * 2 - 18;
            int loadX = x + w - buttonW - 9;
            if (inside(mouseX, mouseY, saveX, cardY + 18, buttonW, 25)) {
                ClientConfig.savePreset(slot);
                return true;
            }
            if (inside(mouseX, mouseY, loadX, cardY + 18, buttonW, 25)
                    && ClientConfig.hasPreset(slot)) {
                ClientConfig.loadPreset(slot);
                return true;
            }
        }

        int resetY = y + 3 * 72 + 8;
        if (inside(mouseX, mouseY, x, resetY, w, 52)) {
            VisualSettings.setTheme(0);
            VisualSettings.hudEnabled = true;
            VisualSettings.hudBackground = false;
            VisualSettings.hudDynamicColor = true;
            VisualSettings.hudFade = true;
            VisualSettings.hudShowFps = true;
            VisualSettings.hudShowCoordinates = true;
            VisualSettings.hudShowPing = true;
            VisualSettings.hudShowWorldTime = false;
            VisualSettings.hudShowBiome = false;
            VisualSettings.customCrosshairEnabled = false;
            VisualSettings.crosshairStyle = 1;
            VisualSettings.crosshairSize = 7.0f;
            VisualSettings.crosshairGap = 2.0f;
            VisualSettings.crosshairThickness = 2.0f;
            VisualSettings.crosshairOpacity = 1.0f;
            VisualSettings.hudOpacity = 0.72f;
            VisualSettings.hudScale = 1.0f;
            VisualSettings.hudX = 14;
            VisualSettings.hudY = 14;
            VisualSettings.hudFpsX = 14;
            VisualSettings.hudFpsY = 14;
            VisualSettings.hudFpsScale = 1.0f;
            VisualSettings.hudCoordinatesX = 14;
            VisualSettings.hudCoordinatesY = 34;
            VisualSettings.hudCoordinatesScale = 1.0f;
            VisualSettings.hudPingX = 14;
            VisualSettings.hudPingY = 54;
            VisualSettings.hudPingScale = 1.0f;
            VisualSettings.hudWorldTimeX = 14;
            VisualSettings.hudWorldTimeY = 74;
            VisualSettings.hudWorldTimeScale = 1.0f;
            VisualSettings.hudBiomeX = 14;
            VisualSettings.hudBiomeY = 94;
            VisualSettings.hudBiomeScale = 1.0f;
            VisualSettings.resetHudElements();
            VisualSettings.animationsEnabled = true;
            VisualSettings.reducedMotion = false;
            VisualSettings.surfaceTone = 1;
            VisualSettings.surfaceHue = 214.0f;
            VisualSettings.surfaceLightness = 0.20f;
            VisualSettings.cornerRadiusMode = 1;
            VisualSettings.shadowDepth = 0.75f;
            VisualSettings.textSizeMode = 1;
            VisualSettings.uiDensity = 1;
            VisualSettings.uiScaleAuto = true;
            VisualSettings.uiScale = 1.0f;
            VisualSettings.selfAuraEnabled = false;
            VisualSettings.auraAnimationSpeed = 1.5f;
            VisualSettings.selfAuraIntensity = 0.65f;
            VisualSettings.animationSpeed = 1.0f;
            VisualSettings.adaptiveRenderDistance = false;
            VisualSettings.adaptiveTargetFps = 120;
            VisualSettings.adaptiveMinRenderDistance = 4;
            VisualSettings.adaptiveMaxRenderDistance = 16;
            VisualSettings.viewmodelX = 0.0f;
            VisualSettings.viewmodelY = 0.0f;
            VisualSettings.viewmodelZ = 0.0f;
            VisualSettings.viewmodelRotationX = 0.0f;
            VisualSettings.viewmodelRotationY = 0.0f;
            VisualSettings.viewmodelRotationZ = 0.0f;
            VisualSettings.viewmodelScale = 1.0f;
            VisualSettings.offhandViewmodelX = 0.0f;
            VisualSettings.offhandViewmodelY = 0.0f;
            VisualSettings.offhandViewmodelZ = 0.0f;
            VisualSettings.offhandViewmodelRotationX = 0.0f;
            VisualSettings.offhandViewmodelRotationY = 0.0f;
            VisualSettings.offhandViewmodelRotationZ = 0.0f;
            VisualSettings.offhandViewmodelScale = 1.0f;
            VisualSettings.swingIntensity = 0.75f;
            Minecraft.getInstance().options.cloudStatus().set(CloudStatus.FANCY);
            Minecraft.getInstance().options.particles().set(ParticleStatus.ALL);
            ClientConfig.save();
            Minecraft.getInstance().options.save();
            return true;
        }
        return false;
    }

    private int pageAt(double mouseX, double mouseY) {
        if (!inside(mouseX, mouseY, sidebarX, sidebarY,
                sidebarW, PAGES.length * (SIDEBAR_ROW_HEIGHT + SIDEBAR_ROW_GAP) - SIDEBAR_ROW_GAP)) {
            return -1;
        }
        int stride = SIDEBAR_ROW_HEIGHT + SIDEBAR_ROW_GAP;
        int index = (int) ((mouseY - sidebarY) / stride);
        if (index < 0 || index >= PAGES.length) return -1;
        int rowY = sidebarY + index * stride;
        return inside(mouseX, mouseY, sidebarX, rowY, sidebarW, SIDEBAR_ROW_HEIGHT) ? index : -1;
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private static void drawGlassSurface(GuiGraphics g, int x1, int y1, int x2, int y2,
                                          int radius, int fill, int rimAlpha, int highlightAlpha) {
        ApexEditorComponents.drawSurface(g, x1, y1, x2, y2,
                ApexTheme.current(), VisualSettings.accentColor, VisualSettings.secondaryColor,
                false, false, false);
    }

    private static void round(GuiGraphics g, int x1, int y1, int x2, int y2,
                              int radius, int color) {
        ApexEditorComponents.drawRounded(g, x1, y1, x2, y2, radius, color);
    }

    private static int blendRgb(int from, int to, float amount) {
        float t = Math.max(0.0f, Math.min(1.0f, amount));
        int r = Math.round(((from >>> 16) & 255) * (1.0f - t) + ((to >>> 16) & 255) * t);
        int g = Math.round(((from >>> 8) & 255) * (1.0f - t) + ((to >>> 8) & 255) * t);
        int b = Math.round((from & 255) * (1.0f - t) + (to & 255) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static int withAlpha(int color, int alpha) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (color & 0x00FFFFFF);
    }

    @Override
    public void onClose() {
        ClientConfig.save();
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}