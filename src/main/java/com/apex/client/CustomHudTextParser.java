package com.apex.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Safe placeholder parser. It resolves a fixed variable allow-list and fixed modifier allow-list;
 * no Java, scripting, reflection, expression evaluation, or dynamic code execution is involved.
 */
public final class CustomHudTextParser {
    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{([a-zA-Z0-9_.]+)(?:\\|([a-zA-Z0-9_:.-]+))?}");
    private static final String[] VARIABLES = {
            "player.name", "player.gamemode", "player.x", "player.y", "player.z",
            "player.direction", "player.yaw", "player.pitch", "player.speed",
            "player.health", "player.max_health", "player.health_percent",
            "player.absorption", "player.hunger", "player.saturation", "player.armor",
            "world.name", "world.biome", "world.dimension", "world.time", "world.day",
            "server.address", "server.ping", "client.fps", "client.version",
            "client.render_distance", "input.lmb_cps", "input.rmb_cps",
            "system.memory_used", "system.memory_max", "system.memory_percent",
            "clock.time"
    };

    public record ParseResult(String text, boolean valid, String error) {}

    private CustomHudTextParser() {}

    public static String[] variables() { return VARIABLES.clone(); }

    public static ParseResult parse(String template, Minecraft client) {
        if (template == null) return new ParseResult("", false, "Text is empty.");
        if (template.length() > 512) return new ParseResult("", false, "Text is limited to 512 characters.");
        Matcher matcher = PLACEHOLDER.matcher(template);
        StringBuffer output = new StringBuffer();
        while (matcher.find()) {
            String key = matcher.group(1);
            String modifier = matcher.group(2);
            String value = resolve(key, client);
            if (value == null) {
                return new ParseResult(template, false, "Unknown variable: " + key);
            }
            if (modifier != null) {
                String modified = applyModifier(value, modifier);
                if (modified == null) return new ParseResult(template, false, "Unsupported modifier: " + modifier);
                value = modified;
            }
            matcher.appendReplacement(output, Matcher.quoteReplacement(value));
        }
        matcher.appendTail(output);
        if (output.length() > 1024) return new ParseResult(output.substring(0, 1024), false,
                "Expanded text is limited to 1024 characters.");
        if (template.contains("${") && !PLACEHOLDER.matcher(template).find()) {
            return new ParseResult(template, false, "Invalid placeholder syntax. Use ${variable.name}.");
        }
        return new ParseResult(output.toString(), true, "");
    }

    private static String resolve(String key, Minecraft client) {
        if (key.equals("client.fps")) return Integer.toString(client.getFps());
        if (key.equals("client.version")) return "1.21.11";
        if (key.equals("client.render_distance"))
            return Integer.toString(client.options.renderDistance().get());
        if (key.equals("clock.time"))
            return LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss", Locale.ROOT));

        Runtime runtime = Runtime.getRuntime();
        long used = runtime.totalMemory() - runtime.freeMemory();
        long maximum = runtime.maxMemory();
        if (key.equals("system.memory_used")) return formatBytes(used);
        if (key.equals("system.memory_max")) return formatBytes(maximum);
        if (key.equals("system.memory_percent"))
            return Long.toString(Math.round(used * 100.0 / Math.max(1L, maximum)));

        if (key.equals("server.address")) {
            var server = client.getCurrentServer();
            return server == null ? (client.player == null ? "--" : "singleplayer") : server.ip;
        }
        if (key.equals("server.ping")) {
            if (client.player == null || client.getConnection() == null) return "--";
            var info = client.getConnection().getPlayerInfo(client.player.getUUID());
            return info == null ? "--" : Integer.toString(info.getLatency());
        }
        if (key.equals("input.lmb_cps")) return Integer.toString(ApexHud.getLeftCps());
        if (key.equals("input.rmb_cps")) return Integer.toString(ApexHud.getRightCps());

        if (client.player == null) return null;
        var player = client.player;
        var velocity = player.getDeltaMovement();
        double speed = Math.sqrt(velocity.x * velocity.x + velocity.z * velocity.z) * 20.0;
        var food = player.getFoodData();
        float maxHealth = Math.max(1.0f, player.getMaxHealth());
        return switch (key) {
            case "player.name" -> player.getName().getString();
            case "player.gamemode" -> client.gameMode == null ? "--" : client.gameMode.getPlayerMode().getName();
            case "player.x" -> decimal(player.getX());
            case "player.y" -> decimal(player.getY());
            case "player.z" -> decimal(player.getZ());
            case "player.direction" -> direction(player.getYRot());
            case "player.yaw" -> decimal(player.getYRot());
            case "player.pitch" -> decimal(player.getXRot());
            case "player.speed" -> String.format(Locale.ROOT, "%.2f", speed);
            case "player.health" -> String.format(Locale.ROOT, "%.1f", player.getHealth());
            case "player.max_health" -> String.format(Locale.ROOT, "%.1f", maxHealth);
            case "player.health_percent" -> Long.toString(Math.round(player.getHealth() * 100.0 / maxHealth));
            case "player.absorption" -> String.format(Locale.ROOT, "%.1f", player.getAbsorptionAmount());
            case "player.hunger" -> Integer.toString(food.getFoodLevel());
            case "player.saturation" -> String.format(Locale.ROOT, "%.1f", food.getSaturationLevel());
            case "player.armor" -> Integer.toString(player.getArmorValue());
            case "world.name" -> client.level == null ? "--" : client.level.dimension().location().toString();
            case "world.biome" -> client.level == null ? "--" :
                    client.level.getBiome(player.blockPosition()).getRegisteredName();
            case "world.dimension" -> client.level == null ? "--" : client.level.dimension().toString();
            case "world.time" -> client.level == null ? "--" : worldTime(client.level.getDayTime());
            case "world.day" -> client.level == null ? "--" :
                    Long.toString(Math.max(0L, client.level.getDayTime()) / 24_000L + 1L);
            default -> null;
        };
    }

    /** Supported modifiers: upper, lower, round:N, floor, ceil, abs, percent, fallback:TEXT. */
    private static String applyModifier(String value, String modifier) {
        return switch (modifier) {
            case "upper" -> value.toUpperCase(Locale.ROOT);
            case "lower" -> value.toLowerCase(Locale.ROOT);
            case "floor" -> number(value, Math::floor);
            case "ceil" -> number(value, Math::ceil);
            case "abs" -> number(value, Math::abs);
            case "percent" -> number(value, n -> n * 100.0) + "%";
            default -> {
                if (modifier.startsWith("round:")) {
                    try {
                        int places = Integer.parseInt(modifier.substring(6));
                        if (places < 0 || places > 4) yield null;
                        double factor = Math.pow(10.0, places);
                        yield number(value, n -> Math.round(n * factor) / factor);
                    } catch (NumberFormatException exception) {
                        yield null;
                    }
                }
                if (modifier.startsWith("fallback:")) yield value.isBlank() || value.equals("--")
                        ? modifier.substring(9) : value;
                yield null;
            }
        };
    }

    private interface NumberOperation { double apply(double value); }
    private static String number(String value, NumberOperation operation) {
        try {
            return String.format(Locale.ROOT, "%.4f", operation.apply(Double.parseDouble(value)))
                    .replaceAll("0+$", "").replaceAll("\\.$", "");
        } catch (NumberFormatException exception) {
            return value;
        }
    }

    private static String decimal(double value) { return String.format(Locale.ROOT, "%.2f", value); }
    private static String direction(float yaw) {
        String[] directions = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};
        return directions[Math.floorMod(Math.round(yaw / 45.0f), directions.length)];
    }
    private static String worldTime(long ticks) {
        long normalized = Math.floorMod(ticks, 24_000L);
        int hours = (int) ((normalized / 1_000L + 6L) % 24L);
        int minutes = (int) ((normalized % 1_000L) * 60L / 1_000L);
        return String.format(Locale.ROOT, "%02d:%02d", hours, minutes);
    }
    private static String formatBytes(long bytes) {
        return String.format(Locale.ROOT, "%.1f MiB", bytes / 1_048_576.0);
    }
}
