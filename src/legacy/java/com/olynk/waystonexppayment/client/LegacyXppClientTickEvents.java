package com.olynk.waystonexppayment.client;

import com.olynk.waystonexppayment.WaystoneXpPaymentMod;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Forge 1.20.1 game-bus client hooks for the tank mirror.
 *
 * <p>Separate from {@link LegacyXppClientEvents} because that one is a mod-bus subscriber: these two events fire per
 * tick and per world, and a mod-bus class would never receive them.
 */
@Mod.EventBusSubscriber(modid = WaystoneXpPaymentMod.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class LegacyXppClientTickEvents {

    private LegacyXppClientTickEvents() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        // Whatever the teleport list observed this frame becomes one subscribe message per dimension.
        if (event.phase == TickEvent.Phase.END) {
            XppTankMirror.flush();
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        // Answers about one world's tanks are not answers about the next world's.
        XppTankMirror.clear();
    }
}
