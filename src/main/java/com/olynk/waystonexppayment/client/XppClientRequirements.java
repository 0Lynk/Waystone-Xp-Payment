package com.olynk.waystonexppayment.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import javax.annotation.Nullable;

import com.olynk.waystonexppayment.WaystoneXpPaymentMod;
import com.olynk.waystonexppayment.block.entity.XpPaymentTankBlockEntity;
import com.olynk.waystonexppayment.net.XppTankSyncPayload;
import com.olynk.waystonexppayment.payment.TankPlacement;
import com.olynk.waystonexppayment.payment.XpRequirementScanner;

import net.blay09.mods.waystones.api.Waystone;
import net.blay09.mods.waystones.api.WaystoneTeleportContext;
import net.blay09.mods.waystones.api.requirement.WarpRequirement;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * Turns the client's config-resolved requirement tree into one that accepts the tank below either end of the trip as
 * a payer.
 *
 * <p>Called from a client mixin around {@code WaystonesAPI.resolveRequirements}, which is the single place every
 * client preview builds its requirement tree from (selection list, inventory button, hotkey handler), so the button
 * state and the hover/icon rendering all agree.
 */
public final class XppClientRequirements {

    private XppClientRequirements() {
    }

    /**
     * @return the original requirement, or a wrapping one whenever either end of the trip has a slot a tank could
     *         sit in - empty, unloaded and tank-less slots included, because the wrapper is what re-reads the tank
     *         on every ask, and that is what moves the button as the tank drains or fills
     */
    public static WarpRequirement decorate(WaystoneTeleportContext context, WarpRequirement original) {
        if (context == null || original == null) {
            return original;
        }
        if (!(context.getEntity() instanceof Player player)) {
            return original;
        }
        Level level = player.level();
        if (level == null || !level.isClientSide()) {
            // Single-player runs both sides in one JVM: never touch the authoritative server-side resolution.
            return original;
        }

        Optional<Waystone> fromWaystone = context.getFromWaystone();
        UUID fromUid = fromWaystone.map(Waystone::getWaystoneUid).orElse(null);
        UUID targetUid = Optional.ofNullable(context.getTargetWaystone())
                .map(Waystone::getWaystoneUid).orElse(null);
        if (isSameWaystone(fromUid, targetUid)) {
            // The entry for the waystone you are standing on is not a trip: Waystones greys it itself, and a
            // payment preview here would both price a teleport to where you already are and hand the button back
            // to us, so a refilled tank would make it clickable again.
            return original;
        }
        List<TankSlot> candidates = payerCandidates(level, fromWaystone.orElse(null), context.getTargetWaystone());
        int costXp = XpRequirementScanner.xpCost(original);
        if (costXp <= 0) {
            // Happens with XP *level* requirements, which this addon does not cover.
            WaystoneXpPaymentMod.LOGGER.info("[client] a tank slot is within reach of this entry, but the trip has "
                    + "no XP point cost; leaving the vanilla requirement in place");
            return original;
        }
        if (candidates.isEmpty()) {
            // Both ends are in another dimension, so this client cannot point at a slot to watch. The server still
            // pays from a tank there; without a position to watch there is nothing to keep in step either.
            WaystoneXpPaymentMod.LOGGER.info("[client] no tank slot to watch for this entry (from={}, target={})",
                    describe(fromWaystone.orElse(null)), describe(context.getTargetWaystone()));
            return original;
        }
        List<BlockPos> unseen = new ArrayList<>(candidates.size());
        for (TankSlot slot : candidates) {
            if (!level.isLoaded(slot.pos())) {
                unseen.add(slot.pos());
            }
        }
        // Subscribes for one tick's worth of frames at a time; the mirror diffs against what the server was told, so
        // a list that keeps showing the same slots sends nothing after the first tick.
        XppTankMirror.observe(level.dimension().location(), unseen);
        // Logged because "the button is grey" can mean either "our hook never ran" or "the tank cannot pay".
        WaystoneXpPaymentMod.LOGGER.info("[client] watching {} tank slot(s) for this entry (from={}, target={}): {} "
                        + "(cost {} XP)", candidates.size(), describe(fromWaystone.orElse(null)),
                describe(context.getTargetWaystone()), describeSlots(level, candidates), costXp);
        return new ClientFluidPaymentRequirement(original, XpRequirementScanner.withoutXpCost(original), costXp,
                candidates);
    }

    /**
     * Whether the destination is the waystone the player is teleporting from.
     *
     * <p>A source the client never learned about (warp item, hotkey opening the list) is not a self-target, so the
     * trip keeps its preview.
     */
    static boolean isSameWaystone(@Nullable UUID fromUid, @Nullable UUID targetUid) {
        return fromUid != null && fromUid.equals(targetUid);
    }

    /**
     * A slot a tank could occupy, identified by position rather than by block entity.
     *
     * <p>Positions outlive block entities: a chunk that unloads takes its block entity with it, and a block entity
     * held from an earlier frame would answer with the contents it had before the chunk left - the stale-memory bug
     * that once greyed a paying entry for a whole session. Every read therefore goes through the position.
     */
    record TankSlot(BlockPos pos, ResourceLocation dimension) {
    }

    /**
     * Every slot a tank could sit in at either end of the trip, source first, duplicates dropped.
     *
     * <p>Two slots per waystone, because a waystone in an unloaded chunk has an unknown shape: the tank hangs either
     * one or two blocks down ({@link TankPlacement}). Both are kept instead of picking one, so the entry can follow
     * a tank that is standing in either of them without needing to know which.
     */
    static List<TankSlot> payerCandidates(Level level, @Nullable Waystone source, @Nullable Waystone target) {
        List<TankSlot> candidates = new ArrayList<>(4);
        addCandidates(level, source, candidates);
        addCandidates(level, target, candidates);
        return List.copyOf(candidates);
    }

    private static void addCandidates(Level level, @Nullable Waystone waystone, List<TankSlot> into) {
        if (waystone == null || !waystone.getDimension().equals(level.dimension())) {
            // A tank in another dimension cannot be inspected from here, and its slot is not one this client can
            // watch either - it is not in the level it is rendering.
            return;
        }
        for (BlockPos pos : TankPlacement.candidateTankPositions(level, waystone.getPos())) {
            TankSlot slot = new TankSlot(pos, waystone.getDimension().location());
            if (!into.contains(slot)) {
                into.add(slot);
            }
        }
    }

    /** Waystone dimension and position for diagnostics, or {@code none}. */
    private static String describe(@Nullable Waystone waystone) {
        return waystone == null
                ? "none"
                : waystone.getDimension().location() + "@" + waystone.getPos().toShortString();
    }

    /**
     * What this client knows about every candidate slot, for the log.
     *
     * <p>For a slot whose chunk is not here, the server's last push is the only thing that can explain a grey
     * button, so it is printed with it.
     */
    private static String describeSlots(Level level, List<TankSlot> candidates) {
        List<String> parts = new ArrayList<>(candidates.size());
        for (TankSlot slot : candidates) {
            parts.add(slot.pos().toShortString() + "=" + describeSlot(level, slot));
        }
        return String.join(", ", parts);
    }

    private static String describeSlot(Level level, TankSlot slot) {
        if (level.isLoaded(slot.pos())) {
            return level.getBlockEntity(slot.pos()) instanceof XpPaymentTankBlockEntity ? "loaded tank"
                    : "loaded, no tank";
        }
        return describeEntry(XppTankMirror.get(slot.dimension(), slot.pos()));
    }

    /** The server's last push for one slot, in words. */
    private static String describeEntry(@Nullable XppTankSyncPayload.Entry entry) {
        if (entry == null) {
            return "not told anything yet";
        }
        if (!entry.present()) {
            return "server says no tank";
        }
        if (!entry.mayPay()) {
            return "server says not yours to pay from";
        }
        return "server says " + entry.poolXp() + " XP";
    }
}
