package com.olynk.waystonexppayment.net;

import com.olynk.waystonexppayment.auth.AccessList;
import com.olynk.waystonexppayment.auth.TeamResolvers;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;

/**
 * Whether a viewer's permissions let a tank pay, in a form both sides can evaluate.
 *
 * <p>The server evaluates this when it pushes a slot to the client, and the client only ever receives the verdict -
 * an access list cannot be shipped to a client that may not be a member of the teams on it.
 *
 * <p>A tank that never configured an access list allows everybody, which is what the empty tag means. Every other
 * case defers to {@link AccessList#allows}, whose rule is "whitelist admits only the listed, blacklist admits
 * everyone else" - so a whitelist naming a team no loaded mod can resolve admits nobody rather than everybody.
 */
public final class TankPaymentAccess {

    private TankPaymentAccess() {
    }

    public static boolean mayPay(CompoundTag access, Player player) {
        if (access == null || access.isEmpty()) {
            return true;
        }
        // WHY there is no permissive escape for a missing team mod: a whitelist that names a team it cannot resolve
        // is a whitelist that has not admitted anybody (AccessList.allows ends on `whitelist == listed`). Reading
        // "cannot tell" as "yes" would let every player drain a tank its owner restricted to a team - the one
        // mistake this rule must never make. A blacklist names no one it cannot resolve, so it still admits
        // everyone, which is why it needs no special case.
        return AccessList.load(access).allows(player, TeamResolvers.get());
    }
}
