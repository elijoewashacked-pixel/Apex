package com.apex.client.module;

public enum ModuleCategory {
    MOVEMENT("Movement"), COMBAT("Combat"), VISUALS("Visuals"), BLOCKS("Block ESP"),
    CUSTOMIZE("Customize"), PLAYER("Player"), WORLD("World"), PERFORMANCE("Performance");

    public final String title;
    ModuleCategory(String title) { this.title = title; }
}
