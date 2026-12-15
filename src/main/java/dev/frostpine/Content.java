package dev.frostpine;

import java.util.*;
import java.util.function.Supplier;
import com.mojang.serialization.Codec;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class Content {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Frostpine.ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Frostpine.ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Frostpine.ID);
    private static final DeferredRegister.DataComponents DATA =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Frostpine.ID);
    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Frostpine.ID);

    public static final Supplier<DataComponentType<Long>> PLANTED = DATA.registerComponentType("planted", b -> b.persistent(Codec.LONG));
    public static final Supplier<DataComponentType<Long>> MORNING = DATA.registerComponentType("morning", b -> b.persistent(Codec.LONG));
    public static final Supplier<DataComponentType<Integer>> STAGE = DATA.registerComponentType("stage", b -> b.persistent(Codec.intRange(0,4)));
    public static final Supplier<DataComponentType<ItemContainerContents>> WRAPPED = inventory("wrapped");
    public static final Supplier<DataComponentType<ItemContainerContents>> TRIM = inventory("trim");

    public static final Supplier<DataComponentType<Label>> LABEL = DATA.registerComponentType("label", b -> b.persistent(Label.CODEC));
    public static final Supplier<DataComponentType<List<Integer>>> PALETTE = DATA.registerComponentType("palette",
            b -> b.persistent(Codec.intRange(0, 0xffffff).listOf(1, 8)));
    public static final Supplier<DataComponentType<Integer>> MODE = DATA.registerComponentType("mode", b -> b.persistent(Codec.intRange(0, 3)));
    public static final Supplier<DataComponentType<List<Integer>>> PATH = DATA.registerComponentType("path",
            b -> b.persistent(Codec.intRange(0, 359999).listOf(2, Trim.MAX_POINTS)));

    private static Supplier<DataComponentType<ItemContainerContents>> inventory(String name) {
        return DATA.registerComponentType(name, b -> b.persistent(ItemContainerContents.CODEC)
                .networkSynchronized(ItemContainerContents.STREAM_CODEC));
    }

    public static final Supplier<FestivalBlock> POT = BLOCKS.register("pot", () -> new FestivalBlock(false));
    public static final Supplier<FestivalBlock> GIFT = BLOCKS.register("gift", () -> new FestivalBlock(true));
    public static final Supplier<CrownBlock> CROWN = BLOCKS.register("crown", CrownBlock::new);
    public static final Supplier<BlockEntityType<FestivalEntity>> TYPE = ENTITIES.register("display",
            () -> BlockEntityType.Builder.of(FestivalEntity::new, POT.get(), GIFT.get()).build(null));
    private static final Map<String, Supplier<? extends Item>> CATALOG = new LinkedHashMap<>();

    private static void add(String name, Supplier<? extends Item> factory) {
        CATALOG.put(name, ITEMS.register(name, factory));
    }

    public static Item item(String name) {
        return CATALOG.get(name).get();
    }

    static void register(IEventBus bus) {
        add("pot", () -> new DisplayItem(POT.get(), "pot", 16));
        add("gift", () -> new DisplayItem(GIFT.get(), "gift", 1));
        add("sapling", () -> new FestiveItem("sapling"));
        for (String name : List.of("wrapping", "bauble", "icicle", "pinecone", "star", "garland", "multicolor", "rgb", "tinsel", "rain"))
            add(name, () -> new FestiveItem(name));
        Workshop.MOBS.forEach(mob -> add(mob + "_ornament", () -> new FestiveItem(mob + "_ornament")));
        Workshop.BOSSES.forEach(mob -> add(mob + "_trophy", () -> new FestiveItem(mob + "_trophy")));
        TABS.register("winter", () -> CreativeModeTab.builder()
                .title(Component.literal("Frostpine"))
                .icon(() -> new ItemStack(item("sapling")))
                .displayItems((params, out) -> CATALOG.forEach((id, entry) -> {
                    var sample = new ItemStack(entry.get());
                    if (id.equals("gift")) {
                        sample.set(WRAPPED.get(), ItemContainerContents.fromItems(List.of(new ItemStack(Items.COOKIE))));
                    }
                    out.accept(sample);
                }))
                .build());
        DATA.register(bus);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        TABS.register(bus);
    }
}
