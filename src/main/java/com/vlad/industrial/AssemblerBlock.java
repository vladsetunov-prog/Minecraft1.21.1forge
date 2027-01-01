package com.vlad.industrial;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import com.mojang.serialization.MapCodec;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/** The 2x2x2 assembly machine. part = right + 2 * back + 4 * up. */
public class AssemblerBlock extends MultiBlock {
    public static final MapCodec<AssemblerBlock> CODEC = simpleCodec(AssemblerBlock::new);
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, 7);

    public AssemblerBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(PART, 0));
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
        return 8;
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
        return 0;
    }

    @Override
    int[] cell(int part) {
        return new int[]{part % 2, part / 4, part / 2 % 2};
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               net.minecraft.world.phys.BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(masterPos(pos, state)) instanceof AssemblerBlockEntity machine) {
            player.openMenu(machine);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof AssemblerBlockEntity machine
                && part(state) == 0) {
            machine.dropItems();
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new AssemblerBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (state.getValue(PART) != 0) {
            return null;
        }
        if (level.isClientSide) {
            return createTickerHelper(type, IndustrialMod.ASSEMBLER_ENTITY.get(),
                    (world, pos, s, machine) -> PrinterSounds.tick(machine));
        }
        return createTickerHelper(type, IndustrialMod.ASSEMBLER_ENTITY.get(), AssemblerBlockEntity::serverTick);
    }
}
