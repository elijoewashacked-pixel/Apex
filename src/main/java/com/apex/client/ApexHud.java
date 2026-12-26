package com.apex.client;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import org.lwjgl.glfw.GLFW;

import java.util.EnumMap;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import net.minecraft.world.effect.MobEffectInstance;

public final class ApexHud {
    private static final EnumMap<HudElementId, Float> VISIBILITY = new EnumMap<>(HudElementId.class);
    private static final int CLICK_CAPACITY = 128;
    private static final long CLICK_WINDOW_NANOS = 1_000_000_000L;
    private static final long CLICK_FLASH_NANOS = 180_000_000L;
    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private static final String[] ARMOR_LABELS = {"H", "C", "L", "B"};
    private static final String[] DIRECTIONS = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};
    private static final long[] LEFT_CLICKS = new long[CLICK_CAPACITY];
    private static final long[] RIGHT_CLICKS = new long[CLICK_CAPACITY];
    private static int leftWrite, rightWrite, leftCount, rightCount;
    private static long lastLeftClickNanos, lastRightClickNanos;
    private static int cachedLeftCps, cachedRightCps;
    private static float lastMouseYaw, lastMousePitch;
    private static boolean hasLastMouseLook;
    private static float trackerOffsetX, trackerOffsetY;
    private static long lastFrameNanos;
    private static long lastEditorPreviewNanos;
    private static long lastTextUpdateNanos;
    private static String cachedFpsLine = "FPS  --";
    private static String cachedFrameTimeLine = "FRAME TIME  -- ms";
    private static final float[] FRAME_TIME_SAMPLES = new float[48];
    private static int frameTimeWriteIndex;
    private static int frameTimeSampleCount;
    private static float smoothedFrameTimeMs = 16.67f;
    private static String cachedCoordinatesLine = "XYZ  --";
    private static String cachedPingLine = "PING  --";
    private static String cachedWorldTimeLine = "TIME  --:--";
    private static String cachedBiomeLine = "BIOME  --";
    private static String cachedCpsLine = "LMB  0 CPS     RMB  0 CPS";
    private static String cachedDirectionLine = "DIR  --";
    private static String cachedArmorLine = "ARMOR  --";
    private static String cachedHealthLine = "HEALTH  --";
    private static String cachedHungerLine = "HUNGER  --";
    private static String cachedMemoryLine = "MEMORY  --";
    private static String cachedDayLine = "DAY  --";
    private static String cachedDimensionLine = "DIMENSION  --";
    private static String cachedLightLine = "LIGHT  --";
    private static String cachedWeatherLine = "WEATHER  --";
    private static String cachedSpeedLine = "SPEED  --";
    private static String cachedPitchLine = "PITCH  --";
    private static String cachedNetherCoordinatesLine = "NETHER  --";
    private static String cachedRealClockLine = "CLOCK  --:--";
    private static String cachedPlaytimeLine = "PLAYTIME  --";
    private static String cachedServerAddressLine = "SERVER  --";
    private static String cachedPotionEffectsLine = "EFFECTS  NONE";
    private static String cachedInventoryStatusLine = "INVENTORY  --";
    private static String cachedSprintStatusLine = "SPRINT  --";
    private static String cachedSneakStatusLine = "SNEAK  --";
    private static String cachedCompassLine = "COMPASS  --";
    private static String cachedTotemCounterLine = "TOTEMS  0";
    private static String cachedItemCounterLine = "ITEM  --";
    private static String cachedSaturationLine = "SATURATION  --";
    private static String cachedBlockInfoLine = "BLOCK  --";
    private static long playSessionStartNanos;

    static {
        for (HudElementId id : HudElementId.values()) VISIBILITY.put(id, 0.0f);
    }

    private ApexHud() {}

    public static void register() {
        HudElementRegistry.addLast(
                Identifier.fromNamespaceAndPath("apex", "visual_hud"),
                ApexHud::render
        );
    }

    /** Called by the mouse input mixin; menu clicks are deliberately excluded. */
    public static void recordMouseClick(int button) {
        Minecraft client = Minecraft.getInstance();
        if (!VisualSettings.hudEnabled || client.player == null
                || client.screen != null || client.isPaused()) return;
        long now = System.nanoTime();
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            LEFT_CLICKS[leftWrite] = now;
            leftWrite = (leftWrite + 1) % CLICK_CAPACITY;
            leftCount = Math.min(CLICK_CAPACITY, leftCount + 1);
            lastLeftClickNanos = now;
        } else if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            RIGHT_CLICKS[rightWrite] = now;
            rightWrite = (rightWrite + 1) % CLICK_CAPACITY;
            rightCount = Math.min(CLICK_CAPACITY, rightCount + 1);
            lastRightClickNanos = now;
        }
    }

    /** Camera-turn deltas keep the tracker responsive while Minecraft has the cursor locked. */
    public static void recordMouseLook(float yaw, float pitch) {
        Minecraft client = Minecraft.getInstance();
        if (!VisualSettings.hudEnabled
                || !(VisualSettings.hudElement(HudElementId.INPUT_HUD).enabled
                    && VisualSettings.inputHudShowMouseSensor)
                || client.player == null || client.screen != null || client.isPaused()
                || !client.mouseHandler.isMouseGrabbed()) {
            hasLastMouseLook = false;
            return;
        }
        if (!hasLastMouseLook) {
            lastMouseYaw = yaw;
            lastMousePitch = pitch;
            hasLastMouseLook = true;
            return;
        }

        float yawDelta = yaw - lastMouseYaw;
        // Handle the +/-180 degree seam without turning a small look movement into a full spin.
        if (yawDelta > 180.0f) yawDelta -= 360.0f;
        else if (yawDelta < -180.0f) yawDelta += 360.0f;
        float pitchDelta = pitch - lastMousePitch;
        lastMouseYaw = yaw;
        lastMousePitch = pitch;
        if (Math.abs(yawDelta) > 90.0f || Math.abs(pitchDelta) > 90.0f) return;

        float sensitivity = VisualSettings.mouseTrackerSensitivity;
        trackerOffsetX = VisualSettings.clamp(trackerOffsetX + yawDelta * sensitivity * 2.8f, -32.0f, 32.0f);
        trackerOffsetY = VisualSettings.clamp(trackerOffsetY + pitchDelta * sensitivity * 2.8f, -7.0f, 7.0f);
    }

    private static int recentClicks(long[] samples, int write, int count, long now) {
        int recent = 0;
        for (int i = 0; i < count; i++) {
            int index = Math.floorMod(write - 1 - i, CLICK_CAPACITY);
            long age = now - samples[index];
            if (age >= 0L && age <= CLICK_WINDOW_NANOS) recent++;
            else if (age > CLICK_WINDOW_NANOS) break;
        }
        return recent;
    }

    private static void render(GuiGraphics graphics, net.minecraft.client.DeltaTracker tickCounter) {
        Minecraft client = Minecraft.getInstance();
        ApexScreenshotGallery.renderToast(graphics);
        long now = System.nanoTime();
        if (VisualSettings.viewmodelEditorActive || VisualSettings.hudEditorActive
                || client.player == null) {
            resetVisibility();
            lastFrameNanos = now;
            return;
        }

        lastEditorPreviewNanos = 0L;
        long elapsedNanos = lastFrameNanos == 0L ? 16_666_667L
                : Math.max(0L, now - lastFrameNanos);
        float delta = Math.max(0.0f, Math.min(0.05f, elapsedNanos / 1_000_000_000.0f));
        recordFrameTimeSample(elapsedNanos);
        lastFrameNanos = now;
        boolean masterVisible = VisualSettings.hudEnabled
                && (!client.options.hideGui || VisualSettings.hudEditorActive);
        if (masterVisible) updateTelemetry(client, now);

        float phase = now / 5_000_000_000.0f;
        float trackerDecay = (float) Math.exp(-delta * 3.2f);
        trackerOffsetX *= trackerDecay;
        trackerOffsetY *= trackerDecay;
        for (HudElementId id : HudElementId.values()) {
            if (isLegacyInputElement(id)) { VISIBILITY.put(id, 0.0f); continue; }
            HudElementSettings settings = VisualSettings.hudElement(id);
            if (VisualSettings.combineMouseButtonsWithKeystrokes
                    && (id == HudElementId.LMB || id == HudElementId.RMB)) {
                VISIBILITY.put(id, 0.0f);
                continue;
            }
            boolean targetVisible = masterVisible && settings.enabled;
            boolean animate = settings.fade && VisualSettings.hudFade
                    && VisualSettings.animationsEnabled && !VisualSettings.reducedMotion
                    && !VisualSettings.lightweightUi;
            float value = VISIBILITY.getOrDefault(id, 0.0f);
            if (!animate) {
                value = targetVisible ? 1.0f : 0.0f;
            } else {
                float duration = targetVisible ? 0.22f : 0.28f;
                float step = delta / duration;
                value = targetVisible ? Math.min(1.0f, value + step) : Math.max(0.0f, value - step);
            }
            VISIBILITY.put(id, value);
            if (value > 0.005f) drawHudElement(graphics, client, id, settings, value, phase, false);
        }
    }

    private static void resetVisibility() {
        for (HudElementId id : HudElementId.values()) VISIBILITY.put(id, 0.0f);
    }

    private static void recordFrameTimeSample(long elapsedNanos) {
        // The 250 ms cap prevents a paused/debugger frame from flattening the chart.
        float sample = Math.max(0.1f, Math.min(250.0f, elapsedNanos / 1_000_000.0f));
        smoothedFrameTimeMs += (sample - smoothedFrameTimeMs) * 0.18f;
        FRAME_TIME_SAMPLES[frameTimeWriteIndex] = sample;
        frameTimeWriteIndex = (frameTimeWriteIndex + 1) % FRAME_TIME_SAMPLES.length;
        frameTimeSampleCount = Math.min(FRAME_TIME_SAMPLES.length, frameTimeSampleCount + 1);
    }

    private static void updateTelemetry(Minecraft client, long now) {
        updateTelemetry(client, now, null);
    }

    private static void updateTelemetry(Minecraft client, long now, HudElementId selectedForPreview) {
        if (now - lastTextUpdateNanos < 100_000_000L && lastTextUpdateNanos != 0L) return;

        if (needsTelemetry(HudElementId.FPS, selectedForPreview)) {
            cachedFpsLine = "FPS  " + client.getFps();
        }
        if (needsTelemetry(HudElementId.FRAME_TIME, selectedForPreview)) {
            cachedFrameTimeLine = String.format(java.util.Locale.ROOT,
                    "FRAME TIME  %.1f ms", smoothedFrameTimeMs);
        }
        if (needsTelemetry(HudElementId.COORDINATES, selectedForPreview)) {
            cachedCoordinatesLine = "XYZ  " + formatCoordinate(client.player.getX())
                    + "  /  " + formatCoordinate(client.player.getY())
                    + "  /  " + formatCoordinate(client.player.getZ());
        }
        if (needsTelemetry(HudElementId.PING, selectedForPreview)) {
            var connection = client.getConnection();
            var playerInfo = connection == null ? null
                    : connection.getPlayerInfo(client.player.getUUID());
            cachedPingLine = playerInfo == null ? "PING  --"
                    : "PING  " + playerInfo.getLatency() + " ms";
        }

        if (client.level != null && needsTelemetry(HudElementId.WORLD_TIME, selectedForPreview)) {
            long ticks = Math.floorMod(client.level.getDayTime(), 24_000L);
            int hours = (int) ((ticks / 1_000L + 6L) % 24L);
            int minutes = (int) ((ticks % 1_000L) * 60L / 1_000L);
            cachedWorldTimeLine = "TIME  " + twoDigits(hours) + ":" + twoDigits(minutes);
        } else if (client.level == null && needsTelemetry(HudElementId.WORLD_TIME, selectedForPreview)) {
            cachedWorldTimeLine = "TIME  --:--";
        }

        if (client.level != null && needsTelemetry(HudElementId.BIOME, selectedForPreview)) {
            String registeredName = client.level.getBiome(client.player.blockPosition()).getRegisteredName();
            int separator = registeredName.indexOf(':');
            String biomeName = separator >= 0 ? registeredName.substring(separator + 1) : registeredName;
            cachedBiomeLine = "BIOME  " + biomeName.replace('_', ' ').toUpperCase(java.util.Locale.ROOT);
        } else if (client.level == null && needsTelemetry(HudElementId.BIOME, selectedForPreview)) {
            cachedBiomeLine = "BIOME  --";
        }

        if (needsTelemetry(HudElementId.CPS, selectedForPreview)) {
            cachedLeftCps = recentClicks(LEFT_CLICKS, leftWrite, leftCount, now);
            cachedRightCps = recentClicks(RIGHT_CLICKS, rightWrite, rightCount, now);
            cachedCpsLine = "LMB  " + cachedLeftCps + " CPS     RMB  " + cachedRightCps + " CPS";
        }

        if (needsTelemetry(HudElementId.DIRECTION, selectedForPreview)) {
            float yaw = client.player.getYRot();
            int directionIndex = Math.floorMod(Math.round(yaw / 45.0f), 8);
            int degrees = Math.floorMod(Math.round(yaw), 360);
            cachedDirectionLine = "DIR  " + DIRECTIONS[directionIndex] + "  ·  " + degrees + "°";
        }

        if (needsTelemetry(HudElementId.ARMOR_STATUS, selectedForPreview)) {
            cachedArmorLine = "ARMOR  " + armorPercent(client.player.getItemBySlot(EquipmentSlot.HEAD))
                    + "  " + armorPercent(client.player.getItemBySlot(EquipmentSlot.CHEST))
                    + "  " + armorPercent(client.player.getItemBySlot(EquipmentSlot.LEGS))
                    + "  " + armorPercent(client.player.getItemBySlot(EquipmentSlot.FEET));
        }
        if (needsTelemetry(HudElementId.HEALTH, selectedForPreview)) {
            float health = Math.max(0.0f, client.player.getHealth());
            float maxHealth = Math.max(1.0f, client.player.getMaxHealth());
            cachedHealthLine = String.format(java.util.Locale.ROOT, "HEALTH  %.1f / %.1f",
                    health, maxHealth);
        }
        if (needsTelemetry(HudElementId.HUNGER, selectedForPreview)) {
            var food = client.player.getFoodData();
            cachedHungerLine = "HUNGER  " + food.getFoodLevel()
                    + "  ·  SAT " + String.format(java.util.Locale.ROOT, "%.1f", food.getSaturationLevel());
        }
        if (needsTelemetry(HudElementId.MEMORY_USAGE, selectedForPreview)) {
            Runtime runtime = Runtime.getRuntime();
            long used = runtime.totalMemory() - runtime.freeMemory();
            long maximum = runtime.maxMemory();
            cachedMemoryLine = "MEMORY  " + formatMemory(used) + " / " + formatMemory(maximum)
                    + "  (" + Math.round(used * 100.0 / Math.max(1L, maximum)) + "%)";
        }
        if (needsTelemetry(HudElementId.DAY_COUNTER, selectedForPreview)) {
            cachedDayLine = client.level == null ? "DAY  --"
                    : "DAY  " + (Math.max(0L, client.level.getDayTime()) / 24_000L + 1L);
        }
        if (needsTelemetry(HudElementId.DIMENSION, selectedForPreview)) {
            if (client.level == null) {
                cachedDimensionLine = "DIMENSION  --";
            } else {
                String dimensionId = client.level.dimension().toString();
                int separator = dimensionId.lastIndexOf('/');
                if (separator >= 0) dimensionId = dimensionId.substring(separator + 1);
                dimensionId = dimensionId.replace("]", "").trim().replace('_', ' ')
                        .toUpperCase(java.util.Locale.ROOT);
                cachedDimensionLine = "DIMENSION  " + dimensionId;
            }
        }
        if (needsTelemetry(HudElementId.LIGHT_LEVEL, selectedForPreview)) {
            cachedLightLine = client.level == null ? "LIGHT  --"
                    : "LIGHT  " + client.level.getBrightness(LightLayer.BLOCK, client.player.blockPosition());
        }
        if (needsTelemetry(HudElementId.WEATHER, selectedForPreview)) {
            cachedWeatherLine = client.level == null ? "WEATHER  --"
                    : client.level.isThundering() ? "WEATHER  THUNDER"
                    : client.level.isRaining() ? "WEATHER  RAIN" : "WEATHER  CLEAR";
        }
        if (needsTelemetry(HudElementId.SPEED, selectedForPreview)) {
            var velocity = client.player.getDeltaMovement();
            double horizontal = Math.sqrt(velocity.x * velocity.x + velocity.z * velocity.z) * 20.0;
            cachedSpeedLine = String.format(java.util.Locale.ROOT, "SPEED  %.2f m/s", horizontal);
        }
        if (needsTelemetry(HudElementId.PITCH, selectedForPreview)) {
            cachedPitchLine = String.format(java.util.Locale.ROOT, "PITCH  %.1f°", client.player.getXRot());
        }
        if (needsTelemetry(HudElementId.NETHER_COORDINATES, selectedForPreview)) {
            if (client.level == null) {
                cachedNetherCoordinatesLine = "NETHER  --";
            } else if (client.level.dimension() == Level.OVERWORLD) {
                cachedNetherCoordinatesLine = "NETHER  "
                        + Math.floor(client.player.getX() / 8.0) + "  /  "
                        + Math.floor(client.player.getY()) + "  /  "
                        + Math.floor(client.player.getZ() / 8.0);
            } else if (client.level.dimension() == Level.NETHER) {
                cachedNetherCoordinatesLine = "OVERWORLD  "
                        + Math.floor(client.player.getX() * 8.0) + "  /  "
                        + Math.floor(client.player.getY()) + "  /  "
                        + Math.floor(client.player.getZ() * 8.0);
            } else {
                cachedNetherCoordinatesLine = "NETHER  N/A";
            }
        }
        if (needsTelemetry(HudElementId.REAL_CLOCK, selectedForPreview)) {
            cachedRealClockLine = "CLOCK  " + LocalTime.now()
                    .format(DateTimeFormatter.ofPattern("HH:mm:ss", java.util.Locale.ROOT));
        }
        if (needsTelemetry(HudElementId.PLAYTIME, selectedForPreview)) {
            if (client.level == null || client.player == null) {
                playSessionStartNanos = 0L;
                cachedPlaytimeLine = "PLAYTIME  --";
            } else {
                if (playSessionStartNanos == 0L) playSessionStartNanos = now;
                long totalSeconds = Math.max(0L, (now - playSessionStartNanos) / 1_000_000_000L);
                long hours = totalSeconds / 3600L;
                long minutes = (totalSeconds / 60L) % 60L;
                long seconds = totalSeconds % 60L;
                cachedPlaytimeLine = hours > 0
                        ? String.format(java.util.Locale.ROOT, "PLAYTIME  %d:%02d:%02d", hours, minutes, seconds)
                        : String.format(java.util.Locale.ROOT, "PLAYTIME  %02d:%02d", minutes, seconds);
            }
        }
        if (needsTelemetry(HudElementId.SERVER_ADDRESS, selectedForPreview)) {
            var server = client.getCurrentServer();
            if (server != null && server.ip != null && !server.ip.isBlank()) {
                cachedServerAddressLine = "SERVER  " + server.ip;
            } else {
                cachedServerAddressLine = client.player == null ? "SERVER  --" : "SERVER  SINGLEPLAYER";
            }
        }
        if (needsTelemetry(HudElementId.POTION_EFFECTS, selectedForPreview)) {
            var effects = client.player.getActiveEffects();
            if (effects.isEmpty()) {
                cachedPotionEffectsLine = "EFFECTS  NONE";
            } else {
                StringBuilder summary = new StringBuilder("EFFECTS  ");
                int shown = 0;
                for (MobEffectInstance effect : effects) {
                    if (shown >= 2) break;
                    if (shown > 0) summary.append("  ·  ");
                    summary.append(effect.getEffect().value().getDisplayName().getString());
                    summary.append(' ');
                    int seconds = Math.max(0, effect.getDuration() / 20);
                    summary.append(seconds / 60).append(':').append(twoDigits(seconds % 60));
                    shown++;
                }
                if (effects.size() > shown) summary.append("  +").append(effects.size() - shown);
                cachedPotionEffectsLine = summary.toString();
            }
        }
        if (needsTelemetry(HudElementId.TOTEM_COUNTER, selectedForPreview)) {
            var inventory = client.player.getInventory();
            int total = 0;
            int limit = Math.min(36, inventory.getContainerSize());
            for (int slot = 0; slot < limit; slot++) {
                ItemStack stack = inventory.getItem(slot);
                if (stack.is(Items.TOTEM_OF_UNDYING)) total += stack.getCount();
            }
            ItemStack offhand = client.player.getOffhandItem();
            if (offhand.is(Items.TOTEM_OF_UNDYING)) total += offhand.getCount();
            cachedTotemCounterLine = "TOTEMS  " + total;
        }

        if (needsTelemetry(HudElementId.ITEM_COUNTER, selectedForPreview)) {
            ItemStack held = client.player.getMainHandItem();
            if (held.isEmpty()) {
                cachedItemCounterLine = "ITEM  --";
            } else {
                var inventory = client.player.getInventory();
                int total = 0;
                int limit = Math.min(36, inventory.getContainerSize());
                for (int slot = 0; slot < limit; slot++) {
                    ItemStack stack = inventory.getItem(slot);
                    if (!stack.isEmpty() && stack.is(held.getItem())) total += stack.getCount();
                }
                ItemStack offhand = client.player.getOffhandItem();
                if (!offhand.isEmpty() && offhand.is(held.getItem())) total += offhand.getCount();
                String itemName = held.getHoverName().getString().toUpperCase(java.util.Locale.ROOT);
                cachedItemCounterLine = itemName + "  × " + total;
            }
        }

        if (needsTelemetry(HudElementId.SATURATION, selectedForPreview)) {
            var food = client.player.getFoodData();
            cachedSaturationLine = String.format(java.util.Locale.ROOT,
                    "SATURATION  %.1f / 20  ·  FOOD %d / 20",
                    food.getSaturationLevel(), food.getFoodLevel());
        }

        if (needsTelemetry(HudElementId.BLOCK_INFO, selectedForPreview)) {
            if (client.level != null && client.hitResult instanceof BlockHitResult blockHit
                    && blockHit.getType() == HitResult.Type.BLOCK) {
                var pos = blockHit.getBlockPos();
                var state = client.level.getBlockState(pos);
                String blockName = state.getBlock().getName().getString()
                        .toUpperCase(java.util.Locale.ROOT);
                cachedBlockInfoLine = "BLOCK  " + blockName + "  ·  "
                        + pos.getX() + " " + pos.getY() + " " + pos.getZ();
            } else {
                cachedBlockInfoLine = "BLOCK  --";
            }
        }

        if (needsTelemetry(HudElementId.INVENTORY_STATUS, selectedForPreview)) {
            var inventory = client.player.getInventory();
            boolean hasFreeSlot = false;
            int limit = Math.min(36, inventory.getContainerSize());
            for (int slot = 0; slot < limit; slot++) {
                if (inventory.getItem(slot).isEmpty()) {
                    hasFreeSlot = true;
                    break;
                }
            }
            cachedInventoryStatusLine = hasFreeSlot ? "INVENTORY  SPACE AVAILABLE" : "INVENTORY  FULL";
        }
        if (needsTelemetry(HudElementId.SPRINT_STATUS, selectedForPreview)) {
            cachedSprintStatusLine = client.player.isSprinting() ? "SPRINT  ON" : "SPRINT  OFF";
        }
        if (needsTelemetry(HudElementId.SNEAK_STATUS, selectedForPreview)) {
            cachedSneakStatusLine = client.player.isShiftKeyDown() ? "SNEAK  ON" : "SNEAK  OFF";
        }
        if (needsTelemetry(HudElementId.COMPASS, selectedForPreview)) {
            float yaw = client.player.getYRot();
            int bearing = Math.floorMod(Math.round(180.0f + yaw), 360);
            cachedCompassLine = "COMPASS  " + direction(yaw) + "  ·  " + bearing + "°";
        }
        lastTextUpdateNanos = now;
    }

    private static boolean needsTelemetry(HudElementId id, HudElementId selectedForPreview) {
        return id == selectedForPreview || VisualSettings.hudElement(id).enabled
                || (id == HudElementId.CPS && VisualSettings.hudElement(HudElementId.INPUT_HUD).enabled
                    && VisualSettings.inputHudShowCps);
    }

    private static String armorPercent(ItemStack stack) {
        if (stack.isEmpty()) return "--";
        if (!stack.isDamageableItem() || stack.getMaxDamage() <= 0) return "100%";
        int remaining = Math.max(0, stack.getMaxDamage() - stack.getDamageValue());
        return Math.round(remaining * 100.0f / stack.getMaxDamage()) + "%";
    }

    public static int getLeftCps() { return cachedLeftCps; }
    public static int getRightCps() { return cachedRightCps; }

    public static String textFor(HudElementId id) {
        return switch (id) {
            case FPS -> cachedFpsLine;
            case FRAME_TIME -> cachedFrameTimeLine;
            case COORDINATES -> cachedCoordinatesLine;
            case PING -> cachedPingLine;
            case WORLD_TIME -> cachedWorldTimeLine;
            case BIOME -> cachedBiomeLine;
            case CPS -> cachedCpsLine;
            case KEYSTROKES -> "KEYSTROKES";
            case LMB -> "LMB";
            case RMB -> "RMB";
            case MOUSE_TRACKER -> "";
            case INPUT_HUD -> "INPUT HUD";
            case ATTACK_COOLDOWN -> "ATTACK COOLDOWN";
            case DIRECTION -> cachedDirectionLine;
            case ARMOR_STATUS -> cachedArmorLine;
            case HEALTH -> cachedHealthLine;
            case HUNGER -> cachedHungerLine;
            case MEMORY_USAGE -> cachedMemoryLine;
            case DAY_COUNTER -> cachedDayLine;
            case DIMENSION -> cachedDimensionLine;
            case LIGHT_LEVEL -> cachedLightLine;
            case WEATHER -> cachedWeatherLine;
            case SPEED -> cachedSpeedLine;
            case PITCH -> cachedPitchLine;
            case NETHER_COORDINATES -> cachedNetherCoordinatesLine;
            case REAL_CLOCK -> cachedRealClockLine;
            case PLAYTIME -> cachedPlaytimeLine;
            case SERVER_ADDRESS -> cachedServerAddressLine;
            case POTION_EFFECTS -> cachedPotionEffectsLine;
            case INVENTORY_STATUS -> cachedInventoryStatusLine;
            case SPRINT_STATUS -> cachedSprintStatusLine;
            case SNEAK_STATUS -> cachedSneakStatusLine;
            case COMPASS -> cachedCompassLine;
            case INVENTORY_DISPLAY -> "INVENTORY";
            case TOTEM_COUNTER -> cachedTotemCounterLine;
            case ITEM_COUNTER -> cachedItemCounterLine;
            case SATURATION -> cachedSaturationLine;
            case BLOCK_INFO -> cachedBlockInfoLine;
        };
    }

    /** Exact bounds shared by live drawing, editor selection, and direct-drag hit-testing. */
    public static HudBounds getBounds(Minecraft client, HudElementId id) {
        if (client == null || client.player == null) return null;
        HudElementSettings settings = VisualSettings.hudElement(id);
        float scale = VisualSettings.clamp(settings.scale, 0.5f, 2.5f);
        int width;
        int height;
        if (id == HudElementId.INPUT_HUD) {
            InputHudLayout layout = inputHudLayout();
            if (layout.width() <= 0 || layout.height() <= 0) return null;
            width = layout.width();
            height = layout.height();
        } else if (id == HudElementId.MOUSE_TRACKER) {
            width = 76;
            height = 24;
        } else if (id == HudElementId.COMPASS) {
            width = 136;
            height = 42;
        } else if (id == HudElementId.INVENTORY_DISPLAY) {
            width = 166;
            height = 76;
        } else if (id == HudElementId.KEYSTROKES) {
            width = 104;
            height = 90;
        } else if (id == HudElementId.LMB || id == HudElementId.RMB) {
            width = 36;
            height = 16;
        } else if (id == HudElementId.CPS) {
            width = 60;
            height = 13;
        } else if (id == HudElementId.ATTACK_COOLDOWN) {
            width = 78;
            height = 17;
        } else if (id == HudElementId.ARMOR_STATUS) {
            width = 132;
            height = 31;
        } else if (id == HudElementId.FRAME_TIME) {
            width = 168;
            height = 52;
        } else if (id == HudElementId.POTION_EFFECTS) {
            java.util.List<MobEffectInstance> effects = visiblePotionEffects(client);
            int longest = client.font.width("NO ACTIVE EFFECTS");
            for (MobEffectInstance effect : effects) longest = Math.max(longest, client.font.width(potionEffectTitle(effect)));
            int maxWidth = Math.max(72, client.getWindow().getGuiScaledWidth() - 24);
            width = Math.max(72, Math.min(maxWidth, longest + 34));
            height = Math.max(18, Math.max(1, effects.size()) * POTION_ROW_HEIGHT);
        } else {
            String line = visibleText(client, id, settings);
            if (line.isEmpty()) return null;
            boolean hasPanel = settings.backgroundEnabled;
            int paddingX = hasPanel ? 6 : 4;
            int paddingY = hasPanel ? 3 : 0;
            width = Math.max(1, client.font.width(line) + paddingX * 2
                    + (hasPanel ? 2 : 2));
            height = Math.max(1, client.font.lineHeight + paddingY * 2
                    + (hasPanel ? 2 : 2));
        }

        int screenWidth = client.getWindow().getGuiScaledWidth();
        int screenHeight = client.getWindow().getGuiScaledHeight();
        int renderWidth = Math.max(1, (int) Math.ceil(width * scale));
        int renderHeight = Math.max(1, (int) Math.ceil(height * scale));
        int maxLeft = Math.max(0, screenWidth - renderWidth);
        int maxTop = Math.max(0, screenHeight - renderHeight);
        boolean trackerAutoCentered = id == HudElementId.MOUSE_TRACKER
                && !settings.anchorSettingsConfigured && (settings.x < 0 || settings.y < 0);
        int desiredLeft;
        int desiredTop;
        if (!settings.anchorSettingsConfigured) {
            // Compatibility path for old configurations that stored absolute coordinates.
            desiredLeft = trackerAutoCentered ? (screenWidth - renderWidth) / 2
                    : switch (settings.alignment) {
                        case 1 -> settings.x - renderWidth / 2;
                        case 2 -> settings.x - renderWidth;
                        default -> settings.x;
                    };
            desiredTop = trackerAutoCentered ? (screenHeight - renderHeight) / 2 : settings.y;
        } else {
            HudAnchorMode horizontal = HudAnchorLayout.resolved(
                    settings.horizontalAnchor, settings.resolvedHorizontalAnchor);
            HudAnchorMode vertical = HudAnchorLayout.resolved(
                    settings.verticalAnchor, settings.resolvedVerticalAnchor);
            desiredLeft = (int) Math.round(HudAnchorLayout.position(
                    settings.x, horizontal, renderWidth, screenWidth));
            desiredTop = (int) Math.round(HudAnchorLayout.position(
                    settings.y, vertical, renderHeight, screenHeight));
            if (trackerAutoCentered && settings.horizontalAnchor == HudAnchorMode.AUTO
                    && settings.verticalAnchor == HudAnchorMode.AUTO) {
                desiredLeft = (screenWidth - renderWidth) / 2;
                desiredTop = (screenHeight - renderHeight) / 2;
            }
        }
        int left = Math.max(0, Math.min(desiredLeft, maxLeft));
        int top = Math.max(0, Math.min(desiredTop, maxTop));
        HudAnchorMode resolvedX = settings.anchorSettingsConfigured
                ? HudAnchorLayout.resolved(settings.horizontalAnchor, settings.resolvedHorizontalAnchor)
                : switch (settings.alignment) {
                    case 1 -> HudAnchorMode.CENTER;
                    case 2 -> HudAnchorMode.END;
                    default -> HudAnchorMode.START;
                };
        int anchorX = switch (resolvedX) {
            case CENTER -> left + renderWidth / 2;
            case END -> left + renderWidth;
            default -> left;
        };
        return new HudBounds(left, top, width, height, renderWidth, renderHeight, anchorX, top);
    }

    private static String visibleText(Minecraft client, HudElementId id, HudElementSettings settings) {
        String line = textFor(id);
        float scale = VisualSettings.clamp(settings.scale, 0.5f, 2.5f);
        int padding = settings.backgroundEnabled ? 18 : 2;
        int availableWidth = Math.max(1,
                (int) Math.floor(client.getWindow().getGuiScaledWidth() / (double) Math.max(0.5f, scale)) - padding);
        if (client.font.width(line) > availableWidth) line = client.font.plainSubstrByWidth(line, availableWidth);
        return line;
    }

    /** Draw the real widgets at their configured screen coordinates while the editor is open. */
    public static void renderEditorPreview(GuiGraphics graphics, HudElementId selected) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return;
        long now = System.nanoTime();
        if (lastEditorPreviewNanos != 0L) {
            recordFrameTimeSample(Math.max(0L, now - lastEditorPreviewNanos));
        }
        lastEditorPreviewNanos = now;
        updateTelemetry(client, now, selected);
        float phase = now / 5_000_000_000.0f;
        for (HudElementId id : HudElementId.values()) {
            if (isLegacyInputElement(id)) continue;
            if (VisualSettings.combineMouseButtonsWithKeystrokes
                    && (id == HudElementId.LMB || id == HudElementId.RMB)) continue;
            HudElementSettings settings = VisualSettings.hudElement(id);
            // Editor preview reflects each module's own switch independently from
            // the global in-game HUD visibility toggle.
            boolean enabledInGame = settings.enabled;
            if (!enabledInGame && id != selected) continue;
            drawHudElement(graphics, client, id, settings, 1.0f, phase, true);
        }
    }

    private static void drawHudElement(GuiGraphics graphics, Minecraft client, HudElementId id,
                                       HudElementSettings settings, float visibility, float phase,
                                       boolean editorPreview) {
        HudBounds bounds = getBounds(client, id);
        if (bounds == null) return;

        float scale = VisualSettings.clamp(settings.scale, 0.5f, 2.5f);
        float previewOpacity = editorPreview ? Math.max(settings.opacity, 0.62f) : settings.opacity;
        float previewBackgroundOpacity = editorPreview
                ? Math.max(settings.backgroundOpacity, 0.42f) : settings.backgroundOpacity;
        float textVisibility = visibility * previewOpacity;
        float backgroundVisibility = visibility * previewBackgroundOpacity;
        int textAlpha = Math.round(textVisibility * 255.0f);
        boolean showBackground = settings.backgroundEnabled
                && (!VisualSettings.neonHudEnabled || VisualSettings.neonHudBackgrounds);
        int paddingX = showBackground ? 6 : 4;
        int paddingY = showBackground ? 4 : 0;

        int baseColor;
        if (!settings.useThemeColor) {
            baseColor = settings.textColor;
        } else if (settings.dynamicColor
                || (VisualSettings.neonHudEnabled && VisualSettings.neonHudDynamic)) {
            baseColor = blend(VisualSettings.accentColor, VisualSettings.secondaryColor,
                    0.5f + 0.5f * (float) Math.sin(phase + id.ordinal() * 0.65f));
        } else {
            baseColor = VisualSettings.accentColor;
        }

        graphics.pose().pushMatrix();
        graphics.pose().translate(bounds.x(), bounds.y());
        graphics.pose().scale(scale, scale);

        if (showBackground && backgroundVisibility > 0.005f) {
            com.apex.client.gui.ApexEditorComponents.drawFrostedOverlay(
                    graphics, 0, 0, bounds.width(), bounds.height(),
                    backgroundVisibility, baseColor);
        }
        if (id == HudElementId.INPUT_HUD) {
            drawInputHud(graphics, client, textAlpha, showBackground);
        } else if (id == HudElementId.MOUSE_TRACKER) {
            drawMouseTracker(graphics, baseColor, textAlpha, showBackground);
        } else if (id == HudElementId.COMPASS) {
            drawCompass(graphics, client, baseColor, textAlpha, showBackground);
        } else if (id == HudElementId.INVENTORY_DISPLAY) {
            drawInventoryDisplay(graphics, client, textAlpha, showBackground);
        } else if (id == HudElementId.LMB || id == HudElementId.RMB) {
            drawMouseButtonWidget(graphics, client, id, baseColor, textAlpha, showBackground);
        } else if (id == HudElementId.CPS) {
            drawCpsWidget(graphics, client, baseColor, textAlpha, showBackground);
        } else if (id == HudElementId.KEYSTROKES) {
            drawKeystrokes(graphics, client, baseColor, textAlpha, showBackground);
        } else if (id == HudElementId.ATTACK_COOLDOWN) {
            drawAttackCooldown(graphics, client, baseColor, textAlpha, showBackground);
        } else if (id == HudElementId.ARMOR_STATUS) {
            drawArmorBars(graphics, client, baseColor, textAlpha, showBackground);
        } else if (id == HudElementId.POTION_EFFECTS) {
            drawPotionEffectsWidget(graphics, client, textAlpha, Math.max(1, bounds.width() - 28));
        } else if (id == HudElementId.FRAME_TIME) {
            drawFrameTimeGraph(graphics, client, baseColor, textAlpha);
        } else {
            String line = visibleText(client, id, settings);
            if (textAlpha > 0) {
                int shadowAlpha = Math.round(textVisibility * 145.0f);
                if (VisualSettings.neonHudEnabled && VisualSettings.neonHudGlow > 0.001f) {
                    int glowAlpha = Math.round(textAlpha * VisualSettings.neonHudGlow * 0.22f);
                    int glow = withAlpha(baseColor, glowAlpha);
                    graphics.drawString(client.font, line, paddingX - 1, paddingY, glow, false);
                    graphics.drawString(client.font, line, paddingX + 1, paddingY, glow, false);
                    graphics.drawString(client.font, line, paddingX, paddingY - 1, glow, false);
                    graphics.drawString(client.font, line, paddingX, paddingY + 1, glow, false);
                }
                graphics.drawString(client.font, line, paddingX + 1, paddingY + 1,
                        withAlpha(0xFF000000, shadowAlpha), false);
                graphics.drawString(client.font, line, paddingX, paddingY,
                        withAlpha(baseColor, textAlpha), false);
            }
        }
        graphics.pose().popMatrix();
    }

    private record InputHudLayout(int width, int height, int movementY, int movementHeight,
                                  int mouseY, int mouseCount, int mouseWidth,
                                  int cpsY, boolean standaloneCps, int spaceY) {}

    private static InputHudLayout inputHudLayout() {
        int y = 0, width = 0;
        int movementY = -1, movementHeight = 0;
        boolean hasTop = VisualSettings.inputHudShowW;
        boolean hasBottom = VisualSettings.inputHudShowA || VisualSettings.inputHudShowS || VisualSettings.inputHudShowD;
        if (hasTop || hasBottom) {
            movementY = y;
            movementHeight = hasTop && hasBottom ? 64 : 30;
            width = 104;
            y += movementHeight;
        }
        int mouseCount = (VisualSettings.inputHudShowLmb ? 1 : 0)
                + (VisualSettings.inputHudShowMouseSensor ? 1 : 0)
                + (VisualSettings.inputHudShowRmb ? 1 : 0);
        int mouseWidth = mouseCount == 0 ? 0 : mouseCount * 32 + (mouseCount - 1) * 4;
        int mouseY = -1;
        if (mouseCount > 0) {
            if (y > 0) y += 4;
            mouseY = y;
            width = Math.max(width, mouseWidth);
            y += 30;
        }
        boolean standaloneCps = VisualSettings.inputHudShowCps
                && !VisualSettings.inputHudShowLmb && !VisualSettings.inputHudShowRmb;
        int cpsY = -1;
        if (standaloneCps) {
            if (y > 0) y += 4;
            cpsY = y;
            width = Math.max(width, 104);
            y += 16;
        }
        int spaceY = -1;
        if (VisualSettings.inputHudShowSpace) {
            if (y > 0) y += 4;
            spaceY = y;
            width = Math.max(width, 104);
            y += 22;
        }
        return new InputHudLayout(width, y, movementY, movementHeight, mouseY,
                mouseCount, mouseWidth, cpsY, standaloneCps, spaceY);
    }

    public static boolean isLegacyInputElement(HudElementId id) {
        return id == HudElementId.KEYSTROKES || id == HudElementId.MOUSE_TRACKER
                || id == HudElementId.CPS || id == HudElementId.LMB || id == HudElementId.RMB;
    }

    private static void drawInputHud(GuiGraphics g, Minecraft client, int alpha, boolean showBackground) {
        InputHudLayout layout = inputHudLayout();
        if (layout.width() <= 0 || layout.height() <= 0) return;
        int idle = withAlpha(VisualSettings.inputHudIdleColor, alpha);
        if (layout.movementY() >= 0) {
            int center = (layout.width() - 104) / 2;
            if (VisualSettings.inputHudShowW) {
                drawInputKey(g, client, keyLabel(client.options.keyUp), center + 36, layout.movementY(), 32, 30,
                        client.options.keyUp.isDown(), idle, VisualSettings.inputHudWShape, alpha, showBackground);
            }
            int count = (VisualSettings.inputHudShowA ? 1 : 0) + (VisualSettings.inputHudShowS ? 1 : 0)
                    + (VisualSettings.inputHudShowD ? 1 : 0);
            if (count > 0) {
                int rowWidth = count * 32 + (count - 1) * 4;
                int x = (layout.width() - rowWidth) / 2;
                int rowY = layout.movementY() + (VisualSettings.inputHudShowW ? 34 : 0);
                if (VisualSettings.inputHudShowA) {
                    drawInputKey(g, client, keyLabel(client.options.keyLeft), x, rowY, 32, 30,
                            client.options.keyLeft.isDown(), idle, VisualSettings.inputHudAShape, alpha, showBackground); x += 36;
                }
                if (VisualSettings.inputHudShowS) {
                    drawInputKey(g, client, keyLabel(client.options.keyDown), x, rowY, 32, 30,
                            client.options.keyDown.isDown(), idle, VisualSettings.inputHudSShape, alpha, showBackground); x += 36;
                }
                if (VisualSettings.inputHudShowD) {
                    drawInputKey(g, client, keyLabel(client.options.keyRight), x, rowY, 32, 30,
                            client.options.keyRight.isDown(), idle, VisualSettings.inputHudDShape, alpha, showBackground);
                }
            }
        }
        if (layout.mouseCount() > 0) {
            int x = (layout.width() - layout.mouseWidth()) / 2;
            if (VisualSettings.inputHudShowLmb) {
                drawInputMouseButton(g, client, true, x, layout.mouseY(), alpha, showBackground); x += 36;
            }
            if (VisualSettings.inputHudShowMouseSensor) {
                drawInputMouseSensor(g, x, layout.mouseY(), idle, alpha, showBackground); x += 36;
            }
            if (VisualSettings.inputHudShowRmb) {
                drawInputMouseButton(g, client, false, x, layout.mouseY(), alpha, showBackground);
            }
        }
        if (layout.standaloneCps()) {
            long now = System.nanoTime();
            boolean leftActive = now - lastLeftClickNanos <= CLICK_FLASH_NANOS;
            boolean rightActive = now - lastRightClickNanos <= CLICK_FLASH_NANOS;
            String cps = cachedLeftCps + "  ·  " + cachedRightCps;
            int tw = client.font.width(cps);
            int x = (layout.width() - 104) / 2;
            if (showBackground) drawStyledSurface(g, x, layout.cpsY(), 104, 16,
                    VisualSettings.inputHudCpsShape, idle, idle, 6);
            int c = leftActive || rightActive ? VisualSettings.inputHudPressedColor : 0xFFE8F0E8;
            g.drawString(client.font, cps, x + Math.max(2, (104 - tw) / 2), layout.cpsY() + 4,
                    withAlpha(c, alpha), false);
        }
        if (layout.spaceY() >= 0) {
            int x = (layout.width() - 104) / 2;
            drawInputKey(g, client, keyLabel(client.options.keyJump), x, layout.spaceY(), 104, 22,
                    client.options.keyJump.isDown(), idle, VisualSettings.inputHudSpaceShape, alpha, showBackground);
        }
    }

    private static void drawInputKey(GuiGraphics g, Minecraft client, String label, int x, int y,
                                     int w, int h, boolean down, int idle, int shape, int alpha, boolean showBackground) {
        int fill = withAlpha(down ? VisualSettings.inputHudPressedColor : VisualSettings.inputHudIdleColor, alpha);
        int rim = withAlpha(blend(down ? VisualSettings.inputHudPressedColor : VisualSettings.inputHudIdleColor,
                0xFFFFFFFF, down ? 0.24f : 0.16f), alpha);
        if (showBackground) drawStyledSurface(g, x, y, w, h, shape, fill, rim, 9);
        String shown = client.font.width(label) > w - 6 ? client.font.plainSubstrByWidth(label, w - 6) : label;
        int textColor = down ? (showBackground ? 0xFF092014 : VisualSettings.inputHudPressedColor) : 0xFFF2F5F2;
        g.drawString(client.font, shown, x + Math.max(2, (w - client.font.width(shown)) / 2),
                y + Math.max(2, (h - client.font.lineHeight) / 2), withAlpha(textColor, alpha), false);
    }

    private static void drawInputMouseButton(GuiGraphics g, Minecraft client, boolean left,
                                             int x, int y, int alpha, boolean showBackground) {
        long last = left ? lastLeftClickNanos : lastRightClickNanos;
        boolean down = (left ? client.mouseHandler.isLeftPressed() : client.mouseHandler.isRightPressed())
                || System.nanoTime() - last <= CLICK_FLASH_NANOS;
        int fill = withAlpha(down ? VisualSettings.inputHudPressedColor : VisualSettings.inputHudIdleColor, alpha);
        int rim = withAlpha(blend(down ? VisualSettings.inputHudPressedColor : VisualSettings.inputHudIdleColor,
                0xFFFFFFFF, 0.16f), alpha);
        if (showBackground) drawStyledSurface(g, x, y, 32, 30,
                left ? VisualSettings.inputHudLmbShape : VisualSettings.inputHudRmbShape,
                fill, rim, 9);
        String label = left ? "LMB" : "RMB";
        int textColor = down ? (showBackground ? 0xFF092014 : VisualSettings.inputHudPressedColor) : 0xFFF2F5F2;
        if (VisualSettings.inputHudShowCps) {
            int cps = left ? cachedLeftCps : cachedRightCps;
            String count = Integer.toString(cps);
            g.drawString(client.font, label, x + Math.max(1, (32 - client.font.width(label)) / 2), y + 4,
                    withAlpha(textColor, alpha), false);
            String shortCount = client.font.width(count) > 30 ? client.font.plainSubstrByWidth(count, 30) : count;
            g.drawString(client.font, shortCount, x + Math.max(1, (32 - client.font.width(shortCount)) / 2), y + 17,
                    withAlpha(down ? textColor : 0xFFD6DFD7, alpha), false);
        } else {
            g.drawString(client.font, label, x + Math.max(1, (32 - client.font.width(label)) / 2), y + 10,
                    withAlpha(textColor, alpha), false);
        }
    }

    private static void drawInputMouseSensor(GuiGraphics g, int x, int y, int idle, int alpha, boolean showBackground) {
        int rim = withAlpha(blend(VisualSettings.inputHudIdleColor, 0xFFFFFFFF, 0.16f), alpha);
        if (showBackground) drawStyledSurface(g, x, y, 32, 30, VisualSettings.inputHudMouseSensorShape,
                idle, rim, 9);
        int centerX = x + 16, centerY = y + 15;
        int dotX = centerX + Math.round(trackerOffsetX * 0.30f);
        int dotY = centerY + Math.round(trackerOffsetY * 0.85f);
        g.fill(centerX - 8, centerY, centerX + 9, centerY + 1,
                withAlpha(0xFFE8F0E8, Math.round(alpha * 0.16f)));
        g.fill(centerX, centerY - 7, centerX + 1, centerY + 8,
                withAlpha(0xFFE8F0E8, Math.round(alpha * 0.16f)));
        boolean clickPulse = System.nanoTime() - Math.max(lastLeftClickNanos, lastRightClickNanos) <= CLICK_FLASH_NANOS;
        int dotColor = clickPulse ? VisualSettings.inputHudPressedColor : 0xFFE8F0E8;
        int halo = withAlpha(dotColor, Math.round(alpha * (clickPulse ? 0.55f : 0.28f)));
        drawStyledSurface(g, dotX - 4, dotY - 4, 8, 8,
                VisualSettings.inputHudMouseDotShape, withAlpha(dotColor, alpha), halo, 4);
    }

    /**
     * Draws a component with a selectable silhouette.
     * 0 keeps the original APEX shape, 1 is sharp square, 2 soft square,
     * 3 capsule, and 4 is an unfilled outline.
     */
    private static void drawStyledSurface(GuiGraphics g, int x, int y, int width, int height,
                                          int style, int fill, int border, int classicRadius) {
        if (style == 4) {
            g.fill(x, y, x + width, y + 1, border);
            g.fill(x, y + height - 1, x + width, y + height, border);
            g.fill(x, y + 1, x + 1, y + height - 1, border);
            g.fill(x + width - 1, y + 1, x + width, y + height - 1, border);
            return;
        }
        int radius = switch (style) {
            case 1 -> 0;
            case 2 -> Math.min(8, Math.max(1, height / 3));
            case 3 -> Math.min(width, height) / 2;
            default -> classicRadius;
        };
        if (radius <= 0) g.fill(x, y, x + width, y + height, border);
        else com.apex.client.gui.ApexEditorComponents.drawRounded(
                g, x, y, x + width, y + height, radius, border);
        if (width <= 2 || height <= 2) return;
        int innerRadius = Math.max(0, radius - 1);
        if (innerRadius <= 0) g.fill(x + 1, y + 1, x + width - 1, y + height - 1, fill);
        else com.apex.client.gui.ApexEditorComponents.drawRounded(
                g, x + 1, y + 1, x + width - 1, y + height - 1, innerRadius, fill);
    }

    private static final int POTION_ROW_HEIGHT = 35;

    private static java.util.List<MobEffectInstance> visiblePotionEffects(Minecraft client) {
        if (client == null || client.player == null) return java.util.List.of();
        return client.player.getActiveEffects().stream()
                .filter(MobEffectInstance::showIcon)
                .filter(effect -> effect.isInfiniteDuration() || effect.getDuration() > 0)
                .toList();
    }

    private static String potionEffectTitle(MobEffectInstance effect) {
        String name = effect.getEffect().value().getDisplayName().getString();
        int level = effect.getAmplifier() + 1;
        return level <= 1 ? name : name + " " + romanPotionLevel(level);
    }

    private static String romanPotionLevel(int level) {
        return switch (level) {
            case 1 -> "I"; case 2 -> "II"; case 3 -> "III"; case 4 -> "IV"; case 5 -> "V";
            case 6 -> "VI"; case 7 -> "VII"; case 8 -> "VIII"; case 9 -> "IX"; case 10 -> "X";
            default -> Integer.toString(level);
        };
    }

    private static String potionDuration(MobEffectInstance effect) {
        if (effect.isInfiniteDuration()) return "∞";
        int totalSeconds = Math.max(0, effect.getDuration() / 20);
        int hours = totalSeconds / 3600;
        int minutes = (totalSeconds / 60) % 60;
        int seconds = totalSeconds % 60;
        return hours > 0
                ? String.format(java.util.Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
                : String.format(java.util.Locale.ROOT, "%d:%02d", minutes, seconds);
    }

    /** Draw one live effect per vertical row: icon, name/amplifier, then remaining time. */
    private static void drawPotionEffectsWidget(GuiGraphics g, Minecraft client, int alpha, int maxTextWidth) {
        java.util.List<MobEffectInstance> effects = visiblePotionEffects(client);
        if (effects.isEmpty()) {
            g.drawString(client.font, "NO ACTIVE EFFECTS", 0, 3, withAlpha(0xFFD7DEE8, alpha), true);
            return;
        }
        int y = 0;
        for (MobEffectInstance effect : effects) {
            Identifier sprite = Gui.getMobEffectSprite(effect.getEffect());
            g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, 0, y + 1, 18, 18);
            String title = client.font.plainSubstrByWidth(potionEffectTitle(effect), maxTextWidth);
            g.drawString(client.font, title, 25, y + 1, withAlpha(0xFFFFFFFF, alpha), true);
            g.drawString(client.font, potionDuration(effect), 25, y + 13,
                    withAlpha(0xFFD7DEE8, alpha), true);
            y += POTION_ROW_HEIGHT;
        }
    }

    private static void drawInventoryDisplay(GuiGraphics g, Minecraft client, int alpha, boolean showBackground) {
        if (client.player == null) return;
        var inventory = client.player.getInventory();
        int gap = 1;
        int slot = 17;
        for (int index = 0; index < 36; index++) {
            int column = index % 9;
            int row = index / 9;
            int x = column * slot;
            int y = row * slot;
            if (showBackground) com.apex.client.gui.ApexEditorComponents.drawRounded(g, x, y,
                    x + 16, y + 16, 2, withAlpha(0xFF172433, Math.round(alpha * 0.46f)));
            ItemStack stack = inventory.getItem(index);
            if (stack.isEmpty()) continue;
            g.renderItem(stack, x, y);
            if (stack.getCount() > 1) {
                String count = Integer.toString(stack.getCount());
                int tx = x + 16 - client.font.width(count);
                g.drawString(client.font, count, tx, y + 9,
                        withAlpha(0xFFFFFFFF, alpha), true);
            }
        }
    }

    private static void drawCompass(GuiGraphics g, Minecraft client, int color, int alpha, boolean showBackground) {
        if (client.player == null) return;

        // Minecraft yaw 0 faces south; positive yaw turns toward west.
        // Convert it to a conventional compass bearing: north 0, east 90, south 180, west 270.
        float headingDegrees = normalizeCompassHeading(client.player.getYRot());
        int heading = Math.floorMod(Math.round(headingDegrees), 360);
        String[] labels = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
        String headingLabel = labels[Math.floorMod(Math.round(headingDegrees / 45.0f), 8)];

        final int center = 68;
        final int baseline = 27;
        final float pixelsPerDegree = 0.50f;

        // A wider, properly bounded instrument panel: quiet double border,
        // a slim accent rail, and a recessed scale that remains legible in-game.
        if (showBackground) {
            int frame = withAlpha(0xFFD5DFEC, Math.round(alpha * 0.24f));
            int surface = withAlpha(0xFF0B1422, Math.round(alpha * 0.90f));
            int inner = withAlpha(0xFF101D2D, Math.round(alpha * 0.92f));
            com.apex.client.gui.ApexEditorComponents.drawRounded(
                    g, 1, 1, 135, 41, 9, frame);
            com.apex.client.gui.ApexEditorComponents.drawRounded(
                    g, 2, 2, 134, 40, 8, surface);
            com.apex.client.gui.ApexEditorComponents.drawRounded(
                    g, 4, 4, 132, 29, 6, inner);
            g.fill(12, 4, 124, 5, withAlpha(color, Math.round(alpha * 0.48f)));
            g.fill(12, 28, 124, 29, withAlpha(0xFF71839A, Math.round(alpha * 0.22f)));
        }

        // The heading stays fixed while the world bearings glide beneath it.
        // Five-degree marks create a smooth scale without cluttering the strip.
        for (int tick = 0; tick < 72; tick++) {
            float bearing = tick * 5.0f;
            float relativeDegrees = signedCompassDifference(bearing - headingDegrees);
            if (Math.abs(relativeDegrees) > 112.5f) continue;

            int x = center + Math.round(relativeDegrees * pixelsPerDegree);
            boolean major = tick % 9 == 0;
            boolean medium = tick % 3 == 0;
            boolean nearPointer = Math.abs(relativeDegrees) <= 22.5f;
            int yTop = major ? 18 : medium ? 21 : 24;
            int tickHeight = major ? 9 : medium ? 6 : 3;
            int tickColor = withAlpha(
                    major && nearPointer ? color : major ? 0xFFEAF1FA : 0xFF91A2B8,
                    Math.round(alpha * (major ? 0.94f : medium ? 0.62f : 0.32f)));
            g.fill(x, yTop, x + (major ? 2 : 1), yTop + tickHeight, tickColor);

            if (major) {
                String label = labels[tick / 9];
                int labelX = x - client.font.width(label) / 2;
                int labelColor = nearPointer ? color : 0xFFEAF0F8;
                g.drawString(client.font, label, labelX, 7,
                        withAlpha(labelColor, Math.round(alpha * 0.96f)), false);
            }
        }

        // A small, fixed centre dot is easier to read than the previous arrow marker.
        int dotShadow = withAlpha(0xFF030912, Math.round(alpha * 0.94f));
        int dotColor = withAlpha(color, alpha);
        com.apex.client.gui.ApexEditorComponents.drawRounded(
                g, center - 4, 15, center + 4, 23, 4, dotShadow);
        com.apex.client.gui.ApexEditorComponents.drawRounded(
                g, center - 3, 16, center + 3, 22, 3, dotColor);

        // Compact readout keeps the exact bearing and coarse direction readable.
        if (showBackground) {
            com.apex.client.gui.ApexEditorComponents.drawRounded(
                    g, center - 23, 31, center + 23, 40, 4,
                    withAlpha(color, Math.round(alpha * 0.15f)));
        }
        String degrees = String.format(java.util.Locale.ROOT, "%03d°", heading);
        int degreesX = center - client.font.width(degrees) / 2;
        g.drawString(client.font, degrees, degreesX, 32,
                withAlpha(0xFFF4F7FC, alpha), false);
        String directionText = headingLabel;
        int directionX = 126 - client.font.width(directionText);
        g.drawString(client.font, directionText, directionX, 32,
                withAlpha(color, alpha), false);
    }

    /** Compact frame-pacing graph. Samples are recorded only on the HUD render thread. */
    private static void drawFrameTimeGraph(GuiGraphics g, Minecraft client, int accent, int alpha) {
        String label = "FRAME TIME";
        String value = String.format(java.util.Locale.ROOT, "%.1f ms", smoothedFrameTimeMs);
        g.drawString(client.font, label, 7, 4,
                withAlpha(0xFFEAF1FA, alpha), false);
        int valueX = 161 - client.font.width(value);
        g.drawString(client.font, value, valueX, 4,
                withAlpha(accent, alpha), false);

        final int left = 8;
        final int top = 22;
        final int bottom = 47;
        final int barWidth = 2;
        final int barStride = 3;
        final int graphHeight = bottom - top;
        final float graphMaximumMs = 50.0f;
        g.fill(left, bottom, left + FRAME_TIME_SAMPLES.length * barStride - 1,
                bottom + 1, withAlpha(0xFF9BAEC5, Math.round(alpha * 0.32f)));
        int targetY = bottom - Math.round((16.67f / graphMaximumMs) * graphHeight);
        g.fill(left, targetY, left + FRAME_TIME_SAMPLES.length * barStride - 1,
                targetY + 1, withAlpha(0xFFEAF1FA, Math.round(alpha * 0.24f)));

        int first = Math.floorMod(frameTimeWriteIndex - frameTimeSampleCount,
                FRAME_TIME_SAMPLES.length);
        for (int i = 0; i < frameTimeSampleCount; i++) {
            float sample = FRAME_TIME_SAMPLES[(first + i) % FRAME_TIME_SAMPLES.length];
            int barHeight = Math.max(1, Math.min(graphHeight,
                    Math.round((sample / graphMaximumMs) * graphHeight)));
            int barColor = sample <= 16.67f ? accent
                    : sample <= 33.33f ? blend(accent, 0xFFFFC76B, 0.55f)
                    : blend(accent, 0xFFFF6262, 0.78f);
            int x = left + i * barStride;
            g.fill(x, bottom - barHeight, x + barWidth, bottom,
                    withAlpha(barColor, alpha));
        }
    }

    private static float normalizeCompassHeading(float playerYaw) {
        float heading = (180.0f + playerYaw) % 360.0f;
        return heading < 0.0f ? heading + 360.0f : heading;
    }

    private static float signedCompassDifference(float difference) {
        float wrapped = difference % 360.0f;
        if (wrapped >= 180.0f) wrapped -= 360.0f;
        else if (wrapped < -180.0f) wrapped += 360.0f;
        return wrapped;
    }

    private static void drawCpsWidget(GuiGraphics g, Minecraft client, int color, int alpha, boolean showBackground) {
        long now = System.nanoTime();
        boolean leftActive = now - lastLeftClickNanos <= CLICK_FLASH_NANOS;
        boolean rightActive = now - lastRightClickNanos <= CLICK_FLASH_NANOS;
        drawCpsChip(g, client, "L", cachedLeftCps, 2, leftActive, color, alpha, showBackground);
        drawCpsChip(g, client, "R", cachedRightCps, 32, rightActive, color, alpha, showBackground);
    }

    private static void drawCpsChip(GuiGraphics g, Minecraft client, String label, int cps,
                                    int x, boolean active, int color, int alpha, boolean showBackground) {
        int fill = active ? withAlpha(color, Math.round(alpha * 0.78f))
                : withAlpha(0xFF172433, Math.round(alpha * 0.66f));
        if (showBackground) com.apex.client.gui.ApexEditorComponents.drawRounded(g, x, 1, x + 26, 12, 3, fill);
        int textColor = active ? withAlpha(0xFFFFFFFF, alpha)
                : withAlpha(0xFFE0EAF4, Math.round(alpha * 0.86f));
        String value = label + cps;
        int textX = x + Math.max(1, (26 - client.font.width(value)) / 2);
        g.drawString(client.font, value, textX, 2, textColor, false);
    }

    private static void drawKeystrokes(GuiGraphics g, Minecraft client, int themeColor, int alpha, boolean showBackground) {
        // Compact WASD + space layout matching the requested five-key reference.
        int pressedColor = VisualSettings.keystrokesUseThemeColor
                ? themeColor : VisualSettings.keystrokesPressedColor;
        int idleColor = VisualSettings.keystrokesIdleColor;

        drawKeystrokeKey(g, client, keyLabel(client.options.keyUp),
                36, 0, 32, 30, client.options.keyUp.isDown(), idleColor, pressedColor, alpha, showBackground);
        drawKeystrokeKey(g, client, keyLabel(client.options.keyLeft),
                0, 34, 32, 30, client.options.keyLeft.isDown(), idleColor, pressedColor, alpha, showBackground);
        drawKeystrokeKey(g, client, keyLabel(client.options.keyDown),
                36, 34, 32, 30, client.options.keyDown.isDown(), idleColor, pressedColor, alpha, showBackground);
        drawKeystrokeKey(g, client, keyLabel(client.options.keyRight),
                72, 34, 32, 30, client.options.keyRight.isDown(), idleColor, pressedColor, alpha, showBackground);
        drawKeystrokeKey(g, client, "SPACE",
                0, 68, 104, 22, client.options.keyJump.isDown(), idleColor, pressedColor, alpha, showBackground);
    }

    private static void drawKeystrokeKey(GuiGraphics g, Minecraft client, String label,
                                          int x, int y, int width, int height, boolean pressed,
                                          int idleColor, int pressedColor, int alpha, boolean showBackground) {
        int fill = pressed ? pressedColor : idleColor;
        int border = pressed ? blend(pressedColor, 0xFFFFFFFF, 0.22f) : 0xFF9AA4B2;
        if (showBackground) {
            com.apex.client.gui.ApexEditorComponents.drawRounded(g, x, y,
                    x + width, y + height, 5, withAlpha(border, Math.round(alpha * 0.82f)));
            com.apex.client.gui.ApexEditorComponents.drawRounded(g, x + 1, y + 1,
                    x + width - 1, y + height - 1, 4, withAlpha(fill, alpha));
        }

        int textWidth = client.font.width(label);
        int textX = x + Math.max(2, (width - textWidth) / 2);
        int textY = y + Math.max(1, (height - client.font.lineHeight) / 2);
        g.drawString(client.font, label, textX, textY,
                withAlpha(showBackground ? 0xFFFFFFFF : (pressed ? pressedColor : 0xFFE0EAF4), alpha), true);
    }

    private static String keyLabel(KeyMapping mapping) {
        if (mapping.isUnbound()) return "UNBND";
        String label = mapping.getTranslatedKeyMessage().getString()
                .toUpperCase(java.util.Locale.ROOT).trim();
        label = label.replace("LEFT CONTROL", "LCTRL").replace("RIGHT CONTROL", "RCTRL")
                .replace("LEFT SHIFT", "LSHFT").replace("RIGHT SHIFT", "RSHFT")
                .replace("LEFT ALT", "LALT").replace("RIGHT ALT", "RALT")
                .replace("BUTTON ", "M");
        return label.length() > 5 ? label.substring(0, 5) : label;
    }

    private static void drawKey(GuiGraphics g, Minecraft client, String label,
                                int x, int y, int width, int height, boolean down,
                                int activeColor, int alpha, boolean showBackground) {
        int fill = down ? withAlpha(activeColor, Math.round(alpha * 0.88f))
                : withAlpha(0xFF172433, Math.round(alpha * 0.70f));
        int rim = down ? withAlpha(activeColor, Math.round(alpha * 0.95f))
                : withAlpha(0xFF8495A8, Math.round(alpha * 0.30f));
        if (showBackground) {
            com.apex.client.gui.ApexEditorComponents.drawRounded(g, x, y, x + width, y + height, 3, fill);
            com.apex.client.gui.ApexEditorComponents.drawRounded(g, x, y, x + width, y + 2, 3, rim);
            if (down) g.fill(x + 4, y + 2, x + Math.max(5, width - 4), y + 3,
                    withAlpha(0xFFFFFFFF, Math.round(alpha * 0.25f)));
        }
        int text = showBackground && down ? withAlpha(0xFFFFFFFF, alpha)
                : withAlpha(down ? activeColor : 0xFFE0EAF4, down ? alpha : Math.round(alpha * 0.84f));
        int maxChars = Math.max(1, (width - 4) / 6);
        String visible = label.length() > maxChars ? label.substring(0, maxChars) : label;
        int labelWidth = client.font.width(visible);
        g.drawString(client.font, visible, x + Math.max(1, (width - labelWidth) / 2),
                y + Math.max(2, (height - client.font.lineHeight) / 2), text, false);
    }

    private static void drawMouseButtonWidget(GuiGraphics g, Minecraft client,
                                               HudElementId id, int color, int alpha, boolean showBackground) {
        boolean left = id == HudElementId.LMB;
        boolean down = left ? client.mouseHandler.isLeftPressed() : client.mouseHandler.isRightPressed();
        long lastClick = left ? lastLeftClickNanos : lastRightClickNanos;
        boolean flash = System.nanoTime() - lastClick <= CLICK_FLASH_NANOS;
        drawKey(g, client, left ? "LMB" : "RMB", 1, 1, 34, 14,
                down || flash, color, alpha, showBackground);
    }

    private static void drawMouseTracker(GuiGraphics g, int color, int alpha, boolean showBackground) {
        long lastClick = Math.max(lastLeftClickNanos, lastRightClickNanos);
        boolean clickPulse = System.nanoTime() - lastClick <= CLICK_FLASH_NANOS;
        int centerX = 38;
        int centerY = 12;

        // A visible bounded tracking field with a stable centre reference.
        int fieldBorder = withAlpha(0xFF9AA9BC, Math.round(alpha * 0.34f));
        int fieldFill = withAlpha(0xFF111B29, Math.round(alpha * 0.30f));
        if (showBackground) {
            com.apex.client.gui.ApexEditorComponents.drawRounded(g, 1, 1, 75, 23, 8, fieldBorder);
            com.apex.client.gui.ApexEditorComponents.drawRounded(g, 2, 2, 74, 22, 7, fieldFill);
        }
        int guide = withAlpha(color, Math.round(alpha * 0.28f));
        g.fill(10, centerY, 66, centerY + 1, guide);
        g.fill(centerX, 5, centerX + 1, 19, guide);
        com.apex.client.gui.ApexEditorComponents.drawRounded(g,
                centerX - 3, centerY - 3, centerX + 3, centerY + 3, 3,
                withAlpha(color, Math.round(alpha * 0.22f)));

        int x = Math.round(centerX + trackerOffsetX);
        int y = Math.round(centerY + trackerOffsetY);
        int halo = withAlpha(color, Math.round(alpha * (clickPulse ? 0.60f : 0.26f)));
        int core = withAlpha(clickPulse ? 0xFFFFFFFF : color, alpha);
        com.apex.client.gui.ApexEditorComponents.drawRounded(g, x - 5, y - 5, x + 5, y + 5, 5, halo);
        com.apex.client.gui.ApexEditorComponents.drawRounded(g, x - 2, y - 2, x + 2, y + 2, 2, core);
    }

    private static void drawAttackCooldown(GuiGraphics g, Minecraft client, int color, int alpha, boolean showBackground) {
        float progress = Math.max(0.0f, Math.min(1.0f, client.player.getAttackStrengthScale(0.0f)));
        int percent = Math.round(progress * 100.0f);
        String value = "ATK " + percent + "%";
        g.drawString(client.font, value, 2, 0, withAlpha(color, alpha), false);
        if (showBackground) com.apex.client.gui.ApexEditorComponents.drawRounded(g, 2, 10, 76, 15, 2,
                withAlpha(0xFF172433, Math.round(alpha * 0.65f)));
        int fill = Math.round(74 * progress);
        if (fill > 0) com.apex.client.gui.ApexEditorComponents.drawRounded(g, 2, 10,
                2 + fill, 15, 2, withAlpha(color, alpha));
    }

    private static void drawArmorBars(GuiGraphics g, Minecraft client, int color, int alpha, boolean showBackground) {
        g.drawString(client.font, "ARMOR DURABILITY", 2, 1, withAlpha(0xFFFFFFFF, alpha), false);
        for (int i = 0; i < ARMOR_SLOTS.length; i++) {
            ItemStack stack = client.player.getItemBySlot(ARMOR_SLOTS[i]);
            float remaining = stack.isEmpty() || !stack.isDamageableItem() || stack.getMaxDamage() <= 0
                    ? (stack.isEmpty() ? 0.0f : 1.0f)
                    : Math.max(0.0f, 1.0f - stack.getDamageValue() / (float) stack.getMaxDamage());
            int x = 2 + i * 32;
            g.drawString(client.font, ARMOR_LABELS[i], x, 14, withAlpha(0xFFFFFFFF, alpha), false);
            if (showBackground) com.apex.client.gui.ApexEditorComponents.drawRounded(g, x + 8, 17, x + 30, 23, 3,
                    withAlpha(0xFF172433, Math.round(alpha * 0.78f)));
            int fill = Math.round(22 * remaining);
            if (fill > 0) {
                int barColor = remaining > 0.5f ? color : remaining > 0.2f
                        ? 0xFFFFC857 : 0xFFFF6262;
                com.apex.client.gui.ApexEditorComponents.drawRounded(g, x + 8, 17,
                        x + 8 + fill, 23, 3, withAlpha(barColor, alpha));
            }
        }
    }

    public record HudBounds(int x, int y, int width, int height,
                            int renderWidth, int renderHeight,
                            int anchorX, int anchorY) {}

    private static String direction(float yaw) {
        String[] directions = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};
        return directions[Math.floorMod(Math.round(yaw / 45.0f), directions.length)];
    }

    private static String twoDigits(int value) {
        return value < 10 ? "0" + value : Integer.toString(value);
    }

    private static String formatMemory(long bytes) {
        double gib = bytes / (1024.0 * 1024.0 * 1024.0);
        return String.format(java.util.Locale.ROOT, "%.2f GiB", gib);
    }

    private static String formatCoordinate(double value) {
        long tenths = Math.round(value * 10.0);
        long whole = tenths / 10L;
        int decimal = (int) Math.abs(tenths % 10L);
        return (tenths < 0 ? "-" : "") + Math.abs(whole) + "." + decimal;
    }

    private static int blend(int from, int to, float amount) {
        float t = Math.max(0.0f, Math.min(1.0f, amount));
        int r = Math.round(((from >> 16) & 255) * (1.0f - t) + ((to >> 16) & 255) * t);
        int g = Math.round(((from >> 8) & 255) * (1.0f - t) + ((to >> 8) & 255) * t);
        int b = Math.round((from & 255) * (1.0f - t) + (to & 255) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static int withAlpha(int color, int alpha) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (color & 0x00FFFFFF);
    }
}
