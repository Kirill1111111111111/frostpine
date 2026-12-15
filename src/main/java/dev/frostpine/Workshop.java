package dev.frostpine;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class Workshop extends CustomRecipe {
    public static final List<String> MOBS = List.of(
            "zombie", "skeleton", "creeper", "spider", "enderman", "witch", "drowned",
            "husk", "stray", "bogged", "cave_spider", "zombie_villager", "pillager",
            "vindicator", "evoker", "ravager", "vex", "guardian", "phantom", "slime",
            "silverfish", "endermite", "breeze");
    public static final List<String> BOSSES = List.of("ender_dragon", "wither", "elder_guardian", "warden");

    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, Frostpine.ID);
    private static final Supplier<SimpleCraftingRecipeSerializer<Workshop>> SERIALIZER =
            SERIALIZERS.register("workshop", () -> new SimpleCraftingRecipeSerializer<>(Workshop::new));

    public Workshop(CraftingBookCategory category) {
        super(category);
    }

    public static void register(IEventBus modBus) {
        SERIALIZERS.register(modBus);
        NeoForge.EVENT_BUS.addListener(Workshop::onDrops);
        NeoForge.EVENT_BUS.addListener(Workshop::onDragonRemoved);
    }

    private static void onDrops(LivingDropsEvent event) {
        var mob = event.getEntity();
        if (!(mob.level() instanceof ServerLevel level) || mob.getType() == EntityType.ENDER_DRAGON
                || !level.getGameRules().getBoolean(GameRules.RULE_DOMOBLOOT)) return;

        var id = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
        if (!id.getNamespace().equals("minecraft")) return;
        String name = id.getPath();
        boolean trophy = BOSSES.contains(name);
        if (!trophy && (!MOBS.contains(name) || mob.getRandom().nextInt(10) != 0)) return;

        ItemStack decoration = new ItemStack(Content.item(name + (trophy ? "_trophy" : "_ornament")));
        var drop = new ItemEntity(level, mob.getX(), mob.getY() + 0.25, mob.getZ(), decoration);
        drop.setDefaultPickUpDelay();
        event.getDrops().add(drop);
    }

    // A lethal hit can occur above the void, before the dragon flies back to the portal.
    // Both normal death and /kill end with KILLED. Chunk unloads and discards do not.
    private static void onDragonRemoved(EntityLeaveLevelEvent event) {
        var dragon = event.getEntity();
        if (dragon.getType() != EntityType.ENDER_DRAGON || dragon.getRemovalReason() != Entity.RemovalReason.KILLED
                || !(event.getLevel() instanceof ServerLevel level)
                || !level.getGameRules().getBoolean(GameRules.RULE_DOMOBLOOT)) return;

        double x = dragon.getX(), y = dragon.getY(), z = dragon.getZ();
        if (level.dimension() == Level.END && level.hasChunk(0, 0)) {
            x = 5.5;
            y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 5, 0) + 0.5;
            z = 0.5;
        }
        var drop = new ItemEntity(level, x, y, z, new ItemStack(Content.item("ender_dragon_trophy")));
        drop.setDefaultPickUpDelay();
        level.addFreshEntity(drop);
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return SERIALIZER.get();
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return !craft(input).isEmpty();
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        return craft(input);
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        // A wrapped milk bucket is still full. Returning an empty one as well duplicates it.
        if (input.items().stream().anyMatch(stack -> stack.is(Content.item("wrapping")))) {
            return NonNullList.withSize(input.size(), ItemStack.EMPTY);
        }
        return super.getRemainingItems(input);
    }

    private static ItemStack take(List<ItemStack> parts, Item item) {
        for (int i = 0; i < parts.size(); i++) {
            if (parts.get(i).is(item)) return parts.remove(i);
        }
        return ItemStack.EMPTY;
    }

    private static ItemStack craft(CraftingInput input) {
        if (input.ingredientCount() < 2 || input.ingredientCount() > 9) return ItemStack.EMPTY;
        List<ItemStack> parts = new ArrayList<>(input.items());
        parts.removeIf(ItemStack::isEmpty);

        if (!take(parts, Content.item("wrapping")).isEmpty()) {
            ItemStack tag = parts.size() == 2 ? take(parts, Items.NAME_TAG) : ItemStack.EMPTY;
            if (parts.size() != 1) return ItemStack.EMPTY;
            ItemStack original = parts.getFirst();
            if (original.is(Content.item("gift")) || original.has(Content.WRAPPED.get())) return ItemStack.EMPTY;
            ItemStack gift = new ItemStack(Content.item("gift"));
            gift.set(Content.WRAPPED.get(), ItemContainerContents.fromItems(List.of(original.copyWithCount(1))));
            return tag.isEmpty() ? gift : attach(gift, tag);
        }

        ItemStack gift = take(parts, Content.item("gift"));
        if (!gift.isEmpty()) {
            if (parts.size() != 1 || !parts.getFirst().is(Items.NAME_TAG)
                    || gift.has(Content.LABEL.get())) return ItemStack.EMPTY;
            return attach(gift.copyWithCount(1), parts.getFirst());
        }

        // Remove only the base materials. Dye slots stay in row-major order, including repeats.
        String kind;
        if (!take(parts, Items.STRING).isEmpty()) {
            if (!take(parts, Items.PAPER).isEmpty()) kind = "tinsel";
            else if (!take(parts, Items.IRON_NUGGET).isEmpty()) kind = "rain";
            else if (!take(parts, Items.REDSTONE_TORCH).isEmpty()) kind = "garland";
            else return ItemStack.EMPTY;
        } else if (!take(parts, Items.GLASS_PANE).isEmpty() && !take(parts, Items.GOLD_NUGGET).isEmpty()) {
            kind = "bauble";
        } else {
            return ItemStack.EMPTY;
        }

        if (parts.isEmpty() || (parts.size() > 1 && (kind.equals("bauble") || kind.equals("garland")))) {
            return ItemStack.EMPTY;
        }
        List<Integer> palette = new ArrayList<>();
        for (ItemStack ingredient : parts) {
            DyeColor dye = DyeColor.getColor(ingredient);
            if (dye == null) return ItemStack.EMPTY;
            palette.add(dye.getTextureDiffuseColor() & 0xFFFFFF);
        }
        ItemStack decoration = new ItemStack(Content.item(kind));
        decoration.set(Content.PALETTE.get(), List.copyOf(palette));
        if (kind.equals("garland")) decoration.set(Content.MODE.get(), 0);
        return decoration;
    }

    private static ItemStack attach(ItemStack gift, ItemStack tag) {
        var customName = tag.get(DataComponents.CUSTOM_NAME);
        String message = customName == null ? "" : customName.getString();
        if (message.length() > 64) {
            message = message.substring(0, Character.isHighSurrogate(message.charAt(63)) ? 63 : 64);
        }
        gift.set(Content.LABEL.get(), new Label(message, ""));
        return gift;
    }
}
