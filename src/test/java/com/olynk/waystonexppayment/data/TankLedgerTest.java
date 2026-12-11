package com.olynk.waystonexppayment.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

/**
 * The ledger's own contract: when a publish counts as a change, what a drain is allowed to take, and whether a
 * saved row survives a round trip.
 *
 * <p>The revision rule is the one clients depend on - a push carrying an older revision must not overwrite a newer
 * one - so it is pinned here instead of being left to the codec.
 */
class TankLedgerTest {

    private static final ResourceLocation OVERWORLD = ResourceLocation.fromNamespaceAndPath("minecraft", "overworld");
    private static final BlockPos POS = new BlockPos(10, 64, -3);
    private static final String XP_JUICE = "create_enchantment_industry:experience";

    private static TankLedger ledgerWith(int amountMb) {
        TankLedger ledger = new TankLedger();
        ledger.publish(OVERWORLD, POS, XP_JUICE, amountMb, new CompoundTag());
        // The publishing itself is a change; these tests only care about the ones made after it.
        ledger.takeChanges();
        return ledger;
    }

    @Test
    void anUnpublishedSlotHasNoRow() {
        assertNull(new TankLedger().get(OVERWORLD, POS));
    }

    @Test
    void republishingTheSameContentsKeepsTheRevision() {
        TankLedger ledger = ledgerWith(1000);
        long first = ledger.get(OVERWORLD, POS).revision();

        ledger.publish(OVERWORLD, POS, XP_JUICE, 1000, new CompoundTag());

        assertEquals(first, ledger.get(OVERWORLD, POS).revision(), "an unchanged tank must not go on the wire");
        assertTrue(ledger.takeChanges().isEmpty());
    }

    @Test
    void aChangedAmountBumpsTheRevisionAndQueuesOneChange() {
        TankLedger ledger = ledgerWith(1000);
        long first = ledger.get(OVERWORLD, POS).revision();

        ledger.publish(OVERWORLD, POS, XP_JUICE, 700, new CompoundTag());

        assertEquals(first + 1, ledger.get(OVERWORLD, POS).revision());
        assertEquals(700, ledger.get(OVERWORLD, POS).amountMb());
        assertEquals(1, ledger.takeChanges().size());
        assertTrue(ledger.takeChanges().isEmpty(), "changes are handed out once");
    }

    @Test
    void aDrainTakesWhatIsThereAndNeverMore() {
        TankLedger ledger = ledgerWith(500);

        assertEquals(200, ledger.drain(OVERWORLD, POS, 200));
        assertEquals(300, ledger.get(OVERWORLD, POS).amountMb());
        assertEquals(300, ledger.drain(OVERWORLD, POS, 900), "draining past the contents takes only what exists");
        assertEquals(0, ledger.get(OVERWORLD, POS).amountMb());
        assertEquals(0, ledger.drain(OVERWORLD, POS, 1), "a dry row must refuse rather than go negative");
    }

    @Test
    void drainingASlotWithNoRowTakesNothing() {
        assertEquals(0, new TankLedger().drain(OVERWORLD, POS, 10));
    }

    @Test
    void aCreditRaisesTheRecordedAmount() {
        TankLedger ledger = ledgerWith(0);

        ledger.credit(OVERWORLD, POS, 400);

        assertEquals(400, ledger.get(OVERWORLD, POS).amountMb());
    }

    @Test
    void aCreditWithoutARowDoesNotInventOne() {
        TankLedger ledger = new TankLedger();

        ledger.credit(OVERWORLD, POS, 400);

        assertNull(ledger.get(OVERWORLD, POS));
    }

    @Test
    void forgettingRemovesTheRow() {
        TankLedger ledger = ledgerWith(1000);

        ledger.forget(OVERWORLD, POS);

        assertNull(ledger.get(OVERWORLD, POS));
    }

    @Test
    void aSavedLedgerLoadsBackWithItsRows() {
        TankLedger ledger = ledgerWith(1234);
        CompoundTag tag = ledger.save(new CompoundTag(), null);
        ListTag rows = tag.getList("rows", Tag.TAG_COMPOUND);
        assertNotNull(rows, "a saved ledger must keep its row list");

        TankLedger loaded = TankLedger.load(tag, null);

        assertEquals(1234, loaded.get(OVERWORLD, POS).amountMb());
        assertEquals(XP_JUICE, loaded.get(OVERWORLD, POS).fluidId());
        assertEquals(ledger.revision(), loaded.revision(), "the revision counter must survive the save");
    }

    @Test
    void anAccessListTravelsWithTheRow() {
        CompoundTag access = new CompoundTag();
        access.putBoolean("whitelist", false);
        TankLedger ledger = new TankLedger();
        ledger.publish(OVERWORLD, POS, XP_JUICE, 10, access);

        TankLedger loaded = TankLedger.load(ledger.save(new CompoundTag(), null), null);

        // Rows carry the access list as its saved NBT, so an unchanged list must come back byte-equal rather than
        // merely "some empty list" - the revision gate compares it that way.
        assertFalse(loaded.get(OVERWORLD, POS).access().getBoolean("whitelist"));
    }
}
