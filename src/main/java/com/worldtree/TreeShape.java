package com.worldtree;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Procedural tree geometry with no Minecraft imports. The same seed and tier always
 * give the same list, so a half-grown tree only has to save how far it got.
 */
public final class TreeShape {
    public enum Kind { ROOT, TRUNK, BRANCH, LEAF, WITHER }

    public record Voxel(int x, int y, int z, Kind kind) {}

    private record Pos(int x, int y, int z) {}

    /** The blocks to add (or wither) to go from tier-1 to tier, in growth order. */
    public static List<Voxel> plan(long seed, int tier) {
        Map<Pos, Kind> tree = new LinkedHashMap<>();
        List<Voxel> added = new ArrayList<>();
        for (int t = 1; t <= tier; t++) {
            added = grow(tree, seed, t);
        }
        return added;
    }

    private static List<Voxel> grow(Map<Pos, Kind> tree, long seed, int tier) {
        Random random = new Random(seed * 31 + tier);
        Map<Pos, Kind> part = new LinkedHashMap<>();
        if (tier == 1) {
            darkOak(part, random);
        } else {
            roots(part, random, tier);
            trunk(part, tier);
            crown(part, random, tier);
        }

        List<Voxel> added = new ArrayList<>();
        part.forEach((p, kind) -> {
            Kind old = tree.get(p);
            // Wood may take over an old leaf; nothing else is ever overwritten.
            if (old == null || (old == Kind.LEAF && kind != Kind.LEAF)) {
                tree.put(p, kind);
                added.add(new Voxel(p.x, p.y, p.z, kind));
            }
        });
        added.sort(Comparator.comparingInt((Voxel v) -> v.kind.ordinal())
                .thenComparingInt(v -> v.kind == Kind.ROOT ? Math.abs(v.x) + Math.abs(v.z) : v.y));

        // Old low foliage withers away as the crown climbs past it.
        if (tier > 1) {
            int cutoff = Tiers.HEIGHT[tier - 1] / 2;
            List<Pos> withered = new ArrayList<>();
            tree.forEach((p, kind) -> {
                if (kind == Kind.LEAF && p.y < cutoff && !part.containsKey(p)) withered.add(p);
            });
            for (Pos p : withered) {
                tree.remove(p);
                added.add(new Voxel(p.x, p.y, p.z, Kind.WITHER));
            }
        }
        return added;
    }

    private static void darkOak(Map<Pos, Kind> out, Random random) {
        for (int y = 0; y <= 6; y++)
            for (int x = 0; x <= 1; x++)
                for (int z = 0; z <= 1; z++) out.put(new Pos(x, y, z), Kind.TRUNK);
        blob(out, random, 0.5, 5.5, 0.5, 4.2, 1.2);
        blob(out, random, 0.5, 7.0, 0.5, 2.8, 1.2);
    }

    private static void trunk(Map<Pos, Kind> out, int tier) {
        int height = Tiers.HEIGHT[tier - 1];
        double base = Tiers.TRUNK_RADIUS[tier - 1];
        // Starts below ground so uneven terrain does not leave the trunk floating.
        for (int y = -3; y <= height * 4 / 5; y++) {
            double up = Math.max(0, y) / (double) height;
            double flare = Math.max(0, 1 - up / 0.12) * base * 0.45;
            double r = base * (1 - 0.5 * up) + flare;
            int reach = (int) Math.ceil(r) + 1;
            for (int x = -reach; x <= reach; x++)
                for (int z = -reach; z <= reach; z++) {
                    double dx = x - 0.5, dz = z - 0.5;
                    if (dx * dx + dz * dz <= r * r) out.put(new Pos(x, y, z), Kind.TRUNK);
                }
        }
    }

    private static void roots(Map<Pos, Kind> out, Random random, int tier) {
        double base = Tiers.TRUNK_RADIUS[tier - 1];
        double length = Tiers.ROOT_LENGTH[tier - 1];
        double turn = random.nextDouble() * Math.PI * 2;
        // Three great roots, one for each well, with smaller ones between them.
        int count = 3 + tier;
        for (int i = 0; i < count; i++) {
            boolean great = i < 3;
            double angle = great ? turn + i * Math.PI * 2 / 3 : turn + random.nextDouble() * Math.PI * 2;
            double reach = great ? length : length * (0.4 + 0.3 * random.nextDouble());
            double bend = (random.nextDouble() - 0.5) * 1.2;
            double end = angle + bend;
            limb(out, Kind.ROOT,
                    0.5, base * 0.9, 0.5,
                    0.5 + StrictMath.cos(angle) * reach * 0.55, base * 0.35, 0.5 + StrictMath.sin(angle) * reach * 0.55,
                    0.5 + StrictMath.cos(end) * reach, -4, 0.5 + StrictMath.sin(end) * reach,
                    base * (great ? 0.6 : 0.35));
        }
    }

    private static void crown(Map<Pos, Kind> out, Random random, int tier) {
        int height = Tiers.HEIGHT[tier - 1];
        double base = Tiers.TRUNK_RADIUS[tier - 1];
        double crown = Tiers.CROWN_RADIUS[tier - 1];
        int count = Tiers.BRANCHES[tier - 1];
        double turn = random.nextDouble() * Math.PI * 2;
        double puff = Math.max(3.0, crown * 0.24);

        for (int i = 0; i < count; i++) {
            double f = i / (double) count;
            double angle = turn + i * 2.39996 + (random.nextDouble() - 0.5) * 0.4; // golden angle
            double reach = crown * (1.0 - 0.35 * f) * (0.8 + 0.2 * random.nextDouble());
            double startY = height * (0.48 + 0.28 * f);
            double endY = startY + height * (0.08 + 0.12 * random.nextDouble());
            double ex = 0.5 + StrictMath.cos(angle) * reach;
            double ez = 0.5 + StrictMath.sin(angle) * reach;
            double mx = 0.5 + StrictMath.cos(angle) * reach * 0.5;
            double mz = 0.5 + StrictMath.sin(angle) * reach * 0.5;
            limb(out, Kind.BRANCH, 0.5, startY, 0.5, mx, endY + height * 0.04, mz, ex, endY, ez, base * 0.4);
            blob(out, random, ex, endY + 1, ez, puff, 0.55);
            blob(out, random, mx, endY + height * 0.05, mz, puff * 0.85, 0.55);
        }
        double top = height * 0.8;
        limb(out, Kind.BRANCH, 0.5, top, 0.5, 0.5, height * 0.87, 0.5, 0.5, height * 0.93, 0.5, base * 0.4);
        blob(out, random, 0.5, height * 0.92, 0.5, crown * 0.45, 0.45);
    }

    /** A tapering curve from a to c, pulled towards b. */
    private static void limb(Map<Pos, Kind> out, Kind kind,
                             double ax, double ay, double az, double bx, double by, double bz,
                             double cx, double cy, double cz, double thickness) {
        int steps = (int) (2 * (Math.abs(cx - ax) + Math.abs(cy - ay) + Math.abs(cz - az))) + 8;
        for (int i = 0; i <= steps; i++) {
            double t = i / (double) steps, u = 1 - t;
            double x = u * u * ax + 2 * u * t * bx + t * t * cx;
            double y = u * u * ay + 2 * u * t * by + t * t * cy;
            double z = u * u * az + 2 * u * t * bz + t * t * cz;
            double r = Math.max(0.9, thickness * (1 - 0.8 * t));
            for (int px = (int) Math.floor(x - r); px <= Math.ceil(x + r); px++)
                for (int py = (int) Math.floor(y - r); py <= Math.ceil(y + r); py++)
                    for (int pz = (int) Math.floor(z - r); pz <= Math.ceil(z + r); pz++) {
                        double dx = px - x, dy = py - y, dz = pz - z;
                        if (dx * dx + dy * dy + dz * dz <= r * r) out.put(new Pos(px, py, pz), kind);
                    }
        }
    }

    /** A ragged, flattened ball of leaves that never replaces wood. */
    private static void blob(Map<Pos, Kind> out, Random random, double x, double y, double z,
                             double radius, double squash) {
        double tall = Math.max(1.5, radius * squash);
        for (int px = (int) Math.floor(x - radius); px <= Math.ceil(x + radius); px++)
            for (int py = (int) Math.floor(y - tall); py <= Math.ceil(y + tall); py++)
                for (int pz = (int) Math.floor(z - radius); pz <= Math.ceil(z + radius); pz++) {
                    double dx = (px - x) / radius, dy = (py - y) / tall, dz = (pz - z) / radius;
                    if (dx * dx + dy * dy + dz * dz <= 0.8 + 0.35 * random.nextDouble()) {
                        out.putIfAbsent(new Pos(px, py, pz), Kind.LEAF);
                    }
                }
    }

    private TreeShape() {}
}
