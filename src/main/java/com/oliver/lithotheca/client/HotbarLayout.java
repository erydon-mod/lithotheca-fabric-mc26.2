package com.oliver.lithotheca.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.InBedChatScreen;

public final class HotbarLayout {
    public static final int CELL = 20;
    private static final int SIDE_ICON_MARGIN = 32;
    private static final int CHAT_BOTTOM_INSET = 16;

    private HotbarLayout() {
    }

    public static boolean drawsExtendedBar(Minecraft client) {
        return client.player != null && client.getCameraEntity() == client.player
            && keepsWorldHotbar(client.gui.screen()) && ClientRack.capacity() > 0 && !AxiomCompat.ownsHotbarLayout();
    }

    public static boolean keepsWorldHotbar(Screen screen) {
        return screen == null || isWorldChat(screen.getClass());
    }

    public static int bottomInset(Screen screen) {
        return screen == null ? 0 : insetFor(screen.getClass());
    }

    static boolean isWorldChat(Class<? extends Screen> type) {
        return ChatScreen.class.isAssignableFrom(type) && !InBedChatScreen.class.isAssignableFrom(type);
    }

    static int insetFor(Class<? extends Screen> type) {
        return isWorldChat(type) ? CHAT_BOTTOM_INSET : 0;
    }

    public static float scale(Minecraft client, int screenWidth, int slots) {
        int margin = AxiomCompat.installed() || (client.player != null && !client.player.getOffhandItem().isEmpty())
            ? SIDE_ICON_MARGIN : 2;
        return Math.min(1.0F, Math.max(1, screenWidth - 2 * margin) / (float) (slots * CELL + 2));
    }
}
