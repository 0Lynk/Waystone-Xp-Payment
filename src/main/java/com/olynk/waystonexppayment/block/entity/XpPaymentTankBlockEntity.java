package com.olynk.waystonexppayment.block.entity;

import javax.annotation.Nullable;

import com.olynk.waystonexppayment.WaystoneXpPaymentMod;
import com.olynk.waystonexppayment.auth.AccessList;
import com.olynk.waystonexppayment.auth.TeamResolver;
import com.olynk.waystonexppayment.auth.TeamResolvers;
import com.olynk.waystonexppayment.config.XppSettings;
import com.olynk.waystonexppayment.data.TankLedger;
import com.olynk.waystonexppayment.fluid.FluidIds;
import com.olynk.waystonexppayment.fluid.FluidRates;
import com.olynk.waystonexppayment.fluid.XpRate;
import com.olynk.waystonexppayment.registry.XppRegistry;

import java.util.List;
import java.util.UUID;

import net.minecraft.core.BlockPos;
//? if !legacy {
import net.minecraft.core.HolderLookup;
//?}
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
//? if legacy {
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;
import net.minecraftforge.fluids.capability.templates.FluidTank;
//?} else {
/*import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
*///?}
//? if >=1.21.11 {
import net.minecraft.core.Direction;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
//?}

/**
 * The payment tank: one shared fluid pool plus the access list that decides who may draw from it.
 *
 * <p>Capacity is read once at construction from {@link XppSettings}; a config change applies to newly placed
 * tanks (documented limitation: existing tanks keep the capacity they were created with).
 */
public class XpPaymentTankBlockEntity extends BlockEntity {

    /** Owner of the tank: the player who placed it. Null until the tank has been claimed. */
    private static final String OWNER_ID = "XppOwner";
    /** Cached owner name, display only - {@link #ownerId} is what authorisation matches on. */
    private static final String OWNER_NAME = "XppOwnerName";

    private final FluidTank tank;
    private AccessList access = new AccessList();
    @Nullable
    private UUID ownerId;
    private String ownerName = "";
    /**
     * True while saved data is being read into the tank, so the intermediate states of that read are not published
     * as if they were real contents.
     */
    private boolean loading;

    /**
     * False until the level is known and the contents are back from the ledger (or the client copy is ready).
     *
     * <p>WHY publishing depends on it: a tank whose contents have not been hydrated reads as empty, and
     * publishing that read-back is what silently empties every tank on the first load after a restart.
     */
    private boolean hydrated;
    /** Last refusal written to the log, plus how many identical ones were dropped since (see logRefusalOnce). */
    private String lastRefusal = "";
    private int suppressedRefusals;

    public XpPaymentTankBlockEntity(BlockPos pos, BlockState state) {
        super(XppRegistry.XP_PAYMENT_TANK_BE.get(), pos, state);
        this.tank = new FluidTank(XppSettings.current().capacityMb()) {
            @Override
            public boolean isFluidValid(FluidStack stack) {
                // Only declared experience fluids may enter, and only one kind at a time (FluidTank already
                // enforces "same fluid" once non-empty).
                boolean accepted = FluidRates.accepts(stack);
                if (!accepted) {
                    // Logged because "the tank refused my fluid" and "the tank accepted it but cannot pay with
                    // it" look identical from the outside, and only the log can tell them apart afterwards.
                    logRefusalOnce("refuses fluid: " + FluidRates.describe(stack));
                }
                return accepted;
            }

            @Override
            public int fill(FluidStack resource, FluidAction action) {
                // Restamped before the tank stores it: a pipe pours the flowing variant, a bucket the still one, and
                // a tank holding one while a pipe offers the other would report "that is a different fluid".
                FluidStack still = FluidIds.canonical(resource);
                int filled = super.fill(still, action);
                //? if legacy {
                boolean differentFluid = filled == 0 && action.execute() && !still.isEmpty() && !getFluid().isEmpty()
                        && !getFluid().isFluidEqual(still);
                //?} else {
                /*boolean differentFluid = filled == 0 && action.execute() && !still.isEmpty() && !getFluid().isEmpty()
                        && !FluidStack.isSameFluidSameComponents(getFluid(), still);
                *///?}
                if (differentFluid) {
                    logRefusalOnce("holds " + FluidRates.describe(getFluid()) + " and refuses the different fluid "
                            + FluidRates.describe(still) + " - drain it first (one fluid per tank)");
                }
                return filled;
            }

            @Override
            protected void onContentsChanged() {
                setChanged();
            }
        };
    }

    /**
     * Writes this slot's contents into {@link TankLedger}, which is what lets the tank pay while its chunk is not
     * loaded.
     *
     * <p>Called on every contents change rather than per tick: a pipe that pushes 10 mB at a time fires this ten
     * times a second, and each call is one map write and one comparison. A periodic walk over every loaded tank
     * instead would cost the same on an idle server and lag behind on a busy one.
     *
     * <p>Public because the payment path calls it before quoting: while this tank is loaded the row is only a copy
     * of it, and a copy that lags behind by one fill is a copy that can quote a smaller pool than the tank holds.
     */
    public void publishToLedger() {
        // WHY this refuses to publish before hydration: the tank reads as empty until its contents come back from
        // the ledger, and a publish of that empty read-back overwrites the row holding the real contents. That is
        // a silent wipe of every tank on the first chunk load after a restart.
        if (!hydrated) {
            return;
        }
        if (level instanceof ServerLevel serverLevel) {
            FluidStack fluid = tank.getFluid();
            ResourceLocation dimension = serverLevel.dimension().location();
            TankLedger ledger = TankLedger.get(serverLevel.getServer());
            // WHY an empty tank gives its row back: a row exists so a tank in an unloaded chunk can still answer
            // "how much XP could you pay". A tank holding nothing cannot pay anything, for anybody, so the row
            // carries no information - while it does spend one of the ledger's MAX_ROWS forever, and placing tanks
            // is cheap. The access list deliberately plays no part: an empty tank pays nobody whatever its list says
            // (a whitelist naming players still has nothing to give), and once anything is put in it the next
            // setChanged publishes the row again.
            if (fluid.getAmount() <= 0) {
                ledger.forget(dimension, worldPosition);
                return;
            }
            ledger.publish(dimension, worldPosition, FluidRates.idOf(fluid), fluid.getAmount(), access.save());
        }
    }

    /**
     * Logs a refusal once per distinct message.
     *
     * <p>A pipe that keeps pushing the wrong fluid retries every tick, and on a live instance that turned into 419
     * byte-identical lines in three minutes (2026-10-16), burying everything else the log had to say. Repeats are
     * counted and reported together with the next different refusal instead of being written one by one.
     */
    private void logRefusalOnce(String message) {
        if (message.equals(lastRefusal)) {
            suppressedRefusals++;
            return;
        }
        if (suppressedRefusals > 0) {
            WaystoneXpPaymentMod.LOGGER.info("Tank at {}: {} more identical refusal(s) not shown",
                    worldPosition.toShortString(), suppressedRefusals);
            suppressedRefusals = 0;
        }
        lastRefusal = message;
        WaystoneXpPaymentMod.LOGGER.info("Tank at {} {}", worldPosition.toShortString(), message);
    }

    public IFluidHandler getFluidHandler(@Nullable net.minecraft.core.Direction side) {
        return tank;
    }

//? if legacy {
    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> cap, @Nullable net.minecraft.core.Direction side) {
        // Forge 47 exposes the tank through the classic capability lookup; pipes and buckets query this.
        if (cap == ForgeCapabilities.FLUID_HANDLER) {
            return LazyOptional.of(() -> tank).cast();
        }
        return super.getCapability(cap, side);
    }
//?}

//? if >=1.21.11 {
    /** Transfer-API view of the single-tank pool, for capabilities and pipes on 1.21.11+. */
    public ResourceHandler<FluidResource> getResourceHandler(@Nullable Direction side) {
        return new ResourceHandler<>() {
            @Override
            public int size() {
                return 1;
            }

            @Override
            public FluidResource getResource(int index) {
                return index == 0 ? FluidResource.of(tank.getFluid()) : FluidResource.EMPTY;
            }

            @Override
            public long getAmountAsLong(int index) {
                return index == 0 ? tank.getFluidAmount() : 0;
            }

            @Override
            public long getCapacityAsLong(int index, FluidResource resource) {
                return index == 0 ? tank.getCapacity() : 0;
            }

            @Override
            public boolean isValid(int index, FluidResource resource) {
                return index == 0 && tank.isFluidValid(0, resource.toStack(1));
            }

            @Override
            public int insert(int index, FluidResource resource, int amount, TransactionContext transaction) {
                if (index != 0 || amount <= 0 || resource.isEmpty()) {
                    return 0;
                }
                return tank.fill(resource.toStack(amount), FluidAction.EXECUTE);
            }

            @Override
            public int extract(int index, FluidResource resource, int amount, TransactionContext transaction) {
                FluidStack current = tank.getFluid();
                if (index != 0 || amount <= 0 || current.isEmpty() || !resource.matches(current)) {
                    return 0;
                }
                return tank.drain(Math.min(amount, current.getAmount()), FluidAction.EXECUTE).getAmount();
            }
        };
    }
//?}

    public FluidTank getTank() {
        return tank;
    }

    public AccessList access() {
        return access;
    }

    /** Placing player, or null while the tank has never been claimed. */
    @Nullable
    public UUID ownerId() {
        return ownerId;
    }

    /**
     * Display name of the owner, or an empty string while the tank is unclaimed.
     *
     * <p>Never used for authorisation: a name can be changed, a UUID cannot.
     */
    public String ownerName() {
        return ownerName;
    }

    /** Records the owner. First claim wins; later calls overwrite on purpose (an admin taking over a tank). */
    public void setOwner(@Nullable UUID ownerId, String ownerName) {
        this.ownerId = ownerId;
        this.ownerName = ownerName == null ? "" : ownerName;
        setChanged();
    }

    /** True while no player owns this tank yet - the legacy and freshly-filled-with-/setblock case. */
    public boolean isUnowned() {
        return ownerId == null;
    }

    /**
     * Whether this player owns the tank or shares a team with its owner. Operators are not included here.
     *
     * <p>The operator exemption is a separate right, not a wider reading of this one, so {@link #canEditOrOp}
     * is what both callers ask. An unowned tank counts as editable by anyone, because there is no owner to deny
     * and the first successful edit claims it.
     */
    public boolean canEdit(Player player) {
        UUID owner = ownerId;
        if (owner == null) {
            return true;
        }
        UUID editor = player.getUUID();
        if (editor.equals(owner)) {
            return true;
        }
        TeamResolver resolver = TeamResolvers.get();
        List<TeamResolver.TeamInfo> ownerTeams = resolver.teamsOf(owner);
        if (ownerTeams.isEmpty()) {
            return false;
        }
        for (TeamResolver.TeamInfo team : resolver.teamsOf(editor)) {
            for (TeamResolver.TeamInfo ownerTeam : ownerTeams) {
                if (team.id().equals(ownerTeam.id())) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Whether {@code player} may change this tank's access list: owner, team mate, or operator.
     *
     * <p>WHY both callers go through this one method: the state packet decides whether the screen enables its
     * buttons and {@code XppServerHandler} decides whether to apply the edit. Two computations of the same rule
     * is exactly how they drifted apart.
     */
    public boolean canEditOrOp(Player player) {
//? if <1.21.11 {
        return EditRights.editAllowed(canEdit(player), player.hasPermissions(2));
//?} else {
        /*return EditRights.editAllowed(canEdit(player),
                player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER));
*///?}
    }

    /** XP value of the whole tank, at the rates currently configured for its fluid. */
    public int poolXp() {
        return FluidRates.xpValue(tank.getFluid());
    }

    /** The rate of the fluid currently in the tank; {@link XpRate#mbPerXp()} is its legacy projection. */
    public XpRate rate() {
        return FluidRates.rateFor(tank.getFluid()).orElse(null);
    }

    /**
     * The rate in thousandths of an XP per bucket, which is what the wire carries.
     *
     * <p>{@code 0} means "the fluid in this tank is not declared anywhere", so no amount of it can pay for
     * anything; sending the legacy mB-per-XP number instead would let a client multiply a price by a unit the
     * server never agreed to.
     */
    public int xpPerBucketMilli() {
        XpRate rate = rate();
        return rate == null ? 0 : (int) rate.milliXpPerBucket();
    }

    public FluidStack drainInternal(int amountMb) {
        return tank.drain(amountMb, IFluidHandler.FluidAction.EXECUTE);
    }

    public int fillInternal(FluidStack stack) {
        return tank.fill(stack, IFluidHandler.FluidAction.EXECUTE);
    }

//? if legacy {
    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        // WHY the fluid is mirrored here although the ledger owns it: `/data get block` is the only way an operator
        // can read a tank's contents from inside the game, and the test procedures verify fills, capacity trimming
        // and save round trips with it. A tag without the fluid makes the tank unreadable in play.
        //
        // It stays a mirror and never an authority: a ledger row wins on load (see reconcileWithLedger), so a second
        // copy cannot resurrect contents a payment already spent - the reason the two-writer rule existed is the
        // load-time decision, and that decision is unchanged.
        tank.writeToNBT(tag);
        tag.put("access", access.save());
        if (ownerId != null) {
            tag.putIntArray(OWNER_ID, UUIDUtil.uuidToIntArray(ownerId));
        }
        if (!ownerName.isEmpty()) {
            tag.putString(OWNER_NAME, ownerName);
        }
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        // A read that fails halfway leaves a tank holding neither its old nor its new contents, and publishing
        // that state would overwrite the ledger row that still knows the truth.
        loading = true;
        try {
            // A world saved before the ledger existed still has its contents in the tag; reading it here is what
            // seeds the row for that tank below. Newer saves carry no "Fluid" key and this reads as empty.
            tank.readFromNBT(tag);
            canonicaliseLoadedFluid();
            clampLoadedPoolToCapacity();
        } finally {
            loading = false;
        }
        if (tag.contains("access")) {
            access = AccessList.load(tag.getCompound("access"));
        }
        // A tag without int-array payload decodes as null rather than throwing, which is what an old world
        // (no owner keys at all) and a hand-edited tag both look like - both mean "unclaimed".
        int[] owner = tag.getIntArray(OWNER_ID);
        ownerId = owner.length == 4 ? UUIDUtil.uuidFromIntArray(owner) : null;
        ownerName = tag.getString(OWNER_NAME);
        // The level is not set yet while a chunk is being read, so hydration waits for setLevel: a publish from
        // here would write the empty read-back over the row that holds the real contents.
        hydrate();
    }
//?} else if <1.21.11 {
    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        // WHY the fluid is mirrored here although the ledger owns it: `/data get block` is the only way an operator
        // can read a tank's contents from inside the game, and the test procedures verify fills, capacity trimming
        // and save round trips with it. A tag without the fluid makes the tank unreadable in play.
        //
        // It stays a mirror and never an authority: a ledger row wins on load (see reconcileWithLedger), so a second
        // copy cannot resurrect contents a payment already spent - the reason the two-writer rule existed is the
        // load-time decision, and that decision is unchanged.
        tank.writeToNBT(registries, tag);
        tag.put("access", access.save());
        if (ownerId != null) {
            tag.putIntArray(OWNER_ID, UUIDUtil.uuidToIntArray(ownerId));
        }
        if (!ownerName.isEmpty()) {
            tag.putString(OWNER_NAME, ownerName);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        // A read that fails halfway leaves a tank holding neither its old nor its new contents, and publishing
        // that state would overwrite the ledger row that still knows the truth.
        loading = true;
        try {
            // A world saved before the ledger existed still has its contents in the tag; reading it here is what
            // seeds the row for that tank below. Newer saves carry no "Fluid" key and this reads as empty.
            tank.readFromNBT(registries, tag);
            canonicaliseLoadedFluid();
            clampLoadedPoolToCapacity();
        } finally {
            loading = false;
        }
        if (tag.contains("access")) {
            access = AccessList.load(tag.getCompound("access"));
        }
        // A tag without int-array payload decodes as null rather than throwing, which is what an old world
        // (no owner keys at all) and a hand-edited tag both look like - both mean "unclaimed".
        int[] owner = tag.getIntArray(OWNER_ID);
        ownerId = owner.length == 4 ? UUIDUtil.uuidFromIntArray(owner) : null;
        ownerName = tag.getString(OWNER_NAME);
        // The level is not set yet while a chunk is being read, so hydration waits for setLevel: a publish from
        // here would write the empty read-back over the row that holds the real contents.
        hydrate();
    }
//?} else {
    /*@Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        // WHY the fluid is mirrored here although the ledger owns it: `/data get block` is the only way an operator
        // can read a tank's contents from inside the game, and the test procedures verify fills, capacity trimming
        // and save round trips with it. A tag without the fluid makes the tank unreadable in play.
        //
        // It stays a mirror and never an authority: a ledger row wins on load (see reconcileWithLedger), so a second
        // copy cannot resurrect contents a payment already spent - the reason the two-writer rule existed is the
        // load-time decision, and that decision is unchanged.
        tank.serialize(output);
        output.store("access", CompoundTag.CODEC, access.save());
        if (ownerId != null) {
            output.putIntArray(OWNER_ID, UUIDUtil.uuidToIntArray(ownerId));
        }
        if (!ownerName.isEmpty()) {
            output.putString(OWNER_NAME, ownerName);
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        // A read that fails halfway leaves a tank holding neither its old nor its new contents, and publishing
        // that state would overwrite the ledger row that still knows the truth.
        loading = true;
        try {
            tank.deserialize(input);
            canonicaliseLoadedFluid();
            clampLoadedPoolToCapacity();
        } finally {
            loading = false;
        }
        input.read("access", CompoundTag.CODEC).map(AccessList::load).ifPresent(list -> access = list);
        int[] owner = input.getIntArray(OWNER_ID).orElse(null);
        ownerId = owner != null && owner.length == 4 ? UUIDUtil.uuidFromIntArray(owner) : null;
        ownerName = input.getStringOr(OWNER_NAME, "");
        hydrate();
    }
*///?}

    /**
     * Takes this tank's contents from the ledger, or records the tag's contents when the ledger has no row yet.
     *
     * <p>WHY the row always wins, even when it holds more than the tag did: the tag is no longer written, so the
     * only contents it can carry are leftovers from before this change, or a value an admin wrote with
     * {@code /data}. The ledger is the one the payment path drains, so making anything else authoritative would
     * reopen the split this refactor closed. A row that names a fluid this instance does not have cannot be
     * honoured and the tag is recorded in its place instead.
     */
    private void adoptLedgerOrSeed() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        TankLedger ledger = TankLedger.get(serverLevel.getServer());
        ResourceLocation dimension = serverLevel.dimension().location();
        TankLedger.Row row = ledger.get(dimension, worldPosition);
        if (row == null) {
            publishToLedger();
            return;
        }
        // WHY an empty row loses to a non-empty tag: a save written by 1.0.1 carries no fluid in the tag at all,
        // so the only way to see both is a world whose tag still holds contents from before that release. The
        // 1.0.1 hydration bug emptied rows on the first load and could not put them back; this is what recovers
        // those tanks instead of leaving them empty for good.
        if (row.amountMb() <= 0 && tank.getFluidAmount() > 0) {
            WaystoneXpPaymentMod.LOGGER.warn(
                    "Tank at {} has an empty ledger row but its saved tag still holds {} mB of {}; restoring those "
                            + "contents, which is the 1.0.1 hydration repair",
                    worldPosition.toShortString(), tank.getFluidAmount(), FluidRates.idOf(tank.getFluid()));
            publishToLedger();
            return;
        }
        adoptLedgerContents(row);
    }

    @Override
    public void setLevel(Level level) {
        super.setLevel(level);
        // WHY hydration happens here and not in loadAdditional: that call runs while the chunk is still being read,
        // before a block entity knows which level it belongs to, so the ledger is unreachable from it. Hydrating
        // when the level arrives is what puts the contents back before anything can read them.
        hydrate();
    }

    /**
     * Puts the contents back once the level is known, or marks the client copy as ready.
     *
     * <p>On the client the contents arrived with the update tag, so there is nothing to look up; the flag still
     * matters because it is what lets {@link #publishToLedger} run at all.
     */
    private void hydrate() {
        if (hydrated || level == null) {
            return;
        }
        hydrated = true;
        if (level instanceof ServerLevel) {
            adoptLedgerOrSeed();
        }
    }

    /** Puts the ledger's amount into the tank, resolving the fluid by id when it is not the one already stored. */
    private void adoptLedgerContents(TankLedger.Row row) {
        FluidStack stored = tank.getFluid();
        if (row.fluidId().equals(FluidRates.idOf(stored))) {
            stored = stored.copy();
            stored.setAmount(row.amountMb());
        } else {
            ResourceLocation id = ResourceLocation.tryParse(row.fluidId());
//? if <1.21.11 {
            Fluid fluid = id == null ? null : BuiltInRegistries.FLUID.get(id);
//?} else {
            /*Fluid fluid = id == null ? null
                    : BuiltInRegistries.FLUID.get(id).map(holder -> holder.value()).orElse(null);
*///?}
            if (fluid == null || fluid == Fluids.EMPTY) {
                // The fluid the ledger names is gone from this instance; its row cannot be honoured, so the
                // loaded tank becomes the truth rather than the tank acquiring a fluid the game does not have.
                WaystoneXpPaymentMod.LOGGER.warn("Tank at {} has {} mB recorded by {}, which is not a fluid in this "
                        + "instance; ignoring that record", worldPosition.toShortString(), row.amountMb(),
                        row.fluidId());
                publishToLedger();
                return;
            }
            stored = new FluidStack(fluid, row.amountMb());
        }
        int saved = tank.getFluidAmount();
        tank.setFluid(stored);
        WaystoneXpPaymentMod.LOGGER.info("Tank at {} recovered {} mB from the ledger after holding {} mB in the saved "
                + "world data", worldPosition.toShortString(), row.amountMb(), saved);
    }

    @Override
    public void setChanged() {
        super.setChanged();
        if (!loading) {
            publishToLedger();
        }
        broadcastToClients();
    }

    /**
     * Rewrites a loaded pool onto the still form of its fluid.
     *
     * <p>Worlds saved before this rule existed hold whatever the pipe pushed, which is the flowing id. Left alone such
     * a tank keeps paying nothing (its id is not the one the datapack declared) and the screen shows a fluid name the
     * pack author never wrote. The rewrite happens on load, in place, and preserves the amount.
     */
    private void canonicaliseLoadedFluid() {
        FluidStack stored = tank.getFluid();
        FluidStack still = FluidIds.canonical(stored);
        if (still != stored) {
            WaystoneXpPaymentMod.LOGGER.info("Tank at {} stored the flowing form of its fluid and now holds {}",
                    worldPosition.toShortString(), FluidRates.describe(still));
            tank.setFluid(still);
        }
    }

    /**
     * Trims a loaded pool back to the tank's capacity.
     *
     * <p>{@code FluidTank.readFromNBT} assigns the stored stack without consulting the capacity, so a tank saved
     * before an admin lowered {@code tank.capacityMb}, or a tag written with {@code /data merge}, comes back
     * holding more than the tank can hold - and the screen then reports a pool no code path can ever refill
     * (measured on 2026-10-16: 999,999 mB inside a 4,000 mB tank, surviving a restart).
     */
    private void clampLoadedPoolToCapacity() {
        FluidStack fluid = tank.getFluid();
        int capacity = tank.getCapacity();
        if (fluid.getAmount() > capacity) {
            WaystoneXpPaymentMod.LOGGER.warn("Tank at {} loaded {} mB but its capacity is {} mB - trimming the pool",
                    worldPosition.toShortString(), fluid.getAmount(), capacity);
            FluidStack trimmed = fluid.copy();
            trimmed.setAmount(capacity);
            tank.setFluid(trimmed);
        }
    }

//? if legacy {
    @Override
    public CompoundTag getUpdateTag() {
        // The saved tag carries the fluid since 1.0.3, so the update tag needs no extra write; the client draws the
        // tank and prices a warp entry from these contents.
        return saveWithoutMetadata();
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
//?} else {
    /*@Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        // The saved tag carries the fluid since 1.0.3, so the update tag needs no extra write; the client draws the
        // tank and prices a warp entry from these contents.
        return saveWithoutMetadata(registries);
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this, BlockEntity::getUpdateTag);
    }
*///?}

    /** The client-side preview reads the pool value from the block entity, so changes have to reach clients. */
    private void broadcastToClients() {
        if (level instanceof ServerLevel serverLevel && !serverLevel.isClientSide()) {
            serverLevel.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL);
        }
    }
}
