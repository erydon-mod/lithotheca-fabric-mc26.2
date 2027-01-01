package com.oliver.lithotheca.catalogue;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.core.registries.BuiltInRegistries;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class HiddenItemsTest {
    @BeforeAll
    static void bootstrapMinecraft() {
        com.oliver.lithotheca.TestRegistries.bootstrap();
    }

    @Test
    void petrifiedOakIsSearchableWithoutOperatorPrivileges() {
        assertTrue(entry(Items.PETRIFIED_OAK_SLAB).searchText().contains("hidden blocks"));
        assertFalse(CatalogueItems.isOperatorUtility(BuiltInRegistries.ITEM.getKey(Items.PETRIFIED_OAK_SLAB)));
        assertFalse(entry(Items.STONE).searchText().contains("hidden"));
    }

    @Test
    void operatorUtilitiesAreSearchableAndStillRequireOperatorAccess() {
        for (Item item : List.of(Items.DEBUG_STICK, Items.COMMAND_BLOCK_MINECART, Items.COMMAND_BLOCK,
                Items.CHAIN_COMMAND_BLOCK, Items.REPEATING_COMMAND_BLOCK, Items.JIGSAW, Items.STRUCTURE_BLOCK,
                Items.STRUCTURE_VOID, Items.BARRIER, Items.LIGHT)) {
            var entry = entry(item);
            assertTrue(CatalogueItems.isOperatorUtility(entry.id()), item::toString);
            assertTrue(entry.searchText().contains("operator utilities"), item::toString);
            assertTrue(entry.searchText().contains("hidden blocks"), item::toString);
            assertTrue(entry.searchText().contains(entry.id().getPath().replace('_', ' ')), item::toString);
            assertSame(item, entry.stack().getItem());
        }
        var stick = entry(Items.DEBUG_STICK);
        assertTrue(stick.searchText().contains("debugstick"));
        assertTrue(stick.searchText().contains("minecraft:debug_stick"));
        assertFalse(CatalogueItems.includes(Items.STICK, stick.id()));
        assertFalse(CatalogueItems.includes(Items.DEBUG_STICK, BuiltInRegistries.ITEM.getKey(Items.STICK)));
        assertFalse(CatalogueItems.includes(Items.MINECART, BuiltInRegistries.ITEM.getKey(Items.MINECART)));
    }

    private static CatalogueEntry entry(Item item) {
        var id = BuiltInRegistries.ITEM.getKey(item);
        assertTrue(CatalogueItems.includes(item, id), item::toString);
        var facts = CatalogueClassifier.classify(id, CatalogueClassifier.UNKNOWN, List.of());
        return CatalogueClassifier.entry(id, facts, List.of(), id.getPath());
    }
}
