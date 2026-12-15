package dev.frostpine;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.common.Mod;

@Mod(Frostpine.ID)
public final class Frostpine {
    public static final String ID = "frostpine";

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(ID, path);
    }
}
