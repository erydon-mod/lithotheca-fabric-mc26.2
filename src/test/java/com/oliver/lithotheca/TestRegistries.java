package com.oliver.lithotheca;

import net.minecraft.SharedConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.server.Bootstrap;

/** Bind item defaults once, as the resource loader does before creating stacks in 26.2. */
public final class TestRegistries {
    private static final HolderLookup.Provider REGISTRIES;

    static {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        REGISTRIES = VanillaRegistries.createLookup();
        for (var pending : BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(REGISTRIES)) {
            pending.apply();
        }
    }

    private TestRegistries() {}

    public static HolderLookup.Provider bootstrap() {
        return REGISTRIES;
    }
}
