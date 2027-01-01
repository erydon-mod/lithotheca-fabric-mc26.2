package com.oliver.lithotheca.client.screen;

import com.oliver.lithotheca.client.ClientRack;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.network.chat.Component;

final class LithothecaSettingsScreen extends Screen {
    private static final int MAX_EXTRA_SLOTS = 18;
    private static final int PANEL_HEIGHT = 142;

    private final Screen parent;
    private int pending;
    private int panelLeft;
    private int panelTop;
    private int panelWidth;
    private LithothecaTheme theme;

    LithothecaSettingsScreen(Screen parent) {
        super(Component.translatable("screen.lithotheca.settings"));
        this.parent = parent;
        this.pending = ClientRack.preferredCapacity();
    }

    @Override
    protected void init() {
        theme = new LithothecaTheme(minecraft);
        panelWidth = Math.min(width - 28, 270);
        panelLeft = (width - panelWidth) / 2;
        panelTop = (height - PANEL_HEIGHT) / 2;

        int sliderWidth = panelWidth - 42;
        int sliderX = (width - sliderWidth) / 2;
        addRenderableWidget(new AbstractSliderButton(sliderX, panelTop + 58, sliderWidth, 22,
                slotsText(), (double) pending / MAX_EXTRA_SLOTS) {
            @Override
            protected void updateMessage() {
                setMessage(Component.translatable("screen.lithotheca.extra_slots", (int) Math.round(value * MAX_EXTRA_SLOTS)));
            }

            @Override
            protected void applyValue() {
                pending = (int) Math.round(value * MAX_EXTRA_SLOTS);
            }

            @Override
            public void extractWidgetRenderState(GuiGraphicsExtractor flush, int mouseX, int mouseY, float partialTick) {
                theme.slider(flush, font, getMessage(), getX(), getY(), width, height, value,
                        isMouseOver(mouseX, mouseY) || isFocused());
            }
        }).setTooltip(Tooltip.create(Component.translatable("screen.lithotheca.hint.extra_slots")));
        int buttonWidth = Math.min(92, panelWidth / 2 - 14);
        addRenderableWidget(theme.new Button(font, width / 2 - buttonWidth - 3, panelTop + 111,
                buttonWidth, 18, Component.translatable("gui.done"), button -> {
                    ClientRack.setPreferredCapacity(pending);
                    onClose();
                })).setHelp(Component.translatable("screen.lithotheca.hint.save_slots"));
        addRenderableWidget(theme.new Button(font, width / 2 + 3, panelTop + 111,
                buttonWidth, 18, Component.translatable("gui.cancel"), button -> onClose()))
                .setHelp(Component.translatable("screen.lithotheca.hint.cancel_slots"));
    }

    private Component slotsText() {
        return Component.translatable("screen.lithotheca.extra_slots", pending);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor flush, int mouseX, int mouseY, float partialTick) {
        theme.backdrop(flush, width, height);
        theme.panel(flush, panelLeft, panelTop, panelWidth, PANEL_HEIGHT);
        theme.heading(flush, font, Component.translatable("screen.lithotheca.title"), panelLeft + 15, panelTop + 10, panelWidth - 30, 30);
        Component properties = LithothecaTheme.fit(font, theme.branded(title), panelWidth - 30);
        flush.text(font, properties, (width - font.width(properties)) / 2,
                panelTop + 44, LithothecaTheme.INK, false);
        flush.textWithWordWrap(font, Component.translatable("screen.lithotheca.extra_slots_hint"),
                panelLeft + 17, panelTop + 88, panelWidth - 34, LithothecaTheme.MUTED);
        super.extractRenderState(flush, mouseX, mouseY, partialTick);
    }

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.gui.setScreen(parent);
    }
}
