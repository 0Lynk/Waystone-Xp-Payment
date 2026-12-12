package com.olynk.waystonexppayment.payment;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import com.olynk.waystonexppayment.fluid.XpRate;

/**
 * Who pays what, in order: every tank in the list first, then the player.
 *
 * <p>WHY a chain instead of the two-source arithmetic {@link PoolQuote} does: a teleport can be covered by two
 * tanks that each hold less than the fare, and the source tank has to be tried before the destination one. Adding
 * the pools up first would be wrong whenever the two tanks hold different fluids, because a bucket of one is worth
 * a different number of XPs than a bucket of the other; each leg therefore converts only its own share with the rate
 * of the fluid that leg drains.
 *
 * <p>Pure and player-free on purpose: the charging code touches block entities, the ledger and player experience,
 * none of which a unit test can reach. The arithmetic is the part that can be wrong silently, so it lives here.
 */
public record PaymentChain(int costXp, List<Leg> legs, int xpFromPlayer, int missingXp) {

    /** One tank's share of the bill: what it held, how much of it is charged, and how much fluid that is. */
    public record Leg(String label, XpRate rate, int poolXp, int xp, int mb) {
    }

    /** One candidate tank whose contents were already converted to XPs at its own fluid's rate. */
    public record Source(String label, XpRate rate, int poolXp) {
    }

    public PaymentChain {
        legs = List.copyOf(legs);
    }

    /**
     * Charges the sources in order and the player last.
     *
     * <p>An unaffordable plan still lists the legs it could pay: the caller uses them to answer "why is this grey"
     * without a second computation, and {@link #consume} must never run on such a plan.
     */
    public static PaymentChain plan(int costXp, List<Source> sources, int playerXp) {
        int remaining = Math.max(0, costXp);
        List<Leg> legs = new ArrayList<>();
        for (Source source : sources) {
            if (remaining <= 0) {
                break;
            }
            if (source.rate() == null || source.poolXp() <= 0) {
                continue;
            }
            int take = Math.min(remaining, source.poolXp());
            legs.add(new Leg(source.label(), source.rate(), source.poolXp(), take, source.rate().mbForXp(take)));
            remaining -= take;
        }
        int fromPlayer = Math.min(remaining, Math.max(0, playerXp));
        return new PaymentChain(Math.max(0, costXp), legs, fromPlayer, remaining - fromPlayer);
    }

    public boolean affordable() {
        return missingXp == 0;
    }

    public int xpFromTanks() {
        int total = 0;
        for (Leg leg : legs) {
            total += leg.xp();
        }
        return total;
    }

    /** The share charged to one tank, or null when that tank is not part of this plan. */
    @Nullable
    public Leg legOf(String label) {
        for (Leg leg : legs) {
            if (leg.label().equals(label)) {
                return leg;
            }
        }
        return null;
    }
}
