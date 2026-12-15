package dev.frostpine;

import java.io.IOException;
import java.nio.file.Path;
import java.util.*;
import dev.frostpine.client.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// Run only with -Pplaytest=true in the dedicated dev run directory.
@EventBusSubscriber(modid=Frostpine.ID,value=Dist.CLIENT)
public final class PlayTest {
    private static int ticks, step, since;
    private static final String WORLD = "FrostpineLab-" + UUID.randomUUID();
    private static volatile BlockPos pos;

    private static String pending;

    @SubscribeEvent static void capture(net.neoforged.neoforge.client.event.ScreenEvent.Render.Post event) {
        if (pending==null) return;
        String name=pending;
        pending=null;
        event.getGuiGraphics().flush();
        Minecraft mc=Minecraft.getInstance();
        try (var image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            image.writeToFile(Path.of(name + ".png"));
        } catch (IOException ex) { throw new IllegalStateException(ex); }
    }

    private static void check(boolean ok,String message) {
        if (!ok) throw new IllegalStateException("PlayTest stage " + step + " / " + message);
    }

    @SubscribeEvent static void tick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("frostpine.playtest")) return;
        Minecraft mc = Minecraft.getInstance();
        check(++ticks < 2400, "timed out");
        if (mc.getOverlay()!=null || ticks-since<18) return;
        if (step==0) {
            if (mc.screen==null || mc.level!=null) return;
            var settings = new LevelSettings(WORLD, GameType.SURVIVAL, false, Difficulty.PEACEFUL,
                    false,new GameRules(),WorldDataConfiguration.DEFAULT);
            step++;
            mc.createWorldOpenFlows().createFreshLevel(WORLD,settings,new WorldOptions(456L,false,false),
                    WorldPresets::createNormalWorldDimensions,mc.screen);
            return;
        }
        var server=mc.getSingleplayerServer();
        if (mc.player==null || mc.level==null || server==null || !server.getWorldData().getLevelName().equals(WORLD)) return;
        var player=mc.player;
        if (step==1) {
            if (mc.screen!=null || !player.onGround()) return;
            var uuid=player.getUUID();
            server.execute(()->{
                var p=server.getPlayerList().getPlayer(uuid);
                var world=p.serverLevel();
                var at=p.blockPosition().east(2);
                world.setBlockAndUpdate(at.below(),Blocks.STONE.defaultBlockState());
                world.setBlockAndUpdate(at.above(),Blocks.AIR.defaultBlockState());
                world.setBlockAndUpdate(at.above(2),Blocks.AIR.defaultBlockState());
                world.setBlockAndUpdate(at,Content.POT.get().defaultBlockState());
                var tree=(FestivalEntity)world.getBlockEntity(at);
                tree.plant();
                tree.put(Content.PLANTED.get(),world.getGameTime()-TreeRules.MATURITY);
                var inv=p.getInventory();
                inv.setItem(0,new ItemStack(Content.item("star")));
                inv.setItem(1,new ItemStack(Content.item("rgb")));
                var gift=new ItemStack(Content.item("gift"));
                gift.set(Content.WRAPPED.get(),ItemContainerContents.fromItems(List.of(new ItemStack(Items.EMERALD))));
                inv.setItem(2,gift);
                inv.setItem(3,new ItemStack(Items.NAME_TAG));
                inv.setItem(4,new ItemStack(Content.item("bauble")));
                inv.setItem(5,new ItemStack(Content.item("rain")));
                p.inventoryMenu.broadcastChanges();
                pos=at;
            });
        } else if (step==2) {
            if (pos==null || !(mc.level.getBlockEntity(pos) instanceof FestivalEntity tree) || tree.stage()!=4) return;
            var uuid=player.getUUID();
            server.execute(()-> TreeMenu.open(server.getPlayerList().getPlayer(uuid),
                    (FestivalEntity)server.overworld().getBlockEntity(pos)));
        } else if (step<=9) {
            if (!(mc.screen instanceof TreeMenuScreen screen)) return;
            var menu=screen.getMenu();
            var tree=(FestivalEntity)mc.level.getBlockEntity(pos);
            switch(step) {
                case 3 -> {
                    Actions.trim(menu,0,0,0,List.of(),List.of());
                    Actions.trim(menu,4,2,0,List.of(),List.of());
                    Actions.trim(menu,1,9,2,Trim.RAINBOW,List.of(260800,315710,15700,70600,170520,290450,30390));
                }
                case 4 -> {
                    check(tree.treeLevel()==8 && player.getInventory().getItem(1).isEmpty(),"placing decorations");
                    pending="tree";
                }
                case 5 -> { Actions.trim(menu,-1,9,0,List.of(),List.of()); }
                case 6 -> {
                    check(tree.treeLevel()==7 && java.util.stream.IntStream.range(0,36).anyMatch(i->player.getInventory().getItem(i).is(Content.item("rgb"))),
                            "removing a strand");
                    PreviewTest.startStrand(screen,player.getInventory());
                }
                case 7 -> {
                    int x=(screen.width-106)/2, y=(screen.height-12)/2;
                    float u=Math.min((screen.height-86f)/49,(x*2-16f)/32);
                    screen.mouseClicked(x-3*u,y-9*u,0);
                    screen.mouseScrolled(x,y,0,5);
                    screen.mouseClicked(x+4*u,y+u,0);
                    screen.mouseClicked(x+9*u,y+5*u,0);
                    pending="editor";
                }
                case 8 -> screen.mouseClicked(screen.width/2,screen.height-18,0);
                case 9 -> {
                    check(tree.treeLevel()==8 && tree.trim().getStackInSlot(9).get(Content.PATH.get()).size()==3,"editor save");
                    screen.onClose();
                }
                default -> throw new IllegalStateException();
            }

        } else {
            ItemStack gift=player.getInventory().getItem(2);
            switch(step) {
                case 10 -> {
                    var inventory=new InventoryScreen(player) {
                        @Override public net.minecraft.world.inventory.Slot getSlotUnderMouse() {
                            return player.inventoryMenu.getSlot(38);
                        }
                    };
                    mc.setScreen(inventory);
                    net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(
                            new net.neoforged.neoforge.client.event.ScreenEvent.KeyPressed.Pre(inventory,72,35,0));
                    check(mc.screen instanceof GiftInspectScreen,"H mapping");
                    Actions.gift(2,0,3,"С Новым годом!","Frostpine");
                }
                case 11 -> {
                    check(gift.has(Content.LABEL.get()) && player.getInventory().getItem(3).isEmpty(),"tag attachment");
                    pending="gift";
                    mc.screen.keyPressed(340,0,1);
                    Actions.gift(2,1,-1,"","");
                }
                case 12 -> {
                    check(!gift.has(Content.LABEL.get()) && player.getInventory().getItem(3).isEmpty(),"tag removal");
                    Actions.gift(2,2,-1,"","");
                }
                case 13 -> {
                    check(gift.is(Items.EMERALD),"unwrapping");
                    System.out.println("FROSTPINE PLAYTEST PASSED");
                    mc.stop();
                }
            }
        }
        since=ticks;
        System.out.println("Frostpine playtest completed stage " + step++);
    }
}
