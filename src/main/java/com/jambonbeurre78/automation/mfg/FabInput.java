package com.jambonbeurre78.automation.mfg;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeInput;

/** The two input slots of a machine as a recipe input. */
public record FabInput(ItemStack a, ItemStack b) implements RecipeInput {
    @Override
    public ItemStack getItem(int i) { return i == 0 ? a : b; }

    @Override
    public int size() { return 2; }
}
