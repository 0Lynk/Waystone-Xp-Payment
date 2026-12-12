package com.olynk.waystonexppayment.client;

import java.util.List;
import java.util.Optional;

import javax.annotation.Nullable;

import com.olynk.waystonexppayment.block.entity.XpPaymentTankBlockEntity;
import com.olynk.waystonexppayment.client.XppClientRequirements.TankSlot;
import com.olynk.waystonexppayment.config.XppSettings;
import com.olynk.waystonexppayment.fluid.XpRate;
import com.olynk.waystonexppayment.net.XppTankSyncPayload;
import com.olynk.waystonexppayment.payment.PoolQuote;

import net.blay09.mods.waystones.api.requirement.WarpRequirement;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * Client-side preview that answers "can this teleport be paid for", mirroring the server's tank-first,
 * player-second split so the button greys out exactly when the trip is unaffordable.
 *
 * <p>The paying tank is read on every ask rather than frozen when the entry was built, so the button follows a tank
 * that is being drained or filled while the list stays open. Two sources, in this order:
 * <ul>
 *   <li>the block entity, when its chunk is here - the same tank the server will drain, read straight from the
 *       world;</li>
 *   <li>the last push from the server, for a tank whose chunk the client does not have. That copy is
 *       revision-gated on receipt, so it cannot be older than the tank.</li>
 * </ul>
 * With neither, no tank is paying here and the entry falls back to the plain XP rule this requirement replaced:
 * reading "nothing known" as "can pay" would let a click through to be refused, and reading it as "cannot pay"
 * would grey an entry the player can afford out of their own experience.
 *
 * <p>Never consumes anything: the server performs the real payment through its own requirement.
 */
public final class ClientFluidPaymentRequirement implements WarpRequirement {

    private final WarpRequirement delegate;
    private final WarpRequirement residual;
    private final int costXp;
    private final List<TankSlot> candidates;

    /**
     * @param residual the same requirement with the XP point cost removed, so only the other costs are re-checked
     * @param candidates slots below either end of the trip, source first, in the order the server pays
     */
    public ClientFluidPaymentRequirement(WarpRequirement delegate, WarpRequirement residual, int costXp,
                                         List<TankSlot> candidates) {
        this.delegate = delegate;
        this.residual = residual;
        this.costXp = costXp;
        this.candidates = List.copyOf(candidates);
    }

    public WarpRequirement delegate() {
        return delegate;
    }

    @Override
    public boolean canAfford(Player player) {
        // The server charges the source tank first, then the destination tank, then the player, so what matters
        // here is the sum: two half-full tanks must not each be judged on their own and grey a payable trip.
        int pools = totalPoolXp(player);
        boolean tankBlocks = pools + player.totalExperience < costXp;
        if (tankBlocks && !skipsPayment(player)) {
            return false;
        }
        // Everything except the XP cost still has to hold (cooldowns, item costs, ...).
        return residual == null || residual.canAfford(player);
    }

    /**
     * Whether the server will charge this player nothing, which makes the tank's contents irrelevant here.
     *
     * <p>Waystones itself never greys a creative player's entries and the server skips the payment under
     * {@code skipPaymentInCreative}, so blacking the entry out would refuse a teleport that is actually free.
     * Following the config rather than {@code instabuild} alone keeps the two sides in step: a server that turned
     * the skip off still charges, and the worst a stale client preview can do is let one click through to be refused.
     */
    private boolean skipsPayment(Player player) {
        return XppSettings.current().skipPaymentInCreative() && player.getAbilities().instabuild;
    }

    /**
     * Why this entry is grey, in numbers. Called only when the button flips, so a report of "still grey" can tell
     * "the tank is short" from "the player is short".
     */
    public String describeAffordability(Player player) {
        int pools = totalPoolXp(player);
        int held = player.totalExperience;
        int shortfall = Math.max(0, costXp - pools - held);
        return "tanks hold " + pools + " XP, player " + held + " XP, cost " + costXp + " XP"
                + (shortfall == 0 ? "" : ", short " + shortfall + " XP");
    }

    /**
     * What the paying tank holds right now, from the loaded tank when this client has that chunk and from the
     * server's last push when it does not.
     *
     * <p>First slot with a paying tank holding something wins, which is the order the server pays in; an empty tank
     * in the near slot therefore never shadows a full one two blocks down, and its zero is remembered only as the
     * reading of last resort, so the hover line can still quote it.
     */
    private TankSnapshot snapshot(Player player) {
        Level level = player.level();
        Integer emptyPool = null;
        XpRate emptyRate = null;
        for (TankSlot slot : candidates) {
            Optional<XpRate> rate = Optional.empty();
            Integer pool = loadedPool(level, slot);
            if (pool == null) {
                Optional<XppTankSyncPayload.Entry> pushed = XppTankMirror.paying(slot.dimension(), slot.pos());
                if (pushed.isEmpty()) {
                    continue;
                }
                pool = pushed.get().poolXp();
                rate = rateOf(pushed.get());
            } else {
                rate = loadedRate(level, slot);
            }
            if (pool > 0) {
                return TankSnapshot.reading(pool, rate.orElse(null));
            }
            if (emptyPool == null) {
                emptyPool = pool;
                emptyRate = rate.orElse(null);
            }
        }
        return emptyPool == null ? TankSnapshot.unknown() : TankSnapshot.reading(emptyPool, emptyRate);
    }

    /** Every paying tank's XP, summed; the order does not matter because the server only asks whether they cover it. */
    private int totalPoolXp(Player player) {
        Level level = player.level();
        int total = 0;
        for (TankSlot slot : candidates) {
            Integer pool = loadedPool(level, slot);
            if (pool == null) {
                pool = XppTankMirror.paying(slot.dimension(), slot.pos())
                        .map(XppTankSyncPayload.Entry::poolXp).orElse(null);
            }
            if (pool != null && pool > 0) {
                total += pool;
            }
        }
        return total;
    }
    @Nullable
    private static Integer loadedPool(Level level, TankSlot slot) {
        XpPaymentTankBlockEntity tank = loadedTank(level, slot);
        return tank == null ? null : tank.poolXp();
    }

    private static Optional<XpRate> loadedRate(Level level, TankSlot slot) {
        XpPaymentTankBlockEntity tank = loadedTank(level, slot);
        return tank == null ? Optional.empty() : Optional.ofNullable(tank.rate());
    }

    private static Optional<XpRate> rateOf(XppTankSyncPayload.Entry entry) {
        return entry.xpPerBucketMilli() > 0 ? Optional.of(new XpRate(entry.xpPerBucketMilli()))
                : Optional.empty();
    }

    /**
     * The tank in that slot, or {@code null} when its chunk is not here or a different block stands there.
     *
     * <p>Looked up by position every time: a block entity remembered from an earlier frame would answer with the
     * contents it had before its chunk unloaded, which is how a moved tank once locked an entry grey.
     */
    @Nullable
    private static XpPaymentTankBlockEntity loadedTank(Level level, TankSlot slot) {
        if (!level.isLoaded(slot.pos())) {
            return null;
        }
        return level.getBlockEntity(slot.pos()) instanceof XpPaymentTankBlockEntity tank ? tank : null;
    }

    @Override
    public void consume(Player player) {
        // Client-side preview only; the server consumes through its own requirement.
    }

    @Override
    public void rollback(Player player) {
        // See consume().
    }

    @Override
    public void appendHoverText(Player player, List<Component> tooltip) {
        if (delegate != null) {
            delegate.appendHoverText(player, tooltip);
        }
        if (costXp <= 0) {
            return;
        }
        TankSnapshot snapshot = snapshot(player);
        if (!snapshot.hasReading()) {
            // No tank in reach: the delegate already printed the vanilla cost, and claiming a tank would pay for a
            // trip the server charges to the player's own XP.
            return;
        }
        tooltip.add(Component.translatable("gui.waystone_xp_payment.fluid_cost", costXp)
                .withStyle(ChatFormatting.AQUA));
        PoolQuote quote = PoolQuote.of(costXp, snapshot.poolXp(), snapshot.rate(), player.totalExperience);
        // One sentence whatever the numbers are: a line that changes shape between "top up the tank" and "the fare
        // is beyond a full tank" reads like two different features.
        tooltip.add(Component.translatable("gui.waystone_xp_payment.tank_cover", quote.xpFromTank(), costXp)
                .withStyle(quote.affordable() ? ChatFormatting.GRAY : ChatFormatting.RED));
    }

    @Override
    public boolean isEmpty() {
        // Never empty while it is offering to pay: the whole point is that the preview stays enabled.
        return false;
    }
}
