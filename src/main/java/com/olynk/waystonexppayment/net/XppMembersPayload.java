package com.olynk.waystonexppayment.net;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import io.netty.handler.codec.DecoderException;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
//? if !legacy {
import com.olynk.waystonexppayment.WaystoneXpPaymentMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
//?}

/**
 * Server -> client answer to a "view this team's members" request.
 *
 * <p>Members can only come from the server: a client has no team mod of its own in general, and the tank's
 * access model treats a team as one opaque id, so nothing about its membership is derivable locally.
 *
 * <p>{@code requestId} pairs the answer with the request. Opening the panel twice in a row on the same team,
 * or retrying after a timeout, leaves the earlier reply in flight; without the id it would be indistinguishable
 * from the answer to the later request, and the panel would leave its loading state at the wrong moment.
 */
public record XppMembersPayload(BlockPos pos, UUID teamId, String teamLabel, byte status, long requestId,
                                List<Member> members)
        //? if !legacy {
        implements CustomPacketPayload
        //?}
{

    /**
     * Wire cap on the member list.
     *
     * <p>Not a team limit: past this the packet grows without bound on a server that lets anyone create teams,
     * and no five-row panel can show that many rows usefully anyway.
     */
    public static final int MAX_MEMBERS = XppWireLimits.MAX_LIST;

    /** One member row. {@code name} is the server's best label: a game profile name, or a UUID prefix. */
    public record Member(UUID id, String name, boolean online) {
    }

    //? if !legacy {
    public static final CustomPacketPayload.Type<XppMembersPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(
                    WaystoneXpPaymentMod.MOD_ID, "tank_members"));

    public static final StreamCodec<RegistryFriendlyByteBuf, XppMembersPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> payload.write(buffer), XppMembersPayload::read);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
    //?}

    /** Writes the payload body; shared by the modern codec and the legacy envelope. */
    public void write(FriendlyByteBuf buffer) {
        buffer.writeBlockPos(pos);
        XppNetwork.writeUuid(buffer, teamId);
        buffer.writeUtf(XppWireLimits.text(teamLabel), XppWireLimits.MAX_TEXT_BYTES);
        buffer.writeByte(status);
        buffer.writeLong(requestId);
        buffer.writeVarInt(members.size());
        for (Member member : members) {
            XppNetwork.writeUuid(buffer, member.id());
            buffer.writeUtf(XppWireLimits.text(member.name()), XppWireLimits.MAX_TEXT_BYTES);
            buffer.writeBoolean(member.online());
        }
    }

    public static XppMembersPayload read(FriendlyByteBuf buffer) {
        BlockPos pos = buffer.readBlockPos();
        UUID teamId = XppNetwork.readUuid(buffer);
        String teamLabel = buffer.readUtf(64);
        byte status = buffer.readByte();
        long requestId = buffer.readLong();
        int size = buffer.readVarInt();
        if (size < 0 || size > MAX_MEMBERS) {
            // Reading on regardless would leave the buffer mid-entry and corrupt every later payload
            // on this connection, so the packet is refused instead.
            throw new DecoderException("Member count out of range: " + size);
        }
        List<Member> members = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            UUID id = XppNetwork.readUuid(buffer);
            members.add(new Member(id, buffer.readUtf(64), buffer.readBoolean()));
        }
        return new XppMembersPayload(pos, teamId, teamLabel, status, requestId, members);
    }

    /** Builds a payload, dropping any member past {@link #MAX_MEMBERS} rather than failing the request. */
    public static XppMembersPayload of(BlockPos pos, UUID teamId, String teamLabel, byte status, long requestId,
                                       List<Member> members) {
        List<Member> capped = members.size() <= MAX_MEMBERS
                ? members
                : List.copyOf(members.subList(0, MAX_MEMBERS));
        return new XppMembersPayload(pos, teamId, teamLabel, status, requestId, capped);
    }

    /** Builds and sends the answer to one player. */
    public static void sendTo(ServerPlayer player, BlockPos pos, UUID teamId, String teamLabel, byte status,
                              long requestId, List<Member> members) {
        XppNetwork.sendToPlayer(player, of(pos, teamId, teamLabel, status, requestId, members));
    }
}
