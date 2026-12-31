package com.olynk.waystonexppayment.block;

import com.olynk.waystonexppayment.auth.TeamResolvers;
import com.olynk.waystonexppayment.block.entity.XpPaymentTankBlockEntity;
import com.olynk.waystonexppayment.config.XppSettings;
import com.olynk.waystonexppayment.data.TankLedger;
import com.olynk.waystonexppayment.menu.XpPaymentTankMenu;
import com.olynk.waystonexppayment.net.XppStatePayload;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
//? if !legacy && <1.21.11 {
import net.minecraft.world.ItemInteractionResult;
//?}
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.core.Direction;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
//? if legacy {
import net.minecraftforge.fluids.FluidUtil;
//?} else {
/*import com.mojang.serialization.MapCodec;
import net.neoforged.neoforge.fluids.FluidUtil;
*///?}

/**
 * The payment tank block. Stores the shared experience-fluid pool that pays for Waystones teleports of the
 * teleport source directly above it.
 */
public class XpPaymentTankBlock extends BaseEntityBlock {

//? if !legacy {
    public static final MapCodec<XpPaymentTankBlock> CODEC = simpleCodec(XpPaymentTankBlock::new);
//?}

    public XpPaymentTankBlock(Properties properties) {
        super(properties);
    }

    /**
     * Drops this slot's ledger row when the block itself goes away.
     *
     * <p>Not in {@code BlockEntity#setRemoved}: that also runs when a chunk unloads, and erasing the row then
     * would defeat the whole ledger - the point is to keep knowing about a pool whose chunk is not resident. A
     * slot whose tank is gone but whose row lingers would quote a payment the server cannot collect, which is the
     * one direction of error this feature must not produce.
     */
//? if <1.21.11 {
    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel serverLevel) {
            TankLedger.get(serverLevel.getServer()).forget(level.dimension().location(), pos);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
//?} else {
    /*@Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos,
            boolean movedByPiston) {
        // Called only when the block at pos actually changed to a different block.
        TankLedger.get(level.getServer()).forget(level.dimension().location(), pos);
    }
*///?}

//? if !legacy {
    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }
//?}

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new XpPaymentTankBlockEntity(pos, state);
    }

    /**
     * Lets a tank of glowing fluid light the room, the way Ender IO's tanks do.
     *
     * <p>The light has to come from the block rather than from the renderer: the renderer only makes the surface
     * itself bright, while the light engine has to know before anything is drawn.
     */
    @Override
    public int getLightEmission(BlockState state, BlockGetter level, BlockPos pos) {
        if (level instanceof Level checked && !checked.isLoaded(pos)) {
            return 0;
        }
        //? if legacy {
        return level.getBlockEntity(pos) instanceof XpPaymentTankBlockEntity tank
                ? tank.getTank().getFluid().getFluid().getFluidType().getLightLevel(tank.getTank().getFluid())
                : 0;
        //?} else {
        return level.getBlockEntity(pos) instanceof XpPaymentTankBlockEntity tank
                ? tank.getTank().getFluid().getFluidType().getLightLevel()
                : 0;
        //?}
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide()) {
            return;
        }
        // The placing player becomes the owner; without a player (a dispenser, /setblock) the tank stays
        // unclaimed until somebody edits it through the screen.
        if (placer instanceof ServerPlayer player
                && level.getBlockEntity(pos) instanceof XpPaymentTankBlockEntity tank) {
            tank.setOwner(player.getUUID(), player.getGameProfile().getName());
            // WHY the owner is listed as well: canEdit() special-cases ownership but AccessList.allows() does not, so
            // a tank whose owner is not on the list refuses to pay for that owner - the player who just placed it
            // sees a grey teleport button on his own tank and has to find "+ add yourself" first. Only a whitelist
            // needs the entry; in blacklist mode the same entry would be the one thing that denies him.
            if (tank.access().isWhitelist()) {
                tank.access().addPlayer(player.getUUID());
            }
        }
    }

//? if legacy {
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
                                 BlockHitResult hitResult) {
        ItemStack stack = player.getItemInHand(hand);
        // A block in hand is placed on top of the tank, never used to open the screen. Vanilla would do that by
        // itself if the model were a plain cube; here the recessed glass frame makes the ray report an inner side
        // face, the cell the game wants to place into lands in the solid rim and the click falls through to the
        // screen. This mod needs a waystone directly above the tank, so placement is routed explicitly.
        if (stack.getItem() instanceof BlockItem blockItem) {
            InteractionResult placed = placeAbove(blockItem, pos, player, hand, hitResult);
            if (placed != InteractionResult.PASS) {
                return placed;
            }
        }
        // Lets buckets, and any modded fluid container, fill or drain the tank through the standard capability.
        if (XppSettings.current().allowBucketInteraction()
                && level.getBlockEntity(pos) instanceof XpPaymentTankBlockEntity tank
                && FluidUtil.interactWithFluidHandler(player, hand, tank.getFluidHandler(hitResult.getDirection()))) {
            return InteractionResult.SUCCESS;
        }
        // WHY sneaking closes the screen off: sneaking is how a player says "do not open that", and it is also the
        // gesture used while plumbing a tank or placing a waystone on top of it. The screen is the only thing this
        // block opens on a bare right click, so swallowing the click here is enough - the item path above still
        // fills and drains through a bucket, and a block in hand still lands on the top face.
        if (player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (player instanceof ServerPlayer serverPlayer
                && level.getBlockEntity(pos) instanceof XpPaymentTankBlockEntity tank) {
            // The open-screen packet carries no extra data: the position travels with the state payload below,
            // which is also what makes the screen work after a server-side /reload without re-opening.
            serverPlayer.openMenu(new SimpleMenuProvider(
                    (windowId, inventory, p) -> new XpPaymentTankMenu(windowId, inventory),
                    Component.translatable("block.waystone_xp_payment.xp_payment_tank")));
            XppStatePayload.sendTo(serverPlayer, pos, tank, TeamResolvers.get().teamsOf(serverPlayer));
        }
        return InteractionResult.SUCCESS;
    }

    /**
     * Places the held block straight above the tank, as if the player had clicked the top face, and returns
     * {@code PASS} when that is not possible so the caller can carry on.
     *
     * <p>The click face is rewritten to {@link Direction#UP} instead of being obeyed: the recessed model means the
     * real hit is almost never the face the player aimed at. Placement still runs through {@link BlockItem#place},
     * so survival item consumption, block-specific placement rules and neighbour updates all behave normally.
     */
    private static InteractionResult placeAbove(BlockItem blockItem, BlockPos pos, Player player,
                                                InteractionHand hand, BlockHitResult hitResult) {
        BlockPos above = pos.above();
        Level level = player.level();
        if (!level.getBlockState(above).canBeReplaced()) {
            return InteractionResult.PASS;
        }
        BlockHitResult topFace = new BlockHitResult(hitResult.getLocation(), Direction.UP, pos, hitResult.isInside());
        BlockPlaceContext context = new BlockPlaceContext(new UseOnContext(player, hand, topFace));
        return blockItem.place(context).consumesAction()
                ? InteractionResult.sidedSuccess(level.isClientSide())
                : InteractionResult.PASS;
    }
//?} else {
    /*@Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hitResult) {
        // A block in hand is placed on top of the tank, never used to open the screen. Vanilla would do that by
        // itself if the model were a plain cube; here the recessed glass frame makes the ray report an inner side
        // face, the cell the game wants to place into lands in the solid rim and the click falls through to the
        // screen. This mod needs a waystone directly above the tank, so placement is routed explicitly. An empty
        // hand (or a non-block item, buckets included) still opens the screen as before.
        if (stack.getItem() instanceof BlockItem blockItem) {
            ItemInteractionResult placed = placeAbove(blockItem, pos, player, hand, hitResult);
            if (placed != ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION) {
                return placed;
            }
        }
        if (!XppSettings.current().allowBucketInteraction()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (!(blockEntity instanceof XpPaymentTankBlockEntity tank)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level.isClientSide()) {
            return ItemInteractionResult.SUCCESS;
        }
        // Lets buckets, and any modded fluid container, fill or drain the tank through the standard capability.
        return FluidUtil.interactWithFluidHandler(player, hand, tank.getFluidHandler(hitResult.getDirection()))
                ? ItemInteractionResult.SUCCESS
                : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    // Places the held block straight above the tank, as if the player had clicked the top face, and returns
    // PASS_TO_DEFAULT_BLOCK_INTERACTION when that is not possible so the caller can carry on.
    //
    // The click face is rewritten to Direction.UP instead of being obeyed: the recessed model means the real hit
    // is almost never the face the player aimed at. Placement still runs through BlockItem#place, so survival item
    // consumption, block-specific placement rules and neighbour updates all behave normally.
    // (Line comments rather than a javadoc because block comments do not nest, and Stonecutter wraps this
    // branch in one.)
    private static ItemInteractionResult placeAbove(BlockItem blockItem, BlockPos pos, Player player,
                                                    InteractionHand hand, BlockHitResult hitResult) {
        BlockPos above = pos.above();
        Level level = player.level();
        if (!level.getBlockState(above).canBeReplaced()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        BlockHitResult topFace = new BlockHitResult(hitResult.getLocation(), Direction.UP, pos, hitResult.isInside());
        BlockPlaceContext context = new BlockPlaceContext(new UseOnContext(player, hand, topFace));
        return blockItem.place(context).consumesAction()
                ? ItemInteractionResult.sidedSuccess(level.isClientSide())
                : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hitResult) {
        // WHY sneaking closes the screen off: sneaking is how a player says "do not open that", and it is also the
        // gesture used while plumbing a tank or placing a waystone on top of it. The screen is the only thing this
        // block opens on a bare right click, so swallowing the click here is enough - the item path in useItemOn
        // still fills and drains through a bucket, and a block in hand still lands on the top face.
        if (player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (player instanceof ServerPlayer serverPlayer
                && level.getBlockEntity(pos) instanceof XpPaymentTankBlockEntity tank) {
            // The open-screen packet carries no extra data: the position travels with the state payload below,
            // which is also what makes the screen work after a server-side /reload without re-opening.
            serverPlayer.openMenu(new SimpleMenuProvider(
                    (windowId, inventory, p) -> new XpPaymentTankMenu(windowId, inventory),
                    Component.translatable("block.waystone_xp_payment.xp_payment_tank")));
            XppStatePayload.sendTo(serverPlayer, pos, tank, TeamResolvers.get().teamsOf(serverPlayer));
        }
        return InteractionResult.SUCCESS;
    }
*///?}
}
