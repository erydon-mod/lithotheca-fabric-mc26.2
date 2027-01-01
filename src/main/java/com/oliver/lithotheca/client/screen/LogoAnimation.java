package com.oliver.lithotheca.client.screen;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.oliver.lithotheca.Lithotheca;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.resources.Identifier;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.Util;

import java.io.IOException;

record LogoAnimation(Identifier texture, int frameWidth, int frameHeight, int columns,
                     int frameCount, int fps, int textureWidth, int textureHeight) {
    private static final Identifier PLAQUE = Lithotheca.id("textures/gui/lithotheca-logo-gui.png");
    private static final Identifier PLAQUE_LAYOUT = Lithotheca.id("textures/gui/lithotheca-logo-gui.json");

    static LogoAnimation plaque(ResourceManager resources) {
        var layout = resources.getResource(PLAQUE_LAYOUT);
        if (layout.isEmpty() || resources.getResource(PLAQUE).isEmpty()) {
            return null;
        }
        try (var reader = layout.get().openAsReader()) {
            JsonObject data = JsonParser.parseReader(reader).getAsJsonObject();
            return checked(new LogoAnimation(PLAQUE, GsonHelper.getAsInt(data, "frame_width"),
                GsonHelper.getAsInt(data, "frame_height"), GsonHelper.getAsInt(data, "columns"),
                GsonHelper.getAsInt(data, "frames"), GsonHelper.getAsInt(data, "fps"),
                GsonHelper.getAsInt(data, "texture_width"), GsonHelper.getAsInt(data, "texture_height")));
        } catch (IOException | RuntimeException exception) {
            Lithotheca.LOGGER.debug("Could not read the animated plaque layout", exception);
            return null;
        }
    }

    private static LogoAnimation checked(LogoAnimation animation) {
        int textureLimit = 16384;
        if (animation.frameWidth <= 0 || animation.frameHeight <= 0 || animation.columns <= 0
            || animation.frameCount <= 0 || animation.fps <= 0 || animation.fps > 60
            || animation.textureWidth <= 0 || animation.textureWidth > textureLimit
            || animation.textureHeight <= 0 || animation.textureHeight > textureLimit
            || (long) animation.columns * animation.frameWidth != animation.textureWidth
            || animation.textureHeight % animation.frameHeight != 0
            || (long) animation.columns * (animation.textureHeight / animation.frameHeight) < animation.frameCount) {
            return null;
        }
        return animation;
    }

    void flush(GuiGraphicsExtractor flush, int x, int y, int width, int height) {
        int frame = (int) ((Util.getMillis() * fps / 1_000L) % frameCount);



        flush.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, texture, x, y, (float) ((frame % columns) * frameWidth), (float) ((frame / columns) * frameHeight), width, height, frameWidth, frameHeight, textureWidth, textureHeight);

    }

    void drawCentered(GuiGraphicsExtractor flush, int center, int top, int maxWidth, int maxHeight) {
        int width = Math.min(maxWidth, maxHeight * frameWidth / frameHeight);
        int height = Math.max(1, width * frameHeight / frameWidth);
        flush(flush, center - width / 2, top, width, height);
    }
}
