package com.oliver.lithotheca.client;

import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.InBedChatScreen;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HotbarLayoutTest {
    @Test
    void chatAndSlashInputKeepTheWorldHotbarAndMakeRoomForTheInputField() {
        // Chat and slash commands share the same screen. Its constructor now requires a live client.
        assertTrue(HotbarLayout.isWorldChat(ChatScreen.class));
        assertTrue(HotbarLayout.insetFor(ChatScreen.class) > 14);
    }

    @Test
    void ordinaryMenusAndSleepingUseTheirExistingLayout() {
        assertTrue(HotbarLayout.keepsWorldHotbar(null));
        assertEquals(0, HotbarLayout.bottomInset(null));
        assertFalse(HotbarLayout.isWorldChat(PauseScreen.class));
        assertEquals(0, HotbarLayout.insetFor(PauseScreen.class));
        assertFalse(HotbarLayout.isWorldChat(InBedChatScreen.class));
        assertEquals(0, HotbarLayout.insetFor(InBedChatScreen.class));
    }
}
