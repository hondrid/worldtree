package com.worldtree;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(YggdrasilMod.MODID)
public class YggdrasilMod {
    public static final String MODID = "yggdrasil";
    /** The mod id up to 0.4.0. Blocks and items saved under it still load, see {@link #keepOldName}. */
    private static final String OLD_MODID = "worldtree";

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);

    private static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(Registries.PARTICLE_TYPE, MODID);

    public static final Supplier<SimpleParticleType> MOTE = PARTICLES.register("mote", () -> new SimpleParticleType(false));
    public static final Supplier<SimpleParticleType> RUNE = PARTICLES.register("rune", () -> new SimpleParticleType(false));
    public static final Supplier<SimpleParticleType> FROST = PARTICLES.register("frost", () -> new SimpleParticleType(false));
    public static final Supplier<SimpleParticleType> PETAL = PARTICLES.register("petal", () -> new SimpleParticleType(false));
    public static final Supplier<SimpleParticleType> WISP = PARTICLES.register("wisp", () -> new SimpleParticleType(false));

    /** Has no item: only the trees place it. */
    static final DeferredBlock<WispBlock> WISP_BLOCK = BLOCKS.register("wisp", WispBlock::new);

    /** One sapling per species, in the order of the enum. */
    private static final List<DeferredItem<BlockItem>> SAPLING_ITEMS = new ArrayList<>();

    static {
        for (Species species : Species.values()) {
            String id = species.saplingId.toLowerCase(Locale.ROOT);
            DeferredBlock<YggdrasilSaplingBlock> block = BLOCKS.register(id, () -> new YggdrasilSaplingBlock(
                    species, BlockBehaviour.Properties.ofFullCopy(Palette.of(species).sapling())));
            SAPLING_ITEMS.add(ITEMS.registerSimpleBlockItem(id, block));
            keepOldName(BLOCKS, id);
            keepOldName(ITEMS, id);
        }
        keepOldName(BLOCKS, "wisp");
    }

    private static void keepOldName(DeferredRegister<?> register, String id) {
        register.addAlias(ResourceLocation.fromNamespaceAndPath(OLD_MODID, id), ResourceLocation.fromNamespaceAndPath(MODID, id));
    }

    public YggdrasilMod(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        PARTICLES.register(modBus);
        modBus.addListener(TreeEffects::register);
        modBus.addListener(this::addToCreativeTab);

        NeoForge.EVENT_BUS.addListener(TreeEvents::onLevelTick);
        NeoForge.EVENT_BUS.addListener(TreeEvents::onRightClick);
        NeoForge.EVENT_BUS.addListener(TreeEvents::onCommands);
    }

    private void addToCreativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.NATURAL_BLOCKS) {
            SAPLING_ITEMS.forEach(item -> event.accept(item.get()));
        }
    }
}
