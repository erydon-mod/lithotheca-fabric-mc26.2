package com.oliver.lithotheca.mixin;

import com.oliver.lithotheca.client.screen.LithothecaCreativeScreenAccess;
import com.oliver.lithotheca.client.screen.LithothecaCreativeToolbar;
import com.oliver.lithotheca.client.ClientRack;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.ContainerInput;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(CreativeModeInventoryScreen.class)
abstract class LithothecaCreativeScreenMixin implements LithothecaCreativeScreenAccess {
    @Shadow private static CreativeModeTab selectedTab;
    @Shadow @Nullable private Slot destroyItemSlot;
    @Shadow private boolean hasClickedOutside;
    @Unique @Nullable private LithothecaCreativeToolbar lithotheca$toolbar;

    @Override
    public @Nullable LithothecaCreativeToolbar lithotheca$getToolbar() {
        return lithotheca$toolbar;
    }

    @Override
    public void lithotheca$setToolbar(@Nullable LithothecaCreativeToolbar toolbar) {
        lithotheca$toolbar = toolbar;
    }

    @Inject(method = "hasClickedOutside", at = @At("HEAD"), cancellable = true)
    private void lithotheca$insideRack(double mouseX, double mouseY, int left, int top,
                                       CallbackInfoReturnable<Boolean> result) {
        if (lithotheca$toolbar != null && lithotheca$toolbar.containsSlot(mouseX, mouseY)) {
            hasClickedOutside = false;
            result.setReturnValue(false);
        }
    }

    @Inject(method = "slotClicked", at = @At("HEAD"), cancellable = true)
    private void lithotheca$clickRack(@Nullable Slot slot, int slotId, int button, ContainerInput type,
                                      CallbackInfo info) {
        if (ClientRack.nativeMenuTransition()) {
            info.cancel();
            return;
        }
        if (lithotheca$toolbar != null && lithotheca$toolbar.handleSlotAction(slot, slotId, button, type,
            selectedTab.getType() == CreativeModeTab.Type.INVENTORY, destroyItemSlot)) {
            info.cancel();
        }
    }

    @Inject(method = "selectTab", at = @At("HEAD"))
    private void lithotheca$resetRackDrag(CreativeModeTab group, CallbackInfo info) {
        if (lithotheca$toolbar != null) {
            lithotheca$toolbar.reset();
        }
    }
}
