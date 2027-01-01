package com.oliver.lithotheca.mixin;

import com.oliver.lithotheca.client.screen.LithothecaCreativeScreenAccess;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractContainerScreen.class)
abstract class LithothecaHandledCreativeRackMixin {
    @Inject(method = "getHoveredSlot", at = @At("HEAD"), cancellable = true)
    private void lithotheca$findRackSlot(double mouseX, double mouseY, CallbackInfoReturnable<Slot> result) {
        if ((Object) this instanceof LithothecaCreativeScreenAccess access && access.lithotheca$getToolbar() != null) {
            Slot slot = access.lithotheca$getToolbar().slotAt(mouseX, mouseY);
            if (slot != null) result.setReturnValue(slot);
        }
    }

    @Inject(method = "extractSlots", at = @At("TAIL"))
    private void lithotheca$renderRack(GuiGraphicsExtractor flush, int mouseX, int mouseY, CallbackInfo info) {
        if ((Object) this instanceof LithothecaCreativeScreenAccess access && access.lithotheca$getToolbar() != null) {
            access.lithotheca$getToolbar().renderSlots(flush, mouseX, mouseY);
        }
    }
}
