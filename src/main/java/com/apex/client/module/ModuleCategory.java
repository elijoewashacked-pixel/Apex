package com.apex.client.module;

public enum ModuleCategory {
    VISUALS("Visuals"), CUSTOMIZE("HUD Editor"), THEMES("Themes"), PERFORMANCE("Performance");

    public final String title;
    ModuleCategory(String title) { this.title = title; }
}
