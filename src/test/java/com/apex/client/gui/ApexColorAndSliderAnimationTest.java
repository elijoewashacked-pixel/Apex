package com.apex.client.gui;

import com.apex.client.VisualSettings;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ApexColorAndSliderAnimationTest {
    @Test
    void parsesSixDigitHexWithOptionalPrefix() {
        assertEquals(0xFF12ABEF, ApexColorMath.parseHex("#12ABEF"));
        assertEquals(0xFF12ABEF, ApexColorMath.parseHex("12abef"));
    }

    @Test
    void rejectsMalformedHexWithoutReturningAColor() {
        assertEquals(-1, ApexColorMath.parseHex(null));
        assertEquals(-1, ApexColorMath.parseHex(""));
        assertEquals(-1, ApexColorMath.parseHex("#12345"));
        assertEquals(-1, ApexColorMath.parseHex("#1234567"));
        assertEquals(-1, ApexColorMath.parseHex("#12GG56"));
        assertEquals(-1, ApexColorMath.parseHex("#１２３４５６"));
    }

    @Test
    void formatsOnlyTheRgbChannels() {
        assertEquals("12ABEF", ApexColorMath.toHex(0xFF12ABEF));
    }

    @Test
    void convertsRgbAndHsvForPrimaryColors() {
        assertEquals(0xFFFF0000, ApexColorMath.toRgb(0.0f, 1.0f, 1.0f));
        assertEquals(0xFF00FF00, ApexColorMath.toRgb(120.0f, 1.0f, 1.0f));
        assertEquals(0xFF0000FF, ApexColorMath.toRgb(240.0f, 1.0f, 1.0f));
        assertEquals(0.0f, ApexColorMath.fromRgb(0xFFFF0000).hue(), 0.001f);
        assertEquals(120.0f, ApexColorMath.fromRgb(0xFF00FF00).hue(), 0.001f);
        assertEquals(240.0f, ApexColorMath.fromRgb(0xFF0000FF).hue(), 0.001f);
    }

    @Test
    void rgbHsvRoundTripRetainsCustomColorChannels() {
        int source = 0xFF3869C2;
        ApexColorMath.Hsv hsv = ApexColorMath.fromRgb(source);
        int result = ApexColorMath.toRgb(hsv.hue(), hsv.saturation(), hsv.value());
        assertChannelClose((source >>> 16) & 255, (result >>> 16) & 255);
        assertChannelClose((source >>> 8) & 255, (result >>> 8) & 255);
        assertChannelClose(source & 255, result & 255);
    }

    @Test
    void softSurfaceSwitchDoesNotOverwriteCustomColors() {
        int originalPrimary = VisualSettings.accentColor;
        int originalSecondary = VisualSettings.secondaryColor;
        int originalTheme = VisualSettings.themeIndex;
        try {
            VisualSettings.accentColor = 0xFF24A6D8;
            VisualSettings.secondaryColor = 0xFFB9469B;
            VisualSettings.setTheme(3);
            assertEquals(0xFF24A6D8, VisualSettings.accentColor);
            assertEquals(0xFFB9469B, VisualSettings.secondaryColor);
            VisualSettings.setTheme(0);
            assertEquals(0xFF24A6D8, VisualSettings.accentColor);
            assertEquals(0xFFB9469B, VisualSettings.secondaryColor);
        } finally {
            VisualSettings.accentColor = originalPrimary;
            VisualSettings.secondaryColor = originalSecondary;
            VisualSettings.setTheme(originalTheme);
        }
    }

    @Test
    void sliderReflectionStartsAtLeftReachesRightAndReturnsLeft() {
        assertEquals(0.0, ApexSliderAnimation.position(0.0, 1.0, false), 0.000001);
        assertEquals(1.0, ApexSliderAnimation.position(1.4, 1.0, false), 0.000001);
        assertEquals(0.0, ApexSliderAnimation.position(2.8, 1.0, false), 0.000001);
    }

    @Test
    void sliderReflectionIsSmoothAndUsesGlobalSpeed() {
        double forwardMidpoint = ApexSliderAnimation.position(0.7, 1.0, false);
        double reverseMidpoint = ApexSliderAnimation.position(2.1, 1.0, false);
        assertEquals(0.5, forwardMidpoint, 0.000001);
        assertEquals(forwardMidpoint, reverseMidpoint, 0.000001);
        assertEquals(1.0, ApexSliderAnimation.position(0.7, 2.0, false), 0.000001);
    }

    @Test
    void reducedMotionUsesAStationaryHighlight() {
        assertEquals(0.5, ApexSliderAnimation.position(0.0, 1.0, true), 0.000001);
        assertEquals(0.5, ApexSliderAnimation.position(999.0, 2.5, true), 0.000001);
    }

    @Test
    void sliderAnimationClampsInvalidInputsAndSpeed() {
        assertTrue(ApexSliderAnimation.position(-10.0, 1.0, false) >= 0.0);
        assertTrue(ApexSliderAnimation.position(Double.NaN, Double.NaN, false) >= 0.0);
        assertEquals(ApexSliderAnimation.position(1.4, 1.0, false),
                ApexSliderAnimation.position(1.4, 0.0, false), 0.000001);
    }

    private static void assertChannelClose(int expected, int actual) {
        assertTrue(Math.abs(expected - actual) <= 1,
                () -> "Expected channel " + expected + " but got " + actual);
    }
}
