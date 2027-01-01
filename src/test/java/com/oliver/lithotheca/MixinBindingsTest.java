package com.oliver.lithotheca;

import com.oliver.lithotheca.client.screen.LithothecaCreativeScreenAccess;
import com.oliver.lithotheca.mixin.LithothecaHandledScreenAccessor;
import com.oliver.lithotheca.rack.RackInventory;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.inventory.CreativeInventoryListener;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.level.ServerPlayer;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertTrue;

class MixinBindingsTest {
    @Test
    void clientAndServerHooksApplyToMinecraft263() {
        assertTrue(LithothecaHandledScreenAccessor.class.isAssignableFrom(AbstractContainerScreen.class));
        assertTrue(LithothecaCreativeScreenAccess.class.isAssignableFrom(CreativeModeInventoryScreen.class));
        assertTrue(RackInventory.Holder.class.isAssignableFrom(ServerPlayer.class));
        assertHook(MouseHandler.class, "lithotheca$scrollInWorld");
        assertHook(KeyboardHandler.class, "lithotheca$yieldAxiomContext");
        assertHook(net.minecraft.client.gui.Gui.class, "lithotheca$openScreen");
        assertHook(net.minecraft.client.gui.Gui.class, "lithotheca$restoreScreenSelection");
        assertHook(Minecraft.class, "lithotheca$trackHotbarKey");
        assertHook(Minecraft.class, "lithotheca$pickIntoRack");
        assertHook(net.minecraft.client.gui.Hud.class, "lithotheca$drawHotbar");
        assertHook(AbstractContainerScreen.class, "lithotheca$findRackSlot");
        assertHook(AbstractContainerScreen.class, "lithotheca$renderRack");
        assertHook(CreativeModeInventoryScreen.class, "lithotheca$clickRack");
        assertHook(CreativeInventoryListener.class, "lithotheca$protectParkedSlot");
        assertHook(ServerGamePacketListenerImpl.class, "lithotheca$normalizeBeforeNativeMenuAction");
    }

    @Test
    void optionalAxiomHookAppliesWhenAxiomIsLoaded() throws ClassNotFoundException {
        boolean loaded = FabricLoader.getInstance().isModLoaded("axiom");
        if (Boolean.getBoolean("lithotheca.requireAxiom")) {
            assertTrue(loaded, "The selected Axiom test fixture was not loaded");
        }
        org.junit.jupiter.api.Assumptions.assumeTrue(loaded);
        Class<?> hook = Class.forName("com.moulberry.axiom.hooks.ScreenRenderHook", false, getClass().getClassLoader());
        assertHook(hook, "lithotheca$moveBuilderSlot");
        assertHook(hook, "lithotheca$raiseBuilderSlotForChat");
    }

    private static void assertHook(Class<?> target, String hook) {
        assertTrue(Arrays.stream(target.getDeclaredMethods()).anyMatch(method -> method.getName().contains(hook)),
            () -> "Missing " + hook + " in " + target.getSimpleName());
    }
}
