package com.apex.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Small in-memory search overlay for recent chat messages. */
public final class ApexChatSearch {
    private static final int MAX_STORED_MESSAGES = 500;
    private static final int MAX_QUERY_LENGTH = 120;
    private static final ArrayDeque<String> MESSAGES = new ArrayDeque<>();

    private static String query = "";
    private static int cursor;
    private static boolean focused;

    private ApexChatSearch() {}

    public static synchronized void record(Component message) {
        if (!VisualSettings.chatSearchEnabled || message == null) return;
        String value = message.getString().replace('\n', ' ').strip();
        if (value.isEmpty()) return;
        if (value.length() > 512) value = value.substring(0, 512);
        MESSAGES.addFirst(value);
        while (MESSAGES.size() > MAX_STORED_MESSAGES) MESSAGES.removeLast();
    }

    public static boolean isFocused() {
        return focused;
    }

    public static boolean handleKey(int key, int modifiers) {
        if (!focused) return false;
        switch (key) {
            case GLFW.GLFW_KEY_ESCAPE, GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                focused = false;
                return true;
            }
            case GLFW.GLFW_KEY_BACKSPACE -> {
                deleteBeforeCursor();
                return true;
            }
            case GLFW.GLFW_KEY_DELETE -> {
                deleteAtCursor();
                return true;
            }
            case GLFW.GLFW_KEY_LEFT -> {
                if (cursor > 0) cursor = query.offsetByCodePoints(cursor, -1);
                return true;
            }
            case GLFW.GLFW_KEY_RIGHT -> {
                if (cursor < query.length()) cursor = query.offsetByCodePoints(cursor, 1);
                return true;
            }
            case GLFW.GLFW_KEY_HOME -> {
                cursor = 0;
                return true;
            }
            case GLFW.GLFW_KEY_END -> {
                cursor = query.length();
                return true;
            }
            case GLFW.GLFW_KEY_A -> {
                if ((modifiers & GLFW.GLFW_MOD_CONTROL) != 0) {
                    query = "";
                    cursor = 0;
                }
                return true;
            }
            default -> {
                return true;
            }
        }
    }

    public static boolean handleCharacter(CharacterEvent event) {
        if (!focused) return false;
        if (event != null && event.isAllowedChatCharacter()) {
            String typed = event.codepointAsString();
            if (!typed.isEmpty() && query.length() + typed.length() <= MAX_QUERY_LENGTH) {
                query = query.substring(0, cursor) + typed + query.substring(cursor);
                cursor += typed.length();
            }
        }
        return true;
    }

    public static boolean handleMouseClick(double mouseX, double mouseY, int screenWidth) {
        int barWidth = Math.max(120, Math.min(360, screenWidth - 16));
        int x = 8;
        int y = 8;
        if (mouseX >= x && mouseX <= x + barWidth && mouseY >= y && mouseY <= y + 22) {
            focused = true;
            if (mouseX >= x + barWidth - 24) {
                query = "";
                cursor = 0;
            } else {
                Font font = Minecraft.getInstance().font;
                double target = Math.max(0.0, mouseX - (x + 58));
                cursor = query.length();
                for (int i = 0; i <= query.length();) {
                    if (font.width(query.substring(0, i)) >= target) {
                        cursor = i;
                        break;
                    }
                    if (i == query.length()) break;
                    i = query.offsetByCodePoints(i, 1);
                }
            }
            return true;
        }
        focused = false;
        return false;
    }

    public static void draw(GuiGraphics graphics, int screenWidth) {
        if (!VisualSettings.chatSearchEnabled) {
            focused = false;
            return;
        }

        Font font = Minecraft.getInstance().font;
        int barWidth = Math.max(120, Math.min(360, screenWidth - 16));
        int x = 8;
        int y = 8;
        int accent = VisualSettings.accentColor;

        graphics.fill(x, y, x + barWidth, y + 22, 0xE80B111B);
        graphics.fill(x, y, x + 2, y + 22, accent);
        graphics.fill(x + 5, y + 3, x + barWidth - 5, y + 19,
                focused ? 0xC5263546 : 0xA91A2635);
        graphics.drawString(font, "SEARCH", x + 10, y + 7, 0xFF9BAABD);

        int textX = x + 58;
        int maxTextWidth = Math.max(24, barWidth - 91);
        String shown = query.isEmpty() ? "Search chat messages..." : query;
        if (font.width(shown) > maxTextWidth) {
            shown = font.plainSubstrByWidth(shown, maxTextWidth);
        }
        graphics.drawString(font, shown, textX, y + 7,
                query.isEmpty() ? 0xFF8795A6 : 0xFFF3F6FA);
        if (focused && (System.currentTimeMillis() / 500L) % 2L == 0L) {
            int caretX = textX + font.width(query.substring(0,
                    Math.min(cursor, query.length())));
            if (caretX < x + barWidth - 26) {
                graphics.fill(caretX, y + 5, caretX + 1, y + 17, accent);
            }
        }
        graphics.drawString(font, "x", x + barWidth - 16, y + 7, 0xFFB5C0CD);

        if (query.isBlank()) return;
        List<String> matches = findMatches(query, 6);
        int panelY = y + 26;
        int panelHeight = matches.isEmpty() ? 48 : 24 + matches.size() * 18;
        graphics.fill(x, panelY, x + barWidth, panelY + panelHeight, 0xE80A1018);
        graphics.fill(x, panelY, x + barWidth, panelY + 1, accent);
        graphics.drawString(font, "LATEST MATCHES", x + 10, panelY + 7, 0xFFAAB8C8);

        if (matches.isEmpty()) {
            graphics.drawString(font, "No matches in this session.",
                    x + 10, panelY + 27, 0xFF8998A9);
            return;
        }

        for (int i = 0; i < matches.size(); i++) {
            int rowY = panelY + 23 + i * 18;
            graphics.fill(x + 6, rowY, x + barWidth - 6, rowY + 17,
                    (i & 1) == 0 ? 0x301C2B3A : 0x18000000);
            String line = matches.get(i).replace('\t', ' ');
            int available = Math.max(24, barWidth - 20);
            if (font.width(line) > available) {
                line = font.plainSubstrByWidth(line, available);
            }
            graphics.drawString(font, line, x + 10, rowY + 5, 0xFFE5EBF2);
        }
    }

    public static void onChatClosed() {
        focused = false;
        query = "";
        cursor = 0;
    }

    private static synchronized List<String> findMatches(String search, int limit) {
        String needle = search.toLowerCase(Locale.ROOT);
        List<String> results = new ArrayList<>(limit);
        if (needle.isBlank()) return results;
        for (String message : MESSAGES) {
            if (message.toLowerCase(Locale.ROOT).contains(needle)) {
                results.add(message);
                if (results.size() >= limit) break;
            }
        }
        return results;
    }

    private static void deleteBeforeCursor() {
        if (cursor <= 0) return;
        int previous = query.offsetByCodePoints(cursor, -1);
        query = query.substring(0, previous) + query.substring(cursor);
        cursor = previous;
    }

    private static void deleteAtCursor() {
        if (cursor >= query.length()) return;
        int next = query.offsetByCodePoints(cursor, 1);
        query = query.substring(0, cursor) + query.substring(next);
    }
}
