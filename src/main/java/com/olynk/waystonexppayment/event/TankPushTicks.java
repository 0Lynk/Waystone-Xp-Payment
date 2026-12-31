package com.olynk.waystonexppayment.event;

import com.olynk.waystonexppayment.WaystoneXpPaymentMod;
import com.olynk.waystonexppayment.net.TankPushService;

//? if legacy {
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
//?} else {
/*import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
*///?}

/**
 * Game-bus hook that hands the ledger's changes to the clients watching those tanks.
 *
 * <p>One push per tick, at the end of it: a lap's worth of drains therefore leaves as one packet per watcher
 * instead of one packet per tank, and nothing is sent while no tank changes.
 */
//? if legacy {
@Mod.EventBusSubscriber(modid = WaystoneXpPaymentMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
//?} else {
/*@EventBusSubscriber(modid = WaystoneXpPaymentMod.MOD_ID)
*///?}
public final class TankPushTicks {

    private TankPushTicks() {
    }

    //? if legacy {
    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        TankPushService.flush(event.getServer());
    }

    @SubscribeEvent
    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        // The client is gone; its watch list would otherwise outlive the session it belonged to.
        TankPushService.forget(event.getEntity().getUUID());
        com.olynk.waystonexppayment.payment.LegacyTeleportPayments.forget(event.getEntity().getUUID());
    }
    //?} else {
    /*@SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        TankPushService.flush(event.getServer());
    }

    @SubscribeEvent
    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        // The client is gone; its watch list would otherwise outlive the session it belonged to.
        TankPushService.forget(event.getEntity().getUUID());
    }
    *///?}
}
