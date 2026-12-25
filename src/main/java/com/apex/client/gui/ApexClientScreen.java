package com.apex.client.gui;

import com.apex.client.ApexAuraStyle;
import com.apex.client.ApexHud;
import com.apex.client.ApexScreenshotGallery;
import com.apex.client.ApexProfileManager;
import com.apex.client.ApexCaptureTools;
import com.apex.client.ApexFlashbackIntegration;
import com.apex.client.ApexCinematicCamera;
import com.apex.client.VisualSettings;
import com.apex.client.HudElementId;
import com.apex.client.HudElementSettings;
import com.apex.client.ApexCrosshair;
import com.apex.client.config.ClientConfig;
import com.apex.client.optimization.PerformanceMonitor;
import com.apex.client.optimization.ApexPerformanceProfile;
import com.apex.client.optimization.ConnectionDiagnostics;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.TextureFilteringMethod;
import net.minecraft.client.PrioritizeChunkUpdates;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.input.KeyEvent;
import com.apex.client.ApexFreeLook;
import com.apex.client.ApexSnapLook;
import com.apex.client.ApexFreecam;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.function.DoubleConsumer;

public final class ApexClientScreen extends Screen {
    private static final Logger LOGGER = LoggerFactory.getLogger(ApexClientScreen.class);

    /*
     * Screen.font is final and captures the font during the Screen constructor.
     * Keep a separate live reference so a screen created while the font is being
     * initialized or reloaded can recover before its first text draw.
     */
    private final Screen returnScreen;
    private Font font;
    private boolean missingFontLogged;
    private enum ColorDragMode { NONE, SATURATION_BRIGHTNESS, HUE, RED, GREEN, BLUE }

    private static final int PERFORMANCE_BODY_TOP = 55;
    private static final int PERFORMANCE_CONTENT_TOP = 61;
    private static final int PERFORMANCE_PROFILE_TOP = 228;
    private static final int PERFORMANCE_CONTROL_COUNT = 25;
    private static final int PERFORMANCE_CONTROLS_TOP = 280;
    private static final int PERFORMANCE_ROW_HEIGHT = 23;
    private static final int PERFORMANCE_ROW_GAP = ApexUiMetrics.DENSE_CONTROL_GAP;
    private static final int HUD_CONTROL_TOP = 205;
    private static final int HUD_CONTROL_VIEW_TOP = 197;
    private static final int HUD_CONTROL_ROW_HEIGHT = 21;
    private static final int HUD_CONTROL_ROW_GAP = 1;
    private static final int HUD_CONTROL_COUNT = 20;
    private static final int MOTION_CONTROL_TOP = 124;
    private static final int MOTION_CONTROL_ROW_HEIGHT = 23;
    private static final int MOTION_CONTROL_ROW_GAP = 2;
    private static final int MOTION_CONTROL_COUNT = 24;
    private static final int MAX_CACHED_CORNER_RADIUS = 64;
    private static final int[][] ROUND_CORNER_INSETS = buildRoundCornerInsets();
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
    private static final Page[] PAGES = {
            new Page("HUD", "Edit every on-screen HUD element", Items.COMPASS),
            new Page("STYLE", "Customize accents and Soft UI surfaces", Items.RED_DYE),
            new Page("VIEWMODEL", "Tune the first-person hand and item", Items.SPYGLASS),
            new Page("MOTION & UI", "Tune movement, animations and effects", Items.CLOCK),
            new Page("TOOLS", "Presets, saved servers, screenshots and replays", Items.BOOK),
            new Page("PERFORMANCE", "Tune render load and inspect optimization support", Items.REDSTONE),
            new Page("SCREENSHOTS", "Browse recent screenshots and open saved images", Items.PAINTING)
    };

    private static final ItemStack[] PAGE_ICON_STACKS = createPageIconStacks();

    private static ItemStack[] createPageIconStacks() {
        ItemStack[] stacks = new ItemStack[PAGES.length];
        for (int i = 0; i < PAGES.length; i++) {
            stacks[i] = new ItemStack(PAGES[i].icon());
        }
        return stacks;
    }

    // Precomputed immutable scanlines keep expensive geometry math out of the render loop.

    private record Page(String title, String subtitle, Item icon) {}
    private record Control(int x, int y, int w, int h, String label, String value,
                           double current, double min, double max,
                           DoubleConsumer slider, Runnable action) {}

    private final List<Control> controls = new ArrayList<>();
    private boolean controlsDirty = true;
    private int controlsPage = -1;
    private int selectedPage;
    private boolean showClassicThemeLibrary = true;
    private float uiScale = 1.0f;
    private int panelX, panelY, panelW, panelH;
    private int detailX, detailY, detailW, detailH;
    private boolean selectedSecondaryColor;
    private boolean hexInputFocused;
    private String hexInputBuffer = "";
    private float colorHue;
    private float colorSaturation = 1.0f;
    private float colorBrightness = 1.0f;
    private int savedPrimaryColor = 0xFFE50914;
    private int savedSecondaryColor = 0xFFA8000B;
    private boolean colorSnapshotsInitialized;
    private ColorDragMode colorDragMode = ColorDragMode.NONE;
    private double colorDragX;
    private double colorDragY;
    private long lastFrameNanos;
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
    private int motionScroll;
    private int toolsScroll;
    private int screenshotScroll;
    private boolean waitingForSnaplookKey;
    private boolean waitingForFreelookKey;
    private boolean waitingForFreelookToggleKey;
    private boolean waitingForFreecamKey;
    private boolean waitingForFreecamMovementKey;
    private boolean snaplookKeyConflict;
    private boolean freelookKeyConflict;
    private boolean freelookToggleKeyConflict;
    private boolean freecamKeyConflict;
    private boolean freecamMovementKeyConflict;

    public ApexClientScreen() {
        this(null);
    }

    /** Opens the feature GUI over a parent canvas and returns to it when closed. */
    public ApexClientScreen(Screen returnScreen) {
        super(Component.literal("The Apex v" + FabricLoader.getInstance().getModContainer("apex")
                .map(container -> container.getMetadata().getVersion().getFriendlyString()).orElse("0.12.1")));
        this.returnScreen = returnScreen;
    }

    public Screen returnScreen() {
        return returnScreen;
    }

    @Override
    protected void init() {
        refreshUiFont();
        float availableWidth = Math.max(1.0f, width - 16.0f);
        float availableHeight = Math.max(1.0f, height - 16.0f);
        uiScale = Math.max(0.10f, Math.min(1.0f,
                Math.min(availableWidth / 1040.0f, availableHeight / 660.0f)));

        int virtualWidth = Math.max(1, (int) Math.ceil(width / uiScale));
        int virtualHeight = Math.max(1, (int) Math.ceil(height / uiScale));
        panelW = Math.min(1040, virtualWidth - 28);
        panelH = Math.min(660, virtualHeight - 28);
        panelX = (virtualWidth - panelW) / 2;
        panelY = (virtualHeight - panelH) / 2;
        // One consistent sidebar layout replaces the radial wheel and legacy top tabs.
        detailX = panelX + 204;
        detailY = panelY + 70;
        detailW = panelW - 222;
        detailH = panelH - 88;

        if (!colorSnapshotsInitialized) {
            savedPrimaryColor = VisualSettings.accentColor;
            savedSecondaryColor = VisualSettings.secondaryColor;
            colorSnapshotsInitialized = true;
            syncActiveColorModel();
        }
        performanceScroll = Math.min(performanceScroll, maxPerformanceScroll());
        hudScroll = Math.min(hudScroll, maxHudScroll());
        motionScroll = Math.min(motionScroll, maxMotionScroll());
        toolsScroll = Math.min(toolsScroll, maxToolsScroll());
        screenshotScroll = Math.min(screenshotScroll, maxScreenshotScroll());
        ApexScreenshotGallery.refresh(Minecraft.getInstance());
        controlsDirty = true;
        controlsPage = -1;
        lastFrameNanos = System.nanoTime();
        transition = 0.0f;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        // Blur is optional because it costs GPU time on lower-end systems.
        // Acrylic and translucent panels are shader-free; Frosted can use Minecraft's menu blur.
        boolean vanillaBlur = VisualSettings.glassBlur && !VisualSettings.lightweightUi;
        if (vanillaBlur) {
            Minecraft client = Minecraft.getInstance();
            var blurOption = client.options.menuBackgroundBlurriness();
            int previousBlur = blurOption.get();
            try {
                blurOption.set(Math.min(6, Math.round(VisualSettings.glassBlurStrength / 10.0f)));
                super.renderBackground(graphics, mouseX, mouseY, delta);
            } finally {
                blurOption.set(previousBlur);
            }
        }
        // Keep the sampled world visible through transparent materials; dense themes get a darker base.
        int tint = switch (ApexTheme.current().index()) {
            case 12 -> 0x26050A14; // Frosted haze remains the material's primary backing.
            case 3, 4 -> 0x20050A14; // Liquid Glass / Glassmorphism expose more of the scene.
            case 10 -> 0x4D050A14; // Aurora keeps a darker, but still visible, world base.
            case 11 -> 0x52050A14; // Holographic contrast layer.
            case 5 -> 0x8C050A14; // Neumorphic cards need a stable backing.
            default -> VisualSettings.glassBlur && VisualSettings.glassBlurStrength > 0
                    ? 0x79050A14 : 0x9A050A14;
        };
        graphics.fill(0, 0, width, height, tint);
    }

    private boolean refreshUiFont() {
        Font liveFont = Minecraft.getInstance().font;
        if (liveFont != null) {
            font = liveFont;
            missingFontLogged = false;
            return true;
        }
        if (!missingFontLogged) {
            LOGGER.warn("Apex GUI skipped a frame because Minecraft's live font is not ready yet; it will retry next frame.");
            missingFontLogged = true;
        }
        return false;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        if (!refreshUiFont()) {
            graphics.fill(0, 0, width, height, 0xFF050A14);
            return;
        }
        int virtualMouseX = Math.round(mouseX / uiScale);
        int virtualMouseY = Math.round(mouseY / uiScale);
        graphics.pose().pushMatrix();
        graphics.pose().scale(uiScale, uiScale);

        long now = System.nanoTime();
        float frameDelta = Math.max(0.0f, Math.min(0.05f, (now - lastFrameNanos) / 1_000_000_000.0f));
        frameDeltaSeconds = frameDelta;
        lastFrameNanos = now;
        float speed = (!VisualSettings.animationsEnabled || VisualSettings.reducedMotion)
                ? 20.0f : 9.0f * VisualSettings.animationSpeed;
        transition = Math.min(1.0f, transition + frameDelta * speed);

        // Hover is visual-only. A page changes only in mouseClicked().
        if (lastSelectedPage != selectedPage) {
            if (lastSelectedPage >= 0 && VisualSettings.animationsEnabled
                    && !VisualSettings.reducedMotion) {
                pageTransition = 0.0f;
            }
            lastSelectedPage = selectedPage;
        }
        float pageSpeed = (!VisualSettings.animationsEnabled || VisualSettings.reducedMotion)
                ? 100.0f : 8.5f * VisualSettings.animationSpeed;
        pageTransition = Math.min(1.0f, pageTransition + frameDelta * pageSpeed);

        drawBackdrop(graphics, now);
        drawHeader(graphics, now);
        drawSidebarNav(graphics, virtualMouseX, virtualMouseY);
        drawDetailPanel(graphics, virtualMouseX, virtualMouseY, now);
        if (pageTransition < 1.0f) {
            int coverAlpha = Math.round((1.0f - pageTransition) * (1.0f - pageTransition) * 125.0f);
            round(graphics, detailX, detailY, detailX + detailW, detailY + detailH,
                    15, withAlpha(0xFF050A14, coverAlpha));
        }
        drawFooter(graphics);

        if (transition < 1.0f && !VisualSettings.reducedMotion) {
            graphics.fill(panelX, panelY, panelX + panelW, panelY + panelH,
                    withAlpha(0xFF050A14, Math.round((1.0f - transition) * 90.0f)));
        }
        // Render ornaments last so the header, navigation and content panels cannot cover them.
        drawFloatingOrnaments(graphics, now, ApexTheme.current());
        graphics.pose().popMatrix();
    }

    private void drawBackdrop(GuiGraphics g, long now) {
        ApexTheme theme = ApexTheme.current();
        ApexEditorComponents.drawSurface(g, panelX, panelY, panelX + panelW, panelY + panelH,
                theme, VisualSettings.accentColor, VisualSettings.secondaryColor,
                false, false, false, false);
        int separator = withAlpha(theme.specularColor(),
                Math.max(18, Math.min(78, theme.specularAlpha() / 3)));
        if (theme.index() != 10) {
            g.fill(panelX + 24, panelY + 57, panelX + panelW - 24, panelY + 58, separator);
            g.fill(panelX + 24, panelY + 57, panelX + 150, panelY + 58,
                    withAlpha(VisualSettings.accentColor, theme.index() == 5 ? 210 : 160));
        }
        if (theme.index() == 0 || theme.index() == 10 || theme.index() == 11) {
            boolean animated = VisualSettings.animationsEnabled && !VisualSettings.reducedMotion;
            float pulse = animated
                    ? 0.5f + 0.5f * (float) Math.sin(now / 1_100_000_000.0) : 0.5f;
            int glow = withAlpha(VisualSettings.accentColor, Math.round(22 + pulse * 20));
            g.fill(panelX + 3, panelY + 4, panelX + 5, panelY + panelH - 4, glow);
            g.fill(panelX + panelW - 5, panelY + 4, panelX + panelW - 3, panelY + panelH - 4,
                    withAlpha(VisualSettings.secondaryColor, Math.round(14 + pulse * 14)));
            int sweepWidth = Math.min(112, Math.max(24, panelW / 8));
            int sweepRange = Math.max(1, panelW - sweepWidth - 48);
            float sweepPhase = animated ? (now % 3_200_000_000L) / 3_200_000_000.0f : 0.5f;
            int sweepX = panelX + 24 + Math.round(sweepPhase * sweepRange);
            round(g, sweepX, panelY + 1, sweepX + sweepWidth, panelY + 3, 2,
                    withAlpha(theme.specularColor(), Math.round(42 + pulse * 24)));
        }
    }

    /** Theme-specific Minecraft item ornaments sit directly on the frame, like the 0.9.1 reference UI. */
    private void drawFloatingOrnaments(GuiGraphics g, long now, ApexTheme theme) {
        // Keep the decorations visible even with Lightweight UI enabled; only their animation/glow is reduced.
        boolean animated = VisualSettings.animationsEnabled
                && !VisualSettings.reducedMotion && !VisualSettings.lightweightUi;
        int virtualWidth = Math.max(1, (int) Math.ceil(width / (double) uiScale));
        int virtualHeight = Math.max(1, (int) Math.ceil(height / (double) uiScale));
        int[][] anchors = {
                {panelX + panelW / 3 - 8, panelY + 2},
                {panelX + (panelW * 2) / 3 - 8, panelY + 2},
                {panelX - 8, panelY + panelH / 3},
                {panelX + panelW - 8, panelY + panelH / 3},
                {panelX - 8, panelY + (panelH * 2) / 3},
                {panelX + panelW - 8, panelY + (panelH * 2) / 3},
                {panelX + panelW / 3 - 8, panelY + panelH - 21},
                {panelX + (panelW * 2) / 3 - 8, panelY + panelH - 21}
        };

        for (int i = 0; i < anchors.length; i++) {
            int x = anchors[i][0];
            int y = anchors[i][1];
            if (animated) {
                y += Math.round((float) Math.sin(now / 850_000_000.0 + i * 1.17) * 2.5f);
            }
            if (x < 2 || y < 2 || x + 16 > virtualWidth - 2 || y + 16 > virtualHeight - 2) {
                continue;
            }

            if (!VisualSettings.lightweightUi) {
                int halo = withAlpha(VisualSettings.accentColor, animated ? 46 : 32);
                round(g, x - 3, y - 3, x + 19, y + 19, 7, halo);
            }
            g.renderItem(new ItemStack(ApexClassicTheme.ornamentItem(theme.index(), i)), x, y);
        }
    }

    private void drawHeader(GuiGraphics g, long now) {
        ApexTheme theme = ApexTheme.current();
        ApexEditorComponents.drawTextScaled(g, font, "THE APEX", panelX + 24, panelY + 17,
                1.24f, theme.textPrimary(), theme);
        String version = "v" + FabricLoader.getInstance().getModContainer("apex")
                .map(container -> container.getMetadata().getVersion().getFriendlyString()).orElse("0.12.1");
        ApexEditorComponents.drawText(g, font, version,
                panelX + panelW - font.width(version) - 26, panelY + 22,
                theme.textSecondary(), theme);
    }



    private void drawSidebarNav(GuiGraphics g, int mouseX, int mouseY) {
        ApexTheme theme = ApexTheme.current();
        int x = panelX + 14;
        int y = panelY + 72;
        int w = 174;
        int bottom = panelY + panelH - 16;
        ApexEditorComponents.drawSurface(g, x, y, x + w, bottom, theme,
                VisualSettings.accentColor, VisualSettings.secondaryColor,
                false, false, false, false);
        for (int i = 0; i < PAGES.length; i++) {
            int itemY = y + 10 + i * 68;
            int itemH = 56;
            boolean active = i == selectedPage;
            boolean hovered = inside(mouseX, mouseY, x + 8, itemY, w - 16, itemH);
            ApexEditorComponents.drawSurface(g, x + 8, itemY, x + w - 8, itemY + itemH,
                    theme, VisualSettings.accentColor, VisualSettings.secondaryColor,
                    hovered, false, active, false);
            if (active) {
                ApexEditorComponents.drawRounded(g, x + 8, itemY + 9,
                        x + 11, itemY + itemH - 9, 2,
                        withAlpha(VisualSettings.accentColor, 245));
                g.fillGradient(x + 18, itemY + itemH - 3,
                        x + w - 18, itemY + itemH - 2,
                        withAlpha(VisualSettings.accentColor, 150),
                        withAlpha(VisualSettings.secondaryColor, 190));
            }
            g.pose().pushMatrix();
            g.pose().translate(x + 19, itemY + 18);
            g.renderItem(PAGE_ICON_STACKS[i], 0, 0);
            g.pose().popMatrix();

            String title = PAGES[i].title();
            ApexEditorComponents.drawText(g, font, title, x + 46, itemY + 12,
                    active ? theme.textPrimary() : theme.textSecondary(), theme);
            String subtitle = PAGES[i].subtitle();
            int maxWidth = w - 58;
            if (font.width(subtitle) > maxWidth) subtitle = font.plainSubstrByWidth(subtitle, maxWidth);
            ApexEditorComponents.drawText(g, font, subtitle, x + 46, itemY + 29,
                    theme.textMuted(), theme);
        }
        ApexEditorComponents.drawText(g, font, "APEX VISUALS", x + 17, bottom - 25,
                theme.textMuted(), theme);
    }

    private void drawDetailPanel(GuiGraphics g, int mouseX, int mouseY, long now) {
        int right = detailX + detailW;
        ApexEditorComponents.drawSurface(g, detailX, detailY, right, detailY + detailH,
                ApexTheme.current(), VisualSettings.accentColor, VisualSettings.secondaryColor,
                false, false, false);
        g.fill(detailX + 13, detailY + 13, detailX + 15, detailY + 43,
                withAlpha(VisualSettings.accentColor, 220));
        Page page = PAGES[selectedPage];
        ApexEditorComponents.drawText(g, font, page.title(), detailX + 25, detailY + 14,
                ApexTheme.current().textPrimary(), ApexTheme.current());
        ApexEditorComponents.drawText(g, font, page.subtitle(), detailX + 25, detailY + 29,
                ApexTheme.current().textSecondary(), ApexTheme.current());
        if (selectedPage == 4) {
            int buttonW = 90;
            int gap = 8;
            int toolsHeaderRight = detailX + detailW - 12;
            drawPresetButton(g, mouseX, mouseY, toolsHeaderRight - buttonW * 2 - gap,
                    detailY + 11, buttonW, 27, "SERVER LIST", true);
            drawPresetButton(g, mouseX, mouseY, toolsHeaderRight - buttonW,
                    detailY + 11, buttonW, 27, "PROFILES", true);
        } else if (selectedPage == 6) {
            int buttonW = 88;
            int gap = 8;
            int galleryHeaderRight = detailX + detailW - 12;
            drawPresetButton(g, mouseX, mouseY, galleryHeaderRight - buttonW * 2 - gap,
                    detailY + 11, buttonW, 27, "REFRESH", true);
            drawPresetButton(g, mouseX, mouseY, galleryHeaderRight - buttonW,
                    detailY + 11, buttonW, 27, "OPEN FOLDER", true);
        }

        // One outer clip applies to every tab, including pages with previews or preset cards.
        // Nested clips below further restrict scrollable controls without allowing texture bleed.
        g.enableScissor(detailX + 2, detailY + 54,
                detailX + detailW - 2, detailY + detailH - 8);
        if (selectedPage == 3) {
            drawAuraStylePreview(g, now);
            ensureControlsBuilt();
            drawControls(g, mouseX, mouseY);
            drawMotionScrollbar(g);
        } else if (selectedPage == 1) {
            drawStyleCustomizer(g, mouseX, mouseY, now);
        } else if (selectedPage == 4) {
            ensureControlsBuilt();
            drawPresets(g, mouseX, mouseY);
            drawToolsScrollbar(g);
        } else if (selectedPage == 6) {
            drawScreenshotGallery(g, mouseX, mouseY);
            drawScreenshotScrollbar(g);
        } else if (selectedPage == 5) {
            int clipTop = detailY + 55;
            int clipBottom = detailY + detailH - 9;
            g.enableScissor(detailX + 2, clipTop, detailX + detailW - 2, clipBottom);
            drawPerformance(g, mouseX, mouseY);
            ensureControlsBuilt();
            drawControls(g, mouseX, mouseY);
            g.disableScissor();
            drawPerformanceScrollbar(g);
        } else if (selectedPage == 0) {
            drawHudEditorPreview(g, mouseX, mouseY);
            g.enableScissor(detailX + 2, detailY + HUD_CONTROL_VIEW_TOP,
                    detailX + detailW - 2, detailY + detailH - 9);
            ensureControlsBuilt();
            drawControls(g, mouseX, mouseY);
            g.disableScissor();
            drawHudScrollbar(g);
        } else {
            if (selectedPage == 2) drawViewmodelPreview(g, mouseX, mouseY, now);
            ensureControlsBuilt();
            drawControls(g, mouseX, mouseY);
        }
        g.disableScissor();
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
        float phase = VisualSettings.animationsEnabled && !VisualSettings.reducedMotion
                && !VisualSettings.lightweightUi ? (now % 3000L) / 3000.0f : 0.5f;
        int accent = style == ApexAuraStyle.GOLD_REDEMPTION ? 0xFFFFD36B
                : style == ApexAuraStyle.DARK_CELESTIA ? 0xFF9A79D8
                : style == ApexAuraStyle.GLASS_FORM ? 0xFFBFEFFF
                : style == ApexAuraStyle.PRISM_SERAPH ? 0xFF9C83FF
                : style == ApexAuraStyle.SOLAR_BLOOM ? 0xFFFF9C2E
                : style == ApexAuraStyle.NEBULA_DRIFT ? 0xFF777CFF : VisualSettings.accentColor;
        int secondary = style == ApexAuraStyle.GOLD_REDEMPTION ? 0xFFFFF2B0
                : style == ApexAuraStyle.DARK_CELESTIA ? 0xFF3C285C
                : style == ApexAuraStyle.GLASS_FORM ? 0xFF72CDE6
                : style == ApexAuraStyle.PRISM_SERAPH ? 0xFF5CE8EB
                : style == ApexAuraStyle.SOLAR_BLOOM ? 0xFFFFE7A3
                : style == ApexAuraStyle.NEBULA_DRIFT ? 0xFF3B2B78 : VisualSettings.secondaryColor;
        switch (style) {
            case RINGS -> {
                drawPreviewRing(g, cx, cy, 22, 2, withAlpha(accent, 215), phase);
                drawPreviewRing(g, cx, cy, 15, 2, withAlpha(secondary, 215), -phase);
                drawPreviewRing(g, cx, cy, 8, 2, withAlpha(accent, 220), phase * 0.7f);
            }
            case GOLD_REDEMPTION -> {
                // Larger gold aurora bands around the feet, with a thicker neon halo overhead.
                drawPreviewRing(g, cx, cy + 12, 22, 3, withAlpha(0xFFFF8A20, 170), phase);
                drawPreviewRing(g, cx, cy + 12, 17, 2, withAlpha(accent, 225), -phase * 0.8f);
                drawPreviewRing(g, cx, cy - 14, 18, 4, withAlpha(secondary, 255), phase);
                drawPreviewRing(g, cx, cy - 14, 15, 2, withAlpha(0xFFFFF8D5, 245), -phase);
                for (int i = 0; i < 3; i++) {
                    float a = phase * 6.28f + i * 2.094f;
                    int x0 = cx + Math.round((float) Math.cos(a) * 8);
                    int x1 = cx + Math.round((float) Math.cos(a + 1.5f) * 14);
                    int y0 = cy + 7 - i * 8;
                    int y1 = y0 - 5;
                    g.fill(x0 - 1, y0, x0 + 2, y0 + 2, withAlpha(accent, 230));
                    g.fill(x1 - 1, y1, x1 + 2, y1 + 2, withAlpha(secondary, 230));
                }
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
            case GLASS_FORM -> {
                // Tiny model silhouette: translucent cyan glass body, no surrounding rings.
                ApexEditorComponents.drawRounded(g, cx - 5, cy - 25, cx + 5, cy - 15,
                        4, withAlpha(0xFFBDEEFF, 112));
                ApexEditorComponents.drawRounded(g, cx - 8, cy - 14, cx + 8, cy + 5,
                        5, withAlpha(0xFF73CDE4, 92));
                ApexEditorComponents.drawRounded(g, cx - 13, cy - 13, cx - 8, cy + 4,
                        3, withAlpha(0xFF8BDCF0, 78));
                ApexEditorComponents.drawRounded(g, cx + 8, cy - 13, cx + 13, cy + 4,
                        3, withAlpha(0xFF8BDCF0, 78));
                ApexEditorComponents.drawRounded(g, cx - 7, cy + 6, cx - 1, cy + 22,
                        3, withAlpha(0xFF75CBE7, 88));
                ApexEditorComponents.drawRounded(g, cx + 1, cy + 6, cx + 7, cy + 22,
                        3, withAlpha(0xFF75CBE7, 88));
                int shine = withAlpha(0xFFFFFFFF, 215);
                g.fill(cx - 3, cy - 23, cx - 1, cy - 17, shine);
                g.fill(cx - 5, cy - 10, cx - 3, cy + 2, withAlpha(0xFFE5FBFF, 190));
                g.fill(cx + 5, cy - 10, cx + 7, cy - 2, withAlpha(0xFFE5FBFF, 155));
                g.fill(cx - 5, cy + 8, cx - 3, cy + 18, withAlpha(0xFFFFFFFF, 175));
            }
            case PRISM_SERAPH -> {
                ApexEditorComponents.drawRounded(g, cx - 7, cy - 22, cx + 7, cy + 21,
                        6, withAlpha(0xFF5241A7, 115));
                for (int i = 0; i < 3; i++) {
                    int y0 = cy + 15 - i * 14;
                    g.fill(cx - 21 + i * 3, y0 - 2, cx + 18 - i * 3, y0,
                            withAlpha(i == 1 ? secondary : accent, 220));
                }
                drawPreviewRing(g, cx, cy - 18, 16, 2, withAlpha(0xFFE4F9FF, 230), phase);
                g.fill(cx - 22, cy - 19, cx - 12, cy - 16, withAlpha(0xFF66DFFF, 190));
                g.fill(cx + 12, cy - 19, cx + 22, cy - 16, withAlpha(0xFFFF7BD9, 190));
            }
            case SOLAR_BLOOM -> {
                ApexEditorComponents.drawRounded(g, cx - 6, cy - 11, cx + 6, cy + 22,
                        5, withAlpha(0xFFFFA82C, 150));
                for (int i = 0; i < 8; i++) {
                    float a = phase * 0.5f + i * 6.28318f / 8.0f;
                    int px = cx + Math.round((float) Math.cos(a) * 16);
                    int py = cy + Math.round((float) Math.sin(a) * 18);
                    g.fill(px - 2, py - 5, px + 3, py + 5,
                            withAlpha(i % 2 == 0 ? accent : secondary, 190));
                }
                drawPreviewRing(g, cx, cy - 18, 16, 3, withAlpha(0xFFFFE9A1, 240), phase);
            }
            case NEBULA_DRIFT -> {
                ApexEditorComponents.drawRounded(g, cx - 10, cy - 22, cx + 10, cy + 22,
                        7, withAlpha(0xFF251C55, 185));
                ApexEditorComponents.drawRounded(g, cx - 14, cy - 9, cx + 14, cy + 8,
                        7, withAlpha(0xFF5363B9, 115));
                drawPreviewRing(g, cx, cy - 17, 19, 2, withAlpha(0xFF83B8FF, 220), phase);
                drawPreviewRing(g, cx, cy - 17, 13, 1, withAlpha(0xFFC99AFF, 190), -phase);
                for (int i = 0; i < 7; i++) {
                    int sx = cx - 18 + ((i * 13 + Math.round(phase * 13)) % 37);
                    int sy = cy - 20 + (i * 7) % 36;
                    g.fill(sx, sy, sx + 2, sy + 2, withAlpha(0xFFE2EEFF, 225));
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

        HudElementId[] ids = HudElementId.values();
        int rowY = hudPreviewCanvasY + 42;
        int maxWidth = Math.max(36, hudPreviewCanvasW - 24);
        int rowsDrawn = 0;
        int maxRows = Math.max(1, (hudPreviewCanvasH - 48) / 16);
        g.enableScissor(hudPreviewCanvasX + 3, hudPreviewCanvasY + 38,
                hudPreviewCanvasX + hudPreviewCanvasW - 3,
                hudPreviewCanvasY + hudPreviewCanvasH - 5);
        for (HudElementId id : ids) {
            if (ApexHud.isLegacyInputElement(id)) continue;
            HudElementSettings element = VisualSettings.hudElement(id);
            if (!element.enabled || rowsDrawn >= maxRows) continue;
            String value = switch (id) {
                case FPS -> hudPreviewFpsText;
                case COORDINATES -> hudPreviewCoordinatesText;
                case PING -> hudPreviewPingText;
                case WORLD_TIME -> hudPreviewTimeText;
                case BIOME -> hudPreviewBiomeText;
                case DIRECTION -> "DIR  N  ·  0°";
                case ARMOR_STATUS -> "ARMOR  --";
                case HEALTH -> "HEALTH  20.0 / 20.0";
                case HUNGER -> "HUNGER  20  ·  SAT  5.0";
                case MEMORY_USAGE -> "MEMORY  3.2 / 8.0 GiB  (40%)";
                case DAY_COUNTER -> "DAY  12";
                case DIMENSION -> "DIMENSION  OVERWORLD";
                case LIGHT_LEVEL -> "LIGHT  15";
                case WEATHER -> "WEATHER  CLEAR";
                case SPEED -> "SPEED  4.32 m/s";
                case PITCH -> "PITCH  0.0°";
                case NETHER_COORDINATES -> "NETHER  120 / 64 / -40";
                case MOUSE_TRACKER -> "MOUSE TRACKER";
                case CPS -> "LMB  0 CPS  ·  RMB  0 CPS";
                case KEYSTROKES -> "W  A  S  D  ·  MOUSE / SPRINT / SNEAK";
                case INPUT_HUD -> "W A S D  ·  LMB / RMB  ·  CPS / MOUSE";
                case LMB -> "LMB";
                case RMB -> "RMB";
                case ATTACK_COOLDOWN -> "ATTACK  100%";
                case REAL_CLOCK -> "CLOCK  12:34:56";
                case PLAYTIME -> "PLAYTIME  00:12";
                case SERVER_ADDRESS -> "SERVER  example.net";
                case POTION_EFFECTS -> "EFFECTS  SPEED  1:20";
                case INVENTORY_STATUS -> "INVENTORY  SPACE AVAILABLE";
                case SPRINT_STATUS -> "SPRINT  OFF";
                case SNEAK_STATUS -> "SNEAK  OFF";
                case COMPASS -> "N  ·  000°";
                case INVENTORY_DISPLAY -> "9 × 4 INVENTORY GRID";
                case TOTEM_COUNTER -> "TOTEMS  2";
                case ITEM_COUNTER -> "DIAMOND  × 24";
                case SATURATION -> "SATURATION  12.5 / 20  ·  FOOD 18 / 20";
                case BLOCK_INFO -> "BLOCK  STONE  ·  64 70 21";
            };
            drawMiniHudItem(g, id.label(), value, rowY, maxWidth, element);
            rowY += 16;
            rowsDrawn++;
        }
        g.disableScissor();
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
    }

    private void buildControls() {
        int x = detailX + 14;
        int w = detailW - 28;
        int y = selectedPage == 0 ? detailY + HUD_CONTROL_TOP - hudScroll
                : selectedPage == 2 ? detailY + 211
                : selectedPage == 3 ? detailY + MOTION_CONTROL_TOP - motionScroll
                : selectedPage == 5 ? detailY + PERFORMANCE_CONTROLS_TOP - performanceScroll : detailY + 63;
        int h = selectedPage == 5 ? PERFORMANCE_ROW_HEIGHT
                : selectedPage == 0 ? HUD_CONTROL_ROW_HEIGHT
                : selectedPage == 3 ? 23 : 27;
        int gap = selectedPage == 5 ? PERFORMANCE_ROW_GAP
                : selectedPage == 0 ? HUD_CONTROL_ROW_GAP
                : selectedPage == 3 ? 2 : 4;

        switch (selectedPage) {
            case 0 -> {
                addToggle(x, y, w, h, "HUD visibility", VisualSettings.hudEnabled,
                        value -> VisualSettings.hudEnabled = value);
                y += h + gap;
                addToggle(x, y, w, h, "Dawn-style HUD cards", VisualSettings.dawnHudStyleEnabled,
                        value -> VisualSettings.dawnHudStyleEnabled = value);
                y += h + gap;
                addActionControl(x, y, w, h, "OPEN MODULE BROWSER",
                        () -> Minecraft.getInstance().setScreen(ApexHudEditorScreen.openModuleBrowser(this)));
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
                addToggle(x, y, w, h, "Inventory display", VisualSettings.hudElement(HudElementId.INVENTORY_DISPLAY).enabled,
                        value -> VisualSettings.hudElement(HudElementId.INVENTORY_DISPLAY).enabled = value);
                y += h + gap;
                addToggle(x, y, w, h, "Armor HUD", VisualSettings.armorHudEnabled,
                        value -> VisualSettings.armorHudEnabled = value);
                y += h + gap;
                addActionControl(x, y, w, h, "EDIT ARMOR HUD",
                        () -> Minecraft.getInstance().setScreen(new ApexHudEditorScreen(this, true)));
                y += h + gap;
                addToggle(x, y, w, h, "Fullbright", VisualSettings.fullbrightEnabled,
                        value -> VisualSettings.fullbrightEnabled = value);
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
                addActionControl(x, y, w, h, "CROSSHAIR STUDIO",
                        () -> Minecraft.getInstance().setScreen(new ApexCrosshairEditorScreen(this)));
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
                addActionControl(x, y, w, h, "NEON HUD STYLE",
                        () -> Minecraft.getInstance().setScreen(new ApexNeonHudStyleScreen(this)));
            }
            case 2 -> {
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
            case 3 -> {
                addToggle(x, y, w, h, "Interface animations", VisualSettings.animationsEnabled,
                        value -> VisualSettings.animationsEnabled = value);
                y += h + gap;
                addToggle(x, y, w, h, "Reduced motion", VisualSettings.reducedMotion,
                        value -> VisualSettings.reducedMotion = value);
                y += h + gap;
                addToggle(x, y, w, h, "Menu background blur", VisualSettings.glassBlur,
                        value -> VisualSettings.glassBlur = value);
                y += h + gap;
                addSlider(x, y, w, h, "UI surface opacity", VisualSettings.uiSurfaceOpacity, 0.35, 1.0,
                        value -> VisualSettings.uiSurfaceOpacity = (float) value);
                y += h + gap;
                addSlider(x, y, w, h, "UI corner roundness", VisualSettings.uiCornerScale, 0.5, 1.5,
                        value -> VisualSettings.uiCornerScale = (float) value);
                y += h + gap;
                addToggle(x, y, w, h, "Lightweight UI effects", VisualSettings.lightweightUi,
                        value -> VisualSettings.lightweightUi = value);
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
                addSlider(x, y, w, h, "Background blur strength", VisualSettings.glassBlurStrength, 0, 100,
                        value -> VisualSettings.glassBlurStrength = (int) Math.round(value));
                y += h + gap;
                addSlider(x, y, w, h, "Animation speed", VisualSettings.animationSpeed, 0.15, 2.5,
                        value -> VisualSettings.animationSpeed = (float) value);
                y += h + gap;
                addActionControl(x, y, w, h, "HIT SWING ANIMATION",
                        () -> Minecraft.getInstance().setScreen(new ApexSwingAnimationScreen(this)));
                y += h + gap;
                addActionControl(x, y, w, h, "HIT COLOR SETTINGS",
                        () -> Minecraft.getInstance().setScreen(new ApexHitColorEditorScreen(this)));
                y += h + gap;
                addToggle(x, y, w, h, "Snaplook · third-person follow", VisualSettings.snaplookEnabled,
                        value -> {
                            VisualSettings.snaplookEnabled = value;
                            if (!value) ApexSnapLook.stop(Minecraft.getInstance());
                        });
                y += h + gap;
                addCycleControl(x, y, w, h, "Snaplook key",
                        waitingForSnaplookKey ? (snaplookKeyConflict ? "KEY IN USE" : "PRESS KEY") : ApexSnapLook.keyLabel(),
                        () -> {
                            waitingForFreelookKey = false;
                            waitingForFreelookToggleKey = false;
                            waitingForFreecamKey = false;
                            waitingForFreecamMovementKey = false;
                            waitingForSnaplookKey = true;
                            snaplookKeyConflict = false;
                        });
                y += h + gap;
                addToggle(x, y, w, h, "Freelook · detached camera", VisualSettings.freelookEnabled,
                        value -> {
                            VisualSettings.freelookEnabled = value;
                            ApexFreeLook.stop();
                        });
                y += h + gap;
                addCycleControl(x, y, w, h, "Freelook key",
                        waitingForFreelookKey ? (freelookKeyConflict ? "KEY IN USE" : "PRESS KEY") : ApexFreeLook.keyLabel(),
                        () -> {
                            waitingForSnaplookKey = false;
                            waitingForFreelookToggleKey = false;
                            waitingForFreecamKey = false;
                            waitingForFreecamMovementKey = false;
                            waitingForFreelookKey = true;
                            freelookKeyConflict = false;
                        });
                y += h + gap;
                addCycleControl(x, y, w, h, "Freelook toggle key",
                        waitingForFreelookToggleKey
                                ? (freelookToggleKeyConflict ? "KEY IN USE" : "PRESS KEY")
                                : ApexFreeLook.toggleKeyLabel(),
                        () -> {
                            waitingForSnaplookKey = false;
                            waitingForFreelookKey = false;
                            waitingForFreecamKey = false;
                            waitingForFreecamMovementKey = false;
                            waitingForFreelookToggleKey = true;
                            freelookToggleKeyConflict = false;
                        });
                y += h + gap;
                addToggle(x, y, w, h, "Freecam · independent camera", VisualSettings.freecamEnabled,
                        value -> {
                            VisualSettings.freecamEnabled = value;
                            if (!value) ApexFreecam.stop(Minecraft.getInstance());
                        });
                y += h + gap;
                addCycleControl(x, y, w, h, "Freecam key",
                        waitingForFreecamKey ? (freecamKeyConflict ? "KEY IN USE" : "PRESS KEY") : ApexFreecam.keyLabel(),
                        () -> {
                            waitingForSnaplookKey = false;
                            waitingForFreelookKey = false;
                            waitingForFreelookToggleKey = false;
                            waitingForFreecamMovementKey = false;
                            waitingForFreecamKey = true;
                            freecamKeyConflict = false;
                        });
                y += h + gap;
                addCycleControl(x, y, w, h, "Player / camera movement key",
                        waitingForFreecamMovementKey
                                ? (freecamMovementKeyConflict ? "KEY IN USE" : "PRESS KEY") : ApexFreecam.movementKeyLabel(),
                        () -> {
                            waitingForSnaplookKey = false;
                            waitingForFreelookKey = false;
                            waitingForFreelookToggleKey = false;
                            waitingForFreecamKey = false;
                            waitingForFreecamMovementKey = true;
                            freecamMovementKeyConflict = false;
                        });
                y += h + gap;
                addSlider(x, y, w, h, "Freecam movement speed", VisualSettings.freecamSpeed, 0.5, 30.0,
                        value -> VisualSettings.freecamSpeed = (float) value);
            }
            case 5 -> {
                Minecraft client = Minecraft.getInstance();
                addToggle(x, y, w, h, "Connection diagnostics", VisualSettings.connectionEnabled,
                        value -> VisualSettings.connectionEnabled = value);
                y += h + gap;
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
                y += h + gap;
                addCycleControl(x, y, w, h, "FPS boost profile",
                        ApexPerformanceProfile.buttonLabel(),
                        () -> ApexPerformanceProfile.toggle(client));
                y += h + gap;
                addToggle(x, y, w, h, "See-through leaves", client.options.cutoutLeaves().get(),
                        value -> {
                            client.options.cutoutLeaves().set(value);
                            client.options.save();
                        });
                y += h + gap;
                addToggle(x, y, w, h, "Improved transparency", client.options.improvedTransparency().get(),
                        value -> {
                            client.options.improvedTransparency().set(value);
                            client.options.save();
                        });
                y += h + gap;
                addToggle(x, y, w, h, "Show vignette", client.options.vignette().get(),
                        value -> {
                            client.options.vignette().set(value);
                            client.options.save();
                        });
                y += h + gap;
                addSlider(x, y, w, h, "Weather effect radius", client.options.weatherRadius().get(), 3, 10,
                        value -> client.options.weatherRadius().set((int) Math.round(value)));
                y += h + gap;
                addCycleControl(x, y, w, h, "Texture filtering",
                        client.options.textureFiltering().get().name(),
                        () -> {
                            TextureFilteringMethod current = client.options.textureFiltering().get();
                            TextureFilteringMethod next = switch (current) {
                                case NONE -> TextureFilteringMethod.RGSS;
                                case RGSS -> TextureFilteringMethod.ANISOTROPIC;
                                case ANISOTROPIC -> TextureFilteringMethod.NONE;
                            };
                            client.options.textureFiltering().set(next);
                            client.options.save();
                        });
                y += h + gap;
                addSlider(x, y, w, h, "Maximum anisotropy (2x–8x)",
                        client.options.maxAnisotropyBit().get(), 1, 3,
                        value -> client.options.maxAnisotropyBit().set((int) Math.round(value)));
                y += h + gap;
                addSlider(x, y, w, h, "Mipmap levels", client.options.mipmapLevels().get(), 0, 4,
                        value -> client.options.mipmapLevels().set((int) Math.round(value)));
                y += h + gap;
                addSlider(x, y, w, h, "Chunk fade time (seconds)",
                        client.options.chunkSectionFadeInTime().get(), 0, 2,
                        value -> client.options.chunkSectionFadeInTime().set(value));
                y += h + gap;
                addCycleControl(x, y, w, h, "Chunk update priority",
                        client.options.prioritizeChunkUpdates().get().name(),
                        () -> {
                            PrioritizeChunkUpdates current = client.options.prioritizeChunkUpdates().get();
                            PrioritizeChunkUpdates next = switch (current) {
                                case NONE -> PrioritizeChunkUpdates.PLAYER_AFFECTED;
                                case PLAYER_AFFECTED -> PrioritizeChunkUpdates.NEARBY;
                                case NEARBY -> PrioritizeChunkUpdates.NONE;
                            };
                            client.options.prioritizeChunkUpdates().set(next);
                            client.options.save();
                        });
                y += h + gap;
                addSlider(x, y, w, h, "Cloud render range", client.options.cloudRange().get(), 2, 128,
                        value -> client.options.cloudRange().set((int) Math.round(value)));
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

    private static String formatMilliseconds(float value) {
        int hundredths = Math.max(0, Math.round(value * 100.0f));
        int whole = hundredths / 100;
        int fraction = hundredths % 100;
        return whole + "." + (fraction < 10 ? "0" : "") + fraction;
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
                visual += (target - visual) * Math.min(1.0f, frameDeltaSeconds * 16.0f);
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

    private void drawStyleCustomizer(GuiGraphics g, int mouseX, int mouseY, long now) {
        if (showClassicThemeLibrary) {
            drawClassicThemeLibrary(g, mouseX, mouseY);
        } else {
            drawAccentCustomizer(g, mouseX, mouseY, now);
        }
    }

    /** Original 0.9.7 appearance browser: distinct preview cards, material swatches and real selection. */
    private static int[] splitWidths(int totalWidth, int columns, int gap) {
        int[] widths = new int[columns];
        if (columns <= 0) return widths;
        int usable = Math.max(columns, totalWidth - gap * (columns - 1));
        int base = usable / columns;
        int remainder = usable % columns;
        for (int i = 0; i < columns; i++) widths[i] = base + (i < remainder ? 1 : 0);
        return widths;
    }

    private void drawClassicThemeLibrary(GuiGraphics g, int mouseX, int mouseY) {
        ApexTheme theme = ApexTheme.current();
        int contentX = detailX + 14;
        int contentW = detailW - 28;
        ApexEditorComponents.drawText(g, font, "APPEARANCE LIBRARY",
                contentX, detailY + 55, theme.textPrimary(), theme);
        ApexEditorComponents.drawText(g, font, "Eleven curated appearances. Each card previews its own colors, surfaces and borders.",
                contentX, detailY + 70, theme.textSecondary(), theme);

        int editW = 124, editH = 27;
        int editX = detailX + detailW - editW - 14;
        int editY = detailY + 51;
        boolean editHover = inside(mouseX, mouseY, editX, editY, editW, editH);
        ApexEditorComponents.drawPill(g, font, editX, editY, editW, editH,
                "EDIT ACCENTS", theme, editHover);

        int columns = contentW < 500 ? 2 : 3;
        int gap = 8, cardH = 58, rowGap = 8;
        int[] widths = splitWidths(contentW, columns, gap);
        int gridY = detailY + 91;
        for (int i = 0; i < ApexClassicTheme.selectableCount(); i++) {
            int themeIndex = ApexClassicTheme.selectableAt(i);
            int col = i % columns, row = i / columns;
            int x = contentX;
            for (int before = 0; before < col; before++) x += widths[before] + gap;
            int y = gridY + row * (cardH + rowGap);
            ApexClassicTheme.Palette palette = ApexClassicTheme.get(themeIndex);
            ApexTheme preview = ApexTheme.at(themeIndex);
            boolean active = VisualSettings.themeIndex == themeIndex;
            boolean hovered = inside(mouseX, mouseY, x, y, widths[col], cardH);
            ApexEditorComponents.drawSurface(g, x, y, x + widths[col], y + cardH,
                    preview, palette.accent(), palette.accentBright(), hovered, false, active, true);
            g.renderItem(new ItemStack(ApexClassicTheme.iconItem(themeIndex)), x + 9, y + 10);
            ApexEditorComponents.drawText(g, font, ApexClassicTheme.name(themeIndex),
                    x + 34, y + 9, active ? preview.textPrimary() : preview.textPrimary(), preview);
            String subtitle = ApexClassicTheme.subtitle(themeIndex);
            int labelWidth = Math.max(30, widths[col] - 46);
            if (font.width(subtitle) > labelWidth) {
                subtitle = font.plainSubstrByWidth(subtitle, Math.max(1, labelWidth - 7)) + "…";
            }
            ApexEditorComponents.drawText(g, font, subtitle, x + 34, y + 24,
                    preview.textSecondary(), preview);
            int swatchX = x + 34, swatchY = y + 43, swatchW = 15, swatchGap = 4;
            int[] swatches = {palette.panel(), palette.header(), palette.accent(), palette.accentBright()};
            for (int s = 0; s < swatches.length; s++) {
                int sx = swatchX + s * (swatchW + swatchGap);
                ApexEditorComponents.drawRounded(g, sx, swatchY, sx + swatchW, swatchY + 6,
                        2, swatches[s]);
            }
            if (active) {
                ApexEditorComponents.drawPill(g, font, x + widths[col] - 62, y + cardH - 17,
                        54, 13, "ACTIVE", preview, true);
            }
        }
        String status = "ACTIVE  ·  " + ApexClassicTheme.name(VisualSettings.themeIndex)
                + "     PRIMARY  " + ApexColorMath.toHex(VisualSettings.accentColor)
                + "     SECONDARY  " + ApexColorMath.toHex(VisualSettings.secondaryColor);
        ApexEditorComponents.drawText(g, font, status, contentX,
                detailY + detailH - 20, theme.textMuted(), theme);
    }

    private void drawAccentCustomizer(GuiGraphics g, int mouseX, int mouseY, long now) {
        ApexTheme theme = ApexTheme.current();
        int active = activeColor();
        int currentX = detailX + 284;
        int currentY = detailY + 108;
        int rightW = Math.max(180, detailX + detailW - currentX - 18);

        int targetY = detailY + 66;
        boolean primaryHover = inside(mouseX, mouseY, detailX + 18, targetY, 112, 28);
        boolean secondaryHover = inside(mouseX, mouseY, detailX + 136, targetY, 122, 28);
        ApexEditorComponents.drawButton(g, font, detailX + 18, targetY, 112, 28,
                "PRIMARY", theme, VisualSettings.accentColor, VisualSettings.secondaryColor,
                true, primaryHover, !selectedSecondaryColor);
        ApexEditorComponents.drawButton(g, font, detailX + 136, targetY, 122, 28,
                "SECONDARY", theme, VisualSettings.accentColor, VisualSettings.secondaryColor,
                true, secondaryHover, selectedSecondaryColor);

        int modeX = detailX + detailW - 145;
        boolean modeHover = inside(mouseX, mouseY, modeX, targetY, 127, 28);
        ApexEditorComponents.drawButton(g, font, modeX, targetY, 127, 28,
                "BACK TO THEMES", theme, VisualSettings.accentColor, VisualSettings.secondaryColor,
                true, modeHover, false);

        drawColorPreview(g, currentX, currentY, 118, 56, "CURRENT", active);
        int saved = selectedSecondaryColor ? savedSecondaryColor : savedPrimaryColor;
        drawColorPreview(g, currentX + 128, currentY, 118, 56, "LAST SAVED", saved);

        int pickerX = detailX + 20;
        int pickerY = detailY + 144;
        int pickerW = Math.min(224, Math.max(180, detailW / 3));
        int pickerH = 122;
        drawSaturationBrightness(g, pickerX, pickerY, pickerW, pickerH);
        int hueY = pickerY + pickerH + 8;
        drawHueBar(g, pickerX, hueY, pickerW, 12);

        int markerX = pickerX + Math.round(colorSaturation * (pickerW - 1));
        int markerY = pickerY + Math.round((1.0f - colorBrightness) * (pickerH - 1));
        ApexEditorComponents.drawRounded(g, markerX - 5, markerY - 5,
                markerX + 5, markerY + 5, 5, 0xFF121725);
        ApexEditorComponents.drawRounded(g, markerX - 3, markerY - 3,
                markerX + 3, markerY + 3, 3, 0xFFFFFFFF);

        int hueMarkerX = pickerX + Math.round((colorHue / 360.0f) * (pickerW - 1));
        g.fill(hueMarkerX - 1, hueY - 2, hueMarkerX + 2, hueY + 14, 0xFFFFFFFF);
        g.fill(hueMarkerX, hueY - 1, hueMarkerX + 1, hueY + 13, 0xFF171D2B);

        int hexY = hueY + 20;
        boolean hexHover = inside(mouseX, mouseY, pickerX, hexY, pickerW, 27);
        ApexEditorComponents.drawSurface(g, pickerX, hexY, pickerX + pickerW, hexY + 27,
                theme, VisualSettings.accentColor, VisualSettings.secondaryColor,
                hexHover, false, hexInputFocused, false);
        String hexText = "#" + (hexInputFocused
                ? hexInputBuffer : ApexColorMath.toHex(active));
        ApexEditorComponents.drawText(g, font, "HEX", pickerX + 7, hexY + 7,
                theme.textMuted(), theme);
        ApexEditorComponents.drawText(g, font, hexText, pickerX + 42, hexY + 7,
                theme.textPrimary(), theme);
        if (hexInputFocused) {
            g.fill(pickerX + 40, hexY + 23, pickerX + pickerW - 7, hexY + 24,
                    withAlpha(VisualSettings.accentColor, 230));
        }

        int red = (active >>> 16) & 255;
        int green = (active >>> 8) & 255;
        int blue = active & 255;
        int channelX = currentX;
        int channelW = rightW;
        int redY = detailY + 188;
        int greenY = redY + 55;
        int blueY = greenY + 55;
        ApexEditorComponents.drawSlider(g, font, "RED", channelX, redY, channelW, 42,
                red, 0, 255, theme, VisualSettings.accentColor,
                VisualSettings.secondaryColor, true,
                inside(mouseX, mouseY, channelX, redY, channelW, 42));
        ApexEditorComponents.drawSlider(g, font, "GREEN", channelX, greenY, channelW, 42,
                green, 0, 255, theme, VisualSettings.accentColor,
                VisualSettings.secondaryColor, true,
                inside(mouseX, mouseY, channelX, greenY, channelW, 42));
        ApexEditorComponents.drawSlider(g, font, "BLUE", channelX, blueY, channelW, 42,
                blue, 0, 255, theme, VisualSettings.accentColor,
                VisualSettings.secondaryColor, true,
                inside(mouseX, mouseY, channelX, blueY, channelW, 42));

        int resetY = detailY + 365;
        int resetW = Math.max(116, Math.min(150, (channelW - 10) / 2));
        boolean resetPrimaryHover = inside(mouseX, mouseY, channelX, resetY, resetW, 27);
        boolean resetSecondaryHover = inside(mouseX, mouseY,
                channelX + resetW + 10, resetY, resetW, 27);
        ApexEditorComponents.drawButton(g, font, channelX, resetY, resetW, 27,
                "RESET PRIMARY", theme, VisualSettings.accentColor, VisualSettings.secondaryColor,
                true, resetPrimaryHover, false);
        ApexEditorComponents.drawButton(g, font, channelX + resetW + 10, resetY, resetW, 27,
                "RESET SECONDARY", theme, VisualSettings.accentColor, VisualSettings.secondaryColor,
                true, resetSecondaryHover, false);

        String help = hexInputFocused
                ? "TYPE 6 HEX DIGITS · ENTER TO APPLY · ESC TO CANCEL"
                : "DRAG THE COLOR FIELD, HUE STRIP OR RGB SLIDERS";
        ApexEditorComponents.drawText(g, font, help, channelX, resetY + 39,
                theme.textSecondary(), theme);
        ApexEditorComponents.drawText(g, font,
                "PRIMARY DRIVES ACTIVE UI · SECONDARY DRIVES SUPPORTING HIGHLIGHTS",
                detailX + 20, resetY + 54, theme.textMuted(), theme);
    }

    private void drawColorPreview(GuiGraphics g, int x, int y, int w, int h,
                                  String label, int color) {
        ApexTheme theme = ApexTheme.current();
        ApexEditorComponents.drawSurface(g, x, y, x + w, y + h, theme,
                VisualSettings.accentColor, VisualSettings.secondaryColor,
                false, false, false, false);
        ApexEditorComponents.drawText(g, font, label, x + 8, y + 5,
                theme.textSecondary(), theme);
        ApexEditorComponents.drawRounded(g, x + 8, y + 23, x + w - 8, y + h - 7,
                7, color);
        g.fill(x + 11, y + 25, x + w - 11, y + 27,
                withAlpha(0xFFFFFFFF, 85));
    }

    private void drawSaturationBrightness(GuiGraphics g, int x, int y, int w, int h) {
        ApexTheme theme = ApexTheme.current();
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, withAlpha(theme.borderColor(), 170));
        int columns = 28;
        for (int i = 0; i < columns; i++) {
            int left = x + i * w / columns;
            int right = x + (i + 1) * w / columns;
            int color = ApexColorMath.toRgb(colorHue, i / (float) (columns - 1), 1.0f);
            g.fill(left, y, Math.max(left + 1, right), y + h, color);
        }
        int rows = 18;
        for (int i = 0; i < rows; i++) {
            int top = y + i * h / rows;
            int bottom = y + (i + 1) * h / rows;
            int alpha = Math.round(255.0f * i / (rows - 1));
            g.fill(x, top, x + w, Math.max(top + 1, bottom), withAlpha(0xFF000000, alpha));
        }
    }

    private void drawHueBar(GuiGraphics g, int x, int y, int w, int h) {
        int segments = 48;
        for (int i = 0; i < segments; i++) {
            int left = x + i * w / segments;
            int right = x + (i + 1) * w / segments;
            int color = ApexColorMath.toRgb(i * (360.0f / segments), 1.0f, 1.0f);
            g.fill(left, y, Math.max(left + 1, right), y + h, color);
        }
        g.fill(x, y - 1, x + w, y, 0xAAFFFFFF);
        g.fill(x, y + h, x + w, y + h + 1, 0xAA000000);
    }

    private int activeColor() {
        return selectedSecondaryColor ? VisualSettings.secondaryColor : VisualSettings.accentColor;
    }

    private void syncActiveColorModel() {
        int color = activeColor();
        ApexColorMath.Hsv hsv = ApexColorMath.fromRgb(color);
        colorHue = hsv.hue();
        colorSaturation = hsv.saturation();
        colorBrightness = hsv.value();
        hexInputBuffer = ApexColorMath.toHex(color);
    }

    private void setActiveColorRaw(int color) {
        int opaque = 0xFF000000 | (color & 0x00FFFFFF);
        if (selectedSecondaryColor) VisualSettings.secondaryColor = opaque;
        else VisualSettings.accentColor = opaque;
    }

    private void applyActiveColorFromHsv() {
        int color = ApexColorMath.toRgb(colorHue, colorSaturation, colorBrightness);
        setActiveColorRaw(color);
        hexInputBuffer = ApexColorMath.toHex(color);
    }

    private void applyActiveColorFromRgb(int color) {
        setActiveColorRaw(color);
        ApexColorMath.Hsv hsv = ApexColorMath.fromRgb(color);
        colorHue = hsv.hue();
        colorSaturation = hsv.saturation();
        colorBrightness = hsv.value();
        hexInputBuffer = ApexColorMath.toHex(color);
    }

    private void saveCustomColors() {
        ClientConfig.save();
        savedPrimaryColor = VisualSettings.accentColor;
        savedSecondaryColor = VisualSettings.secondaryColor;
    }

    private void resetCustomColor(boolean secondary) {
        int reset = secondary ? 0xFFA8000B : 0xFFE50914;
        if (secondary) VisualSettings.secondaryColor = reset;
        else VisualSettings.accentColor = reset;
        if (selectedSecondaryColor == secondary) syncActiveColorModel();
        saveCustomColors();
    }

    private boolean clickStyleCustomizer(double mouseX, double mouseY) {
        if (showClassicThemeLibrary) {
            int editW = 124, editH = 27;
            int editX = detailX + detailW - editW - 14;
            int editY = detailY + 51;
            if (inside(mouseX, mouseY, editX, editY, editW, editH)) {
                showClassicThemeLibrary = false;
                syncActiveColorModel();
                return true;
            }
            int contentX = detailX + 14;
            int contentW = detailW - 28;
            int columns = contentW < 500 ? 2 : 3;
            int gap = 8, cardH = 58, rowGap = 8;
            int[] widths = splitWidths(contentW, columns, gap);
            int gridY = detailY + 91;
            for (int i = 0; i < ApexClassicTheme.selectableCount(); i++) {
                int themeIndex = ApexClassicTheme.selectableAt(i);
                int col = i % columns, row = i / columns;
                int x = contentX;
                for (int before = 0; before < col; before++) x += widths[before] + gap;
                int y = gridY + row * (cardH + rowGap);
                if (inside(mouseX, mouseY, x, y, widths[col], cardH)) {
                    VisualSettings.setTheme(themeIndex);
                    syncActiveColorModel();
                    saveCustomColors();
                    ClientConfig.save();
                    return true;
                }
            }
            return true;
        }
        int targetY = detailY + 66;
        if (inside(mouseX, mouseY, detailX + 18, targetY, 112, 28)) {
            selectedSecondaryColor = false;
            hexInputFocused = false;
            syncActiveColorModel();
            return true;
        }
        if (inside(mouseX, mouseY, detailX + 136, targetY, 122, 28)) {
            selectedSecondaryColor = true;
            hexInputFocused = false;
            syncActiveColorModel();
            return true;
        }
        int modeX = detailX + detailW - 145;
        if (inside(mouseX, mouseY, modeX, targetY, 127, 28)) {
            showClassicThemeLibrary = true;
            hexInputFocused = false;
            colorDragMode = ColorDragMode.NONE;
            return true;
        }

        int pickerX = detailX + 20;
        int pickerY = detailY + 144;
        int pickerW = Math.min(224, Math.max(180, detailW / 3));
        int pickerH = 122;
        if (inside(mouseX, mouseY, pickerX, pickerY, pickerW, pickerH)) {
            colorDragMode = ColorDragMode.SATURATION_BRIGHTNESS;
            colorDragX = mouseX;
            colorDragY = mouseY;
            updateColorDrag(colorDragX, colorDragY);
            return true;
        }
        int hueY = pickerY + pickerH + 8;
        if (inside(mouseX, mouseY, pickerX, hueY - 2, pickerW, 16)) {
            colorDragMode = ColorDragMode.HUE;
            colorDragX = mouseX;
            colorDragY = mouseY;
            updateColorDrag(colorDragX, colorDragY);
            return true;
        }

        int hexY = hueY + 20;
        if (inside(mouseX, mouseY, pickerX, hexY, pickerW, 27)) {
            hexInputFocused = true;
            hexInputBuffer = "";
            return true;
        }

        int channelX = detailX + 284;
        int channelW = Math.max(180, detailX + detailW - channelX - 18);
        int firstY = detailY + 188;
        if (inside(mouseX, mouseY, channelX, firstY, channelW, 42)) {
            colorDragMode = ColorDragMode.RED;
        } else if (inside(mouseX, mouseY, channelX, firstY + 55, channelW, 42)) {
            colorDragMode = ColorDragMode.GREEN;
        } else if (inside(mouseX, mouseY, channelX, firstY + 110, channelW, 42)) {
            colorDragMode = ColorDragMode.BLUE;
        }
        if (colorDragMode == ColorDragMode.RED || colorDragMode == ColorDragMode.GREEN
                || colorDragMode == ColorDragMode.BLUE) {
            hexInputFocused = false;
            colorDragX = mouseX;
            colorDragY = mouseY;
            updateColorDrag(colorDragX, colorDragY);
            return true;
        }

        int resetY = detailY + 365;
        int resetW = Math.max(116, Math.min(150, (channelW - 10) / 2));
        if (inside(mouseX, mouseY, channelX, resetY, resetW, 27)) {
            resetCustomColor(false);
            return true;
        }
        if (inside(mouseX, mouseY, channelX + resetW + 10, resetY, resetW, 27)) {
            resetCustomColor(true);
            return true;
        }
        if (hexInputFocused) hexInputFocused = false;
        return false;
    }

    private void updateColorDrag(double mouseX, double mouseY) {
        int pickerX = detailX + 20;
        int pickerY = detailY + 144;
        int pickerW = Math.min(224, Math.max(180, detailW / 3));
        int pickerH = 122;
        switch (colorDragMode) {
            case SATURATION_BRIGHTNESS -> {
                colorSaturation = (float) Math.max(0.0, Math.min(1.0,
                        (mouseX - pickerX) / Math.max(1, pickerW - 1)));
                colorBrightness = (float) (1.0 - Math.max(0.0, Math.min(1.0,
                        (mouseY - pickerY) / Math.max(1, pickerH - 1))));
                applyActiveColorFromHsv();
            }
            case HUE -> {
                colorHue = (float) Math.max(0.0, Math.min(1.0,
                        (mouseX - pickerX) / Math.max(1, pickerW - 1))) * 360.0f;
                applyActiveColorFromHsv();
            }
            case RED, GREEN, BLUE -> {
                int channelX = detailX + 284;
                int channelW = Math.max(180, detailX + detailW - channelX - 18);
                int trackX = channelX + ApexUiMetrics.SLIDER_TRACK_INSET;
                int trackW = Math.max(1, channelW - ApexUiMetrics.SLIDER_TRACK_INSET * 2);
                int value = Math.round((float) (Math.max(0.0, Math.min(1.0,
                        (mouseX - trackX) / trackW)) * 255.0f));
                int color = activeColor();
                int red = (color >>> 16) & 255;
                int green = (color >>> 8) & 255;
                int blue = color & 255;
                if (colorDragMode == ColorDragMode.RED) red = value;
                else if (colorDragMode == ColorDragMode.GREEN) green = value;
                else blue = value;
                applyActiveColorFromRgb(0xFF000000 | (red << 16) | (green << 8) | blue);
            }
            default -> { }
        }
    }

    private boolean handleHexInputKey(int key) {
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            hexInputFocused = false;
            return true;
        }
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            int parsed = ApexColorMath.parseHex(hexInputBuffer);
            if (parsed != -1) {
                applyActiveColorFromRgb(parsed);
                saveCustomColors();
            }
            hexInputFocused = false;
            return true;
        }
        if (key == GLFW.GLFW_KEY_BACKSPACE) {
            if (!hexInputBuffer.isEmpty()) {
                hexInputBuffer = hexInputBuffer.substring(0, hexInputBuffer.length() - 1);
            }
            return true;
        }
        char digit = hexDigitForKey(key);
        if (digit != 0 && hexInputBuffer.length() < 6) {
            hexInputBuffer += digit;
            if (hexInputBuffer.length() == 6) {
                int parsed = ApexColorMath.parseHex(hexInputBuffer);
                if (parsed != -1) {
                    applyActiveColorFromRgb(parsed);
                    saveCustomColors();
                }
            }
        }
        return true;
    }

    private static char hexDigitForKey(int key) {
        if (key >= GLFW.GLFW_KEY_0 && key <= GLFW.GLFW_KEY_9) return (char) ('0' + key - GLFW.GLFW_KEY_0);
        if (key >= GLFW.GLFW_KEY_KP_0 && key <= GLFW.GLFW_KEY_KP_9) return (char) ('0' + key - GLFW.GLFW_KEY_KP_0);
        if (key >= GLFW.GLFW_KEY_A && key <= GLFW.GLFW_KEY_F) return (char) ('A' + key - GLFW.GLFW_KEY_A);
        return 0;
    }


    private void drawPresets(GuiGraphics g, int mouseX, int mouseY) {
        int x = detailX + 14;
        int y = detailY + 84 - toolsScroll;
        int w = detailW - 28;
        ApexEditorComponents.drawText(g, font, "LOCAL CONFIGURATION PROFILES",
                x + 2, y - 14, ApexTheme.current().textSecondary(), ApexTheme.current());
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
        drawActionCard(g, x, resetY, w - 322, 52, "RESET VISUAL SETTINGS",
                "Restore the default theme, HUD, food previews, zoom, motion and viewmodel values.", false);
        drawPresetButton(g, mouseX, mouseY, x + w - 310, resetY + 13, 96, 26,
                "TOOLS STUDIO", true);
        drawPresetButton(g, mouseX, mouseY, x + w - 208, resetY + 13, 96, 26,
                "ZOOM STUDIO", true);
        drawPresetButton(g, mouseX, mouseY, x + w - 106, resetY + 13, 96, 26,
                "CAMERA STUDIO", true);
        ApexEditorComponents.drawText(g, font, "Stored locally in config/apex-presets/", x + 2, resetY + 66, ApexTheme.current().textSecondary(), ApexTheme.current());
        ApexEditorComponents.drawText(g, font, "Your active settings continue to autosave.", x + 2, resetY + 81, ApexTheme.current().textSecondary(), ApexTheme.current());

        int captureY = y + 314;
        drawGlassSurface(g, x, captureY, x + w, captureY + 50, 9,
                0x85131F2D, 34, 20);
        ApexEditorComponents.drawText(g, font, "SCREENSHOT  ·  SAVE + CLIPBOARD COPY",
                x + 10, captureY + 8, ApexTheme.current().textPrimary(), ApexTheme.current());
        String captureStatus = ApexCaptureTools.status();
        int captureStatusWidth = Math.max(40, w - 230);
        if (font.width(captureStatus) > captureStatusWidth) {
            captureStatus = font.plainSubstrByWidth(captureStatus, captureStatusWidth);
        }
        ApexEditorComponents.drawText(g, font, captureStatus,
                x + 10, captureY + 27, ApexTheme.current().textSecondary(), ApexTheme.current());
        drawPresetButton(g, mouseX, mouseY, x + w - 208, captureY + 12, 112, 26,
                ApexCaptureTools.isCopying() ? "COPYING…" : "TAKE SCREENSHOT",
                !ApexCaptureTools.isCopying());
        drawPresetButton(g, mouseX, mouseY, x + w - 88, captureY + 12, 78, 26,
                "OPEN FOLDER", true);

        int replayY = y + 368;
        drawGlassSurface(g, x, replayY, x + w, replayY + 62, 9,
                0x85131F2D, 34, 20);
        ApexEditorComponents.drawText(g, font, "FLASHBACK  ·  REPLAY RECORDING",
                x + 10, replayY + 7, ApexTheme.current().textPrimary(), ApexTheme.current());
        String replayStatus = ApexFlashbackIntegration.statusText();
        int replayStatusWidth = Math.max(50, w - 248);
        if (font.width(replayStatus) > replayStatusWidth) {
            replayStatus = font.plainSubstrByWidth(replayStatus, replayStatusWidth);
        }
        ApexEditorComponents.drawText(g, font, replayStatus,
                x + 10, replayY + 26, ApexTheme.current().textSecondary(), ApexTheme.current());

        if (!ApexFlashbackIntegration.isInstalled()) {
            drawPresetButton(g, mouseX, mouseY, x + w - 142, replayY + 20, 132, 26,
                    "GET FLASHBACK", true);
        } else {
            ApexFlashbackIntegration.State replayState = ApexFlashbackIntegration.state();
            boolean recording = replayState == ApexFlashbackIntegration.State.RECORDING
                    || replayState == ApexFlashbackIntegration.State.PAUSED;
            int controlsX = x + w - 226;
            drawPresetButton(g, mouseX, mouseY, controlsX, replayY + 20, 64, 26,
                    ApexFlashbackIntegration.recordButtonText(), true);
            drawPresetButton(g, mouseX, mouseY, controlsX + 70, replayY + 20, 64, 26,
                    ApexFlashbackIntegration.pauseButtonText(), recording);
            drawPresetButton(g, mouseX, mouseY, controlsX + 140, replayY + 20, 86, 26,
                    "REPLAYS", true);
        }

        int quickY = y + 438;
        drawGlassSurface(g, x, quickY, x + w, quickY + 80, 9,
                0x80131F2D, 34, 20);
        ApexEditorComponents.drawText(g, font, "QUICK REFERENCE",
                x + 10, quickY + 8, ApexTheme.current().textPrimary(), ApexTheme.current());
        ApexEditorComponents.drawText(g, font,
                "F2 / F6  ·  Save and copy a screenshot automatically.",
                x + 10, quickY + 29, ApexTheme.current().textSecondary(), ApexTheme.current());
        ApexEditorComponents.drawText(g, font,
                "F7  ·  Start / stop Flashback     F8  ·  Pause / resume",
                x + 10, quickY + 49, ApexTheme.current().textSecondary(), ApexTheme.current());
    }

    private int toolsContentBottom() {
        // Relative to detailY; includes the quick-reference card at the bottom.
        return 84 + 438 + 80;
    }

    private int maxToolsScroll() {
        return Math.max(0, toolsContentBottom() - (detailH - 9));
    }

    private void drawToolsScrollbar(GuiGraphics g) {
        int maxScroll = maxToolsScroll();
        if (maxScroll <= 0) return;

        int trackX = detailX + detailW - 4;
        int trackY = detailY + 58;
        int trackBottom = detailY + detailH - 12;
        int trackHeight = Math.max(1, trackBottom - trackY);
        int contentHeight = toolsContentBottom() - 54;
        int thumbHeight = Math.max(24,
                Math.min(trackHeight, Math.round(trackHeight * (trackHeight / (float) contentHeight))));
        int travel = trackHeight - thumbHeight;
        int thumbY = trackY + Math.round(travel * (toolsScroll / (float) maxScroll));
        g.fill(trackX, trackY, trackX + 2, trackBottom, 0x553D5065);
        round(g, trackX - 1, thumbY, trackX + 3, thumbY + thumbHeight,
                2, withAlpha(VisualSettings.accentColor, 210));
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
        String stats = "FPS " + current + "   AVG " + average + "   LOW " + low
                + "   FRAME " + formatMilliseconds(PerformanceMonitor.latestFrameTimeMs()) + " ms"
                + "   AVG FRAME " + formatMilliseconds(PerformanceMonitor.averageFrameTimeMs()) + " ms"
                + "   PEAK " + formatMilliseconds(PerformanceMonitor.worstFrameTimeMs()) + " ms";
        ApexEditorComponents.drawText(g, font, stats, x + 1, y + 76, ApexTheme.current().textSecondary(), ApexTheme.current());
        drawFpsHistory(g, x, y + 92, detailW - 28, 58);

        String adaptiveState = VisualSettings.adaptiveRenderDistance
                ? "ADAPTIVE DISTANCE: ON" : "ADAPTIVE DISTANCE: OFF";
        ApexEditorComponents.drawText(g, font, adaptiveState, x + 1, y + 155,
                ApexTheme.current().textPrimary(), ApexTheme.current());
        ApexEditorComponents.drawText(g, font, "Profiles adjust game options and APEX UI effects; gains vary by hardware.", x + 1, y + 168, ApexTheme.current().textSecondary(), ApexTheme.current());

        ConnectionDiagnostics.Snapshot connection = ConnectionDiagnostics.snapshot();
        int connectionY = y + 184;
        drawGlassSurface(g, x, connectionY, x + detailW - 28, connectionY + 36,
                7, 0x76101D2B, 38, 20);
        String connectionTitle = "CONNECTION  ·  " + connection.status();
        int maxConnectionWidth = Math.max(20, detailW - 50);
        if (font.width(connectionTitle) > maxConnectionWidth) {
            connectionTitle = font.plainSubstrByWidth(connectionTitle, maxConnectionWidth);
        }
        ApexEditorComponents.drawText(g, font, connectionTitle, x + 9, connectionY + 6,
                connection.enabled() ? ApexTheme.current().textPrimary() : ApexTheme.current().textSecondary(),
                ApexTheme.current());
        String connectionVersions = "SODIUM " + connection.sodiumVersion()
                + "   VULKANMOD " + connection.vulkanVersion();
        if (font.width(connectionVersions) > maxConnectionWidth) {
            connectionVersions = font.plainSubstrByWidth(connectionVersions, maxConnectionWidth);
        }
        ApexEditorComponents.drawText(g, font, connectionVersions, x + 9, connectionY + 18,
                ApexTheme.current().textSecondary(), ApexTheme.current());
        String connectionNote = connection.note();
        if (font.width(connectionNote) > maxConnectionWidth) {
            connectionNote = font.plainSubstrByWidth(connectionNote, maxConnectionWidth);
        }
        ApexEditorComponents.drawText(g, font, connectionNote, x + 9, connectionY + 28,
                ApexTheme.current().textMuted(), ApexTheme.current());

        int profileY = detailY + PERFORMANCE_PROFILE_TOP - performanceScroll;
        int profileGap = 7;
        int profileW = (detailW - 28 - profileGap * 2) / 3;
        drawProfileCard(g, mouseX, mouseY, x, profileY, profileW,
                "COMPETITIVE", "6 / 4 chunks  ·  low effects");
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
        // Intentionally minimal: the product name and version live in the header.
    }

    private int hudContentBottom() {
        return HUD_CONTROL_TOP
                + (HUD_CONTROL_COUNT - 1) * (HUD_CONTROL_ROW_HEIGHT + HUD_CONTROL_ROW_GAP)
                + HUD_CONTROL_ROW_HEIGHT;
    }

    private int maxHudScroll() {
        return Math.max(0, hudContentBottom() - (detailH - 9));
    }

    private void drawHudScrollbar(GuiGraphics g) {
        int maxScroll = maxHudScroll();
        if (maxScroll <= 0) return;
        int trackX = detailX + detailW - 4;
        int trackY = detailY + HUD_CONTROL_VIEW_TOP + 2;
        int trackBottom = detailY + detailH - 12;
        int trackHeight = Math.max(1, trackBottom - trackY);
        int contentHeight = hudContentBottom() - HUD_CONTROL_VIEW_TOP;
        int thumbHeight = Math.max(22,
                Math.min(trackHeight, Math.round(trackHeight * (trackHeight / (float) contentHeight))));
        int travel = trackHeight - thumbHeight;
        int thumbY = trackY + Math.round(travel * (hudScroll / (float) maxScroll));
        g.fill(trackX, trackY, trackX + 2, trackBottom, 0x553D5065);
        round(g, trackX - 1, thumbY, trackX + 3, thumbY + thumbHeight,
                2, withAlpha(VisualSettings.accentColor, 210));
    }

    private int motionContentBottom() {
        return MOTION_CONTROL_TOP
                + (MOTION_CONTROL_COUNT - 1) * (MOTION_CONTROL_ROW_HEIGHT + MOTION_CONTROL_ROW_GAP)
                + MOTION_CONTROL_ROW_HEIGHT;
    }

    private int maxMotionScroll() {
        return Math.max(0, motionContentBottom() - (detailH - 8));
    }

    private void drawMotionScrollbar(GuiGraphics g) {
        int maxScroll = maxMotionScroll();
        if (maxScroll <= 0) return;
        int trackX = detailX + detailW - 4;
        int trackY = detailY + MOTION_CONTROL_TOP;
        int trackBottom = detailY + detailH - 12;
        int trackHeight = Math.max(1, trackBottom - trackY);
        int contentHeight = motionContentBottom() - MOTION_CONTROL_TOP;
        int thumbHeight = Math.max(22,
                Math.min(trackHeight, Math.round(trackHeight * (trackHeight / (float) contentHeight))));
        int travel = trackHeight - thumbHeight;
        int thumbY = trackY + Math.round(travel * (motionScroll / (float) maxScroll));
        g.fill(trackX, trackY, trackX + 2, trackBottom, 0x553D5065);
        round(g, trackX - 1, thumbY, trackX + 3, thumbY + thumbHeight,
                2, withAlpha(VisualSettings.accentColor, 210));
    }

    private void drawScreenshotGallery(GuiGraphics g, int mouseX, int mouseY) {
        int x = detailX + 14;
        int y = detailY + 66 - screenshotScroll;
        int w = detailW - 28;
        List<ApexScreenshotGallery.Entry> shots = ApexScreenshotGallery.recent();
        int clipTop = detailY + 54;
        int clipBottom = detailY + detailH - 9;

        ApexEditorComponents.drawText(g, font,
                ApexScreenshotGallery.isScanning() ? "SCANNING SCREENSHOTS…" : "RECENT SCREENSHOTS",
                x + 2, y, ApexTheme.current().textSecondary(), ApexTheme.current());

        if (shots.isEmpty()) {
            int cardY = y + 24;
            ApexEditorComponents.drawCard(g, x, cardY, w, 104, ApexTheme.current(), false, false);
            ApexEditorComponents.drawText(g, font, "NO SCREENSHOTS FOUND",
                    x + 14, cardY + 16, ApexTheme.current().textPrimary(), ApexTheme.current());
            ApexEditorComponents.drawText(g, font, "Take one with F2 or F6. It will appear here automatically.",
                    x + 14, cardY + 42, ApexTheme.current().textSecondary(), ApexTheme.current());
            return;
        }

        int columns = 2;
        int gap = 9;
        int cardGap = 9;
        int cardW = Math.max(1, (w - gap) / columns);
        int cardH = 112;
        int visibleBottom = clipBottom + screenshotScroll;
        for (int i = 0; i < shots.size(); i++) {
            int row = i / columns;
            int column = i % columns;
            int cardX = x + column * (cardW + gap);
            int cardY = y + 24 + row * (cardH + cardGap);
            if (cardY + cardH < clipTop || cardY > visibleBottom) continue;

            ApexScreenshotGallery.Entry shot = shots.get(i);
            boolean hovered = inside(mouseX, mouseY, cardX, cardY, cardW, cardH);
            ApexEditorComponents.drawCard(g, cardX, cardY, cardW, cardH,
                    ApexTheme.current(), hovered, false);
            // Show the actual screenshot at full thumbnail resolution, not a mosaic.
            ApexScreenshotGallery.drawThumbnail(g, shot, cardX + 8, cardY + 8, 140, 79);

            int textX = cardX + 158;
            int textMaxWidth = Math.max(32, cardW - 170);
            String name = shot.fileName();
            if (font.width(name) > textMaxWidth) {
                name = font.plainSubstrByWidth(name, textMaxWidth);
            }
            ApexEditorComponents.drawText(g, font, name, textX, cardY + 10,
                    ApexTheme.current().textPrimary(), ApexTheme.current());
            ApexEditorComponents.drawText(g, font, shot.dateLabel(),
                    textX, cardY + 29, ApexTheme.current().textSecondary(), ApexTheme.current());
            ApexEditorComponents.drawText(g, font,
                    shot.width() + " × " + shot.height(),
                    textX, cardY + 46, ApexTheme.current().textMuted(), ApexTheme.current());
            drawPresetButton(g, mouseX, mouseY, cardX + 158,
                    cardY + 79, 52, 23, "COPY", true);
            drawPresetButton(g, mouseX, mouseY, cardX + 216,
                    cardY + 79, 50, 23, "OPEN", true);
        }
    }

    private int screenshotContentBottom() {
        int entries = ApexScreenshotGallery.recent().size();
        int rows = Math.max(1, (entries + 1) / 2);
        return 66 + 24 + rows * (112 + 9) + 16;
    }

    private int maxScreenshotScroll() {
        return Math.max(0, screenshotContentBottom() - (detailH - 9));
    }

    private void drawScreenshotScrollbar(GuiGraphics g) {
        int maxScroll = maxScreenshotScroll();
        if (maxScroll <= 0) return;
        int trackX = detailX + detailW - 4;
        int trackY = detailY + 58;
        int trackBottom = detailY + detailH - 12;
        int trackHeight = Math.max(1, trackBottom - trackY);
        int contentHeight = screenshotContentBottom() - 54;
        int thumbHeight = Math.max(26,
                Math.min(trackHeight, Math.round(trackHeight * (trackHeight / (float) contentHeight))));
        int travel = trackHeight - thumbHeight;
        int thumbY = trackY + Math.round(travel * (screenshotScroll / (float) maxScroll));
        g.fill(trackX, trackY, trackX + 2, trackBottom, 0x553D5065);
        round(g, trackX - 1, thumbY, trackX + 3, thumbY + thumbHeight,
                2, withAlpha(VisualSettings.accentColor, 210));
    }

    private int performanceContentBottom() {
        return PERFORMANCE_CONTROLS_TOP
                + (PERFORMANCE_CONTROL_COUNT - 1) * (PERFORMANCE_ROW_HEIGHT + PERFORMANCE_ROW_GAP)
                + PERFORMANCE_ROW_HEIGHT;
    }

    private int maxPerformanceScroll() {
        int contentBottom = performanceContentBottom();
        int viewportBottom = detailH - 9;
        return Math.max(0, contentBottom - viewportBottom);
    }

    private void drawPerformanceScrollbar(GuiGraphics g) {
        int trackX = detailX + detailW - 4;
        int trackY = detailY + 58;
        int trackBottom = detailY + detailH - 12;
        int trackHeight = Math.max(1, trackBottom - trackY);
        int maxScroll = maxPerformanceScroll();
        if (maxScroll <= 0) return;

        g.fill(trackX, trackY, trackX + 2, trackBottom, 0x553D5065);
        int contentHeight = performanceContentBottom() - PERFORMANCE_BODY_TOP;
        int viewportHeight = trackHeight;
        int thumbHeight = Math.max(24,
                Math.min(trackHeight, Math.round(trackHeight * (viewportHeight / (float) contentHeight))));
        int travel = trackHeight - thumbHeight;
        int thumbY = trackY + Math.round(travel * (performanceScroll / (float) maxScroll));
        round(g, trackX - 1, thumbY, trackX + 3, thumbY + thumbHeight,
                2, withAlpha(VisualSettings.accentColor, 210));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY,
                                 double horizontalAmount, double verticalAmount) {
        double virtualMouseX = mouseX / uiScale;
        double virtualMouseY = mouseY / uiScale;
        if (selectedPage == 0 && inside(virtualMouseX, virtualMouseY,
                detailX, detailY + HUD_CONTROL_VIEW_TOP, detailW, detailH - (HUD_CONTROL_VIEW_TOP + 9))) {
            hudScroll = Math.max(0, Math.min(maxHudScroll(),
                    hudScroll - (int) Math.round(verticalAmount * 24.0)));
            controlsDirty = true;
            return true;
        }
        if (selectedPage == 3 && inside(virtualMouseX, virtualMouseY,
                detailX, detailY + MOTION_CONTROL_TOP, detailW, detailH - (MOTION_CONTROL_TOP + 9))) {
            motionScroll = Math.max(0, Math.min(maxMotionScroll(),
                    motionScroll - (int) Math.round(verticalAmount * 24.0)));
            controlsDirty = true;
            return true;
        }
        if (selectedPage == 4 && verticalAmount != 0.0
                && inside(virtualMouseX, virtualMouseY,
                detailX, detailY + 42, detailW, detailH - 51)) {
            toolsScroll = Math.max(0, Math.min(maxToolsScroll(),
                    toolsScroll - (int) Math.round(verticalAmount * 42.0)));
            return true;
        }
        if (selectedPage == 6 && verticalAmount != 0.0
                && inside(virtualMouseX, virtualMouseY,
                detailX, detailY + 42, detailW, detailH - 51)) {
            screenshotScroll = Math.max(0, Math.min(maxScreenshotScroll(),
                    screenshotScroll - (int) Math.round(verticalAmount * 42.0)));
            return true;
        }
        if (selectedPage == 5 && inside(virtualMouseX, virtualMouseY,
                detailX, detailY + PERFORMANCE_BODY_TOP, detailW, detailH - (PERFORMANCE_BODY_TOP + 9))) {
            performanceScroll = Math.max(0, Math.min(maxPerformanceScroll(),
                    performanceScroll - (int) Math.round(verticalAmount * 24.0)));
            controlsDirty = true;
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (hexInputFocused && selectedPage == 1) return handleHexInputKey(event.key());
        if (waitingForSnaplookKey) {
            if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
                waitingForSnaplookKey = false;
                snaplookKeyConflict = false;
                controlsDirty = true;
                return true;
            }
            if (event.key() == GLFW.GLFW_KEY_UNKNOWN || event.key() < 0) return true;
            if (!ApexSnapLook.setKeyCode(event.key())) {
                snaplookKeyConflict = true;
                controlsDirty = true;
                return true;
            }
            waitingForSnaplookKey = false;
            snaplookKeyConflict = false;
            ClientConfig.save();
            controlsDirty = true;
            return true;
        }
        if (waitingForFreelookKey) {
            if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
                waitingForFreelookKey = false;
                controlsDirty = true;
                return true;
            }
            if (event.key() == GLFW.GLFW_KEY_UNKNOWN || event.key() < 0) return true;
            if (!ApexFreeLook.setKeyCode(event.key())) {
                freelookKeyConflict = true;
                controlsDirty = true;
                return true;
            }
            waitingForFreelookKey = false;
            freelookKeyConflict = false;
            ClientConfig.save();
            controlsDirty = true;
            return true;
        }
        if (waitingForFreelookToggleKey) {
            if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
                waitingForFreelookToggleKey = false;
                freelookToggleKeyConflict = false;
                controlsDirty = true;
                return true;
            }
            if (event.key() == GLFW.GLFW_KEY_UNKNOWN || event.key() < 0) return true;
            if (!ApexFreeLook.setToggleKeyCode(event.key())) {
                freelookToggleKeyConflict = true;
                controlsDirty = true;
                return true;
            }
            waitingForFreelookToggleKey = false;
            freelookToggleKeyConflict = false;
            ClientConfig.save();
            controlsDirty = true;
            return true;
        }
        if (waitingForFreecamKey) {
            if (event.key() == GLFW.GLFW_KEY_ESCAPE) { waitingForFreecamKey = false; freecamKeyConflict = false; controlsDirty = true; return true; }
            if (event.key() == GLFW.GLFW_KEY_UNKNOWN || event.key() < 0) return true;
            if (!ApexFreecam.setToggleKeyCode(event.key())) { freecamKeyConflict = true; controlsDirty = true; return true; }
            waitingForFreecamKey = false; freecamKeyConflict = false; ClientConfig.save(); controlsDirty = true; return true;
        }
        if (waitingForFreecamMovementKey) {
            if (event.key() == GLFW.GLFW_KEY_ESCAPE) { waitingForFreecamMovementKey = false; freecamMovementKeyConflict = false; controlsDirty = true; return true; }
            if (event.key() == GLFW.GLFW_KEY_UNKNOWN || event.key() < 0) return true;
            if (!ApexFreecam.setMovementKeyCode(event.key())) { freecamMovementKeyConflict = true; controlsDirty = true; return true; }
            waitingForFreecamMovementKey = false; freecamMovementKeyConflict = false; ClientConfig.save(); controlsDirty = true; return true;
        }
        if (selectedPage == 4 && event.key() == GLFW.GLFW_KEY_PAGE_UP) {
            toolsScroll = Math.max(0, toolsScroll - Math.max(80, detailH / 2));
            return true;
        }
        if (selectedPage == 4 && event.key() == GLFW.GLFW_KEY_PAGE_DOWN) {
            toolsScroll = Math.min(maxToolsScroll(),
                    toolsScroll + Math.max(80, detailH / 2));
            return true;
        }
        if (selectedPage == 6 && event.key() == GLFW.GLFW_KEY_PAGE_UP) {
            screenshotScroll = Math.max(0, screenshotScroll - Math.max(80, detailH / 2));
            return true;
        }
        if (selectedPage == 6 && event.key() == GLFW.GLFW_KEY_PAGE_DOWN) {
            screenshotScroll = Math.min(maxScreenshotScroll(),
                    screenshotScroll + Math.max(80, detailH / 2));
            return true;
        }
        return super.keyPressed(event);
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
            if (page != selectedPage) {
                hexInputFocused = false;
                if (colorDragMode != ColorDragMode.NONE) {
                    colorDragMode = ColorDragMode.NONE;
                    saveCustomColors();
                }
                controls.clear();
                controlsPage = -1;
                controlsDirty = true;
            }
            selectedPage = page;
            if (selectedPage == 1) syncActiveColorModel();
            return true;
        }

        if (selectedPage == 5 && !inside(mouseX, mouseY,
                detailX, detailY + 55, detailW, detailH - 64)) {
            return super.mouseClicked(event, doubleClick);
        }
        if (selectedPage == 2 && clickViewmodelEditor(mouseX, mouseY)) return true;
        if (selectedPage == 0 && clickHudEditorPreview(mouseX, mouseY)) return true;
        if (selectedPage == 0 && !inside(mouseX, mouseY,
                detailX, detailY + HUD_CONTROL_VIEW_TOP, detailW,
                detailH - (HUD_CONTROL_VIEW_TOP + 9))) {
            return super.mouseClicked(event, doubleClick);
        }
        if (selectedPage == 1 && clickStyleCustomizer(mouseX, mouseY)) return true;
        if (selectedPage == 4 && clickPreset(mouseX, mouseY)) return true;
        if (selectedPage == 5 && clickPerformanceProfile(mouseX, mouseY)) return true;
        if (selectedPage == 6 && clickScreenshotGallery(mouseX, mouseY)) return true;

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
        if (colorDragMode != ColorDragMode.NONE && event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            colorDragX += offsetX / uiScale;
            colorDragY += offsetY / uiScale;
            updateColorDrag(colorDragX, colorDragY);
            return true;
        }
        if (draggingControl != null && event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            draggingMouseX += offsetX / uiScale;
            updateDraggedSlider(draggingControl, draggingMouseX);
            return true;
        }
        return super.mouseDragged(event, offsetX, offsetY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && colorDragMode != ColorDragMode.NONE) {
            colorDragMode = ColorDragMode.NONE;
            saveCustomColors();
            return true;
        }
        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && draggingControl != null) {
            draggingControl = null;
            controlsDirty = true;
            ClientConfig.save();
            Minecraft.getInstance().options.save();
            return true;
        }
        return super.mouseReleased(event);
    }

    private static void updateDraggedSlider(Control control, double mouseX) {
        int trackX = control.x() + 147;
        int trackW = Math.max(16, control.w() - 194);
        double amount = Math.max(0.0, Math.min(1.0, (mouseX - trackX) / trackW));
        double value = control.min() + (control.max() - control.min()) * amount;
        control.slider().accept(value);
    }

    private boolean clickScreenshotGallery(double mouseX, double mouseY) {
        int buttonW = 88;
        int gap = 8;
        int right = detailX + detailW - 12;
        int headerY = detailY + 11;
        if (inside(mouseX, mouseY, right - buttonW * 2 - gap, headerY, buttonW, 27)) {
            ApexScreenshotGallery.refresh(Minecraft.getInstance());
            return true;
        }
        if (inside(mouseX, mouseY, right - buttonW, headerY, buttonW, 27)) {
            ApexCaptureTools.openScreenshotFolder();
            return true;
        }

        List<ApexScreenshotGallery.Entry> shots = ApexScreenshotGallery.recent();
        int x = detailX + 14;
        int y = detailY + 66 - screenshotScroll + 24;
        int w = detailW - 28;
        int columns = 2;
        int gapX = 9;
        int cardW = Math.max(1, (w - gapX) / columns);
        int cardH = 112;
        int rowGap = 9;
        for (int i = 0; i < shots.size(); i++) {
            int row = i / columns;
            int column = i % columns;
            int cardX = x + column * (cardW + gapX);
            int cardY = y + row * (cardH + rowGap);
            if (inside(mouseX, mouseY, cardX + 158, cardY + 79, 52, 23)) {
                ApexCaptureTools.copyScreenshot(shots.get(i).path());
                return true;
            }
            if (inside(mouseX, mouseY, cardX + 216, cardY + 79, 50, 23)) {
                ApexScreenshotGallery.open(shots.get(i));
                return true;
            }
        }
        return false;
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
        VisualSettings.lightweightUi = profile == 0;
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
                VisualSettings.glassBlur = false;
                VisualSettings.animationsEnabled = false;
                VisualSettings.reducedMotion = true;
                VisualSettings.selfAuraEnabled = false;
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
                VisualSettings.glassBlur = false;
                VisualSettings.animationsEnabled = true;
                VisualSettings.reducedMotion = false;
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
                VisualSettings.glassBlur = true;
                VisualSettings.animationsEnabled = true;
                VisualSettings.reducedMotion = false;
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
        int y = detailY + 84 - toolsScroll;
        int w = detailW - 28;

        int buttonW = 90;
        int gap = 8;
        int right = detailX + detailW - 12;
        int headerY = detailY + 11;
        if (inside(mouseX, mouseY, right - buttonW * 2 - gap, headerY, buttonW, 27)) {
            // Use Minecraft's own saved multiplayer list, preserving existing servers.
            Minecraft.getInstance().setScreen(new JoinMultiplayerScreen(this));
            return true;
        }
        if (inside(mouseX, mouseY, right - buttonW, headerY, buttonW, 27)) {
            Minecraft.getInstance().setScreen(new ApexProfileManagerScreen(this));
            return true;
        }

        buttonW = 48;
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

        int captureY = y + 314;
        if (inside(mouseX, mouseY, x + w - 208, captureY + 12, 112, 26)) {
            ApexCaptureTools.captureAndOfferCopy(Minecraft.getInstance());
            return true;
        }
        if (inside(mouseX, mouseY, x + w - 88, captureY + 12, 78, 26)) {
            ApexCaptureTools.openScreenshotFolder();
            return true;
        }

        int replayY = y + 368;
        if (!ApexFlashbackIntegration.isInstalled()) {
            if (inside(mouseX, mouseY, x + w - 142, replayY + 20, 132, 26)) {
                ApexFlashbackIntegration.openProjectPage();
                return true;
            }
        } else {
            ApexFlashbackIntegration.State replayState = ApexFlashbackIntegration.state();
            boolean recording = replayState == ApexFlashbackIntegration.State.RECORDING
                    || replayState == ApexFlashbackIntegration.State.PAUSED;
            int controlsX = x + w - 226;
            if (inside(mouseX, mouseY, controlsX, replayY + 20, 64, 26)) {
                ApexFlashbackIntegration.toggleRecording();
                return true;
            }
            if (inside(mouseX, mouseY, controlsX + 70, replayY + 20, 64, 26) && recording) {
                ApexFlashbackIntegration.togglePause();
                return true;
            }
            if (inside(mouseX, mouseY, controlsX + 140, replayY + 20, 86, 26)) {
                ApexFlashbackIntegration.openReplayFolder();
                return true;
            }
        }

        int resetY = y + 3 * 72 + 8;
        if (inside(mouseX, mouseY, x + w - 310, resetY + 13, 96, 26)) {
            Minecraft.getInstance().setScreen(new ApexCrystalOptimizerScreen(this));
            return true;
        }
        if (inside(mouseX, mouseY, x + w - 208, resetY + 13, 96, 26)) {
            Minecraft.getInstance().setScreen(new ApexZoomSettingsScreen(this));
            return true;
        }
        if (inside(mouseX, mouseY, x + w - 106, resetY + 13, 96, 26)) {
            Minecraft.getInstance().setScreen(new ApexCinematicCameraScreen(this));
            return true;
        }
        if (inside(mouseX, mouseY, x, resetY, w - 322, 52)) {
            VisualSettings.setTheme(0);
            VisualSettings.neonHudEnabled = true;
            VisualSettings.neonHudDynamic = true;
            VisualSettings.neonHudBackgrounds = false;
            VisualSettings.neonHudGlow = 0.68f;
            VisualSettings.crosshairColor = 0xFFFF4FCB;
            VisualSettings.cinematicSmoothingEnabled = false;
            VisualSettings.cinematicSmoothing = 0.35f;
            VisualSettings.cinematicFovEnabled = false;
            VisualSettings.cinematicFov = 90.0f;
            VisualSettings.zoomEnabled = true;
            VisualSettings.zoomStrength = 4.0f;
            VisualSettings.zoomSmooth = true;
            VisualSettings.crystalOptimizerEnabled = true;
            VisualSettings.crystalOptimizerKeepRender = false;
            VisualSettings.foodHudEnabled = true;
            VisualSettings.foodHudShowFoodPreview = true;
            VisualSettings.foodHudShowSaturation = true;
            VisualSettings.foodHudColor = 0xFFFFFFFF;
            ApexCinematicCamera.clearPath();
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
            VisualSettings.glassBlur = true;
            VisualSettings.glassBlurStrength = 50;
            VisualSettings.uiSurfaceOpacity = 0.88f;
            VisualSettings.uiCornerScale = 1.0f;
            VisualSettings.lightweightUi = false;
            VisualSettings.scoreboardScale = 1.0f;
            VisualSettings.scoreboardX = 0;
            VisualSettings.scoreboardY = 0;
            VisualSettings.resetArmorHud();
            VisualSettings.resetHitColor();
            VisualSettings.resetHitSwingAnimation();
            VisualSettings.selfAuraEnabled = false;
            VisualSettings.selfAuraIntensity = 0.65f;
            VisualSettings.animationSpeed = 1.0f;
            VisualSettings.connectionEnabled = false;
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
        int x = panelX + 14;
        int y = panelY + 82;
        int w = 174;
        for (int i = 0; i < PAGES.length; i++) {
            int itemY = y + i * 68;
            if (inside(mouseX, mouseY, x + 8, itemY, w - 16, 56)) return i;
        }
        return -1;
    }








    private static int[][] buildRoundCornerInsets() {
        int[][] insets = new int[MAX_CACHED_CORNER_RADIUS + 1][];
        for (int radius = 0; radius <= MAX_CACHED_CORNER_RADIUS; radius++) {
            insets[radius] = new int[radius];
            for (int row = 0; row < radius; row++) {
                double dy = radius - row - 0.5;
                insets[radius][row] = radius
                        - (int) Math.floor(Math.sqrt(radius * radius - dy * dy));
            }
        }
        return insets;
    }


    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private static void drawGlassSurface(GuiGraphics g, int x1, int y1, int x2, int y2,
                                          int radius, int fill, int rimAlpha, int highlightAlpha) {
        ApexEditorComponents.drawGlassSurface(g, x1, y1, x2, y2, radius,
                fill, rimAlpha, highlightAlpha, VisualSettings.accentColor);
    }

    private static void round(GuiGraphics g, int x1, int y1, int x2, int y2,
                              int radius, int color) {
        if (x2 <= x1 || y2 <= y1) return;
        int r = Math.max(0, Math.min(radius, Math.min((x2 - x1) / 2, (y2 - y1) / 2)));
        if (r == 0) {
            g.fill(x1, y1, x2, y2, color);
            return;
        }
        g.fill(x1 + r, y1, x2 - r, y2, color);
        g.fill(x1, y1 + r, x2, y2 - r, color);
        int[] insets;
        if (r <= MAX_CACHED_CORNER_RADIUS) {
            insets = ROUND_CORNER_INSETS[r];
        } else {
            insets = new int[r];
            for (int row = 0; row < r; row++) {
                double dy = r - row - 0.5;
                insets[row] = r - (int) Math.floor(Math.sqrt(r * r - dy * dy));
            }
        }
        for (int row = 0; row < r; row++) {
            int inset = insets[row];
            g.fill(x1 + inset, y1 + row, x2 - inset, y1 + row + 1, color);
            g.fill(x1 + inset, y2 - row - 1, x2 - inset, y2 - row, color);
        }
    }


    private static int withAlpha(int color, int alpha) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (color & 0x00FFFFFF);
    }

    @Override
    public void onClose() {
        ClientConfig.save();
        Minecraft.getInstance().setScreen(returnScreen);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}