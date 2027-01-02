package com.olynk.waystonexppayment.compat.shogi;

import java.util.List;

import com.olynk.waystonexppayment.WaystoneXpPaymentMod;

import net.blay09.mods.shogi.network.ShogiStreamCodecs;
import net.blay09.mods.waystones.config.WaystonesRules;
import net.blay09.mods.waystones.requirement.RequirementComponentResolvers;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;

/**
 * Registers the fluid payment effect and its network/component representations with Shogi and Waystones.
 *
 * <p>Runs during common setup on both sides because the effect is parsed from the server's rules and its
 * requirement information travels to clients as part of Waystones' requirement list.
 */
public final class ShogiRulesIntegration {

    private ShogiRulesIntegration() {
    }

    public static void initialize() {
        WaystonesRules.scope.registerEffect(FluidPaymentEffect.ID,
                FluidPaymentEffect.mapCodec(WaystonesRules.scope), List.of("xp"));
        ShogiStreamCodecs.register(FluidPaymentInformation.ID, FluidPaymentInformation.class,
                FluidPaymentInformation.STREAM_CODEC);
        RequirementComponentResolvers.register(FluidPaymentInformation.class,
                info -> Component.translatable("gui.waystone_xp_payment.cannot_afford", info.missingXp()));
        WaystoneXpPaymentMod.LOGGER.info("Registered Shogi effect {}", FluidPaymentEffect.ID);
    }

    /** Re-checks the rule file after server start or a datapack/config reload and logs the result. */
    public static void afterReload(MinecraftServer server) {
        ShogiRuleDiagnostics.afterReload(server);
    }
}
