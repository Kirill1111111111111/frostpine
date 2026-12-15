package dev.frostpine.client;

import dev.frostpine.FestivalEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.AABB;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.renderer.GeoBlockRenderer;

public final class ChristmasTreeRenderer extends GeoBlockRenderer<FestivalEntity> {
    private final GiftBlockRenderer gift = new GiftBlockRenderer();

    public ChristmasTreeRenderer() {
        super(new FrostModel<FestivalEntity>("tree") {
            @Override public void setCustomAnimations(FestivalEntity fir, long id, AnimationState<FestivalEntity> animation) {
                for (int i = 0; i <= 4; i++) {
                    var branch = getBone("stage" + i).orElseThrow();
                    branch.setHidden(i != fir.stage());
                    branch.setChildrenHidden(i != fir.stage());
                }
            }
        });
    }

    @Override public AABB getRenderBoundingBox(FestivalEntity fir) {
        return new AABB(fir.getBlockPos()).expandTowards(0, 2, 0).inflate(0.6);
    }

    @Override public void render(FestivalEntity fir, float tick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (fir.gift()) {
            gift.render(fir, tick, pose, buffers, light, overlay);
            return;
        }
        super.render(fir, tick, pose, buffers, light, overlay);
        if (fir.stage() >= 0) Garlands.render(fir, tick, pose, buffers, light, overlay);
    }
}
