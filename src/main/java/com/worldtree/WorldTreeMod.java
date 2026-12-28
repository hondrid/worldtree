package com.worldtree;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(WorldTreeMod.MODID)
public class WorldTreeMod {
    public static final String MODID = "worldtree";

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);

    public static final DeferredBlock<YggdrasilSaplingBlock> SAPLING = BLOCKS.register("yggdrasil_sapling",
            () -> new YggdrasilSaplingBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.DARK_OAK_SAPLING)));
    public static final DeferredItem<BlockItem> SAPLING_ITEM = ITEMS.registerSimpleBlockItem("yggdrasil_sapling", SAPLING);

    public WorldTreeMod(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        modBus.addListener(this::addToCreativeTab);

        NeoForge.EVENT_BUS.addListener(TreeEvents::onLevelTick);
        NeoForge.EVENT_BUS.addListener(TreeEvents::onRightClick);
        NeoForge.EVENT_BUS.addListener(TreeEvents::onCommands);
    }

    private void addToCreativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.NATURAL_BLOCKS) event.accept(SAPLING_ITEM.get());
    }
}
