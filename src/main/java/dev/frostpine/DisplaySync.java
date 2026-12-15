package dev.frostpine;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.event.level.*;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

// Only visible components go to chunk watchers. The wrapped item stays on the server.
record DisplaySync(BlockPos pos, int stage, ItemContainerContents trim, boolean tagged) implements CustomPacketPayload {
    static final Type<DisplaySync> TYPE = new Type<>(Frostpine.id("display"));
    static final StreamCodec<RegistryFriendlyByteBuf,DisplaySync> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, DisplaySync::pos, ByteBufCodecs.VAR_INT, DisplaySync::stage,
            ItemContainerContents.STREAM_CODEC, DisplaySync::trim, ByteBufCodecs.BOOL, DisplaySync::tagged, DisplaySync::new);
    @Override public Type<DisplaySync> type() { return TYPE; }

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (data, ctx) -> {
            if (ctx.player().level().getBlockEntity(data.pos) instanceof FestivalEntity display) {
                if (data.stage >= 0) display.put(Content.STAGE.get(), data.stage);
                display.put(Content.TRIM.get(), data.trim);
                display.tagVisible = data.tagged;
            }
        });
    }

    private static DisplaySync snapshot(FestivalEntity display) {
        return new DisplaySync(display.getBlockPos(), display.stage(), display.trim(), display.components().has(Content.LABEL.get()));
    }

    static void send(ServerLevel server, FestivalEntity display) {
        PacketDistributor.sendToPlayersTrackingChunk(server, new ChunkPos(display.getBlockPos()), snapshot(display));
    }

    static void watch(ChunkWatchEvent.Sent event) {
        for (var entity : event.getChunk().getBlockEntities().values())
            if (entity instanceof FestivalEntity display) PacketDistributor.sendToPlayer(event.getPlayer(), snapshot(display));
    }

    static void leaves(BlockDropsEvent event) {
        if (!event.getState().is(Blocks.SPRUCE_LEAVES) || event.getLevel().random.nextInt(100) != 0) return;
        var p = event.getPos().getCenter();
        event.getDrops().add(new ItemEntity(event.getLevel(), p.x, p.y, p.z, new ItemStack(Content.item("sapling"))));
    }
}
