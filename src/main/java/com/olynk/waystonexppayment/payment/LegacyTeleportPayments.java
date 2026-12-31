package com.olynk.waystonexppayment.payment;

//? if legacy {
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;

import com.olynk.waystonexppayment.WaystoneXpPaymentMod;
import com.olynk.waystonexppayment.block.entity.XpPaymentTankBlockEntity;
import com.olynk.waystonexppayment.data.TankLedger;
import com.olynk.waystonexppayment.fluid.FluidRates;
import com.olynk.waystonexppayment.fluid.XpRate;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.fluids.FluidStack;

/**
 * 1.20.1 payment path for Waystones 14, whose teleport cost is an experience-level price and whose API has no
 * requirement objects to plug into.
 *
 * <p>WHY two events instead of charging inside the Pre event: the teleport can still be rejected after Pre (warp
 * mode, leash, dimensional rules), and Waystones offers no rollback hook. So Pre only quotes the XP-point price of
 * the level cost, plans the {@link PaymentChain} and stashes it per player; the tank and player are charged from
 * the Post event, which fires only after the entities actually moved. If the trip is refused in between, the next
 * Pre for that player simply overwrites the stale plan.
 */
public final class LegacyTeleportPayments {

    /** One tank that may pay, named so the log line can say which end of the teleport answered. */
    public record Payer(ServerLevel level, BlockPos pos, String label) {
    }

    private record Pending(Object context, List<Payer> payers, PaymentChain plan) {
    }

    private static final Map<UUID, Pending> PENDING = new HashMap<>();

    private LegacyTeleportPayments() {
    }

    /**
     * Converts a price of {@code levels} experience levels into the experience points that many levels are worth,
     * starting from {@code playerLevel}.
     *
     * <p>WHY points and not levels: the tank pool is valued in XP points and a level is worth a different number of
     * points at every level, so the level price Waystones asked for has to be turned into points before the chain
     * can compare it with the tank pool and the player's own total experience.
     */
    public static int pointsForLevels(int levels, int playerLevel) {
        if (levels <= 0) {
            return 0;
        }
        // max(...) guards a player who already has fewer levels than the price: the sum still counts the levels the
        // trip actually asks for, starting from zero.
        int top = Math.max(playerLevel, levels);
        int bottom = top - levels;
        long total = 0;
        for (int level = bottom; level < top; level++) {
            total += xpNeededForNextLevel(level);
            if (total >= Integer.MAX_VALUE) {
                return Integer.MAX_VALUE;
            }
        }
        return (int) total;
    }

    /** Mirrors {@code Player#getXpNeededForNextLevel} on 1.20.1, kept here so the formula is testable without MC. */
    static int xpNeededForNextLevel(int level) {
        if (level >= 30) {
            return 112 + (level - 30) * 9;
        }
        return level >= 15 ? 37 + (level - 15) * 5 : 7 + level * 2;
    }

    /**
     * Plans the trip's XP-point cost and records it when the tanks and the player can cover it.
     *
     * @return true when the plan is affordable and recorded; false leaves the caller's level price untouched
     */
    public static boolean prepare(ServerPlayer player, Object context, List<Payer> payers, int costXp) {
        PaymentChain plan = plan(payers, costXp, player.totalExperience);
        if (!plan.affordable()) {
            // An unaffordable plan must never stay around for a later Post to settle.
            PENDING.remove(player.getUUID());
            return false;
        }
        PENDING.put(player.getUUID(), new Pending(context, List.copyOf(payers), plan));
        return true;
    }

    /**
     * Whether the tanks and the player's own XP could cover a price of {@code costXp} points right now, without
     * recording a plan. Used by the inventory-button check, which runs before the Pre event.
     */
    public static boolean canAfford(ServerPlayer player, List<Payer> payers, int costXp) {
        return plan(payers, costXp, player.totalExperience).affordable();
    }

    /**
     * Settles the plan recorded for this teleport, if the Post event belongs to it.
     *
     * @return true when a recorded plan was found and charged
     */
    public static boolean settle(ServerPlayer player, Object context) {
        Pending pending = PENDING.get(player.getUUID());
        if (pending == null || pending.context() != context) {
            return false;
        }
        PENDING.remove(player.getUUID());
        PaymentChain plan = pending.plan();

        int totalDrainedMb = 0;
        int totalPlannedMb = 0;
        int tankXp = 0;
        StringBuilder charged = new StringBuilder();
        for (Payer payer : pending.payers()) {
            PaymentChain.Leg leg = plan.legOf(payer.label());
            int planned = leg == null ? 0 : leg.mb();
            int drained = planned > 0 ? drain(payer, planned) : 0;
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
            WaystoneXpPaymentMod.LOGGER.error("Teleport paid short: tanks gave {} of {} mB, player {} paid {} XP, "
                    + "{} XP went unpaid", totalDrainedMb, totalPlannedMb,
                    player.getGameProfile().getName(), fromPlayer, unsettled);
        }
        return true;
    }

    /** Drops any plan recorded for this player (logout, or a Post that reported no teleported entities). */
    public static void forget(UUID playerId) {
        PENDING.remove(playerId);
    }

    private static PaymentChain plan(List<Payer> payers, int costXp, int playerXp) {
        List<PaymentChain.Source> sources = new ArrayList<>();
        for (Payer payer : payers) {
            PaymentChain.Source source = read(payer);
            if (source != null) {
                sources.add(source);
            }
        }
        return PaymentChain.plan(Math.max(0, costXp), sources, playerXp);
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
     * <p>Same rule as the modern requirement: a loaded tank wins outright and the row is only consulted for a tank
     * whose chunk is not here.
     */
    @Nullable
    private static PaymentChain.Source read(Payer payer) {
        XpPaymentTankBlockEntity tank = loadedTank(payer);
        if (tank != null) {
            tank.publishToLedger();
            XpRate rate = tank.rate();
            return rate == null ? null : new PaymentChain.Source(payer.label(), rate, tank.poolXp());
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

    private static int drain(Payer payer, int mb) {
        XpPaymentTankBlockEntity tank = loadedTank(payer);
        if (tank != null) {
            FluidStack drained = tank.drainInternal(mb);
            return drained.getAmount();
        }
        return TankLedger.get(payer.level().getServer())
                .drain(payer.level().dimension().location(), payer.pos(), mb);
    }
}
//?}
