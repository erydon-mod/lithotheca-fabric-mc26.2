package com.oliver.lithotheca.catalogue;

import net.minecraft.server.Bootstrap;
import net.minecraft.SharedConstants;
import net.minecraft.world.level.block.Block;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.SimpleModelWrapper;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.dispatch.SingleVariant;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.client.resources.model.sprite.SpriteId;
import org.joml.Vector3f;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.Identifier;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.Function;

import static com.oliver.lithotheca.catalogue.BlockColour.*;
import static org.junit.jupiter.api.Assertions.*;

class SpritePaletteTest {
    @Test
    void animatedFramesRespectSheetLayoutTransparencyAndTint() {
        try (NativeImage sheet = new NativeImage(4, 4, false)) {
            for (int y = 0; y < 4; y++) {
                for (int x = 0; x < 4; x++) {
                    int abgr = y < 2 ? 0xff00ffff : x < 2 ? 0xffff0000 : 0x000000ff;
                    sheet.setPixelABGR(x, y, abgr);
                }
            }
            ColourSamples palette = SpritePalette.sample(sheet, 2, 2, new int[]{2, 3}, 0xffffff, SpritePalette.WHOLE);
            assertEquals(BLUE.bit(), palette.mask("test:flower"));
            ColourSamples tinted = SpritePalette.sample(sheet, 2, 2, new int[]{0}, 0x00ff00, SpritePalette.WHOLE);
            assertEquals(GREEN.bit(), tinted.mask("test:flower"));
        }
    }

    @Test
    void bakedModelUsesThePaintedSectionsAndEachFacesOwnTint() {
        var sheet = new NativeImage(16, 16, false);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) sheet.setPixelABGR(x, y, x < 8 ? 0xffffffff : 0xffff0000);
        }
        try (var contents = new SpriteContents(Identifier.fromNamespaceAndPath("test", "atlas_tile"), new FrameSize(16, 16),
                sheet)) {
            TextureAtlasSprite sprite = new TestSprite(contents);
            var faces = new QuadCollection.Builder()
                    .addCulledFace(Direction.UP, quad(sprite, 0, 8, 1))
                    .addUnculledFace(quad(sprite, 0, 8, 0))
                    .build();
            var model = new SingleVariant(new SimpleModelWrapper(faces, false, new Material.Baked(sprite, false)));
            ColourSamples samples = new ColourSamples();
            BlockColours.addModel(model, index -> index == 1 ? 0xdc2d28 : 0x2b9949, samples);
            // Blue is on this atlas tile too, but neither face uses that area.
            assertEquals(GREEN.bit() | RED.bit(), samples.mask("test:flower"));
        }
    }

    @Test
    void bedsBoxesAndBannersUseTheirRenderedDyeInsteadOfTheGenericParticle() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        try (var white = solidSprite(0xffffffff); var red = solidSprite(0xff2020dd);
             var blue = solidSprite(0xffdd4420)) {
            Function<SpriteId, TextureAtlasSprite> atlases = id -> {
                String path = id.texture().getPath();
                if (path.endsWith("red") || path.endsWith("red_bed_foot_up")) return new TestSprite(red);
                if (path.endsWith("blue") || path.endsWith("blue_bed_foot_up")) return new TestSprite(blue);
                assertEquals("entity/banner/base", path);
                return new TestSprite(white);
            };
            for (Block block : List.of(cloth("red_bed"), cloth("red_banner"), cloth("red_shulker_box"))) {
                ColourSamples sample = new ColourSamples();
                BlockColours.addVanillaEntity(block.defaultBlockState(), atlases, sample);
                assertEquals(RED.bit(), sample.mask("test:cloth"));
            }
            for (Block block : List.of(cloth("blue_bed"), cloth("blue_banner"), cloth("blue_shulker_box"))) {
                ColourSamples sample = new ColourSamples();
                BlockColours.addVanillaEntity(block.defaultBlockState(), atlases, sample);
                assertEquals(BLUE.bit(), sample.mask("test:cloth"));
            }
        }
    }

    private static Block cloth(String id) {
        return BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(id));
    }

    private static SpriteContents solidSprite(int colour) {
        var image = new NativeImage(1, 1, false);
        image.setPixelABGR(0, 0, colour);
        return new SpriteContents(Identifier.fromNamespaceAndPath("test", "cloth"), new FrameSize(1, 1), image);
    }

    private static BakedQuad quad(TextureAtlasSprite sprite, int minU, int maxU, int tint) {
        float left = sprite.getU(minU / 16f), right = sprite.getU(maxU / 16f);
        float top = sprite.getV0(), bottom = sprite.getV1();
        var material = new BakedQuad.MaterialInfo(sprite, ChunkSectionLayer.CUTOUT, null, tint, true, 0);
        return new BakedQuad(new Vector3f(), new Vector3f(1, 0, 0), new Vector3f(1, 1, 0), new Vector3f(0, 1, 0),
                UVPair.pack(left, top), UVPair.pack(right, top), UVPair.pack(right, bottom), UVPair.pack(left, bottom),
                Direction.NORTH, material);
    }

    private static final class TestSprite extends TextureAtlasSprite {
        TestSprite(SpriteContents contents) {
            super(Identifier.fromNamespaceAndPath("test", "atlas"), contents, 128, 128, 16, 32, 0);
        }
    }
}
