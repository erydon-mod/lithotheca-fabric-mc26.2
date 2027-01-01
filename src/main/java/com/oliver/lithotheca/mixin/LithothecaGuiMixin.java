package com.oliver.lithotheca.mixin;

import com.oliver.lithotheca.client.ClientRack;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
abstract class LithothecaGuiMixin {
    @Inject(method = "setScreen", at = @At("HEAD"))
    private void lithotheca$openScreen(Screen next, CallbackInfo callback) {
        ClientRack.beforeScreenChange(next);
    }

    @Inject(method = "setScreen", at = @At("RETURN"))
    private void lithotheca$restoreScreenSelection(Screen next, CallbackInfo callback) {
        ClientRack.afterScreenChange();
    }

}
