package com.apex.client.rehearse;

import net.minecraft.client.Minecraft;

import java.nio.file.Path;

/**
 * Small capability contract shared by Apex's native recorder and optional
 * replay-mod adapters. An adapter is not selected unless its API is verified.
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
