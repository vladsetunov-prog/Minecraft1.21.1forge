package com.vlad.industrial;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.BaseFireBlock;

/** A working furnace standing on something that burns sometimes throws an ember. */
final class FireHazard {
    private FireHazard() {
    }

    static void tick(ServerLevel level, BlockPos base) {
        BlockPos below = base.below();
        if (!level.getGameRules().getBoolean(GameRules.RULE_DOFIRETICK) || !level.isLoaded(below)
                || !level.getBlockState(below).ignitedByLava() || level.random.nextInt(120) != 0) {
            return;
        }
        level.sendParticles(ParticleTypes.LAVA, base.getX() + 0.5, base.getY() + 0.2, base.getZ() + 0.5,
                6, 0.5, 0.1, 0.5, 0);
        BlockPos target = below.relative(Direction.Plane.HORIZONTAL.getRandomDirection(level.random));
        if (level.isLoaded(target) && level.getBlockState(target).ignitedByLava()) {
            target = target.above();
        }
        if (level.isLoaded(target) && level.getBlockState(target).isAir() && level.random.nextInt(3) == 0) {
            level.setBlockAndUpdate(target, BaseFireBlock.getState(level, target));
        }
    }
}
