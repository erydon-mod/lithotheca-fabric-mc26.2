package com.oliver.lithotheca.client;

import com.oliver.lithotheca.rack.RackProtocol;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PickerCursorQueueTest {
    @BeforeAll
    static void bootstrapMinecraft() {
        com.oliver.lithotheca.TestRegistries.bootstrap();
    }

    @Test
    void rapidSwapsKeepTheSamePreviewAfterPartialAcknowledgementAndRejectDropsOnlyQueuedIntentions() {
        PickerCursorQueue queue = new PickerCursorQueue();
        Map<Integer, ItemStack> authoritative = new HashMap<>();
        ItemStack displaced = new ItemStack(Items.GLASS, 13);
        displaced.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("displaced"));
        authoritative.put(0, displaced);
        queue.offer(new PickerCursorQueue.Action(RackProtocol.CURSOR_TAKE, Identifier.fromNamespaceAndPath("minecraft", "stone"), -1));
        queue.offer(new PickerCursorQueue.Action(RackProtocol.CURSOR_EXCHANGE, null, 0));
        queue.offer(new PickerCursorQueue.Action(RackProtocol.CURSOR_EXCHANGE, null, 9));
        rebase(queue, ItemStack.EMPTY, authoritative);
        assertTrue(queue.cursor().isEmpty());
        assertTrue(ItemStack.matches(new ItemStack(Items.STONE), queue.slot(0)));
        assertTrue(ItemStack.matches(displaced, queue.slot(9)));
        assertTrue(ItemStack.matches(displaced, authoritative.get(0)));

        queue.acknowledge(true);
        rebase(queue, new ItemStack(Items.STONE), authoritative);
        assertTrue(queue.cursor().isEmpty());
        assertEquals("displaced", queue.slot(9).get(net.minecraft.core.component.DataComponents.CUSTOM_NAME).getString());

        queue.acknowledge(false);
        rebase(queue, new ItemStack(Items.STONE), authoritative);
        assertTrue(queue.isEmpty());
        assertNull(queue.slot(0));
        assertNull(queue.slot(9));
        assertTrue(ItemStack.matches(new ItemStack(Items.STONE), queue.cursor()));
        assertTrue(ItemStack.matches(displaced, authoritative.get(0)));
    }

    @Test
    void builderToolHandoffBelongsOnlyToTheAcknowledgedPlacement() {
        var queue = new PickerCursorQueue();
        var pickup = new PickerCursorQueue.Action(RackProtocol.CURSOR_EXCHANGE, null, 1);
        var place = new PickerCursorQueue.Action(RackProtocol.CURSOR_EXCHANGE, null, 9, 3);
        var discard = new PickerCursorQueue.Action(RackProtocol.CURSOR_DISCARD, null, -1);
        queue.offer(pickup);
        queue.offer(place);
        queue.offer(discard);
        assertEquals(-1, queue.acknowledge(true).builderTool());
        assertEquals(3, queue.acknowledge(true).builderTool());
        assertEquals(-1, queue.acknowledge(true).builderTool());

        queue.offer(place);
        queue.offer(discard);
        assertNull(queue.acknowledge(false));
        assertTrue(queue.isEmpty());
    }

    @Test
    void queueLimitIncludesTheInflightActionAndDiscardReplaysAfterAMove() {
        PickerCursorQueue queue = new PickerCursorQueue();
        for (int index = 0; index < PickerCursorQueue.MAX_ACTIONS - 1; index++) {
            assertTrue(queue.offer(new PickerCursorQueue.Action(RackProtocol.CURSOR_EXCHANGE, null, index % 2)));
        }
        assertFalse(queue.offer(new PickerCursorQueue.Action(RackProtocol.CURSOR_EXCHANGE, null, 0)));
        assertTrue(queue.offer(new PickerCursorQueue.Action(RackProtocol.CURSOR_DISCARD, null, -1)));
        assertFalse(queue.offer(new PickerCursorQueue.Action(RackProtocol.CURSOR_DISCARD, null, -1)));
        rebase(queue, new ItemStack(Items.STONE, 19), Map.of());
        assertTrue(queue.cursor().isEmpty());
        queue.clear();
        assertTrue(queue.isEmpty());
        assertNull(queue.slot(0));
    }

    private static void rebase(PickerCursorQueue queue, ItemStack cursor, Map<Integer, ItemStack> slots) {
        queue.rebase(cursor, 18, slot -> slots.getOrDefault(slot, ItemStack.EMPTY), item -> new ItemStack(Items.STONE));
    }
}
