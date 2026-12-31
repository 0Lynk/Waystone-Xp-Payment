package com.olynk.waystonexppayment.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

import org.junit.jupiter.api.Test;

/**
 * Covers the ledger's in-memory bookkeeping: what a publish, drain, credit and forget do to the rows and to the
 * revision that the client mirror and the two on-disk copies both trust.
 *
 * <p>WHY these run against the plain object: the ledger is created by a server, but nothing in these rules needs
 * one - they are map writes plus a counter, which is exactly the part that has to keep the promise "a payment
 * that went through the ledger stays gone".
 */
class TankLedgerTest {

    private static final ResourceLocation OVERWORLD = ResourceLocation.fromNamespaceAndPath("minecraft", "overworld");
    private static final ResourceLocation NETHER = ResourceLocation.fromNamespaceAndPath("minecraft", "the_nether");
    private static final BlockPos TANK = new BlockPos(4, 70, -9);
    private static final String EXPERIENCE = "create_enchantment_industry:experience";

    private final TankLedger ledger = new TankLedger();

    @Test
    void publishRecordsContentsAndReturnsTheirRevision() {
        long revision = ledger.publish(OVERWORLD, TANK, EXPERIENCE, 1500, new CompoundTag());

        assertTrue(revision > 0);
        TankLedger.Row row = ledger.get(OVERWORLD, TANK);
        assertNotNull(row);
        assertEquals(EXPERIENCE, row.fluidId());
        assertEquals(1500, row.amountMb());
        assertEquals(revision, row.revision());
        assertEquals(revision, ledger.revision());
    }

    @Test
    void publishWithoutChangeKeepsTheRevisionAndEmitsNothing() {
        long first = ledger.publish(OVERWORLD, TANK, EXPERIENCE, 1500, new CompoundTag());
        ledger.takeChanges();

        long second = ledger.publish(OVERWORLD, TANK, EXPERIENCE, 1500, new CompoundTag());

        assertEquals(first, second, "a pipe re-sending the same amount must not bump the revision");
        assertTrue(ledger.takeChanges().isEmpty(), "no change means nothing to push to the client");
    }

    @Test
    void publishWithNewContentsBumpsTheRevisionAndReportsTheChange() {
        long first = ledger.publish(OVERWORLD, TANK, EXPERIENCE, 1500, new CompoundTag());
        ledger.takeChanges();

        long second = ledger.publish(OVERWORLD, TANK, EXPERIENCE, 1200, new CompoundTag());

        assertTrue(second > first);
        List<TankLedger.Change> changes = ledger.takeChanges();
        assertEquals(1, changes.size());
        assertEquals(1200, changes.get(0).row().amountMb());
        assertTrue(ledger.takeChanges().isEmpty(), "changes are handed out once");
    }

    @Test
    void drainPaysOnlyForWhatTheRowActuallyHolds() {
        ledger.publish(OVERWORLD, TANK, EXPERIENCE, 400, new CompoundTag());

        assertEquals(400, ledger.drain(OVERWORLD, TANK, 1000), "asking for more than a tank holds takes what is there");
        assertEquals(0, ledger.get(OVERWORLD, TANK).amountMb());
    }

    @Test
    void drainTakesExactlyWhatWasAskedWhenTheRowHasEnough() {
        ledger.publish(OVERWORLD, TANK, EXPERIENCE, 400, new CompoundTag());

        assertEquals(250, ledger.drain(OVERWORLD, TANK, 250));
        assertEquals(150, ledger.get(OVERWORLD, TANK).amountMb());
    }

    @Test
    void drainOfAnEmptyOrMissingRowReturnsNothing() {
        assertEquals(0, ledger.drain(OVERWORLD, TANK, 500), "a slot nobody recorded cannot pay");

        ledger.publish(OVERWORLD, TANK, EXPERIENCE, 0, new CompoundTag());
        assertEquals(0, ledger.drain(OVERWORLD, TANK, 500));
    }

    @Test
    void creditPutsRolledBackFluidBack() {
        ledger.publish(OVERWORLD, TANK, EXPERIENCE, 400, new CompoundTag());
        ledger.drain(OVERWORLD, TANK, 100);

        ledger.credit(OVERWORLD, TANK, 100);

        assertEquals(400, ledger.get(OVERWORLD, TANK).amountMb());
    }

    @Test
    void creditDoesNotResurrectAForgottenTank() {
        ledger.credit(OVERWORLD, TANK, 500);

        assertNull(ledger.get(OVERWORLD, TANK), "a tank broken mid-trip must not gain contents from a rollback");
    }

    @Test
    void forgetRemovesTheRowAndReportsItAsGone() {
        ledger.publish(OVERWORLD, TANK, EXPERIENCE, 400, new CompoundTag());
        ledger.takeChanges();

        ledger.forget(OVERWORLD, TANK);

        assertNull(ledger.get(OVERWORLD, TANK));
        List<TankLedger.Change> changes = ledger.takeChanges();
        assertEquals(1, changes.size());
        assertNull(changes.get(0).row(), "a removal is a change carrying no row");
    }

    @Test
    void rowsOfDifferentDimensionsDoNotCollide() {
        ledger.publish(OVERWORLD, TANK, EXPERIENCE, 400, new CompoundTag());
        ledger.publish(NETHER, TANK, EXPERIENCE, 900, new CompoundTag());

        assertEquals(400, ledger.get(OVERWORLD, TANK).amountMb());
        assertEquals(900, ledger.get(NETHER, TANK).amountMb());
    }

    @Test
    void theCapRefusesNewSlotsButKeepsTheOnesAlreadyRecorded() {
        for (int i = 0; i < TankLedger.MAX_ROWS; i++) {
            ledger.publish(OVERWORLD, new BlockPos(i, 64, 0), EXPERIENCE, 100, new CompoundTag());
        }

        ledger.publish(OVERWORLD, new BlockPos(MAX_PLUS_ONE_X, 64, 0), EXPERIENCE, 100, new CompoundTag());
        assertNull(ledger.get(OVERWORLD, new BlockPos(MAX_PLUS_ONE_X, 64, 0)),
                "past the cap a new tank is simply not recorded");

        long revision = ledger.publish(OVERWORLD, new BlockPos(0, 64, 0), EXPERIENCE, 250, new CompoundTag());
        assertTrue(revision > 0, "a tank that already has a row keeps working after the cap");
        assertEquals(250, ledger.get(OVERWORLD, new BlockPos(0, 64, 0)).amountMb());
    }

    private static final int MAX_PLUS_ONE_X = TankLedger.MAX_ROWS;

    @Test
    void drainToZeroKeepsTheRowSoARollbackCanRestoreIt() {
        // WHY this is a rule and not an implementation detail: the rollback path credits the row it charged, and a
        // drain that deleted the row would make that credit a no-op - fluid a failed teleport had taken would be
        // gone. Only the tank itself (publishToLedger) is allowed to give a row back.
        ledger.publish(OVERWORLD, TANK, EXPERIENCE, 100, new CompoundTag());

        assertEquals(100, ledger.drain(OVERWORLD, TANK, 100));
        TankLedger.Row emptied = ledger.get(OVERWORLD, TANK);
        assertNotNull(emptied, "a drained row must survive at 0 mB");
        assertEquals(0, emptied.amountMb());

        ledger.credit(OVERWORLD, TANK, 100);
        assertEquals(100, ledger.get(OVERWORLD, TANK).amountMb());
    }

    @Test
    void forgetOfAMissingRowEmitsNoChangeAndBumpsNoRevision() {
        // WHY idempotence matters: an empty unrestricted tank calls forget from every setChanged(), and a pipe that
        // keeps nudging an empty tank would otherwise put a payload on the wire every tick.
        long before = ledger.revision();

        ledger.forget(OVERWORLD, TANK);

        assertEquals(before, ledger.revision());
        assertTrue(ledger.takeChanges().isEmpty());
    }
}
