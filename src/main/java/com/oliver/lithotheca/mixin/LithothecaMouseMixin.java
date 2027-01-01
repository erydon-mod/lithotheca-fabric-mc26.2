package com.oliver.lithotheca.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.oliver.lithotheca.client.AxiomCompat;
import com.oliver.lithotheca.client.ClientRack;
import net.minecraft.client.MouseHandler;
import net.minecraft.world.entity.player.Inventory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(MouseHandler.class)
public abstract class LithothecaMouseMixin {
    @WrapOperation(method = "onScroll", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/player/Inventory;setSelectedSlot(I)V"))
    private void lithotheca$scrollInWorld(Inventory inventory, int next, Operation<Void> original) {
        int change = inventory.getSelectedSlot() - next;
        int amount = Math.floorMod(change + 4, 9) - 4;
        if (!ClientRack.pickingBlock() && !AxiomCompat.scrollBuilderSlot(inventory, amount) && !ClientRack.scroll(amount)) {
            original.call(inventory, next);
        }
    }
}
