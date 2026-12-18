package com.apex.client.gui;

import com.apex.client.VisualSettings;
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
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleConsumer;

public final class ApexClientScreen extends Screen {
    private static final int OUTER_RADIUS = 142;
    private static final int INNER_RADIUS = 66;
    private static final int PERFORMANCE_BODY_TOP = 55;
    private static final int PERFORMANCE_CONTENT_TOP = 61;
    private static final int PERFORMANCE_PROFILE_TOP = 228;
    private static final int PERFORMANCE_CONTROLS_TOP = 280;
    private static final int PERFORMANCE_ROW_HEIGHT = 23;
    private static final int PERFORMANCE_ROW_GAP = 2;
    private static final int PERFORMANCE_CONTROL_COUNT = 13;
    private static final int HUD_CONTROL_TOP = 205;
    private static final int HUD_CONTROL_VIEW_TOP = 197;
    private static final int HUD_CONTROL_ROW_HEIGHT = 21;
    private static final int HUD_CONTROL_ROW_GAP = 1;
    private static final int HUD_CONTROL_COUNT = 19;
    private static final int MAX_CACHED_CORNER_RADIUS = 24;
    private static final int[][] ROUND_CORNER_INSETS = buildRoundCornerInsets();
    private static final int[][] CENTER_DISC_OUTER = buildDiscSpans(INNER_RADIUS - 5);
    private static final int[][] CENTER_DISC_INNER = buildDiscSpans(INNER_RADIUS - 8);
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
    private static final String[] THEME_LABELS = {
            "LIQUID GLASS", "FROSTED GLASS", "GLASSMORPHISM", "NEUMORPHISM",
            "SKEUOMORPHIC", "FLAT DESIGN", "MATERIAL DESIGN", "CLAYMORPHISM",
            "AURORA UI", "HOLOGRAPHIC UI"
    };

    private static final int[] PALETTE = {
            0xFF8BE9FF, 0xFFB9A4FF, 0xFFFF9EC7, 0xFF83E6B2,
            0xFFFFCA7A, 0xFF86AFFF, 0xFF80E8E0, 0xFFFFFFFF
    };

    private static final Page[] PAGES = {
            new Page("HUD", "Shape every on-screen detail", Items.COMPASS),
            new Page("THEMES", "Choose the client's material language", Items.AMETHYST_SHARD),
            new Page("VIEWMODEL", "Tune the first-person hand and item", Items.SPYGLASS),
            new Page("MOTION", "Control movement, easing and swing feel", Items.CLOCK),
            new Page("PRESETS", "Save or restore your visual setup", Items.BOOK),
            new Page("PERFORMANCE", "Tune render load and inspect optimization support", Items.REDSTONE)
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
    private static final int[][][] SEGMENT_SPANS = buildSegmentSpans();
    private static final int[][][] SEGMENT_EDGE_POINTS = buildSegmentEdgePoints();

    private record Page(String title, String subtitle, Item icon) {}
    private record Control(int x, int y, int w, int h, String label, String value,
                           double current, double min, double max,
                           DoubleConsumer slider, Runnable action) {}

    private final List<Control> controls = new ArrayList<>();
    private final float[] segmentHover = new float[PAGES.length];
    private boolean controlsDirty = true;
    private int controlsPage = -1;
    private int selectedPage;
    private float uiScale = 1.0f;
    private int panelX, panelY, panelW, panelH;
    private int wheelX, wheelY;
    private int detailX, detailY, detailW, detailH;
    private int themeGridY;
    private int themePaletteY;
    private long lastFrameNanos;
    private float transition = 1.0f;
    private float pageTransition = 1.0f;
    private int lastSelectedPage = -1;
    private Control draggingControl;
    private double draggingMouseX;
    private boolean draggingHudPreview;
    private int hudPreviewCanvasX, hudPreviewCanvasY, hudPreviewCanvasW, hudPreviewCanvasH;
    private int hudPreviewElementX, hudPreviewElementY, hudPreviewElementW, hudPreviewElementH;
    private double hudPreviewGrabX, hudPreviewGrabY;
    private int hudSnapGuideX = -1, hudSnapGuideY = -1;
    private long nextHudPreviewUpdateNanos;
    private String hudPreviewFpsText = "FPS  --";
    private String hudPreviewCoordinatesText = "XYZ  --";
    private String hudPreviewPingText = "PING  --";
    private String hudPreviewTimeText = "TIME  --:--";
    private String hudPreviewBiomeText = "BIOME  --";
    private int performanceScroll;
    private int hudScroll;

    public ApexClientScreen() {
        super(Component.literal("Apex Visual Client"));
    }

    @Override
    protected void init() {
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
        wheelX = panelX + 238;
        wheelY = panelY + panelH / 2 + 8;
        detailX = panelX + 470;
        detailY = panelY + 76;
        detailW = panelW - 490;
        detailH = panelH - 98;
        if (detailW < 250) {
            detailX = panelX + 450;
            detailW = panelW - 470;
        }
        performanceScroll = Math.min(performanceScroll, maxPerformanceScroll());
        hudScroll = Math.min(hudScroll, maxHudScroll());
        controlsDirty = true;
        controlsPage = -1;
        lastFrameNanos = System.nanoTime();
        transition = 0.0f;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        // Blur is optional because it costs GPU time on lower-end systems.
        if (VisualSettings.glassBlur) {
            super.renderBackground(graphics, mouseX, mouseY, delta);
        }
        graphics.fill(0, 0, width, height,
                VisualSettings.glassBlur ? 0x70050A14 : 0xA0050A14);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        int virtualMouseX = Math.round(mouseX / uiScale);
        int virtualMouseY = Math.round(mouseY / uiScale);
        graphics.pose().pushMatrix();
        graphics.pose().scale(uiScale, uiScale);

        long now = System.nanoTime();
        float frameDelta = Math.max(0.0f, Math.min(0.05f, (now - lastFrameNanos) / 1_000_000_000.0f));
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
        drawWheel(graphics, virtualMouseX, virtualMouseY, frameDelta, now);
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
        graphics.pose().popMatrix();
    }

    private void drawBackdrop(GuiGraphics g, long now) {
        int surface = switch (VisualSettings.themeIndex) {
            case 3 -> 0xA9192639;
            case 4 -> 0xA920212A;
            case 5 -> 0x98121A25;
            case 7 -> 0xA6283044;
            case 8, 9 -> 0xA8121A32;
            default -> 0x94101D2C;
        };
        round(g, panelX - 2, panelY + 5, panelX + panelW + 2, panelY + panelH + 5, 22, 0x55000000);
        drawGlassSurface(g, panelX, panelY, panelX + panelW, panelY + panelH,
                20, surface, 58, 30);
        g.fill(panelX + 24, panelY + 57, panelX + panelW - 24, panelY + 58,
                withAlpha(0xFFFFFFFF, 35));
        int accent = withAlpha(VisualSettings.accentColor, 140);
        g.fill(panelX + 24, panelY + 57, panelX + 150, panelY + 58, accent);
        g.fill(panelX + 1, panelY + 1, panelX + panelW - 1, panelY + 2,
                withAlpha(0xFFFFFFFF, 40));
        if (VisualSettings.themeIndex == 0 || VisualSettings.themeIndex == 8 || VisualSettings.themeIndex == 9) {
            boolean animated = VisualSettings.animationsEnabled && !VisualSettings.reducedMotion;
            float pulse = animated
                    ? 0.5f + 0.5f * (float) Math.sin(now / 1_100_000_000.0) : 0.5f;
            int glow = withAlpha(VisualSettings.accentColor, Math.round(22 + pulse * 20));
            g.fill(panelX + 3, panelY + 4, panelX + 5, panelY + panelH - 4, glow);
            g.fill(panelX + panelW - 5, panelY + 4, panelX + panelW - 3, panelY + panelH - 4,
                    withAlpha(VisualSettings.secondaryColor, Math.round(14 + pulse * 14)));

            // A slow specular sweep gives the Liquid Glass surface a moving reflection.
            int sweepWidth = Math.min(112, Math.max(24, panelW / 8));
            int sweepRange = Math.max(1, panelW - sweepWidth - 48);
            float sweepPhase = animated ? (now % 3_200_000_000L) / 3_200_000_000.0f : 0.5f;
            int sweepX = panelX + 24 + Math.round(sweepPhase * sweepRange);
            round(g, sweepX, panelY + 1, sweepX + sweepWidth, panelY + 3, 2,
                    withAlpha(0xFFFFFFFF, Math.round(42 + pulse * 24)));
        }
    }

    private void drawHeader(GuiGraphics g, long now) {
        g.drawString(font, "APEX", panelX + 24, panelY + 18, 0xFFF7FAFF, false);
        g.drawString(font, "VISUAL CLIENT", panelX + 80, panelY + 20,
                VisualSettings.accentColor, false);
        g.drawString(font, "1.21.11  /  PERSONALIZATION STUDIO",
                panelX + 24, panelY + 39, 0xFF8392A8, false);

        String state = THEME_LABELS[VisualSettings.themeIndex];
        int stateX = panelX + panelW - font.width(state) - 26;
        g.drawString(font, state, stateX, panelY + 20, 0xFFD7E3F0, false);
        g.drawString(font, "RIGHT SHIFT  ·  CLOSE", panelX + panelW - 150,
                panelY + 39, 0xFF77869B, false);
    }

    private void drawWheel(GuiGraphics g, int mouseX, int mouseY, float delta, long now) {
        int hovered = pageAt(mouseX, mouseY);
        float animationRate = (!VisualSettings.animationsEnabled || VisualSettings.reducedMotion)
                ? 1.0f : 1.0f - (float) Math.pow(0.001, delta * 7.0);
        for (int i = 0; i < PAGES.length; i++) {
            float target = i == selectedPage || i == hovered ? 1.0f : 0.0f;
            segmentHover[i] += (target - segmentHover[i]) * animationRate;
            int start = -122 + i * 60;
            int end = start + 56;
            int base = i == selectedPage ? withAlpha(VisualSettings.accentColor, 108)
                    : withAlpha(0xFFB8C7D9, 37 + Math.round(segmentHover[i] * 18));
            drawSegment(g, wheelX, wheelY, INNER_RADIUS, OUTER_RADIUS,
                    start, end, base);

            // The active segment gets the decorative rim; inactive slices keep their cached fill only.
            // This avoids submitting six full rings of tiny quads every frame.
            if (i == selectedPage) {
                drawArcEdges(g, wheelX, wheelY, INNER_RADIUS, OUTER_RADIUS,
                        start, end, withAlpha(VisualSettings.accentColor, 215));
            }

            double angle = Math.toRadians(-94 + i * 60);
            int iconX = wheelX + (int) Math.round(Math.cos(angle) * 106);
            int iconY = wheelY + (int) Math.round(Math.sin(angle) * 106);
            float iconScale = 1.0f;
            g.pose().pushMatrix();
            g.pose().translate(iconX - 8 * iconScale, iconY - 8 * iconScale);
            g.pose().scale(iconScale, iconScale);
            g.renderItem(PAGE_ICON_STACKS[i], 0, 0);
            g.pose().popMatrix();

            String label = PAGES[i].title();
            int labelX = iconX - font.width(label) / 2;
            g.drawString(font, label, labelX, iconY + 13,
                    i == selectedPage ? 0xFFFFFFFF : 0xFFB9C6D7, false);
        }

        drawDisc(g, wheelX, wheelY, INNER_RADIUS - 5, 0xD90A1421);
        drawDisc(g, wheelX, wheelY, INNER_RADIUS - 8, withAlpha(VisualSettings.accentColor, 22));
        String top = "APEX";
        g.drawString(font, top, wheelX - font.width(top) / 2, wheelY - 19, 0xFFFFFFFF, false);
        String selected = PAGES[selectedPage].title();
        g.drawString(font, selected, wheelX - font.width(selected) / 2, wheelY - 3,
                VisualSettings.accentColor, false);
        String hint = "SELECT";
        g.drawString(font, hint, wheelX - font.width(hint) / 2, wheelY + 15, 0xFF7F90A8, false);

        g.drawString(font, "CLICK A SEGMENT TO OPEN",
                wheelX - 85, wheelY + OUTER_RADIUS + 25, 0xFF718198, false);
    }

    private void drawDetailPanel(GuiGraphics g, int mouseX, int mouseY, long now) {
        int right = detailX + detailW;
        drawGlassSurface(g, detailX, detailY, right, detailY + detailH,
                15, 0x7A07111F, 54, 24);
        g.fill(detailX + 13, detailY + 13, detailX + 15, detailY + 43,
                withAlpha(VisualSettings.accentColor, 220));
        Page page = PAGES[selectedPage];
        g.drawString(font, page.title(), detailX + 25, detailY + 14, 0xFFF2F6FC, false);
        g.drawString(font, page.subtitle(), detailX + 25, detailY + 29, 0xFF8292A8, false);

        if (selectedPage == 1) {
            ensureControlsBuilt();
            drawThemeGrid(g, mouseX, mouseY, now);
        } else if (selectedPage == 4) {
            ensureControlsBuilt();
            drawPresets(g, mouseX, mouseY);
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
        g.fill(hudPreviewCanvasX + 1, hudPreviewCanvasY + 1,
                hudPreviewCanvasX + hudPreviewCanvasW - 1, hudPreviewCanvasY + 2,
                withAlpha(0xFFFFFFFF, 32));
        g.drawString(font, "LIVE HUD LAYOUT  ·  DRAG TO PLACE",
                hudPreviewCanvasX + 9, hudPreviewCanvasY + 7, 0xFF879BB2, false);

        int safeWidth = Math.max(1, hudPreviewCanvasW - 18);
        int safeHeight = Math.max(1, hudPreviewCanvasH - 32);
        int guiWidth = Math.max(1, client.getWindow().getGuiScaledWidth());
        int guiHeight = Math.max(1, client.getWindow().getGuiScaledHeight());
        hudPreviewElementW = Math.min(230, Math.max(100, hudPreviewCanvasW - 32));
        int previewLines = (VisualSettings.hudShowFps ? 1 : 0)
                + (VisualSettings.hudShowCoordinates ? 1 : 0)
                + (VisualSettings.hudShowPing ? 1 : 0)
                + (VisualSettings.hudShowWorldTime ? 1 : 0)
                + (VisualSettings.hudShowBiome ? 1 : 0);
        hudPreviewElementH = Math.max(18, 8 + previewLines * 14);
        int usableX = Math.max(1, safeWidth - hudPreviewElementW);
        int usableY = Math.max(1, safeHeight - hudPreviewElementH);
        hudPreviewElementX = hudPreviewCanvasX + 9
                + Math.round(VisualSettings.hudX / (float) guiWidth * usableX);
        hudPreviewElementY = hudPreviewCanvasY + 28
                + Math.round(VisualSettings.hudY / (float) guiHeight * usableY);
        hudPreviewElementX = Math.max(hudPreviewCanvasX + 5,
                Math.min(hudPreviewElementX, hudPreviewCanvasX + hudPreviewCanvasW - hudPreviewElementW - 5));
        hudPreviewElementY = Math.max(hudPreviewCanvasY + 26,
                Math.min(hudPreviewElementY, hudPreviewCanvasY + hudPreviewCanvasH - hudPreviewElementH - 5));

        if (hudSnapGuideX >= 0) {
            g.fill(hudSnapGuideX, hudPreviewCanvasY + 25, hudSnapGuideX + 1,
                    hudPreviewCanvasY + hudPreviewCanvasH - 5,
                    withAlpha(VisualSettings.accentColor, 145));
        }
        if (hudSnapGuideY >= 0) {
            g.fill(hudPreviewCanvasX + 5, hudSnapGuideY,
                    hudPreviewCanvasX + hudPreviewCanvasW - 5, hudSnapGuideY + 1,
                    withAlpha(VisualSettings.accentColor, 145));
        }

        boolean hovered = inside(mouseX, mouseY, hudPreviewElementX, hudPreviewElementY,
                hudPreviewElementW, hudPreviewElementH);
        if (VisualSettings.hudBackground) {
            round(g, hudPreviewElementX, hudPreviewElementY,
                    hudPreviewElementX + hudPreviewElementW, hudPreviewElementY + hudPreviewElementH,
                    4, withAlpha(0xFF0A1422, Math.round(VisualSettings.hudOpacity * 190)));
        }
        int previewLineY = 3;
        int previewTextAlpha = Math.round(VisualSettings.hudOpacity * 255.0f);
        if (VisualSettings.hudShowFps) {
            g.drawString(font, hudPreviewFpsText, hudPreviewElementX + 5,
                    hudPreviewElementY + previewLineY,
                    withAlpha(VisualSettings.accentColor, previewTextAlpha), false);
            previewLineY += 14;
        }
        if (VisualSettings.hudShowCoordinates) {
            String coords = hudPreviewCoordinatesText;
            if (font.width(coords) > hudPreviewElementW - 10) {
                coords = font.plainSubstrByWidth(coords, hudPreviewElementW - 14);
            }
            g.drawString(font, coords, hudPreviewElementX + 5,
                    hudPreviewElementY + previewLineY,
                    withAlpha(VisualSettings.secondaryColor, previewTextAlpha), false);
            previewLineY += 14;
        }
        if (VisualSettings.hudShowPing) {
            drawPreviewRow(g, hudPreviewPingText, hudPreviewElementX, hudPreviewElementY,
                    previewLineY, hudPreviewElementW, VisualSettings.secondaryColor, previewTextAlpha);
            previewLineY += 14;
        }
        if (VisualSettings.hudShowWorldTime) {
            drawPreviewRow(g, hudPreviewTimeText, hudPreviewElementX, hudPreviewElementY,
                    previewLineY, hudPreviewElementW, VisualSettings.secondaryColor, previewTextAlpha);
            previewLineY += 14;
        }
        if (VisualSettings.hudShowBiome) {
            drawPreviewRow(g, hudPreviewBiomeText, hudPreviewElementX, hudPreviewElementY,
                    previewLineY, hudPreviewElementW, VisualSettings.secondaryColor, previewTextAlpha);
        }
        if (VisualSettings.customCrosshairEnabled) {
            ApexCrosshair.drawPreview(g,
                    hudPreviewCanvasX + hudPreviewCanvasW / 2,
                    hudPreviewCanvasY + hudPreviewCanvasH / 2);
        }
        if (hovered || draggingHudPreview) {
            round(g, hudPreviewElementX - 2, hudPreviewElementY - 2,
                    hudPreviewElementX + hudPreviewElementW + 2,
                    hudPreviewElementY + hudPreviewElementH + 2, 5,
                    withAlpha(VisualSettings.accentColor, 90));
            g.drawString(font, "DRAG", hudPreviewElementX + hudPreviewElementW - 35,
                    hudPreviewElementY - 10, 0xFFFFFFFF, false);
        }
    }

    private void drawPreviewRow(GuiGraphics g, String value, int x, int y,
                                int lineY, int maxWidth, int color, int alpha) {
        String line = value;
        if (font.width(line) > maxWidth - 10) {
            line = font.plainSubstrByWidth(line, Math.max(24, maxWidth - 14));
        }
        g.drawString(font, line, x + 5, y + lineY, withAlpha(color, alpha), false);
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

    private static int snapPosition(double position, int range) {
        double[] anchors = {0.0, range / 2.0, range};
        for (int i = 0; i < anchors.length; i++) {
            if (Math.abs(position - anchors[i]) <= 7.0) return i;
        }
        return -1;
    }

    private static String formatPreviewCoord(double value) {
        long tenths = Math.round(value * 10.0);
        long whole = tenths / 10L;
        int decimal = (int) Math.abs(tenths % 10L);
        return (tenths < 0 ? "-" : "") + Math.abs(whole) + "." + decimal;
    }

    private boolean beginHudPreviewDrag(double mouseX, double mouseY) {
        if (selectedPage != 0 || !inside(mouseX, mouseY,
                hudPreviewCanvasX, hudPreviewCanvasY, hudPreviewCanvasW, hudPreviewCanvasH)) {
            return false;
        }
        draggingHudPreview = true;
        boolean onElement = inside(mouseX, mouseY, hudPreviewElementX, hudPreviewElementY,
                hudPreviewElementW, hudPreviewElementH);
        hudPreviewGrabX = onElement ? mouseX - hudPreviewElementX : hudPreviewElementW / 2.0;
        hudPreviewGrabY = onElement ? mouseY - hudPreviewElementY : hudPreviewElementH / 2.0;
        updateHudPreviewPosition(mouseX, mouseY);
        return true;
    }

    private void updateHudPreviewPosition(double mouseX, double mouseY) {
        Minecraft client = Minecraft.getInstance();
        int guiWidth = Math.max(1, client.getWindow().getGuiScaledWidth());
        int guiHeight = Math.max(1, client.getWindow().getGuiScaledHeight());
        int safeWidth = Math.max(1, hudPreviewCanvasW - 18);
        int safeHeight = Math.max(1, hudPreviewCanvasH - 32);
        int usableX = Math.max(1, safeWidth - hudPreviewElementW);
        int usableY = Math.max(1, safeHeight - hudPreviewElementH);
        double localX = mouseX - hudPreviewCanvasX - 9 - hudPreviewGrabX;
        double localY = mouseY - hudPreviewCanvasY - 28 - hudPreviewGrabY;

        hudSnapGuideX = snapPosition(localX, usableX);
        hudSnapGuideY = snapPosition(localY, usableY);
        if (hudSnapGuideX >= 0) {
            localX = switch (hudSnapGuideX) {
                case 0 -> 0.0;
                case 1 -> usableX / 2.0;
                default -> usableX;
            };
            hudSnapGuideX = hudPreviewCanvasX + 9 + (int) Math.round(localX);
        }
        if (hudSnapGuideY >= 0) {
            localY = switch (hudSnapGuideY) {
                case 0 -> 0.0;
                case 1 -> usableY / 2.0;
                default -> usableY;
            };
            hudSnapGuideY = hudPreviewCanvasY + 28 + (int) Math.round(localY);
        }

        double amountX = Math.max(0.0, Math.min(1.0, localX / usableX));
        double amountY = Math.max(0.0, Math.min(1.0, localY / usableY));
        VisualSettings.hudX = Math.round((float) (amountX * guiWidth));
        VisualSettings.hudY = Math.round((float) (amountY * guiHeight));
        VisualSettings.sanitize();
        controlsDirty = true;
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
                : selectedPage == 5 ? detailY + PERFORMANCE_CONTROLS_TOP - performanceScroll : detailY + 63;
        int h = selectedPage == 5 ? PERFORMANCE_ROW_HEIGHT
                : selectedPage == 0 ? HUD_CONTROL_ROW_HEIGHT : 27;
        int gap = selectedPage == 5 ? PERFORMANCE_ROW_GAP
                : selectedPage == 0 ? HUD_CONTROL_ROW_GAP : 4;

        switch (selectedPage) {
            case 0 -> {
                Minecraft client = Minecraft.getInstance();
                addToggle(x, y, w, h, "HUD visibility", VisualSettings.hudEnabled,
                        value -> VisualSettings.hudEnabled = value);
                y += h + gap;
                addToggle(x, y, w, h, "Background panel", VisualSettings.hudBackground,
                        value -> VisualSettings.hudBackground = value);
                y += h + gap;
                addToggle(x, y, w, h, "Dynamic color fade", VisualSettings.hudDynamicColor,
                        value -> VisualSettings.hudDynamicColor = value);
                y += h + gap;
                addToggle(x, y, w, h, "Fade in / fade out", VisualSettings.hudFade,
                        value -> VisualSettings.hudFade = value);
                y += h + gap;
                addToggle(x, y, w, h, "Show FPS", VisualSettings.hudShowFps,
                        value -> VisualSettings.hudShowFps = value);
                y += h + gap;
                addToggle(x, y, w, h, "Show coordinates", VisualSettings.hudShowCoordinates,
                        value -> VisualSettings.hudShowCoordinates = value);
                y += h + gap;
                addToggle(x, y, w, h, "Show ping", VisualSettings.hudShowPing,
                        value -> VisualSettings.hudShowPing = value);
                y += h + gap;
                addToggle(x, y, w, h, "Show world time", VisualSettings.hudShowWorldTime,
                        value -> VisualSettings.hudShowWorldTime = value);
                y += h + gap;
                addToggle(x, y, w, h, "Show biome", VisualSettings.hudShowBiome,
                        value -> VisualSettings.hudShowBiome = value);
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
                addSlider(x, y, w, h, "HUD opacity", VisualSettings.hudOpacity, 0.0, 1.0,
                        value -> VisualSettings.hudOpacity = (float) value);
                y += h + gap;
                addSlider(x, y, w, h, "HUD scale", VisualSettings.hudScale, 0.5, 2.5,
                        value -> VisualSettings.hudScale = (float) value);
                y += h + gap;
                addSlider(x, y, w, h, "HUD X position", VisualSettings.hudX, 0,
                        client.getWindow().getGuiScaledWidth(),
                        value -> VisualSettings.hudX = (int) Math.round(value));
                y += h + gap;
                addSlider(x, y, w, h, "HUD Y position", VisualSettings.hudY, 0,
                        client.getWindow().getGuiScaledHeight(),
                        value -> VisualSettings.hudY = (int) Math.round(value));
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
                addToggle(x, y, w, h, "Liquid Glass background blur", VisualSettings.glassBlur,
                        value -> VisualSettings.glassBlur = value);
                y += h + gap;
                addSlider(x, y, w, h, "Animation speed", VisualSettings.animationSpeed, 0.15, 2.5,
                        value -> VisualSettings.animationSpeed = (float) value);
                y += h + gap;
                addSlider(x, y, w, h, "Front/back swing", VisualSettings.swingIntensity, 0.0, 1.5,
                        value -> VisualSettings.swingIntensity = (float) value);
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

    private static String formatSliderValue(double value) {
        long hundredths = Math.round(value * 100.0);
        boolean negative = hundredths < 0;
        long absolute = Math.abs(hundredths);
        long whole = absolute / 100L;
        int fraction = (int) (absolute % 100L);
        return (negative ? "-" : "") + whole + "." + (fraction < 10 ? "0" : "") + fraction;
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
        for (Control control : controls) {
            boolean hovered = inside(mouseX, mouseY, control.x(), control.y(), control.w(), control.h());
            int theme = VisualSettings.themeIndex;
            int radius = theme == 4 || theme == 6 ? 5 : (theme == 7 ? 12 : 8);
            int surface = switch (theme) {
                case 3 -> hovered ? 0xFF34435A : 0xFF27354A; // Neumorphic raised surface
                case 4 -> hovered ? 0xFF4A3C36 : 0xFF342C29; // Skeuomorphic warm material
                case 5 -> hovered ? 0xFF24384A : 0xFF172637; // Flat
                case 6 -> hovered ? 0xFF344D70 : 0xFF213650; // Material
                case 7 -> hovered ? 0xFFD0B8C9 : 0xFFB8A2B7; // Clay
                case 8 -> hovered ? 0xFF30305A : 0xFF1B2445; // Aurora
                case 9 -> hovered ? 0xFF293C58 : 0xFF142A42; // Holographic
                case 1 -> hovered ? 0xC0A9C7DF : 0x8899B7D2; // Frosted
                case 2 -> hovered ? 0xB82B465E : 0x7E1A2E43; // Glassmorphism
                default -> hovered ? 0xB82A4058 : 0x77142639; // Liquid Glass
            };
            if (theme == 3 || theme == 7) {
                round(g, control.x() + 1, control.y() + 2,
                        control.x() + control.w() + 1, control.y() + control.h() + 2,
                        radius, withAlpha(0xFF020711, 105));
            }
            drawGlassSurface(g, control.x(), control.y(), control.x() + control.w(),
                    control.y() + control.h(), radius, surface,
                    hovered ? 62 : 38, hovered ? 45 : 22);
            if (theme == 0 || theme == 1 || theme == 2 || theme == 8 || theme == 9) {
                g.fill(control.x() + radius, control.y() + 1,
                        control.x() + control.w() - radius, control.y() + 2,
                        withAlpha(0xFFFFFFFF, hovered ? 95 : 43));
                if (hovered) {
                    g.fill(control.x() + 2, control.y() + 2, control.x() + 3,
                            control.y() + control.h() - 2,
                            withAlpha(VisualSettings.accentColor, 115));
                }
            } else if (hovered) {
                g.fill(control.x() + 5, control.y() + 2, control.x() + control.w() - 5,
                        control.y() + 3, withAlpha(VisualSettings.accentColor, 185));
            }
            if (theme == 7) {
                g.fill(control.x() + 8, control.y() + 5, control.x() + control.w() - 8,
                        control.y() + 6, withAlpha(0xFFFFFFFF, 55));
            }
            int labelColor = theme == 7 ? 0xFF302638 : 0xFFE0E9F4;
            int labelX = control.x() + 10;
            int textY = control.y() + Math.max(2, (control.h() - font.lineHeight) / 2);

            if (control.slider() == null) {
                int chipW = Math.max(42, font.width(control.value()) + 12);
                int chipX = control.x() + control.w() - chipW - 9;
                int labelMaxWidth = Math.max(28, chipX - labelX - 12);
                String label = font.width(control.label()) > labelMaxWidth
                        ? font.plainSubstrByWidth(control.label(), labelMaxWidth) : control.label();
                int chipColor = control.value().equals("ON")
                        ? withAlpha(VisualSettings.accentColor, 95) : 0x803B4B60;
                round(g, chipX, control.y() + 5, chipX + chipW, control.y() + control.h() - 5,
                        7, chipColor);
                int chipTextColor = control.value().equals("ON")
                        ? (theme == 7 ? 0xFF302638 : 0xFFFFFFFF) : 0xFF9AA9BC;
                g.drawString(font, label, labelX, textY, labelColor, false);
                g.drawString(font, control.value(), chipX + (chipW - font.width(control.value())) / 2,
                        textY, chipTextColor, false);
            } else {
                String value = control.value();
                int valueWidth = font.width(value);
                int valueX = control.x() + control.w() - valueWidth - 10;
                int labelMaxWidth = Math.max(28, valueX - labelX - 12);
                String label = font.width(control.label()) > labelMaxWidth
                        ? font.plainSubstrByWidth(control.label(), labelMaxWidth) : control.label();
                g.drawString(font, label, labelX, control.y() + 2, labelColor, false);
                g.drawString(font, value, valueX, control.y() + 2,
                        VisualSettings.accentColor, false);

                int trackX = control.x() + 10;
                int trackRight = control.x() + control.w() - 10;
                int trackY = control.y() + control.h() - 7;
                int trackW = Math.max(1, trackRight - trackX);
                float amount = (float) ((control.current() - control.min())
                        / Math.max(0.000001, control.max() - control.min()));
                amount = Math.max(0.0f, Math.min(1.0f, amount));
                round(g, trackX, trackY, trackRight, trackY + 4, 2, 0xB83B5067);
                round(g, trackX, trackY, trackX + Math.round(trackW * amount), trackY + 4,
                        2, withAlpha(VisualSettings.accentColor, 235));
                int knobX = trackX + Math.round(trackW * amount);
                round(g, knobX - 4, trackY - 4, knobX + 5, trackY + 7, 5, 0xD8B9D2E7);
                round(g, knobX - 2, trackY - 2, knobX + 3, trackY + 5, 4, 0xFFF5FAFF);
            }
        }
    }

    private void drawViewmodelPreview(GuiGraphics g, int mouseX, int mouseY, long now) {
        int x = detailX + 14;
        int y = detailY + 63;
        int w = detailW - 28;
        drawGlassSurface(g, x, y, x + w, y + 137, 11, 0x840B1725, 50, 28);
        g.drawString(font, "PLAYER MODEL REFERENCE",
                x + 10, y + 9, 0xFFB9C8D9, false);
        boolean canEditLive = Minecraft.getInstance().player != null
                && Minecraft.getInstance().options.getCameraType().isFirstPerson();
        int editX = x + w - 92;
        drawGlassSurface(g, editX, y + 5, editX + 82, y + 23, 6,
                canEditLive ? 0xA52A5267 : 0x71304050,
                canEditLive ? 72 : 30, canEditLive ? 55 : 16);
        String editLabel = canEditLive ? "EDIT LIVE" : "FIRST PERSON";
        g.drawString(font, editLabel, editX + (82 - font.width(editLabel)) / 2,
                y + 10, canEditLive ? 0xFFF2FAFF : 0xFF91A0B2, false);

        Minecraft client = Minecraft.getInstance();
        if (client.player != null) {
            float previewMouseX = inside(mouseX, mouseY, x, y, w, 137) ? mouseX : x + w / 2.0f;
            float previewMouseY = inside(mouseX, mouseY, x, y, w, 137) ? mouseY : y + 78.0f;
            InventoryScreen.renderEntityInInventoryFollowsMouse(
                    g, x + 10, y + 28, x + w - 10, y + 132,
                    52, 0.0f, previewMouseX, previewMouseY, client.player
            );
            ItemStack held = client.player.getMainHandItem();
            String heldName = held.isEmpty() ? "Empty hand" : held.getHoverName().getString();
            g.drawString(font, heldName, x + 10, y + 116, 0xFFF0F5FC, false);
        } else {
            ItemStack reference = new ItemStack(Items.SPYGLASS);
            g.pose().pushMatrix();
            g.pose().translate(x + w / 2 - 20, y + 43);
            g.pose().scale(2.5f, 2.5f);
            g.renderItem(reference, 0, 0);
            g.pose().popMatrix();
            g.drawString(font, "Join a world to preview your player model.",
                    x + 10, y + 112, 0xFF8294AA, false);
        }

        String state = "VIEWMODEL SLIDERS APPLY TO YOUR FIRST-PERSON HAND";
        if (font.width(state) > w - 16) state = font.plainSubstrByWidth(state, w - 20);
        g.drawString(font, state, x + (w - font.width(state)) / 2,
                y + 123, 0xFF7E91A8, false);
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

    private void drawThemeGrid(GuiGraphics g, int mouseX, int mouseY, long now) {
        int gap = 8;
        int columns = 2;
        int cardW = (detailW - 28 - gap) / columns;
        int cardH = 43;
        themeGridY = detailY + 64;
        for (int i = 0; i < VisualSettings.MATERIAL_NAMES.length; i++) {
            int col = i % columns;
            int row = i / columns;
            int x = detailX + 14 + col * (cardW + gap);
            int y = themeGridY + row * (cardH + 8);
            boolean active = VisualSettings.themeIndex == i;
            boolean hovered = inside(mouseX, mouseY, x, y, cardW, cardH);
            drawGlassSurface(g, x, y, x + cardW, y + cardH, 9,
                    active ? 0xA52A4058 : (hovered ? 0x88253549 : 0x74131F2D),
                    active ? 80 : (hovered ? 58 : 34), active ? 52 : 24);
            g.fill(x + 1, y + 1, x + cardW - 1, y + 2,
                    withAlpha(active ? VisualSettings.accentColor : 0xFFFFFFFF, active ? 210 : 35));
            round(g, x + 10, y + 11, x + 31, y + 32, 6,
                    withAlpha(themeAccent(i), 225));
            g.fill(x + 14, y + 14, x + 27, y + 16, withAlpha(0xFFFFFFFF, 170));
            g.drawString(font, VisualSettings.MATERIAL_NAMES[i], x + 40, y + 17,
                    active ? 0xFFFFFFFF : 0xFFD0DCE9, false);
            if (active) {
                g.drawString(font, "SELECTED", x + cardW - 64, y + 17, VisualSettings.accentColor, false);
            }
        }

        int paletteX = detailX + 14;
        int paletteW = detailW - 28;
        themePaletteY = themeGridY + 5 * (cardH + 8) + 7;
        g.drawString(font, "ACCENT COLOR", paletteX, themePaletteY, 0xFF8FA1B7, false);
        drawPaletteRow(g, mouseX, mouseY, paletteX, themePaletteY + 12,
                paletteW, VisualSettings.accentColor);
        g.drawString(font, "SECONDARY COLOR", paletteX, themePaletteY + 40, 0xFF8FA1B7, false);
        drawPaletteRow(g, mouseX, mouseY, paletteX, themePaletteY + 52,
                paletteW, VisualSettings.secondaryColor);
    }

    private void drawPaletteRow(GuiGraphics g, int mouseX, int mouseY,
                                int x, int y, int width, int selectedColor) {
        int gap = 5;
        int cellW = Math.max(18, (width - gap * (PALETTE.length - 1)) / PALETTE.length);
        for (int i = 0; i < PALETTE.length; i++) {
            int cellX = x + i * (cellW + gap);
            int color = PALETTE[i];
            boolean selected = color == selectedColor;
            boolean hovered = inside(mouseX, mouseY, cellX, y, cellW, 22);
            if (selected || hovered) {
                round(g, cellX - 1, y - 1, cellX + cellW + 1, y + 23, 6,
                        withAlpha(selected ? VisualSettings.accentColor : 0xFFFFFFFF, selected ? 220 : 85));
            }
            round(g, cellX + 2, y + 2, cellX + cellW - 2, y + 20, 5, color);
            if (selected) {
                g.fill(cellX + cellW / 2 - 3, y + 9, cellX + cellW / 2 + 3, y + 13,
                        0xFFFFFFFF);
            }
        }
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
            g.drawString(font, "VISUAL PRESET 0" + slot, x + 10, cardY + 9,
                    0xFFF0F5FC, false);
            g.drawString(font, saved ? "SAVED SNAPSHOT" : "EMPTY SLOT",
                    x + 10, cardY + 29, saved ? 0xFF9BE7BD : 0xFF8294AA, false);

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
        g.drawString(font, "Stored locally in config/apex-presets/",
                x + 2, resetY + 66, 0xFF8294AA, false);
        g.drawString(font, "Your active settings continue to autosave.",
                x + 2, resetY + 81, 0xFF8294AA, false);
    }

    private void drawPresetButton(GuiGraphics g, int mouseX, int mouseY,
                                  int x, int y, int w, int h, String label, boolean enabled) {
        boolean hovered = inside(mouseX, mouseY, x, y, w, h);
        drawGlassSurface(g, x, y, x + w, y + h, 6,
                enabled ? (hovered ? 0xA044647F : 0x7F2B4359) : 0x63202A35,
                hovered ? 65 : 38, hovered ? 45 : 22);
        g.drawString(font, label, x + (w - font.width(label)) / 2, y + 8,
                enabled ? 0xFFF0F6FC : 0xFF647386, false);
    }

    private void drawPerformance(GuiGraphics g, int mouseX, int mouseY) {
        int x = detailX + 14;
        int y = detailY + PERFORMANCE_CONTENT_TOP - performanceScroll;
        int gap = 5;
        int columns = 4;
        int cardW = (detailW - 28 - gap * (columns - 1)) / columns;
        int cardH = 24;
        g.drawString(font, "OPTIONAL OPTIMIZATION MODS  ·  DETECTED LOCALLY",
                x + 1, y, 0xFF8FA2BA, false);

        for (int i = 0; i < PERFORMANCE_MODS.length; i++) {
            int col = i % columns;
            int row = i / columns;
            int cardX = x + col * (cardW + gap);
            int cardY = y + 17 + row * (cardH + gap);
            boolean loaded = PERFORMANCE_MODS_INSTALLED[i];
            drawGlassSurface(g, cardX, cardY, cardX + cardW, cardY + cardH, 6,
                    loaded ? 0x832A765F : 0x741A2938,
                    loaded ? 54 : 30, loaded ? 34 : 18);
            String name = PERFORMANCE_MODS[i][0];
            String status = loaded ? "ON" : "—";
            int statusW = font.width(status);
            int maxNameW = Math.max(16, cardW - statusW - 18);
            if (font.width(name) > maxNameW) name = font.plainSubstrByWidth(name, maxNameW);
            g.drawString(font, name, cardX + 6, cardY + 8,
                    loaded ? 0xFFE5FFF4 : 0xFFB7C4D3, false);
            g.drawString(font, status, cardX + cardW - statusW - 6, cardY + 8,
                    loaded ? 0xFF9BE7BD : 0xFF7C8CA1, false);
        }

        int current = PerformanceMonitor.latestFps();
        int average = PerformanceMonitor.averageFps();
        int low = PerformanceMonitor.minimumFps();
        String stats = "FPS  " + current + "     AVG  " + average + "     LOW  " + low;
        g.drawString(font, stats, x + 1, y + 76, 0xFFB7C8DA, false);
        drawFpsHistory(g, x, y + 92, detailW - 28, 58);

        String adaptiveState = VisualSettings.adaptiveRenderDistance
                ? "ADAPTIVE DISTANCE: ON" : "ADAPTIVE DISTANCE: OFF";
        g.drawString(font, adaptiveState, x + 1, y + 155,
                VisualSettings.adaptiveRenderDistance ? VisualSettings.accentColor : 0xFF8294AA, false);
        g.drawString(font, "Profiles adjust Minecraft graphics options; actual FPS gains vary by system.",
                x + 1, y + 168, 0xFF8294AA, false);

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
        g.drawString(font, "GAMEPLAY FPS HISTORY  ·  30s", x + 8, y + 5, 0xFF91A4BA, false);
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
        drawGlassSurface(g, x, y, x + w, y + 42, 7,
                hovered ? 0x96345068 : 0x741B2B3C,
                hovered ? 62 : 34, hovered ? 42 : 20);
        g.fill(x + 7, y + 5, x + 9, y + 37,
                withAlpha(VisualSettings.accentColor, hovered ? 230 : 130));
        g.drawString(font, title, x + 14, y + 8,
                0xFFF0F5FC, false);
        g.drawString(font, subtitle, x + 14, y + 23,
                0xFF9AACC0, false);
    }

    private void drawActionCard(GuiGraphics g, int x, int y, int w, int h,
                                String title, String subtitle, boolean active) {
        drawGlassSurface(g, x, y, x + w, y + h, 9,
                active ? 0x91233B4F : 0x76192231,
                active ? 62 : 38, 26);
        g.fill(x + 1, y + 1, x + w - 1, y + 2,
                withAlpha(active ? VisualSettings.accentColor : 0xFFFFFFFF, 100));
        g.drawString(font, title, x + 10, y + 8,
                active ? 0xFFF5FAFF : 0xFFFFD2D2, false);
        String clipped = font.width(subtitle) > w - 20
                ? font.plainSubstrByWidth(subtitle, w - 24) : subtitle;
        g.drawString(font, clipped, x + 10, y + 27, 0xFF8E9FB4, false);
    }

    private void drawFooter(GuiGraphics g) {
        g.drawString(font, "VISUALS ONLY  ·  SETTINGS SAVE AUTOMATICALLY",
                panelX + 24, panelY + panelH - 19, 0xFF718198, false);
        g.drawString(font, "APEX", panelX + panelW - 54,
                panelY + panelH - 19, VisualSettings.accentColor, false);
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
        if (selectedPage == 2 && clickViewmodelEditor(mouseX, mouseY)) return true;
        if (beginHudPreviewDrag(mouseX, mouseY)) return true;
        if (selectedPage == 0 && !inside(mouseX, mouseY,
                detailX, detailY + HUD_CONTROL_VIEW_TOP, detailW,
                detailH - (HUD_CONTROL_VIEW_TOP + 9))) {
            return super.mouseClicked(event, doubleClick);
        }
        if (selectedPage == 1 && clickTheme(mouseX, mouseY)) return true;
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
        if (draggingHudPreview && event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            updateHudPreviewPosition(event.x() / uiScale, event.y() / uiScale);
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
        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && draggingHudPreview) {
            draggingHudPreview = false;
            hudSnapGuideX = -1;
            hudSnapGuideY = -1;
            ClientConfig.save();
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

    private boolean clickTheme(double mouseX, double mouseY) {
        int gap = 8;
        int cardW = (detailW - 28 - gap) / 2;
        int cardH = 43;
        for (int i = 0; i < VisualSettings.MATERIAL_NAMES.length; i++) {
            int col = i % 2;
            int row = i / 2;
            int x = detailX + 14 + col * (cardW + gap);
            int y = themeGridY + row * (cardH + 8);
            if (inside(mouseX, mouseY, x, y, cardW, cardH)) {
                VisualSettings.setTheme(i);
                ClientConfig.save();
                return true;
            }
        }

        int x = detailX + 14;
        int width = detailW - 28;
        int paletteGap = 5;
        int cellW = Math.max(18, (width - paletteGap * (PALETTE.length - 1)) / PALETTE.length);
        int accentY = themePaletteY + 12;
        int secondaryY = themePaletteY + 52;
        for (int i = 0; i < PALETTE.length; i++) {
            int cellX = x + i * (cellW + paletteGap);
            if (inside(mouseX, mouseY, cellX, accentY, cellW, 22)) {
                VisualSettings.accentColor = PALETTE[i];
                ClientConfig.save();
                return true;
            }
            if (inside(mouseX, mouseY, cellX, secondaryY, cellW, 22)) {
                VisualSettings.secondaryColor = PALETTE[i];
                ClientConfig.save();
                return true;
            }
        }
        return false;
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
            VisualSettings.animationsEnabled = true;
            VisualSettings.reducedMotion = false;
            VisualSettings.glassBlur = true;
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
        double dx = mouseX - wheelX;
        double dy = mouseY - wheelY;
        double radius = Math.sqrt(dx * dx + dy * dy);
        if (radius < INNER_RADIUS - 8 || radius > OUTER_RADIUS + 8) return -1;
        double angle = Math.toDegrees(Math.atan2(dy, dx));
        double shifted = (angle + 122.0 + 360.0) % 360.0;
        int index = (int) (shifted / 60.0);
        double angleWithinSegment = shifted - index * 60.0;
        // Match the four-degree visual gaps between neighboring segments.
        return index >= 0 && index < PAGES.length && angleWithinSegment <= 56.0 ? index : -1;
    }

    private void drawSegment(GuiGraphics g, int cx, int cy, int inner, int outer,
                             int startAngle, int endAngle, int color) {
        int index = Math.floorMod((startAngle + 122) / 60, PAGES.length);
        int baseAlpha = (color >>> 24) & 255;
        boolean glassGradient = baseAlpha > 80 && (
                VisualSettings.themeIndex == 0 || VisualSettings.themeIndex == 1
                        || VisualSettings.themeIndex == 2 || VisualSettings.themeIndex == 8
                        || VisualSettings.themeIndex == 9
        );
        for (int[] span : SEGMENT_SPANS[index]) {
            int lineColor = color;
            if (glassGradient) {
                float gradient = (span[1] + OUTER_RADIUS) / (OUTER_RADIUS * 2.0f);
                lineColor = withAlpha(blendRgb(
                        VisualSettings.accentColor, VisualSettings.secondaryColor, gradient
                ), baseAlpha);
            }
            g.fill(cx + span[0], cy + span[1], cx + span[2], cy + span[1] + 1, lineColor);
        }
    }

    private static int[][][] buildSegmentSpans() {
        int[][][] result = new int[PAGES.length][][];
        int innerSquared = INNER_RADIUS * INNER_RADIUS;
        int outerSquared = OUTER_RADIUS * OUTER_RADIUS;
        for (int segment = 0; segment < PAGES.length; segment++) {
            List<int[]> spans = new ArrayList<>();
            int start = -122 + segment * 60;
            int end = start + 56;
            for (int y = -OUTER_RADIUS; y <= OUTER_RADIUS; y++) {
                int runStart = Integer.MIN_VALUE;
                for (int x = -OUTER_RADIUS; x <= OUTER_RADIUS; x++) {
                    int radiusSquared = x * x + y * y;
                    boolean inside = radiusSquared >= innerSquared && radiusSquared <= outerSquared
                            && angleBetween(Math.toDegrees(Math.atan2(y, x)), start, end);
                    if (inside && runStart == Integer.MIN_VALUE) runStart = x;
                    if (!inside && runStart != Integer.MIN_VALUE) {
                        spans.add(new int[]{runStart, y, x});
                        runStart = Integer.MIN_VALUE;
                    }
                }
                if (runStart != Integer.MIN_VALUE) {
                    spans.add(new int[]{runStart, y, OUTER_RADIUS + 1});
                }
            }
            result[segment] = spans.toArray(int[][]::new);
        }
        return result;
    }

    private void drawArcEdges(GuiGraphics g, int cx, int cy, int inner, int outer,
                              int startAngle, int endAngle, int color) {
        int index = Math.floorMod((startAngle + 122) / 60, PAGES.length);
        for (int[] point : SEGMENT_EDGE_POINTS[index]) {
            g.fill(cx + point[0] - 1, cy + point[1] - 1,
                    cx + point[0] + 2, cy + point[1] + 2, color);
        }
    }

    private static int[][][] buildSegmentEdgePoints() {
        int[][][] result = new int[PAGES.length][][];
        for (int segment = 0; segment < PAGES.length; segment++) {
            List<int[]> points = new ArrayList<>();
            int start = -122 + segment * 60;
            int end = start + 56;

            for (int radius : new int[]{OUTER_RADIUS, INNER_RADIUS}) {
                for (int angle = start; angle <= end; angle += 2) {
                    double radians = Math.toRadians(angle);
                    points.add(new int[]{
                            (int) Math.round(Math.cos(radians) * radius),
                            (int) Math.round(Math.sin(radians) * radius)
                    });
                }
            }

            for (int angle : new int[]{start, end}) {
                double radians = Math.toRadians(angle);
                int x1 = (int) Math.round(Math.cos(radians) * INNER_RADIUS);
                int y1 = (int) Math.round(Math.sin(radians) * INNER_RADIUS);
                int x2 = (int) Math.round(Math.cos(radians) * OUTER_RADIUS);
                int y2 = (int) Math.round(Math.sin(radians) * OUTER_RADIUS);
                int steps = Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1));
                for (int step = 0; step <= steps; step++) {
                    float t = steps == 0 ? 0.0f : (float) step / steps;
                    points.add(new int[]{
                            Math.round(x1 + (x2 - x1) * t),
                            Math.round(y1 + (y2 - y1) * t)
                    });
                }
            }
            result[segment] = points.toArray(int[][]::new);
        }
        return result;
    }

    private static boolean angleBetween(double angle, double start, double end) {
        double normalized = (angle + 360.0) % 360.0;
        double s = (start + 360.0) % 360.0;
        double e = (end + 360.0) % 360.0;
        return s <= e ? normalized >= s && normalized <= e : normalized >= s || normalized <= e;
    }

    private static int[][] buildDiscSpans(int radius) {
        List<int[]> spans = new ArrayList<>();
        int radiusSquared = radius * radius;
        for (int y = -radius; y <= radius; y += 2) {
            int half = (int) Math.sqrt(Math.max(0, radiusSquared - y * y));
            spans.add(new int[]{half, y});
        }
        return spans.toArray(int[][]::new);
    }

    private static void drawDisc(GuiGraphics g, int cx, int cy, int radius, int color) {
        int[][] spans = radius == INNER_RADIUS - 5 ? CENTER_DISC_OUTER
                : radius == INNER_RADIUS - 8 ? CENTER_DISC_INNER : null;
        if (spans == null) {
            for (int y = -radius; y <= radius; y += 2) {
                int half = (int) Math.sqrt(Math.max(0, radius * radius - y * y));
                g.fill(cx - half, cy + y, cx + half + 1, cy + y + 2, color);
            }
            return;
        }
        for (int[] span : spans) {
            int half = span[0];
            int y = span[1];
            g.fill(cx - half, cy + y, cx + half + 1, cy + y + 2, color);
        }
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

    private static int themeAccent(int index) {
        return switch (index) {
            case 0 -> 0xFF8BE9FF;
            case 1 -> 0xFFB9D9FF;
            case 2 -> 0xFF78C9F4;
            case 3 -> 0xFF8EA6C9;
            case 4 -> 0xFFFFC98B;
            case 5 -> 0xFF66D9C4;
            case 6 -> 0xFF8CAEFF;
            case 7 -> 0xFFFFA6C9;
            case 8 -> 0xFFB89CFF;
            default -> 0xFF80F0E5;
        };
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private static void drawGlassSurface(GuiGraphics g, int x1, int y1, int x2, int y2,
                                          int radius, int fill, int rimAlpha, int highlightAlpha) {
        if (x2 - x1 < 4 || y2 - y1 < 4) return;
        round(g, x1, y1, x2, y2, radius, withAlpha(0xFFB9D9EF, rimAlpha));
        round(g, x1 + 1, y1 + 1, x2 - 1, y2 - 1, Math.max(0, radius - 1), fill);
        if (x2 - x1 > radius * 2 + 4) {
            g.fill(x1 + radius + 2, y1 + 1, x2 - radius - 2, y1 + 2,
                    withAlpha(0xFFFFFFFF, highlightAlpha));
        }
        if (y2 - y1 > 10) {
            g.fill(x1 + 1, y1 + radius + 2, x1 + 2, y2 - radius - 2,
                    withAlpha(VisualSettings.accentColor, Math.max(8, rimAlpha / 3)));
        }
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