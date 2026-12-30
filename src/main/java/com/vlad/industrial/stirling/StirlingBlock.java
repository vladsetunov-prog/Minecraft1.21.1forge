package com.vlad.industrial.stirling;

import com.mojang.serialization.MapCodec;
import com.vlad.industrial.IndustrialMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.WorldlyContainerHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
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
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 3 (wide) x 2 (high) x 2 (deep) Stirling engine. part = (dx + 1) + 3 * dz + 6 * dy,
 * where dx goes to the model's right, dz to the back, dy up. The front bottom middle part is the master.
 */
public class StirlingBlock extends BaseEntityBlock implements WorldlyContainerHolder {
    public static final MapCodec<StirlingBlock> CODEC = simpleCodec(StirlingBlock::new);
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, 11);
    public static final int FIREBOX = 0;
    public static final int MASTER = 1;

    public StirlingBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(PART, MASTER));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, PART);
    }

    public static BlockPos offset(BlockPos master, Direction facing, int dx, int dy, int dz) {
        return master.relative(facing.getClockWise(), dx).relative(facing.getOpposite(), dz).above(dy);
    }

    public static BlockPos partPos(BlockPos master, Direction facing, int part) {
        return offset(master, facing, part % 3 - 1, part / 6, part / 3 % 2);
    }

    public static BlockPos masterPos(BlockPos pos, BlockState state) {
        int part = state.getValue(PART);
        Direction facing = state.getValue(FACING);
        return pos.relative(facing.getClockWise(), 1 - part % 3).relative(facing.getOpposite(), -(part / 3 % 2))
                .below(part / 6);
    }

    public static StirlingBlockEntity master(LevelAccessor level, BlockPos pos, BlockState state) {
        return level.getBlockEntity(masterPos(pos, state)) instanceof StirlingBlockEntity engine ? engine : null;
    }

    /** The flat power socket is on the right face of both bottom parts of the right column. */
    public static boolean isPowerPort(BlockState state, Direction side) {
        int part = state.getValue(PART);
        return (part == 2 || part == 5) && side == state.getValue(FACING).getClockWise();
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction facing = context.getHorizontalDirection().getOpposite();
        Level level = context.getLevel();
        for (int part = 0; part < 12; part++) {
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
        for (int part = 0; part < 12; part++) {
            if (part != MASTER) {
                level.setBlock(partPos(pos, state.getValue(FACING), part), state.setValue(PART, part), 3);
            }
        }
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbour, LevelAccessor level,
                                     BlockPos pos, BlockPos neighbourPos) {
        BlockPos master = masterPos(pos, state);
        for (int part = 0; part < 12; part++) {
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
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof StirlingBlockEntity engine) {
            engine.dropItems();
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (!level.isClientSide) {
            StirlingBlockEntity engine = master(level, pos, state);
            if (engine != null) {
                player.openMenu(engine);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (level.getBlockEntity(pos) instanceof StirlingBlockEntity engine) {
            engine.recheckOpeners();
        }
    }

    @Override
    protected boolean triggerEvent(BlockState state, Level level, BlockPos pos, int id, int param) {
        BlockEntity entity = level.getBlockEntity(pos);
        return entity != null && entity.triggerEvent(id, param);
    }

    @Override
    public WorldlyContainer getContainer(BlockState state, LevelAccessor level, BlockPos pos) {
        if (state.getValue(PART) != FIREBOX) {
            return null;
        }
        StirlingBlockEntity engine = master(level, pos, state);
        return engine == null ? null : engine.fuelInput();
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (state.getValue(PART) != FIREBOX) {
            return;
        }
        StirlingBlockEntity engine = master(level, pos, state);
        if (engine == null || !engine.isLit()) {
            return;
        }
        // Same particles and crackle as the vanilla furnace.
        Direction facing = state.getValue(FACING);
        double x = pos.getX() + 0.5 + facing.getStepX() * 0.55;
        double z = pos.getZ() + 0.5 + facing.getStepZ() * 0.55;
        double y = pos.getY() + random.nextDouble() * 6.0 / 16.0 + 0.15;
        double along = random.nextDouble() * 0.5 - 0.25;
        x += facing.getClockWise().getStepX() * along;
        z += facing.getClockWise().getStepZ() * along;
        if (random.nextDouble() < 0.1) {
            level.playLocalSound(x, y, z, SoundEvents.FURNACE_FIRE_CRACKLE, SoundSource.BLOCKS, 1.0F, 1.0F, false);
        }
        if (!engine.isPiped()) {
            level.addParticle(ParticleTypes.SMOKE, x, y, z, 0, 0, 0);
        }
        level.addParticle(ParticleTypes.FLAME, x, y, z, 0, 0, 0);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new StirlingBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (state.getValue(PART) != MASTER) {
            return null;
        }
        return createTickerHelper(type, IndustrialMod.STIRLING_ENTITY.get(),
                level.isClientSide ? StirlingBlockEntity::clientTick : StirlingBlockEntity::serverTick);
    }
}
