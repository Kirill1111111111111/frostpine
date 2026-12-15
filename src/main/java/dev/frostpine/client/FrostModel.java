package dev.frostpine.client;

import dev.frostpine.Frostpine;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.model.GeoModel;

class FrostModel<T extends GeoAnimatable> extends GeoModel<T> {
    private final String id;
    FrostModel(String id) { this.id = id; }
    @Override public ResourceLocation getModelResource(T object) { return Frostpine.id("geo/" + id + ".geo.json"); }
    @Override public ResourceLocation getTextureResource(T object) { return Frostpine.id("textures/geo/" + id + ".png"); }
    @Override public ResourceLocation getAnimationResource(T object) { return Frostpine.id("animations/" + id + ".animation.json"); }
}
