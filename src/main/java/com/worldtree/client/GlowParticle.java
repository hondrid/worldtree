package com.worldtree.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;

/** A drifting speck that fades in and out. */
final class GlowParticle extends TextureSheetParticle {
    private float strength = 1, blink, sway;
    private boolean glowing = true, landing;
    private final float phase = random.nextFloat() * 6.28f;

    GlowParticle(ClientLevel level, double x, double y, double z, SpriteSet sprites) {
        super(level, x, y, z);
        pickSprite(sprites);
        hasPhysics = false;
        friction = 0.98f;
        quadSize = 0.08f;
        lifetime = 80;
        alpha = 0;
    }

    GlowParticle moving(double dx, double dy, double dz) {
        xd = dx;
        yd = dy;
        zd = dz;
        return this;
    }

    GlowParticle color(int rgb) {
        setColor((rgb >> 16 & 255) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f);
        return this;
    }

    GlowParticle size(float size) { quadSize = size; return this; }
    GlowParticle strength(float strength) { this.strength = strength; return this; }
    GlowParticle sway(float sway) { this.sway = sway; return this; }
    GlowParticle glowing(boolean glowing) { this.glowing = glowing; return this; }
    /** Blinks like a firefly; the number is how fast. */
    GlowParticle blink(float blink) { this.blink = blink; return this; }

    GlowParticle lasting(int ticks) {
        lifetime = ticks / 2 + random.nextInt(ticks);
        return this;
    }

    /** Falls, spins, and disappears on the ground. */
    GlowParticle falling(float gravity) {
        this.gravity = gravity;
        hasPhysics = landing = true;
        return this;
    }

    @Override
    public void tick() {
        super.tick();
        xd += Math.sin(phase + age * 0.07) * sway;
        zd += Math.cos(phase * 1.7 + age * 0.06) * sway;
        if (landing) {
            oRoll = roll;
            roll += 0.08f;
            if (onGround) remove();
        }
        float fade = Math.min(1, Math.min(age / 10f, (lifetime - age) / 15f));
        float flash = blink == 0 ? 1 : (float) Math.pow(Math.max(0, Math.sin(phase + age * blink)), 2);
        alpha = Math.clamp(fade * flash * strength, 0f, 1f);
    }

    @Override
    protected int getLightColor(float partialTick) {
        return glowing ? 0xF000F0 : super.getLightColor(partialTick);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }
}
