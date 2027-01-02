package com.olynk.waystonexppayment.compat.shogi;

import java.util.List;

import net.blay09.mods.waystones.client.requirement.RequirementRenderer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
//? if >=1.21.11 {
import net.minecraft.client.renderer.RenderPipelines;
//?}
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

/**
 * Renders the fluid payment requirement with the vanilla enchanting-level icon: bright when the tank and the player
 * can cover the trip, dimmed when they cannot. The tooltip carries the same split the tank screen shows.
 */
public class FluidPaymentRenderer implements RequirementRenderer<FluidPaymentInformation> {

    private static final ResourceLocation ENABLED =
            ResourceLocation.withDefaultNamespace("container/enchanting_table/level_1");
    private static final ResourceLocation DISABLED =
            ResourceLocation.withDefaultNamespace("container/enchanting_table/level_1_disabled");

    @Override
    public void renderWidget(Player player, FluidPaymentInformation requirement, GuiGraphics guiGraphics,
                             int mouseX, int mouseY, float partialTicks, int x, int y) {
        if (requirement.skipped()) {
            return;
        }
        guiGraphics.blitSprite(
                requirement.affordable() ? ENABLED : DISABLED, x, y, 16, 16);
    }

    @Override
    public int getWidth(Player player, FluidPaymentInformation requirement) {
        return requirement.skipped() ? 0 : 16;
    }

    @Override
    public int getOrder() {
        return 0;
    }

    @Override
    public void appendHoverText(Player player, FluidPaymentInformation requirement, List<Component> tooltip) {
        if (!requirement.skipped()) {
            tooltip.add(Component.translatable("gui.waystone_xp_payment.fluid_cost", requirement.costXp())
                    .withStyle(ChatFormatting.AQUA));
            if (requirement.tankXp() > 0) {
                tooltip.add(Component.translatable("gui.waystone_xp_payment.tank_cover",
                        requirement.tankXp(), requirement.costXp())
                        .withStyle(requirement.affordable() ? ChatFormatting.GRAY : ChatFormatting.RED));
            }
        }
        if (!requirement.affordable()) {
            tooltip.add(Component.translatable("gui.waystone_xp_payment.cannot_afford", requirement.missingXp())
                    .withStyle(ChatFormatting.RED));
        }
    }
}
