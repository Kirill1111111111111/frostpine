package dev.frostpine;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;

@Mod(Frostpine.ID)
public final class Frostpine {
    public static final String ID = "frostpine";

    public Frostpine(IEventBus bus) {
        Content.register(bus);
        Workshop.register(bus);
        TreeMenu.register(bus);
        bus.addListener(Actions::register);
        bus.addListener(DisplaySync::register);
        NeoForge.EVENT_BUS.addListener(DisplaySync::watch);
        NeoForge.EVENT_BUS.addListener(DisplaySync::leaves);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(ID, path);
    }
}
