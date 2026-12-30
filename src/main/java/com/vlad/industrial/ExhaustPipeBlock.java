package com.vlad.industrial;

import com.vlad.industrial.stirling.StirlingBlock;
import com.vlad.industrial.stirling.StirlingBlockEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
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
    private final Map<BlockState, VoxelShape> shapes = new ConcurrentHashMap<>();

    public static final IntegerProperty STYLE = IntegerProperty.create("style", 0, 2);

    public ExhaustPipeBlock(Properties properties, double radius, int capacity) {
        super(properties);
        this.radius = radius;
        this.capacity = capacity;
        BlockState state = stateDefinition.any().setValue(OUTLET, Outlet.NONE).setValue(STYLE, 0);
        for (Direction direction : Direction.values()) {
            state = state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(direction), false);
        }
        registerDefaultState(state);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(BlockStateProperties.NORTH, BlockStateProperties.EAST, BlockStateProperties.SOUTH,
                BlockStateProperties.WEST, BlockStateProperties.UP, BlockStateProperties.DOWN, OUTLET, STYLE);
    }

    /** A machine that pipes and cables plug into. A fire brick counts only as part of a built blast furnace. */
    static boolean isFurnace(BlockGetter level, BlockPos pos, BlockState state) {
        Block block = state.getBlock();
        return block instanceof AbstractFurnaceBlock || block instanceof ControllerBlock
                || block instanceof ChimneyBlock || block instanceof StirlingBlock
                || block instanceof FireBrickBlock && FurnaceStructure.isPartOfFurnace(level, pos);
    }

    private boolean connects(BlockGetter level, BlockPos pos, BlockState other) {
        // Any two sizes join directly, no adapter needed.
        return other.getBlock() instanceof ExhaustPipeBlock || isFurnace(level, pos, other);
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
            boolean cut = CutData.isCut(context.getLevel(), context.getClickedPos().relative(direction),
                    direction.getOpposite());
            state = state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(direction), !cut
                    && connects(context.getLevel(), context.getClickedPos().relative(direction), other));
        }
        return withOutlet(state);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction facing, BlockState facingState, LevelAccessor level,
                                     BlockPos pos, BlockPos facingPos) {
        level.scheduleTick(pos, this, PERIOD);
        // A replaced neighbour forgets the disconnection.
        if (facingState.isAir() && CutData.isCut(level, pos, facing) && level instanceof ServerLevel server) {
            CutData.set(server, pos, facing, false);
        }
        boolean connected = !CutData.isCut(level, pos, facing) && connects(level, facingPos, facingState);
        return withOutlet(state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(facing), connected));
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moved) {
        if (!level.isClientSide) {
            level.scheduleTick(pos, this, PERIOD);
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock())) {
            CutData.forget(level, pos);
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    /** Connections saved by older versions (to loose fire bricks) correct themselves over time. */
    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return true;
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        BlockState updated = Block.updateFromNeighbourShapes(state, level, pos);
        if (updated != state && updated.is(this)) {
            level.setBlock(pos, updated, 3);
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
            } else if (block instanceof StirlingBlock) {
                StirlingBlockEntity engine = StirlingBlock.master(level, next, state);
                if (engine != null && engine.isLit()) {
                    found.put(engine.getBlockPos(), 2);
                }
            } else if (isFurnace(level, next, state)) {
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
            touchesFurnace |= has(state, direction) && isFurnace(level, pos.relative(direction),
                    level.getBlockState(pos.relative(direction)));
        }
        if (!touchesFurnace) {
            return;
        }
        level.scheduleTick(pos, this, PERIOD);
        if (furnacesAt(level, pos).isEmpty()) {
            return;
        }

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
                    continue;
                }
                if (level.getBlockState(next).getBlock() instanceof ExhaustPipeBlock pipe && seen.add(next)) {
                    limit.put(next, Math.min(limit.get(current), pipe.capacity));
                    queue.add(next);
                }
            }
        }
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

    /** Only a brush changes the texture. */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        return Brushing.restyle(stack, state, STYLE, level, pos, player, hand);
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
        double joint = radius + 0.5;
        VoxelShape shape = Block.box(8 - joint, 8 - joint, 8 - joint, 8 + joint, 8 + joint, 8 + joint);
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
