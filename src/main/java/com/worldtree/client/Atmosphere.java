package com.worldtree.client;

import com.mojang.blaze3d.shaders.FogShape;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.material.FogType;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** The colour of the air around a tree: sky, distance haze, stronger the closer and older the tree is. */
final class Atmosphere {
    /** How far outside the crown the air starts to change. */
    private static final double REACH = 170;
    /** Haze swallows the view at this distance, so far hills turn into flat silhouettes. */
    private static final float HAZE_END = 210;
    /** The sky dome is 16 blocks up; the closer this is to that, the more of the sky takes the haze colour. */
    private static final float SKY_END = 24;

    private float strength;
    private float day0 = 1, day1 = 1, day2 = 1, night0, night1, night2;

    /** How deep in a tree's grove a spot is, from 0 to 1. */
    static float presence(TreeGlow tree, double x, double z) {
        int tier = tree.view.tier();
        double outside = WorldTreeClient.flatDistance(tree.view.origin(), x, z) - tree.view.species().crownRadius(tier);
        double reach = REACH * tier / 5.0;
        float near = (float) Mth.clamp(1 - outside / reach, 0, 1);
        return near * near * (3 - 2 * near) * Math.min(1, (tier - 1) * 0.3f);
    }

    void tick(Minecraft mc, ClientLevel level, List<TreeGlow> trees) {
        TreeGlow nearest = null;
        float target = 0;
        for (TreeGlow tree : trees) {
            float here = presence(tree, mc.player.getX(), mc.player.getZ());
            if (here > target) {
                target = here;
                nearest = tree;
            }
        }
        strength += (target - strength) * 0.03f;
        if (nearest == null) return;

        Mood mood = Mood.of(nearest.view.species());
        // Slide between the colours of neighbouring trees; jump there when arriving from plain air.
        float step = strength < 0.02f ? 1 : 0.03f;
        day0 += ((mood.haze >> 16 & 255) / 255f - day0) * step;
        day1 += ((mood.haze >> 8 & 255) / 255f - day1) * step;
        day2 += ((mood.haze & 255) / 255f - day2) * step;
        night0 += ((mood.dusk >> 16 & 255) / 255f - night0) * step;
        night1 += ((mood.dusk >> 8 & 255) / 255f - night1) * step;
        night2 += ((mood.dusk & 255) / 255f - night2) * step;

        RandomSource random = level.random;
        if (random.nextFloat() < 0.004f * target) {
            level.playLocalSound(mc.player.getX() + random.nextInt(25) - 12, mc.player.getY() + 6, mc.player.getZ() + random.nextInt(25) - 12,
                    SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.AMBIENT, 1.2f, 0.5f + random.nextFloat() * 0.4f, false);
        }
    }

    void onFogColor(ViewportEvent.ComputeFogColor event) {
        if (strength < 0.01f || !isClearAir(event)) return;
        float night = WorldTreeClient.night(Minecraft.getInstance().level);
        float s = strength * 0.92f;
        event.setRed(Mth.lerp(s, event.getRed(), Mth.lerp(night, day0, night0)));
        event.setGreen(Mth.lerp(s, event.getGreen(), Mth.lerp(night, day1, night1)));
        event.setBlue(Mth.lerp(s, event.getBlue(), Mth.lerp(night, day2, night2)));
    }

    void onFog(ViewportEvent.RenderFog event) {
        if (strength < 0.01f || event.getType() != FogType.NONE || !isClearAir(event)) return;
        float far = event.getFarPlaneDistance();
        float end = event.getMode() == FogRenderer.FogMode.FOG_SKY ? SKY_END : Math.min(far, HAZE_END);
        event.setNearPlaneDistance(event.getNearPlaneDistance() * (1 - strength));
        // Even steps in ratio, so the haze closes in smoothly from very far away.
        event.setFarPlaneDistance((float) (far * Math.pow(end / far, strength)));
        event.setFogShape(FogShape.SPHERE);
        event.setCanceled(true); // NeoForge only applies the new distances when cancelled
    }

    /** Water, lava, blindness and darkness keep their own fog. */
    private static boolean isClearAir(ViewportEvent event) {
        var player = Minecraft.getInstance().player;
        return event.getCamera().getFluidInCamera() == FogType.NONE && player != null
                && !player.hasEffect(MobEffects.BLINDNESS) && !player.hasEffect(MobEffects.DARKNESS);
    }

    void clear() { strength = 0; }
}
