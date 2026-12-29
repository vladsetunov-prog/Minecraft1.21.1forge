package com.vlad.industrial;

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
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;

@Mod.EventBusSubscriber(modid = IndustrialMod.MODID, value = Dist.CLIENT)
public final class SootRenderer {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(IndustrialMod.MODID,
            "textures/misc/soot.png");
    private static final Map<Long, SootPacket> CHUNKS = new HashMap<>();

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
                BlockPos pos = BlockPos.of(chunk.positions()[i]);
                if (pos.distToCenterSqr(camera) > 48 * 48) {
                    continue;
                }
                for (Direction face : Direction.values()) {
                    BlockPos front = pos.relative(face);
                    if ((chunk.masks()[i] & 1 << face.ordinal()) == 0
                            || !level.getBlockState(pos).isFaceSturdy(level, pos, face)
                            || level.getBlockState(front).isSolidRender(level, front)) {
                        continue;
                    }
                    quad(buffer, poses, pos, face, LevelRenderer.getLightColor(level, front));
                }
            }
        }
        buffers.endBatch(type);
    }

    private static void quad(VertexConsumer buffer, PoseStack poses, BlockPos pos, Direction face, int light) {
        Direction up = face.getAxis() == Direction.Axis.Y ? Direction.NORTH : Direction.UP;
        Direction right = Direction.getNearest(
                up.getNormal().cross(face.getNormal()).getX(), up.getNormal().cross(face.getNormal()).getY(),
                up.getNormal().cross(face.getNormal()).getZ());
        float[][] corners = {{-1, 1, 0, 0}, {-1, -1, 0, 1}, {1, -1, 1, 1}, {1, 1, 1, 0}};
        for (float[] c : corners) {
            float x = pos.getX() + 0.5F + face.getStepX() * 0.501F + (right.getStepX() * c[0] + up.getStepX() * c[1]) / 2;
            float y = pos.getY() + 0.5F + face.getStepY() * 0.501F + (right.getStepY() * c[0] + up.getStepY() * c[1]) / 2;
            float z = pos.getZ() + 0.5F + face.getStepZ() * 0.501F + (right.getStepZ() * c[0] + up.getStepZ() * c[1]) / 2;
            buffer.addVertex(poses.last().pose(), x, y, z).setColor(255, 255, 255, 255)
                    .setUv(c[2], c[3]).setLight(light);
        }
    }
}
