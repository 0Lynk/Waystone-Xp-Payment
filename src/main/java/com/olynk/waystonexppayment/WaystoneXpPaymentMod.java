package com.olynk.waystonexppayment;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;
import com.olynk.waystonexppayment.config.XppConfig;
import com.olynk.waystonexppayment.event.XppTeleportHandler;
import com.olynk.waystonexppayment.registry.XppRegistry;

import net.blay09.mods.waystones.api.event.WaystoneTeleportEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import com.olynk.waystonexppayment.event.XppGameEvents;
import com.olynk.waystonexppayment.event.XppModEvents;
//? if <1.21.11 {
/*import net.blay09.mods.balm.api.Balm;
*///?}

/**
 * Entry point of the {@code waystone_xp_payment} mod: a Waystones addon that pays a teleport's XP cost from a
 * shared experience-fluid tank placed directly below the teleport source.
 *
 * <p>Design and decisions: {@code docs/design.md}.
 */
@Mod(WaystoneXpPaymentMod.MOD_ID)
public final class WaystoneXpPaymentMod {
    public static final String MOD_ID = "waystone_xp_payment";
    public static final Logger LOGGER = LogUtils.getLogger();

    public WaystoneXpPaymentMod(IEventBus modEventBus, ModContainer modContainer) {
        modContainer.registerConfig(ModConfig.Type.COMMON, XppConfig.SPEC);
        XppRegistry.register(modEventBus);
        modEventBus.addListener(XppModEvents::registerCapabilities);
        modEventBus.addListener(XppModEvents::buildCreativeTabs);
        modEventBus.addListener(XppModEvents::registerPayloads);
        modEventBus.addListener(XppModEvents::onConfigLoading);
        modEventBus.addListener(XppModEvents::onConfigReloading);
        NeoForge.EVENT_BUS.addListener(XppGameEvents::onServerStarted);
        NeoForge.EVENT_BUS.addListener(XppGameEvents::onDatapackSync);
        NeoForge.EVENT_BUS.addListener(XppGameEvents::onRegisterCommands);

        // Waystones (and therefore Balm) is a hard dependency, so its own initialisation has already run by the
        // time this constructor executes.
        //? if <1.21.11 {
        Balm.getEvents().onEvent(WaystoneTeleportEvent.Pre.class, XppTeleportHandler::onTeleportPre);
        //?} else {
        /*WaystoneTeleportEvent.Before.EVENT.register(XppTeleportHandler::onTeleportPre);
        *///?}

        LOGGER.info("{} {} initialized: Waystones teleports can be paid from experience fluid tanks",
                MOD_ID, modContainer.getModInfo().getVersion());
    }
}
