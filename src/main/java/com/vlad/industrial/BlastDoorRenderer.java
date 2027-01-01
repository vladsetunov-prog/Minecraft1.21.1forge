package com.vlad.industrial;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.DefaultedBlockGeoModel;
import software.bernie.geckolib.renderer.GeoBlockRenderer;

public class BlastDoorRenderer extends GeoBlockRenderer<BlastDoorBlockEntity> {
    public BlastDoorRenderer() {
        super(new DefaultedBlockGeoModel<>(
                ResourceLocation.fromNamespaceAndPath(IndustrialMod.MODID, "blast_door_large")));
    }

    @Override
    public void render(BlastDoorBlockEntity door, float partialTick, PoseStack poses,
                       MultiBufferSource buffers, int light, int overlay) {
        BlastDoorBlock block = (BlastDoorBlock) door.getBlockState().getBlock();
        if (door.getBlockState().getValue(BlastDoorBlock.PART) == block.masterPart()) {
            super.render(door, partialTick, poses, buffers, light, overlay);
        }
    }
}
