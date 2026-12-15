package dev.frostpine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredRegister;
import java.util.function.Supplier;

public final class TreeMenu extends AbstractContainerMenu {
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, Frostpine.ID);
    public static final Supplier<MenuType<TreeMenu>> TYPE = MENUS.register("tree",
            () -> IMenuTypeExtension.create((id, inventory, buf) -> new TreeMenu(id, inventory, buf.readBlockPos())));
    public final BlockPos pos;

    static void register(IEventBus bus) { MENUS.register(bus); }

    static void open(ServerPlayer player, FestivalEntity fir) {
        fir.sync();
        var pos = fir.getBlockPos();
        player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new TreeMenu(id, inventory, pos),
                Component.translatable("block.frostpine.crown")), buf -> buf.writeBlockPos(pos));
    }

    private TreeMenu(int id, Inventory inventory, BlockPos pos) {
        super(TYPE.get(), id);
        this.pos = pos;
        // Mirror the inventory for vanilla slot synchronization. Transfers use checked server actions.
        for (int i = 0; i < 36; i++) addSlot(new Slot(inventory, i, -1000, -1000) {
            @Override public boolean isActive() { return false; }
        });
    }

    @Override public boolean stillValid(Player player) {
        return player.isAlive() && player.level().getBlockEntity(pos) instanceof FestivalEntity fir &&
                !fir.gift() && fir.stage() >= 0 && player.canInteractWithBlock(pos, 4);
    }
    @Override public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }
    @Override public void clicked(int slot, int button, ClickType type, Player player) {}
}
