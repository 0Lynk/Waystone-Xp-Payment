package com.olynk.waystonexppayment.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.olynk.waystonexppayment.client.LegacyClientPayments;
import com.olynk.waystonexppayment.event.XppTeleportHandler;

import net.blay09.mods.waystones.api.IWaystone;
import net.blay09.mods.waystones.core.PlayerWaystoneManager;
import net.blay09.mods.waystones.core.WarpMode;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/**
 * Waystones 14 checks the inventory-button level price before it fires the teleport Pre event, on both sides. This
 * hook lets a tank below the target waystone satisfy that check when the addon would pay it, so the inventory button
 * reaches the legacy server payment path instead of being refused with NotEnoughXp first.
 *
 * <p>WHY the server and client branches differ: the server must use the authoritative tank/ledger plan, while the
 * client only needs the same preview the selection button uses.
 */
// remap=false: Waystones mod members have no SRG mappings, and Mixin AP fails closed on them.
@Mixin(value = PlayerWaystoneManager.class, remap = false)
public abstract class LegacyInventoryButtonMixin {

    @Inject(method = "canUseInventoryButton", at = @At("RETURN"), cancellable = true)
    private static void xpp$allowTankPayment(Player player, CallbackInfoReturnable<Boolean> callback) {
        if (callback.getReturnValue()) {
            return;
        }
        if (PlayerWaystoneManager.getInventoryButtonCooldownLeft(player) > 0) {
            return;
        }
        IWaystone waystone = PlayerWaystoneManager.getInventoryButtonWaystone(player);
        if (waystone == null) {
            return;
        }
        int xpLevelCost = PlayerWaystoneManager.predictExperienceLevelCost(player, waystone,
                WarpMode.INVENTORY_BUTTON, null);
        if (xpLevelCost <= 0) {
            return;
        }
        boolean affordable = player instanceof ServerPlayer serverPlayer
                ? XppTeleportHandler.canAfford(serverPlayer, waystone, xpLevelCost)
                : LegacyClientPayments.canAfford(player, null, waystone, xpLevelCost);
        if (affordable) {
            callback.setReturnValue(true);
        }
    }
}
