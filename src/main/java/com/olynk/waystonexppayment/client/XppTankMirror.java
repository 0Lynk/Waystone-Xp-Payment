package com.olynk.waystonexppayment.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import javax.annotation.Nullable;

import com.olynk.waystonexppayment.net.XppTankSubscribePayload;
import com.olynk.waystonexppayment.net.XppTankSyncPayload;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
//? if <1.21.11 {
import net.neoforged.neoforge.network.PacketDistributor;
//?} else {
/*import net.neoforged.neoforge.client.network.ClientPacketDistributor;
*///?}

/**
 * What the server last said about the tank slots this client cannot see itself.
 *
 * <p>A slot the client can see is read from the block entity directly - that is the cheapest and freshest source,
 * and it is the same number the server has because both read the tank. This mirror exists only for the slots whose
 * chunk is not here, which is where the old design kept asking the server and then had to guess what a missing
 * answer meant. The server now tells us whenever the slot changes, so the only two states are "told something" and
 * "not told yet", and the second one is not a permission decision: it falls back to the rule that was in place
 * before this addon existed.
 *
 * <p>Entries are revision-gated. Full syncs and change pushes share one message type, so without the gate a sync
 * built before a drain but delivered after it would re-light a button over an empty tank.
 */
public final class XppTankMirror {

    /** Slots observed during the current client tick, per dimension; emptied by {@link #flush()}. */
    private static final Map<ResourceLocation, Set<BlockPos>> OBSERVED = new LinkedHashMap<>();
    /** Slots the server was last told about, per dimension. */
    private static final Map<ResourceLocation, Set<BlockPos>> SENT = new LinkedHashMap<>();
    private static final Map<String, XppTankSyncPayload.Entry> ENTRIES = new HashMap<>();

    private XppTankMirror() {
    }

    /**
     * Records that the current frame showed these slots.
     *
     * <p>Called while the teleport list is being built, which happens several times per tick for several entries,
     * so this only accumulates; {@link #flush()} is what puts one message on the wire per changed dimension.
     */
    public static void observe(ResourceLocation dimension, List<BlockPos> slots) {
        if (slots.isEmpty()) {
            return;
        }
        OBSERVED.computeIfAbsent(dimension, ignored -> new LinkedHashSet<>()).addAll(slots);
    }

    /** Sends one subscribe per dimension whose watched set differs from what the server was told last. */
    public static void flush() {
        if (OBSERVED.isEmpty()) {
            return;
        }
        List<XppTankSubscribePayload> outgoing = new ArrayList<>(OBSERVED.size());
        for (Map.Entry<ResourceLocation, Set<BlockPos>> wanted : OBSERVED.entrySet()) {
            ResourceLocation dimension = wanted.getKey();
            Set<BlockPos> slots = wanted.getValue();
            if (slots.equals(SENT.get(dimension))) {
                continue;
            }
            outgoing.add(XppTankSubscribePayload.of(dimension, List.copyOf(slots)));
            SENT.put(dimension, new LinkedHashSet<>(slots));
        }
        OBSERVED.clear();
        for (XppTankSubscribePayload payload : outgoing) {
            PacketDistributor.sendToServer(payload);
        }
    }

    /** Applies a server push, dropping any entry older than the one already held for that slot. */
    public static void accept(XppTankSyncPayload payload) {
        for (XppTankSyncPayload.Entry entry : payload.entries()) {
            String key = key(payload.dimension(), entry.pos());
            XppTankSyncPayload.Entry known = ENTRIES.get(key);
            if (known != null && entry.revision() < known.revision()) {
                continue;
            }
            ENTRIES.put(key, entry);
        }
    }

    @Nullable
    public static XppTankSyncPayload.Entry get(ResourceLocation dimension, BlockPos pos) {
        return ENTRIES.get(key(dimension, pos));
    }

    /** The entry for a slot, only when the server says a tank is there and this player may pay from it. */
    public static Optional<XppTankSyncPayload.Entry> paying(ResourceLocation dimension, BlockPos pos) {
        XppTankSyncPayload.Entry entry = get(dimension, pos);
        return entry != null && entry.present() && entry.mayPay() ? Optional.of(entry) : Optional.empty();
    }

    /** Forgets everything; a new level or a new connection means every entry is about some other session. */
    public static void clear() {
        OBSERVED.clear();
        SENT.clear();
        ENTRIES.clear();
    }

    private static String key(ResourceLocation dimension, BlockPos pos) {
        return dimension + "@" + pos.asLong();
    }
}
