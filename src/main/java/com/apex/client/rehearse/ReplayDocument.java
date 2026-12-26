package com.apex.client.rehearse;

import com.google.gson.JsonObject;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Immutable decoded APXR replay data plus bounded world reconstruction helpers. */
public final class ReplayDocument {
    public static final int MAX_RECONSTRUCTED_BLOCKS = 240_000;

    private final Path file;
    private final short formatVersion;
    private final JsonObject metadata;
    private final List<ReplayFrame> frames;
    private final List<WorldEvent> worldEvents;
    private final long durationMillis;
    private final long droppedRecords;
    private final long frameCountOnDisk;

    ReplayDocument(Path file, short formatVersion, JsonObject metadata,
                   List<ReplayFrame> frames, List<WorldEvent> worldEvents,
                   long durationMillis, long droppedRecords, long frameCountOnDisk) {
        this.file = file;
        this.formatVersion = formatVersion;
        this.metadata = metadata.deepCopy();
        this.frames = List.copyOf(frames);
        ArrayList<WorldEvent> sorted = new ArrayList<>(worldEvents);
        sorted.sort(Comparator.comparingLong(WorldEvent::timeMillis));
        this.worldEvents = List.copyOf(sorted);
        this.durationMillis = Math.max(durationMillis,
                this.frames.isEmpty() ? 0L : this.frames.get(this.frames.size() - 1).timeMillis());
        this.droppedRecords = droppedRecords;
        this.frameCountOnDisk = frameCountOnDisk;
    }

    public Path file() { return file; }
    public short formatVersion() { return formatVersion; }
    public JsonObject metadata() { return metadata.deepCopy(); }
    public List<ReplayFrame> frames() { return frames; }
    public List<WorldEvent> worldEvents() { return worldEvents; }
    public long durationMillis() { return durationMillis; }
    public long droppedRecords() { return droppedRecords; }
    public long frameCountOnDisk() { return frameCountOnDisk; }
    public int loadedFrameCount() { return frames.size(); }

    /** Binary-search and interpolate entity/camera transforms at an absolute replay time. */
    public ReplayFrame frameAt(long timeMillis) {
        if (frames.isEmpty()) return null;
        long target = Math.max(0L, Math.min(durationMillis, timeMillis));
        int low = 0;
        int high = frames.size() - 1;
        while (low < high) {
            int mid = (low + high) >>> 1;
            if (frames.get(mid).timeMillis() < target) low = mid + 1;
            else high = mid;
        }
        int upper = low;
        if (upper == 0) return frames.get(0);
        ReplayFrame b = frames.get(upper);
        ReplayFrame a = frames.get(upper - 1);
        if (target >= b.timeMillis() || b.timeMillis() <= a.timeMillis()) return b;
        float t = (target - a.timeMillis()) / (float) (b.timeMillis() - a.timeMillis());
        return interpolate(a, b, t, target);
    }

    private static ReplayFrame interpolate(ReplayFrame a, ReplayFrame b, float t, long time) {
        EntityState player = interpolateEntity(a.player(), b.player(), t);
        Map<Long, EntityState> next = new HashMap<>();
        for (EntityState entity : b.entities()) next.put(entity.uuidKey(), entity);
        ArrayList<EntityState> entities = new ArrayList<>(a.entities().size());
        for (EntityState previous : a.entities()) {
            EntityState following = next.get(previous.uuidKey());
            entities.add(following == null ? previous : interpolateEntity(previous, following, t));
        }
        CameraState camera = new CameraState(
                lerp(a.camera().x(), b.camera().x(), t),
                lerp(a.camera().y(), b.camera().y(), t),
                lerp(a.camera().z(), b.camera().z(), t),
                lerpAngle(a.camera().yaw(), b.camera().yaw(), t),
                lerp(a.camera().pitch(), b.camera().pitch(), t));
        return new ReplayFrame(time, a.gameTime() + Math.round((b.gameTime() - a.gameTime()) * t),
                a.dimension(), a.dayTime() + Math.round((b.dayTime() - a.dayTime()) * t),
                t < 0.5f ? a.raining() : b.raining(),
                t < 0.5f ? a.thundering() : b.thundering(),
                lerp(a.rainLevel(), b.rainLevel(), t),
                lerp(a.thunderLevel(), b.thunderLevel(), t),
                player, camera,
                t < 0.5f ? a.selectedSlot() : b.selectedSlot(),
                t < 0.5f ? a.mainHandItem() : b.mainHandItem(),
                entities);
    }

    private static EntityState interpolateEntity(EntityState a, EntityState b, float t) {
        return new EntityState(a.entityId(), a.uuidMost(), a.uuidLeast(), a.type(),
                lerp(a.x(), b.x(), t), lerp(a.y(), b.y(), t), lerp(a.z(), b.z(), t),
                lerpAngle(a.yaw(), b.yaw(), t), lerp(a.pitch(), b.pitch(), t),
                lerpAngle(a.headYaw(), b.headYaw(), t),
                lerp(a.velocityX(), b.velocityX(), t),
                lerp(a.velocityY(), b.velocityY(), t),
                lerp(a.velocityZ(), b.velocityZ(), t),
                lerp(a.health(), b.health(), t),
                t < 0.5f ? a.pose() : b.pose(),
                t < 0.5f ? a.flags() : b.flags());
    }

    private static double lerp(double a, double b, float t) {
        return a + (b - a) * t;
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static float lerpAngle(float a, float b, float t) {
        float difference = (b - a) % 360.0f;
        if (difference >= 180.0f) difference -= 360.0f;
        if (difference < -180.0f) difference += 360.0f;
        return a + difference * t;
    }

    /**
     * Rebuilds the bounded block map at a timestamp from chunk snapshots and
     * subsequent deltas. This does not mutate the current Minecraft world.
     */
    public Map<Long, Integer> buildWorldAt(long timeMillis) {
        HashMap<Long, Integer> blocks = new HashMap<>();
        int blockBudget = MAX_RECONSTRUCTED_BLOCKS;
        outer:
        for (WorldEvent event : worldEvents) {
            if (event.timeMillis() > timeMillis) break;
            if (event instanceof ChunkSnapshot snapshot) {
                int index = 0;
                for (int y = snapshot.minY(); y < snapshot.maxY(); y++) {
                    for (int z = 0; z < 16; z++) {
                        for (int x = 0; x < 16; x++) {
                            int stateId = snapshot.stateIds()[index++];
                            long key = packBlockPos((snapshot.chunkX() << 4) + x,
                                    y, (snapshot.chunkZ() << 4) + z);
                            if (stateId == 0) blocks.remove(key);
                            else if (blocks.containsKey(key) || blockBudget > 0) {
                                blocks.put(key, stateId);
                                if (blocks.size() > MAX_RECONSTRUCTED_BLOCKS) {
                                    blocks.remove(key);
                                    break outer;
                                }
                            }
                        }
                    }
                }
            } else if (event instanceof BlockChange change) {
                long key = packBlockPos(change.x(), change.y(), change.z());
                if (change.newStateId() == 0) blocks.remove(key);
                else if (blocks.containsKey(key) || blockBudget > 0) {
                    blocks.put(key, change.newStateId());
                    if (blocks.size() >= MAX_RECONSTRUCTED_BLOCKS) blockBudget = 0;
                }
            }
        }
        return blocks;
    }

    public static long packBlockPos(int x, int y, int z) {
        return ((long) x & 0x3FFFFFFL) << 38
                | ((long) z & 0x3FFFFFFL) << 12
                | ((long) y & 0xFFFL);
    }

    public static int unpackX(long packed) { return (int) (packed >> 38); }
    public static int unpackY(long packed) { return (int) (packed << 52 >> 52); }
    public static int unpackZ(long packed) { return (int) (packed << 26 >> 38); }

    public record EntityState(int entityId, long uuidMost, long uuidLeast, String type,
                              double x, double y, double z,
                              float yaw, float pitch, float headYaw,
                              double velocityX, double velocityY, double velocityZ,
                              float health, String pose, int flags) {
        public long uuidKey() { return uuidMost * 31L + uuidLeast; }
    }

    public record CameraState(double x, double y, double z, float yaw, float pitch) {}

    public record ReplayFrame(long timeMillis, long gameTime, String dimension, long dayTime,
                              boolean raining, boolean thundering, float rainLevel,
                              float thunderLevel, EntityState player, CameraState camera,
                              int selectedSlot, String mainHandItem, List<EntityState> entities) {}

    public sealed interface WorldEvent permits ChunkSnapshot, BlockChange, LevelEvent, Interaction {
        long timeMillis();
    }

    public record ChunkSnapshot(long timeMillis, String dimension, int chunkX, int chunkZ,
                                int minY, int maxY, int[] stateIds) implements WorldEvent {}

    public record BlockChange(long timeMillis, String dimension, long gameTime,
                              int x, int y, int z, int oldStateId,
                              int newStateId, int flags) implements WorldEvent {}

    public record LevelEvent(long timeMillis, String dimension, long gameTime,
                             int eventId, int x, int y, int z,
                             int sourceEntityId, int data) implements WorldEvent {}

    public record Interaction(long timeMillis, String dimension, long gameTime,
                               String action, int x, int y, int z,
                               int targetEntityId, String detail) implements WorldEvent {}
}
