package com.oliver.lithotheca.catalogue;

import net.minecraft.server.Bootstrap;
import net.minecraft.SharedConstants;
import net.minecraft.world.item.Items;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OlympianCatalogueTest {
    private static final Identifier MEDALLION = Identifier.parse("daedalon:glacium_aged_olympian_god_statue");

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void medallionHasItsOwnFormAndTheNamePlayersSearchFor() {
        CatalogueEntry entry = entry(MEDALLION, "Glacium Aged Olympian God Statue");
        assertEquals("daedalon", entry.source());
        assertEquals("Glacium", entry.material());
        assertEquals("Aged", entry.texture());
        assertEquals("Medallion", entry.shape());
        assertTrue(entry.searchText().contains("medallion"));
        assertTrue(entry.searchText().contains("swap"));
        assertEquals("Statue", entry(Identifier.parse("daedalon:glacium_aged_zeus_statue"), "Zeus").shape());
        for (String metal : List.of("bronze", "silver")) {
            var metalSelector = entry(Identifier.fromNamespaceAndPath("daedalon", metal + "_olympian_god_statue"), "");
            assertEquals("Medallion", metalSelector.shape());
            assertEquals(metal, metalSelector.texture().toLowerCase(java.util.Locale.ROOT));
            assertEquals(metalSelector.texture(), metalSelector.material());
        }
    }

    @Test
    void matchingMedallionLeadsOtherStatuesOfTheSameFinish() {
        CatalogueEntry target = entry(Identifier.parse("daedalon:glacium_aged_zeus_statue"), "Glacium Aged Zeus Statue");
        CatalogueEntry medallion = entry(MEDALLION, "Glacium Aged Olympian God Statue");
        CatalogueEntry poseidon = entry(Identifier.parse("daedalon:glacium_aged_poseidon_statue"), "Glacium Aged Poseidon Statue");
        for (boolean textures : List.of(false, true)) {
            List<CatalogueEntry> entries = new ArrayList<>(List.of(poseidon, medallion, target));
            CatalogueOrder.sort(entries, target, "", FamilyMatchOrder.scorer(target, textures));
            assertEquals(List.of(target, medallion, poseidon), entries);
        }

        assertFalse(CatalogueItems.isOlympianSelectorFor(MEDALLION, Identifier.parse("daedalon:glacium_zeus_statue")));
        assertFalse(CatalogueItems.isOlympianSelectorFor(MEDALLION, Identifier.parse("daedalon:aganite_aged_zeus_statue")));
        assertFalse(CatalogueItems.isOlympianSelectorFor(MEDALLION, Identifier.parse("daedalon:glacium_aged_spartan_statue")));
        assertFalse(CatalogueItems.isOlympianSelectorFor(MEDALLION, Identifier.parse("other:glacium_aged_zeus_statue")));
        assertTrue(CatalogueItems.isOlympianSelectorFor(Identifier.parse("daedalon:bronze_olympian_god_statue"),
                Identifier.parse("daedalon:bronze_hera_statue")));
    }

    @Test
    void missingOrUnrelatedItemsDoNotBecomeSelectors() {
        assertTrue(CatalogueItems.includes(Items.STONE, Identifier.parse("minecraft:stone")));
        assertFalse(CatalogueItems.includes(Items.STICK, Identifier.parse("minecraft:stick")));
        assertFalse(CatalogueItems.includes(Items.STICK, MEDALLION));
        assertFalse(CatalogueItems.includes(Items.AIR, MEDALLION));
        assertFalse(CatalogueItems.isOlympianSelector(Identifier.parse("other:glacium_olympian_god_statue")));
    }

    private static CatalogueEntry entry(Identifier id, String name) {
        var facts = CatalogueClassifier.classify(id, CatalogueClassifier.UNKNOWN, List.of());
        return CatalogueClassifier.entry(id, facts, List.of(), name);
    }
}
