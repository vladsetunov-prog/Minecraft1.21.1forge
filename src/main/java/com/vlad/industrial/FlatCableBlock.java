package com.vlad.industrial;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * A cable lying on a surface. FACING points at the block it lies on. s0..s3 are the four directions along that
 * surface, in the order of the Direction enum.
 */
public class FlatCableBlock extends Block implements PowerWire {
    public enum Arm implements StringRepresentable {
        NONE,
        /** Along the surface to the edge of the block. */
        FLAT,
        /** Past the edge, around an outer corner. */
        WRAP,
        /** To the edge and up the wall there, an inner corner. */
        CLIMB;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static final DirectionProperty FACE = BlockStateProperties.FACING;
    public static final BooleanProperty AWAY = BooleanProperty.create("away");
    @SuppressWarnings("unchecked")
    public static final EnumProperty<Arm>[] ARMS = new EnumProperty[]{EnumProperty.create("s0", Arm.class),
            EnumProperty.create("s1", Arm.class), EnumProperty.create("s2", Arm.class),
            EnumProperty.create("s3", Arm.class)};
    /** Shapes by surface and drawn arms, shared by all states that look alike. */
    private final VoxelShape[] shapes = new VoxelShape[6 * 32];
    private final double radius;
    private final Supplier<ItemStack> item;

    public FlatCableBlock(Properties properties, double radius, Supplier<ItemStack> item) {
        super(properties);
        this.radius = radius;
        this.item = item;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACE, AWAY, LinkedBlock.STYLE, ARMS[0], ARMS[1], ARMS[2], ARMS[3]);
    }

    static List<Direction> sides(Direction face) {
        List<Direction> sides = new ArrayList<>(4);
        for (Direction d : Direction.values()) {
            if (d.getAxis() != face.getAxis()) {
                sides.add(d);
            }
        }
        return sides;
    }

    BlockState placed(LevelAccessor level, BlockPos pos, Direction support) {
        return connect(defaultBlockState().setValue(FACE, support), level, pos);
    }

    private BlockState connect(BlockState state, LevelAccessor level, BlockPos pos) {
        Direction face = state.getValue(FACE);
        Direction up = face.getOpposite();
        BlockState above = level.getBlockState(pos.relative(up));
        List<Direction> sides = sides(face);
        for (int i = 0; i < 4; i++) {
            Direction d = sides.get(i);
            BlockPos next = pos.relative(d);
            Arm arm = Arm.NONE;
            if (direct(level, pos, d)) {
                arm = Arm.FLAT;
            } else if (wraps(level, pos, face, d)) {
                // Only one of the two draws the corner piece.
                arm = face.ordinal() < d.getOpposite().ordinal() ? Arm.WRAP : Arm.FLAT;
            } else if (above.getBlock() instanceof FlatCableBlock && above.getValue(FACE) == d
                    && !level.getBlockState(next).getCollisionShape(level, next).isEmpty()) {
                arm = Arm.CLIMB;
            }
            state = state.setValue(ARMS[i], arm);
        }
        return state.setValue(AWAY, !(above.getBlock() instanceof FlatCableBlock) && direct(level, pos, up));
    }

    private static boolean direct(LevelAccessor level, BlockPos pos, Direction side) {
        BlockPos next = pos.relative(side);
        return !CutData.isCut(level, next, side.getOpposite())
                && CableBlock.link(level, next, level.getBlockState(next)) != LinkedBlock.Link.NONE;
    }

    private static boolean wraps(BlockGetter level, BlockPos pos, Direction face, Direction d) {
        BlockPos next = pos.relative(d);
        BlockState other = level.getBlockState(next.relative(face));
        return other.getBlock() instanceof FlatCableBlock && other.getValue(FACE) == d.getOpposite()
                && level.getBlockState(next).getCollisionShape(level, next).isEmpty();
    }

    /** Cables joined around an outer corner: they are not direct neighbours. */
    List<BlockPos> corners(Level level, BlockPos pos, BlockState state) {
        List<BlockPos> found = new ArrayList<>(0);
        Direction face = state.getValue(FACE);
        for (Direction d : sides(face)) {
            if (wraps(level, pos, face, d)) {
                found.add(pos.relative(d).relative(face));
            }
        }
        return found;
    }

    @Override
    public boolean joins(BlockState state, Direction side) {
        Direction face = state.getValue(FACE);
        // The surface under the cable is always connected.
        if (side == face) {
            return true;
        }
        if (side == face.getOpposite()) {
            for (EnumProperty<Arm> arm : ARMS) {
                if (state.getValue(arm) == Arm.CLIMB) {
                    return true;
                }
            }
            return state.getValue(AWAY);
        }
        return state.getValue(ARMS[sides(face).indexOf(side)]) != Arm.NONE;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        BlockPos support = pos.relative(state.getValue(FACE));
        return !level.getBlockState(support).getCollisionShape(level, support).isEmpty();
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState neighbour, LevelAccessor level,
                                     BlockPos pos, BlockPos neighbourPos) {
        if (side == state.getValue(FACE) && !state.canSurvive(level, pos)) {
            return Blocks.AIR.defaultBlockState();
        }
        return connect(state, level, pos);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        if (!old.is(this)) {
            pokeCorners(level, pos);
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moved) {
        super.onRemove(state, level, pos, now, moved);
        if (!now.is(this)) {
            pokeCorners(level, pos);
        }
    }

    /** Diagonal neighbours get no shape updates of their own. */
    private static void pokeCorners(Level level, BlockPos pos) {
        if (level.isClientSide) {
            return;
        }
        for (Direction a : Direction.values()) {
            for (Direction b : Direction.values()) {
                if (a.getAxis() == b.getAxis()) {
                    continue;
                }
                BlockPos at = pos.relative(a).relative(b);
                BlockState state = level.getBlockState(at);
                if (state.getBlock() instanceof FlatCableBlock cable) {
                    level.setBlock(at, cable.connect(state, level, at), 3);
                }
            }
        }
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        return Brushing.restyle(stack, state, LinkedBlock.STYLE, level, pos, player, hand);
    }

    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
        return item.get();
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        Direction face = state.getValue(FACE);
        int key = face.ordinal() * 32 + (state.getValue(AWAY) ? 16 : 0);
        for (int i = 0; i < 4; i++) {
            key |= state.getValue(ARMS[i]) != Arm.NONE ? 1 << i : 0;
        }
        if (shapes[key] != null) {
            return shapes[key];
        }
        VoxelShape shape = box(face, null);
        List<Direction> sides = sides(face);
        for (int i = 0; i < 4; i++) {
            if (state.getValue(ARMS[i]) != Arm.NONE) {
                shape = Shapes.or(shape, box(face, sides.get(i)));
            }
        }
        if (state.getValue(AWAY)) {
            shape = Shapes.or(shape, box(face, face.getOpposite()));
        }
        return shapes[key] = shape;
    }

    private VoxelShape box(Direction face, Direction arm) {
        double[] min = {8 - radius, 8 - radius, 8 - radius};
        double[] max = {8 + radius, 8 + radius, 8 + radius};
        int axis = face.getAxis().ordinal();
        boolean positive = face.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        min[axis] = positive ? 16 - radius * 2 : 0;
        max[axis] = positive ? 16 : radius * 2;
        if (arm != null) {
            int a = arm.getAxis().ordinal();
            if (arm.getAxisDirection() == Direction.AxisDirection.POSITIVE) {
                max[a] = 16;
            } else {
                min[a] = 0;
            }
        }
        return Block.box(min[0], min[1], min[2], max[0], max[1], max[2]);
    }
}
