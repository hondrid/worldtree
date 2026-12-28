package com.worldtree;

/** Every balance number lives here. Array index 0 is tier 1. */
public final class Tiers {
    public static final int MAX = 5;
    private static final int[] BONEMEAL = {1, 32, 128, 384, 1024};
    private static final int[] WATER = {0, 8, 32, 96, 256};
    private static final int[] WATER_RADIUS = {0, 10, 18, 30, 48};
    /** Day-time ticks to grow into each tier: 2, 2.5, 3 and 4 Minecraft days. */
    private static final int[] GROWTH_TICKS = {0, 48_000, 60_000, 72_000, 96_000};

    public static final int[] HEIGHT = {8, 16, 32, 64, 140};
    public static final double[] TRUNK_RADIUS = {1.0, 1.8, 3.0, 5.0, 9.0};
    public static final int[] CROWN_RADIUS = {4, 8, 16, 28, 52};
    public static final int[] BRANCHES = {0, 5, 8, 12, 18};
    public static final int[] ROOT_LENGTH = {0, 9, 16, 28, 46};

    public static int bonemeal(int tier) { return BONEMEAL[tier - 1]; }
    public static int water(int tier) { return WATER[tier - 1]; }
    public static int growthTicks(int tier) { return GROWTH_TICKS[tier - 1]; }
    public static int waterRadius(int tier) { return WATER_RADIUS[tier - 1]; }

    private Tiers() {}
}
