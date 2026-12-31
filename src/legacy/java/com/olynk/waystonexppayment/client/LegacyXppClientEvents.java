package com.olynk.waystonexppayment.client;

import com.olynk.waystonexppayment.WaystoneXpPaymentMod;
import com.olynk.waystonexppayment.registry.XppRegistry;

import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/** Forge 1.20.1 client-only wiring: the tank screen and its fluid renderer. */
@Mod.EventBusSubscriber(modid = WaystoneXpPaymentMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class LegacyXppClientEvents {

    private LegacyXppClientEvents() {
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        // Vanilla screen registration writes a plain map, so it is marshalled onto the client thread.
        event.enqueueWork(() -> MenuScreens.register(XppRegistry.XP_PAYMENT_TANK_MENU.get(),
                XpPaymentTankScreen::new));
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        // The block still renders its own model; this only adds the fluid inside it.
        event.registerBlockEntityRenderer(XppRegistry.XP_PAYMENT_TANK_BE.get(), context -> new XpPaymentTankRenderer());
    }
}
