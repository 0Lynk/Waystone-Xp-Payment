package com.olynk.waystonexppayment.net;

import java.util.ArrayList;
import java.util.LinkedHashSet;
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
 * Tells the server which tank slots this client wants kept informed about, replacing the previous request.
 *
 * <p>The client sends this when the teleport list shows a tank the client cannot see, and again when the list of
 * such tanks changes; the server answers with {@link XppTankSyncPayload} now and on every later change. A
 * request, not a subscription with a lifetime, because a repeated send is the only way to survive a lost
 * connection without a second protocol for re-subscribing.
 */
public record XppTankSubscribePayload(ResourceLocation dimension, List<BlockPos> tankSlots)
        //? if !legacy {
        implements CustomPacketPayload
        //?}
{

    /** Watch cap; the server never tracks more slots per player than this. */
    public static final int MAX_WATCH = 64;

    private static final String NAME = "tank_subscribe";

    //? if !legacy {
    public static final CustomPacketPayload.Type<XppTankSubscribePayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(WaystoneXpPaymentMod.MOD_ID, NAME));

    public static final StreamCodec<RegistryFriendlyByteBuf, XppTankSubscribePayload> STREAM_CODEC =
            StreamCodec.of((buffer, payload) -> payload.write(buffer), XppTankSubscribePayload::read);
    //?}

    /** Writes the payload body; shared by the modern codec and the legacy envelope. */
    public void write(FriendlyByteBuf buffer) {
        buffer.writeResourceLocation(dimension);
        buffer.writeVarInt(tankSlots.size());
        for (BlockPos pos : tankSlots) {
            buffer.writeBlockPos(pos);
        }
    }

    public static XppTankSubscribePayload read(FriendlyByteBuf buffer) {
        ResourceLocation dimension = buffer.readResourceLocation();
        int size = buffer.readVarInt();
        // Throws rather than truncates: a bad count leaves the buffer in the middle of an entry, so
        // reading on would corrupt every payload that follows on this connection.
        if (size < 0 || size > MAX_WATCH) {
            throw new DecoderException("Tank watch count out of range: " + size);
        }
        List<BlockPos> slots = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            slots.add(buffer.readBlockPos());
        }
        return new XppTankSubscribePayload(dimension, List.copyOf(slots));
    }

    public static XppTankSubscribePayload of(ResourceLocation dimension, List<BlockPos> slots) {
        if (slots.isEmpty()) {
            return new XppTankSubscribePayload(dimension, List.of());
        }
        List<BlockPos> unique = List.copyOf(new LinkedHashSet<>(slots));
        if (unique.size() > MAX_WATCH) {
            return new XppTankSubscribePayload(dimension, List.copyOf(unique.subList(0, MAX_WATCH)));
        }
        return new XppTankSubscribePayload(dimension, unique);
    }

    //? if !legacy {
    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
    //?}
}
