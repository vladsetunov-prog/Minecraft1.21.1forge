package com.vlad.industrial;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A tall wind turbine, a 3x3x2 base and a column, 14 blocks high. The middle stands on an energy port. */
public class WindmillBlock extends MultiBlock {
    public static final MapCodec<WindmillBlock> CODEC = simpleCodec(WindmillBlock::new);
    static final int HEIGHT = 14;
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, 29);

    public WindmillBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(PART, 4));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, PART);
    }

    @Override
    int parts() {
        return 30;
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
        return 4;
    }

    @Override
    int[] cell(int part) {
        return part < 18 ? new int[]{part % 3, part / 9, part / 3 % 3} : new int[]{1, part - 16, 1};
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        double inset = state.getValue(PART) < 18 ? 0 : 3;
        return Block.box(inset, 0, inset, 16 - inset, 16, 16 - inset);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new WindmillBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || state.getValue(PART) != 4) {
            return null;
        }
        return createTickerHelper(type, IndustrialMod.WINDMILL_ENTITY.get(), WindmillBlockEntity::serverTick);
    }
}
