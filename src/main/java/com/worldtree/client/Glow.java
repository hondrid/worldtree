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

/** Draws unlit coloured quads into one frame, relative to a block. They ignore world light, so they glow in the dark. */
final class Glow {
    /** Gives access to the protected render states. */
    private static final class Types extends RenderType {
        /** Covers what is behind it, so it shows on pale bark too. */
        static final RenderType SOLID = create("worldtree_veins", TRANSLUCENT_TRANSPARENCY);
        /** Adds light to what is behind it. */
        static final RenderType LIGHT = create("worldtree_light", LIGHTNING_TRANSPARENCY);

        private static RenderType create(String name, TransparencyStateShard blending) {
            return create(name, DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1 << 16, false, false,
                    CompositeState.builder()
                            .setShaderState(RENDERTYPE_LIGHTNING_SHADER)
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

    Glow(RenderLevelStageEvent event) {
        this.event = event;
        this.camera = event.getCamera().getPosition();
        this.partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
    }

    boolean sees(AABB box) { return event.getFrustum().isVisible(box); }

    void veins(BlockPos origin) { begin(origin, Types.SOLID); }
    void light(BlockPos origin) { begin(origin, Types.LIGHT); }

    private void begin(BlockPos origin, RenderType type) {
        PoseStack stack = event.getPoseStack();
        stack.pushPose();
        stack.translate(origin.getX() - camera.x, origin.getY() - camera.y, origin.getZ() - camera.z);
        pose = new Matrix4f(stack.last().pose());
        stack.popPose();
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

    private void vertex(double x, double y, double z, int rgb, float alpha) {
        out.addVertex(pose, (float) x, (float) y, (float) z)
                .setColor(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, (int) (Math.clamp(alpha, 0f, 1f) * 255));
    }

    void finish() {
        buffers.endBatch(Types.SOLID);
        buffers.endBatch(Types.LIGHT);
    }
}
