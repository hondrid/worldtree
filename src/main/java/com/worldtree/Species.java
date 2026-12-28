package com.worldtree;

/** Size numbers for each kind of world tree. Array index 0 is tier 1. */
public enum Species {
    // heights, trunk radius, crown radius, branch count, root length
    DARK_OAK("yggdrasil_sapling", 0.5,
            new int[]{8, 16, 32, 64, 140}, new double[]{1.0, 1.8, 3.0, 5.0, 9.0},
            new int[]{4, 8, 16, 28, 52}, new int[]{0, 5, 8, 12, 18}, new int[]{0, 9, 16, 28, 46}),
    OAK("oak_world_sapling", 0,
            new int[]{7, 15, 30, 56, 115}, new double[]{0.5, 1.5, 2.6, 4.4, 8.0},
            new int[]{3, 7, 14, 26, 48}, new int[]{0, 7, 11, 16, 24}, new int[]{0, 8, 15, 26, 44}),
    BIRCH("birch_world_sapling", 0,
            new int[]{8, 19, 38, 74, 150}, new double[]{0.5, 1.2, 1.9, 3.0, 5.0},
            new int[]{2, 5, 9, 16, 28}, new int[]{0, 9, 15, 24, 38}, new int[]{0, 6, 11, 19, 32}),
    SPRUCE("spruce_world_sapling", 0,
            new int[]{9, 19, 37, 72, 150}, new double[]{0.5, 1.5, 2.6, 4.3, 7.5},
            new int[]{3, 7, 13, 24, 44}, new int[]{0, 6, 8, 11, 17}, new int[]{0, 8, 14, 25, 42}),
    JUNGLE("jungle_world_sapling", 0,
            new int[]{9, 20, 40, 76, 150}, new double[]{0.5, 1.6, 2.8, 4.6, 8.0},
            new int[]{3, 8, 15, 27, 50}, new int[]{0, 4, 5, 7, 9}, new int[]{0, 10, 18, 30, 48}),
    CHERRY("cherry_world_sapling", 0,
            new int[]{7, 13, 23, 42, 84}, new double[]{0.5, 1.5, 2.6, 4.4, 8.0},
            new int[]{4, 9, 18, 32, 56}, new int[]{0, 4, 5, 6, 8}, new int[]{0, 8, 15, 27, 45});

    public final String saplingId;
    /** Trunk centre within the sapling's block: 0.5 gives the dark oak 2x2. */
    public final double center;
    private final int[] height, crown, branches, root;
    private final double[] trunk;

    Species(String saplingId, double center, int[] height, double[] trunk, int[] crown, int[] branches, int[] root) {
        this.saplingId = saplingId;
        this.center = center;
        this.height = height;
        this.trunk = trunk;
        this.crown = crown;
        this.branches = branches;
        this.root = root;
    }

    public int height(int tier) { return height[tier - 1]; }
    public double trunkRadius(int tier) { return trunk[tier - 1]; }
    public int crownRadius(int tier) { return crown[tier - 1]; }
    int branches(int tier) { return branches[tier - 1]; }
    public int rootLength(int tier) { return root[tier - 1]; }
}
