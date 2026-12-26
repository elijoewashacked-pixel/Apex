package com.apex.client.rehearse;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Read-only index for Flashback ZIP replays; archive contents are never extracted. */
public final class FlashbackReplayLibrary {
    private static final int MAX_METADATA_BYTES = 2 * 1024 * 1024;
    private static final int MAX_CHUNKS = 8192;

    public enum Status { READY, CORRUPT }
    public record Entry(Path file, String title, long modifiedMillis, long fileSize,
                        long durationMillis, Status status, String detail) {}

    private FlashbackReplayLibrary() {}

    public static List<Entry> scan(Path directory) throws IOException {
        Files.createDirectories(directory);
        List<Entry> entries = new ArrayList<>();
        try (DirectoryStream<Path> files = Files.newDirectoryStream(directory, "*.zip")) {
            for (Path file : files) {
                if (Files.isRegularFile(file)) entries.add(inspect(file));
            }
        }
        entries.sort(Comparator.comparingLong(Entry::modifiedMillis).reversed());
        return List.copyOf(entries);
    }

    public static Entry inspect(Path file) {
        String fallback = file.getFileName() == null ? "Flashback replay" : file.getFileName().toString();
        try {
            long fileSize = Files.size(file);
            FileTime modified = Files.getLastModifiedTime(file);
            try (ZipFile zip = new ZipFile(file.toFile())) {
                ZipEntry metadata = zip.getEntry("metadata.json");
                if (metadata == null || metadata.getSize() > MAX_METADATA_BYTES) {
                    return corrupt(file, fallback, modified.toMillis(), fileSize,
                            "Archive has no readable Flashback metadata.");
                }
                byte[] bytes;
                try (InputStream input = zip.getInputStream(metadata)) {
                    bytes = input.readNBytes(MAX_METADATA_BYTES + 1);
                }
                if (bytes.length == 0 || bytes.length > MAX_METADATA_BYTES) {
                    return corrupt(file, fallback, modified.toMillis(), fileSize,
                            "Flashback metadata is empty or exceeds the safe read limit.");
                }
                JsonElement parsed = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8));
                if (!parsed.isJsonObject()) {
                    return corrupt(file, fallback, modified.toMillis(), fileSize,
                            "Flashback metadata is not a JSON object.");
                }
                JsonObject root = parsed.getAsJsonObject();
                if (!root.has("name") || !root.has("chunks") || !root.get("chunks").isJsonObject()) {
                    return corrupt(file, fallback, modified.toMillis(), fileSize,
                            "Flashback metadata is missing its replay name or chunk index.");
                }
                JsonObject chunks = root.getAsJsonObject("chunks");
                if (chunks.size() == 0 || chunks.size() > MAX_CHUNKS) {
                    return corrupt(file, fallback, modified.toMillis(), fileSize,
                            "Flashback archive has an invalid chunk count.");
                }
                for (Map.Entry<String, JsonElement> chunk : chunks.entrySet()) {
                    String name = chunk.getKey();
                    if (name.isBlank() || name.startsWith("/") || name.contains("\\")
                            || name.contains("../") || name.equals("..") || zip.getEntry(name) == null) {
                        return corrupt(file, fallback, modified.toMillis(), fileSize,
                                "A replay chunk listed in metadata is missing or invalid.");
                    }
                }
                // Use the archive filename as the Apex library label so Rename remains
                // visible without rewriting Flashback's third-party archive metadata.
                String title = fallback.toLowerCase(Locale.ROOT).endsWith(".zip")
                        ? fallback.substring(0, fallback.length() - 4) : fallback;
                if (title.isBlank()) title = root.get("name").getAsString();
                long ticks = root.has("total_ticks") ? Math.max(0L, root.get("total_ticks").getAsLong()) : 0L;
                long duration;
                try {
                    duration = Math.multiplyExact(ticks, 50L);
                } catch (ArithmeticException overflow) {
                    duration = Long.MAX_VALUE;
                }
                return new Entry(file, title, modified.toMillis(), fileSize, duration,
                        Status.READY, "Validated Flashback archive.");
            }
        } catch (Exception error) {
            long modified = 0L;
            long size = 0L;
            try { modified = Files.getLastModifiedTime(file).toMillis(); } catch (IOException ignored) {}
            try { size = Files.size(file); } catch (IOException ignored) {}
            return corrupt(file, fallback, modified, size,
                    "Could not read Flashback archive (" + error.getClass().getSimpleName() + ").");
        }
    }

    public static Path rename(Entry entry, Path expectedDirectory, String requestedTitle) throws IOException {
        if (entry == null || entry.status() != Status.READY) throw new IOException("Select a valid replay first.");
        Path folder = expectedDirectory.toAbsolutePath().normalize();
        Path source = entry.file().toAbsolutePath().normalize();
        if (!folder.equals(source.getParent())) throw new IOException("Refusing to rename outside the Flashback replay folder.");
        String clean = sanitize(requestedTitle);
        if (clean.isBlank()) throw new IOException("Replay name cannot be empty.");
        String fileName = clean.toLowerCase(Locale.ROOT).endsWith(".zip") ? clean : clean + ".zip";
        Path target = folder.resolve(fileName).normalize();
        if (!target.getParent().equals(folder)) throw new IOException("Invalid replay name.");
        if (target.equals(source)) return target;
        if (Files.exists(target)) throw new IOException("A replay with that filename already exists.");
        try {
            return Files.move(source, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException unsupported) {
            return Files.move(source, target);
        }
    }

    public static boolean delete(Entry entry, Path expectedDirectory) throws IOException {
        if (entry == null) return false;
        Path folder = expectedDirectory.toAbsolutePath().normalize();
        Path file = entry.file().toAbsolutePath().normalize();
        if (!folder.equals(file.getParent())
                || !file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".zip")) {
            throw new IOException("Refusing to delete a file outside the Flashback replay folder.");
        }
        return Files.deleteIfExists(file);
    }

    private static Entry corrupt(Path file, String title, long modified, long size, String detail) {
        return new Entry(file, title, modified, size, 0L, Status.CORRUPT, detail);
    }

    private static String sanitize(String value) {
        if (value == null) return "";
        return value.trim().replaceAll("[^A-Za-z0-9 _.-]", "_")
                .replaceAll("\\s+", " ").replaceAll("[. ]+$", "");
    }
}
