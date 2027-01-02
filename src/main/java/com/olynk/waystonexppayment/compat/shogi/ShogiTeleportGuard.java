package com.olynk.waystonexppayment.compat.shogi;

import java.util.List;

import com.olynk.waystonexppayment.WaystoneXpPaymentMod;

import net.blay09.mods.shogi.common.effect.cost.ExperienceLevelCostInformation;
import net.blay09.mods.shogi.common.effect.cost.ExperiencePointsCostInformation;
import net.blay09.mods.waystones.api.WaystoneTeleportContext;
import net.blay09.mods.waystones.api.event.WaystoneTeleportEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;

/**
 * Runtime authority against double charging: a rule that still emits Waystones' native XP cost alongside our
 * fluid payment would charge the player twice. The teleport is cancelled and operators are told which rule is
 * misconfigured; the rule file itself is never rewritten here.
 */
public final class ShogiTeleportGuard {

    private ShogiTeleportGuard() {
    }

    public static void register() {
        WaystoneTeleportEvent.Before.EVENT.register(ShogiTeleportGuard::onTeleportBefore);
    }

    private static void onTeleportBefore(WaystoneTeleportEvent.Before event) {
        WaystoneTeleportContext context = event.getContext();
        if (!(context.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (ShogiRuleDiagnostics.blocksTeleports()) {
            event.setCanceled(true);
            String playerName = player.getGameProfile().name();
            WaystoneXpPaymentMod.LOGGER.error(
                    "Blocked teleport for {}: the opted-in Waystones rule configuration has errors; "
                    + "run /waystonexppayment rules check", playerName);
            notifyOperators(player, Component.translatable(
                    "message.waystone_xp_payment.rules.error_runtime", playerName));
            return;
        }
        var requirements = context.getRequirements();
        requirements.left().ifPresent(list -> checkList(event, player, list));
        requirements.right().ifPresent(list -> checkList(event, player, list));
    }

    private static void checkList(WaystoneTeleportEvent.Before event, ServerPlayer player, List<Object> list) {
        boolean fluidPayment = false;
        boolean nativeXpCost = false;
        for (Object requirement : list) {
            if (requirement instanceof FluidPaymentInformation info && info.costXp() > 0) {
                fluidPayment = true;
            } else if (requirement instanceof ExperiencePointsCostInformation xp && xp.required() > 0) {
                nativeXpCost = true;
            } else if (requirement instanceof ExperienceLevelCostInformation xp && xp.required() > 0) {
                nativeXpCost = true;
            }
        }
        if (!fluidPayment || !nativeXpCost) {
            return;
        }
        event.setCanceled(true);
        String playerName = player.getGameProfile().name();
        WaystoneXpPaymentMod.LOGGER.error(
                "Blocked teleport for {}: the active Waystones rule charges native XP and fluid_payment together; "
                + "replace the default xp_points_cost rules with waystone_xp_payment:fluid_warp_requirements",
                playerName);
        notifyOperators(player, Component.translatable(
                "message.waystone_xp_payment.rules.conflict_runtime", playerName));
    }

    private static void notifyOperators(ServerPlayer player, Component message) {
        for (ServerPlayer online : player.level().getServer().getPlayerList().getPlayers()) {
            if (online.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) {
                online.sendSystemMessage(message);
            }
        }
    }
}
