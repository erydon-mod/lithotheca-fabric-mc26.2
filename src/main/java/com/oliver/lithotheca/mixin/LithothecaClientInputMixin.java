package com.oliver.lithotheca.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.oliver.lithotheca.client.AxiomCompat;
import com.oliver.lithotheca.client.ClientRack;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.KeyMapping;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = Minecraft.class, priority = 900)
public abstract class LithothecaClientInputMixin {
    @Unique private static final boolean lithotheca$HAS_CONQUEST = FabricLoader.getInstance().isModLoaded("conquest");

    @Shadow public HitResult hitResult;

    @Shadow
    private void pickBlockOrEntity() {
        throw new AssertionError();
    }

    @Inject(method = "pickBlockOrEntity", at = @At("HEAD"), cancellable = true)
    private void lithotheca$prepareSpecialPick(CallbackInfo callback) {
        // Conquest's Ctrl-pick and Axiom's infinite-reach pick can write a vanilla slot before addPickBlock.
        HitResult hit = hitResult;
        boolean earlyPick = (lithotheca$HAS_CONQUEST && net.minecraft.client.Minecraft.getInstance().hasControlDown())
            || (AxiomCompat.installed() && (hit == null || hit.getType() == HitResult.Type.MISS));
        if (earlyPick && lithotheca$deferNativePick()) {
            callback.cancel();
        }
    }

    @Inject(method = "pickBlockOrEntity", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;handlePickItemFromBlock(Lnet/minecraft/core/BlockPos;Z)V"),
        cancellable = true)
    private void lithotheca$pickIntoRack(CallbackInfo callback) {
        var client = net.minecraft.client.Minecraft.getInstance();
        if (!(hitResult instanceof BlockHitResult hit) || client.level == null) return;
        var pos = hit.getBlockPos();
        // Component-bearing picks now use the server's permissions and authoritative data.
        if ((!client.hasControlDown() && ClientRack.pickBlock(client.level.getBlockState(pos)
                .getCloneItemStack(client.level, pos, false))) || lithotheca$deferNativePick()) {
            callback.cancel();
        }
    }

    @Unique
    private boolean lithotheca$deferNativePick() {
        HitResult hit = hitResult;
        return ClientRack.suspend(() -> {
            if (hitResult == hit
                || hit instanceof BlockHitResult before && hitResult instanceof BlockHitResult after
                    && before.getBlockPos().equals(after.getBlockPos()) && before.getDirection() == after.getDirection()
                || hit instanceof EntityHitResult before && hitResult instanceof EntityHitResult after
                    && before.getEntity() == after.getEntity()) {
                pickBlockOrEntity();
            }
        });
    }

    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void lithotheca$awaitPlacement(CallbackInfo callback) {
        if (ClientRack.pendingSelection()) {
            callback.cancel();
        }
    }

    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void lithotheca$awaitAttack(CallbackInfoReturnable<Boolean> callback) {
        if (ClientRack.pendingSelection()) {
            callback.setReturnValue(false);
        }
    }

    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void lithotheca$awaitBreaking(boolean breaking, CallbackInfo callback) {
        if (breaking && ClientRack.pendingSelection()) {
            callback.cancel();
        }
    }

    @WrapOperation(method = "handleKeybinds", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/KeyMapping;consumeClick()Z"),
        slice = @Slice(from = @At(value = "FIELD",
            target = "Lnet/minecraft/client/Options;keyHotbarSlots:[Lnet/minecraft/client/KeyMapping;"),
            to = @At(value = "FIELD",
                target = "Lnet/minecraft/client/Options;keyDrop:Lnet/minecraft/client/KeyMapping;")))
    private boolean lithotheca$trackHotbarKey(KeyMapping binding, Operation<Boolean> original) {
        boolean pressed = original.call(binding);
        if (pressed) {
            ClientRack.trackHotbarKey(binding);
        }
        return pressed;
    }

    @WrapOperation(method = "handleKeybinds", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/player/LocalPlayer;drop(Z)Z"))
    private boolean lithotheca$awaitDrop(LocalPlayer player, boolean entireStack, Operation<Boolean> original) {
        return !ClientRack.pendingSelection() && original.call(player, entireStack);
    }
}
