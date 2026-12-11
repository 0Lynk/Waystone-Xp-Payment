package com.olynk.waystonexppayment.net;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.olynk.waystonexppayment.data.TankLedger;
import com.olynk.waystonexppayment.fluid.FluidRates;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Keeps each client's copy of the tank slots it watches in step with {@link TankLedger}.
 *
 * <p>Push, not poll: the payment button has to move the moment a pipe changes a tank, and a request on a timer is a
 * lag the player can see as a button that stays lit for a second after the tank ran dry. Only slots a client named
 * are sent, and only when they changed, so the work scales with what is being watched rather than with how many
 * tanks the world has.
 *
 * <p>Server thread only and never persisted: a client re-subscribes when it rebuilds the list, which is also what
 * recovers from a reconnect without a second protocol.
 */
public final class TankPushService {

    private static final Map<UUID, Map<ResourceLocation, Set<BlockPos>>> WATCHES = new HashMap<>();

    private TankPushService() {
    }

    /** Replaces everything this player watches in one dimension, and answers with the current state at once. */
    public static void subscribe(ServerPlayer player, XppTankSubscribePayload payload) {
        Map<ResourceLocation, Set<BlockPos>> byDimension =
                WATCHES.computeIfAbsent(player.getUUID(), id -> new HashMap<>());
        if (payload.tankSlots().isEmpty()) {
            byDimension.remove(payload.dimension());
        } else {
            byDimension.put(payload.dimension(), new LinkedHashSet<>(payload.tankSlots()));
        }
        // Answered here rather than on the next change: the tank may never change again, and a list that stays
        // unlit until something happens to the tank is indistinguishable from the feature being broken.
        TankLedger ledger = TankLedger.get(player.server);
        List<XppTankSyncPayload.Entry> entries = new ArrayList<>(payload.tankSlots().size());
        for (BlockPos pos : payload.tankSlots()) {
            TankLedger.Row row = ledger.get(payload.dimension(), pos);
            entries.add(row == null ? XppTankSyncPayload.Entry.gone(pos, ledger.revision())
                    : entry(row, player));
        }
        if (!entries.isEmpty()) {
            PacketDistributor.sendToPlayer(player, XppTankSyncPayload.of(payload.dimension(), entries));
        }
    }

    /** Called once per server tick: hands every pending ledger change to the players watching that slot. */
    public static void flush(MinecraftServer server) {
        List<TankLedger.Change> changes = TankLedger.get(server).takeChanges();
        if (changes.isEmpty() || WATCHES.isEmpty()) {
            return;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Map<ResourceLocation, Set<BlockPos>> byDimension = WATCHES.get(player.getUUID());
            if (byDimension == null || byDimension.isEmpty()) {
                continue;
            }
            Map<ResourceLocation, List<XppTankSyncPayload.Entry>> batches = new LinkedHashMap<>();
            for (TankLedger.Change change : changes) {
                Set<BlockPos> watched = byDimension.get(change.dimension());
                if (watched == null || !watched.contains(change.pos())) {
                    continue;
                }
                XppTankSyncPayload.Entry entry = change.row() == null
                        ? XppTankSyncPayload.Entry.gone(change.pos(), change.revision())
                        : entry(change.row(), player);
                batches.computeIfAbsent(change.dimension(), dimension -> new ArrayList<>()).add(entry);
            }
            for (Map.Entry<ResourceLocation, List<XppTankSyncPayload.Entry>> batch : batches.entrySet()) {
                PacketDistributor.sendToPlayer(player, XppTankSyncPayload.of(batch.getKey(), batch.getValue()));
            }
        }
    }

    /** Drops a player's watches; called when they leave, because a stale watch would keep costing sends. */
    public static void forget(UUID playerId) {
        WATCHES.remove(playerId);
    }

    public static void clear() {
        WATCHES.clear();
    }

    private static XppTankSyncPayload.Entry entry(TankLedger.Row row, ServerPlayer player) {
        boolean mayPay = TankPaymentAccess.mayPay(row.access(), player);
        if (!mayPay) {
            // The position is still reported so the client can tell "a tank is here but not for you" from "no tank
            // here at all"; it just must not be offered as a payer.
            return new XppTankSyncPayload.Entry(row.pos(), true, 0, 0, false, row.revision());
        }
        int poolXp = FluidRates.xpValue(row.fluidId(), row.amountMb());
        int rateMilli = FluidRates.rateForId(row.fluidId())
                .map(rate -> (int) rate.milliXpPerBucket())
                .orElse(0);
        return XppTankSyncPayload.Entry.of(row.pos(), poolXp, rateMilli, row.revision());
    }

}
