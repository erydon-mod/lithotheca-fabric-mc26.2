package com.oliver.lithotheca.catalogue;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

import java.util.Set;

/** Block items, vanilla operator utilities and Daedalon's registered statue selectors. */
public final class CatalogueItems {
    private static final String OLYMPIAN_SELECTOR_SUFFIX = "_olympian_god_statue";
    private static final String STATUE_SUFFIX = "_statue";
    // Matches Daedalon's OlympianGodCycle without a dependency on the optional mod.
    private static final Set<String> OLYMPIANS = Set.of(
            "zeus", "hera", "poseidon", "demeter", "athena", "apollo",
            "artemis", "ares", "aphrodite", "hephaestus", "hermes", "dionysus"
    );

    private CatalogueItems() {
    }

    public static boolean includes(Item item, Identifier id) {
        if (item == null || id == null || item == Items.AIR) return false;
        if (item instanceof BlockItem) return true;
        return (isOperatorUtility(id) || isOlympianSelector(id)) && id.equals(BuiltInRegistries.ITEM.getKey(item));
    }

    /** Vanilla Operator Utilities, independent of whether the player displays it. */
    public static boolean isOperatorUtility(Identifier id) {
        return id.getNamespace().equals("minecraft") && switch (id.getPath()) {
            case "debug_stick", "command_block_minecart", "command_block", "chain_command_block",
                    "repeating_command_block", "jigsaw", "structure_block", "structure_void",
                    "barrier", "light" -> true;
            default -> false;
        };
    }

    public static boolean isOlympianSelector(Identifier id) {
        return id != null && id.getNamespace().equals("daedalon")
                && id.getPath().length() > OLYMPIAN_SELECTOR_SUFFIX.length()
                && id.getPath().endsWith(OLYMPIAN_SELECTOR_SUFFIX);
    }

    public static boolean isOlympianSelectorFor(Identifier selector, Identifier statue) {
        if (!isOlympianSelector(selector) || statue == null || !statue.getNamespace().equals("daedalon")) {
            return false;
        }
        String prefix = selector.getPath().substring(0,
                selector.getPath().length() - OLYMPIAN_SELECTOR_SUFFIX.length()) + "_";
        String path = statue.getPath();
        if (!path.startsWith(prefix) || !path.endsWith(STATUE_SUFFIX)
                || path.length() <= prefix.length() + STATUE_SUFFIX.length()) return false;
        String subject = path.substring(prefix.length(), path.length() - STATUE_SUFFIX.length());
        return OLYMPIANS.contains(subject);
    }
}
