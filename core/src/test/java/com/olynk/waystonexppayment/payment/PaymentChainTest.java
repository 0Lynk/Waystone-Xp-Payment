package com.olynk.waystonexppayment.payment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.olynk.waystonexppayment.fluid.XpRate;

class PaymentChainTest {

    private static final XpRate FIVE_MB_PER_XP = XpRate.ofBucket(200);
    private static final XpRate HUNDRED_MB_PER_XP = XpRate.ofBucket(10);

    @Test
    void theSourcePaysFirstAndTheDestinationOnlyTopsUp() {
        PaymentChain plan = PaymentChain.plan(27,
                List.of(new PaymentChain.Source("source", FIVE_MB_PER_XP, 100),
                        new PaymentChain.Source("destination", HUNDRED_MB_PER_XP, 100)),
                0);

        assertTrue(plan.affordable());
        assertEquals(List.of(27), plan.legs().stream().map(PaymentChain.Leg::xp).toList());
        assertEquals("source", plan.legs().get(0).label());
        assertEquals(135, plan.legs().get(0).mb());
        assertEquals(0, plan.xpFromPlayer());
    }

    @Test
    void twoHalfFullTanksCoverWhatNeitherCouldAlone() {
        PaymentChain plan = PaymentChain.plan(27,
                List.of(new PaymentChain.Source("source", FIVE_MB_PER_XP, 10),
                        new PaymentChain.Source("destination", HUNDRED_MB_PER_XP, 30)),
                0);

        assertTrue(plan.affordable());
        assertEquals(2, plan.legs().size());
        assertEquals(10, plan.legs().get(0).xp());
        assertEquals(17, plan.legs().get(1).xp());
        // Each leg converts with its own fluid's rate, which is why the pools cannot be summed first.
        assertEquals(1700, plan.legs().get(1).mb());
    }

    @Test
    void thePlayerCoversTheRestAndThePlanIsStillAffordable() {
        PaymentChain plan = PaymentChain.plan(27,
                List.of(new PaymentChain.Source("source", FIVE_MB_PER_XP, 10)), 50);

        assertTrue(plan.affordable());
        assertEquals(17, plan.xpFromPlayer());
        assertEquals(0, plan.missingXp());
    }

    @Test
    void anUnaffordablePlanChargesNothingAndSaysHowMuchIsMissing() {
        PaymentChain plan = PaymentChain.plan(27,
                List.of(new PaymentChain.Source("source", FIVE_MB_PER_XP, 10)), 5);

        assertFalse(plan.affordable());
        assertEquals(12, plan.missingXp());
        assertEquals(5, plan.xpFromPlayer());
        // The legs are still reported: the hover line quotes them, the charging code must not run on this plan.
        assertEquals(10, plan.xpFromTanks());
        assertNull(plan.legOf("destination"));
    }
}
