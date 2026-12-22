package com.apex.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Util;

import javax.imageio.ImageIO;
import java.awt.Desktop;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;

/**
 * Lightweight screenshot browser and compact in-game capture toast.
 * Thumbnails are decoded off-thread and reduced to a tiny colour grid so the
 * gallery never uploads textures or retains full-resolution screenshot images.
 */
public final class ApexScreenshotGallery {
    public static final int THUMBNAIL_WIDTH = 24;
    public static final int THUMBNAIL_HEIGHT = 14;
    private static final int MAX_ENTRIES = 24;
    private static final long TOAST_DURATION_NANOS = 3_600_000_000L;
    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("MMM d · HH:mm", Locale.ROOT);

    private static final AtomicBoolean SCANNING = new AtomicBoolean();
    private static final AtomicBoolean RESCAN_REQUESTED = new AtomicBoolean();
    private static volatile List<Entry> recent = List.of();
    private static volatile Entry toastEntry;
    private static volatile String pendingToastFileName;
    private static volatile long toastExpiresAtNanos;

    private ApexScreenshotGallery() {}

    public record Entry(String fileName, Path path, long modifiedMillis,
                        int width, int height, int[] thumbnail) {
        public String dateLabel() {
            return DATE_FORMAT.format(Instant.ofEpochMilli(modifiedMillis)
                    .atZone(ZoneId.systemDefault()));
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
        try {
            BufferedImage image = ImageIO.read(file.toFile());
            if (image == null) return null;
            int width = image.getWidth();
            int height = image.getHeight();
            if (width <= 0 || height <= 0) {
                image.flush();
                return null;
            }

            int[] thumbnail = new int[THUMBNAIL_WIDTH * THUMBNAIL_HEIGHT];
            for (int y = 0; y < THUMBNAIL_HEIGHT; y++) {
                int sourceY = Math.min(height - 1,
                        (int) ((y + 0.5) * height / THUMBNAIL_HEIGHT));
                for (int x = 0; x < THUMBNAIL_WIDTH; x++) {
                    int sourceX = Math.min(width - 1,
                            (int) ((x + 0.5) * width / THUMBNAIL_WIDTH));
                    thumbnail[y * THUMBNAIL_WIDTH + x] = image.getRGB(sourceX, sourceY);
                }
            }
            image.flush();
            FileTime modified = Files.getLastModifiedTime(file);
            return new Entry(file.getFileName().toString(), file.toAbsolutePath().normalize(),
                    modified.toMillis(), width, height, thumbnail);
        } catch (IOException | RuntimeException ignored) {
            return null;
        }
    }

    public static boolean open(Entry entry) {
        if (entry == null) return false;
        try {
            Path directory = Minecraft.getInstance().gameDirectory.toPath()
                    .toAbsolutePath().normalize().resolve("screenshots");
            Path file = entry.path().toAbsolutePath().normalize();
            if (!directory.equals(file.getParent()) || !Files.isRegularFile(file)) return false;
            if (!Desktop.isDesktopSupported()) return false;
            Desktop.getDesktop().open(file.toFile());
            return true;
        } catch (IOException | UnsupportedOperationException | SecurityException ignored) {
            return false;
        }
    }

    public static void drawThumbnail(GuiGraphics graphics, Entry entry,
                                     int x, int y, int width, int height) {
        graphics.fill(x, y, x + width, y + height, 0xFF070D15);
        if (entry == null || entry.thumbnail() == null
                || entry.thumbnail().length != THUMBNAIL_WIDTH * THUMBNAIL_HEIGHT) {
            return;
        }

        int[] pixels = entry.thumbnail();
        for (int row = 0; row < THUMBNAIL_HEIGHT; row++) {
            int y0 = y + row * height / THUMBNAIL_HEIGHT;
            int y1 = y + (row + 1) * height / THUMBNAIL_HEIGHT;
            for (int col = 0; col < THUMBNAIL_WIDTH; col++) {
                int x0 = x + col * width / THUMBNAIL_WIDTH;
                int x1 = x + (col + 1) * width / THUMBNAIL_WIDTH;
                int color = pixels[row * THUMBNAIL_WIDTH + col] | 0xFF000000;
                graphics.fill(x0, y0, Math.max(x0 + 1, x1), Math.max(y0 + 1, y1), color);
            }
        }
    }

    /** Small capture confirmation rendered at the left edge of the in-game HUD. */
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
        int y = Math.max(12, (client.getWindow().getGuiScaledHeight() - 104) / 2);
        int width = 164;
        int height = 104;
        graphics.fill(x, y, x + width, y + height, withAlpha(0xFF08111D, alpha));
        graphics.fill(x, y, x + width, y + 2, withAlpha(VisualSettings.accentColor, alpha));
        graphics.drawString(font, "SCREENSHOT SAVED", x + 8, y + 7,
                withAlpha(0xFFF4F8FF, alpha), false);
        drawThumbnail(graphics, entry, x + 8, y + 24, width - 16, 58);
        graphics.drawString(font, "Saved · " + entry.width() + "×" + entry.height(),
                x + 8, y + 87, withAlpha(0xFFB8C6D8, alpha), false);
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (Math.max(0, Math.min(255, alpha)) << 24);
    }
}
