package com.worldtree;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A floating light under a world tree. You can walk, build and pour water through it as if it were air. */
public final class WispBlock extends Block {
    /** Which species it belongs to, for its colour. */
    static final IntegerProperty KIND = IntegerProperty.create("kind", 0, Species.values().length - 1);

    WispBlock() {
        super(BlockBehaviour.Properties.of().replaceable().noCollission().noOcclusion().noLootTable()
                .instabreak().pushReaction(PushReaction.DESTROY).lightLevel(state -> CanopyLights.LIGHT));
        registerDefaultState(stateDefinition.any().setValue(KIND, 0));
    }

    BlockState of(Species species) { return defaultBlockState().setValue(KIND, species.ordinal()); }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(KIND);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }

    /** The first speed value carries the species to the particle. */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        for (int i = 0; i < 2; i++) {
            level.addParticle(YggdrasilMod.WISP.get(), pos.getX() + 0.3 + random.nextDouble() * 0.4,
                    pos.getY() + 0.3 + random.nextDouble() * 0.4, pos.getZ() + 0.3 + random.nextDouble() * 0.4,
                    state.getValue(KIND), 0, 0);
        }
    }
}
