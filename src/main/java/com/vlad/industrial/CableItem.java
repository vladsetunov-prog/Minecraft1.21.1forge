package com.vlad.industrial;

import net.minecraft.core.Direction;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import java.util.function.Supplier;

/** Sneaking while placing lays the cable flat on the clicked surface. */
public class CableItem extends BlockItem {
    private final Supplier<Block> flat;

    public CableItem(Block block, Supplier<Block> flat, Properties properties) {
        super(block, properties);
        this.flat = flat;
    }

    @Override
    protected BlockState getPlacementState(BlockPlaceContext context) {
        if (context.getPlayer() == null || !context.getPlayer().isShiftKeyDown()) {
            return super.getPlacementState(context);
        }
        Direction support = context.getClickedFace().getOpposite();
        BlockState state = ((FlatCableBlock) flat.get()).placed(context.getLevel(), context.getClickedPos(), support);
        return state.canSurvive(context.getLevel(), context.getClickedPos()) ? state : null;
    }
}
