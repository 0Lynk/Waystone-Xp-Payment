package com.olynk.waystonexppayment.client;

import com.olynk.waystonexppayment.WaystoneXpPaymentMod;
import com.olynk.waystonexppayment.registry.XppRegistry;

//? if !modern {
import net.blay09.mods.waystones.client.requirement.RequirementClientRegistry;
//?} else {
/*import com.olynk.waystonexppayment.compat.shogi.ShogiClientIntegration;
*///?}
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/** Client-only wiring: the tank screen, its fluid renderer, and the requirement renderer. */
// WHY the renderer exists: without it Waystones' own cost icon shows the vanilla XP count while the tank pays.
//? if <1.21.11 {
@EventBusSubscriber(modid = WaystoneXpPaymentMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
//?} else {
/*@EventBusSubscriber(modid = WaystoneXpPaymentMod.MOD_ID, value = Dist.CLIENT)
*///?}
public final class XppClientEvents {

    private XppClientEvents() {
    }

    @SubscribeEvent
    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(XppRegistry.XP_PAYMENT_TANK_MENU.get(), XpPaymentTankScreen::new);
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        // The block still renders its own model; this only adds the fluid inside it.
        event.registerBlockEntityRenderer(XppRegistry.XP_PAYMENT_TANK_BE.get(), context -> new XpPaymentTankRenderer());
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        // Waystones registers its own renderers from its client setup; adding ours alongside them is enough,
        // because a renderer is looked up per requirement class and never replaced.
        //? if modern {
        ShogiClientIntegration.register();
        //?} else {
        /*
        RequirementClientRegistry.registerRenderer(ClientFluidPaymentRequirement.class,
                new ClientFluidPaymentRenderer());
        *///?}
    }
}
