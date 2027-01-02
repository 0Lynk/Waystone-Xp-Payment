package com.olynk.waystonexppayment.compat.shogi;

import net.blay09.mods.waystones.client.requirement.RequirementClientRegistry;

/** Client-only renderer registration for fluid payment requirements. */
public final class ShogiClientIntegration {

    private ShogiClientIntegration() {
    }

    public static void register() {
        RequirementClientRegistry.registerRenderer(FluidPaymentInformation.class, new FluidPaymentRenderer());
    }
}
