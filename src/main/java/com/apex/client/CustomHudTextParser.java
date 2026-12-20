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
        String unparsed = PLACEHOLDER.matcher(template).replaceAll("");
        if (unparsed.contains("${")) {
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

        if (client.player == null && key.startsWith("player.")) return "--";
        if (client.player == null && key.startsWith("world.")) return "--";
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
            case "world.name" -> client.level == null ? "--" : client.level.dimension().toString();
            case "world.biome" -> client.level == null ? "--" :
                    client.level.getBiome(player.blockPosition()).getRegisteredName();
            case "world.dimension" -> client.level == null ? "--" : client.level.dimension().toString();
            case "world.time" -> client.level == null ? "--" : worldTime(client.level.getDayTime());
            case "world.day" -> client.level == null ? "--" :
                    Long.toString(Math.max(0L, client.level.getDayTime()) / 24_000L + 1L);
            default -> null;
        };
    }

    /**
     * Safe modifiers: upper, lower, title, trim, truncate:N, padleft:N, padright:N,
     * round:N, floor, ceil, abs, sqrt, sign, percent, add:N, sub:N, mul:N, div:N,
     * mod:N, pow:N, min:N, max:N, clamp:MIN:MAX, fallback:TEXT and if:OP:VALUE:TRUE:FALSE.
     */
    private static String applyModifier(String value, String modifier) {
        if (modifier.equals("upper")) return value.toUpperCase(Locale.ROOT);
        if (modifier.equals("lower")) return value.toLowerCase(Locale.ROOT);
        if (modifier.equals("title")) return titleCase(value);
        if (modifier.equals("trim")) return value.trim();
        if (modifier.equals("floor")) return number(value, Math::floor);
        if (modifier.equals("ceil")) return number(value, Math::ceil);
        if (modifier.equals("abs")) return number(value, Math::abs);
        if (modifier.equals("sqrt")) return number(value, Math::sqrt);
        if (modifier.equals("sign")) return number(value, Math::signum);
        if (modifier.equals("percent")) return number(value, n -> n * 100.0) + "%";

        String[] parts = modifier.split(":", -1);
        if (parts.length == 2) {
            try {
                switch (parts[0]) {
                    case "round" -> {
                        int places = Integer.parseInt(parts[1]);
                        if (places < 0 || places > 4) return null;
                        double factor = Math.pow(10.0, places);
                        return number(value, n -> Math.round(n * factor) / factor);
                    }
                    case "truncate" -> {
                        int length = Integer.parseInt(parts[1]);
                        if (length < 0 || length > 512) return null;
                        return value.length() <= length ? value : value.substring(0, length);
                    }
                    case "padleft", "padright" -> {
                        int length = Integer.parseInt(parts[1]);
                        if (length < 0 || length > 64) return null;
                        StringBuilder out = new StringBuilder(value);
                        while (out.length() < length) {
                            if (parts[0].equals("padleft")) out.insert(0, ' ');
                            else out.append(' ');
                        }
                        return out.toString();
                    }
                    case "fallback" -> { return value.isBlank() || value.equals("--") ? parts[1] : value; }
                    default -> {
                        double operand = Double.parseDouble(parts[1]);
                        return switch (parts[0]) {
                            case "add" -> number(value, n -> n + operand);
                            case "sub" -> number(value, n -> n - operand);
                            case "mul" -> number(value, n -> n * operand);
                            case "div" -> operand == 0.0 ? null : number(value, n -> n / operand);
                            case "mod" -> operand == 0.0 ? null : number(value, n -> n % operand);
                            case "pow" -> number(value, n -> Math.pow(n, operand));
                            case "min" -> number(value, n -> Math.min(n, operand));
                            case "max" -> number(value, n -> Math.max(n, operand));
                            default -> null;
                        };
                    }
                }
            } catch (NumberFormatException exception) {
                return null;
            }
        }
        if (parts.length == 3 && parts[0].equals("clamp")) {
            try {
                double min = Double.parseDouble(parts[1]);
                double max = Double.parseDouble(parts[2]);
                if (min > max) return null;
                return number(value, n -> Math.max(min, Math.min(max, n)));
            } catch (NumberFormatException exception) { return null; }
        }
        if (parts.length == 5 && parts[0].equals("if")) {
            try {
                double actual = Double.parseDouble(value);
                double expected = Double.parseDouble(parts[2]);
                boolean matched = switch (parts[1]) {
                    case "gt" -> actual > expected;
                    case "gte" -> actual >= expected;
                    case "lt" -> actual < expected;
                    case "lte" -> actual <= expected;
                    case "eq" -> actual == expected;
                    case "ne" -> actual != expected;
                    default -> false;
                };
                if (!ListSupport.isComparison(parts[1])) return null;
                return (matched ? parts[3] : parts[4]).replace('_', ' ');
            } catch (NumberFormatException exception) { return null; }
        }
        return null;
    }

    private static String titleCase(String value) {
        String[] words = value.toLowerCase(Locale.ROOT).split(" ");
        StringBuilder result = new StringBuilder();
        for (String word : words) {
            if (!result.isEmpty()) result.append(' ');
            if (!word.isEmpty()) result.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return result.toString();
    }

    private static final class ListSupport {
        private ListSupport() {}
        static boolean isComparison(String op) {
            return op.equals("gt") || op.equals("gte") || op.equals("lt")
                    || op.equals("lte") || op.equals("eq") || op.equals("ne");
        }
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
