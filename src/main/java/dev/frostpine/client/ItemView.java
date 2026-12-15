package dev.frostpine.client;

import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.world.item.Item;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.renderer.GeoItemRenderer;

public final class ItemView<T extends Item & GeoItem> implements GeoRenderProvider {
    private final String name;
    private GeoItemRenderer<T> renderer;
    public ItemView(String name) { this.name = name; }
    @Override public BlockEntityWithoutLevelRenderer getGeoItemRenderer() {
        if (renderer == null) renderer = new GeoItemRenderer<>(new FrostModel<T>(name));
        return renderer;
    }
}
