package com.vlad.industrial;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
<<<<<<< HEAD
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
=======
>>>>>>> fd97fbed4b490672bd7863ba82bb18b4b87e894f
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Exhaust pipe. No block entities: a pipe that touches a furnace schedules block ticks,
 * walks the network and puts smoke on the open ends.
 */
public class ExhaustPipeBlock extends Block {
    public enum Outlet implements StringRepresentable {
        NONE("none"), DOWN("down"), UP("up"), NORTH("north"), SOUTH("south"), WEST("west"), EAST("east");

        private final String name;

        Outlet(String name) {
            this.name = name;
        }

        static Outlet of(Direction direction) {
            return values()[direction.ordinal() + 1];
        }

        Direction direction() {
            return this == NONE ? null : Direction.values()[ordinal() - 1];
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }

    public static final EnumProperty<Outlet> OUTLET = EnumProperty.create("outlet", Outlet.class);
    private static final int PERIOD = 4;
    private static final int MAX_PIPES = 128;
    private static final int MAX_OUTLETS = 8;

    private final double radius;
    private final int capacity;
<<<<<<< HEAD
    private final Map<BlockState, VoxelShape> shapes = new ConcurrentHashMap<>();

    public static final IntegerProperty STYLE = IntegerProperty.create("style", 0, 2);

    public ExhaustPipeBlock(Properties properties, double radius, int capacity) {
        super(properties);
        this.radius = radius;
        this.capacity = capacity;
        BlockState state = stateDefinition.any().setValue(OUTLET, Outlet.NONE).setValue(STYLE, 0);
=======
    private final boolean adapter;
    private final Map<BlockState, VoxelShape> shapes = new ConcurrentHashMap<>();

    public ExhaustPipeBlock(Properties properties, int radius, int capacity, boolean adapter) {
        super(properties);
        this.radius = radius;
        this.capacity = capacity;
        this.adapter = adapter;
        BlockState state = stateDefinition.any().setValue(OUTLET, Outlet.NONE);
>>>>>>> fd97fbed4b490672bd7863ba82bb18b4b87e894f
        for (Direction direction : Direction.values()) {
            state = state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(direction), false);
        }
        registerDefaultState(state);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(BlockStateProperties.NORTH, BlockStateProperties.EAST, BlockStateProperties.SOUTH,
<<<<<<< HEAD
                BlockStateProperties.WEST, BlockStateProperties.UP, BlockStateProperties.DOWN, OUTLET, STYLE);
    }

    static boolean isFurnace(BlockState state) {
=======
                BlockStateProperties.WEST, BlockStateProperties.UP, BlockStateProperties.DOWN, OUTLET);
    }

    private static boolean isFurnace(BlockState state) {
>>>>>>> fd97fbed4b490672bd7863ba82bb18b4b87e894f
        Block block = state.getBlock();
        return block instanceof AbstractFurnaceBlock || block instanceof ControllerBlock
                || block instanceof ChimneyBlock || block instanceof FireBrickBlock;
    }

    private boolean connects(BlockState other) {
<<<<<<< HEAD
        // Any two sizes join directly, no adapter needed.
        return other.getBlock() instanceof ExhaustPipeBlock || isFurnace(other);
=======
        if (other.getBlock() instanceof ExhaustPipeBlock pipe) {
            return adapter || pipe.adapter || pipe == this;
        }
        return isFurnace(other);
>>>>>>> fd97fbed4b490672bd7863ba82bb18b4b87e894f
    }

    private static boolean has(BlockState state, Direction direction) {
        return state.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(direction));
    }

    /** A pipe with exactly one connection is an end: its opening faces the other way. */
    private static BlockState withOutlet(BlockState state) {
        Direction only = null;
        int count = 0;
        for (Direction direction : Direction.values()) {
            if (has(state, direction)) {
                only = direction;
                count++;
            }
        }
        return state.setValue(OUTLET, count == 1 ? Outlet.of(only.getOpposite()) : Outlet.NONE);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = defaultBlockState();
        for (Direction direction : Direction.values()) {
            BlockState other = context.getLevel().getBlockState(context.getClickedPos().relative(direction));
            state = state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(direction), connects(other));
        }
        return withOutlet(state);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction facing, BlockState facingState, LevelAccessor level,
                                     BlockPos pos, BlockPos facingPos) {
        level.scheduleTick(pos, this, PERIOD);
        return withOutlet(state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(facing), connects(facingState)));
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moved) {
        if (!level.isClientSide) {
            level.scheduleTick(pos, this, PERIOD);
        }
    }

    /** Active furnaces touching this pipe: position of the furnace and its smoke strength. */
    private static Map<BlockPos, Integer> furnacesAt(Level level, BlockPos pos) {
        Map<BlockPos, Integer> found = new HashMap<>();
        for (Direction direction : Direction.values()) {
            BlockPos next = pos.relative(direction);
            if (!level.isLoaded(next)) {
                continue;
            }
            BlockState state = level.getBlockState(next);
            Block block = state.getBlock();
            if (block instanceof AbstractFurnaceBlock) {
                if (state.getValue(BlockStateProperties.LIT)) {
                    found.put(next, block == Blocks.FURNACE ? 1 : 2);
                }
            } else if (isFurnace(state)) {
                // Any block of a blast furnace counts, so look for its chimney nearby.
                for (BlockPos near : BlockPos.betweenClosed(next.offset(-1, 0, -1), next.offset(1, 2, 1))) {
                    if (!level.isLoaded(near)) {
                        continue;
                    }
                    BlockState chimney = level.getBlockState(near);
                    BlockPos center = near.below();
                    if (chimney.getBlock() instanceof ChimneyBlock && chimney.getValue(BlockStateProperties.LIT)
                            && Math.abs(next.getX() - center.getX()) <= 1
                            && Math.abs(next.getY() - center.getY()) <= 1
                            && Math.abs(next.getZ() - center.getZ()) <= 1) {
                        found.put(near.immutable(), 4);
                    }
                }
            }
        }
        return found;
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        boolean touchesFurnace = false;
        for (Direction direction : Direction.values()) {
            touchesFurnace |= has(state, direction) && isFurnace(level.getBlockState(pos.relative(direction)));
        }
        if (!touchesFurnace) {
            return;
        }
        level.scheduleTick(pos, this, PERIOD);
        if (furnacesAt(level, pos).isEmpty()) {
            return;
        }

<<<<<<< HEAD
        Network network = walk(level, pos);
        // Only one pipe per network emits, so several connections never multiply the smoke.
        if (network.leader() != pos.asLong()) {
            return;
        }
        int power = network.sources().values().stream().mapToInt(Integer::intValue).sum();
        int count = Math.min(network.ends().size(), MAX_OUTLETS);
        for (int i = 0; i < count; i++) {
            End end = network.ends().get(i);
            int strength = Math.min(end.capacity(), Math.max(1, (power + count - 1) / count));
            smoke(level, end.pipe(), end.out(), strength, random);
        }
    }

    private record End(BlockPos pipe, Direction out, int capacity) {
    }

    private record Network(Map<BlockPos, Integer> sources, List<End> ends, long leader) {
    }

    private static Network walk(Level level, BlockPos start) {
        Map<BlockPos, Integer> sources = new HashMap<>();
        Map<BlockPos, Integer> limit = new HashMap<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        List<End> ends = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        long leader = Long.MAX_VALUE;
        queue.add(start);
        seen.add(start);
        limit.put(start, ((ExhaustPipeBlock) level.getBlockState(start).getBlock()).capacity);
        while (!queue.isEmpty()) {
            BlockPos current = queue.poll();
            BlockState state = level.getBlockState(current);
            Map<BlockPos, Integer> here = furnacesAt(level, current);
            if (!here.isEmpty()) {
                leader = Math.min(leader, current.asLong());
                sources.putAll(here);
            }
            if (state.getValue(OUTLET) != Outlet.NONE) {
                ends.add(new End(current, state.getValue(OUTLET).direction(), limit.get(current)));
            }
            for (Direction direction : Direction.values()) {
                BlockPos next = current.relative(direction);
                if (!has(state, direction) || seen.size() >= MAX_PIPES || !level.isLoaded(next)) {
=======
        Map<BlockPos, Integer> sources = new HashMap<>();
        Map<BlockPos, Integer> limit = new HashMap<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        List<BlockPos> outlets = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        queue.add(pos);
        seen.add(pos);
        limit.put(pos, capacity);
        while (!queue.isEmpty()) {
            BlockPos current = queue.poll();
            BlockState currentState = level.getBlockState(current);
            Map<BlockPos, Integer> here = furnacesAt(level, current);
            // Only one pipe per network emits, so several connections never multiply the smoke.
            if (!here.isEmpty() && current.asLong() < pos.asLong()) {
                return;
            }
            sources.putAll(here);
            if (currentState.getValue(OUTLET) != Outlet.NONE) {
                outlets.add(current);
            }
            for (Direction direction : Direction.values()) {
                BlockPos next = current.relative(direction);
                if (!has(currentState, direction) || seen.size() >= MAX_PIPES || !level.isLoaded(next)) {
>>>>>>> fd97fbed4b490672bd7863ba82bb18b4b87e894f
                    continue;
                }
                if (level.getBlockState(next).getBlock() instanceof ExhaustPipeBlock pipe && seen.add(next)) {
                    limit.put(next, Math.min(limit.get(current), pipe.capacity));
                    queue.add(next);
                }
            }
        }
<<<<<<< HEAD
        return new Network(sources, ends, leader);
    }

    /** Open air positions that receive the smoke of a furnace made of these blocks. Empty: nothing takes it away. */
    public static Set<BlockPos> exits(Level level, Set<BlockPos> furnace) {
        Set<BlockPos> exits = new HashSet<>();
        for (BlockPos block : furnace) {
            for (Direction direction : Direction.values()) {
                BlockPos pipe = block.relative(direction);
                if (!level.isLoaded(pipe)) {
                    continue;
                }
                BlockState state = level.getBlockState(pipe);
                if (!(state.getBlock() instanceof ExhaustPipeBlock) || !has(state, direction.getOpposite())) {
                    continue;
                }
                for (End end : walk(level, pipe).ends()) {
                    BlockPos front = end.pipe().relative(end.out());
                    if (level.getBlockState(front).getCollisionShape(level, front).isEmpty()) {
                        exits.add(front);
                    }
                }
            }
        }
        return exits;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            level.setBlock(pos, state.cycle(STYLE), 2);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
=======

        int power = sources.values().stream().mapToInt(Integer::intValue).sum();
        int count = Math.min(outlets.size(), MAX_OUTLETS);
        for (int i = 0; i < count; i++) {
            BlockPos end = outlets.get(i);
            int strength = Math.min(limit.get(end), Math.max(1, (power + count - 1) / count));
            smoke(level, end, level.getBlockState(end).getValue(OUTLET).direction(), strength, random);
        }
>>>>>>> fd97fbed4b490672bd7863ba82bb18b4b87e894f
    }

    private static void smoke(ServerLevel level, BlockPos pos, Direction out, int strength, RandomSource random) {
        BlockPos front = pos.relative(out);
        if (!level.getBlockState(front).getCollisionShape(level, front).isEmpty()) {
            return;
        }
        // Campfire smoke is the base so the exhaust is always clearly visible; stronger furnaces add darker layers.
        emit(level, ParticleTypes.CAMPFIRE_COSY_SMOKE, pos, out, strength >= 3 ? 2 : 1, random);
        if (strength >= 2) {
            emit(level, ParticleTypes.LARGE_SMOKE, pos, out, strength, random);
        }
        if (strength >= 4) {
            emit(level, ParticleTypes.SQUID_INK, pos, out, 1, random);
        }
    }

    private static void emit(ServerLevel level, SimpleParticleType type, BlockPos pos, Direction out, int count,
                             RandomSource random) {
        for (int i = 0; i < count; i++) {
            double x = pos.getX() + 0.5 + out.getStepX() * 0.6 + (random.nextDouble() - 0.5) * 0.2;
            double y = pos.getY() + 0.5 + out.getStepY() * 0.6 + (random.nextDouble() - 0.5) * 0.2;
            double z = pos.getZ() + 0.5 + out.getStepZ() * 0.6 + (random.nextDouble() - 0.5) * 0.2;
            // With count 0 the three offsets are the direction of flight.
            level.sendParticles(type, x, y, z, 0,
                    out.getStepX() * 0.6, out.getStepY() + 0.5, out.getStepZ() * 0.6, 0.07);
        }
    }

    /** True if a pipe is plugged into the 3x3x3 furnace around this centre. */
    public static boolean attachedTo(Level level, BlockPos center) {
        for (Direction side : Direction.values()) {
            for (int a = -1; a <= 1; a++) {
                for (int b = -1; b <= 1; b++) {
                    BlockPos pos = center.relative(side, 2).offset(
                            side.getAxis() == Direction.Axis.X ? 0 : a,
                            side.getAxis() == Direction.Axis.Y ? 0 : side.getAxis() == Direction.Axis.X ? a : b,
                            side.getAxis() == Direction.Axis.Z ? 0 : b);
                    BlockState state = level.getBlockState(pos);
                    if (state.getBlock() instanceof ExhaustPipeBlock && has(state, side.getOpposite())) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapes.computeIfAbsent(state, this::buildShape);
    }

    private VoxelShape buildShape(BlockState state) {
        double min = 8 - radius;
        double max = 8 + radius;
<<<<<<< HEAD
        double joint = radius + 0.5;
        VoxelShape shape = Block.box(8 - joint, 8 - joint, 8 - joint, 8 + joint, 8 + joint, 8 + joint);
=======
        VoxelShape shape = Block.box(min, min, min, max, max, max);
>>>>>>> fd97fbed4b490672bd7863ba82bb18b4b87e894f
        Direction outlet = state.getValue(OUTLET).direction();
        for (Direction d : Direction.values()) {
            if (has(state, d) || d == outlet) {
                shape = Shapes.or(shape, Block.box(
                        d == Direction.WEST ? 0 : min, d == Direction.DOWN ? 0 : min, d == Direction.NORTH ? 0 : min,
                        d == Direction.EAST ? 16 : max, d == Direction.UP ? 16 : max, d == Direction.SOUTH ? 16 : max));
            }
        }
        return shape;
    }
}
