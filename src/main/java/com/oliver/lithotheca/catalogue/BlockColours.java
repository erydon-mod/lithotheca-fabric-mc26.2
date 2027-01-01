package com.oliver.lithotheca.catalogue;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.ResourceReloadListenerKeys;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.world.level.block.AbstractBannerBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.dispatch.WeightedVariants;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.world.item.ItemDisplayContext;
import java.util.ArrayList;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.resources.Identifier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.EmptyBlockGetter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.IntUnaryOperator;

/** A client-thread index for the effective models and textures of the current resource pack stack. */
public final class BlockColours {
    private static final Logger LOGGER = LoggerFactory.getLogger("lithotheca");
    private static final long TICK_BUDGET_NS = 2_000_000;
    private static final Direction[] FACES = Direction.values();
    private static final int SNOW = 0xffffff;
    private static final Map<Identifier, Integer> masks = new HashMap<>();
    private static SpritePalette sprites = new SpritePalette();
    private static List<CatalogueEntry> indexing;
    private static int cursor;
    private static boolean floraPass;
    private static boolean complete;
    private static boolean modelsApplied;
    private static int revision;
    private static int failures;

    private BlockColours() {}

    static void initialize() {
        ClientTickEvents.END_CLIENT_TICK.register(BlockColours::tick);
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
            @Override public Identifier getFabricId() { return Identifier.fromNamespaceAndPath("lithotheca", "block_colours"); }
            @Override public List<Identifier> getFabricDependencies() { return List.of(ResourceReloadListenerKeys.MODELS); }
            @Override public void onResourceManagerReload(ResourceManager manager) {
                reset();
                modelsApplied = true;
            }
        });
    }

    private static void reset() {
        masks.clear();
        sprites = new SpritePalette();
        indexing = null;
        complete = false;
        failures = 0;
        revision++;
    }

    public static int mask(CatalogueEntry entry) {
        return masks.getOrDefault(entry.id(), 0);
    }

    public static int revision() {
        return revision;
    }

    public static boolean pending() {
        return !complete;
    }

    private static void tick(Minecraft client) {
        // Client ticks already run behind the initial loading screen. Sampling there would cache
        // every block's map colour before the model manager has installed its atlas and block cache.
        if (!modelsApplied || client.gui.overlay() != null || !Items.STONE.builtInRegistryHolder().areComponentsBound()
                || client.getModelManager().getBlockStateModelSet().missingModel() == null) return;
        List<CatalogueEntry> entries = BlockCatalogue.entries();
        if (entries.isEmpty()) return;
        if (indexing != entries) {
            indexing = entries;
            cursor = 0;
            floraPass = true;
            // Tag, language and profile refreshes do not change the registered items or rebake models.
            complete = masks.size() == entries.size();
        }
        if (complete) return;
        long deadline = System.nanoTime() + TICK_BUDGET_NS;
        boolean changed = false;
        do {
            CatalogueEntry entry = entries.get(cursor++);
            if (!masks.containsKey(entry.id())) {
                Item item = BuiltInRegistries.ITEM.getValue(entry.id());
                boolean flora = isFlora(entry, item);
                if (!floraPass || flora) {
                    masks.put(entry.id(), readMask(client, entry.id(), item, flora));
                    changed = true;
                }
            }
            if (cursor == entries.size()) {
                cursor = 0;
                if (!floraPass || masks.size() == entries.size()) {
                    complete = true;
                    sprites = new SpritePalette(); // only the small per-item masks are needed from now on
                    revision++;
                    return;
                }
                floraPass = false;
            }
        } while (System.nanoTime() < deadline);
        if (changed) revision++;
    }

    private static boolean isFlora(CatalogueEntry entry, Item item) {
        if (CatalogueEntry.CONQUEST_PLANTS_CATEGORY.equals(entry.style()) || BotanikosCatalogue.isGardenPlant(entry.id())) return true;
        return item instanceof BlockItem bi && (bi.getBlock() instanceof BushBlock
                || bi.getBlock() instanceof LeavesBlock || bi.getBlock() instanceof VineBlock);
    }

    private static int readMask(Minecraft client, Identifier id, Item item, boolean flora) {
        ColourSamples samples = new ColourSamples();
        BlockState state = item instanceof BlockItem bi ? bi.getBlock().defaultBlockState() : null;
        BlockStateModel blockModel = null;
        try {
            if (state != null) {
                blockModel = client.getModelManager().getBlockStateModelSet().get(state);
                blockSurface(client, state, blockModel, samples);
                if (flora) {
                    BlockState mature = matureState(state);
                    if (mature != state) blockSurface(client, mature, client.getModelManager().getBlockStateModelSet().get(mature), samples);
                    if (mature.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
                        BlockState upper = mature.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER);
                        if (upper != mature) blockSurface(client, upper, client.getModelManager().getBlockStateModelSet().get(upper), samples);
                    }
                }
            }
        } catch (RuntimeException error) {
            reportModelError(id, error);
        }
        // Dynamic renderers may supply no ordinary quads, but still have a useful inventory model.
        if (samples.isEmpty()) {
            try {
                ItemStack stack = item.getDefaultInstance();
                ItemLayers model = new ItemLayers();
                client.getItemModelResolver().updateForTopItem(model, stack, ItemDisplayContext.GUI, null, null, 0);
                model.collect(samples);
                if (samples.isEmpty() && id.getNamespace().equals("minecraft") && state != null) {
                    addVanillaEntity(state, client.getAtlasManager()::get, samples);
                }
                if (samples.isEmpty()) addParticle(model.particle, samples);
                if (samples.isEmpty() && blockModel != null) addParticle(blockModel.particleMaterial(), samples);
            } catch (RuntimeException error) {
                reportModelError(id, error);
            }
        }
        if (samples.isEmpty() && state != null) {
            try {
                MapColor colour = state.getMapColor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
                if (colour != MapColor.NONE) samples.add(0xff000000 | colour.col);
            } catch (RuntimeException error) {
                reportModelError(id, error);
            }
        }
        return samples.mask(id.toString(), flora);
    }

    private static void reportModelError(Identifier id, RuntimeException error) {
        // A modded model/colour provider can require a live render context. Keep indexing the rest.
        if (failures++ < 3) LOGGER.warn("Could not read one colour source for {}", id, error);
    }

    private static BlockState matureState(BlockState state) {
        if (state.hasProperty(BlockStateProperties.BERRIES)) return state.setValue(BlockStateProperties.BERRIES, true);
        Property<?> age = state.getBlock().getStateDefinition().getProperty("age");
        if (age instanceof IntegerProperty years) return state.setValue(years, Collections.max(years.getPossibleValues()));
        return state;
    }

    private static void blockSurface(Minecraft client, BlockState state, BlockStateModel model, ColourSamples samples) {
        addModel(model, index -> client.getBlockColors().getTintSource(state, index).color(state), samples);
    }

    private static void addParticle(Material.Baked material, ColourSamples samples) {
        if (material == null) return;
        TextureAtlasSprite sprite = material.sprite();
        if (usable(sprite)) samples.merge(sprites.colours(sprite, SNOW, SpritePalette.WHOLE));
    }

    /** Read inventory layers after the resolver has populated both their quads and their tints. */
    private static final class ItemLayers extends ItemStackRenderState {
        private final List<Layer> sampled = new ArrayList<>();
        private Material.Baked particle;

        @Override public LayerRenderState newLayer() {
            Layer layer = new Layer();
            sampled.add(layer);
            return layer;
        }

        private final class Layer extends LayerRenderState {
            private final List<BakedQuad> geometry = new ArrayList<>();
            @Override public List<BakedQuad> prepareQuadList() { return geometry; }
            @Override public void setParticleMaterial(Material.Baked material) {
                if (particle == null) particle = material;
            }
        }

        void collect(ColourSamples samples) {
            for (Layer layer : sampled) {
                if (layer.geometry.isEmpty()) continue;
                Map<Surface, Long> surfaces = new HashMap<>();
                addQuads(layer.geometry, surfaces);
                var tints = layer.tintLayers();
                merge(surfaces, i -> i < tints.size() ? tints.getInt(i) : SNOW, samples);
            }
        }
    }

    static void addVanillaEntity(BlockState state, Function<SpriteId, TextureAtlasSprite> lookup, ColourSamples samples) {
        SpriteId texture;
        int tint = SNOW;
        if (state.getBlock() instanceof BedBlock bed) {
            texture = Sheets.BLOCKS_MAPPER.defaultNamespaceApply(bed.getColor().getName() + "_bed_foot_up");
        } else if (state.getBlock() instanceof ShulkerBoxBlock box) {
            texture = Sheets.getShulkerBoxSprite(box.getColor());
        } else if (state.getBlock() instanceof AbstractBannerBlock banner) {
            texture = Sheets.BANNER_PATTERN_BASE;
            tint = banner.getColor().getTextureDiffuseColor() & SNOW;
        } else {
            return;
        }
        TextureAtlasSprite sprite = lookup.apply(texture);
        if (usable(sprite)) samples.merge(sprites.colours(sprite, tint, SpritePalette.WHOLE));
    }

    static void addModel(BlockStateModel model, IntUnaryOperator tint, ColourSamples samples) {
        Map<Surface, Long> surfaces = new HashMap<>();
        RandomSource random = RandomSource.create(42L);
        List<BlockStateModelPart> parts = new ArrayList<>(2);
        // Resolve each variant once. All six faces and the unculled quads share its parts.
        model.collectParts(random, parts);
        if (model instanceof WeightedVariants) {
            random.setSeed(17L);
            model.collectParts(random, parts);
        }
        for (BlockStateModelPart part : parts) {
            addQuads(part.getQuads(null), surfaces);
            for (Direction face : FACES) addQuads(part.getQuads(face), surfaces);
        }
        merge(surfaces, tint, samples);
    }

    private static void merge(Map<Surface, Long> surfaces, IntUnaryOperator tint, ColourSamples samples) {
        for (var surface : surfaces.entrySet()) {
            int index = surface.getKey().colourIndex();
            int rgb = index < 0 ? SNOW : tint.applyAsInt(index) & SNOW;
            samples.merge(sprites.colours(surface.getKey().sprite(), rgb, surface.getValue()));
        }
    }

    private static void addQuads(List<BakedQuad> quads, Map<Surface, Long> surfaces) {
        for (BakedQuad quad : quads) {
            TextureAtlasSprite sprite = quad.materialInfo().sprite();
            if (!usable(sprite)) continue;
            Surface surface = new Surface(sprite, quad.materialInfo().tintIndex());
            long used = surfaces.getOrDefault(surface, 0L);
            if (used != SpritePalette.WHOLE) surfaces.put(surface, used | SpritePalette.region(quad));
        }
    }

    private static boolean usable(TextureAtlasSprite sprite) {
        return sprite != null && !MissingTextureAtlasSprite.getLocation().equals(sprite.contents().name());
    }

    private record Surface(TextureAtlasSprite sprite, int colourIndex) {}
}
