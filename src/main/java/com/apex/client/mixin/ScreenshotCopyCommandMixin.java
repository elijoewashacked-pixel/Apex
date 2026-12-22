package com.apex.client.mixin;

import com.apex.client.ApexCaptureTools;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Handles Apex's screenshot-copy chat click locally. The command is intercepted
 * before ClientPacketListener can send it to the server.
 */
@Mixin(ClientPacketListener.class)
public abstract class ScreenshotCopyCommandMixin {
    @Inject(
            method = "sendUnattendedCommand",
            at = @At("HEAD"),
            cancellable = true
    )
    private void apex$handleScreenshotCopy(
            String command,
            Screen screenAfterCommand,
            CallbackInfo ci
    ) {
        if (ApexCaptureTools.handleScreenshotCopyCommand(command)) {
            ci.cancel();
        }
    }
}
