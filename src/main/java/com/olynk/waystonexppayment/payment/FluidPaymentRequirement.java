package com.olynk.waystonexppayment.payment;

//? if !legacy {
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.jetbrains.annotations.Nullable;

import com.olynk.waystonexppayment.WaystoneXpPaymentMod;
import com.olynk.waystonexppayment.block.entity.XpPaymentTankBlockEntity;
import com.olynk.waystonexppayment.data.TankLedger;
import com.olynk.waystonexppayment.fluid.FluidRates;
import com.olynk.waystonexppayment.fluid.XpRate;

import net.blay09.mods.waystones.api.requirement.WarpRequirement;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * Waystones requirement that pays the configured XP cost out of tanks instead of (or before) the player.
 *
 * <p>The payers are an ordered list - the teleport's source tank first, its destination tank second - and each of
 * them is resolved on every call from its level/position: a teleport may be validated on one tick and consumed on
 * another, so holding a BlockEntity reference would risk touching stale state. When a tank's chunk is not loaded,
 * its contents come from {@link TankLedger} instead, which is the same source the handler used to decide that this
 * tank pays at all.
 *
 * <p>{@link #canAfford(Player)} records the {@link PaymentChain} it approved, and {@link #consume(Player)} settles
 * that plan rather than re-deriving one. Waystones offers no way to abort a teleport once {@code consume} starts -
 * throwing crashes the server, {@code rollback} is never called, and the only cancellation hook runs before the
 * affordability check - so the only moment at which "cannot pay, do nothing" is still possible is the affordability
 * check itself. That is why an unaffordable plan is never recorded and never charged.
 */
public final class FluidPaymentRequirement implements WarpRequirement {

    private final WarpRequirement residual;
    private final List<Payer> payers;
    private final int costXp;

    @Nullable
    private PaymentChain agreed;
    /** What each payer actually gave back, index-aligned with {@link #payers}, so a rollback pours the same
     *  fluid in. */
    private final List<FluidStack> paidFluid = new ArrayList<>();
    private final List<Integer> paidMb = new ArrayList<>();
    private int paidPlayerXp;
    private boolean consumed;

    /** One tank that may pay, named so the log line can say which end of the teleport answered. */
    public record Payer(ServerLevel level, BlockPos pos, String label) {
    }

    public FluidPaymentRequirement(@Nullable WarpRequirement residual, List<Payer> payers, int costXp) {
        this.residual = residual;
        this.payers = List.copyOf(payers);
        this.costXp = Math.max(0, costXp);
    }

    public int costXp() {
        return costXp;
    }

    public List<Payer> payers() {
        return payers;
    }

    @Nullable
    private static XpPaymentTankBlockEntity loadedTank(Payer payer) {
        if (!payer.level().isLoaded(payer.pos())) {
            return null;
        }
        BlockEntity blockEntity = payer.level().getBlockEntity(payer.pos());
        return blockEntity instanceof XpPaymentTankBlockEntity tank ? tank : null;
    }

    /**
     * Reads one payer as an XP pool, or null when it cannot pay at all.
     *
     * <p>WHY the loaded tank wins outright and the row is not consulted while it is loaded: 1.0.1 had a loaded tank
     * publish on every contents change, so the row is then a copy of this very object, and a row left behind by an
     * earlier fluid made the smaller-of-the-two rule bill zero mB for a full tank. The row's one job is to answer for
     * a tank that cannot answer for itself.
     */
    @Nullable
    private static PaymentChain.Source read(Payer payer) {
        XpPaymentTankBlockEntity tank = loadedTank(payer);
        if (tank != null) {
            // Publishing first costs one comparison: TankLedger.publish is a no-op unless contents or access
            // actually changed, so the row cannot stay stale past a payment either.
            tank.publishToLedger();
            XpRate rate = tank.rate();
            int poolXp = tank.poolXp();
            return rate == null ? null : new PaymentChain.Source(payer.label(), rate, poolXp);
        }
        TankLedger.Row row = TankLedger.get(payer.level().getServer())
                .get(payer.level().dimension().location(), payer.pos());
        if (row == null || row.amountMb() <= 0) {
            return null;
        }
        Optional<XpRate> rate = FluidRates.rateForId(row.fluidId());
        if (rate.isEmpty()) {
            // No rate means no charge: a tank of an unregistered fluid is worth nothing, never a default rate.
            return null;
        }
        return new PaymentChain.Source(payer.label(), rate.get(),
                FluidRates.xpValue(row.fluidId(), row.amountMb()));
    }

    private PaymentChain plan(Player player) {
        List<PaymentChain.Source> sources = new ArrayList<>();
        for (Payer payer : payers) {
            PaymentChain.Source source = read(payer);
            if (source != null) {
                sources.add(source);
            }
        }
        return PaymentChain.plan(costXp, sources, player.totalExperience);
    }

    @Override
    public boolean canAfford(Player player) {
        if (residual != null && !residual.canAfford(player)) {
            agreed = null;
            return false;
        }
        PaymentChain plan = plan(player);
        // An unaffordable plan stays unrecorded: consume must not be able to charge a bill the player was refused.
        agreed = plan.affordable() ? plan : null;
        return plan.affordable();
    }

    @Override
    public void consume(Player player) {
        // Never null outside a broken call order, and planning again then is still better than charging nothing.
        PaymentChain plan = agreed != null ? agreed : plan(player);
        agreed = null;

        paidFluid.clear();
        paidMb.clear();
        int totalDrainedMb = 0;
        int totalPlannedMb = 0;
        int tankXp = 0;
        StringBuilder charged = new StringBuilder();
        for (Payer payer : payers) {
            PaymentChain.Leg leg = plan.legOf(payer.label());
            int planned = leg == null ? 0 : leg.mb();
            lastFluid = FluidStack.EMPTY;
            int drained = planned > 0 ? drain(payer, planned) : 0;
            paidFluid.add(lastFluid);
            paidMb.add(drained);
            totalPlannedMb += planned;
            totalDrainedMb += drained;
            if (leg != null && drained > 0) {
                // What the tank actually gave, capped at what it promised: a rate that rounds up per mB must not
                // pay more XP than the leg was asked for.
                tankXp += Math.min(leg.xp(), leg.rate().xpOfMb(drained));
                charged.append(payer.label()).append(' ').append(drained).append('/').append(planned)
                        .append(" mB; ");
            }
        }

        int fromPlayer = Math.min(plan.xpFromPlayer(), Math.max(0, player.totalExperience));
        if (fromPlayer > 0) {
            player.giveExperiencePoints(-fromPlayer);
            paidPlayerXp = fromPlayer;
        }
        consumed = true;

        // WHY every tank payment gets an INFO line: the contents live in two places (a block entity that may not be
        // loaded, and the ledger that outlives it), so a report of "the fluid was not taken" can only be answered by
        // saying which copy answered and how much actually moved. One line per teleport is cheap next to that.
        WaystoneXpPaymentMod.LOGGER.info(
                "Tank payment for a {} XP teleport: planned {} mB, drained {} mB [{}] player paid {} XP",
                plan.costXp(), totalPlannedMb, totalDrainedMb,
                charged.isEmpty() ? "no tank paid" : charged.toString().trim(), fromPlayer);

        int unsettled = Math.max(0, plan.costXp() - tankXp - fromPlayer);
        if (unsettled > 0) {
            // Nothing else can stop the teleport at this point, so the alternative to a loud log is a silent free
            // ride: the player is already at the destination by now.
            WaystoneXpPaymentMod.LOGGER.error("Teleport paid short: tanks gave {} of {} mB, player {} paid {} XP, "
                            + "{} XP went unpaid", totalDrainedMb, totalPlannedMb,
                    player.getGameProfile().getName(), fromPlayer, unsettled);
        }

        if (residual != null) {
            residual.consume(player);
        }
    }

    /** Fluid drained by the most recent {@link #drain} call, so the rollback can pour exactly that back. */
    private FluidStack lastFluid = FluidStack.EMPTY;

    private int drain(Payer payer, int mb) {
        XpPaymentTankBlockEntity tank = loadedTank(payer);
        if (tank != null) {
            lastFluid = tank.drainInternal(mb);
            return lastFluid.getAmount();
        }
        lastFluid = FluidStack.EMPTY;
        return TankLedger.get(payer.level().getServer())
                .drain(payer.level().dimension().location(), payer.pos(), mb);
    }

    @Override
    public void rollback(Player player) {
        if (residual != null) {
            residual.rollback(player);
        }
        if (!consumed) {
            return;
        }
        for (int index = 0; index < payers.size() && index < paidMb.size(); index++) {
            int mb = paidMb.get(index);
            if (mb <= 0) {
                continue;
            }
            Payer payer = payers.get(index);
            XpPaymentTankBlockEntity tank = loadedTank(payer);
            FluidStack fluid = index < paidFluid.size() ? paidFluid.get(index) : FluidStack.EMPTY;
            if (tank != null && !fluid.isEmpty()) {
                tank.fillInternal(fluid.copy());
            } else {
                TankLedger.get(payer.level().getServer())
                        .credit(payer.level().dimension().location(), payer.pos(), mb);
            }
        }
        paidFluid.clear();
        paidMb.clear();
        if (paidPlayerXp > 0) {
            player.giveExperiencePoints(paidPlayerXp);
            paidPlayerXp = 0;
        }
        consumed = false;
    }

    @Override
    public void appendHoverText(Player player, List<Component> tooltip) {
        if (costXp > 0) {
            tooltip.add(Component.translatable("gui.waystone_xp_payment.fluid_cost", costXp)
                    .withStyle(ChatFormatting.AQUA));
            PaymentChain plan = plan(player);
            // Same sentence the client preview prints, so the two paths cannot read as two different features.
            tooltip.add(Component.translatable("gui.waystone_xp_payment.tank_cover", plan.xpFromTanks(), costXp)
                    .withStyle(plan.affordable() ? ChatFormatting.GRAY : ChatFormatting.RED));
        }
        if (residual != null) {
            residual.appendHoverText(player, tooltip);
        }
    }

    @Override
    public boolean isEmpty() {
        return costXp <= 0 && (residual == null || residual.isEmpty());
    }
}
//?}
