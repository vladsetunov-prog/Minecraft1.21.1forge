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
        // A completely empty glow mask turns the whole model black, so only models with lamps get the layer.
        if (!model.startsWith("blast_door")) {
            addRenderLayer(new AutoGlowingGeoLayer<>(this));
        }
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
            // The master may sit inside a wall: take the brightest light around it.
            var level = entity.getLevel();
            if (level != null) {
                var facing = entity.getBlockState().getValue(MultiBlock.FACING);
                for (var side : new net.minecraft.core.Direction[]{facing, facing.getOpposite(),
                        net.minecraft.core.Direction.UP}) {
                    int other = net.minecraft.client.renderer.LevelRenderer.getLightColor(level,
                            entity.getBlockPos().relative(side));
                    light = net.minecraft.client.renderer.LightTexture.pack(
                            Math.max(net.minecraft.client.renderer.LightTexture.block(light),
                                    net.minecraft.client.renderer.LightTexture.block(other)),
                            Math.max(net.minecraft.client.renderer.LightTexture.sky(light),
                                    net.minecraft.client.renderer.LightTexture.sky(other)));
                }
            }
            super.render(entity, partialTick, poses, buffers, light, overlay);
        }
    }
}
