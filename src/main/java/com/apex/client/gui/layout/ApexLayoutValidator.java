package com.apex.client.gui.layout;

import java.util.ArrayList;
import java.util.List;

/** Debug-time geometric assertions for the same widget tree used by production layout. */
public final class ApexLayoutValidator {
    public record Violation(String type, String widget, String parent,
                            ApexLayoutEngine.Rect actual, ApexLayoutEngine.Rect expected,
                            String detail) {
        @Override
        public String toString() {
            return "[ApexLayout] " + type + " widget=" + widget + " parent=" + parent
                    + " actual=" + actual + " expected=" + expected + " detail=" + detail;
        }
    }

    private ApexLayoutValidator() {
        throw new UnsupportedOperationException("Utility class");
    }

    public static List<Violation> validate(ApexLayoutEngine.Layout layout,
                                           ApexLayoutEngine.FontMetrics font) {
        List<Violation> violations = new ArrayList<>();
        visit(layout.root(), null, null, font, violations);
        if (!layout.screen().contains(layout.panel())) {
            violations.add(new Violation("SCREEN_OVERFLOW", "panel", "screen",
                    layout.panel(), layout.screen(), "Panel must fit the logical screen"));
        }
        if (layout.sidebar().intersects(layout.content())) {
            violations.add(new Violation("SIBLING_INTERSECTION", "content", "panel",
                    layout.content(), layout.sidebar(), "Sidebar and content must not overlap"));
        }
        if (!layout.content().contains(layout.contentViewport())) {
            violations.add(new Violation("PARENT_OVERFLOW", "content.scroll", "content",
                    layout.contentViewport(), layout.content(), "Scroll viewport must fit content"));
        }
        if (layout.scrollContent().width() != layout.contentViewport().width()
                || layout.scrollContent().height() < layout.contentViewport().height()) {
            violations.add(new Violation("SCROLL_BOUNDS", "content.scroll", "content",
                    layout.scrollContent(), layout.contentViewport(),
                    "Scroll content must match viewport width and be at least as tall"));
        }
        return List.copyOf(violations);
    }

    public static void validateAndLog(ApexLayoutEngine.Layout layout,
                                      ApexLayoutEngine.FontMetrics font,
                                      boolean debugBuild) {
        if (!debugBuild) return;
        List<Violation> violations = validate(layout, font);
        for (Violation violation : violations) System.err.println(violation);
        if (!violations.isEmpty()) {
            throw new IllegalStateException("Apex layout validation found "
                    + violations.size() + " violation(s)");
        }
    }

    private static void visit(ApexLayoutEngine.Widget widget,
                              ApexLayoutEngine.Rect parentContent,
                              String parentName,
                              ApexLayoutEngine.FontMetrics font,
                              List<Violation> violations) {
        if (parentContent != null && !parentContent.contains(widget.bounds())) {
            violations.add(new Violation("PARENT_OVERFLOW", widget.name(), parentName,
                    widget.bounds(), parentContent, "Child must fit parent content bounds"));
        }
        for (ApexLayoutEngine.Text text : widget.texts()) {
            if (!widget.bounds().contains(text.bounds())) {
                violations.add(new Violation("TEXT_OVERFLOW", widget.name(), parentName,
                        text.bounds(), widget.bounds(), "Text box must fit its widget"));
            }
            int measuredWidth = text.measuredWidth() >= 0
                    ? text.measuredWidth() : font.width(text.value());
            if (measuredWidth > text.bounds().width()) {
                violations.add(new Violation("TEXT_WIDTH", widget.name(), parentName,
                        text.bounds(), widget.bounds(),
                        "Measured rendered text width " + measuredWidth
                                + " exceeds text box width " + text.bounds().width()
                                + ": " + text.value()));
            }
        }
        List<ApexLayoutEngine.Widget> children = widget.children();
        for (int i = 0; i < children.size(); i++) {
            ApexLayoutEngine.Widget left = children.get(i);
            for (int j = i + 1; j < children.size(); j++) {
                ApexLayoutEngine.Widget right = children.get(j);
                if (left.bounds().intersects(right.bounds())) {
                    violations.add(new Violation("SIBLING_INTERSECTION",
                            right.name(), widget.name(), right.bounds(), left.bounds(),
                            "Sibling rectangles intersect"));
                }
            }
        }
        ApexLayoutEngine.Rect childBounds = widget.contentBounds() == null
                ? widget.bounds() : widget.contentBounds();
        if (widget.clipViewport() != null) {
            if (!widget.bounds().contains(widget.clipViewport())) {
                violations.add(new Violation("SCROLL_VIEWPORT", widget.name(), parentName,
                        widget.clipViewport(), widget.bounds(), "Clip viewport must fit scroll widget"));
            }
            if (widget.scrollOffset() < 0 || widget.scrollOffset() > widget.maxScroll()) {
                violations.add(new Violation("SCROLL_OFFSET", widget.name(), parentName,
                        widget.contentBounds(), widget.clipViewport(),
                        "Scroll offset must be between zero and maxScroll"));
            }
            if (widget.maxScroll() != Math.max(0,
                    widget.contentBounds().height() - widget.clipViewport().height())) {
                violations.add(new Violation("SCROLL_BOUNDS", widget.name(), parentName,
                        widget.contentBounds(), widget.clipViewport(),
                        "maxScroll must equal contentHeight - viewportHeight"));
            }
        }
        for (ApexLayoutEngine.Widget child : children) {
            visit(child, childBounds, widget.name(), font, violations);
        }
    }
}
