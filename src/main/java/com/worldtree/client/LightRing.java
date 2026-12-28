package com.worldtree.client;

import com.worldtree.Species;
import com.worldtree.Tiers;
import com.worldtree.TreeEffects;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** The moment a tree reaches a new tier: a ring of light over the ground, and a beam when it is fully grown. */
final class LightRing {
    private static final int PIECES = 96;
    private static final int BEAM_TICKS = 400;

    private final BlockPos origin;
    private final Species species;
    private final int tier;
    private final double maxRadius;
    private int age;

    LightRing(TreeEffects.TierUp up) {
        origin = up.origin();
        species = up.species();
        tier = up.tier();
        maxRadius = TreeEffects.ringRadius(species, tier);
    }

    private boolean isFinal() { return tier >= Tiers.MAX; }

    /** Returns true when it is over. */
    boolean tick() {
        age++;
        return age * TreeEffects.RING_SPEED > maxRadius && (!isFinal() || age > BEAM_TICKS);
    }

    /** Bigger trees ring deeper. */
    void playSounds(ClientLevel level, LocalPlayer player) {
        if (WorldTreeClient.flatDistance(origin, player.getX(), player.getZ()) > maxRadius + 96) return;
        float volume = 2 + tier, pitch = 0.9f - tier * 0.08f;
        double x = origin.getX() + 0.5, y = origin.getY() + 1, z = origin.getZ() + 0.5;
        level.playLocalSound(x, y, z, SoundEvents.BELL_BLOCK, SoundSource.AMBIENT, volume, pitch, false);
        level.playLocalSound(x, y, z, SoundEvents.BELL_RESONATE, SoundSource.AMBIENT, volume, pitch, false);
    }

    void render(Glow glow, ClientLevel level) {
        float time = age + glow.partialTick;
        double radius = time * TreeEffects.RING_SPEED;
        int color = Mood.of(species).sap;
        if (radius < maxRadius && glow.sees(new AABB(origin).inflate(radius, 16, radius))) {
            glow.light(origin);
            float alpha = (float) (1 - radius / maxRadius);
            drawRing(glow, level, radius, 1.6, color, alpha);
            drawRing(glow, level, radius * 0.88, 0.8, color, alpha * 0.5f);
        }
        if (isFinal() && time < BEAM_TICKS) {
            glow.light(origin);
            float alpha = Math.min(1, Math.min(time / 40, (BEAM_TICKS - time) / 100));
            drawBeam(glow, species.trunkRadius(tier) * 1.8, color, alpha * 0.3f);
            drawBeam(glow, species.trunkRadius(tier) * 1.2, 0xFFFFFF, alpha * 0.2f);
        }
    }

    private void drawRing(Glow glow, ClientLevel level, double radius, double tall, int color, float alpha) {
        double x0 = 0, z0 = 0, lift0 = 0;
        for (int i = 0; i <= PIECES; i++) {
            double angle = i * Math.PI * 2 / PIECES;
            double x1 = 0.5 + Math.cos(angle) * radius, z1 = 0.5 + Math.sin(angle) * radius;
            double lift1 = ground(level, x1, z1);
            // Skip the piece over a cliff edge instead of stretching it.
            if (i > 0 && Math.abs(lift1 - lift0) <= 3) {
                glow.wall(x0, z0, x1, z1, 0.02, tall, lift0, lift1, color, alpha, color, 0);
            }
            x0 = x1;
            z0 = z1;
            lift0 = lift1;
        }
    }

    /** Height of the ground relative to the sapling, looking past the tree itself. */
    private double ground(ClientLevel level, double x, double z) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = 8; y >= -12; y--) {
            BlockState state = level.getBlockState(pos.setWithOffset(origin, (int) Math.floor(x), y, (int) Math.floor(z)));
            boolean solid = state.blocksMotion() || !state.getFluidState().isEmpty();
            if (solid && !state.is(BlockTags.LOGS) && !state.is(BlockTags.LEAVES)) return y + 1;
        }
        return 0;
    }

    private void drawBeam(Glow glow, double radius, int color, float alpha) {
        double tall = species.height(tier) + 100;
        int sides = 24;
        for (int i = 0; i < sides; i++) {
            double a = i * Math.PI * 2 / sides, b = (i + 1) * Math.PI * 2 / sides;
            glow.wall(0.5 + Math.cos(a) * radius, 0.5 + Math.sin(a) * radius,
                    0.5 + Math.cos(b) * radius, 0.5 + Math.sin(b) * radius, 0, tall, color, alpha, color, 0);
        }
    }
}
