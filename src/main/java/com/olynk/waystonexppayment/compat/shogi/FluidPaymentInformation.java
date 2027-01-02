package com.olynk.waystonexppayment.compat.shogi;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

/**
 * Payment preview carried in Shogi requirement lists so the client can render the XP source split
 * without re-running the server-side quote. A non-positive cost means the payment was skipped.
 *
 * @param costXp XP the trip costs in total
 * @param tankXp XP the tanks can cover for this trip
 * @param playerXp XP the player's own balance can cover
 * @param missingXp XP still unpaid when the trip cannot proceed; zero when it can
 */
public record FluidPaymentInformation(int costXp, int tankXp, int playerXp, int missingXp) {

    public static final Identifier ID =
            Identifier.fromNamespaceAndPath("waystone_xp_payment", "fluid_payment_information");

    public static final StreamCodec<RegistryFriendlyByteBuf, FluidPaymentInformation> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, FluidPaymentInformation::costXp,
                    ByteBufCodecs.VAR_INT, FluidPaymentInformation::tankXp,
                    ByteBufCodecs.VAR_INT, FluidPaymentInformation::playerXp,
                    ByteBufCodecs.VAR_INT, FluidPaymentInformation::missingXp,
                    FluidPaymentInformation::new);

    public boolean affordable() {
        return missingXp <= 0;
    }

    public boolean skipped() {
        return costXp <= 0;
    }
}
