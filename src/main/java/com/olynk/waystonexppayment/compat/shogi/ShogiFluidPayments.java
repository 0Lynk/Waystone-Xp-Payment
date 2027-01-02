package com.olynk.waystonexppayment.compat.shogi;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import javax.annotation.Nullable;

import com.olynk.waystonexppayment.WaystoneXpPaymentMod;
import com.olynk.waystonexppayment.auth.TeamResolvers;
import com.olynk.waystonexppayment.block.entity.XpPaymentTankBlockEntity;
import com.olynk.waystonexppayment.config.XppSettings;
import com.olynk.waystonexppayment.data.TankLedger;
import com.olynk.waystonexppayment.fluid.FluidRates;
import com.olynk.waystonexppayment.fluid.XpRate;
import com.olynk.waystonexppayment.net.TankPaymentAccess;
import com.olynk.waystonexppayment.payment.PaymentChain;
import com.olynk.waystonexppayment.payment.TankPlacement;

import net.blay09.mods.shogi.context.ShogiContext;
import net.blay09.mods.waystones.api.Waystone;
import net.blay09.mods.waystones.api.WaystoneTeleportContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * Quotes and settles the tank-plus-player XP payment for a Shogi teleport requirement.
 *
 * <p>The quote is pure reading: it resolves both tanks (source first, destination second), builds the plan and
 * leaves all draining for {@link #charge}. Shogi evaluates the rule once to show requirements and again on the
 * server before teleporting; charging during evaluation would bill a trip that is only being previewed.
 */
public final class ShogiFluidPayments {

    public record Payer(String kind, ServerLevel level, BlockPos pos, int poolXp, String contents) {
    }

    public record Quote(PaymentChain plan, List<Payer> payers) {
    }

    private ShogiFluidPayments() {
    }

    public static Quote quote(ServerPlayer player, ShogiContext context, int costXp) {
        List<Payer> payers = new ArrayList<>(2);
        if (context instanceof WaystoneTeleportContext teleport) {
            Payer source = payerAt(teleport.getFromWaystone().orElse(null), player, "source");
            if (source != null) {
                payers.add(source);
            }
            if (XppSettings.current().remoteDestinationPayments()) {
                Payer destination = payerAt(teleport.getTargetWaystone(), player, "destination");
                if (destination != null) {
                    payers.add(destination);
                }
            }
        }
        List<PaymentChain.Source> sources = new ArrayList<>(payers.size());
        for (Payer payer : payers) {
            PaymentChain.Source source = read(payer);
            if (source != null) {
                sources.add(source);
            }
        }
        return new Quote(PaymentChain.plan(costXp, sources, player.totalExperience), List.copyOf(payers));
    }

    public static void charge(ServerPlayer player, Quote quote) {
        PaymentChain plan = quote.plan();
        int totalDrainedMb = 0;
        int totalPlannedMb = 0;
        int tankXp = 0;
        StringBuilder charged = new StringBuilder();
        for (Payer payer : quote.payers()) {
            PaymentChain.Leg leg = plan.legOf(payer.kind());
            WaystoneXpPaymentMod.LOGGER.info("{} tank at {}: {} (cost {} XP, pool {} XP)", kindLabel(payer.kind()),
                    payer.pos().toShortString(), payer.contents(), plan.costXp(), payer.poolXp());
            int planned = leg == null ? 0 : leg.mb();
            int drained = planned > 0 ? drain(payer, planned) : 0;
            totalPlannedMb += planned;
            totalDrainedMb += drained;
            if (leg != null && drained > 0) {
                // What the tank actually gave, capped at what it promised: a rate that rounds up per mB must not
                // pay more XP than the leg was asked for.
                tankXp += Math.min(leg.xp(), leg.rate().xpOfMb(drained));
                charged.append(payer.kind()).append(' ').append(drained).append('/').append(planned)
                        .append(" mB; ");
            }
        }

        int fromPlayer = Math.min(plan.xpFromPlayer(), Math.max(0, player.totalExperience));
        if (fromPlayer > 0) {
            player.giveExperiencePoints(-fromPlayer);
        }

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
                    player.getGameProfile().name(), fromPlayer, unsettled);
        }
    }

    private static String kindLabel(String kind) {
        return "source".equals(kind) ? "Source" : "Destination";
    }

    @Nullable
    private static Payer payerAt(@Nullable Waystone waystone, ServerPlayer player, String kind) {
        if (waystone == null) {
            return null;
        }
        ServerLevel level = waystone.getDimension().equals(player.level().dimension())
                ? player.level()
                : player.level().getServer().getLevel(waystone.getDimension());
        if (level == null) {
            return null;
        }
        List<BlockPos> candidates = TankPlacement.candidateTankPositions(level, waystone.getPos());
        if (level.isLoaded(waystone.getPos())) {
            return payerInWorld(kind, level, candidates, player);
        }
        return payerInLedger(kind, level, candidates, player);
    }

    @Nullable
    private static Payer payerInWorld(String kind, ServerLevel level, List<BlockPos> candidates,
                                      ServerPlayer player) {
        boolean tankBlockSeen = false;
        for (BlockPos candidate : candidates) {
            if (!(level.getBlockEntity(candidate) instanceof XpPaymentTankBlockEntity tank)) {
                continue;
            }
            tankBlockSeen = true;
            if (tank.getTank().isEmpty() || !tank.access().allows(player, TeamResolvers.get())) {
                continue;
            }
            int poolXp = tank.poolXp();
            if (poolXp <= 0) {
                logWorthless(kind, candidate, tank.getTank().getFluidAmount(),
                        FluidRates.describe(tank.getTank().getFluid()), tank.rate());
                continue;
            }
            // The slot the tank itself reports, not the one that was computed: when the waystone's shape could not
            // be observed the tank can be in either candidate, and the requirement must name the block entity that
            // is actually going to be drained.
            return new Payer(kind, level, tank.getBlockPos(), poolXp,
                    FluidRates.describe(tank.getTank().getFluid()));
        }
        if (!tankBlockSeen) {
            TankLedger ledger = TankLedger.get(level.getServer());
            for (BlockPos candidate : candidates) {
                ledger.forget(level.dimension().identifier(), candidate);
            }
        }
        return null;
    }

    @Nullable
    private static Payer payerInLedger(String kind, ServerLevel level, List<BlockPos> candidates,
                                       ServerPlayer player) {
        TankLedger ledger = TankLedger.get(level.getServer());
        for (BlockPos candidate : candidates) {
            TankLedger.Row row = ledger.get(level.dimension().identifier(), candidate);
            if (row == null || row.amountMb() <= 0) {
                continue;
            }
            if (!TankPaymentAccess.mayPay(row.access(), player)) {
                // Same rule as the loaded path: not authorised to draw from this pool means the player pays
                // normally instead of being blocked.
                continue;
            }
            int poolXp = FluidRates.xpValue(row.fluidId(), row.amountMb());
            if (poolXp <= 0) {
                logWorthless(kind, candidate, row.amountMb(), row.fluidId(),
                        FluidRates.rateForId(row.fluidId()).orElse(null));
                continue;
            }
            return new Payer(kind, level, candidate, poolXp, row.fluidId() + " x" + row.amountMb() + " mB");
        }
        return null;
    }

    @Nullable
    private static XpPaymentTankBlockEntity loadedTank(Payer payer) {
        if (!payer.level().isLoaded(payer.pos())) {
            return null;
        }
        return payer.level().getBlockEntity(payer.pos()) instanceof XpPaymentTankBlockEntity tank ? tank : null;
    }

    @Nullable
    private static PaymentChain.Source read(Payer payer) {
        XpPaymentTankBlockEntity tank = loadedTank(payer);
        if (tank != null) {
            // Publishing first keeps the ledger row from staying stale past a payment.
            tank.publishToLedger();
            XpRate rate = tank.rate();
            int poolXp = tank.poolXp();
            return rate == null ? null : new PaymentChain.Source(payer.kind(), rate, poolXp);
        }
        TankLedger.Row row = TankLedger.get(payer.level().getServer())
                .get(payer.level().dimension().identifier(), payer.pos());
        if (row == null || row.amountMb() <= 0) {
            return null;
        }
        Optional<XpRate> rate = FluidRates.rateForId(row.fluidId());
        if (rate.isEmpty()) {
            // No rate means no charge: a tank of an unregistered fluid is worth nothing, never a default rate.
            return null;
        }
        return new PaymentChain.Source(payer.kind(), rate.get(),
                FluidRates.xpValue(row.fluidId(), row.amountMb()));
    }

    private static int drain(Payer payer, int mb) {
        XpPaymentTankBlockEntity tank = loadedTank(payer);
        if (tank != null) {
            return tank.drainInternal(mb).getAmount();
        }
        return TankLedger.get(payer.level().getServer())
                .drain(payer.level().dimension().identifier(), payer.pos(), mb);
    }

    /**
     * A tank below one XP's worth of mB rounds to zero, and deserves a line rather than silently losing the turn
     * to the other end: the amount and what one XP needs are the only way to tell "nearly empty" from "unlisted".
     */
    private static void logWorthless(String kind, BlockPos pos, int amountMb, String contents, @Nullable XpRate rate) {
        WaystoneXpPaymentMod.LOGGER.warn("The {} tank at {} holds {} ({} mB), which is worth less than 1 XP "
                + "(one XP needs {} mB); it cannot pay this trip", kind, pos.toShortString(), contents, amountMb,
                rate == null ? 0 : rate.mbForXp(1));
    }
}
