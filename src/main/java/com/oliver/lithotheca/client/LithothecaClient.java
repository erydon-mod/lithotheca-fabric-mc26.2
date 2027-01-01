package com.oliver.lithotheca.client;

import com.oliver.lithotheca.Lithotheca;
import com.oliver.lithotheca.catalogue.BlockCatalogue;
import com.oliver.lithotheca.client.screen.LithothecaCreativeToolbar;
import com.oliver.lithotheca.client.screen.LithothecaScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.KeyMapping;
import com.mojang.blaze3d.platform.InputConstants;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class LithothecaClient implements ClientModInitializer {
    private static KeyMapping openKey;

    @Override
    public void onInitializeClient() {
        ClientRack.initialize();
        BlockCatalogue.initialize();
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> LithothecaScreen.forgetView());
        KeyMapping open = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.lithotheca.open", InputConstants.Type.KEYSYM, InputConstants.KEY_L, KeyMapping.Category.register(com.oliver.lithotheca.Lithotheca.id("controls"))
        ));
        openKey = open;
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> migrateOpenKey(client, open));
        ClientTickEvents.START_CLIENT_TICK.register(ClientRack::tick);
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (screen instanceof CreativeModeInventoryScreen creative) {
                LithothecaCreativeToolbar.attach(client, creative);
            }
        });
    }

    public static boolean matchesOpenKey(int keyCode, int scanCode) {
        return openKey != null && openKey.matches(new net.minecraft.client.input.KeyEvent(keyCode, scanCode, 0));
    }

    public static boolean handleToggleKey(int keyCode, int scanCode, int action, int modifiers) {
        int shortcuts = InputConstants.MOD_CONTROL | InputConstants.MOD_ALT | InputConstants.MOD_SUPER;
        if ((action != InputConstants.PRESS && action != InputConstants.REPEAT)
            || (modifiers & shortcuts) != 0 || !matchesOpenKey(keyCode, scanCode)) {
            return false;
        }
        Minecraft client = Minecraft.getInstance();
        Screen screen = client.gui.screen();
        boolean picker = screen instanceof LithothecaScreen;
        if (screen != null && !picker && !(screen instanceof CreativeModeInventoryScreen)) {
            return false;
        }
        // Creative's search box manages its own focus without setting Screen.getFocused().
        if (screen != null && screen.children().stream().anyMatch(child -> child instanceof EditBox text
            && text.isFocused() && text.isVisible() && text.isActive())) {
            return false;
        }
        if (screen instanceof CreativeModeInventoryScreen && RecipeSearchFocus.isFocused()) {
            return false;
        }
        if (!picker && (client.player == null || client.gameMode == null
            || !client.player.isCreative()
            || screen == null && AxiomCompat.blocksPickerShortcut(keyCode, scanCode))) {
            return false;
        }
        if (action == InputConstants.PRESS) {
            if (picker) {
                screen.onClose();
            } else {
                client.gui.setScreen(new LithothecaScreen(screen));
            }
        }
        return true;
    }

    private static void migrateOpenKey(Minecraft client, KeyMapping open) {
        Path marker = FabricLoader.getInstance().getConfigDir().resolve("lithotheca-open-key-migrated");
        if (Files.exists(marker)) {
            return;
        }
        try {
            Files.createDirectories(marker.getParent());
            if (open.matches(InputConstants.Type.KEYSYM.getOrCreate(InputConstants.KEY_B))) {
                open.setKey(InputConstants.Type.KEYSYM.getOrCreate(InputConstants.KEY_L));
                KeyMapping.resetMapping();
                client.options.save();
            }
            Files.createFile(marker);
        } catch (IOException failure) {
            Lithotheca.LOGGER.warn("Could not record the Lithotheca key migration.", failure);
        }
    }
}
