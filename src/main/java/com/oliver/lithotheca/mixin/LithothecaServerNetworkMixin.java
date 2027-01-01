package com.oliver.lithotheca.mixin;

import com.oliver.lithotheca.rack.RackNetworking;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class LithothecaServerNetworkMixin {
    @Shadow public ServerPlayer player;

    @Unique
    private boolean lithotheca$nativeMenuNormalized;

    @Inject(method = "handleSetCarriedItem", at = @At("TAIL"))
    private void lithotheca$normalizeAfterNativeSelection(ServerboundSetCarriedItemPacket packet, CallbackInfo ci) {
        RackNetworking.onNativeSelection(player, packet.getSlot());
    }

    @Inject(method = {"handleContainerClick", "handleSetCreativeModeSlot"}, at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V",
            shift = At.Shift.AFTER))
    private void lithotheca$normalizeBeforeNativeMenuAction(CallbackInfo ci) {
        lithotheca$nativeMenuNormalized = RackNetworking.normalize(player);
    }

    @Inject(method = {"handleContainerClick", "handleSetCreativeModeSlot"}, at = @At("RETURN"))
    private void lithotheca$publishAfterNativeMenuAction(CallbackInfo ci) {
        if (lithotheca$nativeMenuNormalized) {
            lithotheca$nativeMenuNormalized = false;
            RackNetworking.publishState(player);
        }
    }
}
