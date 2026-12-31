package com.worldtree;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The wisps that light the shade of one tree. A few spots are looked at now and then, so trees of any
 * age get their lights, and lights that growth or building has covered come back somewhere sensible.
 */
final class CanopyLights {
    static final int LIGHT = 15;
    /** Light drops by one per block walked, so spots sit on a diagonal grid at most this far from any point. */
    private static final int GROUND_GAP = 6, CROWN_GAP = 12;
    private static final int ABOVE_GROUND = 3;
    /** Spots that still get this much sky light are left alone. */
    private static final int BRIGHT_ENOUGH = 8;
    /** At most one wisp is placed per interval, because each one makes nearby chunks redraw. */
    private static final int INTERVAL = 10, CHECKS = 8;

    private record Spot(int x, int z, boolean crown) {}

    /** Where each wisp of this tree is. Saved as plain positions. */
    private final Map<Spot, BlockPos> lit = new HashMap<>();
    private List<Spot> spots = List.of();
    private int spotsTier, next;

    /** Returns true when a wisp was added or lost. */
    boolean tick(ServerLevel level, WorldTree tree) {
        if (level.getGameTime() % INTERVAL != 0 || !level.isLoaded(tree.origin)) return false;
        int tier = tree.progress > 0 ? tree.nextTier() : tree.tier;
        if (tier != spotsTier) {
            spots = spots(tree.species, tier);
            spotsTier = tier;
            next = 0;
        }
        boolean changed = false;
        for (int i = 0; i < CHECKS && !spots.isEmpty(); i++) {
            Spot spot = spots.get(next);
            next = (next + 1) % spots.size();
            BlockPos column = tree.origin.offset(spot.x, 0, spot.z);
            if (!level.isLoaded(column)) continue;
            BlockPos old = lit.get(spot);
            if (old != null) {
                if (isWisp(level, old)) continue;
                lit.remove(spot);
                changed = true;
            }
            BlockPos pos = spot.crown ? underCrown(level, column, tier, tree.species) : overGround(level, column, tree.species);
            if (pos == null || level.getBrightness(LightLayer.SKY, pos) >= BRIGHT_ENOUGH) continue;
            level.setBlock(pos, YggdrasilMod.WISP_BLOCK.get().of(tree.species), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            lit.put(spot, pos);
            return true;
        }
        return changed;
    }

    private static List<Spot> spots(Species species, int tier) {
        List<Spot> out = new ArrayList<>();
        if (tier < 2) return out;
        // Crowns reach past their nominal radius, most of all the leaning cherry.
        int reach = (int) (species.crownRadius(tier) * 1.4) + 2;
        grid(out, reach, GROUND_GAP, false);
        if (tier >= 4) grid(out, reach, CROWN_GAP, true);
        out.sort((a, b) -> Integer.compare(a.x * a.x + a.z * a.z, b.x * b.x + b.z * b.z));
        return out;
    }

    private static void grid(List<Spot> out, int reach, int gap, boolean crown) {
        int n = reach / gap;
        for (int i = -n; i <= n; i++)
            for (int j = -n; j <= n; j++) {
                int x = i * gap, z = j * gap;
                if ((i + j) % 2 == 0 && x * x + z * z <= reach * reach) out.add(new Spot(x, z, crown));
            }
    }

    /** A little above the ground, water or roots, or above the roof of anything built there. */
    private static BlockPos overGround(ServerLevel level, BlockPos column, Species species) {
        BlockPos.MutableBlockPos pos = column.mutable().move(0, 20, 0);
        int lowest = column.getY() - 20;
        while (pos.getY() > lowest && isOpenOrTree(level.getBlockState(pos), species)) pos.move(0, -1, 0);
        if (pos.getY() == lowest || pos.getY() == column.getY() + 20) return null;
        pos.move(0, 1, 0);
        int top = column.getY() + 12;
        while (pos.getY() < top && level.getBlockState(pos).is(Palette.of(species).logs())) pos.move(0, 1, 0);
        BlockPos best = null;
        for (int i = 0; i < ABOVE_GROUND && isFree(level.getBlockState(pos)); i++) {
            best = pos.immutable();
            pos.move(0, 1, 0);
        }
        return best;
    }

    /** Just below the lowest leaves, if they are too high for the ground lights to reach. */
    private static BlockPos underCrown(ServerLevel level, BlockPos column, int tier, Species species) {
        BlockPos.MutableBlockPos pos = column.mutable();
        for (int y = 16; y <= species.height(tier); y++) {
            pos.setY(column.getY() + y);
            if (level.isOutsideBuildHeight(pos)) return null;
            if (!level.getBlockState(pos).is(BlockTags.LEAVES)) continue;
            pos.move(0, -2, 0);
            return isFree(level.getBlockState(pos)) ? pos.immutable() : null;
        }
        return null;
    }

    private static boolean isOpenOrTree(BlockState state, Species species) {
        return state.is(BlockTags.LEAVES) || state.is(Palette.of(species).logs())
                || !state.blocksMotion() && state.getFluidState().isEmpty();
    }

    /** Plants are left alone, so a wisp never eats a flower. */
    private static boolean isFree(BlockState state) {
        return state.isAir() || state.is(YggdrasilMod.WISP_BLOCK.get());
    }

    /** Unloaded chunks count as fine, so nothing is forgotten while they are away. */
    static boolean isWisp(ServerLevel level, BlockPos pos) {
        return !level.isLoaded(pos) || level.getBlockState(pos).is(YggdrasilMod.WISP_BLOCK.get());
    }

    // The spot is the wisp's own column, so only the position and layer need saving.
    long[] save(boolean crown) {
        return lit.entrySet().stream().filter(e -> e.getKey().crown == crown).mapToLong(e -> e.getValue().asLong()).toArray();
    }

    void load(BlockPos origin, long[] positions, boolean crown) {
        for (long packed : positions) {
            BlockPos pos = BlockPos.of(packed);
            lit.put(new Spot(pos.getX() - origin.getX(), pos.getZ() - origin.getZ(), crown), pos);
        }
    }

    /** Positions of every wisp, for clearing up after a felled tree. */
    Iterable<BlockPos> all() { return lit.values(); }
}
