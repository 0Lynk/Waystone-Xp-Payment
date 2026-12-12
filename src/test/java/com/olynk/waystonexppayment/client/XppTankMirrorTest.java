package com.olynk.waystonexppayment.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.olynk.waystonexppayment.net.XppTankSyncPayload;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

/**
 * The client's copy of a server push, and the revision gate that keeps an old full sync from overwriting a newer
 * drain.
 *
 * <p>This is the whole "button greys out while a pipe empties the tank" mechanism from the client side: the only
 * two states are "the server said something" and "not yet", and the latter is not a permission decision.
 */
class XppTankMirrorTest {

    private static final ResourceLocation OVERWORLD = ResourceLocation.fromNamespaceAndPath("minecraft", "overworld");
    private static final BlockPos POS = new BlockPos(1, 2, 3);
    private static final BlockPos POS2 = new BlockPos(4, 5, 6);

    @BeforeEach
    void reset() {
        XppTankMirror.clear();
    }

    @Test
    void aPushBecomesReadable() {
        XppTankMirror.accept(new XppTankSyncPayload(OVERWORLD,
                List.of(XppTankSyncPayload.Entry.of(POS, 900, 100, 5L))));

        assertEquals(900, XppTankMirror.get(OVERWORLD, POS).poolXp());
        assertTrue(XppTankMirror.paying(OVERWORLD, POS).isPresent());
    }

    @Test
    void anOlderPushCannotOverwriteANewerOne() {
        XppTankMirror.accept(new XppTankSyncPayload(OVERWORLD,
                List.of(XppTankSyncPayload.Entry.of(POS, 0, 100, 9L))));
        XppTankMirror.accept(new XppTankSyncPayload(OVERWORLD,
                List.of(XppTankSyncPayload.Entry.of(POS, 900, 100, 4L))));

        assertEquals(0, XppTankMirror.get(OVERWORLD, POS).poolXp(), "a stale sync must not re-light the button");
    }

    @Test
    void aNewerPushOfTheSameRevisionWins() {
        XppTankMirror.accept(new XppTankSyncPayload(OVERWORLD,
                List.of(XppTankSyncPayload.Entry.of(POS, 100, 100, 3L))));
        XppTankMirror.accept(new XppTankSyncPayload(OVERWORLD,
                List.of(XppTankSyncPayload.Entry.of(POS, 250, 100, 3L))));

        assertEquals(250, XppTankMirror.get(OVERWORLD, POS).poolXp());
    }

    @Test
    void aGoneSlotStopsCountingAsPayableButStaysKnown() {
        XppTankMirror.accept(new XppTankSyncPayload(OVERWORLD,
                List.of(XppTankSyncPayload.Entry.of(POS, 900, 100, 1L))));
        XppTankMirror.accept(new XppTankSyncPayload(OVERWORLD,
                List.of(XppTankSyncPayload.Entry.gone(POS, 2L))));

        assertTrue(XppTankMirror.paying(OVERWORLD, POS).isEmpty());
        assertEquals(false, XppTankMirror.get(OVERWORLD, POS).present());
    }

    @Test
    void aSlotTheViewerMayNotPayFromIsNotOffered() {
        XppTankMirror.accept(new XppTankSyncPayload(OVERWORLD,
                List.of(new XppTankSyncPayload.Entry(POS, true, 900, 100, false, 1L))));

        assertTrue(XppTankMirror.paying(OVERWORLD, POS).isEmpty());
    }

    @Test
    void entriesAreKeyedByDimensionAndPosition() {
        XppTankMirror.accept(new XppTankSyncPayload(OVERWORLD,
                List.of(XppTankSyncPayload.Entry.of(POS, 900, 100, 1L),
                        XppTankSyncPayload.Entry.of(POS2, 10, 100, 2L))));

        assertEquals(10, XppTankMirror.get(OVERWORLD, POS2).poolXp());
        assertNull(XppTankMirror.get(ResourceLocation.fromNamespaceAndPath("minecraft", "the_nether"), POS));
    }

    @Test
    void clearingForgetsEverything() {
        XppTankMirror.accept(new XppTankSyncPayload(OVERWORLD,
                List.of(XppTankSyncPayload.Entry.of(POS, 900, 100, 1L))));

        XppTankMirror.clear();

        assertNull(XppTankMirror.get(OVERWORLD, POS));
    }
}
