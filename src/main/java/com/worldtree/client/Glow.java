package com.worldtree.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Draws unlit coloured quads into one frame, relative to a block. They ignore world light, so they glow in the dark. */
final class Glow {
    /** Gives access to the protected render states. */
    private static final class Types extends RenderType {
        /** Covers what is behind it, so it shows on pale bark too. */
        static final RenderType SOLID = create("worldtree_veins", RENDERTYPE_LIGHTNING_SHADER, TRANSLUCENT_TRANSPARENCY);
        /** Adds light to what is behind it. */
        static final RenderType LIGHT = create("worldtree_light", RENDERTYPE_LIGHTNING_SHADER, LIGHTNING_TRANSPARENCY);
        /** The same, but it shines through fog. */
        static final RenderType AURA = create("worldtree_aura", POSITION_COLOR_SHADER, LIGHTNING_TRANSPARENCY);

        private static RenderType create(String name, ShaderStateShard shader, TransparencyStateShard blending) {
            return create(name, DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1 << 16, false, false,
                    CompositeState.builder()
                            .setShaderState(shader)
                            .setTransparencyState(blending)
                            .setCullState(NO_CULL)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false));
        }

        private Types() {
            super("", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {});
        }
    }

    final RenderLevelStageEvent event;
    final Vec3 camera;
    final float partialTick;
    private final MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
    private VertexConsumer out;
    private Matrix4f pose;
    /** Camera position relative to the current block. */
    private Vec3 eye = Vec3.ZERO;
    private final Vector3f left, up, look;

    Glow(RenderLevelStageEvent event) {
        this.event = event;
        this.camera = event.getCamera().getPosition();
        this.left = event.getCamera().getLeftVector();
        this.up = event.getCamera().getUpVector();
        this.look = event.getCamera().getLookVector();
        this.partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
    }

    boolean sees(AABB box) { return event.getFrustum().isVisible(box); }

    void veins(BlockPos origin) { begin(origin, Types.SOLID); }
    void light(BlockPos origin) { begin(origin, Types.LIGHT); }
    void aura(BlockPos origin) { begin(origin, Types.AURA); }

    private void begin(BlockPos origin, RenderType type) {
        PoseStack stack = event.getPoseStack();
        stack.pushPose();
        stack.translate(origin.getX() - camera.x, origin.getY() - camera.y, origin.getZ() - camera.z);
        pose = new Matrix4f(stack.last().pose());
        stack.popPose();
        eye = camera.subtract(origin.getX(), origin.getY(), origin.getZ());
        out = buffers.getBuffer(type);
    }

    /** An upright quad between two points on the ground plan, with its own colour and strength at each end. */
    void wall(double x0, double z0, double x1, double z1, double y0, double y1, double lift0, double lift1,
              int low, float lowAlpha, int high, float highAlpha) {
        vertex(x0, y0 + lift0, z0, low, lowAlpha);
        vertex(x1, y0 + lift1, z1, low, lowAlpha);
        vertex(x1, y1 + lift1, z1, high, highAlpha);
        vertex(x0, y1 + lift0, z0, high, highAlpha);
    }

    void wall(double x0, double z0, double x1, double z1, double y0, double y1, int low, float lowAlpha, int high, float highAlpha) {
        wall(x0, z0, x1, z1, y0, y1, 0, 0, low, lowAlpha, high, highAlpha);
    }

    /** A soft ball of light that faces the camera: bright in the middle, nothing at the edge. */
    void orb(double x, double y, double z, double radius, int color, float alpha) {
        orb(x, y, z, radius, 1, color, alpha, 20);
    }

    /** With {@code squash} below 1 it is a low, wide puff. */
    void orb(double x, double y, double z, double radius, double squash, int color, float alpha, int sides) {
        if (alpha < 0.004f || isBehind(x, y, z, radius)) return;
        for (int i = 0; i < sides; i++) {
            double a = i * Math.PI * 2 / sides, b = (i + 1) * Math.PI * 2 / sides;
            // Two bands give a tight core and a long, faint tail.
            puff(x, y, z, 0, squash, a, color, alpha);
            puff(x, y, z, radius * 0.35, squash, a, color, alpha * 0.4f);
            puff(x, y, z, radius * 0.35, squash, b, color, alpha * 0.4f);
            puff(x, y, z, 0, squash, b, color, alpha);
            puff(x, y, z, radius * 0.35, squash, a, color, alpha * 0.4f);
            puff(x, y, z, radius, squash, a, color, 0);
            puff(x, y, z, radius, squash, b, color, 0);
            puff(x, y, z, radius * 0.35, squash, b, color, alpha * 0.4f);
        }
    }

    /** A small four-pointed star that faces the camera. */
    void spark(double x, double y, double z, double radius, int color, float alpha) {
        if (isBehind(x, y, z, radius)) return;
        for (int i = 0; i < 4; i++) {
            double a = i * Math.PI / 2;
            facing(x, y, z, 0, a, color, alpha);
            facing(x, y, z, radius * 0.3, a - Math.PI / 4, color, alpha * 0.5f);
            facing(x, y, z, radius, a, color, 0);
            facing(x, y, z, radius * 0.3, a + Math.PI / 4, color, alpha * 0.5f);
        }
    }

    private void facing(double x, double y, double z, double radius, double angle, int color, float alpha) {
        puff(x, y, z, radius, 1, angle, color, alpha);
    }

    private void puff(double x, double y, double z, double radius, double squash, double angle, int color, float alpha) {
        double a = Math.cos(angle) * radius, b = Math.sin(angle) * radius * squash;
        vertex(x + left.x * a + up.x * b, y + left.y * a + up.y * b, z + left.z * a + up.z * b, color, alpha);
    }

    /** A beam between two points with soft sides, turned towards the camera. */
    void shaft(double x0, double y0, double z0, double x1, double y1, double z1, double half, int color, float alpha) {
        Vec3 top = new Vec3(x0, y0, z0), along = new Vec3(x1 - x0, y1 - y0, z1 - z0);
        Vec3 toEye = eye.subtract(top);
        Vec3 side = along.cross(toEye);
        double gap = side.length() / along.length();
        if (gap < 0.01) return;
        // Standing inside a beam should not white out the screen.
        alpha *= (float) Math.min(1, gap / (half * 3));
        side = side.normalize().scale(half);
        for (int s = -1; s <= 1; s += 2) {
            double sx = side.x * s, sy = side.y * s, sz = side.z * s;
            // Fades in below the leaves, and out again near the ground.
            double mx = x0 + along.x * 0.35, my = y0 + along.y * 0.35, mz = z0 + along.z * 0.35;
            vertex(x0, y0, z0, color, 0);
            vertex(x0 + sx, y0 + sy, z0 + sz, color, 0);
            vertex(mx + sx, my + sy, mz + sz, color, 0);
            vertex(mx, my, mz, color, alpha);
            vertex(mx, my, mz, color, alpha);
            vertex(mx + sx, my + sy, mz + sz, color, 0);
            vertex(x1 + sx, y1 + sy, z1 + sz, color, 0);
            vertex(x1, y1, z1, color, alpha * 0.25f);
        }
    }

    /** A blade of grass that leans by {@code lean} at its tip. */
    void blade(double x, double y, double z, double angle, double half, double tall, double lean,
               int low, float lowAlpha, int high, float highAlpha) {
        double dx = Math.cos(angle) * half, dz = Math.sin(angle) * half;
        vertex(x - dx, y, z - dz, low, lowAlpha);
        vertex(x + dx, y, z + dz, low, lowAlpha);
        vertex(x + dx * 0.3 + lean, y + tall, z + dz * 0.3, high, highAlpha);
        vertex(x - dx * 0.3 + lean, y + tall, z - dz * 0.3, high, highAlpha);
    }

    /** Behind the camera, so not worth drawing. */
    boolean isBehind(double x, double y, double z, double radius) {
        return (x - eye.x) * look.x + (y - eye.y) * look.y + (z - eye.z) * look.z < -radius;
    }

    /** A spot moved towards the camera, so that it is not hidden inside the block it belongs to. */
    Vec3 towardsEye(double x, double y, double z, double distance) {
        Vec3 spot = new Vec3(x, y, z);
        return spot.add(eye.subtract(spot).normalize().scale(distance));
    }

    static int mix(int a, int b, float amount) {
        int out = 0;
        for (int shift = 0; shift <= 16; shift += 8) {
            int from = a >> shift & 255, to = b >> shift & 255;
            out |= Math.round(from + (to - from) * amount) << shift;
        }
        return out;
    }

    private void vertex(double x, double y, double z, int rgb, float alpha) {
        out.addVertex(pose, (float) x, (float) y, (float) z)
                .setColor(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, (int) (Math.clamp(alpha, 0f, 1f) * 255));
    }

    void finish() {
        buffers.endBatch(Types.SOLID);
        buffers.endBatch(Types.LIGHT);
        buffers.endBatch(Types.AURA);
    }
}
