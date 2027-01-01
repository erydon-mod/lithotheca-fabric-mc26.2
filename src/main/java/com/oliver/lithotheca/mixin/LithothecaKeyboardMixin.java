package com.oliver.lithotheca.mixin;

import com.oliver.lithotheca.client.AxiomCompat;
import com.oliver.lithotheca.client.ClientRack;
import com.oliver.lithotheca.client.LithothecaClient;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import com.mojang.blaze3d.platform.InputConstants;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = KeyboardHandler.class, priority = 1100)
public abstract class LithothecaKeyboardMixin {
    @Shadow
    public void keyPress(long window, int action, net.minecraft.client.input.KeyEvent event) {
        throw new AssertionError();
    }

    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
    private void lithotheca$yieldAxiomContext(long window, int action, net.minecraft.client.input.KeyEvent event,
                                            CallbackInfo callback) {
        int key = event.key(), scancode = event.scancode(), modifiers = event.modifiers();
        Minecraft client = Minecraft.getInstance();
        if (window != client.getWindow().handle()) {
            return;
        }
        if (action == InputConstants.PRESS
            && client.gui.screen() == null && AxiomCompat.opensAxiomControls(key, scancode)
            && ClientRack.suspend(() -> {
                if (key != InputConstants.UNKNOWN.getValue() && InputConstants.isKeyDown(client.getWindow(), key)) {
                    keyPress(window, action, event);
                }
            })) {
            callback.cancel();
            return;
        }
        if (LithothecaClient.handleToggleKey(key, scancode, action, modifiers)) {
            callback.cancel();
        }
    }
}
