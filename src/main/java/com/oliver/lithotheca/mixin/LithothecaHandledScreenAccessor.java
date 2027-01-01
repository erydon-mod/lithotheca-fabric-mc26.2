package com.oliver.lithotheca.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Set;

@Mixin(AbstractContainerScreen.class)
public interface LithothecaHandledScreenAccessor {
    @Accessor("leftPos")
    int lithotheca$getLeft();

    @Accessor("topPos")
    int lithotheca$getTop();

    @Accessor("imageWidth")
    int lithotheca$getBackgroundWidth();

    @Accessor("quickCraftSlots")
    Set<net.minecraft.world.inventory.Slot> lithotheca$getCursorDragSlots();

    @Accessor("isQuickCrafting")
    boolean lithotheca$isCursorDragging();

    @Accessor("quickCraftingType")
    int lithotheca$getHeldButtonType();
}
