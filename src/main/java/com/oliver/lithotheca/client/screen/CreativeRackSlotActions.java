package com.oliver.lithotheca.client.screen;

import com.oliver.lithotheca.client.ClientRack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.ContainerInput;

import java.util.LinkedHashMap;
import java.util.Map;

/** Runs vanilla slot actions without adding slots to CreativeInventoryScreen's native handler. */
public final class CreativeRackSlotActions {
    private static final int OUTSIDE = -999;
    private static final int FIRST_PLAYER_SLOT = 5;
    private static final int FIRST_MAIN_SLOT = 9;
    private static final int FIRST_HOTBAR_SLOT = 36;
    private static final int OFFHAND_SLOT = 45;

    private final Minecraft client;
    private final CreativeModeInventoryScreen screen;
    private final LocalPlayer player;
    private final MirrorHandler handler;

    public CreativeRackSlotActions(Minecraft client, CreativeModeInventoryScreen screen) {
        this.client = client;
        this.screen = screen;
        this.player = client.player;
        this.handler = new MirrorHandler();
    }

    public Slot extraSlot(int logicalIndex) {
        int index = logicalIndex - ClientRack.NATIVE_SLOTS;
        return index >= 0 && index < ClientRack.capacity() ? handler.extraSlots[index] : null;
    }

    public boolean isExtra(Slot slot) {
        return slot != null && slot.container == handler.extraInventory;
    }

    public void reset() {
        if (client.player == player) {
            // An invalid stage ends vanilla's quick craft and clears its remembered slots.
            handler.clicked(OUTSIDE, AbstractContainerMenu.getQuickcraftMask(3, 0), ContainerInput.QUICK_CRAFT, player);
        }
    }

    public boolean handle(Slot slot, int slotId, int button, ContainerInput type, boolean inventoryTab, Slot deleteSlot) {
        boolean extra = isExtra(slot);
        if (client.player != player || !ClientRack.creativeEditingAvailable()) {
            if (type == ContainerInput.QUICK_CRAFT) reset();
            return extra;
        }
        handler.inventoryTab = inventoryTab;
        if (inventoryTab && slot != null && slot == deleteSlot) {
            if (type == ContainerInput.QUICK_MOVE) clearExtras();
            return false;
        }

        Slot actionSlot = extra ? slot : nativeSlot(slot, inventoryTab);
        if (type == ContainerInput.QUICK_CRAFT) {
            int stage = AbstractContainerMenu.getQuickcraftHeader(button);
            if (stage == 2) {
                update(null, OUTSIDE, button, type);
            } else if (stage == 0 || stage == 1 && actionSlot != null && actionSlot.isActive()) {
                handler.clicked(actionSlot == null ? OUTSIDE : actionSlot.index, button, type, player);
            }
            return true;
        }

        boolean rackPickupAll = type == ContainerInput.PICKUP_ALL && actionSlot != null && rackCanCombine();
        if (!extra && !rackPickupAll) return false;
        if (actionSlot.isActive() && (type != ContainerInput.SWAP || validSwapButton(button))) {
            update(actionSlot, actionSlot.index, button, type);
        }
        return true;
    }

    private Slot nativeSlot(Slot visible, boolean inventoryTab) {
        if (visible == null || visible.container != player.getInventory()) return null;
        int index = visible.getContainerSlot();
        if (!inventoryTab) {
            if (!Inventory.isHotbarSlot(index)) return null;
            index += FIRST_HOTBAR_SLOT;
        }
        return index >= FIRST_PLAYER_SLOT && index <= OFFHAND_SLOT ? handler.nativeSlots[index] : null;
    }

    private boolean rackCanCombine() {
        ItemStack cursor = handler.getCarried();
        if (cursor.isEmpty() || cursor.getCount() >= cursor.getMaxStackSize()) return false;
        for (int index = 0; index < ClientRack.capacity(); index++) {
            ItemStack stack = ClientRack.stack(ClientRack.NATIVE_SLOTS + index);
            if (!stack.isEmpty() && ItemStack.isSameItemSameComponents(cursor, stack)) return true;
        }
        return false;
    }

    private static boolean validSwapButton(int button) {
        return Inventory.isHotbarSlot(button) || button == Inventory.SLOT_OFFHAND;
    }

    private void clearExtras() {
        Map<Integer, ItemStack> changes = new LinkedHashMap<>();
        for (int index = 0; index < ClientRack.capacity(); index++) {
            int logical = ClientRack.NATIVE_SLOTS + index;
            if (!ClientRack.stack(logical).isEmpty()) changes.put(logical, ItemStack.EMPTY);
        }
        ClientRack.editCreativeSlots(changes);
    }

    private void update(Slot actionSlot, int slotId, int button, ContainerInput type) {
        Inventory inventory = player.getInventory();
        ItemStack[] nativeBefore = new ItemStack[inventory.getContainerSize()];
        for (int index = 0; index < nativeBefore.length; index++) nativeBefore[index] = inventory.getItem(index).copy();
        ItemStack cursorBefore = handler.getCarried().copy();
        ItemStack[] rackBefore = new ItemStack[ClientRack.capacity()];
        for (int index = 0; index < rackBefore.length; index++) {
            rackBefore[index] = ClientRack.stack(ClientRack.NATIVE_SLOTS + index).copy();
            handler.extraInventory.setItem(index, rackBefore[index].copy());
        }

        ItemStack thrown = ItemStack.EMPTY;
        handler.simulating = true;
        try {
            ItemStack before = type == ContainerInput.THROW && actionSlot != null
                ? actionSlot.getItem().copy() : ItemStack.EMPTY;
            handler.clicked(slotId, button, type, player);
            if (!before.isEmpty()) {
                int removed = before.getCount() - actionSlot.getItem().getCount();
                if (removed > 0) thrown = before.copyWithCount(removed);
            }
        } finally {
            handler.simulating = false;
        }

        Map<Integer, ItemStack> changes = new LinkedHashMap<>();
        for (int index = 0; index < rackBefore.length; index++) {
            ItemStack stack = handler.extraInventory.getItem(index);
            if (!ItemStack.matches(rackBefore[index], stack)) changes.put(ClientRack.NATIVE_SLOTS + index, stack);
        }
        if (!ClientRack.editCreativeSlots(changes)) {
            handler.setCarried(cursorBefore);
            for (int index = 0; index < nativeBefore.length; index++) {
                if (!ItemStack.matches(nativeBefore[index], inventory.getItem(index))) {
                    inventory.setItem(index, nativeBefore[index]);
                }
            }
            return;
        }

        // The Creative screen's installed listener sends native storage updates using native slot ids.
        player.inventoryMenu.broadcastChanges();
        if (!thrown.isEmpty()) client.gameMode.handleCreativeModeItemDrop(thrown);
    }

    private final class MirrorHandler extends AbstractContainerMenu {
        private final SimpleContainer extraInventory = new SimpleContainer(ClientRack.MAX_EXTRA_SLOTS);
        private final Slot[] nativeSlots = new Slot[OFFHAND_SLOT + 1];
        private final Slot[] extraSlots = new Slot[ClientRack.MAX_EXTRA_SLOTS];
        private boolean inventoryTab;
        private boolean simulating;

        private MirrorHandler() {
            super(null, 0);
            for (int index = FIRST_PLAYER_SLOT; index <= OFFHAND_SLOT; index++) {
                nativeSlots[index] = addSlot(new NativeStorageSlot(player.inventoryMenu.getSlot(index), index));
            }
            for (int index = 0; index < extraSlots.length; index++) {
                extraSlots[index] = addSlot(new RackSlot(index));
            }
        }

        @Override
        public boolean stillValid(Player player) {
            return player == CreativeRackSlotActions.this.player;
        }

        @Override
        public ItemStack getCarried() {
            return screen.getMenu().getCarried();
        }

        @Override
        public void setCarried(ItemStack stack) {
            screen.getMenu().setCarried(stack);
        }

        @Override
        public ItemStack quickMoveStack(Player player, int slotIndex) {
            Slot slot = getSlot(slotIndex);
            if (!isExtra(slot) || !slot.hasItem()) return ItemStack.EMPTY;
            if (!inventoryTab) {
                // Shift-clicking vanilla's own hotbar in a catalogue tab clears that slot.
                slot.setByPlayer(ItemStack.EMPTY);
            } else if (moveItemStackTo(slot.getItem(), nativeSlots[FIRST_MAIN_SLOT].index, nativeSlots[FIRST_HOTBAR_SLOT].index, false)) {
                if (slot.getItem().isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
                else slot.setChanged();
            }
            return ItemStack.EMPTY;
        }

        private final class RackSlot extends Slot {
            private final int logicalIndex;

            private RackSlot(int index) {
                super(extraInventory, index, 0, 0);
                logicalIndex = ClientRack.NATIVE_SLOTS + index;
            }

            @Override
            public ItemStack getItem() {
                return simulating ? super.getItem() : ClientRack.stack(logicalIndex);
            }

            @Override
            public boolean isActive() {
                return getContainerSlot() < ClientRack.capacity();
            }

            @Override
            public boolean mayPlace(ItemStack stack) {
                return isActive();
            }

            @Override
            public boolean mayPickup(Player player) {
                return isActive();
            }
        }

        private final class NativeStorageSlot extends Slot {
            private final Slot delegate;
            private final int playerSlot;

            private NativeStorageSlot(Slot delegate, int playerSlot) {
                super(delegate.container, delegate.getContainerSlot(), delegate.x, delegate.y);
                this.delegate = delegate;
                this.playerSlot = playerSlot;
            }

            @Override
            public boolean isActive() {
                return (inventoryTab || playerSlot >= FIRST_HOTBAR_SLOT && playerSlot < OFFHAND_SLOT) && delegate.isActive();
            }

            @Override
            public boolean mayPlace(ItemStack stack) {
                return isActive() && delegate.mayPlace(stack);
            }

            @Override
            public boolean mayPickup(Player player) {
                return isActive() && delegate.mayPickup(player);
            }

            @Override
            public int getMaxStackSize(ItemStack stack) {
                return delegate.getMaxStackSize(stack);
            }

            @Override
            public void setByPlayer(ItemStack stack) {
                delegate.setByPlayer(stack);
            }

            @Override
            public void onTake(Player player, ItemStack stack) {
                delegate.onTake(player, stack);
            }
        }
    }
}
