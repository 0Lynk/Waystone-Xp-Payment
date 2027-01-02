package com.olynk.waystonexppayment;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;
import com.olynk.waystonexppayment.config.XppConfig;
import com.olynk.waystonexppayment.event.XppGameEvents;
import com.olynk.waystonexppayment.event.XppModEvents;
//? if !modern {
import com.olynk.waystonexppayment.event.XppTeleportHandler;
//?} else {
/*import com.olynk.waystonexppayment.compat.shogi.ShogiTeleportGuard;
*///?}
//? if legacy {
import com.olynk.waystonexppayment.net.XppNetwork;
//?}
import com.olynk.waystonexppayment.registry.XppRegistry;

//? if legacy {
import net.blay09.mods.waystones.api.WaystoneTeleportEvent;
//?} else if <26.1 {
/*import net.blay09.mods.waystones.api.event.WaystoneTeleportEvent;
*///?}
//? if legacy {
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
//?} else {
/*import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
*///?}
//? if <1.21.11 {
import net.blay09.mods.balm.api.Balm;
//?}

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

    //? if legacy {
    public WaystoneXpPaymentMod() {
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, XppConfig.SPEC);
        XppRegistry.register(modEventBus);
        modEventBus.addListener(XppModEvents::registerCapabilities);
        modEventBus.addListener(XppModEvents::buildCreativeTabs);
        modEventBus.addListener(XppModEvents::onConfigLoading);
        modEventBus.addListener(XppModEvents::onConfigReloading);
        MinecraftForge.EVENT_BUS.addListener(XppGameEvents::onServerStarted);
        MinecraftForge.EVENT_BUS.addListener(XppGameEvents::onDatapackSync);
        MinecraftForge.EVENT_BUS.addListener(XppGameEvents::onRegisterCommands);
        XppNetwork.init();
        registerTeleportHook();
        LOGGER.info("{} {} initialized: Waystones teleports can be paid from experience fluid tanks",
                MOD_ID, ModList.get().getModContainerById(MOD_ID)
                        .map(container -> String.valueOf(container.getModInfo().getVersion())).orElse("unknown"));
    }
    //?} else {
    /*public WaystoneXpPaymentMod(IEventBus modEventBus, ModContainer modContainer) {
        modContainer.registerConfig(ModConfig.Type.COMMON, XppConfig.SPEC);
        XppRegistry.register(modEventBus);
        modEventBus.addListener(XppModEvents::registerCapabilities);
        modEventBus.addListener(XppModEvents::buildCreativeTabs);
        modEventBus.addListener(XppModEvents::registerPayloads);
        modEventBus.addListener(XppModEvents::onCommonSetup);
        modEventBus.addListener(XppModEvents::onConfigLoading);
        modEventBus.addListener(XppModEvents::onConfigReloading);
        NeoForge.EVENT_BUS.addListener(XppGameEvents::onServerStarted);
        NeoForge.EVENT_BUS.addListener(XppGameEvents::onDatapackSync);
        NeoForge.EVENT_BUS.addListener(XppGameEvents::onRegisterCommands);
        registerTeleportHook();
        LOGGER.info("{} {} initialized: Waystones teleports can be paid from experience fluid tanks",
                MOD_ID, modContainer.getModInfo().getVersion());
    }
    *///?}

    private static void registerTeleportHook() {
        // Waystones (and therefore Balm) is a hard dependency, so its own initialisation has already run by the
        // time this method executes.
        //? if legacy {
        Balm.getEvents().onEvent(WaystoneTeleportEvent.Pre.class, XppTeleportHandler::onTeleportPre);
        Balm.getEvents().onEvent(WaystoneTeleportEvent.Post.class, XppTeleportHandler::onTeleportPost);
        //?} else if <1.21.11 {
        Balm.getEvents().onEvent(WaystoneTeleportEvent.Pre.class, XppTeleportHandler::onTeleportPre);
        //?} else if <26.1 {
        /*WaystoneTeleportEvent.Before.EVENT.register(XppTeleportHandler::onTeleportPre);
        *///?} else {
        /*ShogiTeleportGuard.register();
        *///?}
    }
}
