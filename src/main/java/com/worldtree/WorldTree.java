package com.worldtree;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** One planted tree: what it has been fed, and how far the current growth has got. */
public final class WorldTree {
    private static final int MAX_BLOCKS_PER_TICK = 40;

    public final BlockPos origin;
    final Species species;
    final long seed;
    int tier;          // highest finished tier
    int bonemeal;      // fed towards the next tier
    int progress;      // 0..Tiers.growthTicks(nextTier())
    int placed;        // blocks of the current plan already handled
    int water;         // last water count, not saved
    boolean forced;    // set by /worldtree finish
    long lastDayTime;
    private int bloomAge = -1; // ticks since the last tier-up while flowers open, not saved
    final CanopyLights lights = new CanopyLights();
    final BarkLights barkLights = new BarkLights();
    private List<TreeShape.Voxel> plan; // rebuilt from seed when needed

    WorldTree(Species species, BlockPos origin, long seed, long dayTime) {
        this.species = species;
        this.origin = origin;
        this.seed = seed;
        this.lastDayTime = dayTime;
        this.tier = 1;
    }

    boolean isMature() { return tier >= Tiers.MAX; }
    int nextTier() { return tier + 1; }
    boolean isFed() { return !isMature() && bonemeal >= Tiers.bonemeal(nextTier()); }
    boolean hasWater() { return !isMature() && water >= Tiers.water(nextTier()); }

    /** Takes up to {@code offered} bone meal and returns how much was used. */
    int feed(int offered) {
        if (isMature()) return 0;
        int used = Math.min(offered, Tiers.bonemeal(nextTier()) - bonemeal);
        bonemeal += used;
        return used;
    }

    void countWater(ServerLevel level) {
        if (isMature()) return;
        int radius = Tiers.waterRadius(nextTier());
        int found = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                if (x * x + z * z > radius * radius) continue;
                pos.set(origin.getX() + x, origin.getY(), origin.getZ() + z);
                if (!level.isLoaded(pos)) continue;
                for (int y = -6; y <= 2; y++) {
                    pos.setY(origin.getY() + y);
                    BlockState state = level.getBlockState(pos);
                    if (state.is(Blocks.WATER) && state.getFluidState().isSource()) found++;
                }
            }
        }
        water = found;
    }

    /** Returns true when anything that gets saved has changed. */
    boolean tick(ServerLevel level) {
        long now = level.getDayTime();
        // Day time jumps when players sleep, so sleeping speeds growth up.
        long passed = level.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT)
                ? Math.max(0, Math.min(now - lastDayTime, 24_000)) : 1;
        lastDayTime = now;

        if (!isFed() || !(forced || hasWater())) return false;

        if (level.isRaining()) passed += passed / 4;
        int duration = Tiers.growthTicks(nextTier());
        progress = (int) Math.min(duration, progress + passed);

        if (plan == null) plan = TreeShape.plan(species, seed, nextTier());
        int target = (int) ((long) plan.size() * progress / duration);
        int limit = forced ? 2000 : MAX_BLOCKS_PER_TICK;
        for (int i = 0; i < limit && placed < target; i++) {
            if (!apply(level, plan.get(placed), false)) break; // chunk not loaded: wait
            placed++;
        }

        if (placed >= plan.size()) {
            tier++;
            bonemeal = 0;
            progress = 0;
            placed = 0;
            forced = false;
            plan = null;
            bloomAge = 0;
            TreeEffects.tierUp(level, this);
        }
        return true;
    }

    /** Opens a few flowers on bare grass as the ring of light passes over it. */
    void bloom(ServerLevel level) {
        if (bloomAge < 0) return;
        double radius = bloomAge++ * TreeEffects.RING_SPEED;
        if (radius > TreeEffects.ringRadius(species, tier)) {
            bloomAge = -1;
            return;
        }
        if (radius < species.trunkRadius(tier) + 1 || level.random.nextInt(3) == 0) return;
        double angle = level.random.nextDouble() * Math.PI * 2;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(
                origin.getX() + (int) Math.round(Math.cos(angle) * radius), origin.getY() + 6,
                origin.getZ() + (int) Math.round(Math.sin(angle) * radius));
        if (!level.isLoaded(pos)) return;
        for (int i = 0; i < 13 && (level.getBlockState(pos).isAir() || level.getBlockState(pos).getBlock() instanceof WispBlock); i++) pos.move(0, -1, 0);
        if (!level.getBlockState(pos).is(Blocks.GRASS_BLOCK)) return;
        pos.move(0, 1, 0);
        if (level.getBlockState(pos).isAir()) {
            level.setBlock(pos.immutable(), Palette.of(species).flower().defaultBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    TreeEffects.View view() {
        TreeEffects.Vigor vigor = isMature() ? TreeEffects.Vigor.MATURE
                : !isFed() ? TreeEffects.Vigor.RESTING
                : forced || hasWater() ? TreeEffects.Vigor.GROWING : TreeEffects.Vigor.THIRSTY;
        return new TreeEffects.View(origin, species, seed, tier, bonemeal, vigor);
    }

    /** Places the whole of tier 1 at once, like a vanilla sapling. */
    void sprout(ServerLevel level) {
        TreeShape.plan(species, seed, 1).forEach(voxel -> apply(level, voxel, true));
    }

    private boolean apply(ServerLevel level, TreeShape.Voxel voxel, boolean sapling) {
        BlockPos pos = origin.offset(voxel.x(), voxel.y(), voxel.z());
        if (level.isOutsideBuildHeight(pos)) return true;
        if (!level.isLoaded(pos)) return false;

        BlockState current = level.getBlockState(pos);
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        Palette palette = Palette.of(species);

        if (voxel.kind() == TreeShape.Kind.WITHER) {
            if (current.is(palette.leaves())) level.setBlock(pos, Blocks.AIR.defaultBlockState(), flags);
            return true;
        }

        // Never replace fluids or anything a player would miss.
        if (!current.getFluidState().isEmpty()) return true;
        boolean soft = current.isAir() || current.canBeReplaced() || current.is(BlockTags.SAPLINGS);
        boolean leaf = voxel.kind() == TreeShape.Kind.LEAF;
        if (!leaf) {
            soft |= current.is(BlockTags.LEAVES);
            if (voxel.kind() == TreeShape.Kind.ROOT || voxel.kind() == TreeShape.Kind.TRUNK) {
                soft |= current.is(BlockTags.DIRT);
            }
            // Do not entomb a player; this leaves a small hole instead.
            AABB box = new AABB(pos);
            if (level.players().stream().anyMatch(p -> p.getBoundingBox().intersects(box))) return true;
        }
        if (!soft) return true;

        BlockState state;
        if (leaf) {
            state = palette.leaves().defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        } else if (voxel.kind() == TreeShape.Kind.TRUNK && sapling) {
            state = palette.log().defaultBlockState();
        } else {
            state = palette.wood().defaultBlockState();
        }
        level.setBlock(pos, state, flags);
        return true;
    }

    /** True if pos is close enough to the base to count as feeding this tree. */
    boolean isTrunk(BlockPos pos) {
        double reach = species.trunkRadius(tier) * 1.6 + 1.5;
        double dx = pos.getX() - origin.getX() - species.center;
        double dz = pos.getZ() - origin.getZ() - species.center;
        int dy = pos.getY() - origin.getY();
        return dy >= -3 && dy <= 6 && dx * dx + dz * dz <= reach * reach;
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("species", species.name());
        tag.putLong("origin", origin.asLong());
        tag.putLong("seed", seed);
        tag.putInt("tier", tier);
        tag.putInt("bonemeal", bonemeal);
        tag.putInt("progress", progress);
        tag.putInt("placed", placed);
        tag.putBoolean("forced", forced);
        tag.putLong("lastDayTime", lastDayTime);
        tag.putLongArray("groundLights", lights.save(false));
        tag.putLongArray("crownLights", lights.save(true));
        tag.putLongArray("barkLights", barkLights.save());
        return tag;
    }

    static WorldTree load(CompoundTag tag) {
        // Trees saved before there were species are all dark oak.
        Species species = tag.contains("species") ? Species.valueOf(tag.getString("species")) : Species.DARK_OAK;
        WorldTree tree = new WorldTree(species, BlockPos.of(tag.getLong("origin")), tag.getLong("seed"), tag.getLong("lastDayTime"));
        tree.tier = tag.getInt("tier");
        tree.bonemeal = tag.getInt("bonemeal");
        tree.progress = tag.getInt("progress");
        tree.placed = tag.getInt("placed");
        tree.forced = tag.getBoolean("forced");
        // Trees saved before there were lights have none yet and get them as they tick.
        tree.lights.load(tree.origin, tag.getLongArray("groundLights"), false);
        tree.lights.load(tree.origin, tag.getLongArray("crownLights"), true);
        tree.barkLights.load(tag.getLongArray("barkLights"));
        return tree;
    }
}
