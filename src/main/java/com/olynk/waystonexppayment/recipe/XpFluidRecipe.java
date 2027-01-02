package com.olynk.waystonexppayment.recipe;

import com.olynk.waystonexppayment.fluid.FluidDeclaration;
import com.olynk.waystonexppayment.fluid.XpRate;
import com.olynk.waystonexppayment.registry.XppRegistry;

import javax.annotation.Nullable;

//? if legacy {
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.SimpleContainer;
//?} else if !modern {
import net.minecraft.core.HolderLookup;
//?}
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
//? if >=1.21.11 {
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.RecipeBookCategories;
import net.minecraft.world.item.crafting.RecipeBookCategory;
//?}
//? if !legacy {
import net.minecraft.world.item.crafting.RecipeInput;
//?}
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

/**
 * Data-driven statement that one fluid counts as experience and what a bucket of it is worth.
 *
 * <p>This is a recipe rather than config so the knowledge is datapack data: pack authors register it, packs override
 * each other by load order, and KubeJS can write it as
 * {@code e.custom({ type: 'waystone_xp_payment:xp_fluid', ... })}. It never matches a crafting input, so it occupies
 * no recipe slot and cannot conflict with other mods.
 *
 * <pre>
 * { "type": "waystone_xp_payment:xp_fluid", "fluid": "create_enchantment_industry:experience", "xp_per_bucket": 200 }
 * { "type": "waystone_xp_payment:xp_fluid", "fluid": "some_mod:thin_xp", "xp_per_bucket": 0 }
 * </pre>
 */
public class XpFluidRecipe
        //? if legacy {
        implements Recipe<SimpleContainer>
        //?} else {
        implements Recipe<RecipeInput>
        //?}
{

    // 1.20.1's RecipeManager keys recipes by the id passed to the serializer; Recipe#getId is abstract there.
    @Nullable
    private final ResourceLocation id;
    private final ResourceLocation fluid;
    private final double xpPerBucket;

    //? if legacy {
    public XpFluidRecipe(ResourceLocation fluid, double xpPerBucket) {
        this(null, fluid, xpPerBucket);
    }

    public XpFluidRecipe(@Nullable ResourceLocation id, ResourceLocation fluid, double xpPerBucket) {
        this.id = id;
        this.fluid = fluid;
        this.xpPerBucket = xpPerBucket;
        validate(fluid, xpPerBucket);
    }

    private static void validate(ResourceLocation fluid, double xpPerBucket) {
        if (xpPerBucket < 0) {
            throw new IllegalArgumentException("xp_per_bucket must not be negative, was " + xpPerBucket);
        }
        // Validating here (not at use time) turns a bad datapack into a load error instead of a surprise at teleport.
        if (xpPerBucket > 0) {
            XpRate.parse(xpPerBucket);
        }
    }

    @Override
    public ResourceLocation getId() {
        return id == null ? new ResourceLocation("waystone_xp_payment", "xp_fluid") : id;
    }
    //?} else {
    public XpFluidRecipe(ResourceLocation fluid, double xpPerBucket) {
        if (xpPerBucket < 0) {
            throw new IllegalArgumentException("xp_per_bucket must not be negative, was " + xpPerBucket);
        }
        // Validating here (not at use time) turns a bad datapack into a load error instead of a surprise at teleport.
        if (xpPerBucket > 0) {
            XpRate.parse(xpPerBucket);
        }
        this.id = null;
        this.fluid = fluid;
        this.xpPerBucket = xpPerBucket;
    }
    //?}

    public ResourceLocation fluid() {
        return fluid;
    }

    public double xpPerBucket() {
        return xpPerBucket;
    }

    /** {@code xp_per_bucket: 0} asks the table to forget this fluid, so a pack can cancel the builtin entry. */
    public boolean unregisters() {
        return xpPerBucket <= 0;
    }

    /**
     * Turns this recipe into one statement for the rate table, carrying the priority it was loaded with.
     *
     * @param packOrder position of the declaring pack in the enabled-pack list; higher wins
     */
    public FluidDeclaration toDeclaration(String recipeId, int packOrder, String packId) {
        XpRate rate = unregisters() ? null : XpRate.parse(xpPerBucket);
        return new FluidDeclaration(fluid.toString(), rate, packId + ": " + recipeId, packOrder, recipeId);
    }

    // A registration entry, never a craftable recipe.

    //? if legacy {
    @Override
    public boolean matches(SimpleContainer input, Level level) {
        return false;
    }

    @Override
    public ItemStack assemble(SimpleContainer input, RegistryAccess registries) {
        return ItemStack.EMPTY;
    }
    //?} else if !modern {
    @Override
    public boolean matches(RecipeInput input, Level level) {
        return false;
    }

    @Override
    public ItemStack assemble(RecipeInput input, HolderLookup.Provider registries) {
        return ItemStack.EMPTY;
    }
    //?} else {
    @Override
    public boolean matches(RecipeInput input, Level level) {
        return false;
    }

    @Override
    public ItemStack assemble(RecipeInput input) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean showNotification() {
        return false;
    }

    @Override
    public String group() {
        // A registration entry has no recipe-book group; 26.2 made the accessor abstract on Recipe.
        return "";
    }
    //?}

    //? if <1.21.11 {
    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return false;
    }

    //? if legacy {
    @Override
    public ItemStack getResultItem(RegistryAccess registries) {
        return ItemStack.EMPTY;
    }
    //?} else {
    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return ItemStack.EMPTY;
    }
    //?}
    //?}

    @Override
    public boolean isSpecial() {
        return true;
    }

    //? if <1.21.11 {
    @Override
    public RecipeSerializer<?> getSerializer() {
        return XppRegistry.XP_FLUID_RECIPE_SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return XppRegistry.XP_FLUID_RECIPE_TYPE.get();
    }
    //?} else {
    @Override
    public RecipeSerializer<? extends Recipe<RecipeInput>> getSerializer() {
        return XppRegistry.XP_FLUID_RECIPE_SERIALIZER.get();
    }

    @Override
    public RecipeType<? extends Recipe<RecipeInput>> getType() {
        return XppRegistry.XP_FLUID_RECIPE_TYPE.get();
    }

    @Override
    public PlacementInfo placementInfo() {
        return PlacementInfo.NOT_PLACEABLE;
    }

    @Override
    public RecipeBookCategory recipeBookCategory() {
        // Never shown in the recipe book; 1.21.11 still requires a category, so use the generic one.
        return RecipeBookCategories.CRAFTING_MISC;
    }
    //?}
}
