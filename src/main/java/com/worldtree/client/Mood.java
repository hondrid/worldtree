package com.worldtree.client;

import com.worldtree.Species;
import com.worldtree.TreeEffects.Vigor;
import com.worldtree.TreeShape;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/** The air around each species: its sap colour and the specks that drift under its crown. */
enum Mood {
    DARK_OAK(0xB48CFF, 0xA794D6, 0x46326E) {
        @Override
        void drift(Air air) {
            if (air.chance(0.5f)) {
                air.add(WorldTreeClient.runes, 0, 0.015, 0).color(0xB48CFF).size(0.12f).sway(0.0006f).strength(0.8f);
            }
            if (air.chance(0.35f)) {
                air.add(WorldTreeClient.motes, 0, 0.01, 0).color(0xFF7A3C).size(0.05f).sway(0.002f).lasting(120);
            }
            if (air.night > 0.5f && air.chance(0.006f)) {
                air.sound(SoundEvents.SOUL_ESCAPE.value(), 0.5f, 0.5f + air.random.nextFloat() * 0.3f);
            }
        }
    },
    OAK(0xFFC83D, 0xF0D29A, 0x5A4426) {
        @Override
        void drift(Air air) {
            if (air.chance(0.5f * (1 - air.night))) {
                air.add(WorldTreeClient.motes, 0, -0.004, 0).color(0xFFD873).size(0.05f).sway(0.0008f).lasting(140).strength(0.7f);
            }
            if (air.chance(0.4f * air.night)) {
                air.add(WorldTreeClient.motes, 0, 0, 0).color(0xC8FF4D).size(0.07f).sway(0.004f).lasting(160).blink(0.12f);
            }
        }
    },
    BIRCH(0x4FC3F7, 0xBFD9EE, 0x2F4568) {
        @Override
        void drift(Air air) {
            // Dim by day, brightest under a full moon.
            float moon = 0.25f + 0.75f * air.night * air.level.getMoonBrightness();
            if (air.chance(0.15f + 0.25f * moon)) {
                air.add(WorldTreeClient.motes, 0, 0.004, 0).color(0xDDF3FF).size(0.1f + 0.12f * moon)
                        .sway(0.002f).lasting(160).strength(moon);
            }
        }
    },
    SPRUCE(0x6FF0E0, 0xA9DDD6, 0x1F4A55) {
        @Override
        void drift(Air air) {
            if (air.chance(0.8f)) {
                air.add(WorldTreeClient.frost, 0, -0.03, 0).color(0xD6F6FF).size(0.05f).sway(0.0008f).lasting(140).blink(0.25f);
            }
        }
    },
    JUNGLE(0x7CFF5B, 0xB4DDA0, 0x1F4A35) {
        @Override
        void drift(Air air) {
            if (air.chance(0.7f)) {
                air.add(WorldTreeClient.motes, 0, -0.006, 0).color(air.random.nextBoolean() ? 0xE8FF6B : 0x7CFFB0)
                        .size(0.05f).sway(0.0015f).lasting(180).strength(0.5f + 0.5f * air.night);
            }
        }
    },
    CHERRY(0xFF7AC8, 0xF2BBD6, 0x5A2F55) {
        @Override
        void drift(Air air) {
            // The wind rises and falls, with a storm about every forty seconds.
            double time = air.level.getGameTime();
            double gust = Math.pow(Math.max(0, Math.sin(time * 0.0078)), 6);
            double heading = time * 0.0004;
            for (int i = 0; i < 1 + gust * 4; i++) {
                if (!air.chance(0.25f + (float) gust * 0.6f)) continue;
                double speed = 0.02 + 0.22 * gust;
                air.add(WorldTreeClient.petals, Math.cos(heading) * speed, -0.02, Math.sin(heading) * speed)
                        .color(0xFFFFFF).size(0.09f).sway(0.002f).lasting(160).falling(0.02f);
            }
        }
    };

    private static final int REACH = 18;

    /** Colour of the sap, and of the air by day and by night. */
    final int sap, haze, dusk;

    Mood(int sap, int haze, int dusk) {
        this.sap = sap;
        this.haze = haze;
        this.dusk = dusk;
    }

    abstract void drift(Air air);

    static Mood of(Species species) { return valueOf(species.name()); }

    /** Adds this tick's specks close to the player, who is the only one to see them. */
    void tick(Minecraft mc, ClientLevel level, TreeGlow tree) {
        BlockPos origin = tree.view.origin();
        Species species = tree.view.species();
        int tier = tree.shapeTier();
        double px = mc.player.getX(), py = mc.player.getY(), pz = mc.player.getZ();
        double edge = species.crownRadius(tier) + 8;
        double distance = WorldTreeClient.flatDistance(origin, px, pz);
        double above = py - origin.getY();
        if (distance > edge + REACH || above < -16 || above > species.height(tier) + REACH) return;

        // Follow the player's particle setting, and let the mood deepen with each tier.
        float amount = particleAmount(mc) * (0.4f + 0.2f * tier);
        Air air = new Air(mc, level, origin, edge, amount);
        for (int i = 0; i < 2; i++) drift(air);
        if (tree.view.vigor() == Vigor.GROWING) climb(mc, level, tree, amount);

        double trunk = species.trunkRadius(tier) + 12;
        if (distance < trunk && Math.abs(above) < trunk && level.getGameTime() % TreeGlow.BEAT == 0) {
            level.playLocalSound(origin, SoundEvents.BEACON_AMBIENT, SoundSource.AMBIENT, 0.5f, 1f - 0.1f * tier, false);
        }
    }

    static float particleAmount(Minecraft mc) {
        return switch (mc.options.particles().get()) {
            case ALL -> 1f;
            case DECREASED -> 0.5f;
            case MINIMAL -> 0.1f;
        };
    }

    /** Lights that rise along the bark while a tier is growing. */
    private void climb(Minecraft mc, ClientLevel level, TreeGlow tree, float amount) {
        RandomSource random = level.random;
        if (random.nextFloat() > amount) return;
        int tier = tree.shapeTier();
        BlockPos origin = tree.view.origin();
        double angle = random.nextDouble() * Math.PI * 2;
        double y = Math.max(0, mc.player.getY() - origin.getY() + (random.nextDouble() - 0.4) * REACH * 1.5);
        double reach = TreeShape.trunkRadiusAt(tree.view.species(), tier, (int) y) + 0.6;
        mc.particleEngine.add(new GlowParticle(level, origin.getX() + 0.5 + Math.cos(angle) * reach, origin.getY() + y,
                origin.getZ() + 0.5 + Math.sin(angle) * reach, WorldTreeClient.motes)
                .moving(0, 0.08, 0).color(sap).size(0.08f).sway(0.001f).lasting(60));
    }

    /** The space around the player in which specks may appear. */
    static final class Air {
        final ClientLevel level;
        final RandomSource random;
        final float night;
        private final Minecraft mc;
        private final BlockPos origin;
        private final double edge;
        private final float amount;

        Air(Minecraft mc, ClientLevel level, BlockPos origin, double edge, float amount) {
            this.mc = mc;
            this.level = level;
            this.random = level.random;
            this.night = WorldTreeClient.night(level);
            this.origin = origin;
            this.edge = edge;
            this.amount = amount;
        }

        boolean chance(float chance) { return random.nextFloat() < chance * amount; }

        /** Makes a speck at a random spot nearby. It is only shown if that spot is open air under the crown. */
        GlowParticle add(SpriteSet sprites, double dx, double dy, double dz) {
            double x = mc.player.getX() + (random.nextDouble() * 2 - 1) * REACH;
            double y = mc.player.getY() + random.nextDouble() * 14 - 3;
            double z = mc.player.getZ() + (random.nextDouble() * 2 - 1) * REACH;
            GlowParticle speck = new GlowParticle(level, x, y, z, sprites).moving(dx, dy, dz);
            if (WorldTreeClient.flatDistance(origin, x, z) <= edge && level.getBlockState(BlockPos.containing(x, y, z)).isAir()) {
                mc.particleEngine.add(speck);
            }
            return speck;
        }

        void sound(SoundEvent sound, float volume, float pitch) {
            level.playLocalSound(mc.player.getX() + random.nextInt(13) - 6, mc.player.getY() + 2,
                    mc.player.getZ() + random.nextInt(13) - 6, sound, SoundSource.AMBIENT, volume, pitch, false);
        }
    }
}
