package com.jambonbeurre78.automation.compat.crafttweaker;

import com.blamejared.crafttweaker.api.recipe.component.IDecomposedRecipe;
import com.blamejared.crafttweaker.api.recipe.handler.IRecipeHandler;
import com.blamejared.crafttweaker.api.recipe.manager.base.IRecipeManager;
import com.jambonbeurre78.automation.api.MachiningJson;
import com.jambonbeurre78.automation.mfg.MachiningRecipe;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;

import java.util.Optional;

/**
 * CraftTweaker (optional, found by CraftTweaker's own annotation scan, never loaded without it). CraftTweaker already exposes every recipe type as
 * {@code <recipetype:mcautomation:machining>} with addJsonRecipe / remove* / getRecipes*: this handler teaches it to dump a machining recipe
 * ({@code /ct recipes}) as the addJsonRecipe call that recreates it. Machining recipes are not decomposed (replace one by removing it and adding the JSON).
 */
@IRecipeHandler.For(MachiningRecipe.class)
public final class MachiningRecipeHandler implements IRecipeHandler<MachiningRecipe> {
    @Override
    public String dumpToCommandString(IRecipeManager<? super MachiningRecipe> manager, RegistryAccess access, RecipeHolder<MachiningRecipe> holder) {
        return manager.getCommandString() + ".addJsonRecipe(\"" + holder.id().getPath() + "\", " + MachiningJson.toJson(holder.value(), access) + ");";
    }

    @Override
    public <U extends Recipe<?>> boolean doesConflict(IRecipeManager<? super MachiningRecipe> manager, MachiningRecipe a, U other) { return false; }

    @Override
    public Optional<IDecomposedRecipe> decompose(IRecipeManager<? super MachiningRecipe> manager, RegistryAccess access, MachiningRecipe recipe) { return Optional.empty(); }

    @Override
    public Optional<MachiningRecipe> recompose(IRecipeManager<? super MachiningRecipe> manager, RegistryAccess access, IDecomposedRecipe components) { return Optional.empty(); }
}
