package dev.frostpine;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;

public final class CrownBlock extends Block {
    static final IntegerProperty PART = IntegerProperty.create("part", 1, 2);

    CrownBlock() {
        super(Properties.of().strength(1).sound(SoundType.GRASS).noOcclusion().dynamicShape().noLootTable()
                .pushReaction(PushReaction.BLOCK));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) { builder.add(PART); }
    @Override public RenderShape getRenderShape(BlockState state) { return RenderShape.INVISIBLE; }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        int part = state.getValue(PART);
        int height = world.getBlockEntity(pos.below(part)) instanceof FestivalEntity tree ? TreeRules.height(tree.stage()) : 46;
        int radius = part == 1 ? 8 : 5;
        return box(8-radius, 0, 8-radius, 8+radius, Math.clamp(height - 16*part, 1, 16), 8+radius);
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level world, BlockPos pos, Player player, BlockHitResult hit) {
        if (world.getBlockEntity(pos.below(state.getValue(PART))) instanceof FestivalEntity fir) return FestivalBlock.inspect(fir, player);
        return InteractionResult.PASS;
    }

    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        BlockPos base = pos.below(state.getValue(PART));
        if (!next.is(this) && !level.isClientSide && level.getBlockState(base).is(Content.POT.get()))
            level.destroyBlock(base, true);
        super.onRemove(state, level, pos, next, moved);
    }
}
