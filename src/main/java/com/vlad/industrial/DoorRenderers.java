package com.vlad.industrial;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.world.phys.AABB;

/** Both doors share a block entity type, so the model is chosen by the width. */
public class DoorRenderers implements BlockEntityRenderer<BlastDoorBlockEntity> {
    private final MachineRenderer<BlastDoorBlockEntity> small = new MachineRenderer<>("blast_door");
    private final MachineRenderer<BlastDoorBlockEntity> large = new MachineRenderer<>("blast_door_large");

    @Override
    public void render(BlastDoorBlockEntity door, float partialTick, PoseStack poses, MultiBufferSource buffers,
                       int light, int overlay) {
        if (door.getBlockState().getBlock() instanceof BlastDoorBlock block) {
            (block.width == 3 ? large : small).render(door, partialTick, poses, buffers, light, overlay);
        }
    }

    @Override
    public boolean shouldRenderOffScreen(BlastDoorBlockEntity door) {
        return true;
    }
}
