package dev.frostpine.client;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import dev.frostpine.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

// Opt-in client smoke test. Render through the real model loader without opening a save.
@EventBusSubscriber(modid=Frostpine.ID, value=Dist.CLIENT)
public final class PreviewTest {
    public static void startStrand(TreeMenuScreen screen, net.minecraft.world.entity.player.Inventory inventory) {
        for (int i=0; i<36; i++) {
            if (inventory.getItem(i).is(Content.item("rgb"))) {
                screen.startEditor(i,9,inventory.getItem(i));
                return;
            }
        }
        throw new IllegalStateException("Missing RGB strand");
    }

    private static int frame;
    private static FestivalEntity fir;

    @SubscribeEvent static void draw(ScreenEvent.Render.Post event) throws IOException {
        if (!Boolean.getBoolean("frostpine.preview")) return;
        var mc=Minecraft.getInstance();
        if (mc.getOverlay()!=null || ++frame<8) return;
        if (fir==null) {
            fir=new FestivalEntity(BlockPos.ZERO, Content.POT.get().defaultBlockState());
            fir.put(Content.STAGE.get(),4);
            var trim=NonNullList.withSize(Trim.SLOTS,ItemStack.EMPTY);
            int i=0;
            for (String id:List.of("star","bauble","icicle","creeper_ornament","wither_trophy","pinecone","bauble"))
                trim.set(i++,new ItemStack(Content.item(id)));
            var lights=new ItemStack(Content.item("rgb"));
            lights.set(Content.PATH.get(),List.of(240800, 315730, 45700, 120630, 200570, 290490, 10430, 80380, 175300, 280250, 50200));
            trim.set(9,lights);
            fir.put(Content.TRIM.get(),ItemContainerContents.fromItems(trim));
        }
        var g=event.getGuiGraphics();
        int w=g.guiWidth(), h=g.guiHeight();
        g.flush();
        com.mojang.blaze3d.systems.RenderSystem.clear(256, Minecraft.ON_OSX);
        Winter.tex(g,"panel",0,0,w,h);
        Viewport.draw(g,fir,w*.25f,h*.42f,(h-64)/3.3f,0,-6,23);
        var gift=new ItemStack(Content.item("gift"));
        gift.set(Content.LABEL.get(),new Label("Frostpine","Winter"));
        Viewport.gift(g,gift,w*.72f,h*.43f,Math.min(w*.40f,h*.55f),12,-13,frame<14);
        int n=0;
        for (var item:BuiltInRegistries.ITEM) {
            if (BuiltInRegistries.ITEM.getKey(item).getNamespace().equals(Frostpine.ID)) {
                int x=7+n%20*(w-14)/20, y=h-46+n/20*19;
                g.renderItem(new ItemStack(item),x,y);
                n++;
            }
        }
        g.flush();
        if (frame==28) {
            try (var image=Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                image.writeToFile(Path.of("frostpine-preview.png"));
            }
            mc.stop();
        }
    }
}
