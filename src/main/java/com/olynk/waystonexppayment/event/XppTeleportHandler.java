package com.olynk.waystonexppayment.event;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

import com.olynk.waystonexppayment.WaystoneXpPaymentMod;
import com.olynk.waystonexppayment.auth.TeamResolvers;
import com.olynk.waystonexppayment.block.entity.XpPaymentTankBlockEntity;
import com.olynk.waystonexppayment.config.XppSettings;
import com.olynk.waystonexppayment.data.TankLedger;
import com.olynk.waystonexppayment.fluid.FluidRates;
import com.olynk.waystonexppayment.fluid.XpRate;
import com.olynk.waystonexppayment.net.TankPaymentAccess;
import com.olynk.waystonexppayment.payment.TankPlacement;
//? if legacy {
import com.olynk.waystonexppayment.payment.LegacyTeleportPayments;

import net.blay09.mods.waystones.api.IWaystone;
import net.blay09.mods.waystones.api.IWaystoneTeleportContext;
import net.blay09.mods.waystones.api.WaystoneTeleportEvent;
//?} else {
/*import com.olynk.waystonexppayment.payment.FluidPaymentRequirement;
import com.olynk.waystonexppayment.payment.XpRequirementScanner;

import net.blay09.mods.waystones.api.Waystone;
import net.blay09.mods.waystones.api.WaystoneTeleportContext;
import net.blay09.mods.waystones.api.event.WaystoneTeleportEvent;
import net.blay09.mods.waystones.api.requirement.WarpRequirement;
*///?}
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * Replaces the XP part of a teleport's cost when either end of the trip has a payment tank directly below it: the
 * source waystone's tank first, then the destination waystone's.
 *
 * <p>The paying tank is looked up in the loaded world when its chunk is here, and otherwise in
 * {@link TankLedger}, which every tank writes on every change. That is what lets a destination in a chunk nobody
 * has visited pay: no chunk is loaded to find it, and no chunk has to be loaded to charge it, so the click never
 * turns into terrain generation - nor into a requirement that "does not apply" because its tank could not be read.
 *
 * <p>Timing differs by Waystones line: on the modern line the Pre event carries the requirement tree and the real
 * XP-point cost is swapped for a fluid payment there; on 1.20.1 (Waystones 14) the cost is an experience-level price
 * on the event, so {@link LegacyTeleportPayments} quotes it at Pre and charges the recorded plan at Post.
 */
public final class XppTeleportHandler {

    private XppTeleportHandler() {
    }

//? if legacy {
    public static void onTeleportPre(WaystoneTeleportEvent.Pre event) {
        IWaystoneTeleportContext context = event.getContext();
        if (!(context.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (XppSettings.current().skipPaymentInCreative() && player.getAbilities().instabuild) {
            return;
        }
        int levels = event.getXpCost();
        if (levels <= 0) {
            return;
        }
        int cost = LegacyTeleportPayments.pointsForLevels(levels, player.experienceLevel);
        if (cost <= 0) {
            return;
        }

        // The tanks can hang under either end of the trip: below the waystone the player travels from, or below the
        // destination waystone. Both may pay, in that order, and the player's own XP covers whatever is left.
        List<LegacyTeleportPayments.Payer> payers = new ArrayList<>(2);
        Payer source = payerAt(context.getFromWaystone(), player, "source");
        if (source != null) {
            payers.add(new LegacyTeleportPayments.Payer(source.level(), source.pos(), source.kind()));
            WaystoneXpPaymentMod.LOGGER.info("Source tank at {}: {} (cost {} XP, pool {} XP)",
                    source.pos().toShortString(), source.contents(), cost, source.poolXp());
        }
        if (XppSettings.current().remoteDestinationPayments()) {
            Payer destination = payerAt(context.getTargetWaystone(), player, "destination");
            if (destination != null) {
                payers.add(new LegacyTeleportPayments.Payer(destination.level(), destination.pos(),
                        destination.kind()));
                WaystoneXpPaymentMod.LOGGER.info("Destination tank at {}: {} (cost {} XP, pool {} XP)",
                        destination.pos().toShortString(), destination.contents(), cost, destination.poolXp());
            }
        }
        if (payers.isEmpty()) {
            return;
        }
        if (!LegacyTeleportPayments.prepare(player, context, payers, cost)) {
            // Leaving the level price in place lets Waystones refuse the trip with its own NotEnoughXp result.
            return;
        }
        event.setXpCost(0);
    }

    /**
     * Whether the destination tank alone could cover the inventory button's level price for this player.
     *
     * <p>WHY only the destination: the inventory button has no source waystone, and the server-side check in
     * {@code PlayerWaystoneManager#canUseInventoryButton} runs before Pre, so it has to answer the same question the
     * Pre handler will ask a moment later. The remote-destination config gates it exactly as it gates Pre.
     */
    public static boolean canAfford(ServerPlayer player, @Nullable IWaystone target, int xpLevelCost) {
        if (target == null || !XppSettings.current().remoteDestinationPayments()) {
            return false;
        }
        if (XppSettings.current().skipPaymentInCreative() && player.getAbilities().instabuild) {
            return true;
        }
        Payer destination = payerAt(target, player, "destination");
        if (destination == null) {
            return false;
        }
        int cost = LegacyTeleportPayments.pointsForLevels(xpLevelCost, player.experienceLevel);
        if (cost <= 0) {
            return true;
        }
        return LegacyTeleportPayments.canAfford(player,
                List.of(new LegacyTeleportPayments.Payer(destination.level(), destination.pos(), destination.kind())),
                cost);
    }

    public static void onTeleportPost(WaystoneTeleportEvent.Post event) {
        IWaystoneTeleportContext context = event.getContext();
        if (!(context.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (event.getTeleportedEntities().isEmpty()) {
            LegacyTeleportPayments.forget(player.getUUID());
            return;
        }
        LegacyTeleportPayments.settle(player, context);
    }
//?} else {
    /*public static void onTeleportPre(WaystoneTeleportEvent.Pre event) {
        WaystoneTeleportContext context = event.getContext();
        if (!(context.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (XppSettings.current().skipPaymentInCreative() && player.getAbilities().instabuild) {
            return;
        }

        WarpRequirement current = context.getRequirements();
        int cost = XpRequirementScanner.xpCost(current);
        if (cost <= 0) {
            return;
        }
        if (XpRequirementScanner.hasLevelRequirement(current)) {
            WaystoneXpPaymentMod.LOGGER.debug(
                    "XP level requirements are not covered by the fluid tank; the player still pays those");
        }

        // The tanks can hang under either end of the trip: below the waystone the player travels from, or below the
        // destination waystone. Both may pay, in that order, and the player's own XP covers whatever is left - so
        // two half-full tanks still let the trip through instead of each being judged on its own.
        List<FluidPaymentRequirement.Payer> payers = new ArrayList<>(2);
        Payer source = payerAt(context.getFromWaystone().orElse(null), player, "source");
        if (source != null) {
            payers.add(new FluidPaymentRequirement.Payer(source.level(), source.pos(), source.kind()));
            WaystoneXpPaymentMod.LOGGER.info("Source tank at {}: {} (cost {} XP, pool {} XP)",
                    source.pos().toShortString(), source.contents(), cost, source.poolXp());
        }
        if (XppSettings.current().remoteDestinationPayments()) {
            Payer destination = payerAt(context.getTargetWaystone(), player, "destination");
            if (destination != null) {
                payers.add(new FluidPaymentRequirement.Payer(destination.level(), destination.pos(),
                        destination.kind()));
                WaystoneXpPaymentMod.LOGGER.info("Destination tank at {}: {} (cost {} XP, pool {} XP)",
                        destination.pos().toShortString(), destination.contents(), cost, destination.poolXp());
            }
        }
        if (payers.isEmpty()) {
            return;
        }

        WarpRequirement residual = XpRequirementScanner.withoutXpCost(current);
        event.setRequirements(new FluidPaymentRequirement(residual, payers, cost));
    }
*///?}

    /** The paying tank below a waystone, or {@code null} when there is none the player may use. */
//? if legacy {
    @Nullable
    private static Payer payerAt(@Nullable IWaystone waystone, ServerPlayer player, String kind) {
//?} else {
    /*@Nullable
    private static Payer payerAt(@Nullable Waystone waystone, ServerPlayer player, String kind) {
*///?}
        if (waystone == null) {
            return null;
        }
        ServerLevel level = waystone.getDimension().equals(player.serverLevel().dimension())
                ? player.serverLevel()
                : player.server.getLevel(waystone.getDimension());
        if (level == null) {
            return null;
        }
        List<BlockPos> candidates = TankPlacement.candidateTankPositions(level, waystone.getPos());
        if (level.isLoaded(waystone.getPos())) {
            return payerInWorld(kind, level, candidates, player);
        }
        return payerInLedger(kind, level, candidates, player);
    }

    /**
     * The loaded world's answer, which is the truth for a chunk that is here.
     *
     * <p>The ledger's row is deleted when the slot holds no tank: a row left behind by a tank that was removed
     * while nobody looked must not go on paying trips. A tank that is merely empty is not a leftover, and keeps
     * its row - an empty tank is a state the player can see.
     */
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
            TankLedger ledger = TankLedger.get(player.server);
            for (BlockPos candidate : candidates) {
                ledger.forget(level.dimension().location(), candidate);
            }
        }
        return null;
    }

    /** What the ledger recorded the last time a tank in one of these slots changed, for a chunk that is not here. */
    @Nullable
    private static Payer payerInLedger(String kind, ServerLevel level, List<BlockPos> candidates,
                                       ServerPlayer player) {
        TankLedger ledger = TankLedger.get(player.server);
        for (BlockPos candidate : candidates) {
            TankLedger.Row row = ledger.get(level.dimension().location(), candidate);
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

    /**
     * A tank below one XP's worth of mB rounds to zero, and deserves a line rather than silently losing the turn
     * to the other end: the amount and what one XP needs are the only way to tell "nearly empty" from "unlisted".
     */
    private static void logWorthless(String kind, BlockPos pos, int amountMb, String contents, @Nullable XpRate rate) {
        WaystoneXpPaymentMod.LOGGER.warn("The {} tank at {} holds {} ({} mB), which is worth less than 1 XP "
                + "(one XP needs {} mB); it cannot pay this trip", kind, pos.toShortString(), contents, amountMb,
                rate == null ? 0 : rate.mbForXp(1));
    }

    private record Payer(String kind, ServerLevel level, BlockPos pos, int poolXp, String contents) {
    }
}
