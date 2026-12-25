package com.apex.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;

/**
 * Screenshot browser with real image previews backed by Minecraft dynamic textures.
 * Full-resolution PNGs are read off-thread and smoothly scaled to a 640x360 preview;
 * only these small previews stay in memory and are uploaded to the GPU on the render thread.
 */
public final class ApexScreenshotGallery {
    public static final int PREVIEW_WIDTH = 640;
    public static final int PREVIEW_HEIGHT = 360;
    private static final int MAX_ENTRIES = 24;
    private static final long TOAST_DURATION_NANOS = 3_600_000_000L;
    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("MMM d · HH:mm", Locale.ROOT);

    private static final AtomicBoolean SCANNING = new AtomicBoolean();
    private static final AtomicBoolean RESCAN_REQUESTED = new AtomicBoolean();
    private static final Set<Identifier> REGISTERED_TEXTURES = new HashSet<>();
    private static volatile List<Entry> recent = List.of();
    private static volatile Entry toastEntry;
    private static volatile String pendingToastFileName;
    private static volatile long toastExpiresAtNanos;

    private ApexScreenshotGallery() {}

    public record Entry(String fileName, Path path, long modifiedMillis,
                        int width, int height, int[] previewPixels) {
        public String dateLabel() {
            return DATE_FORMAT.format(Instant.ofEpochMilli(modifiedMillis)
                    .atZone(ZoneId.systemDefault()));
        }

        public Identifier textureId() {
            String identity = fileName + ":" + modifiedMillis;
            String token = UUID.nameUUIDFromBytes(identity.getBytes(StandardCharsets.UTF_8))
                    .toString().replace("-", "");
            return Identifier.fromNamespaceAndPath("apex", "screenshots/" + token);
        }
    }

    public static List<Entry> recent() {
        return recent;
    }

    public static boolean isScanning() {
        return SCANNING.get();
    }

    public static void refresh(Minecraft client) {
        if (client == null) return;
        if (!SCANNING.compareAndSet(false, true)) {
            RESCAN_REQUESTED.set(true);
            return;
        }

        Path directory = client.gameDirectory.toPath().toAbsolutePath().normalize()
                .resolve("screenshots");
        Util.ioPool().execute(() -> {
            List<Entry> scanned = scan(directory);
            client.execute(() -> {
                synchronizeTextureCache(client, scanned);
                recent = List.copyOf(scanned);
                String requestedName = pendingToastFileName;
                Entry selected = null;
                if (requestedName != null) {
                    for (Entry entry : scanned) {
                        if (entry.fileName().equals(requestedName)) {
                            selected = entry;
                            break;
                        }
                    }
                }
                if (selected == null && !scanned.isEmpty()
                        && toastExpiresAtNanos > System.nanoTime()) {
                    selected = scanned.getFirst();
                }
                if (selected != null && toastExpiresAtNanos > System.nanoTime()) {
                    toastEntry = selected;
                }
                SCANNING.set(false);
                if (RESCAN_REQUESTED.getAndSet(false)) refresh(client);
            });
        });
    }

    private static void synchronizeTextureCache(Minecraft client, List<Entry> scanned) {
        Set<Identifier> active = new HashSet<>();
        for (Entry entry : scanned) active.add(entry.textureId());
        var iterator = REGISTERED_TEXTURES.iterator();
        while (iterator.hasNext()) {
            Identifier id = iterator.next();
            if (!active.contains(id)) {
                client.getTextureManager().release(id);
                iterator.remove();
            }
        }
    }

    public static void screenshotSaved(Minecraft client, Path file) {
        if (client == null || file == null) return;
        pendingToastFileName = file.getFileName().toString();
        toastExpiresAtNanos = System.nanoTime() + TOAST_DURATION_NANOS;
        refresh(client);
    }

    private static List<Entry> scan(Path directory) {
        if (!Files.isDirectory(directory)) return List.of();
        List<Entry> result = new ArrayList<>();
        try (Stream<Path> files = Files.list(directory)) {
            List<Path> newest = files
                    .filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".png"))
                    .sorted(Comparator.comparingLong(ApexScreenshotGallery::modifiedMillis).reversed())
                    .limit(MAX_ENTRIES)
                    .toList();

            for (Path file : newest) {
                Entry entry = readEntry(file);
                if (entry != null) result.add(entry);
            }
        } catch (IOException ignored) {
            return List.of();
        }
        return result;
    }

    private static long modifiedMillis(Path file) {
        try {
            return Files.getLastModifiedTime(file).toMillis();
        } catch (IOException ignored) {
            return 0L;
        }
    }

    private static Entry readEntry(Path file) {
        BufferedImage source = null;
        BufferedImage preview = null;
        try {
            source = ImageIO.read(file.toFile());
            if (source == null) return null;
            int width = source.getWidth();
            int height = source.getHeight();
            if (width <= 0 || height <= 0) return null;

            preview = new BufferedImage(PREVIEW_WIDTH, PREVIEW_HEIGHT, BufferedImage.TYPE_INT_ARGB);
            Graphics2D graphics = preview.createGraphics();
            try {
                graphics.setColor(new Color(7, 13, 21));
                graphics.fillRect(0, 0, PREVIEW_WIDTH, PREVIEW_HEIGHT);
                graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                        RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                graphics.setRenderingHint(RenderingHints.KEY_RENDERING,
                        RenderingHints.VALUE_RENDER_QUALITY);
                graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON);

                double scale = Math.min(PREVIEW_WIDTH / (double) width,
                        PREVIEW_HEIGHT / (double) height);
                int scaledWidth = Math.max(1, (int) Math.round(width * scale));
                int scaledHeight = Math.max(1, (int) Math.round(height * scale));
                int drawX = (PREVIEW_WIDTH - scaledWidth) / 2;
                int drawY = (PREVIEW_HEIGHT - scaledHeight) / 2;
                graphics.drawImage(source, drawX, drawY, scaledWidth, scaledHeight, null);
            } finally {
                graphics.dispose();
            }

            int[] previewPixels = preview.getRGB(0, 0, PREVIEW_WIDTH, PREVIEW_HEIGHT,
                    null, 0, PREVIEW_WIDTH);
            FileTime modified = Files.getLastModifiedTime(file);
            return new Entry(file.getFileName().toString(), file.toAbsolutePath().normalize(),
                    modified.toMillis(), width, height, previewPixels);
        } catch (IOException | RuntimeException ignored) {
            return null;
        } finally {
            if (source != null) source.flush();
            if (preview != null) preview.flush();
        }
    }

    public static boolean open(Entry entry) {
        if (entry == null) return false;
        try {
            Path directory = Minecraft.getInstance().gameDirectory.toPath()
                    .toAbsolutePath().normalize().resolve("screenshots");
            Path file = entry.path().toAbsolutePath().normalize();
            if (!directory.equals(file.getParent()) || !Files.isRegularFile(file)) return false;
            Util.getPlatform().openFile(file.toFile());
            return true;
        } catch (RuntimeException error) {
            return false;
        }
    }

    private static Identifier ensurePreviewTexture(Entry entry) {
        Identifier id = entry.textureId();
        if (REGISTERED_TEXTURES.contains(id)) return id;

        int[] pixels = entry.previewPixels();
        if (pixels == null || pixels.length != PREVIEW_WIDTH * PREVIEW_HEIGHT) return null;

        NativeImage nativeImage = new NativeImage(PREVIEW_WIDTH, PREVIEW_HEIGHT, false);
        try {
            for (int y = 0; y < PREVIEW_HEIGHT; y++) {
                for (int x = 0; x < PREVIEW_WIDTH; x++) {
                    nativeImage.setPixelABGR(x, y,
                            argbToAbgr(pixels[y * PREVIEW_WIDTH + x]));
                }
            }

            DynamicTexture texture = new DynamicTexture(
                    () -> "Apex screenshot preview", nativeImage);
            // Screenshot cards are frequently rendered below native preview size.
            // Linear sampling prevents Minecraft's default nearest-neighbour look.
            try {
                Minecraft.getInstance().getTextureManager().register(id, texture);
                REGISTERED_TEXTURES.add(id);
            } catch (RuntimeException error) {
                texture.close();
                throw error;
            }
            return id;
        } catch (RuntimeException error) {
            nativeImage.close();
            throw error;
        }
    }

    private static int argbToAbgr(int argb) {
        return (argb & 0xFF00FF00)
                | ((argb & 0x00FF0000) >>> 16)
                | ((argb & 0x000000FF) << 16);
    }

    public static void drawThumbnail(GuiGraphics graphics, Entry entry,
                                     int x, int y, int width, int height) {
        graphics.fill(x, y, x + width, y + height, 0xFF070D15);
        if (entry == null) return;

        Identifier texture;
        try {
            texture = ensurePreviewTexture(entry);
        } catch (RuntimeException error) {
            return;
        }
        if (texture == null) return;

        AbstractTexture uploadedTexture = Minecraft.getInstance().getTextureManager().getTexture(texture);
        graphics.fill(RenderPipelines.GUI_TEXTURED,
                TextureSetup.singleTexture(uploadedTexture.getTextureView(),
                        RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)),
                x, y, x + width, y + height);
    }

    /** Small capture confirmation with the actual screenshot, not an enlarged pixel grid. */
    public static void renderToast(GuiGraphics graphics) {
        Entry entry = toastEntry;
        long remaining = toastExpiresAtNanos - System.nanoTime();
        if (entry == null || remaining <= 0L) {
            if (remaining <= 0L) toastEntry = null;
            return;
        }

        Minecraft client = Minecraft.getInstance();
        Font font = client.font;
        if (font == null) return;

        int alpha = remaining < 450_000_000L
                ? Math.max(0, Math.min(230, (int) (remaining * 230L / 450_000_000L)))
                : 230;
        int x = 12;
        int y = Math.max(12, (client.getWindow().getGuiScaledHeight() - 132) / 2);
        int width = 184;
        int height = 132;
        graphics.fill(x, y, x + width, y + height, withAlpha(0xFF08111D, alpha));
        graphics.fill(x, y, x + width, y + 2, withAlpha(VisualSettings.accentColor, alpha));
        graphics.drawString(font, "SCREENSHOT SAVED", x + 8, y + 7,
                withAlpha(0xFFF4F8FF, alpha), false);
        drawThumbnail(graphics, entry, x + 8, y + 23, width - 16, 94);
        graphics.drawString(font, "Saved · " + entry.width() + "×" + entry.height(),
                x + 8, y + 120, withAlpha(0xFFB8C6D8, alpha), false);
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (Math.max(0, Math.min(255, alpha)) << 24);
    }
}