package com.oliver.lithotheca.client.screen;

import com.oliver.lithotheca.catalogue.CatalogueEntry;
import com.oliver.lithotheca.catalogue.CollectionParts.PlacedPart;
import com.oliver.lithotheca.client.screen.LithothecaScreen.Facet;
import com.oliver.lithotheca.client.screen.LithothecaScreen.Mode;
import com.oliver.lithotheca.client.screen.LithothecaScreen.Pivot;
import com.oliver.lithotheca.client.screen.LithothecaScreen.View;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class PickerViewTest {
    private final CatalogueEntry square = column("Glacium", "square");
    private final CatalogueEntry round = column("Glacium", "circular");
    private final CatalogueEntry other = column("Aganite", "square");
    private final CatalogueEntry otherRound = column("Aganite", "circular");
    private final List<CatalogueEntry> catalogue = List.of(square, round, other, otherRound);

    @Test
    void clearSearchRestoresFilteredResultsAndKeepsTypingFocus() throws Exception {
        var view = new View(Mode.BROWSE, Pivot.SHAPES, "square", false,
                Map.of(Facet.MATERIAL, "Glacium"), Set.of(), false, null, square.id(), 0,
                null, PlacedPart.NONE, -1);
        var picker = open(view, null);
        field("searchWidth").setInt(picker, 127);
        // The vanilla focus callback requires a running Minecraft window in 26.x.
        // Keep the real input and navigation logic, with only the window notification stubbed.
        var search = new EditBox(null, 5, 4, 1, 11, net.minecraft.network.chat.Component.empty()) {
            private boolean focused;

            @Override public void setFocused(boolean value) { focused = value; }
            @Override public boolean isFocused() { return focused; }
        };
        picker.addSearchControls(search);
        var clear = (Button) field("clearSearchButton").get(picker);
        assertTrue(clear.visible);
        assertTrue(search.getX() + search.getWidth() <= clear.getX());
        assertEquals(List.of(square), results(picker));

        search.setValue("pending");
        clear.onPress(new net.minecraft.client.input.KeyEvent(257, 0, 0));
        assertEquals("", search.getValue());
        assertFalse(clear.visible);
        assertSame(search, picker.getFocused());
        assertEquals(0, field("searchDelay").getInt(picker));
        assertEquals(List.of(round, square), results(picker));
        var saved = picker.snapshot();
        assertEquals("", saved.query());
        assertEquals(view.filters(), saved.filters());
        assertEquals(view.mode(), saved.mode());
        assertFalse(saved.hideDuplicates());
        assertEquals(saved, open(saved, null).snapshot());

        assertTrue(picker.charTyped(new net.minecraft.client.input.CharacterEvent('l')));
        assertEquals("l", picker.snapshot().query());
        assertTrue(clear.visible);
        search.setValue("");
        assertFalse(clear.visible);
    }

    @Test
    void browseKeepsItsScrollAndPreviewButMatchUsesTheNewTarget() throws Exception {
        var browse = new View(Mode.BROWSE, Pivot.SHAPES, "column", false,
                Map.of(Facet.MATERIAL, "Glacium"), Set.of(), false, null, round.id(), 1,
                null, PlacedPart.NONE, -1);
        var previous = open(browse, square);
        var picker = open(previous.snapshot(), other);
        assertEquals(browse, picker.snapshot());
        assertTrue(field("choseMode").getBoolean(picker));
        assertEquals(List.of(round, square), results(picker));

        picker.setMode(Mode.MATCH);
        picker.rebuildResults(0);
        assertEquals(other.id(), picker.snapshot().matchId());
        assertEquals("column", picker.snapshot().query());
        assertEquals(List.of(other, otherRound), results(picker));
        assertEquals(browse, previous.snapshot());
    }

    @Test
    void onlyTheSameMatchKeepsCustomFiltersAndLosingTheTargetClearsThem() throws Exception {
        assertEquals(Mode.MATCH, open(null, square).snapshot().mode());
        assertEquals(Mode.BROWSE, open(null, null).snapshot().mode());
        var custom = new View(Mode.MATCH, Pivot.SHAPES, "", true,
                Map.of(Facet.MATERIAL, "Glacium", Facet.SHAPE, "Column"), Set.of(Facet.MATERIAL),
                false, null, round.id(), 1, square.id(), PlacedPart.NONE, -1);
        assertEquals(custom, open(custom, square).snapshot());
        var changed = open(custom, other);
        assertEquals(List.of(other, otherRound), results(changed));
        assertFalse(changed.snapshot().filters().containsKey(Facet.SHAPE));
        assertEquals(0, changed.snapshot().firstResult());
        var missed = open(custom, null);
        assertEquals(Mode.BROWSE, missed.snapshot().mode());
        assertTrue(missed.snapshot().filters().isEmpty());
        assertNull(missed.snapshot().matchId());

        // The button must sample the crosshair again. The headless client has no current hit.
        var select = LithothecaScreen.class.getDeclaredMethod("selectMode", Mode.class);
        select.setAccessible(true);
        select.invoke(changed, Mode.MATCH);
        assertNull(field("targetId").get(changed));
        assertEquals(Mode.BROWSE, changed.snapshot().mode());
    }

    @Test
    void browseTexturesKeepsTheOriginalDesignWhenPreviewingADifferentStone() throws Exception {
        var textures = new View(Mode.BROWSE, Pivot.TEXTURES, "", true,
                Map.of(Facet.MATERIAL, "$matching_materials", Facet.SHAPE, "Column"), Set.of(Facet.SHAPE),
                false, square.id(), other.id(), 2, null, PlacedPart.NONE, -1);
        var picker = open(textures, otherRound);
        assertEquals(textures, picker.snapshot());
        assertEquals(Set.of(square, round, other), Set.copyOf(results(picker)));
        assertEquals(0, open(textures, null, 4).snapshot().firstResult());
    }

    @Test
    void hotbarKeepsItsChosenBlockIndependentlyOfTheCrosshair() throws Exception {
        var hotbar = new View(Mode.HOTBAR, Pivot.SHAPES, "", true,
                Map.of(Facet.MATERIAL, "Glacium"), Set.of(Facet.MATERIAL), false,
                null, square.id(), 0, square.id(), PlacedPart.NONE, 4);
        var picker = open(hotbar, other);
        assertEquals(hotbar, picker.snapshot());
        assertEquals(List.of(square, round), results(picker));
    }

    @Test
    void nearbyKeepsFiltersButDoesNotReplayBlocksFromTheOldLocation() throws Exception {
        var nearby = new View(Mode.NEARBY, Pivot.SHAPES, "column", true,
                Map.of(Facet.MATERIAL, "Glacium"), Set.of(), false, null, round.id(), 1,
                null, PlacedPart.NONE, -1);
        var picker = open(nearby, other);
        assertEquals(Mode.NEARBY, picker.snapshot().mode());
        assertEquals(nearby.filters(), picker.snapshot().filters());
        // The headless screen has no world, so the fresh scan has no blocks.
        assertEquals(Set.of(), field("nearbyIds").get(picker));
        assertTrue(results(picker).isEmpty());
        assertNull(picker.snapshot().preview());
        assertEquals(0, picker.snapshot().firstResult());
    }

    private LithothecaScreen open(View view, CatalogueEntry target) throws Exception {
        return open(view, target, 1);
    }

    private LithothecaScreen open(View view, CatalogueEntry target, int columns) throws Exception {
        var picker = new LithothecaScreen(null);
        field("catalogue").set(picker, catalogue);
        field("target").set(picker, target);
        field("targetId").set(picker, target == null ? null : target.id());
        field("gridColumns").setInt(picker, columns);
        field("resultCell").setInt(picker, 20);
        field("rackY").setInt(picker, 33); // One visible row.
        int first = picker.restoreView(view, id -> catalogue.stream()
                .filter(entry -> entry.id().equals(id)).findFirst().orElse(null));
        picker.rebuildResults(first);
        return picker;
    }

    private static List<?> results(LithothecaScreen picker) throws Exception {
        return (List<?>) field("results").get(picker);
    }

    private static Field field(String name) throws NoSuchFieldException {
        Field field = LithothecaScreen.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static CatalogueEntry column(String stone, String form) {
        var id = Identifier.fromNamespaceAndPath("erydon", stone.toLowerCase(Locale.ROOT) + "_column_" + form);
        return new CatalogueEntry(id, "erydon", stone, "Standard", "Column", "Core", id.getPath(),
                "", null, id.getPath(), "");
    }
}
