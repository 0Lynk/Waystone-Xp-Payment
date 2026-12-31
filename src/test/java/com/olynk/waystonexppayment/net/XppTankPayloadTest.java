package com.olynk.waystonexppayment.net;

//? if !legacy {
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.minecraft.resources.ResourceLocation;

/**
 * Wire round trips for the subscribe/sync pair, plus the count caps that stop a peer from pre-sizing a list.
 *
 * <p>These two payloads are the whole F+B+C handshake: a malformed one drops the connection at login, and a
 * field-order mistake here shows up as a server that refuses the client with no useful log.
 */
class XppTankPayloadTest {

    private static final ResourceLocation SYNC_ID = ResourceLocation.fromNamespaceAndPath("minecraft", "tank_sync");

    private static RegistryFriendlyByteBuf buffer() {
        // WHY the three-argument constructor: both the two-argument constructor and the decorator factory are
        // deprecated in NeoForge 21.1, and the published replacement asks for a ConnectionType. NEOFORGE is the one a
        // client and a server of this mod always share, and these codecs never touch a vanilla component codec.
        return new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY, ConnectionType.NEOFORGE);
    }

    private static String roundTrip(String dimension, List<BlockPos> slots) {
        XppTankSubscribePayload payload = XppTankSubscribePayload.of(
                ResourceLocation.parse(dimension), slots);
        RegistryFriendlyByteBuf buffer = buffer();
        XppTankSubscribePayload.STREAM_CODEC.encode(buffer, payload);
        XppTankSubscribePayload decoded = XppTankSubscribePayload.STREAM_CODEC.decode(buffer);
        assertEquals(payload, decoded);
        return decoded.dimension().toString();
    }

    @Test
    void aSubscribeRoundTripsItsSlotsInOrder() {
        String dimension = roundTrip("minecraft:overworld",
                List.of(new BlockPos(1, 64, 2), new BlockPos(-3, 5, 77)));

        assertEquals("minecraft:overworld", dimension);
    }

    @Test
    void aSubscribeRefusesMoreSlotsThanTheWatchCap() {
        RegistryFriendlyByteBuf buffer = buffer();
        buffer.writeResourceLocation(SYNC_ID);
        buffer.writeVarInt(XppTankSubscribePayload.MAX_WATCH + 1);

        assertThrows(DecoderException.class, () -> XppTankSubscribePayload.STREAM_CODEC.decode(buffer));
    }

    @Test
    void aSubscribeRefusesANegativeSlotCount() {
        RegistryFriendlyByteBuf buffer = buffer();
        buffer.writeResourceLocation(SYNC_ID);
        buffer.writeVarInt(-1);

        assertThrows(DecoderException.class, () -> XppTankSubscribePayload.STREAM_CODEC.decode(buffer));
    }

    @Test
    void aSyncRoundTripsPresentAndGoneEntries() {
        XppTankSyncPayload payload = XppTankSyncPayload.of(SYNC_ID, List.of(
                XppTankSyncPayload.Entry.of(new BlockPos(4, 5, 6), 1234, 100, 7L),
                XppTankSyncPayload.Entry.gone(new BlockPos(7, 8, 9), 8L)));
        RegistryFriendlyByteBuf buffer = buffer();

        XppTankSyncPayload.STREAM_CODEC.encode(buffer, payload);
        XppTankSyncPayload decoded = XppTankSyncPayload.STREAM_CODEC.decode(buffer);

        assertEquals(payload, decoded);
    }

    @Test
    void aSyncRefusesMoreEntriesThanTheWireCap() {
        RegistryFriendlyByteBuf buffer = buffer();
        buffer.writeResourceLocation(SYNC_ID);
        buffer.writeVarInt(XppTankSyncPayload.MAX_ENTRIES + 1);

        assertThrows(DecoderException.class, () -> XppTankSyncPayload.STREAM_CODEC.decode(buffer));
    }

    @Test
    void aSyncCapsWhatItIsAskedToSend() {
        List<XppTankSyncPayload.Entry> tooMany = java.util.stream.IntStream
                .range(0, XppTankSyncPayload.MAX_ENTRIES + 5)
                .mapToObj(i -> XppTankSyncPayload.Entry.of(new BlockPos(i, 0, 0), i, 100, i))
                .toList();

        assertEquals(XppTankSyncPayload.MAX_ENTRIES, XppTankSyncPayload.of(SYNC_ID, tooMany).entries().size());
    }
}
//?}
