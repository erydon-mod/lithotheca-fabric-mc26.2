package com.oliver.lithotheca.mixin;

import java.util.OptionalInt;

import com.oliver.lithotheca.rack.RackInventory;
import com.oliver.lithotheca.rack.RackNetworking;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.MenuProvider;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayer.class)
public abstract class LithothecaPlayerDataMixin implements RackInventory.Holder {
    @Unique
    private static final String LITHOTHECA_RACK_KEY = "LithothecaRack";

    @Unique
    private final RackInventory lithotheca$rack = new RackInventory();

    @Override
    public RackInventory lithotheca$getRack() {
        return lithotheca$rack;
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void lithotheca$readRack(ValueInput nbt, CallbackInfo ci) {
        lithotheca$rack.load(nbt.childOrEmpty(LITHOTHECA_RACK_KEY));
        RackNetworking.normalize((ServerPlayer) (Object) this);
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void lithotheca$writeRack(ValueOutput nbt, CallbackInfo ci) {
        lithotheca$rack.save(nbt.child(LITHOTHECA_RACK_KEY));
    }

    @Inject(method = "die", at = @At("HEAD"))
    private void lithotheca$restoreBeforeDeath(DamageSource source, CallbackInfo ci) {
        RackNetworking.normalize((ServerPlayer) (Object) this);
    }

    @Inject(method = "restoreFrom", at = @At("HEAD"))
    private void lithotheca$restoreBeforeCopy(ServerPlayer oldPlayer, boolean alive, CallbackInfo ci) {
        RackNetworking.normalize(oldPlayer);
    }

    @Inject(method = "restoreFrom", at = @At("TAIL"))
    private void lithotheca$copyRack(ServerPlayer oldPlayer, boolean alive, CallbackInfo ci) {
        lithotheca$rack.restoreFrom(RackInventory.of(oldPlayer));
    }

    @Inject(method = "disconnect", at = @At("HEAD"))
    private void lithotheca$restoreBeforeDisconnect(CallbackInfo ci) {
        RackNetworking.normalize((ServerPlayer) (Object) this);
    }

    @Inject(method = "setGameMode", at = @At("HEAD"))
    private void lithotheca$restoreBeforeLeavingCreative(GameType gameMode, CallbackInfoReturnable<Boolean> cir) {
        if (gameMode != GameType.CREATIVE) {
            RackNetworking.normalize((ServerPlayer) (Object) this);
        }
    }

    @Inject(method = "setGameMode", at = @At("RETURN"))
    private void lithotheca$syncGameMode(GameType gameMode, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValue()) {
            RackNetworking.publishState((ServerPlayer) (Object) this);
        }
    }

    @Inject(method = "openMenu", at = @At("HEAD"))
    private void lithotheca$restoreBeforeOpeningMenu(MenuProvider factory,
                                                     CallbackInfoReturnable<OptionalInt> cir) {
        ServerPlayer player = (ServerPlayer) (Object) this;
        if (RackNetworking.normalize(player)) {
            RackNetworking.publishState(player);
        }
    }
}
