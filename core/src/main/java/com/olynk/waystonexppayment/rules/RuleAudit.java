package com.olynk.waystonexppayment.rules;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure audit of the effective Waystones warp-requirements rule shape.
 *
 * <p>Kept free of Minecraft and Shogi types so the decision table can be unit-tested without a server. The
 * adapter walks the compiled effect tree and reports only facts; every verdict lives here.
 */
public final class RuleAudit {

    public enum Status {
        /** Our fluid effect is reachable, no native XP cost coexists, and the non-XP guards are present. */
        ACTIVE,
        /** The rule does not reach our fluid effect (usually Waystones' own default XP rules). */
        INERT,
        /** Both our fluid effect and a native XP cost are reachable, so a trip could be charged twice. */
        CONFLICT,
        /** Our effect is present but the rule shape differs from the shipped template in a way we cannot verify. */
        CUSTOM_UNVERIFIED,
        /** The rule file or one of its imports is missing or cannot be parsed. */
        ERROR
    }

    public enum Finding {
        FLUID_NOT_REFERENCED,
        DUAL_XP_COST,
        MISSING_DAMAGE_ITEM,
        MISSING_COOLDOWN_COST,
        UNRESOLVED_IMPORT,
        IMPORT_CYCLE,
        RULE_MISSING,
        PARSE_ERROR
    }

    /**
     * Facts extracted from the effective rule tree.
     *
     * @param fluidPayment     our {@code waystone_xp_payment:fluid_payment} effect is reachable
     * @param nativeXpCost     a built-in Shogi XP cost is reachable alongside our effect
     * @param damageItem       {@code shogi:damage_item} is reachable (warp-stone durability)
     * @param cooldownCost     {@code shogi:cooldown_cost} is reachable (inventory button cooldown)
     * @param unresolvedImport a nested {@code use()} target is missing
     * @param importCycle      a {@code use()} chain loops
     * @param ruleMissing      the configured {@code waystones:warp_requirements} imports a rule that does not exist
     * @param parseError       the rule file or a payload could not be parsed
     */
    public record Facts(boolean fluidPayment, boolean nativeXpCost, boolean damageItem, boolean cooldownCost,
                        boolean unresolvedImport, boolean importCycle, boolean ruleMissing, boolean parseError) {
    }

    public record Report(Status status, List<Finding> findings) {
        public Report {
            findings = List.copyOf(findings);
        }

        public boolean isUsable() {
            return status == Status.ACTIVE;
        }
    }

    private RuleAudit() {
    }

    public static Report audit(Facts facts) {
        List<Finding> findings = new ArrayList<>();
        if (facts.parseError() || facts.ruleMissing()) {
            if (facts.parseError()) {
                findings.add(Finding.PARSE_ERROR);
            }
            if (facts.ruleMissing()) {
                findings.add(Finding.RULE_MISSING);
            }
            return new Report(Status.ERROR, findings);
        }
        if (!facts.fluidPayment()) {
            findings.add(Finding.FLUID_NOT_REFERENCED);
        }
        if (facts.fluidPayment() && facts.nativeXpCost()) {
            findings.add(Finding.DUAL_XP_COST);
        }
        if (facts.fluidPayment() && !facts.damageItem()) {
            findings.add(Finding.MISSING_DAMAGE_ITEM);
        }
        if (facts.fluidPayment() && !facts.cooldownCost()) {
            findings.add(Finding.MISSING_COOLDOWN_COST);
        }
        if (facts.unresolvedImport()) {
            findings.add(Finding.UNRESOLVED_IMPORT);
        }
        if (facts.importCycle()) {
            findings.add(Finding.IMPORT_CYCLE);
        }

        Status status;
        if (facts.fluidPayment() && facts.nativeXpCost()) {
            status = Status.CONFLICT;
        } else if (facts.unresolvedImport() || facts.importCycle()
                || (facts.fluidPayment() && (!facts.damageItem() || !facts.cooldownCost()))) {
            status = Status.CUSTOM_UNVERIFIED;
        } else if (!facts.fluidPayment()) {
            status = Status.INERT;
        } else {
            status = Status.ACTIVE;
        }
        return new Report(status, findings);
    }
}
