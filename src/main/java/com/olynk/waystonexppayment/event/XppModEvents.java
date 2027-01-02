package com.olynk.waystonexppayment.event;

import com.olynk.waystonexppayment.config.XppConfig;
import com.olynk.waystonexppayment.config.XppSettings;
//? if modern {
import com.olynk.waystonexppayment.compat.shogi.ShogiRulesIntegration;
//?}
//? if !legacy {
import com.olynk.waystonexppayment.client.XppClientState;
import com.olynk.waystonexppayment.net.XppAccessPayload;
import com.olynk.waystonexppayment.net.XppMembersPayload;
import com.olynk.waystonexppayment.net.XppServerHandler;
import com.olynk.waystonexppayment.net.XppStatePayload;
import com.olynk.waystonexppayment.net.XppTankSubscribePayload;
import com.olynk.waystonexppayment.net.XppTankSyncPayload;
//?}
import com.olynk.waystonexppayment.registry.XppRegistry;

import net.minecraft.world.item.CreativeModeTabs;
//? if legacy {
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.event.config.ModConfigEvent;
//?} else {
/*import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
*///?}

/** Mod-bus wiring: capabilities, creative tab entry and config reload. */
public final class XppModEvents {

    private XppModEvents() {
    }

    //? if !legacy {
    @SubscribeEvent
    public static void onCommonSetup(net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent event) {
        //? if modern {
        ShogiRulesIntegration.initialize();
        //?}
    }
    //?}

    //? if legacy {
    @SubscribeEvent
    public static void registerCapabilities(net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent event) {
        // Forge 47 registers the @AutoRegisterCapability IFluidHandler token on its own; the tank block entity
        // exposes it by overriding getCapability, so there is nothing to add here.
    }
    //?} else {
    @SubscribeEvent
    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        registerFluidCapability(event);
    }

    private static void registerFluidCapability(RegisterCapabilitiesEvent event) {
        // The cross-mod contract for fluids: any tech mod's pipes/pumps fill the tank through this capability.
        //? if <1.21.11 {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, XppRegistry.XP_PAYMENT_TANK_BE.get(),
                (blockEntity, side) -> blockEntity.getFluidHandler(side));
        //?} else {
        /*event.registerBlockEntity(Capabilities.Fluid.BLOCK, XppRegistry.XP_PAYMENT_TANK_BE.get(),
                (blockEntity, side) -> blockEntity.getResourceHandler(side));
        *///?}
    }
    //?}

    @SubscribeEvent
    public static void buildCreativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            //? if legacy {
            event.accept(() -> XppRegistry.XP_PAYMENT_TANK_ITEM.get());
            //?} else {
            /*event.accept(XppRegistry.XP_PAYMENT_TANK_ITEM.get());
            *///?}
        }
    }

    /**
     * Wire protocol version, bumped whenever the payload set or any payload layout changes.
     *
     * <p>WHY a named constant: this is the one value every client and server must agree on, and it used to be a
     * bare literal that no test or reader could find by name. Bumped 5 -&gt; 6 when the ask-on-demand hint pair
     * became a subscribe-and-push pair; a mismatch is refused during the handshake, which is far easier to
     * diagnose than a byte stream that decodes into nonsense.
     */
    public static final String PROTOCOL_VERSION = "6";

    //? if !legacy {
    @SubscribeEvent
    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(PROTOCOL_VERSION);
        // The client class is only touched inside the handler, which never runs on a dedicated server.
        registrar.playToClient(XppStatePayload.TYPE, XppStatePayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> XppClientState.accept(payload)));
        registrar.playToClient(XppMembersPayload.TYPE, XppMembersPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> XppClientState.acceptMembers(payload)));
        registrar.playToClient(XppTankSyncPayload.TYPE, XppTankSyncPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> XppClientState.acceptTankSync(payload)));
        registrar.playToServer(XppAccessPayload.TYPE, XppAccessPayload.STREAM_CODEC, XppServerHandler::handle);
        registrar.playToServer(XppTankSubscribePayload.TYPE, XppTankSubscribePayload.STREAM_CODEC,
                XppServerHandler::handleSubscribe);
    }
    //?}

    @SubscribeEvent
    public static void onConfigLoading(ModConfigEvent.Loading event) {
        applyConfig(event);
    }

    @SubscribeEvent
    public static void onConfigReloading(ModConfigEvent.Reloading event) {
        applyConfig(event);
    }

    private static void applyConfig(ModConfigEvent event) {
        if (event.getConfig().getSpec() != XppConfig.SPEC) {
            return;
        }
        XppSettings.reloadFromConfig();
        // Rates live in datapacks only. Rebuilding the table from config used to drop every recipe-declared fluid,
        // which quietly turned a full tank into a 0 XP tank in the middle of a session.
    }
}
