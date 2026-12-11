package com.olynk.waystonexppayment.data;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Nullable;

import com.olynk.waystonexppayment.WaystoneXpPaymentMod;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * The contents of every payment tank this server has seen, saved once per world.
 *
 * <p>WHY this is the record and the block entity is not: a tank can pay for a trip while its chunk is not
 * loaded, and the block entity holding the saved NBT is then not in memory to be corrected. Keeping the pool
 * here means the drain and the saved contents are the same fact, because the block entity publishes into this
 * ledger whenever it changes and re-hydrates from it when it loads - the two cannot disagree.
 *
 * <p>The {@code revision} counter is what makes the copy the client holds safe to trust: a row carries the
 * revision it changed at, and a message carrying an older revision is dropped. Without it a full sync racing a
 * single drain on the wire would leave a payment button lit over an empty tank.
 */
public final class TankLedger extends SavedData {

    public static final String DATA_NAME = "waystone_xp_payment_ledger";

    /** Rows kept before new tanks are refused a row; see {@link #publish} for why refusing is safe. */
    public static final int MAX_ROWS = 4096;

    private static final String TAG_ROWS = "rows";
    private static final String TAG_DIMENSION = "dim";
    private static final String TAG_POS = "pos";
    private static final String TAG_FLUID = "fluid";
    private static final String TAG_AMOUNT = "amount";
    private static final String TAG_ACCESS = "access";
    private static final String TAG_REVISION = "revision";

    /**
     * One tank's contents, as last published.
     *
     * <p>{@code access} is stored as its saved form rather than a live {@code AccessList} so that two rows
     * holding the same permissions compare equal - the revision gate depends on that comparison.
     */
    public record Row(ResourceLocation dimension, BlockPos pos, String fluidId, int amountMb,
            CompoundTag access, long revision) {

        public boolean sameContents(String otherFluidId, int otherAmountMb, CompoundTag otherAccess) {
            return fluidId.equals(otherFluidId) && amountMb == otherAmountMb && access.equals(otherAccess);
        }
    }

    /** A row that changed since the last {@link #takeChanges()}, or the removal of one ({@code row == null}). */
    public record Change(ResourceLocation dimension, BlockPos pos, @Nullable Row row, long revision) {
    }

    private final Map<String, Row> rows = new HashMap<>();
    private final transient List<Change> changes = new ArrayList<>();
    private long revision;
    private boolean warnedAboutCap;

    public static TankLedger get(MinecraftServer server) {
        return server.overworld().getDataStorage()
                .computeIfAbsent(new SavedData.Factory<>(TankLedger::new, TankLedger::load), DATA_NAME);
    }

    public static String key(ResourceLocation dimension, BlockPos pos) {
        return dimension + "@" + pos.asLong();
    }

    @Nullable
    public Row get(ResourceLocation dimension, BlockPos pos) {
        return rows.get(key(dimension, pos));
    }

    /**
     * Records what a tank holds now, returning the revision of the row that resulted.
     *
     * <p>A publish that changes nothing keeps the old revision and emits no change, which is what lets the block
     * entity call this from {@code setChanged()}: that fires on every mB a pipe pushes in, and a revision bump
     * there would put every tank on the wire every tick. Past {@link #MAX_ROWS} new tanks are simply not
     * recorded; an unrecorded tank still pays when its chunk is loaded, it just cannot pay while unloaded, which
     * is the behaviour that existed before this ledger.
     */
    public long publish(ResourceLocation dimension, BlockPos pos, String fluidId, int amountMb,
            @Nullable CompoundTag access) {
        String slot = key(dimension, pos);
        CompoundTag accessTag = access == null ? new CompoundTag() : access.copy();
        Row previous = rows.get(slot);
        if (previous != null && previous.sameContents(fluidId, amountMb, accessTag)) {
            return previous.revision();
        }
        if (previous == null && rows.size() >= MAX_ROWS) {
            warnAboutCap(slot);
            return revision;
        }
        revision++;
        Row row = new Row(dimension, pos.immutable(), fluidId == null ? "" : fluidId, Math.max(0, amountMb),
                accessTag, revision);
        rows.put(slot, row);
        changes.add(new Change(row.dimension(), row.pos(), row, revision));
        setDirty();
        return revision;
    }

    /**
     * Removes up to {@code mb} from a recorded tank and returns how much it actually had.
     *
     * <p>The returned amount is the one to pay for: a row can be worth less than the caller expected when a pipe
     * drained it while nobody was looking, and paying for the requested amount would mint experience.
     */
    public int drain(ResourceLocation dimension, BlockPos pos, int mb) {
        if (mb <= 0) {
            return 0;
        }
        Row row = get(dimension, pos);
        if (row == null || row.amountMb() <= 0) {
            return 0;
        }
        int drained = Math.min(mb, row.amountMb());
        publish(dimension, pos, row.fluidId(), row.amountMb() - drained, row.access());
        return drained;
    }

    /**
     * Puts {@code mb} back into a recorded tank, for the rollback path of a payment that was undone.
     *
     * <p>A missing row is not re-created: only ever reached after a charge, and a tank that had a row to charge
     * from that is now gone was broken while the trip was in flight, so its contents went with the block.
     */
    public void credit(ResourceLocation dimension, BlockPos pos, int mb) {
        if (mb <= 0) {
            return;
        }
        Row row = get(dimension, pos);
        if (row != null) {
            publish(dimension, pos, row.fluidId(), row.amountMb() + mb, row.access());
        }
    }

    public void forget(ResourceLocation dimension, BlockPos pos) {
        if (rows.remove(key(dimension, pos)) != null) {
            revision++;
            changes.add(new Change(dimension, pos.immutable(), null, revision));
            setDirty();
        }
    }

    /** The newest revision handed out, for callers that have to name a revision a change did not produce. */
    public long revision() {
        return revision;
    }

    /** Hands the pending changes to the tick that pushes them, and forgets them. */
    public List<Change> takeChanges() {
        if (changes.isEmpty()) {
            return List.of();
        }
        List<Change> taken = List.copyOf(changes);
        changes.clear();
        return taken;
    }

    private void warnAboutCap(String slot) {
        if (warnedAboutCap) {
            return;
        }
        warnedAboutCap = true;
        WaystoneXpPaymentMod.LOGGER.warn(
                "The tank ledger is full ({} slots), so the tank at {} is not recorded; it will only be able to pay "
                        + "while its chunk is loaded",
                MAX_ROWS, slot);
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Row row : rows.values()) {
            CompoundTag entry = new CompoundTag();
            entry.putString(TAG_DIMENSION, row.dimension().toString());
            entry.putLong(TAG_POS, row.pos().asLong());
            entry.putString(TAG_FLUID, row.fluidId());
            entry.putInt(TAG_AMOUNT, row.amountMb());
            entry.put(TAG_ACCESS, row.access().copy());
            entry.putLong(TAG_REVISION, row.revision());
            list.add(entry);
        }
        tag.put(TAG_ROWS, list);
        tag.putLong(TAG_REVISION, revision);
        return tag;
    }

    public static TankLedger load(CompoundTag tag, HolderLookup.Provider registries) {
        TankLedger ledger = new TankLedger();
        ledger.revision = tag.getLong(TAG_REVISION);
        ListTag list = tag.getList(TAG_ROWS, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            ResourceLocation dimension = ResourceLocation.tryParse(entry.getString(TAG_DIMENSION));
            if (dimension == null) {
                continue;
            }
            BlockPos pos = BlockPos.of(entry.getLong(TAG_POS));
            Row row = new Row(dimension, pos, entry.getString(TAG_FLUID), entry.getInt(TAG_AMOUNT),
                    entry.getCompound(TAG_ACCESS), entry.getLong(TAG_REVISION));
            ledger.rows.put(key(dimension, pos), row);
            ledger.revision = Math.max(ledger.revision, row.revision());
        }
        return ledger;
    }
}
