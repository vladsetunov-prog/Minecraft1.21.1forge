package com.vlad.industrial;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Common part of item pipes and cables: each side is free, joined to the same kind, or plugged into a machine. */
public abstract class LinkedBlock extends Block {
    public enum Link implements StringRepresentable {
        NONE("none"), PIPE("pipe"), MACHINE("machine");

        private final String name;

        Link(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }

    public static final Map<Direction, EnumProperty<Link>> LINKS = new EnumMap<>(Direction.class);
    public static final IntegerProperty STYLE = IntegerProperty.create("style", 0, 2);

    static {
        for (Direction direction : Direction.values()) {
            LINKS.put(direction, EnumProperty.create(direction.getName(), Link.class));
        }
    }

    private final double radius;
    private final VoxelShape[] shapes = new VoxelShape[64];

    protected LinkedBlock(Properties properties, double radius) {
        super(properties);
        this.radius = radius;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        LINKS.values().forEach(builder::add);
        builder.add(STYLE);
    }

    protected abstract Link linkTo(LevelAccessor level, BlockPos neighbour, BlockState state);

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = defaultBlockState();
        for (Direction direction : Direction.values()) {
            BlockPos next = context.getClickedPos().relative(direction);
            state = state.setValue(LINKS.get(direction),
                    CutData.isCut(context.getLevel(), next, direction.getOpposite()) ? Link.NONE
                            : linkTo(context.getLevel(), next, context.getLevel().getBlockState(next)));
        }
        return state;
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction facing, BlockState facingState, LevelAccessor level,
                                     BlockPos pos, BlockPos facingPos) {
        if (facingState.isAir() && CutData.isCut(level, pos, facing) && level instanceof ServerLevel server) {
            CutData.set(server, pos, facing, false);
        }
        return state.setValue(LINKS.get(facing),
                CutData.isCut(level, pos, facing) ? Link.NONE : linkTo(level, facingPos, facingState));
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock())) {
            CutData.forget(level, pos);
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        int mask = 0;
        for (Direction d : Direction.values()) {
            if (state.getValue(LINKS.get(d)) != Link.NONE) {
                mask |= 1 << d.ordinal();
            }
        }
        VoxelShape shape = shapes[mask];
        if (shape == null) {
            shapes[mask] = shape = buildShape(state);
        }
        return shape;
    }

    private VoxelShape buildShape(BlockState state) {
        double min = 8 - radius;
        double max = 8 + radius;
        double joint = radius + 0.5;
        VoxelShape shape = Block.box(8 - joint, 8 - joint, 8 - joint, 8 + joint, 8 + joint, 8 + joint);
        for (Direction d : Direction.values()) {
            if (state.getValue(LINKS.get(d)) != Link.NONE) {
                shape = Shapes.or(shape, Block.box(
                        d == Direction.WEST ? 0 : min, d == Direction.DOWN ? 0 : min, d == Direction.NORTH ? 0 : min,
                        d == Direction.EAST ? 16 : max, d == Direction.UP ? 16 : max, d == Direction.SOUTH ? 16 : max));
            }
        }
        return shape;
    }
}
