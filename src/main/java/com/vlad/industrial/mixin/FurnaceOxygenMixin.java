package com.vlad.industrial.mixin;

import com.vlad.industrial.SmokeSystem;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Vanilla furnaces, smokers and blast furnaces stop without oxygen. */
@Mixin(AbstractFurnaceBlockEntity.class)
public abstract class FurnaceOxygenMixin {
    // Forge 1.21.1 uses Mojmap at runtime (reobf=false), so the target name is used verbatim.
    @Inject(method = "serverTick", at = @At("HEAD"), cancellable = true, remap = false)
    private static void industrial$needsAir(Level level, BlockPos pos, BlockState state,
                                            AbstractFurnaceBlockEntity furnace, CallbackInfo info) {
        if (level instanceof ServerLevel server && SmokeSystem.airless(server, pos)) {
            if (state.getValue(BlockStateProperties.LIT)) {
                server.setBlock(pos, state.setValue(BlockStateProperties.LIT, false), 3);
            }
            info.cancel();
        }
    }
}
