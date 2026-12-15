package dev.frostpine;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.*;
import software.bernie.geckolib.util.GeckoLibUtil;

public final class FestivalEntity extends BlockEntity implements GeoBlockEntity {
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation SHAKE = RawAnimation.begin().thenLoop("shake");
    public boolean shaking, tagVisible;

    public FestivalEntity(BlockPos pos, BlockState state) { super(Content.TYPE.get(), pos, state); }
    public boolean gift() { return getBlockState().is(Content.GIFT.get()); }
    public int stage() { return components().getOrDefault(Content.STAGE.get(), -1); }
    public ItemContainerContents trim() { return components().getOrDefault(Content.TRIM.get(), ItemContainerContents.EMPTY); }
    public int treeLevel() { return TreeRules.level(stage(), (int)trim().nonEmptyStream().count()); }

    public <T> void put(DataComponentType<T> key, T value) {
        setComponents(DataComponentMap.builder().addAll(components()).set(key, value).build());
        if (level != null && !level.isClientSide) setChanged();
    }

    public void sync() {
        if (level instanceof ServerLevel server) DisplaySync.send(server, this);
    }

    void plant() {
        put(Content.PLANTED.get(), level.getGameTime());
        put(Content.MORNING.get(), Math.floorDiv(level.getDayTime(), 24_000L));
        put(Content.STAGE.get(), 0);
        sync();
    }

    public static void tick(Level level, BlockPos pos, BlockState state, FestivalEntity fir) {
        if (!(level instanceof ServerLevel server) || fir.stage() < 0) return;
        int target = TreeRules.stage(level.getGameTime() - fir.components().getOrDefault(Content.PLANTED.get(), level.getGameTime()));
        if (target > fir.stage() || level.getGameTime() % 40 == 0) fir.grow(server, target);

        long today = Math.floorDiv(level.getDayTime(), 24_000L);
        if (today > fir.components().getOrDefault(Content.MORNING.get(), today)) {
            fir.put(Content.MORNING.get(), today);
            if (Math.floorMod(level.getDayTime(), 24_000) < 1000 &&
                    server.random.nextDouble() < TreeRules.chance(fir.treeLevel())) fir.present(server);
        }
    }

    private void grow(ServerLevel server, int target) {
        int next = target;
        for (int i = 1; i < TreeRules.blocks(target); i++) {
            BlockPos above = worldPosition.above(i);
            var existing = server.getBlockState(above);
            if (server.isOutsideBuildHeight(above) || !(existing.isAir() || existing.is(Content.CROWN.get())
                    && existing.getValue(CrownBlock.PART) == i)) {
                while (TreeRules.blocks(next) > i) next--;
                break;
            }
            if (existing.isAir()) server.setBlockAndUpdate(above, Content.CROWN.get().defaultBlockState().setValue(CrownBlock.PART, i));
        }
        if (stage() != next) {
            put(Content.STAGE.get(), next);
            sync();
        }
    }

    public boolean present(ServerLevel server) {
        int start = server.random.nextInt(8);
        for (int j = 0; j < 8; j++) {
            int k = (j + start) % 8;
            if (k >= 4) k++;
            BlockPos p = worldPosition.offset(k % 3 - 1, 0, k / 3 - 1);
            if (!server.isEmptyBlock(p) || !server.getBlockState(p.below()).isFaceSturdy(server, p.below(), net.minecraft.core.Direction.UP)) continue;
            if (server.setBlockAndUpdate(p, Content.GIFT.get().defaultBlockState()) &&
                    server.getBlockEntity(p) instanceof FestivalEntity gift) {
                ItemStack reward = switch (server.random.nextInt(10)) {
                    case 0 -> new ItemStack(Items.DIAMOND);
                    case 1, 2 -> new ItemStack(Items.EMERALD, 2);
                    case 3 -> new ItemStack(Items.GOLDEN_APPLE);
                    case 4, 5 -> new ItemStack(Items.GOLD_INGOT, 3);
                    default -> new ItemStack(Items.COOKIE, 8);
                };
                gift.put(Content.WRAPPED.get(), ItemContainerContents.fromItems(List.of(reward)));
                gift.sync();
                return true;
            }
        }
        return false;
    }

    @Override public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "display", 1, state -> state.setAndContinue(shaking ? SHAKE : IDLE)));
    }
    @Override public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
}
