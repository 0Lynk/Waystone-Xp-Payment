package com.olynk.waystonexppayment.compat.shogi;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

/**
 * Locks the bundled Shogi rule template to the contract documented in docs/26.2-Shogi规则集成.md.
 *
 * <p>Shogi does not ship a validator that fails on a missing cost, so a template that silently drops the warp-stone
 * damage, the inventory-button cooldown, or accidentally assigns {@code $xp_points_cost} (which auto-applies
 * Waystones' native XP cost) would only surface in-game as a double charge or free teleports.
 */
class ShogiRuleTemplateTest {

    private static final String RESOURCE = "/data/waystone_xp_payment/waystones/rules/fluid_warp_requirements.json";

    @Test
    void bundledRuleKeepsFluidPaymentAndNonXpGuards() throws IOException {
        List<String> rules = readRules();
        String joined = String.join("\n", rules);
        assertTrue(joined.contains("waystone_xp_payment:fluid_payment($fluid_trip_cost)"),
                "the template must charge through our Shogi effect: " + rules);
        assertTrue(joined.contains("is_warp_stone -> damage_item(80)"), ruleMessage(rules));
        assertTrue(joined.contains("cooldown_cost('inventory_button', $inventory_button_cooldown)"),
                ruleMessage(rules));
        assertTrue(joined.contains("$uses_xp #= and(any(source(is_waystone), source(is_warp_stone)), "
                + "not(target(is_fleeting_memorial)))"), ruleMessage(rules));
        assertFalse(joined.contains("$xp_points_cost"),
                "assigning $xp_points_cost auto-applies Waystones' native XP cost: " + rules);
        assertFalse(joined.contains("$xp_level_cost"),
                "assigning $xp_level_cost auto-applies Waystones' native XP cost: " + rules);
    }

    @Test
    void bundledRuleStartsWithTheDefaultSettingsNamespace() throws IOException {
        List<String> rules = readRules();
        for (String setting : List.of("$xp_per_block = 0.01", "$min_xp_cost = 0", "$max_xp_cost = 27",
                "$interdimensional_xp_cost = 27", "$inventory_button_cooldown = '300s'")) {
            assertTrue(rules.contains(setting), "missing default setting " + setting + " in " + rules);
        }
    }

    private static String ruleMessage(List<String> rules) {
        return "bundled rule lost a required clause: " + rules;
    }

    private static List<String> readRules() throws IOException {
        try (InputStream in = ShogiRuleTemplateTest.class.getResourceAsStream(RESOURCE)) {
            assertTrue(in != null, "bundled rule resource missing: " + RESOURCE);
            JsonElement parsed = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            assertTrue(parsed.isJsonArray(), "bundled rule must be a JSON array of rule strings");
            JsonArray array = parsed.getAsJsonArray();
            List<String> rules = new ArrayList<>();
            for (JsonElement element : array) {
                assertTrue(element.isJsonPrimitive() && element.getAsJsonPrimitive().isString(),
                        "bundled rule entries must be strings");
                rules.add(element.getAsString());
            }
            assertFalse(rules.isEmpty(), "bundled rule is empty");
            return rules;
        }
    }
}
