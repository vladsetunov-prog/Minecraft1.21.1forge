package com.vlad.industrial;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;

/** A machine made of several blocks. One part is the master and holds the data. */
public abstract class MultiBlock extends BaseEntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    protected MultiBlock(Properties properties) {
        super(properties);
    }

    abstract int parts();

    abstract int part(BlockState state);

    abstract BlockState withPart(BlockState state, int part);

    abstract int masterPart();

    /** Position of a part relative to the part 0 corner: right, up, back. */
    abstract int[] cell(int part);

    final BlockPos partPos(BlockPos master, Direction facing, int part) {
        int[] c = cell(part);
        int[] m = cell(masterPart());
        return master.relative(facing.getClockWise(), c[0] - m[0]).above(c[1] - m[1])
                .relative(facing.getOpposite(), c[2] - m[2]);
    }

    final BlockPos masterPos(BlockPos pos, BlockState state) {
        Direction facing = state.getValue(FACING);
        int[] c = cell(part(state));
        int[] m = cell(masterPart());
        return pos.relative(facing.getClockWise(), m[0] - c[0]).above(m[1] - c[1])
                .relative(facing.getOpposite(), m[2] - c[2]);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction facing = context.getHorizontalDirection().getOpposite();
        Level level = context.getLevel();
        for (int part = 0; part < parts(); part++) {
            BlockPos pos = partPos(context.getClickedPos(), facing, part);
            if (level.isOutsideBuildHeight(pos) || !level.getWorldBorder().isWithinBounds(pos)
                    || !level.getBlockState(pos).canBeReplaced(context)) {
                return null;
            }
        }
        return withPart(defaultBlockState().setValue(FACING, facing), masterPart());
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        if (level.isClientSide) {
            return;
        }
        for (int part = 0; part < parts(); part++) {
            if (part != masterPart()) {
                level.setBlock(partPos(pos, state.getValue(FACING), part), withPart(state, part), 3);
            }
        }
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbour, LevelAccessor level,
                                     BlockPos pos, BlockPos neighbourPos) {
        BlockPos master = masterPos(pos, state);
        for (int part = 0; part < parts(); part++) {
            if (partPos(master, state.getValue(FACING), part).equals(neighbourPos)) {
                return neighbour.is(this) && part(neighbour) == part ? state : Blocks.AIR.defaultBlockState();
            }
        }
        return state;
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        // In creative no part may drop the item.
        if (!level.isClientSide && player.isCreative() && part(state) != masterPart()) {
            BlockPos master = masterPos(pos, state);
            if (level.getBlockState(master).is(this)) {
                level.setBlock(master, Blocks.AIR.defaultBlockState(), 35);
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }
}
