package com.vlad.industrial;

import net.minecraft.core.BlockPos;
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
        // On top of an ordinary block the cable is laid flat; on machines and walls it stays a hanging one.
        // Sneaking turns that around.
        BlockPos under = context.getClickedPos().relative(context.getClickedFace().getOpposite());
        boolean floor = context.getClickedFace() == Direction.UP
                && context.getLevel().getBlockEntity(under) == null
                && !(context.getLevel().getBlockState(under).getBlock() instanceof CableBlock);
        if (context.getPlayer() == null || floor == context.getPlayer().isShiftKeyDown()) {
            return super.getPlacementState(context);
        }
        Direction support = context.getClickedFace().getOpposite();
        BlockState state = ((FlatCableBlock) flat.get()).placed(context.getLevel(), context.getClickedPos(), support);
        return state.canSurvive(context.getLevel(), context.getClickedPos()) ? state : null;
    }
}
