package com.oliver.lithotheca.rack;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.NonNullList;

import static com.oliver.lithotheca.rack.RackProtocol.BRIDGE_SLOT;
import static com.oliver.lithotheca.rack.RackProtocol.DEFAULT_EXTRA_SLOTS;
import static com.oliver.lithotheca.rack.RackProtocol.HOTBAR_SIZE;
import static com.oliver.lithotheca.rack.RackProtocol.MAX_EXTRA_SLOTS;

public final class RackInventory {
    private final NonNullList<ItemStack> extra = NonNullList.withSize(MAX_EXTRA_SLOTS, ItemStack.EMPTY);
    private int capacity = DEFAULT_EXTRA_SLOTS;
    private ItemStack pickerCursor = ItemStack.EMPTY;

    // While active, this cell parks the original vanilla stack and the bridge holds the rack stack.
    private int activeExtra = -1;

    public static RackInventory of(ServerPlayer player) {
        return ((Holder) player).lithotheca$getRack();
    }

    int capacity() {
        return capacity;
    }

    boolean hasActiveExtra() {
        return activeExtra >= 0;
    }

    int selected(Inventory inventory) {
        return hasActiveExtra() ? HOTBAR_SIZE + activeExtra : inventory.getSelectedSlot();
    }

    boolean contains(int slot) {
        return slot >= 0 && slot < HOTBAR_SIZE + capacity;
    }

    ItemStack pickerCursor() {
        return pickerCursor;
    }

    boolean takePickerItem(ItemStack expectedCursor, ItemStack granted) {
        if (!pickerCursor.isEmpty() || !ItemStack.matches(pickerCursor, expectedCursor)) return false;
        pickerCursor = granted;
        return true;
    }

    boolean exchangePickerSlot(Inventory inventory, int slot, ItemStack expectedCursor, ItemStack expectedSlot) {
        if (!contains(slot) || !ItemStack.matches(pickerCursor, expectedCursor)
            || !ItemStack.matches(stack(inventory, slot), expectedSlot)) return false;
        int nextSelection = pickerCursor.isEmpty() ? selected(inventory) : slot;
        normalize(inventory);
        ItemStack displaced = stack(inventory, slot);
        setStack(inventory, slot, pickerCursor);
        pickerCursor = displaced;
        select(inventory, nextSelection);
        inventory.setChanged();
        return true;
    }

    boolean discardPickerCursor(ItemStack expectedCursor) {
        if (!ItemStack.matches(pickerCursor, expectedCursor)) return false;
        pickerCursor = ItemStack.EMPTY;
        return true;
    }

    ItemStack stack(Inventory inventory, int slot) {
        if (hasActiveExtra()) {
            if (slot == BRIDGE_SLOT) {
                return extra.get(activeExtra);
            }
            if (slot == HOTBAR_SIZE + activeExtra) {
                return inventory.getItem(BRIDGE_SLOT);
            }
        }
        return slot < HOTBAR_SIZE ? inventory.getItem(slot) : extra.get(slot - HOTBAR_SIZE);
    }

    boolean normalize(Inventory inventory) {
        if (!hasActiveExtra()) {
            return false;
        }

        ItemStack held = inventory.getItem(BRIDGE_SLOT);
        inventory.setItem(BRIDGE_SLOT, extra.get(activeExtra));
        extra.set(activeExtra, held);
        activeExtra = -1;
        inventory.setChanged();
        return true;
    }

    void select(Inventory inventory, int slot) {
        normalize(inventory);
        if (slot < HOTBAR_SIZE) {
            inventory.setSelectedSlot(slot);
            return;
        }

        int extraSlot = slot - HOTBAR_SIZE;
        ItemStack parked = inventory.getItem(BRIDGE_SLOT);
        inventory.setItem(BRIDGE_SLOT, extra.get(extraSlot));
        extra.set(extraSlot, parked);
        activeExtra = extraSlot;
        inventory.setSelectedSlot(BRIDGE_SLOT);
        inventory.setChanged();
    }

    void place(Inventory inventory, int slot, ItemStack stack) {
        normalize(inventory);
        setStack(inventory, slot, stack);
        inventory.setChanged();
    }

    int quickAddSlot(Inventory inventory) {
        int last = HOTBAR_SIZE + capacity - 1;
        for (int slot = 0; slot < last; slot++) {
            if (stack(inventory, slot).isEmpty()) {
                return slot;
            }
        }
        return last;
    }

    // Return the changed main inventory slot, or -1 when the changes stay in the hotbar.
    int pick(Inventory inventory, ItemStack picked) {
        int empty = -1;
        for (int slot = 0; slot < HOTBAR_SIZE + capacity; slot++) {
            ItemStack existing = stack(inventory, slot);
            if (existing.isEmpty() && empty < 0) {
                empty = slot;
            } else if (!existing.isEmpty() && ItemStack.isSameItemSameComponents(existing, picked)) {
                select(inventory, slot);
                return -1;
            }
        }

        int destination = empty >= 0 ? empty : pickReplacementSlot(inventory);
        normalize(inventory);
        ItemStack displaced = stack(inventory, destination);
        int source = inventory.findSlotMatchingItem(picked);
        int changedMainSlot = -1;
        ItemStack replacement = picked;
        if (source >= HOTBAR_SIZE) {
            replacement = inventory.getItem(source);
            changedMainSlot = source;
        } else if (!displaced.isEmpty()) {
            // A displaced stack means the logical hotbar was full, so any vacancy is in the main inventory.
            changedMainSlot = inventory.getFreeSlot();
        }
        if (changedMainSlot >= 0) {
            inventory.setItem(changedMainSlot, displaced);
        }
        setStack(inventory, destination, replacement);
        inventory.setChanged();
        select(inventory, destination);
        return changedMainSlot;
    }

    private int pickReplacementSlot(Inventory inventory) {
        int selected = selected(inventory);
        int size = HOTBAR_SIZE + capacity;
        for (int move = 0; move < size; move++) {
            int slot = (selected + move) % size;
            if (!stack(inventory, slot).isEnchanted()) {
                return slot;
            }
        }
        return selected;
    }

    void swap(Inventory inventory, int first, int second) {
        normalize(inventory);
        ItemStack original = stack(inventory, first);
        setStack(inventory, first, stack(inventory, second));
        setStack(inventory, second, original);
        inventory.setChanged();
    }

    boolean resize(Inventory inventory, int newCapacity) {
        if (newCapacity < 0 || newCapacity > MAX_EXTRA_SLOTS) {
            return false;
        }
        for (int i = newCapacity; i < capacity; i++) {
            if (!stack(inventory, HOTBAR_SIZE + i).isEmpty()) {
                return false;
            }
        }

        normalize(inventory);
        capacity = newCapacity;
        return true;
    }

    private void setStack(Inventory inventory, int slot, ItemStack stack) {
        if (slot < HOTBAR_SIZE) {
            inventory.setItem(slot, stack);
        } else {
            extra.set(slot - HOTBAR_SIZE, stack);
        }
    }

    public void save(ValueOutput data) {
        data.putInt("Capacity", capacity);
        if (!pickerCursor.isEmpty()) data.store("PickerCursor", ItemStack.CODEC, pickerCursor);
        if (hasActiveExtra()) data.putInt("ActiveExtra", activeExtra);
        var entries = data.childrenList("Items");
        for (int slot = 0; slot < capacity; slot++) {
            ItemStack stack = extra.get(slot);
            if (stack.isEmpty()) continue;
            var entry = entries.addChild();
            entry.putInt("Slot", slot);
            entry.store(ItemStack.MAP_CODEC, stack);
        }
    }

    public void load(ValueInput data) {
        extra.clear();
        pickerCursor = data.read("PickerCursor", ItemStack.CODEC).orElse(ItemStack.EMPTY);
        capacity = Math.clamp(data.getIntOr("Capacity", DEFAULT_EXTRA_SLOTS), 0, MAX_EXTRA_SLOTS);
        for (var entry : data.childrenListOrEmpty("Items")) {
            int slot = entry.getIntOr("Slot", -1);
            if (slot >= 0 && slot < capacity) {
                extra.set(slot, entry.read(ItemStack.MAP_CODEC).orElse(ItemStack.EMPTY));
            }
        }
        int savedActive = data.getIntOr("ActiveExtra", -1);
        activeExtra = savedActive >= 0 && savedActive < capacity ? savedActive : -1;
    }

    public void restoreFrom(RackInventory old) {
        capacity = old.capacity;
        pickerCursor = old.pickerCursor.copy();
        activeExtra = -1;
        for (int i = 0; i < MAX_EXTRA_SLOTS; i++) {
            extra.set(i, old.extra.get(i).copy());
        }
    }

    public interface Holder {
        RackInventory lithotheca$getRack();
    }
}
