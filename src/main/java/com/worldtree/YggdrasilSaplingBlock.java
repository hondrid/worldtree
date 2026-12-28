package com.worldtree;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public class YggdrasilSaplingBlock extends BushBlock implements BonemealableBlock {
    private static final VoxelShape SHAPE = Block.box(2, 0, 2, 14, 12, 14);

    private final Species species;
    private final MapCodec<YggdrasilSaplingBlock> codec;

    public YggdrasilSaplingBlock(Species species, Properties properties) {
        super(properties);
        this.species = species;
        this.codec = simpleCodec(p -> new YggdrasilSaplingBlock(species, p));
    }

    @Override
    protected MapCodec<? extends BushBlock> codec() {
        return codec;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    /** Bone meal is only used up if there is room for the trunk. */
    @Override
    public boolean isValidBonemealTarget(LevelReader level, BlockPos pos, BlockState state) {
        int width = species == Species.DARK_OAK ? 1 : 0;
        for (int y = 1; y < species.height(1); y++) {
            for (int x = 0; x <= width; x++) {
                for (int z = 0; z <= width; z++) {
                    BlockState above = level.getBlockState(pos.offset(x, y, z));
                    if (!above.isAir() && !above.canBeReplaced()) return false;
                }
            }
        }
        return true;
    }

    @Override
    public boolean isBonemealSuccess(Level level, RandomSource random, BlockPos pos, BlockState state) {
        return true;
    }

    @Override
    public void performBonemeal(ServerLevel level, RandomSource random, BlockPos pos, BlockState state) {
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        WorldTree tree = new WorldTree(species, pos.immutable(), random.nextLong(), level.getDayTime());
        tree.sprout(level);
        TreeData data = TreeData.get(level);
        data.trees.add(tree);
        data.setDirty();
    }
}
