package com.apex.client.module;

public enum ModuleCategory {
    VISUALS("Visuals"), HUD("HUD Widgets"), CUSTOMIZE("HUD Editor"), THEMES("Themes"), PERFORMANCE("Performance");

    public final String title;
    ModuleCategory(String title) { this.title = title; }
}
