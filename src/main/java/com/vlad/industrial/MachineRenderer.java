package com.vlad.industrial;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.model.DefaultedBlockGeoModel;
import software.bernie.geckolib.renderer.GeoBlockRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/** Draws a multiblock model once, from its master part. Lamps and screens glow in the dark. */
public class MachineRenderer<T extends BlockEntity & GeoBlockEntity> extends GeoBlockRenderer<T> {
    public MachineRenderer(String model) {
        super(new DefaultedBlockGeoModel<>(ResourceLocation.fromNamespaceAndPath(IndustrialMod.MODID, model)));
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    /** Translucent, for the glass of the assembly machine. */
    @Override
    public RenderType getRenderType(T entity, ResourceLocation texture, MultiBufferSource buffers, float partialTick) {
        return RenderType.entityTranslucent(texture);
    }

    @Override
    public boolean shouldRenderOffScreen(T entity) {
        return true;
    }

    @Override
    public void render(T entity, float partialTick, PoseStack poses, MultiBufferSource buffers, int light,
                       int overlay) {
        if (entity.getBlockState().getBlock() instanceof MultiBlock block
                && block.part(entity.getBlockState()) == block.masterPart()) {
            super.render(entity, partialTick, poses, buffers, light, overlay);
        }
    }
}
