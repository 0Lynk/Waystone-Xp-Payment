package com.olynk.waystonexppayment.client;

import com.olynk.waystonexppayment.menu.XpPaymentTankMenu;
import com.olynk.waystonexppayment.net.XppMembersPayload;
import com.olynk.waystonexppayment.net.XppStatePayload;
import com.olynk.waystonexppayment.net.XppTankSyncPayload;

import net.minecraft.client.Minecraft;

/** Client-side cache of the last tank snapshot, and its delivery to the open screen. */
public final class XppClientState {

    private static volatile XppStatePayload latest;

    private XppClientState() {
    }

    public static void accept(XppStatePayload payload) {
        latest = payload;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null && minecraft.player.containerMenu instanceof XpPaymentTankMenu menu) {
            // WHY the client binds as well: stillValid is evaluated on both sides, and an unbound client menu
            // would only close when the server got around to closing it - a visible lag when walking away.
            menu.bind(payload.pos());
        }
        //? if modern {
        /*if (minecraft.gui.screen() instanceof XpPaymentTankScreen screen) {
        *///?} else {
        if (minecraft.screen instanceof XpPaymentTankScreen screen) {
        //?}
            screen.onState(payload);
        }
    }

    /**
     * Delivers a member answer to the open screen.
     *
     * <p>Not cached like the snapshot: membership is only ever displayed while the member panel is open, and a
     * stored copy would go stale in a way nothing would notice.
     */
    public static void acceptMembers(XppMembersPayload payload) {
        //? if modern {
        /*if (Minecraft.getInstance().gui.screen() instanceof XpPaymentTankScreen screen) {
        *///?} else {
        if (Minecraft.getInstance().screen instanceof XpPaymentTankScreen screen) {
        //?}
            screen.onMembers(payload);
        }
    }

    /** Feeds one server push about tanks this client cannot see into {@link XppTankMirror}. */
    public static void acceptTankSync(XppTankSyncPayload payload) {
        XppTankMirror.accept(payload);
    }

    public static XppStatePayload latest() {
        return latest;
    }
}
