package dev.frostpine.client;

import java.util.*;
import org.joml.Quaternionf;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.frostpine.*;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.Vec3;

final class Garlands {
    private static final Map<String, ItemView.Part<FestiveItem>> MODELS = new HashMap<>();

    static void render(FestivalEntity tree, float tick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var contents = tree.trim();
        if (contents.getSlots() == 0) return;
        pose.pushPose();
        pose.translate(.5,0,.5);
        pose.scale(1/16f, 1/16f, 1/16f);
        double time = (tree.hasLevel() ? tree.getLevel().getGameTime() : 0) + tick;
        for (int i = 0; i < Math.min(contents.getSlots(), Trim.SLOTS); i++) {
            ItemStack stack = contents.getStackInSlot(i);
            String id = Trim.name(stack);
            if (Trim.ornament(id) && i < Trim.BRANCHES) {
                var p = Trim.branch(tree.stage(), i);
                float size = (i == 0 ? 4.6f : 3.3f) * (.48f + tree.stage()*.13f);
                draw(pose, buffers, light, overlay, stack, id, Trim.color(stack,time,i), p, null, size);
            } else if (Trim.flexible(id)) {
                var points = Trim.trace(tree.stage(), stack.getOrDefault(Content.PATH.get(),List.of()));
                boolean lights = Trim.LIGHTS.contains(id);
                for (int j = 0; j < points.size(); j++) {
                    Vec3 p = points.get(j);
                    int rgb = Trim.color(stack,time,j);
                    if (j > 0) {
                        Vec3 from = points.get(j-1);
                        draw(pose,buffers,light,overlay,stack, id.equals("tinsel") ? "ribbon" : "cord",
                                lights ? 0xffffff : rgb, from,p, lights ? 14 : 12);
                    }
                    if (lights) draw(pose,buffers,light,overlay,stack,"bulb",rgb,p,null,3.4f);
                    if (id.equals("rain")) draw(pose,buffers,light,overlay,stack,"strand",rgb,p,
                            p.add(0,-Math.min(p.y-9,4+j%4),0),6);
                }
            }
        }
        pose.popPose();
    }

    private static void draw(PoseStack pose, MultiBufferSource buffers, int light, int overlay, ItemStack stack,
            String id, int rgb, Vec3 from, Vec3 to, float size) {
        if (to != null && from.distanceToSqr(to) < .001) return;
        var renderer = MODELS.computeIfAbsent(id, ItemView.Part::new);
        renderer.tint = rgb;
        pose.pushPose();
        Vec3 center = to == null ? from : from.lerp(to,.5);
        pose.translate(center.x,center.y,center.z);
        if (to != null) {
            var direction = to.subtract(from).normalize();
            pose.mulPose(new Quaternionf().rotationTo(0,1,0,(float)direction.x,(float)direction.y,(float)direction.z));
        }
        pose.scale(size, to == null ? size : (float)from.distanceTo(to), size);
        pose.translate(-.5,-.51,-.5);
        renderer.renderByItem(stack,ItemDisplayContext.NONE,pose,buffers,light,overlay);
        pose.popPose();
    }
}
