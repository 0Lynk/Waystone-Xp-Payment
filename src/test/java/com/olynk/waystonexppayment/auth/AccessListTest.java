package com.olynk.waystonexppayment.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.core.UUIDUtil;

/**
 * NBT round-trip for the access list, including the entry that fails to parse.
 *
 * <p>Regression for the 2026-10-16 finding: one truncated int array used to clear the whole set, so a tank that
 * had been shared with several players came back allowing nobody.
 */
class AccessListTest {

    private static final UUID GOOD = UUID.fromString("11111111-2222-3333-4444-555555555555");
    private static final UUID TEAM = UUID.fromString("66666666-7777-8888-9999-000000000000");

    @Test
    void oneMalformedEntryDoesNotDropTheRestOfTheList() {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("whitelist", true);
        ListTag players = new ListTag();
        players.add(new IntArrayTag(UUIDUtil.uuidToIntArray(GOOD)));
        players.add(new IntArrayTag(new int[] {1, 2, 3}));
        tag.put("playerUuids", players);

        AccessList loaded = AccessList.load(tag);

        assertTrue(loaded.isPlayerListed(GOOD), "the good UUID must survive its malformed neighbour");
        assertEquals(Set.of(GOOD), loaded.players());
    }

    @Test
    void anEmptyListLoadsAsEmpty() {
        CompoundTag tag = new CompoundTag();
        tag.put("playerUuids", new ListTag());
        tag.put("teamUuids", new ListTag());

        AccessList loaded = AccessList.load(tag);

        assertTrue(loaded.players().isEmpty());
        assertTrue(loaded.teams().isEmpty());
    }

    @Test
    void saveAndLoadKeepTheSameUuidsAndMode() {
        AccessList list = new AccessList();
        list.setWhitelist(false);
        list.addPlayer(GOOD);
        list.addTeam(TEAM);

        AccessList reloaded = AccessList.load(list.save());

        assertEquals(Set.of(GOOD), reloaded.players());
        assertEquals(Set.of(TEAM), reloaded.teams());
        assertFalse(reloaded.isWhitelist());
    }

    @Test
    void theCapStopsNewEntriesButKeepsExistingOnes() {
        // WHY the cap is a rule and not a UI check: XppServerHandler re-adds whatever the client sends, so a
        // modified client could otherwise grow a tank's list without limit - and every ledger row carries the
        // whole list, so the cost multiplies by the number of tanks.
        AccessList list = new AccessList();
        for (int i = 0; i < AccessList.MAX_ENTRIES; i++) {
            assertTrue(list.addPlayer(new UUID(0L, i + 1L)), "entry " + i + " must fit");
        }
        assertEquals(AccessList.MAX_ENTRIES, list.totalEntries());
        assertTrue(list.isFull());

        assertFalse(list.addPlayer(new UUID(0L, 9999L)), "a new entry past the cap must be refused");
        assertEquals(AccessList.MAX_ENTRIES, list.totalEntries());

        assertFalse(list.addPlayer(new UUID(0L, 1L)), "re-adding an existing id changes nothing");
        assertFalse(list.addTeam(new UUID(1L, 1L)), "the cap counts players and teams together");
    }

    @Test
    void loadingKeepsAnOverCapListInsteadOfTruncatingIt() {
        // WHY: a world saved before the cap may hold more entries, and dropping some at load would revoke access
        // from players who never saw a reason for it. The owner trims such a list by hand.
        // A saved list this large can only come from a world written before the cap, so build the NBT by hand
        // instead of going through addPlayer (which would refuse the last five entries).
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("whitelist", true);
        ListTag uuids = new ListTag();
        for (int i = 0; i < AccessList.MAX_ENTRIES + 5; i++) {
            uuids.add(new IntArrayTag(UUIDUtil.uuidToIntArray(new UUID(0L, i + 1L))));
        }
        tag.put("playerUuids", uuids);

        AccessList reloaded = AccessList.load(tag);

        assertEquals(AccessList.MAX_ENTRIES + 5, reloaded.totalEntries());
        assertTrue(reloaded.isFull());
    }
}
