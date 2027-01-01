package com.oliver.lithotheca.rack;

import com.oliver.lithotheca.catalogue.CatalogueItems;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.GameMasterBlockItem;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundSetPlayerInventoryPacket;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.resources.Identifier;

import static com.oliver.lithotheca.rack.RackProtocol.BRIDGE_SLOT;
import static com.oliver.lithotheca.rack.RackProtocol.HOTBAR_SIZE;

public final class RackNetworking {
    private RackNetworking() {
    }

    public static void initialize() {
        RackPayload.register(RackProtocol.STATE, true);
        register(RackProtocol.REQUEST_STATE, (player, buffer) -> () -> true);
        register(RackProtocol.SELECT, (player, buffer) -> {
            int slot = buffer.readVarInt();
            return () -> select(player, slot);
        });
        register(RackProtocol.PLACE, (player, buffer) -> {
            Identifier itemId = buffer.readIdentifier();
            int slot = buffer.readVarInt();
            return () -> placeBlock(player, itemId, slot, false);
        });
        register(RackProtocol.QUICK_ADD, (player, buffer) -> {
            Identifier itemId = buffer.readIdentifier();
            return () -> placeBlock(player, itemId, RackInventory.of(player).quickAddSlot(player.getInventory()), true);
        });
        register(RackProtocol.PICK, (player, buffer) -> {
            ItemStack stack = ItemStack.OPTIONAL_UNTRUSTED_STREAM_CODEC.decode(buffer);
            return () -> pick(player, stack);
        });
        register(RackProtocol.CREATIVE_EDIT, (player, buffer) -> {
            int size = buffer.readVarInt();
            if (size < 1 || size > RackProtocol.MAX_EXTRA_SLOTS) {
                return () -> false;
            }
            Map<Integer, ItemStack> changes = new LinkedHashMap<>();
            for (int index = 0; index < size; index++) {
                int slot = buffer.readVarInt();
                if (changes.putIfAbsent(slot, ItemStack.OPTIONAL_UNTRUSTED_STREAM_CODEC.decode(buffer)) != null) {
                    return () -> false;
                }
            }
            return () -> editCreativeSlots(player, changes);
        });
        register(RackProtocol.CURSOR_ACTION, (player, buffer) -> {
            int action = buffer.readVarInt();
            ItemStack expectedCursor = ItemStack.OPTIONAL_UNTRUSTED_STREAM_CODEC.decode(buffer);
            return switch (action) {
                case RackProtocol.CURSOR_TAKE -> {
                    Identifier item = buffer.readIdentifier();
                    yield () -> takePickerItem(player, item, expectedCursor);
                }
                case RackProtocol.CURSOR_EXCHANGE -> {
                    int slot = buffer.readVarInt();
                    ItemStack expectedSlot = ItemStack.OPTIONAL_UNTRUSTED_STREAM_CODEC.decode(buffer);
                    yield () -> exchangePickerSlot(player, slot, expectedCursor, expectedSlot);
                }
                case RackProtocol.CURSOR_DISCARD -> () -> discardPickerCursor(player, expectedCursor);
                default -> () -> false;
            };
        });
        register(RackProtocol.SWAP, (player, buffer) -> {
            int first = buffer.readVarInt();
            int second = buffer.readVarInt();
            return () -> swap(player, first, second);
        });
        register(RackProtocol.REMOVE, (player, buffer) -> {
            int slot = buffer.readVarInt();
            return () -> remove(player, slot);
        });
        register(RackProtocol.CAPACITY, (player, buffer) -> {
            int capacity = buffer.readVarInt();
            return () -> resize(player, capacity);
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (normalizeWhenIneligible(player)) {
                    publishState(player);
                }
            }
        });
    }

    private static void register(Identifier channel,
                                 BiFunction<ServerPlayer, RegistryFriendlyByteBuf, BooleanSupplier> decoder) {
        ServerPlayNetworking.registerGlobalReceiver(RackPayload.register(channel, false), (payload, context) -> {
            var player = context.player();
            if (player.isRemoved() || player.hasDisconnected()) return;
            var buffer = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(payload.bytes()), player.registryAccess());
            int requestId;
            try {
                requestId = buffer.readVarInt();
            } catch (RuntimeException malformed) {
                return;
            }
            if (requestId < 0) {
                return;
            }

            BooleanSupplier action = decode(player, buffer, decoder);
            if (normalizeWhenIneligible(player)) syncInventory(player);
            sendState(player, requestId, action.getAsBoolean());
        });
    }

    private static BooleanSupplier decode(ServerPlayer player, RegistryFriendlyByteBuf buffer,
                                          BiFunction<ServerPlayer, RegistryFriendlyByteBuf, BooleanSupplier> decoder) {
        try {
            BooleanSupplier action = decoder.apply(player, buffer);
            return buffer.isReadable() ? () -> false : action;
        } catch (RuntimeException malformed) {
            return () -> false;
        }
    }

    private static boolean select(ServerPlayer player, int slot) {
        RackInventory rack = RackInventory.of(player);
        Inventory inventory = player.getInventory();
        if (!isEnabled(player) || !rack.contains(slot) || (slot >= HOTBAR_SIZE && !isPlayerMenu(player))) {
            return false;
        }
        if (rack.selected(inventory) != slot) {
            clearMainHandUse(player);
            rack.select(inventory, slot);
            syncInventory(player);
        }
        return true;
    }

    private static boolean placeBlock(ServerPlayer player, Identifier itemId, int slot, boolean quickAdd) {
        RackInventory rack = RackInventory.of(player);
        Inventory inventory = player.getInventory();
        if (!canEdit(player) || !rack.contains(slot) || (!quickAdd && !rack.stack(inventory, slot).isEmpty())) {
            return false;
        }

        Item item = BuiltInRegistries.ITEM.getValue(itemId);
        ItemStack stack = new ItemStack(item);
        if (!CatalogueItems.includes(item, BuiltInRegistries.ITEM.getKey(item))
            || !isCreativeStackAllowed(player, stack) || !canGrant(player, stack)) {
            return false;
        }

        clearMainHandUse(player);
        rack.place(inventory, slot, stack);
        syncInventory(player);
        return true;
    }

    private static boolean pick(ServerPlayer player, ItemStack stack) {
        if (!canEdit(player) || stack.isEmpty() || !isCreativeStackAllowed(player, stack) || !canGrant(player, stack)) {
            return false;
        }
        // Never use a client-supplied position to read an arbitrary block entity.
        // Modern Creative pick supplies a component snapshot, not coordinate NBT.
        RackInventory rack = RackInventory.of(player);
        Inventory inventory = player.getInventory();
        clearMainHandUse(player);
        int movedSlot = rack.pick(inventory, stack);
        syncInventory(player);
        if (movedSlot >= 0) {
            // The Creative catalogue ignores ordinary updates to main inventory slots.
            player.connection.send(new ClientboundSetPlayerInventoryPacket(movedSlot, inventory.getItem(movedSlot)));
        }
        return true;
    }

    private static boolean editCreativeSlots(ServerPlayer player, Map<Integer, ItemStack> changes) {
        RackInventory rack = RackInventory.of(player);
        if (!canEdit(player) || rack.hasActiveExtra()) {
            return false;
        }
        for (var change : changes.entrySet()) {
            int slot = change.getKey();
            if (slot < HOTBAR_SIZE || !rack.contains(slot) || !isCreativeStackAllowed(player, change.getValue())) {
                return false;
            }
        }
        Inventory inventory = player.getInventory();
        changes.forEach((slot, stack) -> rack.place(inventory, slot, stack));
        return true;
    }

    private static boolean isCreativeStackAllowed(ServerPlayer player, ItemStack stack) {
        return stack.isEmpty() || stack.getCount() <= 64 && stack.getDamageValue() >= 0
            && stack.isItemEnabled(player.level().enabledFeatures());
    }

    private static boolean takePickerItem(ServerPlayer player, Identifier itemId, ItemStack expectedCursor) {
        if (!canEdit(player)) return false;
        Item item = BuiltInRegistries.ITEM.getValue(itemId);
        ItemStack granted = new ItemStack(item);
        if (!CatalogueItems.includes(item, BuiltInRegistries.ITEM.getKey(item))
            || !isCreativeStackAllowed(player, granted) || !canGrant(player, granted)) {
            return false;
        }
        boolean accepted = RackInventory.of(player).takePickerItem(expectedCursor, granted);
        syncInventory(player);
        return accepted;
    }

    private static boolean exchangePickerSlot(ServerPlayer player, int slot, ItemStack expectedCursor, ItemStack expectedSlot) {
        if (!canEdit(player)) return false;
        boolean accepted = RackInventory.of(player).exchangePickerSlot(player.getInventory(), slot, expectedCursor, expectedSlot);
        if (accepted) clearMainHandUse(player);
        syncInventory(player);
        return accepted;
    }

    private static boolean discardPickerCursor(ServerPlayer player, ItemStack expectedCursor) {
        if (!canEdit(player)) return false;
        boolean accepted = RackInventory.of(player).discardPickerCursor(expectedCursor);
        syncInventory(player);
        return accepted;
    }

    private static boolean canGrant(ServerPlayer player, ItemStack stack) {
        Item item = stack.getItem();
        // These three ordinary BlockItems are also restricted to vanilla's Operator Utilities tab.
        boolean operatorOnly = item instanceof GameMasterBlockItem
                || item == Items.BARRIER || item == Items.LIGHT || item == Items.STRUCTURE_VOID;
        return !operatorOnly || player.canUseGameMasterBlocks();
    }

    private static boolean swap(ServerPlayer player, int first, int second) {
        RackInventory rack = RackInventory.of(player);
        if (!canEdit(player) || !rack.contains(first) || !rack.contains(second)) {
            return false;
        }
        if (first != second) {
            clearMainHandUse(player);
            rack.swap(player.getInventory(), first, second);
            syncInventory(player);
        }
        return true;
    }

    private static boolean remove(ServerPlayer player, int slot) {
        RackInventory rack = RackInventory.of(player);
        if (!canEdit(player) || !rack.contains(slot)) {
            return false;
        }
        clearMainHandUse(player);
        rack.place(player.getInventory(), slot, ItemStack.EMPTY);
        syncInventory(player);
        return true;
    }

    private static boolean resize(ServerPlayer player, int capacity) {
        if (!canEdit(player) || !RackInventory.of(player).resize(player.getInventory(), capacity)) {
            return false;
        }
        clearMainHandUse(player);
        syncInventory(player);
        return true;
    }

    public static boolean normalize(ServerPlayer player) {
        if (!RackInventory.of(player).normalize(player.getInventory())) {
            return false;
        }
        clearMainHandUse(player);
        return true;
    }

    public static void onNativeSelection(ServerPlayer player, int slot) {
        if (!Inventory.isHotbarSlot(slot) || player.getInventory().getSelectedSlot() != slot) {
            return;
        }

        // The client may echo this slot when vanilla synchronizes the projected hand.
        // An intentional selection of the same physical slot arrives through SELECT.
        if (slot == BRIDGE_SLOT && RackInventory.of(player).hasActiveExtra()) {
            return;
        }
        if (normalize(player)) {
            publishState(player);
        }
    }

    public static void publishState(ServerPlayer player) {
        syncInventory(player);
        sendState(player, -1, true);
    }

    private static boolean normalizeWhenIneligible(ServerPlayer player) {
        RackInventory rack = RackInventory.of(player);
        if (!rack.hasActiveExtra()) {
            return false;
        }
        return (!canEdit(player) || player.getInventory().getSelectedSlot() != BRIDGE_SLOT) && normalize(player);
    }

    private static boolean isEnabled(ServerPlayer player) {
        return player.isCreative() && player.isAlive() && !player.isRemoved();
    }

    private static boolean isPlayerMenu(ServerPlayer player) {
        return player.containerMenu == player.inventoryMenu;
    }

    private static boolean canEdit(ServerPlayer player) {
        return isEnabled(player) && isPlayerMenu(player);
    }

    private static void clearMainHandUse(ServerPlayer player) {
        if (player.isUsingItem() && player.getUsedItemHand() == net.minecraft.world.InteractionHand.MAIN_HAND) {
            player.stopUsingItem();
        }
    }

    private static void syncInventory(ServerPlayer player) {
        if (player.connection != null && !player.hasDisconnected()) {
            player.inventoryMenu.broadcastChanges();
            if (!isPlayerMenu(player)) {
                player.containerMenu.broadcastChanges();
            }
        }
    }

    private static void sendState(ServerPlayer player, int requestId, boolean accepted) {
        if (player.connection == null || player.hasDisconnected() || !ServerPlayNetworking.canSend(player, RackProtocol.STATE)) {
            return;
        }

        RackInventory rack = RackInventory.of(player);
        Inventory inventory = player.getInventory();
        boolean enabled = isEnabled(player);
        int selected = enabled ? rack.selected(inventory) : inventory.getSelectedSlot();
        if (!rack.contains(selected)) {
            selected = 0;
        }

        var state = new RegistryFriendlyByteBuf(Unpooled.buffer(), player.registryAccess());
        try {
            state.writeVarInt(requestId);
            state.writeBoolean(enabled);
            state.writeVarInt(rack.capacity());
            state.writeVarInt(selected);
            for (int slot = 0; slot < HOTBAR_SIZE + rack.capacity(); slot++) {
                ItemStack.OPTIONAL_STREAM_CODEC.encode(state, enabled || slot < HOTBAR_SIZE ? rack.stack(inventory, slot) : ItemStack.EMPTY);
            }
            state.writeBoolean(accepted);
            ItemStack.OPTIONAL_STREAM_CODEC.encode(state, enabled ? rack.pickerCursor() : ItemStack.EMPTY);
            ServerPlayNetworking.send(player, RackPayload.copy(RackProtocol.STATE, state));
        } finally {
            state.release();
        }
    }
}
