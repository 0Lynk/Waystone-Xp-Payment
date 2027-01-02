package com.olynk.waystonexppayment.recipe;

//? if !legacy {
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
//?} else {
/*import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;

import net.minecraft.network.FriendlyByteBuf;
*///?}
import net.minecraft.resources.ResourceLocation;
//? if !modern {
import net.minecraft.world.item.crafting.RecipeSerializer;
//?}

/**
 * Serializer for {@link XpFluidRecipe}: datapack JSON plus a hand-written stream codec.
 *
 * <p>Both fields are required on purpose. An old pack that still writes {@code mb_per_xp} (or {@code tag}) fails to
 * parse and is dropped by the recipe manager with an error, which is louder than silently charging the wrong rate.
 */
//? if legacy {
public class XpFluidRecipeSerializer implements RecipeSerializer<XpFluidRecipe> {
//?} else if !modern {
/*public final class XpFluidRecipeSerializer implements RecipeSerializer<XpFluidRecipe> {
*///?} else {
/*public final class XpFluidRecipeSerializer {
*///?}

//? if legacy {
    @Override
    public XpFluidRecipe fromJson(ResourceLocation recipeId, JsonObject json) {
        if (!json.has("fluid") || !json.get("fluid").isJsonPrimitive()
                || !json.getAsJsonPrimitive("fluid").isString()) {
            throw new JsonSyntaxException("Expected string field 'fluid'");
        }
        String fluidText = json.get("fluid").getAsString();
        ResourceLocation fluid = ResourceLocation.tryParse(fluidText);
        if (fluid == null) {
            throw new JsonSyntaxException("Invalid fluid id: " + fluidText);
        }
        if (!json.has("xp_per_bucket") || !json.get("xp_per_bucket").isJsonPrimitive()
                || !json.getAsJsonPrimitive("xp_per_bucket").isNumber()) {
            throw new JsonSyntaxException("Expected number field 'xp_per_bucket'");
        }
        return new XpFluidRecipe(recipeId, fluid, json.get("xp_per_bucket").getAsDouble());
    }

    @Override
    public XpFluidRecipe fromNetwork(ResourceLocation recipeId, FriendlyByteBuf buffer) {
        return new XpFluidRecipe(recipeId, buffer.readResourceLocation(), buffer.readDouble());
    }

    @Override
    public void toNetwork(FriendlyByteBuf buffer, XpFluidRecipe recipe) {
        buffer.writeResourceLocation(recipe.fluid());
        buffer.writeDouble(recipe.xpPerBucket());
    }
//?} else {
    /*public static final MapCodec<XpFluidRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                    ResourceLocation.CODEC.fieldOf("fluid").forGetter(XpFluidRecipe::fluid),
                    Codec.DOUBLE.fieldOf("xp_per_bucket").forGetter(XpFluidRecipe::xpPerBucket))
            .apply(instance, XpFluidRecipe::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, XpFluidRecipe> STREAM_CODEC = StreamCodec.of(
            (buffer, recipe) -> {
                buffer.writeResourceLocation(recipe.fluid());
                buffer.writeDouble(recipe.xpPerBucket());
            },
            buffer -> new XpFluidRecipe(buffer.readResourceLocation(), buffer.readDouble()));

    // No @Override here: 26.2 turns RecipeSerializer into a final record and builds it from these two codecs.
    public MapCodec<XpFluidRecipe> codec() {
        return CODEC;
    }

    public StreamCodec<RegistryFriendlyByteBuf, XpFluidRecipe> streamCodec() {
        return STREAM_CODEC;
    }
    *///?}
}
