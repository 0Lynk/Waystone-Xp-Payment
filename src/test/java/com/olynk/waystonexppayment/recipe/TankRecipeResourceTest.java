package com.olynk.waystonexppayment.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Guards the tank recipe that actually ships in the jar.
 *
 * <p>The shared recipe file is valid for every node only after the build adjusts its ingredient shape: 1.21.2
 * switched from {@code {"item": "..."}} objects to compact item ids, while 1.20.1 and 1.21.1 still require
 * the object form. Reading the packaged resource catches a missing rewrite that javac cannot see.
 */
class TankRecipeResourceTest {

    private static final Map<String, String> EXPECTED_INGREDIENTS = Map.of(
            "G", "minecraft:glass",
            "B", "minecraft:bucket",
            "H", "minecraft:hopper",
            "I", "minecraft:iron_ingot");

    private static final String TANK_ID = "waystone_xp_payment:xp_payment_tank";

    @Test
    void packagedTankRecipeUsesTheIngredientShapeThisVersionParses() throws IOException {
        JsonObject recipe;
        try (InputStream in = TankRecipeResourceTest.class.getResourceAsStream(recipePath())) {
            assertNotNull(in, "tank recipe missing from packaged resources");
            recipe = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8))
                    .getAsJsonObject();
        }
        assertEquals("minecraft:crafting_shaped", recipe.get("type").getAsString());
        JsonObject key = recipe.getAsJsonObject("key");
        assertEquals(EXPECTED_INGREDIENTS.keySet(), key.keySet(), "unexpected recipe symbols");
        for (Map.Entry<String, String> entry : EXPECTED_INGREDIENTS.entrySet()) {
            JsonElement ingredient = key.get(entry.getKey());
//? if >=1.21.2 {
            assertTrue(ingredient.isJsonPrimitive() && ingredient.getAsJsonPrimitive().isString(),
                    "1.21.2+ expects compact item ids for key " + entry.getKey() + ", got " + ingredient);
            assertEquals(entry.getValue(), ingredient.getAsString(), "wrong ingredient for key " + entry.getKey());
//?} else {
            assertTrue(ingredient.isJsonObject(),
                    "this version expects an item object for key " + entry.getKey() + ", got " + ingredient);
            JsonObject item = ingredient.getAsJsonObject();
            assertEquals(Set.of("item"), item.keySet(), "unexpected item object for key " + entry.getKey());
            assertTrue(item.get("item").isJsonPrimitive() && item.get("item").getAsJsonPrimitive().isString(),
                    "ingredient id must be a string for key " + entry.getKey());
            assertEquals(entry.getValue(), item.get("item").getAsString(),
                    "wrong ingredient for key " + entry.getKey());
//?}
        }

        JsonArray pattern = recipe.getAsJsonArray("pattern");
        assertEquals(3, pattern.size(), "expected a 3x3 tank recipe");
        for (JsonElement rowElement : pattern) {
            String row = rowElement.getAsString();
            assertEquals(3, row.length(), "pattern rows must be 3 wide");
            for (char symbol : row.toCharArray()) {
                assertTrue(key.has(String.valueOf(symbol)), "pattern symbol is missing from key: " + symbol);
            }
        }

        JsonObject result = recipe.getAsJsonObject("result");
        assertEquals(1, result.get("count").getAsInt());
//? if legacy {
        assertEquals(Set.of("item", "count"), result.keySet(), "1.20.1 result uses the item field");
        assertEquals(TANK_ID, result.get("item").getAsString());
//?} else {
        assertEquals(Set.of("id", "count"), result.keySet(), "1.21+ result uses the id field");
        assertEquals(TANK_ID, result.get("id").getAsString());
//?}
    }

    private static String recipePath() {
//? if legacy {
        return "/data/waystone_xp_payment/recipes/xp_payment_tank.json";
//?} else {
        return "/data/waystone_xp_payment/recipe/xp_payment_tank.json";
//?}
    }
}
