package dev.frostpine.client;

import com.mojang.math.Axis;
import dev.frostpine.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;

final class Viewport {
    private static final ChristmasTreeRenderer RENDERER = new ChristmasTreeRenderer();
    private static final FestivalEntity GIFT = new FestivalEntity(BlockPos.ZERO,Content.GIFT.get().defaultBlockState());

    static void gift(GuiGraphics g, ItemStack gift, float cx, float cy, float scale, float yaw, float pitch, boolean shake) {
        GIFT.setLevel(Minecraft.getInstance().level);
        GIFT.tagVisible = gift.has(Content.LABEL.get());
        GIFT.shaking = shake;
        draw(g,GIFT,cx,cy,scale,yaw,pitch,8);
    }

    static void draw(GuiGraphics g, FestivalEntity entity, float cx, float cy, float scale, float yaw, float pitch, float pivot) {
        Minecraft mc = Minecraft.getInstance();
        g.flush();
        var pose = g.pose();
        pose.pushPose();
        pose.translate(cx,cy,165);
        pose.scale(scale,-scale,-scale);
        pose.mulPose(Axis.XP.rotationDegrees(pitch));
        pose.mulPose(Axis.YP.rotationDegrees(yaw));
        pose.translate(-.5,-pivot/16,-.5);
        var buffers = mc.renderBuffers().bufferSource();
        RENDERER.render(entity,mc.getTimer().getGameTimeDeltaPartialTick(true),pose,buffers,LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY);
        buffers.endBatch();
        pose.popPose();
    }
}
