package com.olynk.waystonexppayment.client;

import javax.annotation.Nullable;

import com.olynk.waystonexppayment.fluid.XpRate;

/**
 * What this client currently knows about the tank that would pay for one teleport.
 *
 * <p>Two answers, kept apart on purpose. A reading can be quoted - including a reading of zero, which is what lets
 * the hover line say "the tank covers 0 of 27" while the button stays grey. "Nothing known" is not a permission
 * answer at all: it means no tank is paying here, so the entry falls back to the plain XP rule this requirement
 * replaced.
 *
 * <p>There used to be a third answer, "a question is in flight, so stay closed". It existed only because the client
 * had to ask and could not know when the answer would arrive. The server now pushes changes, so a slot is either
 * known or not, and waiting for a tick would only produce a button that lights up by itself.
 *
 * @param poolXp the XP the paying tank holds, or {@code null} when this client has no reading
 * @param rate the tank's rate, already defaulted: it only converts XP to mB, it never decides affordability
 */
public record TankSnapshot(@Nullable Integer poolXp, XpRate rate) {

    private static final XpRate FALLBACK_RATE = XpRate.ofBucket(1000);

    public static TankSnapshot reading(int poolXp, @Nullable XpRate rate) {
        return new TankSnapshot(poolXp, rate == null ? FALLBACK_RATE : rate);
    }

    public static TankSnapshot unknown() {
        return new TankSnapshot(null, FALLBACK_RATE);
    }

    public boolean hasReading() {
        return poolXp != null;
    }
}
