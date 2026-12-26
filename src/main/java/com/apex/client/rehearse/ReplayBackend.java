package com.apex.client.rehearse;

import net.minecraft.client.Minecraft;

import java.nio.file.Path;

/**
 * Capability contract for the separately installed Flashback recording adapter.
 * APXR remains a read-only legacy file format; it has no capture backend.
 */
public interface ReplayBackend {
    String id();

    String displayName();

    String versionText();

    boolean isAvailable();

    boolean isCompatible();

    String compatibilityReason();

    boolean start(Minecraft client);

    boolean finish();

    boolean setPaused(boolean paused);

    boolean isRecording();

    boolean isPaused();

    boolean isSaving();

    Path replayDirectory();

    boolean openReplayDirectory();

    String statusText();
}
