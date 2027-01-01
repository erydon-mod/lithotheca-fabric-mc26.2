package com.oliver.lithotheca.client.screen;

import com.oliver.lithotheca.client.ClientRack;
import com.oliver.lithotheca.mixin.LithothecaHandledScreenAccessor;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.Button;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

/** Extra storage above the Creative tabs, outside the native slot and overlay lanes. */
public final class LithothecaCreativeToolbar {
    private static final int BUTTON_WIDTH = 54;
    private static final int BUTTON_HEIGHT = 17;
    private static final int MAX_CELL = 16;

    private final Minecraft client;
    private final CreativeModeInventoryScreen screen;
    private final LithothecaHandledScreenAccessor bounds;
    private final CreativeRackSlotActions actions;
    private final LithothecaTheme theme;
    private final int left;
    private final int bottom;
    private final int rackWidth;
    private boolean rackQuickCraft;

    private LithothecaCreativeToolbar(Minecraft client, CreativeModeInventoryScreen screen,
                                      LithothecaHandledScreenAccessor bounds, int bottom) {
        this.client = client;
        this.screen = screen;
        this.bounds = bounds;
        this.actions = new CreativeRackSlotActions(client, screen);
        this.theme = new LithothecaTheme(client);
        this.left = bounds.lithotheca$getLeft();
        this.bottom = bottom;
        this.rackWidth = bounds.lithotheca$getBackgroundWidth() - BUTTON_WIDTH - 5;
    }

    public static void attach(Minecraft client, CreativeModeInventoryScreen screen) {
        LithothecaHandledScreenAccessor bounds = (LithothecaHandledScreenAccessor) screen;
        LithothecaCreativeScreenAccess access = (LithothecaCreativeScreenAccess) screen;
        int bottom = bounds.lithotheca$getTop() - 34;
        if (bottom < BUTTON_HEIGHT) {
            access.lithotheca$setToolbar(null);
            return;
        }
        LithothecaCreativeToolbar toolbar = new LithothecaCreativeToolbar(client, screen, bounds, bottom);
        access.lithotheca$setToolbar(toolbar);
        Button logo = toolbar.logoButton();
        Screens.getWidgets(screen).add(logo);
        ScreenEvents.beforeExtract(screen).register((rendered, flush, mouseX, mouseY, partialTick) ->
            logo.setY(toolbar.logoTop(toolbar.layout())));
        ScreenEvents.afterExtract(screen).register((rendered, flush, mouseX, mouseY, partialTick) ->
            toolbar.renderEmptySlotTooltip(flush, mouseX, mouseY));
    }

    private int logoTop(Layout layout) {
        int rackHeight = layout == null ? BUTTON_HEIGHT : layout.rows() * layout.cell();
        return bottom - (Math.max(BUTTON_HEIGHT, rackHeight) + BUTTON_HEIGHT) / 2;
    }

    private Button logoButton() {
        Component message = Component.translatable("lithotheca.open");
        Button logo = new Button(left, logoTop(layout()), BUTTON_WIDTH, BUTTON_HEIGHT, message,
            button -> client.gui.setScreen(new LithothecaScreen(screen)), text -> text.get()) {
            @Override
            protected void extractContents(GuiGraphicsExtractor flush, int mouseX, int mouseY, float partialTick) {
                int center = getX() + width / 2;
                if (theme.drawPlaque(flush, center, getY(), width, height)) {
                    if (isHovered() || isFocused()) {
                        flush.outline(getX(), getY(), width, height, LithothecaTheme.BRONZE);
                    }
                    return;
                }
                theme.control(flush, getX(), getY(), width, height, isHovered() || isFocused(), false, true);
                theme.drawName(flush, client.font, getMessage(), getX() + 1, getY(), width - 2, height,
                    LithothecaTheme.CONTROL_TEXT, true);
            }
        };
        logo.setTooltip(Tooltip.create(Component.translatable("key.lithotheca.open")
                .append(" (").append(Component.keybind("key.lithotheca.open")).append(")")));
        return logo;
    }

    public void renderSlots(GuiGraphicsExtractor flush, int mouseX, int mouseY) {
        Layout layout = layout();
        if (layout == null) {
            return;
        }
        int hover = layout.slotAt(mouseX, mouseY);
        Set<Slot> dragSlots = bounds.lithotheca$getCursorDragSlots();
        ItemStack cursor = screen.getMenu().getCarried();
        boolean dragging = bounds.lithotheca$isCursorDragging() && !cursor.isEmpty();
        for (int index = 0; index < layout.slots(); index++) {
            int x = layout.left() + index % layout.columns() * layout.cell();
            int y = layout.top() + index / layout.columns() * layout.cell();
            int size = layout.cell() - 1;
            Slot slot = actions.extraSlot(ClientRack.NATIVE_SLOTS + index);
            ItemStack stack = slot.getItem();
            boolean preview = dragging && dragSlots.contains(slot) && slot.mayPlace(cursor)
                && AbstractContainerMenu.canItemQuickReplace(slot, cursor, true);
            if (preview && dragSlots.size() > 1) {
                int count = AbstractContainerMenu.getQuickCraftPlaceCount(dragSlots.size(), bounds.lithotheca$getHeldButtonType(), cursor);
                stack = cursor.copyWithCount(Math.min(stack.getCount() + count, slot.getMaxStackSize(cursor)));
            }
            boolean highlight = index == hover || preview;
            flush.fill(x, y, x + size, y + size, highlight ? LithothecaTheme.SELECTED : LithothecaTheme.INSET);
            flush.outline(x, y, size, size, highlight ? LithothecaTheme.BRONZE : LithothecaTheme.MUTED);
            if (!stack.isEmpty()) {
                flush.pose().pushMatrix();
                flush.pose().translate(x + 1, y + 1);
                float scale = (size - 2) / 16f;
                flush.pose().scale(scale, scale);
                flush.item(stack, 0, 0);
                if (layout.cell() >= 14) {
                    flush.itemDecorations(client.font, stack, 0, 0);
                }
                flush.pose().popMatrix();
            }
        }
    }

    private void renderEmptySlotTooltip(GuiGraphicsExtractor flush, int mouseX, int mouseY) {
        int index = cellAt(mouseX, mouseY);
        if (index >= 0 && screen.getMenu().getCarried().isEmpty()
            && ClientRack.stack(ClientRack.NATIVE_SLOTS + index).isEmpty()) {
            Component label = Component.translatable("screen.lithotheca.creative_slot", ClientRack.NATIVE_SLOTS + index + 1);
            flush.setTooltipForNextFrame(client.font, label, mouseX, mouseY);
        }
    }

    public @Nullable Slot slotAt(double mouseX, double mouseY) {
        int index = ClientRack.creativeEditingAvailable() ? cellAt(mouseX, mouseY) : -1;
        return index < 0 ? null : actions.extraSlot(ClientRack.NATIVE_SLOTS + index);
    }

    public boolean containsSlot(double mouseX, double mouseY) {
        return cellAt(mouseX, mouseY) >= 0;
    }

    private int cellAt(double mouseX, double mouseY) {
        Layout layout = layout();
        return layout == null ? -1 : layout.slotAt(mouseX, mouseY);
    }

    public boolean handleSlotAction(@Nullable Slot slot, int slotId, int button, ContainerInput type,
                                    boolean inventoryTab, @Nullable Slot deleteSlot) {
        if (type == ContainerInput.QUICK_CRAFT) {
            int stage = AbstractContainerMenu.getQuickcraftHeader(button);
            if (stage == 0) {
                rackQuickCraft = bounds.lithotheca$getCursorDragSlots().stream().anyMatch(actions::isExtra);
            }
            if (rackQuickCraft) {
                if (stage == 2) {
                    rackQuickCraft = false;
                }
                actions.handle(slot, slotId, button, type, inventoryTab, deleteSlot);
                return true;
            }
            return false;
        }
        if (actions.isExtra(slot)) {
            actions.handle(slot, slotId, button, type, inventoryTab, deleteSlot);
            return true;
        }
        boolean clearTrash = inventoryTab && slot != null && slot == deleteSlot && type == ContainerInput.QUICK_MOVE;
        return (type == ContainerInput.PICKUP_ALL || clearTrash)
            && actions.handle(slot, slotId, button, type, inventoryTab, deleteSlot);
    }

    public void reset() {
        rackQuickCraft = false;
        actions.reset();
    }

    private Layout layout() {
        return layout(left, bottom, rackWidth, ClientRack.capacity());
    }

    static Layout layout(int left, int bottom, int rackWidth, int slots) {
        if (slots == 0) {
            return null;
        }
        int rows = slots > ClientRack.NATIVE_SLOTS && bottom >= 2 * MAX_CELL ? 2 : 1;
        int columns = (slots + rows - 1) / rows;
        int cell = Math.min(MAX_CELL, rackWidth / columns);
        return cell < 5 ? null : new Layout(left + BUTTON_WIDTH + 5, bottom - rows * cell, slots, columns, rows, cell);
    }

    record Layout(int left, int top, int slots, int columns, int rows, int cell) {
        int slotAt(double x, double y) {
            if (x < left || y < top || x >= left + columns * cell || y >= top + rows * cell) {
                return -1;
            }
            int index = ((int) y - top) / cell * columns + ((int) x - left) / cell;
            return index < slots ? index : -1;
        }
    }
}
