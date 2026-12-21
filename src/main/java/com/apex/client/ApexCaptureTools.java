package com.apex.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.util.Util;

import java.awt.EventQueue;
import java.awt.GraphicsEnvironment;
import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Renderer-agnostic screenshot capture using Minecraft's active RenderTarget pipeline.
 * The resulting PNG is saved locally and copied to the desktop image clipboard where
 * the operating system exposes one.
 */
public final class ApexCaptureTools {
    private static final AtomicBoolean CAPTURE_PENDING = new AtomicBoolean(false);
    private static final DateTimeFormatter FILE_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd_HH.mm.ss.SSS");
    private static volatile String status = "F6  ·  Capture screenshot and copy it";

    private ApexCaptureTools() {}

    public static String status() {
        return status;
    }

    public static boolean isCapturing() {
        return CAPTURE_PENDING.get();
    }

    public static void captureAndCopy(Minecraft client) {
        if (client == null) return;
        if (!CAPTURE_PENDING.compareAndSet(false, true)) {
            status = "Screenshot already processing…";
            return;
        }

        status = "Capturing screenshot…";
        try {
            // No direct OpenGL/Vulkan calls: Minecraft owns framebuffer capture.
            Screenshot.takeScreenshot(client.getMainRenderTarget(), image ->
                    Util.ioPool().execute(() -> saveAndCopy(image)));
        } catch (Throwable error) {
            CAPTURE_PENDING.set(false);
            status = "Screenshot failed · " + shortError(error);
        }
    }

    public static boolean openScreenshotFolder() {
        try {
            Path screenshots = FabricLoader.getInstance().getGameDir().resolve("screenshots");
            Files.createDirectories(screenshots);
            if (!java.awt.Desktop.isDesktopSupported()) return false;
            java.awt.Desktop.getDesktop().open(screenshots.toFile());
            return true;
        } catch (IOException | UnsupportedOperationException | SecurityException error) {
            status = "Screenshot folder unavailable";
            return false;
        }
    }

    private static void saveAndCopy(NativeImage image) {
        try {
            Path screenshots = FabricLoader.getInstance().getGameDir().resolve("screenshots");
            Files.createDirectories(screenshots);

            String stamp = FILE_TIME.format(LocalDateTime.now());
            Path target = screenshots.resolve("Apex_" + stamp + ".png");
            int suffix = 1;
            while (Files.exists(target)) {
                target = screenshots.resolve("Apex_" + stamp + "_" + suffix++ + ".png");
            }

            image.writeToFile(target);
            BufferedImage clipboardImage = ImageIO.read(target.toFile());
            if (clipboardImage == null) {
                status = "Screenshot saved · clipboard image could not be decoded";
                return;
            }

            try {
                copyImageToClipboard(clipboardImage);
                status = "Saved + copied · " + target.getFileName();
            } catch (Throwable clipboardError) {
                status = "Saved · clipboard copy failed (" + shortError(clipboardError) + ")";
            }
        } catch (Throwable error) {
            status = "Screenshot save failed · " + shortError(error);
        } finally {
            try {
                image.close();
            } catch (Throwable ignored) {
                // Keep cleanup errors from leaving the capture lock set.
            }
            CAPTURE_PENDING.set(false);
        }
    }

    private static void copyImageToClipboard(BufferedImage image) throws Exception {
        if (GraphicsEnvironment.isHeadless()) {
            throw new IllegalStateException("Desktop clipboard is unavailable in headless mode");
        }

        ImageTransferable transferable = new ImageTransferable(image);
        Throwable lastFailure = null;
        for (int attempt = 0; attempt < 5; attempt++) {
            try {
                if (EventQueue.isDispatchThread()) {
                    setClipboardContents(transferable);
                } else {
                    EventQueue.invokeAndWait(() -> setClipboardContents(transferable));
                }
                return;
            } catch (InvocationTargetException error) {
                lastFailure = error.getCause() == null ? error : error.getCause();
                if (!(lastFailure instanceof IllegalStateException) || attempt == 4) break;
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
                throw error;
            }
            Thread.sleep(100L * (attempt + 1));
        }
        if (lastFailure instanceof Exception exception) throw exception;
        if (lastFailure instanceof Error error) throw error;
        throw new IllegalStateException("Could not access the desktop image clipboard", lastFailure);
    }

    private static void setClipboardContents(Transferable transferable) {
        Toolkit.getDefaultToolkit().getSystemClipboard().setContents(transferable, null);
    }

    private static String shortError(Throwable error) {
        String name = error.getClass().getSimpleName();
        return name.isBlank() ? "unknown error" : name;
    }

    private record ImageTransferable(BufferedImage image) implements Transferable {
        @Override
        public DataFlavor[] getTransferDataFlavors() {
            return new DataFlavor[]{DataFlavor.imageFlavor};
        }

        @Override
        public boolean isDataFlavorSupported(DataFlavor flavor) {
            return DataFlavor.imageFlavor.equals(flavor);
        }

        @Override
        public Object getTransferData(DataFlavor flavor)
                throws UnsupportedFlavorException, IOException {
            if (!isDataFlavorSupported(flavor)) throw new UnsupportedFlavorException(flavor);
            return image;
        }
    }
}
