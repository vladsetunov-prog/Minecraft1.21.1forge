package com.vlad.industrial.stirling;

import com.mojang.blaze3d.vertex.PoseStack;
import com.vlad.industrial.IndustrialMod;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.DefaultedBlockGeoModel;
import software.bernie.geckolib.renderer.GeoBlockRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

public class StirlingRenderer extends GeoBlockRenderer<StirlingBlockEntity> {
    public StirlingRenderer() {
        super(new DefaultedBlockGeoModel<>(
                ResourceLocation.fromNamespaceAndPath(IndustrialMod.MODID, "stirling_engine")));
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    @Override
    public void render(StirlingBlockEntity engine, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffers, int light, int overlay) {
        if (engine.getBlockState().getValue(StirlingBlock.PART) != StirlingBlock.MASTER) {
            return;
        }
        // The model is centred between the front and the back row.
        Direction back = engine.getBlockState().getValue(StirlingBlock.FACING).getOpposite();
        poseStack.pushPose();
        poseStack.translate(back.getStepX() * 0.5, 0, back.getStepZ() * 0.5);
        super.render(engine, partialTick, poseStack, buffers, light, overlay);
        poseStack.popPose();
    }
}
