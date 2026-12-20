package com.apex.client;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/** One registry for user-created text widgets; each widget is persisted by its stable ID. */
public final class CustomHudRegistry {
    private static final int MAX_MODULES = 24;
    private static final List<CustomHudModule> MODULES = new ArrayList<>();
    private static long lastRenderUpdateNanos;

    private CustomHudRegistry() {}

    public static List<CustomHudModule> all() {
        return Collections.unmodifiableList(MODULES);
    }

    public static CustomHudModule find(String id) {
        for (CustomHudModule module : MODULES) if (module.id.equals(id)) return module;
        return null;
    }

    public static CustomHudModule create(String name, String template) {
        if (MODULES.size() >= MAX_MODULES) return null;
        CustomHudModule module = new CustomHudModule(UUID.randomUUID().toString(), name, template);
        module.sanitize();
        MODULES.add(module);
        return module;
    }

    public static boolean remove(String id) {
        return MODULES.removeIf(module -> module.id.equals(id));
    }

    public static void register() {
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("apex", "custom_text_huds"),
                CustomHudRegistry::render);
    }

    public static void render(GuiGraphics graphics, net.minecraft.client.DeltaTracker tickCounter) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || !VisualSettings.hudEnabled || client.screen != null
                || client.options.hideGui) return;
        long now = System.nanoTime();
        if (now - lastRenderUpdateNanos >= 100_000_000L) {
            lastRenderUpdateNanos = now;
            for (CustomHudModule module : MODULES) {
                if (!module.enabled) continue;
                module.sanitize();
                module.cachedText = CustomHudTextParser.parse(module.template, client).text();
                module.lastUpdateNanos = now;
            }
        }
        int screenW = client.getWindow().getGuiScaledWidth();
        int screenH = client.getWindow().getGuiScaledHeight();
        for (CustomHudModule module : MODULES) {
            if (!module.enabled || module.cachedText == null || module.cachedText.isEmpty()) continue;
            int width = client.font.width(module.cachedText);
            int height = client.font.lineHeight;
            int renderWidth = Math.max(1, (int) Math.ceil(width * module.scale));
            int renderHeight = Math.max(1, (int) Math.ceil(height * module.scale));
            int x = Math.max(0, Math.min(module.x, Math.max(0, screenW - renderWidth)));
            int y = Math.max(0, Math.min(module.y, Math.max(0, screenH - renderHeight)));
            graphics.pose().pushMatrix();
            graphics.pose().translate(x, y);
            graphics.pose().scale(module.scale, module.scale);
            if (module.backgroundEnabled) {
                int alpha = Math.round(((module.backgroundColor >>> 24) & 255)
                        * module.backgroundOpacity * module.opacity);
                graphics.fill(-3, -2, width + 3, height + 2,
                        (alpha << 24) | (module.backgroundColor & 0x00FFFFFF));
            }
            int alpha = Math.round(module.opacity * 255.0f);
            int color = (alpha << 24) | (module.textColor & 0x00FFFFFF);
            graphics.drawString(client.font, module.cachedText, 0, 0, color, true);
            graphics.pose().popMatrix();
        }
    }

    public static com.google.gson.JsonArray toJson() {
        com.google.gson.JsonArray array = new com.google.gson.JsonArray();
        for (CustomHudModule module : MODULES) {
            com.google.gson.JsonObject obj = new com.google.gson.JsonObject();
            obj.addProperty("id", module.id);
            obj.addProperty("name", module.name);
            obj.addProperty("template", module.template);
            obj.addProperty("enabled", module.enabled);
            obj.addProperty("x", module.x);
            obj.addProperty("y", module.y);
            obj.addProperty("scale", module.scale);
            obj.addProperty("opacity", module.opacity);
            obj.addProperty("textColor", module.textColor);
            obj.addProperty("backgroundEnabled", module.backgroundEnabled);
            obj.addProperty("backgroundColor", module.backgroundColor);
            obj.addProperty("backgroundOpacity", module.backgroundOpacity);
            array.add(obj);
        }
        return array;
    }

    public static void loadFrom(com.google.gson.JsonArray array) {
        MODULES.clear();
        if (array == null) return;
        for (int i = 0; i < array.size() && MODULES.size() < MAX_MODULES; i++) {
            if (!array.get(i).isJsonObject()) continue;
            com.google.gson.JsonObject obj = array.get(i).getAsJsonObject();
            if (!obj.has("id") || !obj.has("name") || !obj.has("template")) continue;
            try {
                String id = obj.get("id").getAsString();
                String name = obj.get("name").getAsString();
                String template = obj.get("template").getAsString();
                if (id.isBlank() || id.length() > 80) continue;
                CustomHudModule module = new CustomHudModule(id, name, template);
                module.enabled = bool(obj, "enabled", module.enabled);
                module.x = integer(obj, "x", module.x);
                module.y = integer(obj, "y", module.y);
                module.scale = decimal(obj, "scale", module.scale);
                module.opacity = decimal(obj, "opacity", module.opacity);
                module.textColor = integer(obj, "textColor", module.textColor);
                module.backgroundEnabled = bool(obj, "backgroundEnabled", module.backgroundEnabled);
                module.backgroundColor = integer(obj, "backgroundColor", module.backgroundColor);
                module.backgroundOpacity = decimal(obj, "backgroundOpacity", module.backgroundOpacity);
                module.sanitize();
                MODULES.add(module);
            } catch (RuntimeException ignored) {
                // Skip only the malformed custom module; preserve the remainder of the config.
            }
        }
    }

    private static boolean bool(com.google.gson.JsonObject o, String k, boolean fallback) {
        try { return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsBoolean() : fallback; }
        catch (RuntimeException e) { return fallback; }
    }
    private static int integer(com.google.gson.JsonObject o, String k, int fallback) {
        try { return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsInt() : fallback; }
        catch (RuntimeException e) { return fallback; }
    }
    private static float decimal(com.google.gson.JsonObject o, String k, float fallback) {
        try { return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsFloat() : fallback; }
        catch (RuntimeException e) { return fallback; }
    }
}
