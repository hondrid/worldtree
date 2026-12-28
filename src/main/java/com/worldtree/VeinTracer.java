package com.worldtree;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Works out where glowing veins run up a trunk by looking for the real wood surface, so they
 * follow a half-grown or partly chopped tree. No Minecraft imports. Call {@link #level} with
 * rising y, because the leaning cherry trunk is followed from one level to the next.
 */
public final class VeinTracer {
    /** Is there wood of this tree at an offset from the sapling? */
    public interface Wood { boolean at(int x, int y, int z); }

    /** An upright strip from (x0, z0) to (x1, z1), STEP tall, sitting just off the bark. */
    public record Strip(float x0, float z0, float x1, float z1, float y) {}

    private record Vein(double angle, double twist, double phase, double top) {}

    public static final float STEP = 0.25f;
    private static final double OFFSET = 0.01;

    private final Species species;
    private final int tier;
    private final List<Vein> veins = new ArrayList<>();
    private double centerX, centerZ;

    public VeinTracer(Species species, long seed, int tier) {
        this.species = species;
        this.tier = tier;
        // Not seeded by tier, so existing veins stay put when the tree grows.
        Random random = new Random(seed);
        int count = 2 + tier * 2;
        for (int i = 0; i < count; i++) {
            veins.add(new Vein(i * 2.39996 + random.nextDouble() * 0.4, (random.nextDouble() - 0.5) * 1.6,
                    random.nextDouble() * Math.PI * 2, 0.45 + 0.55 * random.nextDouble()));
        }
        centerX = centerZ = species.center;
    }

    public int bottom() { return 0; }
    public int top() { return TreeShape.trunkTop(species, tier); }

    public List<Strip> level(Wood wood, int y) {
        if (y == bottom()) centerX = centerZ = species.center;
        double radius = TreeShape.trunkRadiusAt(species, tier, y);
        if (species == Species.CHERRY) follow(wood, y);

        List<Strip> out = new ArrayList<>();
        double bend = Math.max(1.5, species.trunkRadius(tier));
        for (Vein vein : veins) {
            for (float part = 0; part < 1; part += STEP) {
                double h = y + part;
                if (h > vein.top * top()) break;
                double angle = vein.angle + vein.twist * h / species.height(tier)
                        + 0.3 * Math.sin(vein.phase + h * 1.26 / bend) + 0.06 * Math.sin(vein.phase * 3 + h * 4.8 / bend);
                trace(out, wood, angle, radius * 1.3 + 3, y, (float) h);
            }
        }
        return out;
    }

    /** Moves the centre to the middle of the wood around the previous level's centre. */
    private void follow(Wood wood, int y) {
        double reach = Math.max(2, species.trunkRadius(tier) * 1.1);
        double sumX = 0, sumZ = 0;
        int count = 0;
        for (int x = (int) Math.floor(centerX - reach); x <= centerX + reach; x++)
            for (int z = (int) Math.floor(centerZ - reach); z <= centerZ + reach; z++) {
                if (wood.at(x, y, z)) {
                    sumX += x;
                    sumZ += z;
                    count++;
                }
            }
        if (count > 0) {
            centerX = sumX / count;
            centerZ = sumZ / count;
        }
    }

    /** Walks block by block from outside the trunk to its centre and marks the first bark it meets. */
    private void trace(List<Strip> out, Wood wood, double angle, double reach, int y, float h) {
        double dx = -Math.cos(angle), dz = -Math.sin(angle);
        double sx = centerX + 0.5 - dx * reach, sz = centerZ + 0.5 - dz * reach;
        int x = (int) Math.floor(sx), z = (int) Math.floor(sz);
        if (wood.at(x, y, z)) return; // started inside a root
        int stepX = dx > 0 ? 1 : -1, stepZ = dz > 0 ? 1 : -1;
        double nextX = dx == 0 ? Double.MAX_VALUE : ((dx > 0 ? x + 1 : x) - sx) / dx;
        double nextZ = dz == 0 ? Double.MAX_VALUE : ((dz > 0 ? z + 1 : z) - sz) / dz;
        double half = (1 + tier) / 32.0;
        while (Math.min(nextX, nextZ) <= reach) {
            boolean alongX = nextX < nextZ;
            double t = alongX ? nextX : nextZ;
            if (alongX) {
                x += stepX;
                nextX += Math.abs(1 / dx);
            } else {
                z += stepZ;
                nextZ += Math.abs(1 / dz);
            }
            if (!wood.at(x, y, z)) continue;
            if (alongX) {
                float face = (float) ((stepX > 0 ? x : x + 1) - stepX * OFFSET);
                double mid = onFace(sz + dz * t, z, half);
                out.add(new Strip(face, (float) (mid - half), face, (float) (mid + half), h));
            } else {
                float face = (float) ((stepZ > 0 ? z : z + 1) - stepZ * OFFSET);
                double mid = onFace(sx + dx * t, x, half);
                out.add(new Strip((float) (mid - half), face, (float) (mid + half), face, h));
            }
            return;
        }
    }

    /** Snaps to the block's 16 pixel grid and keeps the strip from hanging over its edge. */
    private static double onFace(double at, int block, double half) {
        double snapped = Math.round((at - half) * 16) / 16.0 + half;
        return Math.max(block + half, Math.min(block + 1 - half, snapped));
    }
}
