package com.worldtree.client;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Blades of light among the grass near the player, and mist between them. They are only drawn, never placed. The tree's
 * heartbeat rolls out through them from the trunk.
 */
final class GlowGrass {
    /** Tiles of ground kept around the player, and blocks per tile. */
    private static final int SIDE = 9, TILE = 8;

    /** One tuft: position, tree, random number and how strongly it glows. */
    private record Tuft(int x, int y, int z, TreeGlow tree, int hash, float glow) {}

    @SuppressWarnings("unchecked")
    private final List<Tuft>[] tiles = new List[SIDE * SIDE];
    /** Where a bank of mist lies in each tile, if anywhere. */
    private final Tuft[] mist = new Tuft[SIDE * SIDE];
    private int next;

    GlowGrass() { clear(); }

    void clear() {
        Arrays.fill(tiles, List.of());
        Arrays.fill(mist, null);
    }

    /** Looks at one tile again each tick. */
    void tick(ClientLevel level, BlockPos player, List<TreeGlow> trees) {
        for (int n = 0; n < 2; n++) {
            next = (next + 1) % tiles.length;
            // Tiles have fixed places in the world and wrap around in the array as the player moves.
            int cx = Math.floorDiv(player.getX(), TILE) - SIDE / 2, cz = Math.floorDiv(player.getZ(), TILE) - SIDE / 2;
            int tx = cx + Math.floorMod(next % SIDE - cx, SIDE), tz = cz + Math.floorMod(next / SIDE - cz, SIDE);
            tiles[next] = look(level, tx * TILE, player.getY(), tz * TILE, trees);
            mist[next] = tiles[next].isEmpty() ? null : tiles[next].get(tiles[next].size() / 2);
        }
    }

    private static List<Tuft> look(ClientLevel level, int x0, int y, int z0, List<TreeGlow> trees) {
        TreeGlow nearest = null;
        float best = 0;
        for (TreeGlow tree : trees) {
            float here = Atmosphere.presence(tree, x0 + TILE / 2.0, z0 + TILE / 2.0);
            if (here > best) {
                best = here;
                nearest = tree;
            }
        }
        if (nearest == null || best < 0.05f) return List.of();
        List<Tuft> out = new ArrayList<>();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = x0; x < x0 + TILE; x++)
            for (int z = z0; z < z0 + TILE; z++) {
                int hash = (int) (Mth.getSeed(x, 0, z) >>> 16);
                if ((hash & 255) > 150 * best) continue;
                int ground = ground(level, x, y, z);
                if (ground == Integer.MIN_VALUE || !level.getBlockState(pos.set(x, ground - 1, z)).is(BlockTags.DIRT)) continue;
                out.add(new Tuft(x, ground, z, nearest, hash >>> 8, best));
            }
        return out;
    }

    /** The first open height above solid ground near y, or MIN_VALUE. */
    static int ground(ClientLevel level, int x, int y, int z) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, y + 8, z);
        boolean open = false;
        for (int i = 0; i < 24; i++) {
            BlockState state = level.getBlockState(pos);
            boolean solid = state.blocksMotion() || !state.getFluidState().isEmpty();
            if (solid && open) return pos.getY() + 1;
            open = !solid;
            pos.move(0, -1, 0);
        }
        return Integer.MIN_VALUE;
    }

    void render(Glow glow, float time, float night) {
        double reach = (SIDE / 2) * TILE;
        BlockPos base = BlockPos.containing(glow.camera);
        glow.light(base);
        for (Tuft m : mist) {
            if (m == null) continue;
            Mood mood = Mood.of(m.tree.view.species());
            for (int i = 0; i < 2; i++) {
                double phase = time * 0.004 + (m.hash & 255) + i * 2.5;
                double x = m.x + 5 * Math.sin(phase), z = m.z + 5 * Math.cos(phase * 0.8);
                double away = Math.hypot(x - glow.camera.x, z - glow.camera.z);
                // Thins out close to the eye, so that it never covers the view.
                float alpha = (float) (Mth.clamp((away - 3) / 8, 0, 1) * Mth.clamp((reach - away) / 10, 0, 1));
                glow.orb(x - base.getX(), m.y - base.getY() + 1.2 + i * 0.6, z - base.getZ(), 7 + (m.hash >> 8 & 3), 0.3,
                        Glow.mix(mood.sap, mood.haze, 0.6f), alpha * m.glow * (0.15f + 0.1f * night), 12);
            }
        }
        for (List<Tuft> tile : tiles) {
            for (Tuft t : tile) {
                double dx = t.x + 0.5 - glow.camera.x, dz = t.z + 0.5 - glow.camera.z;
                double away = Math.sqrt(dx * dx + dz * dz);
                if (away > reach || glow.isBehind(t.x - base.getX(), t.y - base.getY(), t.z - base.getZ(), 2)) continue;
                Mood mood = Mood.of(t.tree.view.species());
                double fromTree = WorldTreeClient.flatDistance(t.tree.view.origin(), t.x + 0.5, t.z + 0.5);
                float pulse = TreeGlow.pulse(time, (float) fromTree);
                float alpha = (float) Math.min(1, (reach - away) / 8) * t.glow * (0.25f + 0.35f * night + 0.6f * pulse);
                int tip = Glow.mix(mood.sap, 0xFFFFFF, 0.25f + 0.5f * pulse);
                int blades = 2 + (t.hash & 3);
                for (int b = 0; b < blades; b++) {
                    int h = t.hash * (31 + b * 58) >>> 3;
                    double x = t.x - base.getX() + (h & 15) / 16.0, z = t.z - base.getZ() + (h >> 4 & 15) / 16.0;
                    double tall = 0.35 + (h >> 8 & 15) / 22.0;
                    double angle = (h >> 12 & 15) * 0.4;
                    double sway = 0.12 * Math.sin(time * 0.05 + t.x * 0.35 + t.z * 0.2 + b);
                    glow.blade(x, t.y - base.getY(), z, angle, 0.06, tall, sway + 0.1, mood.sap, alpha * 0.15f, tip, alpha);
                    if (b == 0 && (t.hash & 60) == 0) {
                        glow.orb(x + sway + 0.1, t.y - base.getY() + tall, z, 0.22, tip, alpha);
                    }
                }
            }
        }
    }
}
