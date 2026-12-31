package com.olynk.waystonexppayment.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import javax.annotation.Nullable;

import com.olynk.waystonexppayment.block.entity.XpPaymentTankBlockEntity;
import com.olynk.waystonexppayment.config.XppSettings;
import com.olynk.waystonexppayment.net.XppTankSyncPayload;
import com.olynk.waystonexppayment.payment.LegacyTeleportPayments;
import com.olynk.waystonexppayment.payment.TankPlacement;

import net.blay09.mods.waystones.api.IWaystone;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * 1.20.1 preview of whether a Waystones 14 teleport can be paid, mirroring the legacy server plan: tank slots under
 * the source then the destination waystone, then the player's own experience points.
 *
 * <p>Never consumes anything. A loaded chunk is read straight from the block entity; an unloaded slot is read from
 * {@link XppTankMirror}, the server's last push, and the slot is subscribed for one tick's worth of updates.
 */
public final class LegacyClientPayments {

    private LegacyClientPayments() {
    }

    public static boolean canAfford(Player player, @Nullable IWaystone source, @Nullable IWaystone target,
                                    int xpLevelCost) {
        if (XppSettings.current().skipPaymentInCreative() && player.getAbilities().instabuild) {
            return true;
        }
        int cost = LegacyTeleportPayments.pointsForLevels(xpLevelCost, player.experienceLevel);
        if (cost <= 0) {
            return true;
        }
        return pools(player, source, target) + player.totalExperience >= cost;
    }

    /** Numbers for the log line emitted when a button flips, so a report of "still grey" can be diagnosed. */
    public static String describe(Player player, @Nullable IWaystone source, @Nullable IWaystone target,
                                  int xpLevelCost) {
        int cost = LegacyTeleportPayments.pointsForLevels(xpLevelCost, player.experienceLevel);
        int pools = pools(player, source, target);
        int held = player.totalExperience;
        int shortfall = Math.max(0, cost - pools - held);
        return "tanks hold " + pools + " XP, player " + held + " XP, cost " + cost + " XP"
                + (shortfall == 0 ? "" : ", short " + shortfall + " XP");
    }

    private static int pools(Player player, @Nullable IWaystone source, @Nullable IWaystone target) {
        Level level = player.level();
        List<TankSlot> slots = new ArrayList<>(4);
        addWaystoneSlots(level, source, slots);
        if (XppSettings.current().remoteDestinationPayments()) {
            addWaystoneSlots(level, target, slots);
        }
        int total = 0;
        List<BlockPos> unseen = new ArrayList<>(slots.size());
        for (TankSlot slot : slots) {
            if (level.isLoaded(slot.pos())) {
                if (level.getBlockEntity(slot.pos()) instanceof XpPaymentTankBlockEntity tank) {
                    total += tank.poolXp();
                }
            } else {
                unseen.add(slot.pos());
                Optional<XppTankSyncPayload.Entry> pushed = XppTankMirror.paying(slot.dimension(), slot.pos());
                total += pushed.map(XppTankSyncPayload.Entry::poolXp).orElse(0);
            }
        }
        // Subscribes for one tick's worth of frames at a time; the mirror only sends when the watched set changes.
        XppTankMirror.observe(level.dimension().location(), unseen);
        return total;
    }

    private static void addWaystoneSlots(Level level, @Nullable IWaystone waystone, List<TankSlot> into) {
        if (waystone == null || !waystone.getDimension().equals(level.dimension())) {
            // A tank in another dimension cannot be inspected from this client, so only same-dimension ends count.
            return;
        }
        for (BlockPos pos : TankPlacement.candidateTankPositions(level, waystone.getPos())) {
            TankSlot slot = new TankSlot(pos, level.dimension().location());
            if (!into.contains(slot)) {
                into.add(slot);
            }
        }
    }

    private record TankSlot(BlockPos pos, ResourceLocation dimension) {
    }
}
