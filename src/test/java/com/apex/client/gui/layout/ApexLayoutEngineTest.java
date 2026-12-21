package com.apex.client.gui.layout;

import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Exhaustive geometry checks against the production ApexLayoutEngine. */
class ApexLayoutEngineTest {
    private static final int[][] WINDOWS = {
            {854, 480},
            {1280, 720},
            {1366, 768},
            {1600, 900},
            {1920, 1080},
            {2560, 1440},
            {3440, 1440},
            {3840, 2160}
    };

    private static final ApexLayoutEngine.GuiScaleMode[] GUI_SCALES = {
            ApexLayoutEngine.GuiScaleMode.ONE,
            ApexLayoutEngine.GuiScaleMode.TWO,
            ApexLayoutEngine.GuiScaleMode.THREE,
            ApexLayoutEngine.GuiScaleMode.FOUR,
            ApexLayoutEngine.GuiScaleMode.AUTO
    };

    private static final ApexLayoutEngine.TextSize[] TEXT_SIZES =
            ApexLayoutEngine.TextSize.values();
    private static final ApexLayoutEngine.Density[] DENSITIES =
            ApexLayoutEngine.Density.values();
    private static final ApexLayoutEngine.Tab[] TABS =
            ApexLayoutEngine.Tab.values();

    /** Deterministic font metrics; the production layout receives Minecraft's actual Font. */
    private static final ApexLayoutEngine.FontMetrics FAKE_FONT = new ApexLayoutEngine.FontMetrics() {
        @Override
        public int width(String value) {
            int result = 0;
            for (int offset = 0; offset < value.length();) {
                int codePoint = value.codePointAt(offset);
                offset += Character.charCount(codePoint);
                result += Character.isWhitespace(codePoint) ? 4
                        : Character.isUpperCase(codePoint) ? 8 : 7;
            }
            return result;
        }

        @Override
        public int lineHeight() {
            return 11;
        }
    };

    @TestFactory
    Stream<DynamicTest> everyTabFitsEveryRequestedConfiguration() {
        return Stream.of(WINDOWS).flatMap(window ->
                Stream.of(GUI_SCALES).flatMap(guiScale ->
                        Stream.of(TEXT_SIZES).flatMap(textSize ->
                                Stream.of(DENSITIES).flatMap(density ->
                                        Stream.of(TABS).map(tab ->
                                                DynamicTest.dynamicTest(
                                                        name(window, guiScale, textSize, density, tab),
                                                        () -> assertLayout(window, guiScale, textSize, density, tab)
                                                )
                                        )
                                )
                        )
                )
        );
    }

    @Test
    void requestedMatrixContainsExactly2520Cases() {
        int combinations = WINDOWS.length * GUI_SCALES.length
                * TEXT_SIZES.length * DENSITIES.length * TABS.length;
        assertEquals(2520, combinations);
    }

    private static void assertLayout(int[] window,
                                     ApexLayoutEngine.GuiScaleMode guiScale,
                                     ApexLayoutEngine.TextSize textSize,
                                     ApexLayoutEngine.Density density,
                                     ApexLayoutEngine.Tab tab) {
        ApexLayoutEngine.Layout layout = ApexLayoutEngine.layoutForWindow(
                window[0], window[1], guiScale,
                true, 1.0f, textSize, density, tab, FAKE_FONT
        );

        List<ApexLayoutValidator.Violation> violations =
                ApexLayoutValidator.validate(layout, FAKE_FONT);
        assertTrue(violations.isEmpty(),
                () -> name(window, guiScale, textSize, density, tab)
                        + " produced layout violations:\n"
                        + String.join("\n", violations.stream()
                        .map(ApexLayoutValidator.Violation::toString).toList()));

        assertTrue(layout.screen().contains(layout.panel()), "Panel escaped logical screen");
        assertTrue(layout.panel().contains(layout.sidebar()), "Sidebar escaped panel");
        assertTrue(layout.panel().contains(layout.content()), "Content escaped panel");
        assertTrue(!layout.sidebar().intersects(layout.content()),
                "Sidebar intersects main content");
        assertEquals(layout.scrollContent().width(), layout.contentViewport().width(),
                "Scroll content width must match viewport");
        assertEquals(Math.max(0, layout.scrollContent().height()
                        - layout.contentViewport().height()),
                layout.root().children().getFirst().children().get(1)
                        .children().get(1).maxScroll(),
                "Scroll max must be content height minus viewport height");
        assertTrue(layout.rowHeight() >= FAKE_FONT.lineHeight() + 14,
                "Row height must include font height plus 14 units");
        assertTrue(layout.rowGap() >= 4 && layout.rowGap() % 4 == 0,
                "Row gap must sit on the four-unit grid");
    }

    private static String name(int[] window,
                               ApexLayoutEngine.GuiScaleMode guiScale,
                               ApexLayoutEngine.TextSize textSize,
                               ApexLayoutEngine.Density density,
                               ApexLayoutEngine.Tab tab) {
        return window[0] + "x" + window[1]
                + " GUI=" + guiScale
                + " TEXT=" + textSize
                + " DENSITY=" + density
                + " TAB=" + tab;
    }
}
