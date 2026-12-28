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

    static TreeData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(TreeData::new, TreeData::load), "worldtree_trees");
    }

    WorldTree trunkAt(BlockPos pos) {
        for (WorldTree tree : trees) {
            if (tree.isTrunk(pos)) return tree;
        }
        return null;
    }

    private static TreeData load(CompoundTag tag, HolderLookup.Provider registries) {
        TreeData data = new TreeData();
        ListTag list = tag.getList("trees", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) data.trees.add(WorldTree.load(list.getCompound(i)));
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        trees.forEach(tree -> list.add(tree.save()));
        tag.put("trees", list);
        return tag;
    }
}
