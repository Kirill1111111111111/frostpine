package dev.frostpine;

import java.util.*;
import io.netty.buffer.ByteBuf;
import net.minecraft.util.StringUtil;
import net.minecraft.core.NonNullList;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemContainerContents;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class Actions {
    private record Gift(int slot, int action, int tag, String message, String sender) implements CustomPacketPayload {
        static final Type<Gift> TYPE = new Type<>(Frostpine.id("gift"));
        static final StreamCodec<ByteBuf,Gift> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Gift::slot, ByteBufCodecs.VAR_INT, Gift::action, ByteBufCodecs.VAR_INT, Gift::tag,
                ByteBufCodecs.stringUtf8(64), Gift::message, ByteBufCodecs.stringUtf8(24), Gift::sender, Gift::new);
        @Override public Type<Gift> type() { return TYPE; }
    }

    private record Decor(int window, int source, int target, int mode, List<Integer> palette,
                         List<Integer> path) implements CustomPacketPayload {
        static final Type<Decor> TYPE = new Type<>(Frostpine.id("decorate"));
        static final StreamCodec<ByteBuf,Decor> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Decor::window, ByteBufCodecs.VAR_INT, Decor::source, ByteBufCodecs.VAR_INT, Decor::target,
                ByteBufCodecs.VAR_INT, Decor::mode, ByteBufCodecs.INT.apply(ByteBufCodecs.list(8)), Decor::palette,
                ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(Trim.MAX_POINTS)), Decor::path, Decor::new);
        @Override public Type<Decor> type() { return TYPE; }
    }

    static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToServer(Gift.TYPE, Gift.CODEC, (data, ctx) -> editGift((ServerPlayer)ctx.player(), data));
        registrar.playToServer(Decor.TYPE, Decor.CODEC, (data, ctx) -> decorate((ServerPlayer)ctx.player(), data));
    }

    public static void gift(int slot, int action, int tag, String message, String sender) {
        PacketDistributor.sendToServer(new Gift(slot, action, tag, message, sender));
    }

    public static void trim(TreeMenu menu, int slot, int target, int mode, List<Integer> palette, List<Integer> path) {
        PacketDistributor.sendToServer(new Decor(menu.containerId, slot, target, mode, List.copyOf(palette), List.copyOf(path)));
    }

    private static boolean valid(int index) { return index >= 0 && index < 36; }

    private static void editGift(ServerPlayer player, Gift data) {
        if (!valid(data.slot) || player.isSpectator() || !player.isAlive() || player.containerMenu != player.inventoryMenu) return;
        var inventory = player.getInventory();
        var box = inventory.getItem(data.slot);
        if (!box.is(Content.item("gift")) || box.getCount() != 1) return;
        var label = Content.LABEL.get();
        var text = new Label(StringUtil.filterText(data.message), StringUtil.filterText(data.sender));
        switch (data.action) {
            case 0 -> {
                if (box.has(label) || !valid(data.tag) || !inventory.getItem(data.tag).is(Items.NAME_TAG)) return;
                inventory.removeItem(data.tag,1);
                box.set(label, text);
            }
            case 1 -> box.remove(label);
            case 2 -> {
                var inside = box.get(Content.WRAPPED.get());
                if (inside == null || inside.getSlots() != 1 || inside.getStackInSlot(0).isEmpty()) return;
                inventory.setItem(data.slot, inside.getStackInSlot(0).copy());
            }
            case 3 -> { if (box.has(label)) box.set(label, text); }
            default -> { return; }
        }
        inventory.setChanged();
        player.inventoryMenu.broadcastChanges();
    }

    private static void decorate(ServerPlayer player, Decor data) {
        if (!(player.containerMenu instanceof TreeMenu menu) || menu.containerId != data.window || !menu.stillValid(player)
                || !player.mayBuild() || player.isSpectator() || !player.level().mayInteract(player,menu.pos)
                || !(player.level().getBlockEntity(menu.pos) instanceof FestivalEntity fir)) return;
        var inventory = player.getInventory();
        var contents = NonNullList.withSize(Trim.SLOTS, ItemStack.EMPTY);
        fir.trim().copyInto(contents);
        int target = data.target;
        if (target < 0 || target >= contents.size()) return;

        if (data.source == -1) {
            var removed = contents.get(target);
            if (removed.isEmpty()) return;
            contents.set(target, ItemStack.EMPTY);
            removed.remove(Content.PATH.get());
            inventory.placeItemBackInInventory(removed);
        } else {
            if (!valid(data.source) || !contents.get(target).isEmpty()) return;
            var item = inventory.getItem(data.source).copyWithCount(1);
            String kind = Trim.name(item);
            if (target < Trim.BRANCHES) {
                if (!Trim.ornament(kind) || kind.equals("star") != (target == 0)) return;
            } else {
                if (!Trim.flexible(kind) || data.path.size() < 2 || !data.path.stream().allMatch(Trim::valid)
                        || data.path.stream().distinct().count() < 2 || data.mode < 0 || data.mode > 3) return;
                item.set(Content.PATH.get(), List.copyOf(data.path));
                if (Trim.LIGHTS.contains(kind)) item.set(Content.MODE.get(), data.mode);
                if (kind.equals("rgb")) {
                    if (data.palette.isEmpty() || data.palette.stream().anyMatch(c -> c < 0 || c > 0xffffff)) return;
                    item.set(Content.PALETTE.get(), List.copyOf(data.palette));
                }
            }
            contents.set(target, item);
            inventory.removeItem(data.source,1);
        }
        fir.put(Content.TRIM.get(), ItemContainerContents.fromItems(contents));
        fir.sync();
        menu.broadcastChanges();
    }
}
