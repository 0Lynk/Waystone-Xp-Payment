package com.olynk.waystonexppayment.block.entity;

/**
 * The tank edit rule without a player to ask.
 *
 * <p>WHY it lives outside {@link XpPaymentTankBlockEntity}: on 1.21.11 loading the block entity class initialises
 * {@code AttachmentHolder}, which requires a running FML loader, so its static methods can no longer be unit
 * tested. Keeping the truth table in a plain class lets the test run on every version.
 */
final class EditRights {
    private EditRights() {
    }

    /** Whether an edit is allowed: whoever the tank admits, or an operator's escape hatch. */
    static boolean editAllowed(boolean ownerOrTeamMate, boolean operator) {
        return ownerOrTeamMate || operator;
    }
}
