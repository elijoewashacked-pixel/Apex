package com.apex.client.gui.layout;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pure-Java production layout calculator shared by the Apex screen and layout tests.
 * Coordinates are GUI-scaled units. All spacing is snapped to a four-unit grid.
 */
public final class ApexLayoutEngine {
    public static final int GRID = 4;
    public static final int SIDEBAR_WIDTH = 168;
    public static final int CONTENT_PADDING = 16;
    public static final int STANDARD_GAP = 8;

    public enum Tab { HUD, VIEWMODEL, MOTION, FREELOOK, PRESETS, PERFORMANCE, STYLE }
    public enum GuiScaleMode { AUTO, ONE, TWO, THREE, FOUR }
    public enum TextSize {
        SMALL(1.15f), MEDIUM(1.30f), LARGE(1.45f);
        private final float factor;
        TextSize(float factor) { this.factor = factor; }
        public float factor() { return factor; }
    }
    public enum Density {
        COMPACT(4, -4), COMFORTABLE(8, 0), ROOMY(12, 6);
        private final int gap;
        private final int rowAdjustment;
        Density(int gap, int rowAdjustment) {
            this.gap = gap;
            this.rowAdjustment = rowAdjustment;
        }
        public int gap() { return gap; }
        public int rowAdjustment() { return rowAdjustment; }
    }

    @FunctionalInterface
    public interface FontMetrics {
        int width(String text);
        default int lineHeight() { return 9; }
    }

    public record Rect(int x, int y, int width, int height) {
        public Rect {
            if (width < 0 || height < 0) throw new IllegalArgumentException("Negative rectangle size");
        }
        public int right() { return x + width; }
        public int bottom() { return y + height; }
        public boolean contains(Rect other) {
            return other.x >= x && other.y >= y
                    && other.right() <= right() && other.bottom() <= bottom();
        }
        public boolean intersects(Rect other) {
            return x < other.right() && right() > other.x
                    && y < other.bottom() && bottom() > other.y;
        }
    }

    public record Text(String value, Rect bounds) {}

    /**
     * contentBounds is normally bounds. For a Scroll node, it is the full content
     * extent and may be taller than bounds; clipViewport is the visible viewport.
     */
    public record Widget(
            String name,
            Rect bounds,
            Rect contentBounds,
            Rect clipViewport,
            int scrollOffset,
            int maxScroll,
            List<Text> texts,
            List<Widget> children
    ) {
        public Widget {
            texts = List.copyOf(texts);
            children = List.copyOf(children);
            if (contentBounds == null) contentBounds = bounds;
        }
    }

    public record Layout(
            int logicalScreenWidth,
            int logicalScreenHeight,
            float uiScale,
            Tab tab,
            Rect screen,
            Rect panel,
            Rect sidebar,
            Rect content,
            Rect contentViewport,
            Rect scrollContent,
            int rowHeight,
            int rowGap,
            Widget root
    ) {}

    private ApexLayoutEngine() {
        throw new UnsupportedOperationException("Utility class");
    }

    /** Production entry point. The supplied screen size is already Minecraft GUI-scaled. */
    public static Layout layout(int screenWidth, int screenHeight,
                                boolean autoScale, float requestedScale,
                                TextSize textSize, Density density,
                                Tab tab, FontMetrics font) {
        if (screenWidth < 1 || screenHeight < 1) throw new IllegalArgumentException("Invalid screen size");
        if (textSize == null || density == null || tab == null || font == null) {
            throw new IllegalArgumentException("Layout inputs must not be null");
        }

        float desiredWidth = clamp(screenWidth * 0.86f, 760.0f, 1180.0f);
        float desiredHeight = clamp(screenHeight * 0.86f, 460.0f, 720.0f);
        float requested = autoScale ? 1.0f : clamp(requestedScale, 0.75f, 1.50f);
        float fitX = Math.max(1.0f, screenWidth - 16.0f) / desiredWidth;
        float fitY = Math.max(1.0f, screenHeight - 16.0f) / desiredHeight;
        float scale = Math.max(0.10f, Math.min(requested, Math.min(fitX, fitY)));

        int virtualWidth = Math.max(1, (int) Math.ceil(screenWidth / scale));
        int virtualHeight = Math.max(1, (int) Math.ceil(screenHeight / scale));
        int panelWidth = Math.max(1, Math.min(Math.round(desiredWidth), virtualWidth - 16));
        int panelHeight = Math.max(1, Math.min(Math.round(desiredHeight), virtualHeight - 16));
        Rect screen = new Rect(0, 0, virtualWidth, virtualHeight);
        Rect panel = new Rect((virtualWidth - panelWidth) / 2,
                (virtualHeight - panelHeight) / 2, panelWidth, panelHeight);

        int sidebarX = panel.x + CONTENT_PADDING;
        int sidebarY = panel.y + 72;
        int sidebarHeight = panel.height - 100;
        Rect sidebar = new Rect(sidebarX, sidebarY, SIDEBAR_WIDTH, sidebarHeight);

        int contentX = sidebar.right() + CONTENT_PADDING;
        int contentY = sidebarY;
        int contentRight = panel.right() - CONTENT_PADDING;
        int contentBottom = panel.bottom() - 28;
        Rect content = new Rect(contentX, contentY,
                Math.max(1, contentRight - contentX),
                Math.max(1, contentBottom - contentY));

        int headerHeight = 40;
        int viewportY = content.y + headerHeight + 14;
        int viewportHeight = Math.max(1, content.bottom() - 12 - viewportY);
        Rect viewport = new Rect(content.x + CONTENT_PADDING, viewportY,
                Math.max(1, content.width - CONTENT_PADDING * 2), viewportHeight);

        int scaledFontHeight = Math.max(1,
                (int) Math.ceil(font.lineHeight() * textSize.factor()));
        int rowHeight = snapUp(Math.max(scaledFontHeight + 14, scaledFontHeight + 14
                + density.rowAdjustment()));
        int rowGap = snapUp(density.gap());

        List<Widget> rootChildren = new ArrayList<>();
        List<Widget> panelChildren = new ArrayList<>();
        List<Widget> sidebarRows = new ArrayList<>();
        for (Tab navTab : Tab.values()) {
            int index = navTab.ordinal();
            int rowY = sidebar.y + index * (44 + 8);
            Rect rowBounds = new Rect(sidebar.x, rowY, sidebar.width, 44);
            String full = navTab.name();
            String label = truncate(full, Math.max(4, rowBounds.width - 50), font);
            Rect textBounds = new Rect(rowBounds.x + 40, rowBounds.y + 6,
                    Math.max(4, rowBounds.width - 50), Math.max(1, rowBounds.height - 12));
            sidebarRows.add(new Widget("sidebar." + navTab.name().toLowerCase(Locale.ROOT),
                    rowBounds, rowBounds, null, 0, 0,
                    List.of(new Text(label, textBounds)), List.of()));
        }
        Widget sidebarWidget = new Widget("sidebar", sidebar, sidebar,
                null, 0, 0, List.of(), sidebarRows);

        Rect header = new Rect(content.x + CONTENT_PADDING, content.y + 8,
                Math.max(1, content.width - CONTENT_PADDING * 2), headerHeight);
        Widget headerWidget = new Widget("content.header", header, header,
                null, 0, 0, List.of(), List.of());

        List<String> labels = rowsFor(tab);
        int contentHeight = labels.size() * (rowHeight + rowGap) - rowGap;
        Rect scrollContent = new Rect(viewport.x, viewport.y, viewport.width,
                Math.max(viewport.height, Math.max(1, contentHeight)));
        int maxScroll = Math.max(0, scrollContent.height - viewport.height);
        List<Widget> rows = new ArrayList<>();
        for (int i = 0; i < labels.size(); i++) {
            int rowY = scrollContent.y + i * (rowHeight + rowGap);
            Rect row = new Rect(scrollContent.x, rowY, scrollContent.width, rowHeight);
            int availableTextWidth = Math.max(4, row.width - 24);
            String display = truncate(labels.get(i), availableTextWidth, font);
            Rect text = new Rect(row.x + 12, row.y + 4,
                    availableTextWidth, Math.max(1, row.height - 8));
            rows.add(new Widget("content.row." + i, row, row,
                    null, 0, 0, List.of(new Text(display, text)), List.of()));
        }
        Widget scroll = new Widget("content.scroll", viewport, scrollContent,
                viewport, 0, maxScroll, List.of(), rows);

        panelChildren.add(sidebarWidget);
        panelChildren.add(new Widget("content", content, content,
                null, 0, 0, List.of(), List.of(headerWidget, scroll)));
        Widget panelWidget = new Widget("panel", panel, panel, null, 0, 0,
                List.of(), panelChildren);
        rootChildren.add(panelWidget);
        Widget root = new Widget("screen", screen, screen, null, 0, 0,
                List.of(), rootChildren);

        return new Layout(virtualWidth, virtualHeight, scale, tab, screen, panel,
                sidebar, content, viewport, scrollContent, rowHeight, rowGap, root);
    }

    /** Deterministic GUI-scale model used by exhaustive layout tests. */
    public static Layout layoutForWindow(int windowWidth, int windowHeight,
                                         GuiScaleMode guiScaleMode,
                                         boolean autoUiScale, float requestedUiScale,
                                         TextSize textSize, Density density, Tab tab,
                                         FontMetrics font) {
        int scale = switch (guiScaleMode) {
            case ONE -> 1;
            case TWO -> 2;
            case THREE -> 3;
            case FOUR -> 4;
            case AUTO -> autoGuiScale(windowWidth, windowHeight);
        };
        int logicalWidth = Math.max(1, windowWidth / scale);
        int logicalHeight = Math.max(1, windowHeight / scale);
        return layout(logicalWidth, logicalHeight, autoUiScale, requestedUiScale,
                textSize, density, tab, font);
    }

    public static int autoGuiScale(int windowWidth, int windowHeight) {
        int result = 1;
        for (int scale = 1; scale <= 4; scale++) {
            if (windowWidth / scale >= 320 && windowHeight / scale >= 240) result = scale;
        }
        return result;
    }

    public static String truncate(String text, int maxWidth, FontMetrics font) {
        if (text == null || font.width(text) <= maxWidth) return text == null ? "" : text;
        String ellipsis = "…";
        if (font.width(ellipsis) > maxWidth) return "";
        int low = 0, high = text.length();
        while (low < high) {
            int mid = (low + high + 1) >>> 1;
            String candidate = text.substring(0, mid) + ellipsis;
            if (font.width(candidate) <= maxWidth) low = mid;
            else high = mid - 1;
        }
        // Avoid leaving a dangling UTF-16 high surrogate.
        int end = low;
        if (end > 0 && end < text.length()
                && Character.isHighSurrogate(text.charAt(end - 1))
                && Character.isLowSurrogate(text.charAt(end))) end--;
        return text.substring(0, end) + ellipsis;
    }

    private static List<String> rowsFor(Tab tab) {
        return switch (tab) {
            case HUD -> List.of("HUD visibility", "HUD fade animations", "Show FPS",
                    "Show coordinates", "Show ping", "Show world time", "Show biome",
                    "Custom crosshair", "Reticle style", "Reticle size", "Reticle gap",
                    "Reticle thickness", "Reticle opacity", "Edit HUD elements");
            case VIEWMODEL -> List.of("Position X", "Position Y", "Position Z",
                    "Rotation X", "Rotation Y", "Rotation Z", "Viewmodel scale");
            case MOTION -> List.of("Interface animations", "Reduced motion", "Self cosmetic aura",
                    "Aura style", "Aura intensity", "Aura animation speed",
                    "Interface animation speed", "Front/back swing");
            case FREELOOK -> List.of("Apex Freelook keybind", "Freelook enabled",
                    "Activation mode", "Camera sensitivity", "Invert Y",
                    "Return smoothing", "Stay in third person");
            case PRESETS -> List.of("Visual preset 01", "Visual preset 02", "Visual preset 03",
                    "Reset visual settings", "Stored presets", "Autosave", "Restore");
            case PERFORMANCE -> List.of("Render distance", "Simulation distance",
                    "Entity distance scaling", "FPS limit", "VSync", "Entity shadows",
                    "Ambient occlusion", "Cloud quality", "Particle density",
                    "Adaptive render distance", "Adaptive target FPS",
                    "Minimum render distance", "Maximum render distance");
            case STYLE -> List.of("Surface tone", "Custom hue", "Surface lightness",
                    "Corner radius", "Shadow depth", "Text size", "Density",
                    "Automatic UI scale", "UI scale", "Animation speed",
                    "Accent color", "Secondary color");
        };
    }

    private static int snapUp(int value) {
        return ((value + GRID - 1) / GRID) * GRID;
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
