package dev.frostpine;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;

public final class FestivalBlock extends Block implements EntityBlock {
    private final boolean gift;

    FestivalBlock(boolean gift) {
        super(Properties.of().strength(1).sound(gift ? SoundType.WOOL : SoundType.DECORATED_POT)
                .pushReaction(PushReaction.BLOCK).noOcclusion().dynamicShape());
        this.gift = gift;
    }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new FestivalEntity(pos, state); }
    @Override public RenderShape getRenderShape(BlockState state) { return RenderShape.ENTITYBLOCK_ANIMATED; }

    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (gift || level.isClientSide || type != Content.TYPE.get()) return null;
        return (world, pos, block, entity) -> FestivalEntity.tick(world, pos, block, (FestivalEntity)entity);
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        if (gift) return box(1.5,0,1.5,14.5,14,14.5);
        int height = world.getBlockEntity(pos) instanceof FestivalEntity fir ? TreeRules.height(fir.stage()) : 10;
        return box(1,0,1,15,Math.min(height,16),15);
    }

    @Override public void setPlacedBy(Level world, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        if (world instanceof net.minecraft.server.level.ServerLevel server) server.scheduleTick(pos, this, 2);
    }

    @Override protected void tick(BlockState state, net.minecraft.server.level.ServerLevel world, BlockPos pos, net.minecraft.util.RandomSource random) {
        if (world.getBlockEntity(pos) instanceof FestivalEntity entity) entity.sync();
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level world, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (!gift && stack.is(Content.item("sapling")) && world.getBlockEntity(pos) instanceof FestivalEntity fir && fir.stage() < 0) {
            if (!world.isClientSide && player.mayBuild()) {
                fir.plant();
                stack.consume(1, player);
            }
            return ItemInteractionResult.sidedSuccess(world.isClientSide);
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level world, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(world.getBlockEntity(pos) instanceof FestivalEntity entity)) return InteractionResult.PASS;
        if (gift && player.mayBuild()) {
            if (!world.isClientSide) {
                ItemStack box = asStack(entity);
                if (world.removeBlock(pos, false)) player.getInventory().placeItemBackInInventory(box);
            }
            return InteractionResult.sidedSuccess(world.isClientSide);
        }
        if (entity.stage() >= 0) return inspect(entity, player);
        return InteractionResult.PASS;
    }

    static InteractionResult inspect(FestivalEntity entity, Player player) {
        if (player instanceof net.minecraft.server.level.ServerPlayer server) TreeMenu.open(server, entity);
        return InteractionResult.sidedSuccess(player.level().isClientSide);
    }

    private ItemStack asStack(FestivalEntity entity) {
        ItemStack stack = new ItemStack(this);
        if (gift) stack.applyComponents(entity.components());
        return stack;
    }

    @Override protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        if (!(params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof FestivalEntity entity)) return List.of();
        List<ItemStack> loot = new ArrayList<>();
        loot.add(asStack(entity));
        if (!gift && entity.stage() >= 0) {
            loot.add(new ItemStack(Content.item("sapling")));
            entity.trim().nonEmptyItemsCopy().forEach(item -> {
                item.remove(Content.PATH.get());
                loot.add(item);
            });
        }
        return loot;
    }

    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        if (!next.is(this) && !gift && !level.isClientSide) {
            for (int i = 1; i <= 2; i++) {
                BlockState above = level.getBlockState(pos.above(i));
                if (above.is(Content.CROWN.get()) && above.getValue(CrownBlock.PART) == i) level.removeBlock(pos.above(i), false);
            }
        }
        super.onRemove(state, level, pos, next, moved);
    }
}
