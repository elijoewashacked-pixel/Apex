package com.apex.client;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.contents.TranslatableContents;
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
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Saves screenshots through Minecraft's normal screenshot writer.
 *
 * A successful save produces a clickable "Screenshot Taken! [Copy]" chat message.
 * The image is transferred to the operating-system clipboard only after the user
 * clicks [Copy]. The click command is intercepted locally and never sent to a server.
 */
public final class ApexCaptureTools {
    private static final AtomicInteger PENDING_COPIES = new AtomicInteger();
    private static final AtomicInteger SCREENSHOT_SEQUENCE = new AtomicInteger();
    private static final DateTimeFormatter FILE_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd_HH.mm.ss.SSS");
    private static final String COPY_COMMAND = "apexcopy";
    private static final String FILE_PATTERN =
            "Apex_\\d{4}-\\d{2}-\\d{2}_\\d{2}\\.\\d{2}\\.\\d{2}\\.\\d{3}_\\d+\\.png";
    private static volatile String status = "Ready · Take a screenshot with F2 or F6";

    private ApexCaptureTools() {}

    public static String status() {
        return status;
    }

    public static boolean isCopying() {
        return PENDING_COPIES.get() > 0;
    }

    /**
     * F2 is redirected here; Apex F6 and the Tools-page button call this same method.
     * Minecraft still captures and writes the PNG using its own Screenshot.grab API.
     */
    public static void captureAndOfferCopy(Minecraft client) {
        if (client == null) return;

        try {
            Path screenshots = FabricLoader.getInstance().getGameDir().resolve("screenshots");
            Files.createDirectories(screenshots);
            String fileName = createScreenshotFileName(screenshots);

            status = "Taking screenshot…";
            Screenshot.grab(
                    client.gameDirectory,
                    fileName,
                    client.getMainRenderTarget(),
                    1,
                    result -> {
                        boolean saved = result.getContents() instanceof TranslatableContents translated
                                && "screenshot.success".equals(translated.getKey());

                        client.execute(() -> {
                            if (client.gui == null) return;

                            if (saved) {
                                status = "Screenshot saved · click [Copy] in chat";
                                client.gui.getChat().addMessage(
                                        createScreenshotTakenMessage(client, fileName));
                            } else {
                                status = "Screenshot save failed";
                                client.gui.getChat().addMessage(
                                        Component.literal("[Apex] Screenshot could not be saved."));
                            }
                        });
                    }
            );
        } catch (Throwable error) {
            status = "Screenshot failed · " + shortError(error);
            showClipboardMessage(client, "Screenshot failed: " + shortError(error));
        }
    }

    private static String createScreenshotFileName(Path screenshots) throws IOException {
        String timestamp = FILE_TIME.format(LocalDateTime.now());
        String fileName;
        Path target;
        do {
            int sequence = SCREENSHOT_SEQUENCE.incrementAndGet();
            fileName = "Apex_" + timestamp + "_" + sequence + ".png";
            target = screenshots.resolve(fileName);
        } while (Files.exists(target));
        return fileName;
    }

    private static Component createScreenshotTakenMessage(Minecraft client, String fileName) {
        Component message = Component.literal("Screenshot Taken!")
                .withStyle(ChatFormatting.GREEN);

        // RunCommand click events require an in-game player connection. When a
        // screenshot is taken outside a world, keep the save confirmation plain.
        if (client.player == null) return message;

        Component copyButton = Component.literal(" [Copy]")
                .withStyle(style -> style
                        .withColor(ChatFormatting.AQUA)
                        .withBold(true)
                        .withUnderlined(true)
                        .withClickEvent(new ClickEvent.RunCommand(
                                COPY_COMMAND + " " + fileName))
                        .withHoverEvent(new HoverEvent.ShowText(Component.literal(
                                "Click to copy this screenshot image to your clipboard"))));
        return message.copy().append(copyButton);
    }

    /**
     * Called by ScreenshotCopyCommandMixin when the player clicks [Copy].
     * The local command is intercepted before Minecraft can send it to the server.
     */
    public static boolean handleScreenshotCopyCommand(String command) {
        if (command == null) return false;

        String normalized = command.trim();
        if (normalized.startsWith("/")) normalized = normalized.substring(1);
        if (!normalized.equals(COPY_COMMAND) && !normalized.startsWith(COPY_COMMAND + " ")) {
            return false;
        }

        String fileName = normalized.length() == COPY_COMMAND.length()
                ? "" : normalized.substring(COPY_COMMAND.length()).trim();
        if (fileName.isEmpty()) {
            showClipboardMessage(Minecraft.getInstance(),
                    "No screenshot was specified. Take another screenshot and click its [Copy] action.");
            return true;
        }

        copySavedScreenshot(fileName);
        return true;
    }

    /**
     * Reads the PNG Minecraft already saved, then copies those pixels to the OS
     * clipboard. Each chat action carries its own filename, so older [Copy] messages
     * continue to refer to their corresponding screenshots.
     */
    private static void copySavedScreenshot(String fileName) {
        if (!fileName.matches(FILE_PATTERN)) {
            status = "Clipboard copy rejected · invalid screenshot name";
            showClipboardMessage(Minecraft.getInstance(),
                    "Cannot copy screenshot: invalid screenshot reference.");
            return;
        }

        Path screenshots = FabricLoader.getInstance().getGameDir()
                .resolve("screenshots").toAbsolutePath().normalize();
        Path target = screenshots.resolve(fileName).normalize();
        if (!screenshots.equals(target.getParent())) {
            status = "Clipboard copy rejected · invalid screenshot path";
            showClipboardMessage(Minecraft.getInstance(),
                    "Cannot copy screenshot: invalid screenshot path.");
            return;
        }

        PENDING_COPIES.incrementAndGet();
        status = "Copying screenshot to clipboard…";
        Util.ioPool().execute(() -> {
            try {
                if (!Files.isRegularFile(target)) {
                    throw new IOException("Screenshot file no longer exists");
                }

                BufferedImage image = ImageIO.read(target.toFile());
                if (image == null) {
                    throw new IOException("Saved PNG could not be decoded");
                }

                copyImageToClipboard(image);
                status = "Screenshot copied · Ctrl+V to paste";
                showClipboardMessage(Minecraft.getInstance(),
                        "Screenshot copied to clipboard. Press Ctrl+V to paste.");
            } catch (Throwable error) {
                status = "Screenshot clipboard failed · " + shortError(error);
                showClipboardMessage(Minecraft.getInstance(),
                        "Screenshot could not be copied: " + shortError(error));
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
     * Uses built-in Windows PowerShell + WinForms clipboard API on a dedicated STA
     * process. No extra mod or bundled native dependency is required.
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

            Process process = new ProcessBuilder(
                    windowsPowerShellExecutable(),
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
