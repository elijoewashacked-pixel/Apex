package com.apex.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.network.chat.Component;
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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Uses Minecraft's normal screenshot-save pipeline and mirrors the captured pixels
 * to the desktop image clipboard. The NativeImage pixels are copied before vanilla
 * transfers ownership of the original image to its asynchronous PNG writer.
 */
public final class ApexCaptureTools {
    private static final AtomicInteger PENDING_COPIES = new AtomicInteger();
    private static volatile String status = "F2  ·  Vanilla screenshot + clipboard  |  F6  ·  Apex shortcut";

    private ApexCaptureTools() {}

    public static String status() {
        return status;
    }

    public static boolean isCapturing() {
        return PENDING_COPIES.get() > 0;
    }

    /**
     * F6 and the Apex Tools button use precisely the same save path as Minecraft F2.
     * ScreenshotMixin also adds clipboard copying to the normal vanilla F2 screenshot.
     */
    public static void captureAndCopy(Minecraft client) {
        if (client == null) return;

        status = "Capturing screenshot…";
        try {
            Screenshot.grab(client.gameDirectory, client.getMainRenderTarget(), message ->
                    client.execute(() -> {
                        if (client.gui != null) {
                            client.gui.getChat().addMessage(message);
                        }
                    }));
        } catch (Throwable error) {
            status = "Screenshot failed · " + shortError(error);
            showClipboardMessage(client, "Screenshot failed: " + shortError(error));
        }
    }

    /**
     * Called from the screenshot callback wrapper before vanilla's save callback
     * receives (and later closes) the NativeImage.
     */
    public static void copyScreenshotToClipboard(NativeImage image) {
        if (image == null) return;

        final int width = image.getWidth();
        final int height = image.getHeight();
        final int[] pixels;
        try {
            // NativeImage#getPixels returns an owned ARGB copy, safe after vanilla
            // closes its NativeImage once the PNG write completes.
            pixels = image.getPixels();
        } catch (Throwable error) {
            status = "Screenshot captured · pixel copy failed (" + shortError(error) + ")";
            return;
        }

        PENDING_COPIES.incrementAndGet();
        status = "Saving + copying screenshot…";
        Util.ioPool().execute(() -> {
            try {
                BufferedImage clipboardImage =
                        new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
                clipboardImage.setRGB(0, 0, width, height, pixels, 0, width);
                copyImageToClipboard(clipboardImage);
                status = "Screenshot copied · Ctrl+V to paste";
                showClipboardMessage(Minecraft.getInstance(),
                        "Screenshot copied to clipboard. Press Ctrl+V to paste.");
            } catch (Throwable error) {
                status = "Screenshot clipboard failed · " + shortError(error);
                showClipboardMessage(Minecraft.getInstance(),
                        "Screenshot saved, but clipboard copy failed: " + shortError(error));
            } finally {
                PENDING_COPIES.decrementAndGet();
            }
        });
    }

    public static boolean openScreenshotFolder() {
        try {
            Path screenshots = FabricLoader.getInstance().getGameDir().resolve("screenshots");
            Files.createDirectories(screenshots);
            if (!java.awt.Desktop.isDesktopSupported()) return false;
            java.awt.Desktop.getDesktop().open(screenshots.toFile());
            return true;
        } catch (IOException | UnsupportedOperationException | SecurityException error) {
            status = "Screenshot folder unavailable · " + shortError(error);
            return false;
        }
    }

    private static void showClipboardMessage(Minecraft client, String message) {
        if (client == null) return;
        client.execute(() -> {
            if (client.gui != null) {
                client.gui.getChat().addMessage(Component.literal("[Apex] " + message));
            }
        });
    }

    private static void copyImageToClipboard(BufferedImage image) throws Exception {
        if (GraphicsEnvironment.isHeadless()) {
            throw new IllegalStateException("Desktop clipboard is unavailable in headless mode");
        }

        if (isWindows()) {
            copyWithWindowsClipboard(image);
        } else {
            copyWithAwtClipboard(image);
        }
    }

    /**
     * Windows' AWT clipboard bridge can fail with an unhelpful IllegalStateException
     * when the native clipboard is busy. Use the built-in Windows PowerShell + WinForms
     * clipboard API instead; it runs in its own STA process and requires no extra mod
     * or bundled native dependency.
     */
    private static void copyWithWindowsClipboard(BufferedImage image) throws Exception {
        Path temporaryPng = Files.createTempFile("apex-clipboard-", ".png");
        try {
            if (!ImageIO.write(image, "png", temporaryPng.toFile())) {
                throw new IOException("Could not encode the screenshot as PNG");
            }

            String imagePath = temporaryPng.toAbsolutePath().toString().replace("'", "''");
            String script = "$ErrorActionPreference = 'Stop'; "
                    + "Add-Type -AssemblyName System.Windows.Forms; "
                    + "Add-Type -AssemblyName System.Drawing; "
                    + "$img = [System.Drawing.Image]::FromFile('" + imagePath + "'); "
                    + "try { "
                    + "$copied = $false; "
                    + "for ($i = 0; $i -lt 8; $i++) { "
                    + "try { [System.Windows.Forms.Clipboard]::SetImage($img); "
                    + "$copied = $true; break } "
                    + "catch { if ($i -eq 7) { throw }; Start-Sleep -Milliseconds 150 } "
                    + "}; "
                    + "if (-not $copied) { throw 'Windows clipboard remained busy' } "
                    + "} finally { $img.Dispose() }";

            String powershell = windowsPowerShellExecutable();
            Process process = new ProcessBuilder(
                    powershell,
                    "-NoLogo",
                    "-NoProfile",
                    "-NonInteractive",
                    "-STA",
                    "-WindowStyle", "Hidden",
                    "-Command", script
            ).redirectErrorStream(true).start();

            if (!process.waitFor(12, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                throw new IOException("Windows clipboard helper timed out");
            }

            String output = new String(process.getInputStream().readAllBytes(),
                    StandardCharsets.UTF_8).trim();
            if (process.exitValue() != 0) {
                throw new IOException(output.isBlank()
                        ? "Windows clipboard helper failed (exit " + process.exitValue() + ")"
                        : output);
            }
        } finally {
            Files.deleteIfExists(temporaryPng);
        }
    }

    private static String windowsPowerShellExecutable() {
        String systemRoot = System.getenv("SystemRoot");
        if (systemRoot != null && !systemRoot.isBlank()) {
            Path executable = Path.of(systemRoot, "System32", "WindowsPowerShell",
                    "v1.0", "powershell.exe");
            if (Files.isRegularFile(executable)) return executable.toString();
        }
        return "powershell.exe";
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT)
                .contains("win");
    }

    private static void copyWithAwtClipboard(BufferedImage image) throws Exception {
        ImageTransferable transferable = new ImageTransferable(image);
        Throwable lastFailure = null;
        for (int attempt = 0; attempt < 6; attempt++) {
            try {
                if (EventQueue.isDispatchThread()) {
                    setClipboardContents(transferable);
                } else {
                    EventQueue.invokeAndWait(() -> setClipboardContents(transferable));
                }
                return;
            } catch (InvocationTargetException error) {
                lastFailure = error.getCause() == null ? error : error.getCause();
                if (!(lastFailure instanceof IllegalStateException) || attempt == 5) break;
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
        Throwable detail = error;
        while (detail.getCause() != null && detail.getCause() != detail) {
            detail = detail.getCause();
        }
        String name = detail.getClass().getSimpleName();
        String message = detail.getMessage();
        if (message == null || message.isBlank()) {
            return name.isBlank() ? "unknown error" : name;
        }
        String compact = message.replaceAll("\\s+", " ").trim();
        if (compact.length() > 140) compact = compact.substring(0, 137) + "...";
        return (name.isBlank() ? "error" : name) + ": " + compact;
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
