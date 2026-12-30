package com.vlad.industrial;

import com.vlad.industrial.stirling.StirlingBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.Vec3;

/**
 * Pipes, cables, exhausts: connect or disconnect the side you click. Power socket: the same.
 * Camouflaged port with sneak: remove the disguise. Stirling engine with sneak: pick it up.
 * Other directional blocks: rotate.
 */
public class WrenchItem extends Item {
    public WrenchItem() {
        super(new Item.Properties().stacksTo(1));
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        Player player = context.getPlayer();
        BlockPos pos = context.getClickedPos();
        BlockState state = context.getLevel().getBlockState(pos);
        if (player == null) {
            return InteractionResult.PASS;
        }
        Block block = state.getBlock();
        boolean handled = block instanceof LinkedBlock || block instanceof ExhaustPipeBlock
                || block instanceof StirlingBlock || block instanceof ElectricPortBlock && player.isShiftKeyDown()
                || rotated(state) != state;
        if (!handled) {
            return InteractionResult.PASS;
        }
        if (!(context.getLevel() instanceof ServerLevel level)) {
            return InteractionResult.SUCCESS;
        }
        if (!level.mayInteract(player, pos) || !player.mayUseItemAt(pos, context.getClickedFace(), stack)) {
            return InteractionResult.FAIL;
        }

        if ((block instanceof CamoExhaustBlock || block instanceof ElectricPortBlock) && player.isShiftKeyDown()) {
            if (level.getBlockEntity(pos) instanceof CamoBlockEntity camo) {
                camo.setMimic(null);
            }
        } else if (block instanceof LinkedBlock || block instanceof ExhaustPipeBlock) {
            toggle(level, pos, clickedSide(context, block instanceof CamoExhaustBlock), player);
        } else if (block instanceof StirlingBlock) {
            if (player.isShiftKeyDown()) {
                level.destroyBlock(StirlingBlock.masterPos(pos, state), !player.isCreative(), player);
            } else if (CutData.isCut(level, pos, context.getClickedFace())) {
                // A cut stored on the engine itself, made by an older version.
                CutData.set(level, pos, context.getClickedFace(), false);
                state.updateNeighbourShapes(level, pos, 3);
                tell(player, "connected");
            } else if (level.getBlockState(pos.relative(context.getClickedFace())).getBlock() instanceof CableBlock) {
                // The cut is kept on the cable, so its arm disappears too.
                toggle(level, pos.relative(context.getClickedFace()), context.getClickedFace().getOpposite(), player);
            } else {
                // Elsewhere on the engine the click opens its screen as usual.
                return InteractionResult.PASS;
            }
        } else {
            level.setBlock(pos, rotated(state), 3);
        }
        level.playSound(null, pos, SoundEvents.ITEM_FRAME_ROTATE_ITEM, SoundSource.BLOCKS, 1.0F, 1.0F);
        return InteractionResult.SUCCESS;
    }

    private static BlockState rotated(BlockState state) {
        if (state.hasProperty(BlockStateProperties.BED_PART) || state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                || state.hasProperty(BlockStateProperties.EXTENDED) && state.getValue(BlockStateProperties.EXTENDED)
                || state.hasProperty(BlockStateProperties.CHEST_TYPE)
                && state.getValue(BlockStateProperties.CHEST_TYPE) != ChestType.SINGLE
                || state.getBlock() instanceof StirlingBlock || state.getBlock() instanceof DeviceBlock || state.is(net.minecraft.world.level.block.Blocks.PISTON_HEAD)) {
            return state;
        }
        if (state.hasProperty(BlockStateProperties.FACING)) {
            return state.cycle(BlockStateProperties.FACING);
        }
        return state.rotate(Rotation.CLOCKWISE_90);
    }

    /** The arm that was hit, or the clicked face if the hit is on the joint. */
    private static Direction clickedSide(UseOnContext context, boolean fullBlock) {
        if (fullBlock) {
            return context.getClickedFace();
        }
        BlockPos pos = context.getClickedPos();
        Vec3 hit = context.getClickLocation().subtract(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        if (Math.max(Math.abs(hit.x), Math.max(Math.abs(hit.y), Math.abs(hit.z))) > 0.33) {
            return Direction.getNearest(hit.x, hit.y, hit.z);
        }
        return context.getClickedFace();
    }

    private static boolean connected(BlockState state, Direction side) {
        if (state.getBlock() instanceof LinkedBlock) {
            return state.getValue(LinkedBlock.LINKS.get(side)) != LinkedBlock.Link.NONE;
        }
        return state.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side));
    }

    private static void toggle(ServerLevel level, BlockPos pos, Direction side, Player player) {
        BlockState state = level.getBlockState(pos);
        BlockPos next = pos.relative(side);
        boolean cut = !CutData.isCut(level, pos, side);
        if (cut && !connected(state, side)) {
            tell(player, "nothing");
            return;
        }
        CutData.set(level, pos, side, cut);
        BlockState other = level.getBlockState(next);
        boolean pipe = other.getBlock() instanceof LinkedBlock || other.getBlock() instanceof ExhaustPipeBlock;
        if (pipe) {
            CutData.set(level, next, side.getOpposite(), cut);
        }
        BlockState updated = state.updateShape(side, other, level, pos, next);
        level.setBlock(pos, updated, 3);
        if (pipe) {
            level.setBlock(next, other.updateShape(side.getOpposite(), updated, level, next, pos), 3);
        }
        tell(player, cut ? "disconnected" : "connected");
    }

    private static void tell(Player player, String key) {
        player.displayClientMessage(Component.translatable("message.industrial.wrench_" + key), true);
    }
}
