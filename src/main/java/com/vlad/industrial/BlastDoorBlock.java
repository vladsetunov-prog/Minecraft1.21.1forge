package com.vlad.industrial;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 3x3 airtight door. part = column (0..2, left to right seen along FACING's clockwise) + 3 * row. */
public class BlastDoorBlock extends BaseEntityBlock {
    public static final MapCodec<BlastDoorBlock> CODEC = simpleCodec(BlastDoorBlock::new);
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, 8);
    static final int MASTER = 1;

    public BlastDoorBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(OPEN, false)
                .setValue(PART, MASTER));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, OPEN, PART);
    }

    static BlockPos partPos(BlockPos master, Direction facing, int part) {
        return master.relative(facing.getClockWise(), part % 3 - 1).above(part / 3);
    }

    static BlockPos masterPos(BlockPos pos, BlockState state) {
        int part = state.getValue(PART);
        return pos.relative(state.getValue(FACING).getClockWise(), 1 - part % 3).below(part / 3);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction facing = context.getHorizontalDirection().getOpposite();
        Level level = context.getLevel();
        for (int part = 0; part < 9; part++) {
            BlockPos pos = partPos(context.getClickedPos(), facing, part);
            if (level.isOutsideBuildHeight(pos) || !level.getWorldBorder().isWithinBounds(pos)
                    || !level.getBlockState(pos).canBeReplaced(context)) {
                return null;
            }
        }
        return defaultBlockState().setValue(FACING, facing);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        if (level.isClientSide) {
            return;
        }
        for (int part = 0; part < 9; part++) {
            if (part != MASTER) {
                level.setBlock(partPos(pos, state.getValue(FACING), part), state.setValue(PART, part), 3);
            }
        }
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbour, LevelAccessor level,
                                     BlockPos pos, BlockPos neighbourPos) {
        BlockPos master = masterPos(pos, state);
        for (int part = 0; part < 9; part++) {
            if (partPos(master, state.getValue(FACING), part).equals(neighbourPos)) {
                return neighbour.is(this) && neighbour.getValue(PART) == part ? state : Blocks.AIR.defaultBlockState();
            }
        }
        return state;
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        // In creative no part may drop the item.
        if (!level.isClientSide && player.isCreative() && state.getValue(PART) != MASTER) {
            BlockPos master = masterPos(pos, state);
            if (level.getBlockState(master).is(this)) {
                level.setBlock(master, Blocks.AIR.defaultBlockState(), 35);
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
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
        int column = part % 3;
        VoxelShape shape = Shapes.empty();
        if (column != 1) {
            // Column 0 lies towards the counter-clockwise side.
            Direction outer = column == 0 ? state.getValue(FACING).getCounterClockWise()
                    : state.getValue(FACING).getClockWise();
            shape = switch (outer) {
                case WEST -> Block.box(0, 0, 2, 4, 16, 14);
                case EAST -> Block.box(12, 0, 2, 16, 16, 14);
                case NORTH -> Block.box(2, 0, 0, 14, 16, 4);
                default -> Block.box(2, 0, 12, 14, 16, 16);
            };
        }
        if (part / 3 == 2) {
            shape = Shapes.or(shape, alongX ? Block.box(0, 12, 2, 16, 16, 14) : Block.box(2, 12, 0, 14, 16, 16));
        }
        return shape;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BlastDoorBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || state.getValue(PART) != MASTER) {
            return null;
        }
        return createTickerHelper(type, IndustrialMod.BLAST_DOOR_ENTITY.get(), BlastDoorBlockEntity::serverTick);
    }
}
