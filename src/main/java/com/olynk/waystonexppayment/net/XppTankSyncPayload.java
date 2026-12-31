package com.olynk.waystonexppayment.net;

import java.util.ArrayList;
import java.util.List;

import io.netty.handler.codec.DecoderException;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
//? if !legacy {
import com.olynk.waystonexppayment.WaystoneXpPaymentMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
//?}

/**
 * Server to client: what the requested tank slots hold now.
 *
 * <p>Sent on subscribe and on every change of a watched slot, carrying only the slots that changed. Each entry
 * names the ledger revision it was built from so the client can drop a stale one: full syncs and change pushes
 * use the same payload, and without the revision a sync that left the server before a drain could arrive after
 * it and re-light the button.
 *
 * <p>{@code mayPay} is decided by the server with the viewer's permissions, because a client cannot evaluate an
 * access list it was never sent. A slot that reports {@code mayPay == false} must not be offered as paying.
 */
public record XppTankSyncPayload(ResourceLocation dimension, List<Entry> entries)
        //? if !legacy {
        implements CustomPacketPayload
        //?}
{

    /** One watched slot. {@code present == false} means the slot holds no payment tank. */
    public record Entry(BlockPos pos, boolean present, int poolXp, int xpPerBucketMilli, boolean mayPay,
            long revision) {

        public static Entry gone(BlockPos pos, long revision) {
            return new Entry(pos, false, 0, 0, false, revision);
        }

        public static Entry of(BlockPos pos, int poolXp, int xpPerBucketMilli, long revision) {
            return new Entry(pos, true, Math.max(0, poolXp), xpPerBucketMilli, true, revision);
        }
    }

    /** Wire cap for one message, matching the watch cap the client may ask for. */
    public static final int MAX_ENTRIES = XppTankSubscribePayload.MAX_WATCH;

    private static final String NAME = "tank_sync";

    //? if !legacy {
    public static final CustomPacketPayload.Type<XppTankSyncPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(WaystoneXpPaymentMod.MOD_ID, NAME));

    public static final StreamCodec<RegistryFriendlyByteBuf, XppTankSyncPayload> STREAM_CODEC =
            StreamCodec.of((buffer, payload) -> payload.write(buffer), XppTankSyncPayload::read);
    //?}

    /** Writes the payload body; shared by the modern codec and the legacy envelope. */
    public void write(FriendlyByteBuf buffer) {
        buffer.writeResourceLocation(dimension);
        buffer.writeVarInt(entries.size());
        for (Entry entry : entries) {
            buffer.writeBlockPos(entry.pos());
            buffer.writeBoolean(entry.present());
            buffer.writeVarInt(entry.poolXp());
            buffer.writeVarInt(entry.xpPerBucketMilli());
            buffer.writeBoolean(entry.mayPay());
            buffer.writeVarLong(entry.revision());
        }
    }

    public static XppTankSyncPayload read(FriendlyByteBuf buffer) {
        ResourceLocation dimension = buffer.readResourceLocation();
        int size = buffer.readVarInt();
        if (size < 0 || size > MAX_ENTRIES) {
            throw new DecoderException("Tank sync entry count out of range: " + size);
        }
        List<Entry> entries = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            entries.add(new Entry(buffer.readBlockPos(), buffer.readBoolean(), buffer.readVarInt(),
                    buffer.readVarInt(), buffer.readBoolean(), buffer.readVarLong()));
        }
        return new XppTankSyncPayload(dimension, List.copyOf(entries));
    }

    public static XppTankSyncPayload of(ResourceLocation dimension, List<Entry> entries) {
        if (entries.size() > MAX_ENTRIES) {
            return new XppTankSyncPayload(dimension, List.copyOf(entries.subList(0, MAX_ENTRIES)));
        }
        return new XppTankSyncPayload(dimension, List.copyOf(entries));
    }

    //? if !legacy {
    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
    //?}
}
