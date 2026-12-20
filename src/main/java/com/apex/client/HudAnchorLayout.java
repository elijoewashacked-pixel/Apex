package com.apex.client;

/** Pure helpers for positions and offsets in GUI-scaled screen coordinates. */
public final class HudAnchorLayout {
    private HudAnchorLayout() {}

    public static HudAnchorMode resolved(HudAnchorMode mode, HudAnchorMode autoResolved) {
        return mode == HudAnchorMode.AUTO ? autoResolved : mode;
    }

    public static double position(double offset, HudAnchorMode anchor, int elementSize, int screenSize) {
        double freeSpace = Math.max(0, screenSize - elementSize);
        return switch (anchor) {
            case START, AUTO -> offset;
            case CENTER -> freeSpace / 2.0 + offset;
            case END -> freeSpace + offset;
        };
    }

    public static double offset(double position, HudAnchorMode anchor, int elementSize, int screenSize) {
        double freeSpace = Math.max(0, screenSize - elementSize);
        return switch (anchor) {
            case START, AUTO -> position;
            case CENTER -> position - freeSpace / 2.0;
            case END -> position - freeSpace;
        };
    }

    public static HudAnchorMode nearest(double position, int elementSize, int screenSize) {
        double freeSpace = Math.max(0, screenSize - elementSize);
        double center = freeSpace / 2.0;
        double startDistance = Math.abs(position);
        double centerDistance = Math.abs(position - center);
        double endDistance = Math.abs(position - freeSpace);
        if (startDistance <= centerDistance && startDistance <= endDistance) return HudAnchorMode.START;
        return centerDistance <= endDistance ? HudAnchorMode.CENTER : HudAnchorMode.END;
    }
}
