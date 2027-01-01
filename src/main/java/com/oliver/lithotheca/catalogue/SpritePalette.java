package com.oliver.lithotheca.catalogue;

import com.oliver.lithotheca.mixin.LithothecaSpriteContentsAccessor;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.model.geom.builders.UVPair;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.SpriteContents;

import java.util.HashMap;
import java.util.Map;

/** Reads the already decoded atlas images on the client thread. Never owns or closes them. */
final class SpritePalette {
    static final long WHOLE = -1L;
    private static final int GRID = 32;
    private static final int MAX_FRAMES = 4;
    private final Map<SampleKey, ColourSamples> samples = new HashMap<>();

    ColourSamples colours(TextureAtlasSprite sprite, int tint, long region) {
        var key = new SampleKey(sprite.contents(), tint, region);
        return samples.computeIfAbsent(key, SpritePalette::sample);
    }

    private static ColourSamples sample(SampleKey key) {
        SpriteContents sprite = key.sprite();
        NativeImage image = ((LithothecaSpriteContentsAccessor) sprite).lithotheca$getImage();
        int width = sprite.width();
        int height = sprite.height();
        if (image == null || image.format() != NativeImage.Format.RGBA) return new ColourSamples();
        int[] frames = width == image.getWidth() && height == image.getHeight()
                ? new int[]{0} : sprite.getUniqueFrames().toIntArray();
        return sample(image, width, height, frames, key.tint(), key.region());
    }

    static ColourSamples sample(NativeImage image, int width, int height, int[] frames, int tint, long region) {
        ColourSamples result = new ColourSamples();
        int columns = image.getWidth() / width;
        int rows = image.getHeight() / height;
        int frameCount = Math.min(frames.length, MAX_FRAMES);
        for (int i = 0; i < frameCount; i++) {
            int frame = frames[frameCount == 1 ? 0 : i * (frames.length - 1) / (frameCount - 1)];
            if (frame < 0 || frame >= columns * rows) continue;
            int left = frame % columns * width;
            int top = frame / columns * height;
            // Divide one tile's sample budget across the frames. An animated decal should carry
            // the same weight as a still decal of the same size when it is combined with foliage.
            for (int y = 0; y < GRID; y++) {
                int sy = top + ((2 * y + 1) * height) / (2 * GRID);
                for (int x = (i + y) % frameCount; x < GRID; x += frameCount) {
                    if (region != WHOLE && (region & (1L << ((y / 4) * 8 + x / 4))) == 0) continue;
                    int sx = left + ((2 * x + 1) * width) / (2 * GRID);
                    int argb = image.getPixel(sx, sy);
                    int red = ((argb >>> 16) & 255) * ((tint >>> 16) & 255) / 255;
                    int green = ((argb >>> 8) & 255) * ((tint >>> 8) & 255) / 255;
                    int blue = (argb & 255) * (tint & 255) / 255;
                    result.add((argb & 0xff000000) | (red << 16) | (green << 8) | blue);
                }
            }
        }
        return result;
    }

    /** Track which eighths of this sprite the model actually uses, especially for texture sheets. */
    static long region(BakedQuad quad) {
        TextureAtlasSprite sprite = quad.materialInfo().sprite();
        float scaleU = 16f / (sprite.getU1() - sprite.getU0());
        float scaleV = 16f / (sprite.getV1() - sprite.getV0());
        float minX = 16, minY = 16, maxX = 0, maxY = 0;
        for (int i = 0; i < BakedQuad.VERTEX_COUNT; i++) {
            long uv = quad.packedUV(i);
            float u = (UVPair.unpackU(uv) - sprite.getU0()) * scaleU;
            float v = (UVPair.unpackV(uv) - sprite.getV0()) * scaleV;
            minX = Math.min(minX, u);
            minY = Math.min(minY, v);
            maxX = Math.max(maxX, u);
            maxY = Math.max(maxY, v);
        }
        return region(minX, minY, maxX, maxY);
    }

    static long region(float minX, float minY, float maxX, float maxY) {
        int left = Math.max(0, Math.min(7, (int) Math.floor(minX / 2)));
        int top = Math.max(0, Math.min(7, (int) Math.floor(minY / 2)));
        int right = Math.max(left + 1, Math.min(8, (int) Math.ceil(maxX / 2)));
        int bottom = Math.max(top + 1, Math.min(8, (int) Math.ceil(maxY / 2)));
        long row = ((1L << (right - left)) - 1) << left;
        long mask = 0;
        for (int y = top; y < bottom; y++) mask |= row << (y * 8);
        return mask;
    }

    private record SampleKey(SpriteContents sprite, int tint, long region) {}
}
