package com.vlad.industrial;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** 3x3x3 hollow furnace. All positions are relative to the empty centre. */
public final class FurnaceStructure {
    private FurnaceStructure() {
    }

    public static void tryForm(Level level, BlockPos placed) {
        for (BlockPos candidate : BlockPos.betweenClosed(placed.offset(-1, -1, -1), placed.offset(1, 1, 1))) {
            BlockPos center = candidate.immutable();
            if (!center.equals(placed) && matches(level, center, false)) {
                for (Direction side : Direction.Plane.HORIZONTAL) {
                    level.setBlock(center.relative(side), IndustrialMod.CONTROLLER.get().defaultBlockState()
                            .setValue(BlockStateProperties.HORIZONTAL_FACING, side), 3);
                }
                level.setBlock(center.above(), IndustrialMod.CHIMNEY.get().defaultBlockState(), 3);
                refresh(level, center);
                return;
            }
        }
    }

    /** True if this block belongs to a complete, built blast furnace. */
    static boolean isPartOfFurnace(BlockGetter level, BlockPos pos) {
        for (BlockPos c : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
            if (!c.equals(pos) && level.getBlockState(c.above()).is(IndustrialMod.CHIMNEY.get()) && complete(level, c)) {
                return true;
            }
        }
        return false;
    }

    private static boolean complete(BlockGetter level, BlockPos center) {
        for (BlockPos p : BlockPos.betweenClosed(center.offset(-1, -1, -1), center.offset(1, 1, 1))) {
            if (p.equals(center)) {
                continue;
            }
            BlockState state = level.getBlockState(p);
            if (!state.is(IndustrialMod.FIRE_BRICK_BLOCK.get()) && !state.is(IndustrialMod.CHIMNEY.get())
                    && !state.is(IndustrialMod.CONTROLLER.get())) {
                return false;
            }
        }
        return true;
    }

    /** Makes pipes and cables around a furnace reconsider their connections. */
    static void refresh(Level level, BlockPos center) {
        for (BlockPos p : BlockPos.betweenClosed(center.offset(-2, -2, -2), center.offset(2, 2, 2))) {
            BlockState state = level.getBlockState(p);
            if (state.getBlock() instanceof ExhaustPipeBlock || state.getBlock() instanceof CableBlock) {
                BlockState updated = Block.updateFromNeighbourShapes(state, level, p);
                if (updated != state && updated.is(state.getBlock())) {
                    level.setBlock(p, updated, 3);
                }
            }
        }
    }

    static void refreshAround(Level level, BlockPos brick) {
        for (BlockPos c : BlockPos.betweenClosed(brick.offset(-1, -1, -1), brick.offset(1, 1, 1))) {
            if (level.getBlockState(c.above()).is(IndustrialMod.CHIMNEY.get())) {
                refresh(level, c.immutable());
            }
        }
    }

    public static boolean matches(Level level, BlockPos center, boolean formed) {
        if (!level.isLoaded(center) || !level.getBlockState(center).isAir()) {
            return false;
        }
        for (int x = -1; x <= 1; x++) {
            for (int y = -1; y <= 1; y++) {
                for (int z = -1; z <= 1; z++) {
                    if (x == 0 && y == 0 && z == 0) {
                        continue;
                    }
                    BlockState state = level.getBlockState(center.offset(x, y, z));
                    boolean ok;
                    if (formed && x == 0 && z == 0 && y == 1) {
                        ok = state.is(IndustrialMod.CHIMNEY.get());
                    } else if (formed && y == 0 && Math.abs(x) + Math.abs(z) == 1) {
                        ok = state.is(IndustrialMod.CONTROLLER.get());
                    } else {
                        ok = state.is(IndustrialMod.FIRE_BRICK_BLOCK.get());
                    }
                    if (!ok) {
                        return false;
                    }
                }
            }
        }
        return true;
    }
}
