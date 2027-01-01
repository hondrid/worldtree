package com.worldtree;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/** All world trees in one dimension, saved with the world. */
public final class TreeData extends SavedData {
    final List<WorldTree> trees = new ArrayList<>();
    /** Wisps of felled trees that still have to go out. */
    final List<BlockPos> fading = new ArrayList<>();

    static TreeData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                // File name from before the rename. Changing it would make every planted tree stop growing.
                new SavedData.Factory<>(TreeData::new, TreeData::load), "worldtree_trees");
    }

    WorldTree trunkAt(BlockPos pos) {
        for (WorldTree tree : trees) {
            if (tree.isTrunk(pos)) return tree;
        }
        return null;
    }

    void fadeOneLight(ServerLevel level) {
        for (int i = fading.size() - 1; i >= 0; i--) {
            BlockPos pos = fading.get(i);
            if (!level.isLoaded(pos)) continue;
            fading.remove(i);
            setDirty();
            if (level.getBlockState(pos).getBlock() instanceof WispBlock) level.removeBlock(pos, false);
            return;
        }
    }

    private static TreeData load(CompoundTag tag, HolderLookup.Provider registries) {
        TreeData data = new TreeData();
        ListTag list = tag.getList("trees", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) data.trees.add(WorldTree.load(list.getCompound(i)));
        for (long pos : tag.getLongArray("fading")) data.fading.add(BlockPos.of(pos));
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        trees.forEach(tree -> list.add(tree.save()));
        tag.put("trees", list);
        tag.putLongArray("fading", fading.stream().mapToLong(BlockPos::asLong).toArray());
        return tag;
    }
}
