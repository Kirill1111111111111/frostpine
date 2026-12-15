package dev.frostpine.client;

import dev.frostpine.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.inventory.*;
import net.neoforged.neoforge.client.event.*;
import org.lwjgl.glfw.GLFW;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid = Frostpine.ID, value = Dist.CLIENT)
public final class ClientSetup {
    private static final KeyMapping INSPECT = new KeyMapping("key.frostpine.gift", GLFW.GLFW_KEY_H, "key.categories.frostpine");

    @SubscribeEvent static void menus(RegisterMenuScreensEvent event) { event.register(TreeMenu.TYPE.get(), TreeMenuScreen::new); }
    @SubscribeEvent static void keys(RegisterKeyMappingsEvent event) { event.register(INSPECT); }
    @SubscribeEvent static void key(InputEvent.Key event) {
        if (event.getAction() == GLFW.GLFW_PRESS) inspect(event.getKey(),event.getScanCode());
    }

    @SubscribeEvent static void beforeKey(ScreenEvent.KeyPressed.Pre event) {
        if (inspect(event.getKeyCode(),event.getScanCode())) event.setCanceled(true);
    }

    private static boolean inspect(int key, int scan) {
        var mc = Minecraft.getInstance();
        if (!INSPECT.matches(key,scan) || mc.player == null ||
                !(mc.screen instanceof AbstractContainerScreen<?> screen) ||
                !(screen instanceof InventoryScreen || screen instanceof CreativeModeInventoryScreen)) return false;
        var slot = screen.getSlotUnderMouse();
        if (slot == null || !slot.getItem().is(Content.item("gift")) || !screen.getMenu().getCarried().isEmpty()) return false;
        var inventory = mc.player.getInventory();
        for (int i = 0; i < 36; i++) {
            if (inventory.getItem(i) == slot.getItem()) {
                mc.setScreen(new GiftInspectScreen(screen,i));
                return true;
            }
        }
        return false;
    }

    @SubscribeEvent
    static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(Content.TYPE.get(), ctx -> new ChristmasTreeRenderer());
    }
}
