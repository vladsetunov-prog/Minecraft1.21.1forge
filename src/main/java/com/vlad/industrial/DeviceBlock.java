package com.vlad.industrial;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;

/** A small powered device fixed to a face. FACING points away from the support. */
public abstract class DeviceBlock extends Block implements EntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;

    protected DeviceBlock(Properties properties) {
        super(properties);
    }

    /** Energy used per tick. */
    abstract int cost();

    abstract boolean acceptsPower(BlockState state, Direction side);

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, POWERED);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = defaultBlockState().setValue(FACING, context.getClickedFace());
        return state.canSurvive(context.getLevel(), context.getClickedPos()) ? state : null;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return !level.getBlockState(pos.relative(state.getValue(FACING).getOpposite())).isAir();
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState neighbour, LevelAccessor level,
                                     BlockPos pos, BlockPos neighbourPos) {
        return side == state.getValue(FACING).getOpposite() && !state.canSurvive(level, pos)
                ? Blocks.AIR.defaultBlockState() : state;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new DeviceBlockEntity(pos, state);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (type != IndustrialMod.DEVICE_ENTITY.get()) {
            return null;
        }
        BlockEntityTicker<DeviceBlockEntity> ticker = level.isClientSide
                ? DeviceBlockEntity::clientTick : DeviceBlockEntity::serverTick;
        return (BlockEntityTicker<T>) ticker;
    }

    /** A box standing on the floor, turned to the face the device is fixed to. */
    static net.minecraft.world.phys.shapes.VoxelShape turned(Direction facing, double half, double height) {
        double a = 8 - half;
        double b = 8 + half;
        return switch (facing) {
            case UP -> Block.box(a, 0, a, b, height, b);
            case DOWN -> Block.box(a, 16 - height, a, b, 16, b);
            case NORTH -> Block.box(a, a, 16 - height, b, b, 16);
            case SOUTH -> Block.box(a, a, 0, b, b, height);
            case WEST -> Block.box(16 - height, a, a, 16, b, b);
            case EAST -> Block.box(0, a, a, height, b, b);
        };
    }
}
