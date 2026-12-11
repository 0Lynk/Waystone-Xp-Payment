package com.olynk.waystonexppayment.net;

import com.olynk.waystonexppayment.auth.AccessList;
import com.olynk.waystonexppayment.auth.TeamResolver;
import com.olynk.waystonexppayment.auth.TeamResolvers;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;

/**
 * Whether a viewer's permissions let a tank pay, in a form both sides can evaluate.
 *
 * <p>The server evaluates this when it pushes a slot to the client, and the client only ever receives the verdict -
 * an access list cannot be shipped to a client that may not be a member of the teams on it.
 *
 * <p>Unknown is treated as allowed, and only for a reason: when the list names teams but no team mod can answer,
 * the honest state is "nobody here can tell", and greying the button on that would refuse a payment the server
 * would have accepted. A tank whose access failed for any answerable reason is denied, which is the case that
 * matters for not offering somebody else's pool.
 */
public final class TankPaymentAccess {

    private TankPaymentAccess() {
    }

    public static boolean mayPay(CompoundTag access, Player player) {
        if (access == null || access.isEmpty()) {
            return true;
        }
        AccessList list = AccessList.load(access);
        TeamResolver resolver = TeamResolvers.get();
        if (list.allows(player, resolver)) {
            return true;
        }
        boolean namesTeams = !list.teams().isEmpty() || !list.legacyTeams().isEmpty();
        return namesTeams && !resolver.available();
    }
}
