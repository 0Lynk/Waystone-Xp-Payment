package com.olynk.waystonexppayment.data;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Nullable;

//? if >=1.21.11 {
/*import com.mojang.serialization.Codec;
*///?}

import com.olynk.waystonexppayment.WaystoneXpPaymentMod;

import net.minecraft.core.BlockPos;
//? if !legacy {
//? if <1.21.11 {
import net.minecraft.core.HolderLookup;
//?}
//?}
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
//? if <1.21.11 {
import net.minecraft.nbt.Tag;
//?}
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
//? if >=1.21.11 {
/*import net.minecraft.world.level.saveddata.SavedDataType;
*///?}

/**
 * The contents of every payment tank this server has seen, saved once per world.
 *
 * <p>WHY this is the record and the block entity is not: a tank can pay for a trip while its chunk is not
 * loaded, and the block entity holding the saved NBT is then not in memory to be corrected. Since 1.0.3 the
 * tank's saved tag also carries a {@code Fluid} mirror (so operators can read it with {@code /data} and a world
 * saved before the ledger existed is not lost), but that copy is never authoritative: a ledger row wins on load
 * and the block entity re-hydrates from it. The tag mirror only seeds a row when the ledger has none. The block
 * entity publishes into the ledger whenever it changes, so the two cannot disagree after an interrupted save.
 *
 * <p>The {@code revision} counter is what makes the copy the client holds safe to trust: a row carries the
 * revision it changed at, and a message carrying an older revision is dropped. Without it a full sync racing a
 * single drain on the wire would leave a payment button lit over an empty tank. The same counter picks the newer
 * of the two files when they disagree (see {@link #MIRROR_SUFFIX}).
 */
public final class TankLedger extends SavedData {

    public static final String DATA_NAME = "waystone_xp_payment_ledger";

    /** Rows kept before new tanks are refused a row; see {@link #publish} for why refusing is safe. */
    // TODO(ledger-cap): an empty tank takes a row too, because placing one runs setChanged -> publish. A build with
    // more than MAX_ROWS placed tanks therefore starves the tanks that matter, and the 4097th silently loses the
    // ability to pay while unloaded. The cheaper fix than eviction is to skip the row for a tank that is empty and
    // unrestricted (nothing can ask it for a value while unloaded), so rows only go to tanks that can answer.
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

    /**
     * Suffix of the second copy of the file, written alongside the first one.
     *
     * <p>WHY a mirror at all: the ledger now decides what a tank holds, so losing the file loses the contents of
     * every tank in the world. Minecraft writes a saved-data file in place, so a crash mid-write leaves a
     * truncated file that reads as an empty ledger. Two files written in the same pass, each carrying the
     * revision it was written at, means the newest readable copy wins on load and the stale one is repaired on
     * the next save - the same trick EnderStorage uses with its two .dat files.
     */
    public static final String MIRROR_SUFFIX = "_mirror";

    private final Map<String, Row> rows = new HashMap<>();
    private final transient List<Change> changes = new ArrayList<>();
    private long revision;
    private boolean warnedAboutCap;

    /**
     * The twin file this one keeps in step, or null on the twin itself and before {@link #get} has wired them.
     *
     * <p>Transient and one-way: only the instance handed out by {@link #get} mirrors into the other, so a save
     * cannot bounce between the two.
     */
    @Nullable
    private transient TankLedger mirror;

//? if >=1.21.11 {
    /*// Codec-backed storage type for 1.21.11+, where SavedData no longer has save/load overrides.
    // Encoding the primary ledger copies its rows into the mirror and marks the mirror dirty, which is how the
    // old save() hook kept the two files in step.
    public static final Codec<TankLedger> CODEC = CompoundTag.CODEC.xmap(TankLedger::fromTag, TankLedger::toTag);
*///?}
//? if >=1.21.11 && !modern {
    /*public static final SavedDataType<TankLedger> DATA_TYPE =
            new SavedDataType<>(DATA_NAME, TankLedger::new, CODEC);
    public static final SavedDataType<TankLedger> MIRROR_TYPE =
            new SavedDataType<>(DATA_NAME + MIRROR_SUFFIX, TankLedger::new, CODEC);
*///?}
//? if modern {
    /*public static final SavedDataType<TankLedger> DATA_TYPE =
            new SavedDataType<>(Identifier.fromNamespaceAndPath(WaystoneXpPaymentMod.MOD_ID, DATA_NAME),
                    TankLedger::new, CODEC);
    public static final SavedDataType<TankLedger> MIRROR_TYPE =
            new SavedDataType<>(Identifier.fromNamespaceAndPath(WaystoneXpPaymentMod.MOD_ID, DATA_NAME + MIRROR_SUFFIX),
                    TankLedger::new, CODEC);
*///?}

    public static TankLedger get(MinecraftServer server) {
        var storage = server.overworld().getDataStorage();
//? if legacy {
        TankLedger primary = storage.computeIfAbsent(TankLedger::load, TankLedger::new, DATA_NAME);
        TankLedger copy = storage.computeIfAbsent(TankLedger::load, TankLedger::new, DATA_NAME + MIRROR_SUFFIX);
//?} else {
        //? if <1.21.11 {
        TankLedger primary = storage.computeIfAbsent(
                new SavedData.Factory<>(TankLedger::new, TankLedger::load), DATA_NAME);
        TankLedger copy = storage.computeIfAbsent(
                new SavedData.Factory<>(TankLedger::new, TankLedger::load), DATA_NAME + MIRROR_SUFFIX);
        //?} else {
        /*TankLedger primary = storage.computeIfAbsent(DATA_TYPE);
        TankLedger copy = storage.computeIfAbsent(MIRROR_TYPE);
        *///?}
//?}
        primary.adoptNewer(copy);
        return primary;
    }

    /**
     * Wires the mirror and takes its rows when they are newer than ours.
     *
     * <p>Runs once per ledger: {@link #get} is called from every fluid change of every tank, and re-wiring on
     * each would re-read a map per call. The revision is the tie-breaker because it only ever grows and every
     * mutation bumps it, so the copy carrying the higher one is the one that saw the later change.
     */
    private void adoptNewer(TankLedger copy) {
        if (mirror != null) {
            return;
        }
        mirror = copy;
        if (copy.revision <= revision) {
            return;
        }
        rows.clear();
        rows.putAll(copy.rows);
        revision = copy.revision;
        setDirty();
        WaystoneXpPaymentMod.LOGGER.warn(
                "The tank ledger was recovered from its mirror copy at revision {}; the primary file was older, "
                        + "which is what an interrupted save leaves behind",
                revision);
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

//? if <1.21.11 {
    //? if legacy {
    @Override
    public CompoundTag save(CompoundTag tag) {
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
        if (mirror != null) {
            mirror.receive(this);
        }
        return tag;
    }
    //?} else {
    /*@Override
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
        if (mirror != null) {
            mirror.receive(this);
        }
        return tag;
    }
    *///?}
//?}

    /** Copies this ledger's rows into the mirror and asks for the mirror to be written too. */
    private void receive(TankLedger source) {
        rows.clear();
        rows.putAll(source.rows);
        revision = source.revision;
        setDirty();
    }
//? if <1.21.11 {
    //? if legacy {
    public static TankLedger load(CompoundTag tag) {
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
    //?} else {
    /*public static TankLedger load(CompoundTag tag, HolderLookup.Provider registries) {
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
    *///?}
//?} else {
    /*private CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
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
        if (mirror != null) {
            mirror.receive(this);
        }
        return tag;
    }

    private static TankLedger fromTag(CompoundTag tag) {
        TankLedger ledger = new TankLedger();
        ledger.revision = tag.getLongOr(TAG_REVISION, 0L);
        ListTag list = tag.getListOrEmpty(TAG_ROWS);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompoundOrEmpty(i);
            ResourceLocation dimension = ResourceLocation.tryParse(entry.getStringOr(TAG_DIMENSION, ""));
            if (dimension == null) {
                continue;
            }
            BlockPos pos = BlockPos.of(entry.getLongOr(TAG_POS, 0L));
            Row row = new Row(dimension, pos, entry.getStringOr(TAG_FLUID, ""), entry.getIntOr(TAG_AMOUNT, 0),
                    entry.getCompoundOrEmpty(TAG_ACCESS), entry.getLongOr(TAG_REVISION, 0L));
            ledger.rows.put(key(dimension, pos), row);
            ledger.revision = Math.max(ledger.revision, row.revision());
        }
        return ledger;
    }
*///?}
}
