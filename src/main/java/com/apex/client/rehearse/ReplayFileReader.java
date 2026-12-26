package com.apex.client.rehearse;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.DataInputStream;
import java.io.EOFException;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;

/** Safe, version-aware reader for the APXR binary replay format. */
public final class ReplayFileReader {
    private static final int MAGIC = 0x41505852;
    private static final short MIN_VERSION = 1;
    private static final short MAX_VERSION = 2;
    private static final int MAX_METADATA_BYTES = 64 * 1024;
    private static final long MAX_FILE_BYTES = 512L * 1024L * 1024L;
    private static final int MAX_FRAMES = 36_000;
    private static final int MAX_ENTITIES_PER_FRAME = 512;
    private static final int MAX_EVENTS = 500_000;
    private static final int MAX_CHUNK_CELLS = 16 * 16 * 128;

    private ReplayFileReader() {}

    public record Header(Path file, short version, JsonObject metadata, long fileSize) {}

    public static Header readHeader(Path file) throws IOException {
        long size = Files.size(file);
        if (size < 10 || size > MAX_FILE_BYTES) {
            throw new IOException("Replay file size is outside the supported range.");
        }
        try (DataInputStream input = new DataInputStream(new FileInputStream(file.toFile()))) {
            int magic = input.readInt();
            if (magic != MAGIC) throw new IOException("Not an APXR replay.");
            short version = input.readShort();
            if (version < MIN_VERSION || version > MAX_VERSION) {
                throw new IOException("Unsupported APXR version " + version + ".");
            }
            int metadataLength = input.readInt();
            if (metadataLength < 2 || metadataLength > MAX_METADATA_BYTES) {
                throw new IOException("Invalid APXR metadata length.");
            }
            byte[] bytes = new byte[metadataLength];
            input.readFully(bytes);
            JsonObject metadata;
            try {
                metadata = JsonParser.parseString(
                        new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
            } catch (RuntimeException malformed) {
                throw new IOException("Replay metadata is malformed.", malformed);
            }
            return new Header(file, version, metadata, size);
        } catch (EOFException truncated) {
            throw new IOException("Replay header is truncated.", truncated);
        }
    }

    public static ReplayDocument load(Path file) throws IOException {
        Header header = readHeader(file);
        ArrayList<ReplayDocument.ReplayFrame> frames = new ArrayList<>();
        ArrayList<ReplayDocument.WorldEvent> events = new ArrayList<>();
        long lastElapsed = 0L;
        long baseGameTime = Long.MIN_VALUE;
        long footerDuration = 0L;
        long footerDropped = 0L;
        long footerFrames = 0L;
        int totalSnapshotCells = 0;
        int eventCount = 0;
        boolean footerFound = false;

        try (FileInputStream fileInput = new FileInputStream(file.toFile())) {
            DataInputStream headerInput = new DataInputStream(fileInput);
            headerInput.readInt();
            headerInput.readShort();
            int metadataLength = headerInput.readInt();
            headerInput.skipNBytes(metadataLength);

            Inflater inflater = new Inflater();
            try (DataInputStream input = new DataInputStream(
                    new InflaterInputStream(fileInput, inflater, 64 * 1024))) {
                while (true) {
                    int type;
                    try {
                        type = input.readUnsignedByte();
                    } catch (EOFException end) {
                        throw new IOException("Replay is missing its end marker.", end);
                    }

                    if (type == 0) {
                        footerFrames = input.readLong();
                        input.readLong(); // chunk snapshots written
                        input.readLong(); // block changes written
                        input.readLong(); // level events written
                        input.readLong(); // interactions written
                        footerDropped = input.readLong();
                        footerDuration = input.readLong();
                        footerFound = true;
                        break;
                    }

                    if (++eventCount > MAX_EVENTS) {
                        throw new IOException("Replay contains too many events to load safely.");
                    }

                    switch (type) {
                        case 1 -> {
                            ReplayDocument.ReplayFrame frame = readFrame(input);
                            lastElapsed = frame.timeMillis();
                            if (baseGameTime == Long.MIN_VALUE) baseGameTime = frame.gameTime();
                            if (frames.size() < MAX_FRAMES) frames.add(frame);
                        }
                        case 2 -> {
                            long elapsed = header.version() >= 2 ? input.readLong() : lastElapsed;
                            String dimension = input.readUTF();
                            int chunkX = input.readInt();
                            int chunkZ = input.readInt();
                            int minY = input.readInt();
                            int maxY = input.readInt();
                            int length = input.readInt();
                            if (maxY <= minY || maxY - minY > 128
                                    || length != 16 * 16 * (maxY - minY)
                                    || length > MAX_CHUNK_CELLS) {
                                throw new IOException("Chunk snapshot has invalid dimensions.");
                            }
                            int[] states = new int[length];
                            for (int i = 0; i < length; i++) states[i] = input.readInt();
                            lastElapsed = elapsed;
                            if (totalSnapshotCells + length <= ReplayDocument.MAX_RECONSTRUCTED_BLOCKS) {
                                events.add(new ReplayDocument.ChunkSnapshot(elapsed, dimension,
                                        chunkX, chunkZ, minY, maxY, states));
                                totalSnapshotCells += length;
                            }
                        }
                        case 3 -> {
                            String dimension = input.readUTF();
                            long elapsed;
                            long gameTime;
                            if (header.version() >= 2) {
                                elapsed = input.readLong();
                                gameTime = input.readLong();
                            } else {
                                gameTime = input.readLong();
                                elapsed = legacyElapsed(gameTime, baseGameTime, lastElapsed);
                            }
                            int x = input.readInt();
                            int y = input.readInt();
                            int z = input.readInt();
                            int oldId = input.readInt();
                            int newId = input.readInt();
                            int flags = input.readInt();
                            lastElapsed = Math.max(lastElapsed, elapsed);
                            events.add(new ReplayDocument.BlockChange(elapsed, dimension,
                                    gameTime, x, y, z, oldId, newId, flags));
                        }
                        case 4 -> {
                            String dimension = input.readUTF();
                            long elapsed;
                            long gameTime;
                            if (header.version() >= 2) {
                                elapsed = input.readLong();
                                gameTime = input.readLong();
                            } else {
                                gameTime = input.readLong();
                                elapsed = legacyElapsed(gameTime, baseGameTime, lastElapsed);
                            }
                            int eventId = input.readInt();
                            int x = input.readInt();
                            int y = input.readInt();
                            int z = input.readInt();
                            int sourceId = input.readInt();
                            int data = input.readInt();
                            lastElapsed = Math.max(lastElapsed, elapsed);
                            events.add(new ReplayDocument.LevelEvent(elapsed, dimension,
                                    gameTime, eventId, x, y, z, sourceId, data));
                        }
                        case 5 -> {
                            String dimension = input.readUTF();
                            long elapsed;
                            long gameTime;
                            if (header.version() >= 2) {
                                elapsed = input.readLong();
                                gameTime = input.readLong();
                            } else {
                                gameTime = input.readLong();
                                elapsed = legacyElapsed(gameTime, baseGameTime, lastElapsed);
                            }
                            String action = input.readUTF();
                            int x = input.readInt();
                            int y = input.readInt();
                            int z = input.readInt();
                            int targetId = input.readInt();
                            String detail = input.readUTF();
                            lastElapsed = Math.max(lastElapsed, elapsed);
                            events.add(new ReplayDocument.Interaction(elapsed, dimension,
                                    gameTime, action, x, y, z, targetId, detail));
                        }
                        default -> throw new IOException("Unknown APXR record type " + type + ".");
                    }
                }
            } finally {
                inflater.end();
            }
        } catch (EOFException truncated) {
            throw new IOException("Replay data is truncated.", truncated);
        } catch (RuntimeException invalid) {
            throw new IOException("Replay data is invalid.", invalid);
        }

        if (!footerFound) throw new IOException("Replay footer is missing.");
        if (frames.isEmpty()) throw new IOException("Replay has no usable player frames.");
        return new ReplayDocument(file, header.version(), header.metadata(),
                frames, events, Math.max(footerDuration, lastElapsed),
                footerDropped, footerFrames);
    }

    private static long legacyElapsed(long gameTime, long baseGameTime, long fallback) {
        if (baseGameTime == Long.MIN_VALUE || gameTime < baseGameTime) return fallback;
        return Math.max(fallback, (gameTime - baseGameTime) * 50L);
    }

    private static ReplayDocument.ReplayFrame readFrame(DataInputStream input) throws IOException {
        long elapsed = input.readLong();
        long gameTime = input.readLong();
        String dimension = input.readUTF();
        long dayTime = input.readLong();
        boolean raining = input.readBoolean();
        boolean thundering = input.readBoolean();
        float rainLevel = input.readFloat();
        float thunderLevel = input.readFloat();
        ReplayDocument.EntityState player = readEntity(input);
        ReplayDocument.CameraState camera = new ReplayDocument.CameraState(
                input.readDouble(), input.readDouble(), input.readDouble(),
                input.readFloat(), input.readFloat());
        int selectedSlot = input.readInt();
        String mainHandItem = input.readUTF();
        int entityCount = input.readInt();
        if (entityCount < 0 || entityCount > MAX_ENTITIES_PER_FRAME) {
            throw new IOException("Frame contains an invalid entity count.");
        }
        ArrayList<ReplayDocument.EntityState> entities = new ArrayList<>(entityCount);
        for (int i = 0; i < entityCount; i++) entities.add(readEntity(input));
        return new ReplayDocument.ReplayFrame(elapsed, gameTime, dimension, dayTime,
                raining, thundering, rainLevel, thunderLevel, player, camera,
                selectedSlot, mainHandItem, List.copyOf(entities));
    }

    private static ReplayDocument.EntityState readEntity(DataInputStream input) throws IOException {
        int entityId = input.readInt();
        long uuidMost = input.readLong();
        long uuidLeast = input.readLong();
        String type = input.readUTF();
        double x = input.readDouble();
        double y = input.readDouble();
        double z = input.readDouble();
        float yaw = input.readFloat();
        float pitch = input.readFloat();
        float headYaw = input.readFloat();
        double velocityX = input.readDouble();
        double velocityY = input.readDouble();
        double velocityZ = input.readDouble();
        float health = input.readFloat();
        String pose = input.readUTF();
        int flags = input.readInt();
        return new ReplayDocument.EntityState(entityId, uuidMost, uuidLeast, type,
                x, y, z, yaw, pitch, headYaw, velocityX, velocityY, velocityZ,
                health, pose, flags);
    }
}
