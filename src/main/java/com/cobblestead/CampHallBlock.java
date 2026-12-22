package com.cobblestead;

import com.cobblestead.CampData.Camp;
import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The camp's heart. All its state lives in {@link CampData}, so the block needs no block entity. */
public final class CampHallBlock extends HorizontalDirectionalBlock {
    private static final MapCodec<CampHallBlock> CODEC = simpleCodec(CampHallBlock::new);
    private static final VoxelShape SHAPE = Shapes.or(Block.box(3, 0, 3, 13, 3, 13), Block.box(5.5, 3, 5.5, 10.5, 10, 10.5),
        Block.box(3, 10, 3, 13, 13, 13), Block.box(3, 13, 3, 13, 24, 13));

    public CampHallBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    /** One hall per team: refuses the block, and says where the first one is. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        if (context.getPlayer() instanceof ServerPlayer player) {
            Camp other = Camps.withHall(player);
            if (other != null) {
                player.sendSystemMessage(Component.translatable("cobblestead.one_hall", other.hall.toShortString(), other.dimension.location().toString())
                    .withStyle(ChatFormatting.RED));
                // The client already took the item out of the player's hand: show it again.
                player.containerMenu.sendAllDataToRemote();
                return null;
            }
        }
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public void setPlacedBy(Level world, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        if (placer instanceof ServerPlayer player) {
            Camp camp = Camps.settle(player, pos);
            player.sendSystemMessage(Component.translatable("cobblestead.settled", camp.level, CobblesteadConfig.radius()).withStyle(ChatFormatting.GREEN));
        }
    }

    @Override
    protected void onRemove(BlockState state, Level world, BlockPos pos, BlockState newState, boolean moved) {
        if (!newState.is(this) && world instanceof ServerLevel level) {
            Camp camp = CampData.get(level.getServer()).withHallAt(level, pos);
            if (camp != null) Camps.pickedUp(level.getServer(), camp);
        }
        super.onRemove(state, world, pos, newState, moved);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level world, BlockPos pos, Player user, InteractionHand hand, BlockHitResult hit) {
        // Anything that isn't a delivery falls through to useWithoutItem, which opens the screen.
        if (hand != InteractionHand.MAIN_HAND || !(user instanceof ServerPlayer player)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        Camp camp = campFor(player, pos);
        if (camp == null || !Camps.canManage(player, camp)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        Component name = stack.getHoverName();
        int taken = Camps.deliver(player.server, camp, stack);
        if (taken > 0) {
            world.playSound(null, pos, SoundEvents.BARREL_CLOSE, SoundSource.BLOCKS, 0.8f, 1.2f);
            player.sendSystemMessage(Component.translatable("cobblestead.delivered", taken, name).withStyle(ChatFormatting.GREEN));
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level world, BlockPos pos, Player user, BlockHitResult hit) {
        if (user instanceof ServerPlayer player) {
            Camp camp = campFor(player, pos);
            if (camp == null || !Camps.canManage(player, camp)) {
                player.sendSystemMessage(Component.translatable("cobblestead.not_yours").withStyle(ChatFormatting.RED));
            } else {
                Camps.visit(player, camp);
            }
        }
        return InteractionResult.sidedSuccess(world.isClientSide);
    }

    /** A hall nobody placed (command, structure) goes to the first player without one who uses it. */
    private static Camp campFor(ServerPlayer player, BlockPos pos) {
        Camps.of(player); // brings a solo camp into the player's new party
        Camp camp = CampData.get(player.server).withHallAt(player.level(), pos);
        if (camp != null) return camp;
        return Camps.withHall(player) == null ? Camps.settle(player, pos) : null;
    }
}
