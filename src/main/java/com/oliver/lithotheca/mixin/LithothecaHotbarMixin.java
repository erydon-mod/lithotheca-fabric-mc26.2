package com.oliver.lithotheca.mixin;

import com.oliver.lithotheca.client.AxiomCompat;
import com.oliver.lithotheca.client.ClientRack;
import com.oliver.lithotheca.client.HotbarLayout;
import net.minecraft.client.Minecraft;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.gui.Hud;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import static com.oliver.lithotheca.client.HotbarLayout.CELL;

// Run after Axiom has drawn its builder slot, before replacing the vanilla hotbar.
@Mixin(value = Hud.class, priority = 1100)
public abstract class LithothecaHotbarMixin {
    private static final Identifier HOTBAR = Identifier.withDefaultNamespace("hud/hotbar");
    private static final Identifier SELECTION = Identifier.withDefaultNamespace("hud/hotbar_selection");
    private static final Identifier OFFHAND_LEFT = Identifier.withDefaultNamespace("hud/hotbar_offhand_left");
    private static final Identifier OFFHAND_RIGHT = Identifier.withDefaultNamespace("hud/hotbar_offhand_right");

    @Shadow
    private void extractSlot(GuiGraphicsExtractor context, int x, int y, DeltaTracker delta, Player player,
                                  ItemStack stack, int seed) {
        throw new AssertionError();
    }

    @Inject(method = "extractItemHotbar", at = @At("HEAD"), cancellable = true)
    private void lithotheca$drawHotbar(GuiGraphicsExtractor context, DeltaTracker delta, CallbackInfo callback) {
        Minecraft client = Minecraft.getInstance();
        if (!HotbarLayout.drawsExtendedBar(client)) {
            return;
        }
        Player player = client.player;
        int total = ClientRack.NATIVE_SLOTS + ClientRack.capacity();
        int selected = ClientRack.selected();
        int right = total * CELL / 2 + 1;
        int left = -right;
        int y = -22;
        float scale = HotbarLayout.scale(client, context.guiWidth(), total);
        context.pose().pushMatrix();
        int bottom = context.guiHeight() - HotbarLayout.bottomInset(client.gui.screen());
        context.pose().translate(context.guiWidth() / 2, bottom);
        context.pose().scale(scale, scale);

        context.blitSprite(RenderPipelines.GUI_TEXTURED, HOTBAR, 182, 22, 0, 0, left, y, 1, 22);
        for (int slot = 0; slot < total; slot++) {
            context.blitSprite(RenderPipelines.GUI_TEXTURED, HOTBAR, 182, 22, 1, 0, left + 1 + slot * CELL, y, CELL, 22);
        }
        context.blitSprite(RenderPipelines.GUI_TEXTURED, HOTBAR, 182, 22, 181, 0, right - 1, y, 1, 22);
        if (!AxiomCompat.builderSlotActive()) {
            context.blitSprite(RenderPipelines.GUI_TEXTURED, SELECTION, left - 1 + selected * CELL, y - 1, 24, 23);
        }

        for (int slot = 0; slot < total; slot++) {
            extractSlot(context, left + 3 + slot * CELL, y + 3, delta, player, ClientRack.stack(slot), slot + 1);
        }
        ItemStack offhand = player.getOffhandItem();
        if (!offhand.isEmpty()) {
            boolean leftArm = player.getMainArm().getOpposite() == HumanoidArm.LEFT;
            int x = leftArm ? left - 29 : right;
            context.blitSprite(RenderPipelines.GUI_TEXTURED, leftArm ? OFFHAND_LEFT : OFFHAND_RIGHT, x, y - 1, 29, 24);
            extractSlot(context, x + (leftArm ? 3 : 10), y + 3, delta, player, offhand, total + 1);
        }
        context.pose().popMatrix();
        callback.cancel();
    }
}
