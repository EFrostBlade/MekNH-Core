package c_y.meknh_core.common.bloomery;

import c_y.meknh_core.MekNHCore;
import c_y.meknh_core.api.multiblock.MultiblockRegistration;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.network.IContainerFactory;
import net.neoforged.neoforge.registries.*;

public final class BloomeryRegistration {
    public static final ResourceLocation ID = MekNHCore.rl("bloomery");
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MekNHCore.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MekNHCore.MODID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, MekNHCore.MODID);
    public static final DeferredBlock<BloomeryTopBlock> TOP = BLOCKS.registerBlock("bloomery_top",
            BloomeryTopBlock::new, BlockBehaviour.Properties.of().strength(3.5F, 6F)
                    .requiresCorrectToolForDrops().sound(SoundType.STONE).noOcclusion());
    private static final DeferredItem<BlockItem> TOP_ITEM = ITEMS.registerSimpleBlockItem(TOP);
    public static final DeferredItem<Item> BLOOM = ITEMS.registerSimpleItem("iron_bloom");
    public static final DeferredItem<Item> SLAG = ITEMS.registerSimpleItem("bloomery_slag");
    private static final DeferredItem<Item> DUST = ITEMS.registerSimpleItem("dust_bloomery_slag");
    public static final DeferredHolder<MenuType<?>, MenuType<BloomeryMenu>> MENU = MENUS.register("bloomery",
            () -> new MenuType<>((IContainerFactory<BloomeryMenu>) BloomeryMenu::new, FeatureFlags.VANILLA_SET));

    private BloomeryRegistration() {}

    public static void initialize(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        MENUS.register(bus);
        MultiblockRegistration.registerControllerFactory(ID, BloomeryBlockEntity::new);
        MultiblockRegistration.registerStaticControllerAssets(ID);
        bus.addListener((RegisterCapabilitiesEvent event) -> event.registerBlock(Capabilities.ItemHandler.BLOCK,
                (world, pos, state, be, side) -> {
                    if (side == null || side == net.minecraft.core.Direction.DOWN) return null;
                    var furnace = BloomeryTopBlock.controller(world, pos);
                    return furnace == null ? null : furnace.feed();
                }, TOP.get()));
        bus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() == CreativeModeTabs.BUILDING_BLOCKS) event.accept(TOP_ITEM.get());
            if (event.getTabKey() == CreativeModeTabs.INGREDIENTS) {
                event.accept(BLOOM.get());
                event.accept(SLAG.get());
                event.accept(DUST.get());
            }
        });
    }
}
