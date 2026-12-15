package dev.frostpine.client;

import com.mojang.blaze3d.vertex.*;
import dev.frostpine.*;
import net.minecraft.client.renderer.*;
import net.minecraft.world.item.Item;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;
import software.bernie.geckolib.util.Color;

public final class ItemView<T extends Item & GeoItem> implements GeoRenderProvider {
    private final String name;
    private GeoItemRenderer<T> renderer;
    public ItemView(String name) { this.name = name; }

    @Override public BlockEntityWithoutLevelRenderer getGeoItemRenderer() {
        if (renderer == null) renderer = new Part<T>(name);
        return renderer;
    }

    static final class Part<I extends Item & GeoItem> extends GeoItemRenderer<I> {
        int tint = -1;
        private final String name;

        Part(String name) {
            super(new FrostModel<I>(name));
            this.name = name;
            if (name.endsWith("_trophy") || Trim.LIGHTS.contains(name) || switch (name) {
                case "bulb", "star", "enderman_ornament", "spider_ornament", "cave_spider_ornament",
                        "phantom_ornament", "vex_ornament", "silverfish_ornament", "endermite_ornament",
                        "breeze_ornament", "guardian_ornament" -> true;
                default -> false;
            }) addRenderLayer(new AutoGlowingGeoLayer<>(this));
        }

        @Override public Color getRenderColor(I item, float tick, int light) {
            if (tint >= 0) return Color.ofOpaque(tint);
            if (name.equals("multicolor")) return Color.WHITE;
            return Color.ofOpaque(Trim.colors(currentItemStack).getFirst());
        }

        @Override public void preRender(PoseStack pose, I item, BakedGeoModel baked, MultiBufferSource buffers,
                VertexConsumer vertices, boolean again, float tick, int light, int overlay, int color) {
            super.preRender(pose, item, baked, buffers, vertices, again, tick, light, overlay, color);
            if (!again) pose.translate(0, -.5, 0);
            if (name.equals("gift")) baked.getBone("name_tag").ifPresent(b -> b.setHidden(!currentItemStack.has(Content.LABEL.get())));
        }
    }
}
