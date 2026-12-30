package com.worldtree.client;

import com.worldtree.Palette;
import com.worldtree.Species;
import com.worldtree.TreeEffects;
import com.worldtree.TreeEffects.Vigor;
import com.worldtree.VeinTracer;
import java.util.List;
import java.util.Random;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.phys.AABB;

/** The glowing parts fixed to one tree: sap veins, jungle glow vines and the spruce aurora. */
final class TreeGlow {
    private static final double VIEW_DISTANCE = 320;
    /** Ticks per heartbeat, and blocks between two beats on the trunk. */
    static final int BEAT = 80;
    private static final float BEAT_LENGTH = 28;
    private static final int LEVELS_PER_TICK = 2;

    private record Hanger(double x, double z, int y, float length) {}

    TreeEffects.View view;
    private VeinTracer tracer;
    private List<VeinTracer.Strip>[] veins;
    private int nextLevel;
    private Hanger[] hangers;
    private int nextHanger;
    private float vigor, flash;
    private Grandeur grandeur;

    TreeGlow(TreeEffects.View view) {
        this.view = view;
        reset();
    }

    void update(TreeEffects.View next) {
        if (next.bonemeal() > view.bonemeal()) flash = 1;
        boolean grown = next.tier() != view.tier() || (next.vigor() == Vigor.GROWING) != (view.vigor() == Vigor.GROWING);
        view = next;
        if (grown) reset();
    }

    /** The tier the wood already on show belongs to: the next one as soon as it starts to grow. */
    int shapeTier() { return view.vigor() == Vigor.GROWING ? view.tier() + 1 : view.tier(); }

    @SuppressWarnings("unchecked")
    private void reset() {
        List<VeinTracer.Strip>[] old = veins;
        tracer = new VeinTracer(view.species(), view.seed(), shapeTier());
        veins = new List[tracer.top() + 1];
        for (int y = 0; y < veins.length; y++) veins[y] = old != null && y < old.length ? old[y] : List.of();
        nextLevel = 0;
        hangers = new Hanger[view.species() == Species.JUNGLE && view.tier() > 1 ? view.tier() * 12 : 0];
        nextHanger = 0;
        if (grandeur == null || grandeur.tier() != view.tier()) grandeur = new Grandeur(view);
    }

    void tick(ClientLevel level) {
        float target = switch (view.vigor()) {
            case THIRSTY -> 0.2f;
            case RESTING -> 0.5f;
            case MATURE -> 0.8f;
            case GROWING -> 1f;
        };
        vigor += (target - vigor) * 0.03f;
        flash *= 0.96f;

        // Re-reads a little of the tree each tick, so growth and chopping show up without a hitch.
        if (!level.isLoaded(view.origin())) return;
        grandeur.tick(level);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        var logs = Palette.of(view.species()).logs();
        for (int i = 0; i < LEVELS_PER_TICK; i++) {
            veins[nextLevel] = tracer.level((x, y, z) ->
                    level.getBlockState(pos.setWithOffset(view.origin(), x, y, z)).is(logs), nextLevel);
            nextLevel = (nextLevel + 1) % veins.length;
        }
        if (hangers.length > 0) {
            hangers[nextHanger] = hang(level, nextHanger);
            nextHanger = (nextHanger + 1) % hangers.length;
        }
    }

    /** Finds the underside of the canopy at a spot that is always the same for this tree. */
    private Hanger hang(ClientLevel level, int index) {
        Random random = new Random(view.seed() + index * 7919L);
        double angle = index * 2.39996 + random.nextDouble();
        double reach = view.species().crownRadius(view.tier()) * Math.sqrt(random.nextDouble());
        int height = view.species().height(view.tier());
        int x = (int) (Math.cos(angle) * reach), z = (int) (Math.sin(angle) * reach);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = height / 2; y <= height + 4; y++) {
            var state = level.getBlockState(pos.setWithOffset(view.origin(), x, y, z));
            if (state.is(BlockTags.LEAVES)) {
                return new Hanger(x + 0.5, z + 0.5, y, 3 + random.nextFloat() * height / 8f);
            }
            if (!state.isAir()) return null;
        }
        return null;
    }

    void render(Glow glow, ClientLevel level) {
        BlockPos origin = view.origin();
        double distance = WorldTreeClient.flatDistance(origin, glow.camera.x, glow.camera.z);
        if (distance > VIEW_DISTANCE) return;
        float fade = (float) Math.min(1, (VIEW_DISTANCE - distance) / 48);
        float time = level.getGameTime() % (BEAT * 1000L) + glow.partialTick;
        float night = WorldTreeClient.night(level);
        Species species = view.species();
        int height = species.height(shapeTier());

        grandeur.render(glow, level, time, night, fade * (0.6f + 0.4f * vigor));

        double trunk = species.trunkRadius(shapeTier()) * 2.5 + 2;
        if (glow.sees(new AABB(origin).inflate(trunk, 0, trunk).expandTowards(0, height, 0))) {
            glow.veins(origin);
            drawVeins(glow, time, fade);
        }
        double crown = species.crownRadius(view.tier()) + 12;
        if (hangers.length > 0 && glow.sees(new AABB(origin).inflate(crown, 0, crown).expandTowards(0, height, 0))) {
            glow.light(origin);
            drawHangers(glow, time, fade * (0.35f + 0.65f * night));
        }
        if (species == Species.SPRUCE && view.tier() >= 3 && night > 0
                && glow.sees(new AABB(origin).inflate(crown * 2, 0, crown * 2).expandTowards(0, height + 40, 0))) {
            glow.light(origin);
            drawAurora(glow, time, fade * night);
        }
    }

    private void drawVeins(Glow glow, float time, float fade) {
        int color = Mood.of(view.species()).sap;
        for (List<VeinTracer.Strip> level : veins) {
            for (VeinTracer.Strip s : level) {
                float low = veinStrength(s.y(), time) * fade;
                float high = veinStrength(s.y() + VeinTracer.STEP, time) * fade;
                glow.wall(s.x0(), s.z0(), s.x1(), s.z1(), s.y(), s.y() + VeinTracer.STEP, color, low, color, high);
            }
        }
    }

    /** A steady glow plus a double beat, lub-dub, that travels up from the roots. */
    private float veinStrength(float y, float time) {
        return vigor * (0.35f + 0.6f * pulse(time, y)) + 0.5f * flash;
    }

    /** The heartbeat as felt at a distance from the roots, along the trunk or over the ground. */
    static float pulse(float time, float distance) {
        float beat = time / BEAT - distance / BEAT_LENGTH;
        beat -= (float) Math.floor(beat);
        float lub = (beat - 0.3f) / 0.07f, dub = (beat - 0.52f) / 0.07f;
        return (float) (Math.exp(-lub * lub) + 0.6 * Math.exp(-dub * dub));
    }

    private void drawHangers(Glow glow, float time, float strength) {
        for (int i = 0; i < hangers.length; i++) {
            Hanger h = hangers[i];
            if (h == null) continue;
            double bottom = h.y - h.length;
            cross(glow, h.x, h.z, 0.04, bottom, h.y, 0x3FA34D, strength * 0.4f);
            for (int b = 0; b < h.length; b++) {
                float shimmer = 0.7f + 0.3f * (float) Math.sin(time * 0.06 + i * 1.9 + b * 2.4);
                cross(glow, h.x, h.z, 0.12, bottom + b, bottom + b + 0.24, 0xFFC04D, strength * shimmer);
            }
        }
    }

    private static void cross(Glow glow, double x, double z, double half, double y0, double y1, int color, float alpha) {
        glow.wall(x - half, z - half, x + half, z + half, y0, y1, color, alpha, color, alpha);
        glow.wall(x - half, z + half, x + half, z - half, y0, y1, color, alpha, color, alpha);
    }

    /** Three curtains of light that wander slowly around the tip. */
    private void drawAurora(Glow glow, float time, float strength) {
        int height = view.species().height(view.tier());
        double size = view.species().crownRadius(view.tier());
        int pieces = 48;
        for (int ribbon = 0; ribbon < 3; ribbon++) {
            double base = height + 4 + ribbon * 5, tall = 5 + view.tier() * 2;
            double turn = ribbon * 2.1 + time * 0.0007 * (ribbon + 1);
            double x0 = 0, z0 = 0, lift0 = 0;
            float edge0 = 0;
            for (int i = 0; i <= pieces; i++) {
                double f = i / (double) pieces;
                double angle = turn + f * 3.6;
                double reach = size * (0.7 + 0.25 * ribbon) + 3 * Math.sin(f * 14 + time * 0.02 + ribbon);
                double x1 = 0.5 + Math.cos(angle) * reach, z1 = 0.5 + Math.sin(angle) * reach;
                double lift1 = 2 * Math.sin(f * 9 - time * 0.013 + ribbon * 2);
                // Bright and dim folds, fading out at both ends.
                float edge1 = (float) (Math.sin(Math.PI * f) * (0.65 + 0.35 * Math.sin(f * 31 + time * 0.03)));
                if (i > 0) {
                    float a = strength * 0.45f * (edge0 + edge1) / 2;
                    glow.wall(x0, z0, x1, z1, base, base + tall * 0.3, lift0, lift1, 0x4DFFB0, 0, 0x4DFFB0, a);
                    glow.wall(x0, z0, x1, z1, base + tall * 0.3, base + tall, lift0, lift1, 0x4DFFB0, a, 0x8A5CFF, 0);
                }
                x0 = x1;
                z0 = z1;
                lift0 = lift1;
                edge0 = edge1;
            }
        }
    }
}
