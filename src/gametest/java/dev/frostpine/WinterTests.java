package dev.frostpine;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Frostpine.ID)
@PrefixGameTestTemplate(false)
public final class WinterTests {
    private static final BlockPos BASE = new BlockPos(2, 1, 2);

    @GameTest(template = "winter_lab")
    public static void decorationDrops(GameTestHelper test) {
        var level = test.getLevel();
        for (String id : java.util.stream.Stream.concat(Workshop.MOBS.stream(), Workshop.BOSSES.stream()).toList()) {
            if (id.equals("ender_dragon")) continue; // The dragon uses the end-of-animation event instead.
            var type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.get(
                    net.minecraft.resources.ResourceLocation.withDefaultNamespace(id));
            var mob = (net.minecraft.world.entity.LivingEntity) type.create(level);
            boolean boss = Workshop.BOSSES.contains(id);
            for (int seed = 0; seed < 24; seed++) {
                mob.getRandom().setSeed(seed);
                boolean expected = boss || mob.getRandom().nextInt(10)==0;
                mob.getRandom().setSeed(seed);
                var drops = new java.util.ArrayList<net.minecraft.world.entity.item.ItemEntity>();
                var event = new net.neoforged.neoforge.event.entity.living.LivingDropsEvent(
                        mob, mob.damageSources().generic(), drops, true);
                net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
                test.assertTrue(drops.size() == (expected ? 1 : 0), "Drop roll for " + id);
                if (expected) test.assertTrue(drops.getFirst().getItem().is(
                        Content.item(id + (boss ? "_trophy" : "_ornament"))), "Wrong drop for " + id);
            }
        }
        test.succeed();
    }

    @GameTest(template = "winter_lab")
    public static void componentRoundTrip(GameTestHelper test) {
        var lights = new ItemStack(Content.item("rgb"));
        lights.set(Content.PALETTE.get(), List.of(0xff00ff, 0, 0xffffff));
        lights.set(Content.MODE.get(), 3);
        lights.set(Content.PATH.get(), List.of(Trim.point(-90, .71), Trim.point(120, .33)));
        var gift = new ItemStack(Content.item("gift"));
        gift.set(Content.WRAPPED.get(), ItemContainerContents.fromItems(List.of(lights)));
        gift.set(Content.LABEL.get(), new Label("С праздником!", "Frostpine"));
        var access = test.getLevel().registryAccess();
        var ops = access.createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE);
        var encoded = ItemStack.CODEC.encodeStart(ops, gift).getOrThrow();
        var read = ItemStack.CODEC.parse(ops,encoded).getOrThrow();
        test.assertTrue(ItemStack.matches(gift,read),"Persistent component codec");
        var buffer = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),access);
        try {
            ItemStack.STREAM_CODEC.encode(buffer,read);
            test.assertTrue(ItemStack.matches(gift, ItemStack.STREAM_CODEC.decode(buffer)), "Component network codec");
        } finally {
            buffer.release();
        }
        test.succeed();
    }

    private static FestivalEntity plant(GameTestHelper test) {
        test.setBlock(BASE.below(), Blocks.STONE);
        test.setBlock(BASE, Content.POT.get());
        FestivalEntity tree = test.getBlockEntity(BASE);
        test.assertTrue(tree.stage() == -1, "New pot must be empty");
        tree.plant();
        test.assertTrue(tree.stage() == 0 && tree.treeLevel() == 1, "Missing sapling");
        return tree;
    }

    // Shift only this tree's timestamp. Other tests use the same level and clock.
    private static void age(FestivalEntity tree, long ticks) {
        var level = tree.getLevel();
        tree.put(Content.PLANTED.get(), level.getGameTime() - ticks);
        FestivalEntity.tick(level, tree.getBlockPos(), tree.getBlockState(), tree);
    }

    @GameTest(template = "winter_lab")
    public static void growthBoundaries(GameTestHelper test) {
        var tree = plant(test);
        for (int stage = 1; stage <= 4; stage++) {
            age(tree, 60_000L * stage - 1);
            test.assertTrue(tree.stage() == stage - 1, "Premature growth to stage " + stage);
            age(tree, 60_000L * stage);
            test.assertTrue(tree.stage() == stage, "Missed stage " + stage);
            test.assertBlockProperty(BASE.above(), CrownBlock.PART, 1);
            if (stage < 3) test.assertBlockPresent(Blocks.AIR, BASE.above(2));
            else test.assertBlockProperty(BASE.above(2), CrownBlock.PART, 2);
        }
        test.assertTrue(TreeRules.height(tree.stage()) == 46, "Wrong mature height");
        test.succeed();
    }

    @GameTest(template = "winter_lab")
    public static void obstructedGrowth(GameTestHelper test) {
        var tree = plant(test);
        test.setBlock(BASE.above(), Blocks.GLASS);
        test.setBlock(BASE.above(2), Blocks.STONE);
        age(tree, 240_000);
        test.assertTrue(tree.stage() == 0, "Grew through glass");
        test.assertBlockPresent(Blocks.GLASS, BASE.above());
        test.setBlock(BASE.above(), Blocks.AIR);
        age(tree, 240_000);
        test.assertTrue(tree.stage() == 2, "Must fit in two blocks");
        test.assertBlockPresent(Blocks.STONE, BASE.above(2));
        test.setBlock(BASE.above(2), Blocks.AIR);
        age(tree, 240_000);
        test.assertTrue(tree.stage() == 4, "Did not resume growth after obstruction was removed");
        test.assertBlockPresent(Content.CROWN.get(), BASE.above(2));
        test.succeed();
    }

    @GameTest(template = "winter_lab")
    public static void breakCrown(GameTestHelper test) {
        var tree = plant(test);
        age(tree, 240_000);
        tree.put(Content.TRIM.get(), ItemContainerContents.fromItems(List.of(new ItemStack(Content.item("bauble")))));
        test.getLevel().destroyBlock(test.absolutePos(BASE.above(2)), true);
        for (int i = 0; i < 3; i++) test.assertBlockPresent(Blocks.AIR, BASE.above(i));
        for (String item : List.of("pot", "sapling", "bauble")) {
            test.assertItemEntityCountIs(Content.item(item), BASE, 3.0, 1);
        }
        test.succeed();
    }

    @GameTest(template = "winter_lab")
    public static void morningPresent(GameTestHelper test) {
        var tree = plant(test);
        test.assertTrue(Math.abs(TreeRules.chance(tree.treeLevel()) - 0.005) < 1e-9, "Wrong starting chance");
        age(tree, 240_000);
        tree.put(Content.TRIM.get(), ItemContainerContents.fromItems(List.of(
                new ItemStack(Content.item("bauble")), new ItemStack(Content.item("star")),
                new ItemStack(Content.item("icicle")), new ItemStack(Content.item("pinecone")),
                new ItemStack(Content.item("garland")))));
        test.assertTrue(tree.treeLevel() == 10 && Math.abs(TreeRules.chance(tree.treeLevel()) - 0.1) < 1e-9,
                "Wrong maximum chance");
        // Call the successful-roll path. Only one adjacent square has a solid floor.
        var target = BASE.east();
        test.assertFalse(tree.present(test.getLevel()), "Gift placed without a floor");
        test.setBlock(target.below(), Blocks.STONE);
        test.assertTrue(tree.present(test.getLevel()), "Missed the only supported position");
        test.assertBlockPresent(Content.GIFT.get(), target);
        FestivalEntity gift = test.getBlockEntity(target);
        var reward = gift.components().getOrDefault(Content.WRAPPED.get(), ItemContainerContents.EMPTY);
        test.assertTrue(reward.nonEmptyStream().count() == 1, "Missing morning loot");
        test.assertFalse(tree.present(test.getLevel()), "Replaced an existing box");
        test.succeed();
    }

    private static ItemStack craft(GameTestHelper test, CraftingInput input) {
        var level = test.getLevel();
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level);
        test.assertTrue(recipe.isPresent(), "No registered recipe for " + input.items());
        return recipe.orElseThrow().value().assemble(input, level.registryAccess());
    }

    @GameTest(template = "winter_lab")
    public static void giftAndTag(GameTestHelper test) {
        var milk = new ItemStack(Items.MILK_BUCKET);
        milk.set(DataComponents.CUSTOM_NAME, Component.literal("Зимнее молоко"));
        var paper = new ItemStack(Content.item("wrapping"));
        var input = CraftingInput.of(2, 1, List.of(paper, milk));
        var gift = craft(test, input);
        test.assertTrue(gift.is(Content.item("gift")), "Missing gift");
        var level = test.getLevel();
        var remains = level.getRecipeManager().getRemainingItemsFor(RecipeType.CRAFTING, input, level);
        test.assertTrue(remains.stream().allMatch(ItemStack::isEmpty), "Duplicated bucket");
        var tag = new ItemStack(Items.NAME_TAG);
        tag.set(DataComponents.CUSTOM_NAME, Component.literal("С Новым годом!"));
        var signed = craft(test, CraftingInput.of(2, 1, List.of(tag, gift)));
        test.assertFalse(gift.has(Content.LABEL.get()), "Recipe mutated input");
        test.assertTrue(new Label("С Новым годом!", "").equals(signed.get(Content.LABEL.get())), "Tag lost");
        var contents = signed.getOrDefault(Content.WRAPPED.get(), ItemContainerContents.EMPTY);
        test.assertTrue(ItemStack.matches(milk, contents.copyOne()), "Gift changed the wrapped item");
        var nested = CraftingInput.of(2, 1, List.of(paper, signed));
        test.assertTrue(level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, nested, level).isEmpty(),
                "Nested gifts must be rejected");
        test.succeed();
    }

    @GameTest(template = "winter_lab")
    public static void orderedDyes(GameTestHelper test) {
        int red = DyeColor.RED.getTextureDiffuseColor() & 0xFFFFFF;
        int blue = DyeColor.BLUE.getTextureDiffuseColor() & 0xFFFFFF;
        for (String kind : List.of("tinsel", "rain")) {
            var base = kind.equals("tinsel") ? Items.PAPER : Items.IRON_NUGGET;
            var input = CraftingInput.of(3, 2, List.of(new ItemStack(Items.RED_DYE), new ItemStack(base),
                    new ItemStack(Items.BLUE_DYE), new ItemStack(Items.STRING), ItemStack.EMPTY, new ItemStack(Items.RED_DYE)));
            var trim = craft(test, input);
            test.assertTrue(trim.is(Content.item(kind)), "Wrong decoration for " + kind);
            test.assertTrue(List.of(red, blue, red).equals(trim.get(Content.PALETTE.get())),
                    "Dye order or repetitions changed for " + kind);
        }
        var garland = craft(test, CraftingInput.of(2, 2, List.of(new ItemStack(Items.REDSTONE_TORCH),
                new ItemStack(Items.BLUE_DYE), new ItemStack(Items.STRING), ItemStack.EMPTY)));
        test.assertTrue(garland.is(Content.item("garland")) && List.of(blue).equals(garland.get(Content.PALETTE.get())),
                "Single-color garland lost dye");
        test.succeed();
    }
}
