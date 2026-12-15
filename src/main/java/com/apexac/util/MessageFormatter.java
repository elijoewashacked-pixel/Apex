package com.apexac.util;

import com.apexac.config.ConfigManager;
import org.bukkit.ChatColor;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.Objects;

/** Reads message strings and translates legacy ampersand color codes for display. */
public final class MessageFormatter {
    private static final String DEFAULT_PREFIX = "&8[&bAPEX AC&8] &r";
    private MessageFormatter() { }

    public static String getPrefix(ConfigManager configs) {
        Objects.requireNonNull(configs, "configs");
        FileConfiguration cfg = configs.get("messages.yml");
        String prefix = cfg == null ? DEFAULT_PREFIX : cfg.getString("prefix", DEFAULT_PREFIX);
        return color(prefix == null ? DEFAULT_PREFIX : prefix);
    }

    public static String getMessage(ConfigManager configs, String key) {
        Objects.requireNonNull(configs, "configs");
        if (key == null || key.isBlank()) throw new IllegalArgumentException("Message key must not be blank");
        FileConfiguration cfg = configs.get("messages.yml");
        String fallback = "Missing message: " + key;
        String message = cfg == null ? fallback : cfg.getString("messages." + key, fallback);
        return color(message == null ? fallback : message);
    }

    public static String formatWithPrefix(ConfigManager configs, String key) {
        return getPrefix(configs) + getMessage(configs, key);
    }

    private static String color(String input) {
        return ChatColor.translateAlternateColorCodes('&', input);
    }
}
