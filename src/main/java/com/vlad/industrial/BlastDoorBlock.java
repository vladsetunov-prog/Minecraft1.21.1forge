package com.vlad.industrial;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Airtight door, 1x2 or 3x3. part = column (along FACING's clockwise side) + width * row. */
public class BlastDoorBlock extends MultiBlock {
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, 8);

    final int width, height;

    public BlastDoorBlock(Properties properties, int width, int height) {
        super(properties);
        this.width = width;
        this.height = height;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(OPEN, false)
                .setValue(PART, width / 2));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return simpleCodec(p -> new BlastDoorBlock(p, width, height));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, OPEN, PART);
    }

    @Override
    int parts() {
        return width * height;
    }

    @Override
    int part(BlockState state) {
        return state.getValue(PART);
    }

    @Override
    BlockState withPart(BlockState state, int part) {
        return state.setValue(PART, part);
    }

    @Override
    int masterPart() {
        return width / 2;
    }

    @Override
    int[] cell(int part) {
        return new int[]{part % width, part / width, 0};
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(masterPos(pos, state)) instanceof BlastDoorBlockEntity door) {
            door.toggle();
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Closed: a 12 px slab. Open: only the thin frame at the sides and on top. */
    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        boolean alongX = state.getValue(FACING).getAxis() == Direction.Axis.Z;
        if (!state.getValue(OPEN)) {
            return alongX ? Block.box(0, 0, 2, 16, 16, 14) : Block.box(2, 0, 0, 14, 16, 16);
        }
        int part = state.getValue(PART);
        int column = part % width;
        int jamb = width == 3 ? 4 : 2;
        Direction left = state.getValue(FACING).getCounterClockWise();
        VoxelShape shape = Shapes.empty();
        if (column == 0) {
            shape = Shapes.or(shape, side(left, jamb));
        }
        if (column == width - 1) {
            shape = Shapes.or(shape, side(left.getOpposite(), jamb));
        }
        if (part / width == height - 1) {
            shape = Shapes.or(shape, alongX ? Block.box(0, 16 - jamb, 2, 16, 16, 14)
                    : Block.box(2, 16 - jamb, 0, 14, 16, 16));
        }
        return shape;
    }

    private static VoxelShape side(Direction outer, int jamb) {
        return switch (outer) {
            case WEST -> Block.box(0, 0, 2, jamb, 16, 14);
            case EAST -> Block.box(16 - jamb, 0, 2, 16, 16, 14);
            case NORTH -> Block.box(2, 0, 0, 14, 16, jamb);
            default -> Block.box(2, 0, 16 - jamb, 14, 16, 16);
        };
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BlastDoorBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || state.getValue(PART) != width / 2) {
            return null;
        }
        return createTickerHelper(type, IndustrialMod.BLAST_DOOR_ENTITY.get(), BlastDoorBlockEntity::serverTick);
    }
}
