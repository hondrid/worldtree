package com.worldtree;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Procedural tree geometry with no Minecraft imports. The same species, seed and tier
 * always give the same list, so a half-grown tree only has to save how far it got.
 */
public final class TreeShape {
    public enum Kind { ROOT, TRUNK, BRANCH, LEAF, WITHER }

    public record Voxel(int x, int y, int z, Kind kind) {}

    private record Pos(int x, int y, int z) {}

    /** The blocks to add (or wither) to go from tier-1 to tier, in growth order. */
    public static List<Voxel> plan(Species species, long seed, int tier) {
        Map<Pos, Kind> tree = new LinkedHashMap<>();
        List<Voxel> added = new ArrayList<>();
        for (int t = 1; t <= tier; t++) {
            added = grow(tree, species, seed, t);
        }
        return added;
    }

    /**
     * Pieces of bare trunk and branch, from the bottom up, picked so that no other bark at or above
     * {@code lowest} is more than {@code gap} steps from one. Rebuilds the whole tree, so it is slow.
     */
    public static List<Voxel> perches(Species species, long seed, int tier, int lowest, int gap) {
        Map<Pos, Kind> tree = new LinkedHashMap<>();
        for (int t = 1; t <= tier; t++) grow(tree, species, seed, t);

        List<Pos> bark = new ArrayList<>();
        tree.forEach((p, kind) -> {
            if (kind != Kind.LEAF && p.y >= lowest && !(isWood(tree, p.x + 1, p.y, p.z) && isWood(tree, p.x - 1, p.y, p.z)
                    && isWood(tree, p.x, p.y, p.z + 1) && isWood(tree, p.x, p.y, p.z - 1))) bark.add(p);
        });
        bark.sort(Comparator.comparingInt(Pos::y).thenComparingInt(Pos::x).thenComparingInt(Pos::z));

        List<Voxel> out = new ArrayList<>();
        // Chosen perches by gap-sized cell, so only nearby ones have to be compared.
        Map<Pos, List<Pos>> cells = new HashMap<>();
        for (Pos p : bark) {
            int cx = Math.floorDiv(p.x, gap), cy = Math.floorDiv(p.y, gap), cz = Math.floorDiv(p.z, gap);
            if (isCovered(cells, p, cx, cy, cz, gap)) continue;
            cells.computeIfAbsent(new Pos(cx, cy, cz), c -> new ArrayList<>()).add(p);
            out.add(new Voxel(p.x, p.y, p.z, tree.get(p)));
        }
        return out;
    }

    /** Up to {@code count} leaves with open air beside or above them, spread evenly. Slow, like perches. */
    public static List<Voxel> outerLeaves(Species species, long seed, int tier, int count) {
        Map<Pos, Kind> tree = new LinkedHashMap<>();
        for (int t = 1; t <= tier; t++) grow(tree, species, seed, t);
        List<Voxel> out = new ArrayList<>();
        tree.forEach((p, kind) -> {
            if (kind == Kind.LEAF && !(tree.containsKey(new Pos(p.x + 1, p.y, p.z)) && tree.containsKey(new Pos(p.x - 1, p.y, p.z))
                    && tree.containsKey(new Pos(p.x, p.y, p.z + 1)) && tree.containsKey(new Pos(p.x, p.y, p.z - 1))
                    && tree.containsKey(new Pos(p.x, p.y + 1, p.z)))) out.add(new Voxel(p.x, p.y, p.z, kind));
        });
        Collections.shuffle(out, new Random(seed));
        return List.copyOf(out.subList(0, Math.min(count, out.size())));
    }

    private static boolean isWood(Map<Pos, Kind> tree, int x, int y, int z) {
        Kind kind = tree.get(new Pos(x, y, z));
        return kind != null && kind != Kind.LEAF;
    }

    private static boolean isCovered(Map<Pos, List<Pos>> cells, Pos p, int cx, int cy, int cz, int gap) {
        for (int x = cx - 1; x <= cx + 1; x++)
            for (int y = cy - 1; y <= cy + 1; y++)
                for (int z = cz - 1; z <= cz + 1; z++)
                    for (Pos o : cells.getOrDefault(new Pos(x, y, z), List.of())) {
                        if (Math.abs(o.x - p.x) + Math.abs(o.y - p.y) + Math.abs(o.z - p.z) <= gap) return true;
                    }
        return false;
    }

    private static List<Voxel> grow(Map<Pos, Kind> tree, Species species, long seed, int tier) {
        Random random = new Random(seed * 31 + tier);
        Map<Pos, Kind> part = new LinkedHashMap<>();
        if (tier == 1) {
            switch (species) {
                case DARK_OAK -> darkOak(part, random);
                case OAK -> youngOak(part, random);
                case BIRCH -> youngBirch(part, random);
                case SPRUCE -> spruceCrown(part, random, species, 1);
                case JUNGLE -> youngJungle(part, random);
                case CHERRY -> youngCherry(part, random);
            }
        } else {
            roots(part, random, species, tier);
            if (species != Species.CHERRY) trunk(part, species, tier);
            switch (species) {
                case DARK_OAK -> darkOakCrown(part, random, species, tier);
                case OAK -> oakCrown(part, random, species, tier);
                case BIRCH -> birchCrown(part, random, species, tier);
                case SPRUCE -> spruceCrown(part, random, species, tier);
                case JUNGLE -> jungleCrown(part, random, species, tier);
                case CHERRY -> cherry(part, random, species, tier);
            }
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
            int cutoff = species.height(tier) / 2;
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

    /** Highest trunk block. Spruce and birch run nearly to the tip; cherry forks low; the rest branch out below it. */
    public static int trunkTop(Species species, int tier) {
        int height = species.height(tier);
        return switch (species) {
            case SPRUCE -> height - 2;
            case BIRCH -> height * 9 / 10;
            case CHERRY -> height * 2 / 5;
            default -> height * 4 / 5;
        };
    }

    /** Trunk radius at a height above the sapling. Only a rough guide for the leaning cherry. */
    public static double trunkRadiusAt(Species species, int tier, int y) {
        double base = species.trunkRadius(tier);
        double up = Math.max(0, y) / (double) species.height(tier);
        double flare = Math.max(0, 1 - up / 0.12) * base * 0.45;
        return base * (1 - (species == Species.SPRUCE ? 0.85 : 0.5) * up) + flare;
    }

    private static void trunk(Map<Pos, Kind> out, Species species, int tier) {
        double c = species.center;
        int top = trunkTop(species, tier);
        // Starts below ground so uneven terrain does not leave the trunk floating.
        for (int y = -3; y <= top; y++) {
            double r = trunkRadiusAt(species, tier, y);
            int reach = (int) Math.ceil(r) + 1;
            for (int x = -reach; x <= reach; x++)
                for (int z = -reach; z <= reach; z++) {
                    double dx = x - c, dz = z - c;
                    if (dx * dx + dz * dz <= r * r) out.put(new Pos(x, y, z), Kind.TRUNK);
                }
        }
    }

    private static void roots(Map<Pos, Kind> out, Random random, Species species, int tier) {
        double base = species.trunkRadius(tier);
        double length = species.rootLength(tier);
        double c = species.center;
        // Jungle trees stand on tall buttress roots.
        double rise = species == Species.JUNGLE ? 2.2 : 0.9;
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
                    c, base * rise, c,
                    c + StrictMath.cos(angle) * reach * 0.55, base * 0.35, c + StrictMath.sin(angle) * reach * 0.55,
                    c + StrictMath.cos(end) * reach, -4, c + StrictMath.sin(end) * reach,
                    base * (great ? 0.6 : 0.35));
        }
    }

    private static void darkOakCrown(Map<Pos, Kind> out, Random random, Species species, int tier) {
        int height = species.height(tier);
        double base = species.trunkRadius(tier);
        double crown = species.crownRadius(tier);
        int count = species.branches(tier);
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

    private static void column(Map<Pos, Kind> out, int top) {
        for (int y = 0; y <= top; y++) out.put(new Pos(0, y, 0), Kind.TRUNK);
    }

    private static void youngOak(Map<Pos, Kind> out, Random random) {
        column(out, 4);
        blob(out, random, 0, 4.5, 0, 3.0, 0.8);
    }

    private static void youngBirch(Map<Pos, Kind> out, Random random) {
        column(out, 6);
        blob(out, random, 0, 5.5, 0, 2.0, 1.4);
    }

    private static void youngJungle(Map<Pos, Kind> out, Random random) {
        column(out, 7);
        blob(out, random, 0, 8, 0, 3.0, 0.45);
        blob(out, random, 1, 5, 0, 1.6, 0.6);
    }

    private static void youngCherry(Map<Pos, Kind> out, Random random) {
        column(out, 2);
        int side = random.nextBoolean() ? 1 : -1;
        limb(out, Kind.TRUNK, 0, 2, 0, side, 3, 0, side * 2, 5, 0, 0.9);
        blob(out, random, side * 2, 5.5, 0, 3.8, 0.45);
    }

    /** Oak: a stout trunk under one big round dome. */
    private static void oakCrown(Map<Pos, Kind> out, Random random, Species species, int tier) {
        int height = species.height(tier);
        double base = species.trunkRadius(tier);
        double crown = species.crownRadius(tier);
        int count = species.branches(tier);
        double turn = random.nextDouble() * Math.PI * 2;
        double puff = Math.max(3.0, crown * 0.27);
        double middle = height * 0.66, tall = height * 0.26;

        for (int i = 0; i < count; i++) {
            // Spread the branch tips evenly over the dome.
            double lift = -0.45 + 1.35 * (i + 0.5) / count;
            double flat = Math.sqrt(Math.max(0, 1 - lift * lift));
            double angle = turn + i * 2.39996;
            double reach = crown * 0.75 * flat * (0.85 + 0.15 * random.nextDouble());
            double ex = StrictMath.cos(angle) * reach, ez = StrictMath.sin(angle) * reach;
            double ey = middle + lift * tall;
            limb(out, Kind.BRANCH, 0, height * 0.42 + height * 0.2 * (i / (double) count), 0,
                    ex * 0.4, ey, ez * 0.4, ex, ey, ez, base * 0.45);
            blob(out, random, ex, ey, ez, puff, 0.8);
        }
        limb(out, Kind.BRANCH, 0, height * 0.78, 0, 0, height * 0.84, 0, 0, height * 0.9, 0, base * 0.4);
        blob(out, random, 0, height * 0.86, 0, crown * 0.45, 0.6);
    }

    /** Birch: tall and slender, with short upswept branches and a narrow oval crown. */
    private static void birchCrown(Map<Pos, Kind> out, Random random, Species species, int tier) {
        int height = species.height(tier);
        double base = species.trunkRadius(tier);
        double crown = species.crownRadius(tier);
        int count = species.branches(tier);
        double turn = random.nextDouble() * Math.PI * 2;
        double puff = Math.max(2.2, crown * 0.3);

        for (int i = 0; i < count; i++) {
            double f = (i + 0.5) / count;
            double angle = turn + i * 2.39996;
            double reach = crown * (0.35 + 0.65 * Math.sin(Math.PI * (0.15 + 0.75 * f)))
                    * (0.75 + 0.25 * random.nextDouble());
            double sy = height * (0.38 + 0.5 * f);
            double ey = sy + reach * 0.6;
            double ex = StrictMath.cos(angle) * reach, ez = StrictMath.sin(angle) * reach;
            limb(out, Kind.BRANCH, 0, sy, 0, ex * 0.7, sy + 1, ez * 0.7, ex, ey, ez, base * 0.4);
            blob(out, random, ex, ey, ez, puff, 1.1);
        }
        blob(out, random, 0, height * 0.93, 0, puff, 1.8);
    }

    /** Spruce: stacked whorls of drooping boughs that narrow to a point. */
    private static void spruceCrown(Map<Pos, Kind> out, Random random, Species species, int tier) {
        int height = species.height(tier);
        double base = species.trunkRadius(tier);
        double crown = species.crownRadius(tier);
        if (tier == 1) {
            column(out, height - 2);
            for (int y = 2; y < height; y++) {
                double r = crown * (height - y) / (height - 2.0) - (y % 2 == 0 ? 0 : 1);
                if (r > 0) blob(out, random, 0, y, 0, Math.max(0.8, r), 0.2);
            }
            out.putIfAbsent(new Pos(0, height, 0), Kind.LEAF);
            return;
        }
        int layers = species.branches(tier);
        double turn = random.nextDouble() * Math.PI * 2;
        for (int layer = 0; layer < layers; layer++) {
            double f = layer / (double) layers;
            double y = height * (0.25 + 0.68 * f);
            double reach = crown * (1 - 0.85 * f);
            int boughs = Math.max(5, (int) (reach / 3.5) + 4);
            for (int i = 0; i < boughs; i++) {
                double angle = turn + layer * 0.8 + i * Math.PI * 2 / boughs;
                double length = reach * (0.85 + 0.15 * random.nextDouble());
                double ex = StrictMath.cos(angle) * length, ez = StrictMath.sin(angle) * length;
                double ey = y - length * 0.22;
                limb(out, Kind.BRANCH, 0, y, 0, ex * 0.55, y + length * 0.04, ez * 0.55, ex, ey, ez, base * 0.22);
                double puff = Math.max(1.8, reach * 0.17);
                blob(out, random, ex * 0.45, y, ez * 0.45, puff * 1.2, 0.35);
                blob(out, random, ex * 0.75, (y + ey) / 2 + 1, ez * 0.75, puff, 0.35);
                blob(out, random, ex, ey + 0.5, ez, puff * 0.6, 0.5);
            }
        }
        double tip = Math.max(2.0, crown * 0.12);
        blob(out, random, 0, height * 0.94, 0, tip, 1.2);
        for (int y = height - 2; y <= height; y++) out.putIfAbsent(new Pos(0, y, 0), Kind.LEAF);
    }

    /** Jungle: a long bare trunk, a few heavy arms holding flat pads, and stray tufts. */
    private static void jungleCrown(Map<Pos, Kind> out, Random random, Species species, int tier) {
        int height = species.height(tier);
        double base = species.trunkRadius(tier);
        double crown = species.crownRadius(tier);
        int arms = species.branches(tier);
        double turn = random.nextDouble() * Math.PI * 2;

        for (int i = 0; i < arms; i++) {
            double angle = turn + i * Math.PI * 2 / arms + (random.nextDouble() - 0.5) * 0.6;
            double reach = crown * (0.55 + 0.25 * random.nextDouble());
            double ex = StrictMath.cos(angle) * reach, ez = StrictMath.sin(angle) * reach;
            double ey = height * (0.80 + 0.14 * random.nextDouble());
            limb(out, Kind.BRANCH, 0, height * 0.72, 0, ex * 0.3, ey, ez * 0.3, ex, ey, ez, base * 0.55);
            blob(out, random, ex, ey + 1, ez, Math.max(3.0, crown * 0.42), 0.3);
        }
        blob(out, random, 0, height * 0.93, 0, crown * 0.55, 0.3);
        for (int i = 0; i < arms; i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double y = height * (0.2 + 0.45 * random.nextDouble());
            double reach = base + crown * 0.2;
            double ex = StrictMath.cos(angle) * reach, ez = StrictMath.sin(angle) * reach;
            limb(out, Kind.BRANCH, 0, y, 0, ex * 0.6, y, ez * 0.6, ex, y + 1, ez, base * 0.25);
            blob(out, random, ex, y + 2, ez, Math.max(2.0, crown * 0.12), 0.55);
        }
    }

    /** Cherry: a leaning trunk that forks low into a wide, flat, weeping canopy. */
    private static void cherry(Map<Pos, Kind> out, Random random, Species species, int tier) {
        int height = species.height(tier);
        double base = species.trunkRadius(tier);
        double crown = species.crownRadius(tier);
        int arms = species.branches(tier);
        double turn = random.nextDouble() * Math.PI * 2;

        double fork = height * 0.4;
        double fx = StrictMath.cos(turn) * base * 1.3, fz = StrictMath.sin(turn) * base * 1.3;
        limb(out, Kind.TRUNK, 0, -3, 0, -fx * 0.5, fork * 0.5, -fz * 0.5, fx, fork, fz, base * 1.25);

        for (int i = 0; i < arms; i++) {
            double angle = turn + i * Math.PI * 2 / arms + (random.nextDouble() - 0.5) * 0.7;
            double reach = crown * (0.6 + 0.2 * random.nextDouble());
            double ex = fx + StrictMath.cos(angle) * reach, ez = fz + StrictMath.sin(angle) * reach;
            double ey = height * (0.66 + 0.2 * random.nextDouble());
            limb(out, Kind.BRANCH, fx, fork - 1, fz,
                    fx + (ex - fx) * 0.25, ey + height * 0.1, fz + (ez - fz) * 0.25, ex, ey, ez, base * 0.6);
            double puff = Math.max(3.0, crown * 0.36);
            blob(out, random, ex, ey + 1, ez, puff, 0.42);
            blob(out, random, (fx + ex) / 2, ey + height * 0.08, (fz + ez) / 2, puff, 0.42);
            // Hanging strands around the rim of each pad.
            for (int s = 0; s < 4 + tier * 3; s++) {
                double a = random.nextDouble() * Math.PI * 2;
                double d = puff * (0.4 + 0.45 * random.nextDouble());
                int x = (int) Math.round(ex + StrictMath.cos(a) * d);
                int z = (int) Math.round(ez + StrictMath.sin(a) * d);
                int drop = 2 + random.nextInt(Math.max(1, height / 7));
                for (int y = (int) ey; y >= ey - drop; y--) out.putIfAbsent(new Pos(x, y, z), Kind.LEAF);
            }
        }
        blob(out, random, fx, height * 0.88, fz, crown * 0.45, 0.3);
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
