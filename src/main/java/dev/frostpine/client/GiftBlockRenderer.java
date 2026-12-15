package dev.frostpine.client;

import dev.frostpine.FestivalEntity;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.renderer.GeoBlockRenderer;

public final class GiftBlockRenderer extends GeoBlockRenderer<FestivalEntity> {
    public GiftBlockRenderer() {
        super(new FrostModel<FestivalEntity>("gift") {
            @Override public void setCustomAnimations(FestivalEntity box, long id, AnimationState<FestivalEntity> animation) {
                getBone("name_tag").ifPresent(bone -> bone.setHidden(!box.tagVisible));
            }
        });
    }
}
