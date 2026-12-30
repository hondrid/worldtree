package com.worldtree.client;

import com.worldtree.Species;
import com.worldtree.TreeEffects;
import com.worldtree.TreeShape;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** What makes one tree tower over the land: a shining crown, shafts of light below it, and spirit lights. */
final class Grandeur {
    private final TreeEffects.View view;
    private final int height;
    private final double crown;
    /** Leaves on the outside of the crown that sparkle. Finding them is slow, so it happens off the main thread. */
    private final CompletableFuture<List<TreeShape.Voxel>> leaves;
    /** Which of them have been seen in the world, so that missing or cut leaves do not shine. */
    private boolean[] present = new boolean[0];
    private int next;

    Grandeur(TreeEffects.View view) {
        this.view = view;
        height = view.species().height(view.tier());
        crown = view.species().crownRadius(view.tier());
        leaves = view.tier() < 2 ? CompletableFuture.completedFuture(List.of()) : CompletableFuture.supplyAsync(
                () -> TreeShape.outerLeaves(view.species(), view.seed(), view.tier(), view.tier() * 160), Util.backgroundExecutor());
    }

    int tier() { return view.tier(); }

    private List<TreeShape.Voxel> sparkles() {
        return leaves.isDone() && !leaves.isCompletedExceptionally() ? leaves.join() : List.of();
    }

    /** Checks a few leaves against the world. */
    void tick(ClientLevel level) {
        List<TreeShape.Voxel> all = sparkles();
        if (all.isEmpty()) return;
        if (present.length != all.size()) present = new boolean[all.size()];
        for (int i = 0; i < 16; i++) {
            next = (next + 1) % all.size();
            TreeShape.Voxel v = all.get(next);
            BlockPos pos = view.origin().offset(v.x(), v.y(), v.z());
            if (level.isLoaded(pos)) present[next] = level.getBlockState(pos).is(BlockTags.LEAVES);
        }
    }

    void render(Glow glow, ClientLevel level, float time, float night, float fade) {
        if (view.tier() < 2) return;
        Mood mood = Mood.of(view.species());
        float grown = view.tier() / 5f;
        glow.aura(view.origin());
        double middle = height * (view.species() == Species.SPRUCE ? 0.5 : 0.72);
        double away = Math.sqrt(glow.camera.distanceToSqr(Vec3.atCenterOf(view.origin()).add(0, middle, 0)));

        // Seen from outside, light spills around the edge of the crown.
        float outside = (float) Mth.clamp(away / crown - 1.1, 0, 1);
        glow.orb(0.5, middle, 0.5, crown * 2.1, mood.sap, fade * outside * grown * (0.12f + 0.26f * night));

        List<TreeShape.Voxel> all = sparkles();
        double size = Math.max(0.35, away * 0.007);
        // One leaf in eight carries a soft patch of light, and the patches together make the crown shine.
        double patch = Math.max(2, crown * 0.3);
        int pale = Glow.mix(mood.sap, 0xFFFFFF, 0.5f);
        for (int i = 0; i < all.size(); i++) {
            if (i >= present.length || !present[i]) continue;
            TreeShape.Voxel v = all.get(i);
            if (i % 8 == 0) {
                Vec3 at = glow.towardsEye(v.x() + 0.5, v.y() + 0.5, v.z() + 0.5, patch * 0.5);
                float breath = 0.75f + 0.25f * (float) Math.sin(time * 0.02 + i);
                glow.orb(at.x, at.y, at.z, patch, 1, mood.sap, fade * breath * outside * (0.13f + 0.3f * night), 8);
            }
            float twinkle = (float) Math.sin(time * (0.02 + (i % 7) * 0.006) + i * 2.4);
            if (twinkle < 0.1f) continue;
            Vec3 at = glow.towardsEye(v.x() + 0.5, v.y() + 0.5, v.z() + 0.5, 1.2);
            glow.spark(at.x, at.y, at.z, size * (0.6 + twinkle), pale, fade * twinkle * (0.35f + 0.55f * night));
        }
        if (view.tier() >= 3) drawShafts(glow, level, mood, time, night, fade * grown);
        drawSpirits(glow, mood, time, fade * (0.45f + 0.55f * night));
    }

    /** Sun or moon light falling through gaps in the crown, all leaning the same way. */
    private void drawShafts(Glow glow, ClientLevel level, Mood mood, float time, float night, float strength) {
        double lean = Mth.clamp(Math.sin(level.getSunAngle(glow.partialTick)), -0.6, 0.6) * (night > 0.5f ? 0.4 : -0.6);
        int color = Glow.mix(mood.haze, 0xFFF6E0, 0.4f * (1 - night));
        double top = height * (view.species() == Species.SPRUCE ? 0.3 : 0.62);
        int count = view.tier() * 6;
        for (int i = 0; i < count; i++) {
            double angle = i * 2.39996 + (view.seed() & 63);
            double reach = crown * (0.25 + 0.75 * Math.sqrt((i + 0.5) / count));
            double x = Math.cos(angle) * reach, z = Math.sin(angle) * reach;
            float shimmer = 0.55f + 0.45f * (float) Math.sin(time * 0.011 + i * 1.7);
            glow.shaft(x + lean * top, top, z + 0.25 * top, x, -6, z, 1.2 + i % 4, color,
                    strength * shimmer * (0.13f + 0.05f * night));
        }
    }

    /** Lights that wander through the grove, each with a fading tail. */
    private void drawSpirits(Glow glow, Mood mood, float time, float strength) {
        int count = view.tier() * 4;
        double trunk = view.species().trunkRadius(view.tier()) * 2;
        for (int i = 0; i < count; i++) {
            int color = Glow.mix(mood.sap, 0xFFFFFF, i % 3 * 0.3f);
            for (int tail = 11; tail >= 0; tail--) {
                double t = (time - tail * 3) * (i % 2 == 0 ? 1 : -1) * 0.004 + i * 40;
                double angle = t * (0.6 + i % 5 * 0.12) + i * 2.39996;
                double reach = trunk + 3 + crown * 0.95 * (0.5 + 0.5 * Math.sin(t * 0.9 + i));
                double y = 2.5 + height * 0.2 * (i % 4) / 3.0 + 2.5 * Math.sin(t * 2.3 + i * 1.3);
                float left = 1 - tail / 12f;
                glow.spark(0.5 + Math.cos(angle) * reach, y, 0.5 + Math.sin(angle) * reach, 0.12 + 0.25 * left, color, strength * left * left);
                if (tail == 0) {
                    glow.orb(0.5 + Math.cos(angle) * reach, y, 0.5 + Math.sin(angle) * reach, 1.6, color, strength * 0.45f);
                }
            }
        }
    }
}
