package com.worldtree;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.LongStream;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;

/** The wisps that hover beside the trunk and branches of one tree. {@link CanopyLights} does the ground. */
final class BarkLights {
    /** No bark is further than this from a perch. Lower it for more light. */
    private static final int GAP = 12;
    /** Perches start above the light of the ground wisps. */
    private static final int LOWEST = 7;
    /** Bark that already gets this much light, from the sky or another wisp, is left alone. */
    private static final int BRIGHT_ENOUGH = 8;
    private static final int INTERVAL = 10, CHECKS = 8;

    /** Where each wisp is, by the piece of wood it belongs to. */
    private final Map<BlockPos, BlockPos> lit = new HashMap<>();
    /** Working out the perches of a big tree takes a moment, so it is done off the main thread. */
    private CompletableFuture<List<BlockPos>> perches = CompletableFuture.completedFuture(List.of());
    private int perchTier, next;

    /** Returns true when a wisp was added or lost. */
    boolean tick(ServerLevel level, WorldTree tree) {
        // Half an interval away from the ground lights, so the two never place on the same tick.
        if (level.getGameTime() % INTERVAL != INTERVAL / 2 || !level.isLoaded(tree.origin)) return false;
        if (tree.tier != perchTier) {
            perchTier = tree.tier;
            next = 0;
            Species species = tree.species;
            BlockPos origin = tree.origin;
            long seed = tree.seed;
            int tier = tree.tier;
            perches = CompletableFuture.supplyAsync(() -> TreeShape.perches(species, seed, tier, LOWEST, GAP).stream()
                    .map(v -> origin.offset(v.x(), v.y(), v.z())).toList(), Util.backgroundExecutor());
        }
        if (!perches.isDone() || perches.isCompletedExceptionally()) return false;

        List<BlockPos> spots = perches.join();
        boolean changed = false;
        for (int i = 0; i < CHECKS && !spots.isEmpty(); i++) {
            BlockPos wood = spots.get(next);
            next = (next + 1) % spots.size();
            if (!level.isLoaded(wood)) continue;
            boolean standing = level.getBlockState(wood).is(Palette.of(tree.species).logs());
            BlockPos old = lit.get(wood);
            if (old != null) {
                boolean glowing = CanopyLights.isWisp(level, old);
                if (glowing && standing) continue;
                if (glowing) level.removeBlock(old, false); // its branch was cut away
                lit.remove(wood);
                changed = true;
            }
            BlockPos pos = standing ? beside(level, wood) : null;
            if (pos == null || level.getRawBrightness(pos, 0) >= BRIGHT_ENOUGH) continue;
            level.setBlock(pos, WorldTreeMod.WISP_BLOCK.get().of(tree.species), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            lit.put(wood, pos);
            return true;
        }
        return changed;
    }

    /** Open air next to the wood: two blocks out if possible, or null if it is buried in leaves. */
    private static BlockPos beside(ServerLevel level, BlockPos wood) {
        for (int distance = 2; distance >= 1; distance--) {
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockPos pos = wood.relative(side, distance);
                if (isOpen(level, pos)) return pos;
            }
            if (isOpen(level, wood.below(distance))) return wood.below(distance);
        }
        return isOpen(level, wood.above()) ? wood.above() : null;
    }

    private static boolean isOpen(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) && level.getBlockState(pos).isAir();
    }

    /** Pairs of wood and wisp. */
    long[] save() {
        return lit.entrySet().stream().flatMapToLong(e ->
                LongStream.of(e.getKey().asLong(), e.getValue().asLong())).toArray();
    }

    void load(long[] pairs) {
        for (int i = 0; i + 1 < pairs.length; i += 2) lit.put(BlockPos.of(pairs[i]), BlockPos.of(pairs[i + 1]));
    }

    Iterable<BlockPos> all() { return lit.values(); }
}
