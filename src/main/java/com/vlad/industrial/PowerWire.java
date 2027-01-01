package com.vlad.industrial;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** Anything that carries power from side to side. */
public interface PowerWire {
    boolean joins(BlockState state, Direction side);
}
