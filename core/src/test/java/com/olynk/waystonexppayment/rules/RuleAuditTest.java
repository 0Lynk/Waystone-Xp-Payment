package com.olynk.waystonexppayment.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.olynk.waystonexppayment.rules.RuleAudit.Facts;
import com.olynk.waystonexppayment.rules.RuleAudit.Finding;
import com.olynk.waystonexppayment.rules.RuleAudit.Report;
import com.olynk.waystonexppayment.rules.RuleAudit.Status;

class RuleAuditTest {

    /** The shipped template: fluid effect on, no native XP cost, both non-XP guards kept. */
    private static Facts good() {
        return new Facts(true, false, true, true, false, false, false, false);
    }

    @Test
    void defaultRuleShapeIsInert() {
        Report report = RuleAudit.audit(new Facts(false, true, true, true, false, false, false, false));
        assertEquals(Status.INERT, report.status());
        assertEquals(List.of(Finding.FLUID_NOT_REFERENCED), report.findings());
        assertFalse(report.isUsable());
    }

    @Test
    void shippedRuleShapeIsActive() {
        Report report = RuleAudit.audit(good());
        assertEquals(Status.ACTIVE, report.status());
        assertTrue(report.findings().isEmpty());
        assertTrue(report.isUsable());
    }

    @Test
    void coexistingNativeXpCostIsConflict() {
        Report report = RuleAudit.audit(new Facts(true, true, true, true, false, false, false, false));
        assertEquals(Status.CONFLICT, report.status());
        assertEquals(List.of(Finding.DUAL_XP_COST), report.findings());
    }

    @Test
    void conflictOutranksMissingGuards() {
        Report report = RuleAudit.audit(new Facts(true, true, false, false, false, false, false, false));
        assertEquals(Status.CONFLICT, report.status());
        assertTrue(report.findings().contains(Finding.DUAL_XP_COST));
        assertTrue(report.findings().contains(Finding.MISSING_DAMAGE_ITEM));
        assertTrue(report.findings().contains(Finding.MISSING_COOLDOWN_COST));
    }

    @Test
    void missingDamageGuardIsCustomUnverified() {
        Report report = RuleAudit.audit(new Facts(true, false, false, true, false, false, false, false));
        assertEquals(Status.CUSTOM_UNVERIFIED, report.status());
        assertEquals(List.of(Finding.MISSING_DAMAGE_ITEM), report.findings());
    }

    @Test
    void missingCooldownGuardIsCustomUnverified() {
        Report report = RuleAudit.audit(new Facts(true, false, true, false, false, false, false, false));
        assertEquals(Status.CUSTOM_UNVERIFIED, report.status());
        assertEquals(List.of(Finding.MISSING_COOLDOWN_COST), report.findings());
    }

    @Test
    void unresolvedImportOrCycleIsCustomUnverified() {
        Report unresolved = RuleAudit.audit(new Facts(true, false, true, true, true, false, false, false));
        assertEquals(Status.CUSTOM_UNVERIFIED, unresolved.status());
        assertTrue(unresolved.findings().contains(Finding.UNRESOLVED_IMPORT));

        Report cycle = RuleAudit.audit(new Facts(true, false, true, true, false, true, false, false));
        assertEquals(Status.CUSTOM_UNVERIFIED, cycle.status());
        assertTrue(cycle.findings().contains(Finding.IMPORT_CYCLE));
    }

    @Test
    void parseErrorIsError() {
        Report report = RuleAudit.audit(new Facts(false, false, false, false, false, false, false, true));
        assertEquals(Status.ERROR, report.status());
        assertEquals(List.of(Finding.PARSE_ERROR), report.findings());
    }

    @Test
    void missingRootImportIsError() {
        Report report = RuleAudit.audit(new Facts(false, false, false, false, false, false, true, false));
        assertEquals(Status.ERROR, report.status());
        assertEquals(List.of(Finding.RULE_MISSING), report.findings());
    }
}
