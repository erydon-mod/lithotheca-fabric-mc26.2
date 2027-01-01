package com.oliver.lithotheca.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

final class LithothecaTheme {
    static final int INK = 0xff201c18;
    static final int MUTED = 0xff504335;
    static final int BRONZE = 0xffa77c4b;
    static final int INSET = 0xffd9c9ae;
    static final int SELECTED = 0xffd8bd92;
    static final int CONTROL_TEXT = 0xfff8f3e8;
    static final int DROPDOWN_SCROLLBAR_WIDTH = 8;
    private static final int LIGHT_BRONZE = 0xffe1c995;

    private static final Identifier CINZEL = Identifier.fromNamespaceAndPath("erydon", "cinzel");
    private static final Identifier CINZEL_RESOURCE = Identifier.fromNamespaceAndPath("erydon", "font/cinzel.json");
    private static final Identifier MARBLE = Identifier.fromNamespaceAndPath("erydon", "textures/gui/glacium_config_background.png");
    private static final Identifier NERIUM = Identifier.fromNamespaceAndPath("erydon", "textures/gui/nerium_control_background.png");
    private static final Identifier PORTORIUM = Identifier.fromNamespaceAndPath("erydon", "textures/gui/portorium_control_background.png");
    private static final Identifier PORTORIUM_FRAME = Identifier.fromNamespaceAndPath("erydon", "textures/gui/portorium_control_frame.png");
    private static final Identifier SLIDER_HANDLE = Identifier.fromNamespaceAndPath("erydon", "textures/gui/slider_handle_slim.png");

    private final boolean marble;
    private final boolean cinzel;
    private final boolean backdrop;
    private final boolean controls;
    private final boolean frame;
    private final boolean sliderHandle;
    private final LogoAnimation plaque;

    LithothecaTheme(Minecraft client) {
        var resources = client.getResourceManager();
        marble = resources.getResource(MARBLE).isPresent();
        cinzel = resources.getResource(CINZEL_RESOURCE).isPresent();
        backdrop = resources.getResource(NERIUM).isPresent();
        controls = resources.getResource(PORTORIUM).isPresent();
        frame = resources.getResource(PORTORIUM_FRAME).isPresent();
        sliderHandle = resources.getResource(SLIDER_HANDLE).isPresent();
        plaque = LogoAnimation.plaque(resources);
    }

    void backdrop(GuiGraphicsExtractor flush, int width, int height) {
        if (backdrop) {
            crop(flush, NERIUM, 0, 0, width, height, 0, 0, 1024, 1024, 1024, 1024);
            flush.fill(0, 0, width, height, 0xe4000000);
        } else {
            flush.fill(0, 0, width, height, 0xff201914);
        }
    }

    void heading(GuiGraphicsExtractor flush, Font renderer, Component title, int left, int top, int width, int height) {
        if (drawPlaque(flush, left + width / 2, top, Math.min(144, width), height)) {
            return;
        }
        drawName(flush, renderer, title, left, top, width, height, INK, false);
    }

    void drawName(GuiGraphicsExtractor flush, Font renderer, Component name, int left, int top, int width, int height,
                  int color, boolean shadow) {
        Component label = branded(name);
        int labelWidth = renderer.width(label);
        if (labelWidth <= width) {
            flush.text(renderer, label, left + (width - labelWidth) / 2, textY(top, height), color, shadow);
            return;
        }
        // Keep the full name when the plaque is unavailable. The picker has room for two
        // lines in the standard font. A toolbar button needs the name on one line.
        var lines = renderer.split(name, Math.max(1, width));
        if (lines.size() * renderer.lineHeight <= height) {
            int y = top + (height - lines.size() * renderer.lineHeight) / 2;
            for (var line : lines) {
                flush.text(renderer, line, left + (width - renderer.width(line)) / 2, y, color, shadow);
                y += renderer.lineHeight;
            }
            return;
        }
        // An unusually wide replacement font can still exceed the available height.
        float scale = Math.min(1f, (float) width / Math.max(1, renderer.width(name)));
        flush.pose().pushMatrix();
        flush.pose().translate(left, top + (height - renderer.lineHeight * scale) / 2f);
        flush.pose().scale(scale, scale);
        flush.text(renderer, name, 0, 0, color, shadow);
        flush.pose().popMatrix();
    }

    boolean drawPlaque(GuiGraphicsExtractor flush, int center, int top, int width, int height) {
        if (plaque == null) {
            return false;
        }
        plaque.drawCentered(flush, center, top, width, height);
        return true;
    }

    void panel(GuiGraphicsExtractor flush, int left, int top, int width, int height) {
        flush.fill(left - 3, top + 2, left + width + 3, top + height + 4, 0x88000000);
        flush.fill(left, top, left + width, top + height, 0xfff1e6d4);
        if (marble) {
            slices(flush, MARBLE, left, top, width, height, 720, 376, 12, 6, true);
        }
        flush.outline(left, top, width, height, INK);
        flush.outline(left + 2, top + 2, width - 4, height - 4, BRONZE);
    }

    void inset(GuiGraphicsExtractor flush, int left, int top, int width, int height) {
        if (width <= 0 || height <= 0) return;
        flush.fill(left, top, left + width, top + height, 0x9f806547);
        flush.fill(left + 2, top + 2, left + width - 2, top + height - 2, 0xe3d6c5a9);
        flush.outline(left, top, width, height, MUTED);
    }

    void dropdownPanel(GuiGraphicsExtractor flush, int x, int top, int width, int height) {
        flush.fill(x + 2, top + 2, x + width + 2, top + height + 2, 0x99000000);
        flush.fill(x, top, x + width, top + height, 0xfff0e2cb);
        flush.outline(x, top, width, height, BRONZE);
    }

    void dropdownScrollbar(GuiGraphicsExtractor flush, int right, int top, int height, int first, int rows, int options) {
        if (options <= rows) return;
        int left = right - DROPDOWN_SCROLLBAR_WIDTH;
        int thumbHeight = dropdownThumbHeight(height, rows, options);
        int thumbTop = top + Math.round((height - thumbHeight) * (first / (float) (options - rows)));
        flush.fill(left + 1, top, right - 2, top + height, INSET);
        flush.fill(left + 1, thumbTop, right - 2, thumbTop + thumbHeight, MUTED);
    }

    static int dropdownScrollTo(double mouseY, int top, int height, int rows, int options) {
        int thumbHeight = dropdownThumbHeight(height, rows, options);
        int move = (int) Math.round((mouseY - top - thumbHeight / 2.0) * (options - rows) / (height - thumbHeight));
        return Math.clamp(move, 0, options - rows);
    }

    private static int dropdownThumbHeight(int height, int rows, int options) {
        return Math.max(6, height * rows / options);
    }

    void control(GuiGraphicsExtractor flush, int x, int y, int width, int height, boolean highlighted, boolean selected, boolean enabled) {
        flush.fill(x, y, x + width, y + height, 0xff493421);
        if (controls) {
            int sampleWidth = Math.min(1024, width * 4);
            int sampleHeight = Math.min(1024, height * 4);
            int sourceX = Math.floorMod(x * 13 + y * 7, 1025 - sampleWidth);
            int sourceY = Math.floorMod(x * 5 + y * 17, 1025 - sampleHeight);
            flush.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, PORTORIUM, x, y, (float) sourceX, (float) sourceY, width, height, sampleWidth, sampleHeight, 1024, 1024);
        }
        int shade = enabled ? highlighted ? 0x4c000000 : 0x77000000 : 0x9f000000;
        flush.fill(x, y, x + width, y + height, shade);
        if (frame) {


            slices(flush, PORTORIUM_FRAME, x, y, width, height, 128, 80, 16, 4, false);

        } else {
            flush.outline(x, y, width, height, BRONZE);
        }
        if (selected) {
            flush.fill(x + 2, y + 2, x + width - 2, y + height - 2, 0x32e5a01d);
            flush.outline(x + 1, y + 1, width - 2, height - 2, LIGHT_BRONZE);
        }
    }

    void slider(GuiGraphicsExtractor flush, Font renderer, Component message, int x, int y, int width, int height,
                double value, boolean highlighted) {
        control(flush, x, y, width, height, highlighted, false, true);
        int knobX = x + 5 + (int) Math.round((width - 10) * value);
        int handleTop = y + (height - 11) / 2;
        if (sliderHandle) {


            flush.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, SLIDER_HANDLE, knobX - 3, handleTop, 0f, 0f, 5, 11, 18, 40, 18, 40);

        } else {
            flush.fill(knobX - 2, handleTop, knobX + 3, handleTop + 11, LIGHT_BRONZE);
        }
        Component label = fit(renderer, branded(message), width - 20);
        int labelY = textY(y, height);
        int labelX = x + (width - renderer.width(label)) / 2;
        flush.text(renderer, label, labelX, labelY, CONTROL_TEXT);
    }

    private static void slices(GuiGraphicsExtractor flush, Identifier texture, int x, int y, int width, int height,
                               int textureWidth, int textureHeight, int sourceBorder, int border, boolean fillCenter) {
        int edgeX = Math.min(border, width / 2);
        int edgeY = Math.min(border, height / 2);
        for (int row = 0; row < 3; row++) {
            int top = row == 0 ? y : row == 1 ? y + edgeY : y + height - edgeY;
            int h = row == 1 ? height - edgeY * 2 : edgeY;
            int v = row == 0 ? 0 : row == 1 ? sourceBorder : textureHeight - sourceBorder;
            int sourceHeight = row == 1 ? textureHeight - sourceBorder * 2 : sourceBorder;
            for (int column = 0; column < 3; column++) {
                int left = column == 0 ? x : column == 1 ? x + edgeX : x + width - edgeX;
                int w = column == 1 ? width - edgeX * 2 : edgeX;
                int u = column == 0 ? 0 : column == 1 ? sourceBorder : textureWidth - sourceBorder;
                int sourceWidth = column == 1 ? textureWidth - sourceBorder * 2 : sourceBorder;
                if (w <= 0 || h <= 0) continue;
                if (row == 1 && column == 1) {
                    if (fillCenter) crop(flush, texture, left, top, w, h, u, v, sourceWidth, sourceHeight, textureWidth, textureHeight);
                } else {
                    flush.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, texture, left, top, (float) u, (float) v, w, h, sourceWidth, sourceHeight, textureWidth, textureHeight);
                }
            }
        }
    }

    private static void crop(GuiGraphicsExtractor flush, Identifier texture, int x, int y, int width, int height,
                             int u, int v, int regionWidth, int regionHeight, int textureWidth, int textureHeight) {
        if (width <= 0 || height <= 0) return;
        float ratio = width / (float) height;
        int sourceWidth = Math.max(1, Math.min(regionWidth, Math.round(regionHeight * ratio)));
        int sourceHeight = Math.max(1, Math.min(regionHeight, Math.round(regionWidth / ratio)));
        flush.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, texture, x, y, u + (regionWidth - sourceWidth) / 2f, v + (regionHeight - sourceHeight) / 2f, width, height, sourceWidth, sourceHeight, textureWidth, textureHeight);
    }

    Component branded(Component text) {
        return cinzel ? text.copy().withStyle(style -> style.withFont(new net.minecraft.network.chat.FontDescription.Resource(CINZEL))) : text;
    }

    private int textY(int y, int height) {
        // The visible Cinzel capitals sit above the nominal Minecraft line box.
        return y + Math.max(1, (height - 9) / 2 + (cinzel ? 4 : 1));
    }

    static Component fit(Font renderer, Component text, int room) {
        if (renderer.width(text) <= room) return text;
        Component ellipsis = Component.literal("…").setStyle(text.getStyle());
        int width = room - renderer.width(ellipsis);
        if (width < 1) return Component.empty();
        return Component.literal(renderer.substrByWidth(text, width).getString() + "…").setStyle(text.getStyle());
    }

    final class Button extends net.minecraft.client.gui.components.Button {
        private final Font renderer;
        boolean selected;
        boolean dropdown;

        Button(Font renderer, int x, int y, int width, int height, Component message, OnPress action) {
            super(x, y, width, height, message, action, DEFAULT_NARRATION);
            this.renderer = renderer;
        }

        // Keep the full label visible even when the button is too narrow to draw it.
        void setHelp(Component help) {
            setTooltip(Tooltip.create(getMessage().copy().append("\n").append(help)));
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor flush, int mouseX, int mouseY, float partialTick) {
            control(flush, getX(), getY(), width, height, isHovered() || isFocused(), selected, active || selected);
            int labelWidth = dropdown ? width - 14 : width;
            Component label = fit(renderer, branded(getMessage()), labelWidth - 10);
            int x = getX() + (labelWidth - renderer.width(label)) / 2;
            int y = textY(getY(), height);
            int color = active || selected ? CONTROL_TEXT : 0xffc6bda9;
            flush.text(renderer, label, x, y, color);
            if (dropdown) {
                int center = getX() + width - 11;
                int top = getY() + (height - 3) / 2;
                for (int row = 0; row < 3; row++) {
                    int half = selected ? row : 2 - row;
                    flush.fill(center - half, top + row, center + half + 1, top + row + 1, color);
                }
            }
        }
    }
}
