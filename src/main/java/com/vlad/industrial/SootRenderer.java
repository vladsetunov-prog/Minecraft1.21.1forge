package com.vlad.industrial;

import net.minecraft.world.phys.shapes.VoxelShape;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Mod.EventBusSubscriber(modid = IndustrialMod.MODID, value = Dist.CLIENT)
public final class SootRenderer {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(IndustrialMod.MODID,
            "textures/misc/soot.png");
    private static final Map<Long, SootPacket> CHUNKS = new HashMap<>();

    private static final Map<VoxelShape, List<AABB>> BOXES = new java.util.WeakHashMap<>();

    private SootRenderer() {
    }

    public static void accept(SootPacket packet) {
        if (packet.positions().length == 0) {
            CHUNKS.remove(packet.chunk());
        } else {
            CHUNKS.put(packet.chunk(), packet);
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        CHUNKS.clear();
        BOXES.clear();
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        ClientLevel level = Minecraft.getInstance().level;
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || level == null
                || CHUNKS.isEmpty()) {
            return;
        }
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        RenderType type = RenderType.textPolygonOffset(TEXTURE);
        VertexConsumer buffer = buffers.getBuffer(type);
        PoseStack poses = new PoseStack();
        poses.translate(-camera.x, -camera.y, -camera.z);
        for (SootPacket chunk : CHUNKS.values()) {
            for (int i = 0; i < chunk.positions().length; i++) {
                long packed = chunk.positions()[i];
                double dx = BlockPos.getX(packed) + 0.5 - camera.x, dy = BlockPos.getY(packed) + 0.5 - camera.y,
                        dz = BlockPos.getZ(packed) + 0.5 - camera.z;
                if (dx * dx + dy * dy + dz * dz > 48 * 48) {
                    continue;
                }
                BlockPos pos = BlockPos.of(packed);
                BlockState state = level.getBlockState(pos);
                List<AABB> boxes = SootBoxes.of(state);
                if (boxes == null) {
                    boxes = BOXES.computeIfAbsent(state.getShape(level, pos), shape -> shape.toAabbs());
                }
                for (Direction face : Direction.values()) {
                    if ((chunk.masks()[i] & 1 << face.ordinal()) == 0) {
                        continue;
                    }
                    BlockPos front = pos.relative(face);
                    boolean covered = level.getBlockState(front).isSolidRender(level, front);
                    for (AABB box : boxes) {
                        double edge = face.getAxisDirection() == Direction.AxisDirection.POSITIVE
                                ? box.max(face.getAxis()) : 1 - box.min(face.getAxis());
                        boolean onBorder = edge > 0.999;
                        if (onBorder && covered) {
                            continue;
                        }
                        // Recessed faces (slabs, panes) are lit by their own block.
                        quad(buffer, poses, pos, face, box, LevelRenderer.getLightColor(level, onBorder ? front : pos));
                    }
                }
            }
        }
        buffers.endBatch(type);
    }

    /** Soot on one side of one box of the block shape, with the texture cut to the box. */
    private static void quad(VertexConsumer buffer, PoseStack poses, BlockPos pos, Direction face, AABB box,
                             int light) {
        Direction.Axis axis = face.getAxis();
        double plane = (face.getAxisDirection() == Direction.AxisDirection.POSITIVE
                ? box.max(axis) + 0.001 : box.min(axis) - 0.001);
        Direction.Axis uAxis = axis == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X;
        Direction.Axis vAxis = axis == Direction.Axis.Y ? Direction.Axis.Z : Direction.Axis.Y;
        double u0 = box.min(uAxis), u1 = box.max(uAxis), v0 = box.min(vAxis), v1 = box.max(vAxis);
        double[][] corners = {{u0, v0}, {u1, v0}, {u1, v1}, {u0, v1}};
        // Counter-clockwise seen from outside, otherwise the face is culled.
        boolean forward = face == Direction.SOUTH || face == Direction.WEST || face == Direction.DOWN;
        for (int k = 0; k < 4; k++) {
            double[] c = corners[forward ? k : 3 - k];
            double[] point = new double[3];
            point[axis.ordinal()] = plane;
            point[uAxis.ordinal()] = c[0];
            point[vAxis.ordinal()] = c[1];
            buffer.addVertex(poses.last().pose(), (float) (pos.getX() + point[0]), (float) (pos.getY() + point[1]),
                            (float) (pos.getZ() + point[2]))
                    .setColor(255, 255, 255, 255)
                    .setUv((float) c[0], (float) (1 - c[1])).setLight(light);
        }
    }
}
