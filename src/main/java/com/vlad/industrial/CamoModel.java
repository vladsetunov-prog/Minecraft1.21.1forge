package com.vlad.industrial;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.ChunkRenderTypeSet;
import net.minecraftforge.client.model.IDynamicBakedModel;
import net.minecraftforge.client.model.data.ModelData;

import java.util.ArrayList;
import java.util.List;

/** Draws the model of the mimicked block, or its own one without a disguise. */
public class CamoModel implements IDynamicBakedModel {
    private final BakedModel own;

    public CamoModel(BakedModel own) {
        this.own = own;
    }

    private static BakedModel modelOf(BlockState state) {
        return Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random, ModelData data,
                                    RenderType type) {
        BlockState mimic = data.get(CamoBlockEntity.MIMIC);
        if (mimic == null) {
            return own.getQuads(state, side, random, ModelData.EMPTY, type);
        }
        List<BakedQuad> quads = new ArrayList<>();
        BakedModel model = modelOf(mimic);
        if (type == null || model.getRenderTypes(mimic, random, ModelData.EMPTY).contains(type)) {
            quads.addAll(model.getQuads(mimic, side, random, ModelData.EMPTY, type));
        }
        // The disguise paints the body only: the holes of the port stay on top.
        if (type == null || type == RenderType.cutout()) {
            for (BakedQuad quad : own.getQuads(state, side, random, ModelData.EMPTY, null)) {
                if (quad.getSprite().contents().name().getPath().endsWith("_holes")) {
                    quads.add(quad);
                }
            }
        }
        return quads;
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData data) {
        BlockState mimic = data.get(CamoBlockEntity.MIMIC);
        return mimic == null ? own.getRenderTypes(state, random, ModelData.EMPTY)
                : ChunkRenderTypeSet.union(modelOf(mimic).getRenderTypes(mimic, random, ModelData.EMPTY),
                ChunkRenderTypeSet.of(RenderType.cutout()));
    }

    @Override
    public TextureAtlasSprite getParticleIcon(ModelData data) {
        BlockState mimic = data.get(CamoBlockEntity.MIMIC);
        return mimic == null ? own.getParticleIcon() : modelOf(mimic).getParticleIcon(ModelData.EMPTY);
    }

    @Override
    public TextureAtlasSprite getParticleIcon() {
        return own.getParticleIcon();
    }

    @Override
    public boolean useAmbientOcclusion() {
        return true;
    }

    @Override
    public boolean isGui3d() {
        return own.isGui3d();
    }

    @Override
    public boolean usesBlockLight() {
        return own.usesBlockLight();
    }

    @Override
    public boolean isCustomRenderer() {
        return false;
    }

    @Override
    public ItemOverrides getOverrides() {
        return own.getOverrides();
    }
}
