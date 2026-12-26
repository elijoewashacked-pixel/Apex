package com.apex.client.rehearse;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Filesystem-backed APXR library. Sidecars keep listing fast without decoding streams. */
public final class ReplayLibrary {
    public enum Status { READY, LEGACY, INCOMPLETE, CORRUPT }

    public record Entry(Path file, String title, long createdAtEpochMs, long durationMillis,
                        long fileSize, String backend, Status status, String detail) {}

    private ReplayLibrary() {}

    public static Path directory() {
        return FabricLoader.getInstance().getGameDir()
                .resolve("apex-rehearse").resolve("replays");
    }

    public static List<Entry> scan() throws IOException {
        Files.createDirectories(directory());
        ArrayList<Entry> entries = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(directory())) {
            for (Path path : stream) {
                String name = path.getFileName().toString();
                if (name.endsWith(".partial")) {
                    entries.add(new Entry(path, name, modified(path), 0L, size(path),
                            "Apex Native", Status.INCOMPLETE, "Recording was not finalized."));
                    continue;
                }
                if (!name.endsWith(".apexreplay") || !Files.isRegularFile(path)) continue;

                try {
                    ReplayFileReader.Header header = ReplayFileReader.readHeader(path);
                    JsonObject summary = readSidecar(path);
                    String title = getString(summary, "title", stripExtension(name));
                    long created = getLong(summary, "createdAtEpochMs",
                            getLong(header.metadata(), "createdAtEpochMs", modified(path)));
                    long duration = getLong(summary, "durationMillis", 0L);
                    String backend = getString(summary, "backend",
                            getString(header.metadata(), "backend", "Unknown"));
                    Status status = duration > 0L ? Status.READY
                            : header.version() < 2 ? Status.LEGACY : Status.READY;
                    String detail = duration > 0L ? "APXR v" + header.version()
                            : "Duration not indexed yet · APXR v" + header.version();
                    entries.add(new Entry(path, title, created, duration,
                            header.fileSize(), backend, status, detail));
                } catch (IOException invalid) {
                    entries.add(new Entry(path, stripExtension(name), modified(path), 0L,
                            size(path), "Unknown", Status.CORRUPT,
                            invalid.getMessage() == null ? "Invalid replay header." : invalid.getMessage()));
                }
            }
        }
        entries.sort(Comparator.comparingLong(Entry::createdAtEpochMs).reversed());
        return List.copyOf(entries);
    }

    public static Path duplicate(Entry entry) throws IOException {
        ensureInsideLibrary(entry.file());
        String base = stripExtension(entry.file().getFileName().toString());
        Path target = directory().resolve(base + "-copy-" + UUID.randomUUID()
                .toString().substring(0, 6) + ".apexreplay");
        Files.copy(entry.file(), target, StandardCopyOption.COPY_ATTRIBUTES);
        Path oldSidecar = sidecar(entry.file());
        if (Files.isRegularFile(oldSidecar)) {
            JsonObject summary = readSidecar(entry.file());
            summary.addProperty("title", stripExtension(target.getFileName().toString()));
            Files.writeString(sidecar(target), summary.toString());
        }
        return target;
    }

    public static Path rename(Entry entry, String requestedName) throws IOException {
        ensureInsideLibrary(entry.file());
        String safe = sanitizeTitle(requestedName);
        if (safe.isBlank()) throw new IOException("Enter a valid replay name.");
        if (safe.length() > 48) safe = safe.substring(0, 48);
        Path target = directory().resolve(safe + ".apexreplay");
        if (Files.exists(target) && !target.equals(entry.file())) {
            throw new IOException("A replay with that name already exists.");
        }
        Files.move(entry.file(), target, StandardCopyOption.REPLACE_EXISTING);
        Path oldSidecar = sidecar(entry.file());
        if (Files.isRegularFile(oldSidecar)) {
            Files.move(oldSidecar, sidecar(target), StandardCopyOption.REPLACE_EXISTING);
        }
        JsonObject summary = readSidecar(target);
        summary.addProperty("title", safe);
        Files.writeString(sidecar(target), summary.toString());
        return target;
    }

    public static void delete(Entry entry) throws IOException {
        ensureInsideLibrary(entry.file());
        Files.deleteIfExists(entry.file());
        Files.deleteIfExists(sidecar(entry.file()));
    }

    /** Imports only Apex's documented APXR files; external formats are not guessed. */
    public static Path importReplay(Path source) throws IOException {
        if (source == null || !source.getFileName().toString().endsWith(".apexreplay")) {
            throw new IOException("Only .apexreplay files are supported for native import.");
        }
        ReplayFileReader.readHeader(source);
        Files.createDirectories(directory());
        Path target = directory().resolve(stripExtension(source.getFileName().toString())
                + "-import-" + UUID.randomUUID().toString().substring(0, 6) + ".apexreplay");
        Files.copy(source, target);
        Path sourceSidecar = sidecar(source);
        if (Files.isRegularFile(sourceSidecar)) Files.copy(sourceSidecar, sidecar(target));
        return target;
    }

    private static JsonObject readSidecar(Path replay) {
        Path file = sidecar(replay);
        if (!Files.isRegularFile(file)) return new JsonObject();
        try {
            return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        } catch (Exception ignored) {
            return new JsonObject();
        }
    }

    private static Path sidecar(Path replay) {
        return replay.resolveSibling(replay.getFileName() + ".json");
    }

    private static String getString(JsonObject object, String key, String fallback) {
        try {
            return object.has(key) ? object.get(key).getAsString() : fallback;
        } catch (RuntimeException ignored) {
            return fallback;
        }
    }

    private static long getLong(JsonObject object, String key, long fallback) {
        try {
            return object.has(key) ? object.get(key).getAsLong() : fallback;
        } catch (RuntimeException ignored) {
            return fallback;
        }
    }

    private static long modified(Path path) {
        try {
            return Files.getLastModifiedTime(path).toMillis();
        } catch (IOException ignored) {
            return Instant.now().toEpochMilli();
        }
    }

    private static long size(Path path) {
        try {
            return Files.size(path);
        } catch (IOException ignored) {
            return 0L;
        }
    }

    private static String sanitizeTitle(String title) {
        if (title == null) return "";
        return title.trim().replaceAll("[\\\\/:*?\\"<>|]", "_")
                .replaceAll("[. ]+$", "");
    }

    private static String stripExtension(String name) {
        return name.endsWith(".apexreplay")
                ? name.substring(0, name.length() - ".apexreplay".length()) : name;
    }

    private static void ensureInsideLibrary(Path file) throws IOException {
        Path root = directory().toAbsolutePath().normalize();
        Path resolved = file.toAbsolutePath().normalize();
        if (!resolved.startsWith(root)) throw new IOException("Replay path is outside the library.");
    }
}
