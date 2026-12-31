package com.olynk.waystonexppayment.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.olynk.waystonexppayment.WaystoneXpPaymentMod;
import com.olynk.waystonexppayment.client.LegacyClientPayments;

import net.blay09.mods.waystones.api.IWaystone;
import net.blay09.mods.waystones.client.gui.widget.WaystoneButton;
import net.blay09.mods.waystones.core.PlayerWaystoneManager;
import net.blay09.mods.waystones.menu.WaystoneSelectionMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Player;

/**
 * Waystones 14 greys a selection button whenever the player's levels cannot cover the price. This hook re-evaluates
 * that decision at render time with the fluid tanks of both ends included, so the button is clickable exactly when
 * the server's Pre handler will accept the tank payment.
 *
 * <p>WHY the SRG method name {@code m_87963_}: Waystones' published jar is remapped to SRG names, and it is the
 * class file on the compile and runtime classpath, so the production name is the one that exists there.
 */
// remap=false: WaystoneButton fields are mod members absent from the SRG map; m_87963_ is already SRG.
@Mixin(value = WaystoneButton.class, remap = false)
public abstract class LegacyWaystoneButtonClientMixin {

    @Shadow
    @Final
    private int xpLevelCost;

    @Shadow
    @Final
    private IWaystone waystone;

    @Inject(method = "m_87963_", at = @At("HEAD"))
    private void xpp$applyPaymentState(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTicks,
                                       CallbackInfo callback) {
        Minecraft minecraft = Minecraft.getInstance();
        Player player = minecraft.player;
        if (player == null || xpLevelCost <= 0) {
            return;
        }
        // Only the level gate is ours to reopen; a player who can already pay in levels keeps vanilla's state.
        if (player.experienceLevel >= xpLevelCost || player.getAbilities().instabuild) {
            return;
        }
        IWaystone source = null;
        if (minecraft.screen instanceof AbstractContainerScreen<?> screen
                && screen.getMenu() instanceof WaystoneSelectionMenu menu) {
            source = menu.getWaystoneFrom();
        }
        if (source != null && source.getWaystoneUid().equals(waystone.getWaystoneUid())) {
            // The entry for the waystone the player stands on is not a trip; Waystones greys it itself.
            return;
        }
        if (!PlayerWaystoneManager.mayTeleportToWaystone(player, waystone)) {
            // Cooldowns, warp mode rules and every other restriction stay in charge of the button state.
            return;
        }
        AbstractWidget widget = (AbstractWidget) (Object) this;
        boolean affordable = LegacyClientPayments.canAfford(player, source, waystone, xpLevelCost);
        if (widget.active == affordable) {
            return;
        }
        widget.active = affordable;
        // Logged because "the button is grey" can mean either "our hook never ran" or "the tank cannot pay".
        WaystoneXpPaymentMod.LOGGER.info("[client] {} this entry: {}",
                affordable ? "payment unlocks" : "payment cannot cover",
                LegacyClientPayments.describe(player, source, waystone, xpLevelCost));
    }
}
