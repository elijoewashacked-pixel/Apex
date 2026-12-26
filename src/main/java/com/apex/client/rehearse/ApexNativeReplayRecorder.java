package com.apex.client.rehearse;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Camera;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;

import java.awt.Desktop;
import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.world.phys.Vec3;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;

/**
 * Independent Apex Rehearse capture backend.
 *
 * The client thread only samples bounded world state and enqueues immutable
 * records. Compression and file I/O run on a dedicated daemon writer thread.
 * Format APXR v1 is deliberately documented and versioned for the replay
 * decoder/editor work that follows in later Rehearse parts.
 */
public final class ApexNativeReplayRecorder implements ReplayBackend {
    private static final ApexNativeReplayRecorder INSTANCE = new ApexNativeReplayRecorder();
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final int MAGIC = 0x41505852; // "APXR"
    private static final short FORMAT_VERSION = 2;
    private static final int QUEUE_CAPACITY = 256;

    private static final byte RECORD_END = 0;
    private static final byte RECORD_FRAME = 1;
    private static final byte RECORD_CHUNK_SNAPSHOT = 2;
    private static final byte RECORD_BLOCK_CHANGE = 3;
    private static final byte RECORD_LEVEL_EVENT = 4;
    private static final byte RECORD_INTERACTION = 5;

    private volatile Session session;
    private volatile Path lastReplay;
    private volatile String lastError = "";

    public static ApexNativeReplayRecorder getInstance() {
        return INSTANCE;
    }

    private ApexNativeReplayRecorder() {}

    @Override
    public String id() {
        return "apex-native";
    }

    @Override
    public String displayName() {
        return "Apex Native";
    }

    @Override
    public String versionText() {
        return "APXR v" + FORMAT_VERSION;
    }

    @Override
    public boolean isAvailable() {
        return true;
    }

    @Override
    public boolean isCompatible() {
        return true;
    }

    @Override
    public String compatibilityReason() {
        return "Built into Apex; no replay mod dependency required.";
    }

    @Override
    public synchronized boolean start(Minecraft client) {
        if (client == null || client.player == null || client.level == null) {
            lastError = "Join a world before recording.";
            return false;
        }

        Session previous = session;
        if (previous != null && (previous.recording || previous.saving)) {
            lastError = "A Rehearse recording is already active or saving.";
            return false;
        }

        ReplaySettings settings = ReplaySettings.load();
        long now = System.nanoTime();
        long createdAt = System.currentTimeMillis();
        String id = UUID.randomUUID().toString();
        String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        Path directory = replayDirectory();
        Path target = directory.resolve(timestamp + "-" + id.substring(0, 8) + ".apexreplay");
        Path partial = target.resolveSibling(target.getFileName() + ".partial");

        try {
            Files.createDirectories(directory);
        } catch (IOException error) {
            lastError = "Cannot create Rehearse replay folder: " + error.getMessage();
            return false;
        }

        String dimension = client.level.dimension().identifier().toString();
        byte[] metadata = createMetadata(client, settings, id, createdAt, dimension)
                .getBytes(StandardCharsets.UTF_8);
        Session next = new Session(settings, now, createdAt, id, dimension,
                target, partial, metadata);
        session = next;
        lastError = "";

        Thread writer = new Thread(() -> writeSession(next),
                "Apex-Rehearse-Writer");
        writer.setDaemon(true);
        next.writerThread = writer;
        writer.start();
        return true;
    }

    @Override
    public boolean finish() {
        Session active = session;
        if (active == null) return false;
        if (!active.recording && !active.paused) return active.saving;
        active.recording = false;
        active.paused = false;
        active.saving = true;
        active.stopRequested.set(true);
        return true;
    }

    @Override
    public boolean setPaused(boolean pause) {
        Session active = session;
        if (active == null || !active.recording) return false;
        active.paused = pause;
        return true;
    }

    @Override
    public boolean isRecording() {
        Session active = session;
        return active != null && active.recording && !active.paused;
    }

    @Override
    public boolean isPaused() {
        Session active = session;
        return active != null && active.recording && active.paused;
    }

    @Override
    public boolean isSaving() {
        Session active = session;
        return active != null && active.saving;
    }

    @Override
    public Path replayDirectory() {
        return FabricLoader.getInstance().getGameDir()
                .resolve("apex-rehearse").resolve("replays");
    }

    @Override
    public boolean openReplayDirectory() {
        try {
            Files.createDirectories(replayDirectory());
            if (!Desktop.isDesktopSupported()) return false;
            Desktop.getDesktop().open(replayDirectory().toFile());
            return true;
        } catch (IOException | UnsupportedOperationException | SecurityException error) {
            lastError = "Cannot open replay folder: " + error.getClass().getSimpleName();
            return false;
        }
    }

    @Override
    public String statusText() {
        Session active = session;
        if (active != null && active.saving) {
            return "APEX NATIVE · FINALIZING REPLAY";
        }
        if (active != null && active.recording && active.paused) {
            return "APEX NATIVE · PAUSED";
        }
        if (active != null && active.recording) {
            return "APEX NATIVE · RECORDING WORLD + ENTITY DATA";
        }
        if (active != null && active.failed) return "APEX NATIVE · SAVE FAILED";
        if (!lastError.isBlank()) return "APEX NATIVE · " + lastError;
        return "APEX NATIVE · STANDALONE RECORDER READY";
    }

    public Path lastReplay() {
        return lastReplay;
    }

    public String lastError() {
        return lastError;
    }

    /** Called once from Apex's END_CLIENT_TICK callback. */
    public static void captureClientTick(Minecraft client) {
        INSTANCE.captureTick(client);
    }

    private void captureTick(Minecraft client) {
        Session active = session;
        if (active == null || (!active.recording && !active.paused)) return;
        if (client == null || client.player == null || client.level == null) {
            finish();
            return;
        }
        if (!active.recording || active.paused) return;

        long now = System.nanoTime();
        long elapsedNanos = Math.max(0L, now - active.startedNanos);
        if (elapsedNanos >= TimeUnit.SECONDS.toNanos(active.settings.maxDurationSeconds)) {
            finish();
            return;
        }

        if (active.tickCounter++ % active.settings.sampleIntervalTicks != 0) return;

        try {
            String dimension = client.level.dimension().identifier().toString();
            if (!dimension.equals(active.currentDimension)) {
                active.currentDimension = dimension;
                active.pendingRegions.clear();
                active.scheduledRegions.clear();
            }

            queueNearbyRegions(active, client);
            captureOneChunk(active, client);

            List<EntitySnapshot> entities = captureEntities(client,
                    active.settings.entityRangeBlocks,
                    active.settings.maxEntitiesPerFrame);
            Player player = client.player;
            EntitySnapshot localPlayer = snapshot(player);
            Camera camera = client.gameRenderer.getMainCamera();
            Vec3 cameraPosition = camera.position();
            CameraSnapshot cameraSnapshot = new CameraSnapshot(
                    cameraPosition.x, cameraPosition.y, cameraPosition.z,
                    camera.yRot(), camera.xRot());

            FrameRecord frame = new FrameRecord(
                    elapsedNanos / 1_000_000L,
                    client.level.getGameTime(),
                    dimension,
                    client.level.getDayTime(),
                    client.level.isRaining(),
                    client.level.isThundering(),
                    client.level.getRainLevel(1.0f),
                    client.level.getThunderLevel(1.0f),
                    localPlayer,
                    cameraSnapshot,
                    player.getInventory().getSelectedSlot(),
                    itemKey(player.getMainHandItem()),
                    entities
            );
            offer(active, frame);
        } catch (RuntimeException error) {
            active.captureErrors.incrementAndGet();
            if (active.captureErrors.get() >= 5) {
                lastError = "Capture paused after repeated world-read errors.";
                finish();
            }
        }
    }

    private static List<EntitySnapshot> captureEntities(Minecraft client, int range, int maxEntities) {
        List<EntitySnapshot> snapshots = new ArrayList<>(Math.min(maxEntities, 64));
        Entity player = client.player;
        double rangeSquared = (double) range * range;

        for (Entity entity : client.level.entitiesForRendering()) {
            if (entity == null || entity == player || entity.isRemoved()) continue;
            double dx = entity.getX() - player.getX();
            double dy = entity.getY() - player.getY();
            double dz = entity.getZ() - player.getZ();
            if (dx * dx + dy * dy + dz * dz > rangeSquared) continue;
            snapshots.add(snapshot(entity));
            if (snapshots.size() >= maxEntities) break;
        }
        return snapshots;
    }

    private static EntitySnapshot snapshot(Entity entity) {
        double vx = entity.getDeltaMovement().x;
        double vy = entity.getDeltaMovement().y;
        double vz = entity.getDeltaMovement().z;
        boolean living = entity instanceof LivingEntity;
        float headYaw = living ? ((LivingEntity) entity).getYHeadRot() : entity.getYRot();
        float health = living ? ((LivingEntity) entity).getHealth() : -1.0f;
        String pose = living ? ((LivingEntity) entity).getPose().name() : "NONE";
        String type = String.valueOf(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()));
        int flags = (entity.onGround() ? 1 : 0)
                | (living ? 2 : 0)
                | (entity instanceof Player ? 4 : 0)
                | (entity.isAlive() ? 8 : 0);

        UUID uuid = entity.getUUID();
        return new EntitySnapshot(entity.getId(), uuid.getMostSignificantBits(),
                uuid.getLeastSignificantBits(), type,
                entity.getX(), entity.getY(), entity.getZ(),
                entity.getYRot(), entity.getXRot(), headYaw,
                vx, vy, vz, health, pose, flags);
    }

    private static String itemKey(ItemStack stack) {
        return String.valueOf(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    private void queueNearbyRegions(Session active, Minecraft client) {
        int centerX = client.player.blockPosition().getX() >> 4;
        int centerZ = client.player.blockPosition().getZ() >> 4;
        int bandHeight = active.settings.verticalBandHeight;
        int bandY = Math.floorDiv(client.player.blockPosition().getY(), bandHeight) * bandHeight;
        int radius = active.settings.chunkSnapshotRadius;
        String dimension = client.level.dimension().identifier().toString();

        for (int z = -radius; z <= radius; z++) {
            for (int x = -radius; x <= radius; x++) {
                RegionKey key = new RegionKey(dimension, centerX + x, centerZ + z, bandY);
                if (active.scheduledRegions.add(key)) {
                    active.pendingRegions.addLast(key);
                }
            }
        }
    }

    /**
     * Captures at most one already-loaded chunk section band per tick. No chunk
     * generation is requested and the work is intentionally spread over time.
     */
    private void captureOneChunk(Session active, Minecraft client) {
        RegionKey key = active.pendingRegions.pollFirst();
        if (key == null) return;

        LevelChunk chunk;
        try {
            chunk = client.level.getChunkSource().getChunk(
                    key.chunkX, key.chunkZ, ChunkStatus.FULL, false);
        } catch (RuntimeException unavailable) {
            active.scheduledRegions.remove(key);
            return;
        }

        if (chunk == null) {
            // The chunk may finish loading later; let a future tick schedule it again.
            active.scheduledRegions.remove(key);
            return;
        }

        int minY = Math.max(client.level.getMinY(), key.bandY);
        int maxY = Math.min(client.level.getMaxY() + 1,
                key.bandY + active.settings.verticalBandHeight);
        if (maxY <= minY) {
            active.scheduledRegions.remove(key);
            return;
        }

        if (active.queue.remainingCapacity() == 0) {
            active.pendingRegions.addFirst(key);
            return;
        }

        int[] states = new int[16 * 16 * (maxY - minY)];
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int index = 0;
        int baseX = key.chunkX << 4;
        int baseZ = key.chunkZ << 4;
        for (int y = minY; y < maxY; y++) {
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    cursor.set(baseX + x, y, baseZ + z);
                    states[index++] = Block.getId(chunk.getBlockState(cursor));
                }
            }
        }

        offer(active, new ChunkSnapshotRecord(
                elapsedMillis(active), key.dimension, key.chunkX, key.chunkZ,
                minY, maxY, states));
    }

    private static void offer(Session active, ReplayRecord record) {
        if (!active.queue.offer(record)) {
            active.droppedRecords.incrementAndGet();
            return;
        }
        if (record instanceof FrameRecord) active.enqueuedFrames.incrementAndGet();
        else if (record instanceof ChunkSnapshotRecord) active.enqueuedChunks.incrementAndGet();
        else if (record instanceof BlockChangeRecord) active.enqueuedBlockChanges.incrementAndGet();
        else if (record instanceof LevelEventRecord) active.enqueuedLevelEvents.incrementAndGet();
        else if (record instanceof InteractionRecord) active.enqueuedInteractions.incrementAndGet();
    }

    public static void recordBlockChange(BlockPos pos, BlockState oldState,
                                         BlockState newState, int flags) {
        Session active = INSTANCE.session;
        Minecraft client = Minecraft.getInstance();
        if (active == null || !active.recording || active.paused
                || client.level == null || pos == null || oldState == null || newState == null) return;
        int oldId = Block.getId(oldState);
        int newId = Block.getId(newState);
        if (oldId == newId) return;
        offer(active, new BlockChangeRecord(
                elapsedMillis(active), client.level.dimension().identifier().toString(),
                client.level.getGameTime(),
                pos.getX(), pos.getY(), pos.getZ(), oldId, newId, flags));
    }

    public static void recordLevelEvent(Entity source, int eventId, BlockPos pos, int data) {
        Session active = INSTANCE.session;
        Minecraft client = Minecraft.getInstance();
        if (active == null || !active.recording || active.paused
                || client.level == null || pos == null) return;
        offer(active, new LevelEventRecord(
                elapsedMillis(active), client.level.dimension().identifier().toString(),
                client.level.getGameTime(), eventId, pos.getX(), pos.getY(), pos.getZ(),
                source == null ? -1 : source.getId(), data));
    }

    public static void recordInteraction(String action, int x, int y, int z,
                                         int targetEntityId, String detail) {
        Session active = INSTANCE.session;
        Minecraft client = Minecraft.getInstance();
        if (active == null || !active.recording || active.paused || client.level == null) return;
        offer(active, new InteractionRecord(
                elapsedMillis(active), client.level.dimension().identifier().toString(),
                client.level.getGameTime(), action, x, y, z, targetEntityId,
                detail == null ? "" : detail));
    }

    private static long elapsedMillis(Session active) {
        return Math.max(0L, (System.nanoTime() - active.startedNanos) / 1_000_000L);
    }

    private static String createMetadata(Minecraft client, ReplaySettings settings,
                                         String id, long createdAt, String dimension) {
        JsonObject root = new JsonObject();
        root.addProperty("format", "APXR");
        root.addProperty("formatVersion", FORMAT_VERSION);
        root.addProperty("sessionId", id);
        root.addProperty("createdAtEpochMs", createdAt);
        root.addProperty("createdAt", java.time.Instant.ofEpochMilli(createdAt).toString());
        root.addProperty("backend", "apex-native");
        root.addProperty("minecraftVersion", "1.21.11");
        root.addProperty("apexVersion", FabricLoader.getInstance().getModContainer("apex")
                .map(mod -> mod.getMetadata().getVersion().getFriendlyString()).orElse("unknown"));
        root.addProperty("javaVersion", System.getProperty("java.version", "unknown"));
        root.addProperty("dimension", dimension);
        root.addProperty("sampleIntervalTicks", settings.sampleIntervalTicks);
        root.addProperty("entityRangeBlocks", settings.entityRangeBlocks);
        root.addProperty("maxEntitiesPerFrame", settings.maxEntitiesPerFrame);
        root.addProperty("chunkSnapshotRadius", settings.chunkSnapshotRadius);
        root.addProperty("verticalBandHeight", settings.verticalBandHeight);
        root.addProperty("maxDurationSeconds", settings.maxDurationSeconds);

        JsonArray mods = new JsonArray();
        List<ModContainer> loadedMods = new ArrayList<>(FabricLoader.getInstance().getAllMods());
        loadedMods.sort(Comparator.comparing(mod -> mod.getMetadata().getId()));
        for (ModContainer mod : loadedMods) {
            if (mods.size() >= 256) break;
            JsonObject entry = new JsonObject();
            entry.addProperty("id", mod.getMetadata().getId());
            entry.addProperty("version", mod.getMetadata().getVersion().getFriendlyString());
            mods.add(entry);
        }
        root.add("modCompatibility", mods);
        return GSON.toJson(root);
    }

    private static void writeSession(Session active) {
        Deflater deflater = new Deflater(Deflater.BEST_SPEED);
        try {
            Files.createDirectories(active.target.getParent());
            try (OutputStream file = new BufferedOutputStream(Files.newOutputStream(active.partial))) {
                DataOutputStream header = new DataOutputStream(file);
                header.writeInt(MAGIC);
                header.writeShort(FORMAT_VERSION);
                header.writeInt(active.metadata.length);
                header.write(active.metadata);
                header.flush();

                try (DataOutputStream out = new DataOutputStream(
                        new DeflaterOutputStream(file, deflater, 64 * 1024, true))) {
                    while (!active.stopRequested.get() || !active.queue.isEmpty()) {
                        ReplayRecord record = active.queue.poll(200, TimeUnit.MILLISECONDS);
                        if (record != null) writeRecord(out, active, record);
                    }
                    out.writeByte(RECORD_END);
                    out.writeLong(active.framesWritten.get());
                    out.writeLong(active.chunksWritten.get());
                    out.writeLong(active.blockChangesWritten.get());
                    out.writeLong(active.levelEventsWritten.get());
                    out.writeLong(active.interactionsWritten.get());
                    out.writeLong(active.droppedRecords.get());
                    out.writeLong(Math.max(0L, (System.nanoTime() - active.startedNanos) / 1_000_000L));
                    out.flush();
                }
            }

            try {
                Files.move(active.partial, active.target,
                        StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(active.partial, active.target, StandardCopyOption.REPLACE_EXISTING);
            }
            active.durationMillis = Math.max(0L,
                    (System.nanoTime() - active.startedNanos) / 1_000_000L);
            JsonObject summary = new JsonObject();
            summary.addProperty("format", "APXR");
            summary.addProperty("formatVersion", FORMAT_VERSION);
            summary.addProperty("title", active.target.getFileName().toString()
                    .replaceFirst("\\.apexreplay$", ""));
            summary.addProperty("createdAtEpochMs", active.createdAtEpochMs);
            summary.addProperty("durationMillis", active.durationMillis);
            summary.addProperty("frames", active.framesWritten.get());
            summary.addProperty("chunkSnapshots", active.chunksWritten.get());
            summary.addProperty("blockChanges", active.blockChangesWritten.get());
            summary.addProperty("levelEvents", active.levelEventsWritten.get());
            summary.addProperty("interactions", active.interactionsWritten.get());
            summary.addProperty("droppedRecords", active.droppedRecords.get());
            summary.addProperty("backend", "apex-native");
            Path sidecar = active.target.resolveSibling(active.target.getFileName() + ".json");
            Files.writeString(sidecar, GSON.toJson(summary), StandardCharsets.UTF_8);
            INSTANCE.lastReplay = active.target;
            INSTANCE.lastError = "";
        } catch (Exception error) {
            INSTANCE.lastError = "Replay save failed: " + error.getClass().getSimpleName();
            active.failed = true;
            active.recording = false;
            active.paused = false;
            active.stopRequested.set(true);
            try {
                Files.deleteIfExists(active.partial);
            } catch (IOException ignored) {
                // Leave cleanup to the next launch if the filesystem is unavailable.
            }
        } finally {
            deflater.end();
            active.saving = false;
        }
    }

    private static void writeRecord(DataOutputStream out, Session session,
                                    ReplayRecord record) throws IOException {
        if (record instanceof FrameRecord frame) {
            out.writeByte(RECORD_FRAME);
            out.writeLong(frame.elapsedMillis);
            out.writeLong(frame.gameTime);
            out.writeUTF(frame.dimension);
            out.writeLong(frame.dayTime);
            out.writeBoolean(frame.raining);
            out.writeBoolean(frame.thundering);
            out.writeFloat(frame.rainLevel);
            out.writeFloat(frame.thunderLevel);
            writeEntity(out, frame.player);
            out.writeDouble(frame.camera.x);
            out.writeDouble(frame.camera.y);
            out.writeDouble(frame.camera.z);
            out.writeFloat(frame.camera.yaw);
            out.writeFloat(frame.camera.pitch);
            out.writeInt(frame.selectedSlot);
            out.writeUTF(frame.mainHandItem);
            out.writeInt(frame.entities.size());
            for (EntitySnapshot entity : frame.entities) writeEntity(out, entity);
            session.framesWritten.incrementAndGet();
        } else if (record instanceof ChunkSnapshotRecord chunk) {
            out.writeByte(RECORD_CHUNK_SNAPSHOT);
            out.writeLong(chunk.elapsedMillis);
            out.writeUTF(chunk.dimension);
            out.writeInt(chunk.chunkX);
            out.writeInt(chunk.chunkZ);
            out.writeInt(chunk.minY);
            out.writeInt(chunk.maxY);
            out.writeInt(chunk.blockStateIds.length);
            for (int stateId : chunk.blockStateIds) out.writeInt(stateId);
            session.chunksWritten.incrementAndGet();
        } else if (record instanceof BlockChangeRecord block) {
            out.writeByte(RECORD_BLOCK_CHANGE);
            out.writeUTF(block.dimension);
            out.writeLong(block.elapsedMillis);
            out.writeLong(block.gameTime);
            out.writeInt(block.x);
            out.writeInt(block.y);
            out.writeInt(block.z);
            out.writeInt(block.oldStateId);
            out.writeInt(block.newStateId);
            out.writeInt(block.flags);
            session.blockChangesWritten.incrementAndGet();
        } else if (record instanceof LevelEventRecord event) {
            out.writeByte(RECORD_LEVEL_EVENT);
            out.writeUTF(event.dimension);
            out.writeLong(event.elapsedMillis);
            out.writeLong(event.gameTime);
            out.writeInt(event.eventId);
            out.writeInt(event.x);
            out.writeInt(event.y);
            out.writeInt(event.z);
            out.writeInt(event.sourceEntityId);
            out.writeInt(event.data);
            session.levelEventsWritten.incrementAndGet();
        } else if (record instanceof InteractionRecord interaction) {
            out.writeByte(RECORD_INTERACTION);
            out.writeUTF(interaction.dimension);
            out.writeLong(interaction.elapsedMillis);
            out.writeLong(interaction.gameTime);
            out.writeUTF(interaction.action);
            out.writeInt(interaction.x);
            out.writeInt(interaction.y);
            out.writeInt(interaction.z);
            out.writeInt(interaction.targetEntityId);
            out.writeUTF(interaction.detail);
            session.interactionsWritten.incrementAndGet();
        }
    }

    private static void writeEntity(DataOutputStream out, EntitySnapshot entity) throws IOException {
        out.writeInt(entity.entityId);
        out.writeLong(entity.uuidMost);
        out.writeLong(entity.uuidLeast);
        out.writeUTF(entity.type);
        out.writeDouble(entity.x);
        out.writeDouble(entity.y);
        out.writeDouble(entity.z);
        out.writeFloat(entity.yaw);
        out.writeFloat(entity.pitch);
        out.writeFloat(entity.headYaw);
        out.writeDouble(entity.velocityX);
        out.writeDouble(entity.velocityY);
        out.writeDouble(entity.velocityZ);
        out.writeFloat(entity.health);
        out.writeUTF(entity.pose);
        out.writeInt(entity.flags);
    }

    private sealed interface ReplayRecord permits FrameRecord, ChunkSnapshotRecord,
            BlockChangeRecord, LevelEventRecord, InteractionRecord {}

    private record EntitySnapshot(int entityId, long uuidMost, long uuidLeast, String type,
                                  double x, double y, double z,
                                  float yaw, float pitch, float headYaw,
                                  double velocityX, double velocityY, double velocityZ,
                                  float health, String pose, int flags) {}

    private record CameraSnapshot(double x, double y, double z, float yaw, float pitch) {}

    private record FrameRecord(long elapsedMillis, long gameTime, String dimension,
                               long dayTime, boolean raining, boolean thundering,
                               float rainLevel, float thunderLevel,
                               EntitySnapshot player, CameraSnapshot camera,
                               int selectedSlot, String mainHandItem,
                               List<EntitySnapshot> entities) implements ReplayRecord {}

    private record ChunkSnapshotRecord(long elapsedMillis, String dimension,
                                       int chunkX, int chunkZ, int minY, int maxY,
                                       int[] blockStateIds) implements ReplayRecord {}

    private record BlockChangeRecord(long elapsedMillis, String dimension, long gameTime,
                                     int x, int y, int z, int oldStateId, int newStateId,
                                     int flags) implements ReplayRecord {}

    private record LevelEventRecord(long elapsedMillis, String dimension, long gameTime,
                                    int eventId, int x, int y, int z,
                                    int sourceEntityId, int data) implements ReplayRecord {}

    private record InteractionRecord(long elapsedMillis, String dimension, long gameTime,
                                     String action, int x, int y, int z,
                                     int targetEntityId, String detail) implements ReplayRecord {}

    private record RegionKey(String dimension, int chunkX, int chunkZ, int bandY) {}

    private static final class Session {
        private final ReplaySettings settings;
        private final long startedNanos;
        private final long createdAtEpochMs;
        private final String id;
        private final Path target;
        private final Path partial;
        private final byte[] metadata;
        private final BlockingQueue<ReplayRecord> queue = new ArrayBlockingQueue<>(QUEUE_CAPACITY);
        private final ArrayDeque<RegionKey> pendingRegions = new ArrayDeque<>();
        private final Set<RegionKey> scheduledRegions = new HashSet<>();
        private final AtomicBoolean stopRequested = new AtomicBoolean();
        private final AtomicLong droppedRecords = new AtomicLong();
        private final AtomicLong enqueuedFrames = new AtomicLong();
        private final AtomicLong enqueuedChunks = new AtomicLong();
        private final AtomicLong enqueuedBlockChanges = new AtomicLong();
        private final AtomicLong enqueuedLevelEvents = new AtomicLong();
        private final AtomicLong enqueuedInteractions = new AtomicLong();
        private final AtomicLong framesWritten = new AtomicLong();
        private final AtomicLong chunksWritten = new AtomicLong();
        private final AtomicLong blockChangesWritten = new AtomicLong();
        private final AtomicLong levelEventsWritten = new AtomicLong();
        private final AtomicLong interactionsWritten = new AtomicLong();
        private final AtomicLong captureErrors = new AtomicLong();
        private volatile boolean recording = true;
        private volatile boolean paused;
        private volatile boolean saving;
        private volatile boolean failed;
        private volatile long durationMillis;
        private volatile Thread writerThread;
        private volatile String currentDimension;
        private long tickCounter;

        private Session(ReplaySettings settings, long startedNanos, long createdAtEpochMs,
                        String id, String dimension, Path target, Path partial, byte[] metadata) {
            this.settings = settings;
            this.startedNanos = startedNanos;
            this.createdAtEpochMs = createdAtEpochMs;
            this.id = id;
            this.currentDimension = dimension;
            this.target = target;
            this.partial = partial;
            this.metadata = metadata;
        }
    }
}
