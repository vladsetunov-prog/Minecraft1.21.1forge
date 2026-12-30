package com.vlad.industrial;

import net.minecraft.core.BlockPos;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A full block that is part of the exhaust network and can look like another block. */
public class CamoExhaustBlock extends ExhaustPipeBlock implements EntityBlock {
    public CamoExhaustBlock(Properties properties) {
        super(properties, 8, 4);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new CamoBlockEntity(pos, state);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.block();
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        return InteractionResult.PASS;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        return disguise(stack, level, pos, player, hand, hit);
    }

    /** Puts the look of the held block on a port. */
    static ItemInteractionResult disguise(ItemStack stack, Level level, BlockPos pos, Player player,
                                          InteractionHand hand, BlockHitResult hit) {
        if (!(stack.getItem() instanceof BlockItem item)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        BlockState mimic = item.getBlock().getStateForPlacement(new BlockPlaceContext(player, hand, stack, hit));
        if (mimic == null) {
            mimic = item.getBlock().defaultBlockState();
        }
        // Only ordinary solid cubes; the held block is not consumed.
        if (item.getBlock() instanceof EntityBlock || mimic.getRenderShape() != RenderShape.MODEL
                || !mimic.isCollisionShapeFullBlock(level, pos)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof CamoBlockEntity camo) {
            camo.setMimic(mimic);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }
}
