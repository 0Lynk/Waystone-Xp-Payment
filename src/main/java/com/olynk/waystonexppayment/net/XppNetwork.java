package com.olynk.waystonexppayment.net;

import java.util.UUID;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
//? if legacy {
import com.olynk.waystonexppayment.WaystoneXpPaymentMod;
import com.olynk.waystonexppayment.client.XppClientState;
import com.olynk.waystonexppayment.event.XppModEvents;
import io.netty.buffer.Unpooled;
import net.minecraft.resources.ResourceLocation;
import java.util.function.Supplier;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
//?} else if <1.21.11 {
/*import net.minecraft.core.UUIDUtil;
import net.neoforged.neoforge.network.PacketDistributor;
*///?} else {
/*import net.minecraft.core.UUIDUtil;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
*///?}

/**
 * Single transport for every tank payload.
 *
 * <p>WHY this class exists: the payload records are shared with the modern line, whose packet system is
 * declared per payload via {@code CustomPacketPayload}. Forge 47 has no such system, so the legacy branch
 * wraps each payload into one envelope and dispatches on a type tag; keeping the dispatch here means the
 * records carry only their fields and their {@code write}/{@code read} pair on every version.
 */
public final class XppNetwork {

    private XppNetwork() {
    }

    public static void writeUuid(FriendlyByteBuf buffer, UUID id) {
        //? if legacy {
        buffer.writeUUID(id);
        //?} else {
        /*UUIDUtil.STREAM_CODEC.encode(buffer, id);
        *///?}
    }

    public static UUID readUuid(FriendlyByteBuf buffer) {
        //? if legacy {
        return buffer.readUUID();
        //?} else {
        /*return UUIDUtil.STREAM_CODEC.decode(buffer);
        *///?}
    }

    //? if legacy {
    private static final int MESSAGE_ID = 0;
    private static final String TAG_STATE = "tank_state";
    private static final String TAG_MEMBERS = "tank_members";
    private static final String TAG_SYNC = "tank_sync";
    private static final String TAG_ACCESS = "tank_access";
    private static final String TAG_SUBSCRIBE = "tank_subscribe";
    private static SimpleChannel channel;

    /** Opens the legacy channel. Called once from the mod constructor on both physical sides. */
    public static void init() {
        String version = XppModEvents.PROTOCOL_VERSION;
        channel = NetworkRegistry.newSimpleChannel(
                ResourceLocation.fromNamespaceAndPath(WaystoneXpPaymentMod.MOD_ID, "main"),
                () -> version,
                NetworkRegistry.acceptMissingOr(version),
                NetworkRegistry.acceptMissingOr(version));
        channel.registerMessage(MESSAGE_ID, Envelope.class, Envelope::encode, Envelope::decode, XppNetwork::handle);
    }

    @FunctionalInterface
    private interface PayloadWriter {
        void write(FriendlyByteBuf buffer);
    }

    private record Envelope(String type, byte[] body) {

        static Envelope of(String type, PayloadWriter writer) {
            FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
            writer.write(buffer);
            byte[] body = new byte[buffer.readableBytes()];
            buffer.readBytes(body);
            return new Envelope(type, body);
        }

        void encode(FriendlyByteBuf buffer) {
            buffer.writeUtf(type, 64);
            buffer.writeByteArray(body);
        }

        static Envelope decode(FriendlyByteBuf buffer) {
            return new Envelope(buffer.readUtf(64), buffer.readByteArray());
        }
    }

    private static void handle(Envelope envelope, Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        ServerPlayer sender = context.getSender();
        context.enqueueWork(() -> dispatch(envelope, sender));
        context.setPacketHandled(true);
    }

    private static void dispatch(Envelope envelope, ServerPlayer sender) {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.wrappedBuffer(envelope.body()));
        switch (envelope.type()) {
            case TAG_STATE -> XppClientState.accept(XppStatePayload.read(buffer));
            case TAG_MEMBERS -> XppClientState.acceptMembers(XppMembersPayload.read(buffer));
            case TAG_SYNC -> XppClientState.acceptTankSync(XppTankSyncPayload.read(buffer));
            case TAG_ACCESS -> handleFromClient(sender, TAG_ACCESS, buffer, XppAccessPayload::read,
                    XppServerHandler::handle);
            case TAG_SUBSCRIBE -> handleFromClient(sender, TAG_SUBSCRIBE, buffer, XppTankSubscribePayload::read,
                    XppServerHandler::handleSubscribe);
            default -> WaystoneXpPaymentMod.LOGGER.warn("Dropped tank packet of unknown type '{}'", envelope.type());
        }
    }

    private static <T> void handleFromClient(ServerPlayer sender, String type, FriendlyByteBuf buffer,
                                             java.util.function.Function<FriendlyByteBuf, T> reader,
                                             java.util.function.BiConsumer<T, ServerPlayer> action) {
        if (sender == null) {
            WaystoneXpPaymentMod.LOGGER.warn("Dropped client-bound packet '{}' that arrived without a player", type);
            return;
        }
        action.accept(reader.apply(buffer), sender);
    }

    public static void sendToPlayer(ServerPlayer player, XppStatePayload payload) {
        send(player, TAG_STATE, payload::write);
    }

    public static void sendToPlayer(ServerPlayer player, XppMembersPayload payload) {
        send(player, TAG_MEMBERS, payload::write);
    }

    public static void sendToPlayer(ServerPlayer player, XppTankSyncPayload payload) {
        send(player, TAG_SYNC, payload::write);
    }

    public static void sendToServer(XppAccessPayload payload) {
        channel.sendToServer(Envelope.of(TAG_ACCESS, payload::write));
    }

    public static void sendToServer(XppTankSubscribePayload payload) {
        channel.sendToServer(Envelope.of(TAG_SUBSCRIBE, payload::write));
    }

    private static void send(ServerPlayer player, String type, PayloadWriter writer) {
        channel.send(PacketDistributor.PLAYER.with(() -> player), Envelope.of(type, writer));
    }
    //?} else if <1.21.11 {
    /*public static void init() {
    }

    public static void sendToPlayer(ServerPlayer player, XppStatePayload payload) {
        PacketDistributor.sendToPlayer(player, payload);
    }

    public static void sendToPlayer(ServerPlayer player, XppMembersPayload payload) {
        PacketDistributor.sendToPlayer(player, payload);
    }

    public static void sendToPlayer(ServerPlayer player, XppTankSyncPayload payload) {
        PacketDistributor.sendToPlayer(player, payload);
    }

    public static void sendToServer(XppAccessPayload payload) {
        PacketDistributor.sendToServer(payload);
    }

    public static void sendToServer(XppTankSubscribePayload payload) {
        PacketDistributor.sendToServer(payload);
    }
    *///?} else {
    /*public static void init() {
    }

    public static void sendToPlayer(ServerPlayer player, XppStatePayload payload) {
        PacketDistributor.sendToPlayer(player, payload);
    }

    public static void sendToPlayer(ServerPlayer player, XppMembersPayload payload) {
        PacketDistributor.sendToPlayer(player, payload);
    }

    public static void sendToPlayer(ServerPlayer player, XppTankSyncPayload payload) {
        PacketDistributor.sendToPlayer(player, payload);
    }

    public static void sendToServer(XppAccessPayload payload) {
        PacketDistributor.sendToServer(payload);
    }

    public static void sendToServer(XppTankSubscribePayload payload) {
        PacketDistributor.sendToServer(payload);
    }
    *///?}
}
