package com.apex.client;

/** Screen-relative positioning modes shared by movable HUD elements. */
public enum HudAnchorMode {
    /** Keep the last resolved anchor and update it to the nearest edge/center when dragged. */
    AUTO,
    START,
    CENTER,
    END
}
