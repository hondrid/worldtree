package com.worldtree;

import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** The vanilla blocks each species is built from, and the flower that blooms when it reaches a new tier. */
public record Palette(Block log, Block wood, Block leaves, Block sapling, Block flower, TagKey<Block> logs) {
    public static Palette of(Species species) {
        return switch (species) {
            case DARK_OAK -> new Palette(Blocks.DARK_OAK_LOG, Blocks.DARK_OAK_WOOD, Blocks.DARK_OAK_LEAVES,
                    Blocks.DARK_OAK_SAPLING, Blocks.ALLIUM, BlockTags.DARK_OAK_LOGS);
            case OAK -> new Palette(Blocks.OAK_LOG, Blocks.OAK_WOOD, Blocks.OAK_LEAVES,
                    Blocks.OAK_SAPLING, Blocks.DANDELION, BlockTags.OAK_LOGS);
            case BIRCH -> new Palette(Blocks.BIRCH_LOG, Blocks.BIRCH_WOOD, Blocks.BIRCH_LEAVES,
                    Blocks.BIRCH_SAPLING, Blocks.LILY_OF_THE_VALLEY, BlockTags.BIRCH_LOGS);
            case SPRUCE -> new Palette(Blocks.SPRUCE_LOG, Blocks.SPRUCE_WOOD, Blocks.SPRUCE_LEAVES,
                    Blocks.SPRUCE_SAPLING, Blocks.BLUE_ORCHID, BlockTags.SPRUCE_LOGS);
            case JUNGLE -> new Palette(Blocks.JUNGLE_LOG, Blocks.JUNGLE_WOOD, Blocks.JUNGLE_LEAVES,
                    Blocks.JUNGLE_SAPLING, Blocks.ORANGE_TULIP, BlockTags.JUNGLE_LOGS);
            case CHERRY -> new Palette(Blocks.CHERRY_LOG, Blocks.CHERRY_WOOD, Blocks.CHERRY_LEAVES,
                    Blocks.CHERRY_SAPLING, Blocks.PINK_TULIP, BlockTags.CHERRY_LOGS);
        };
    }
}
