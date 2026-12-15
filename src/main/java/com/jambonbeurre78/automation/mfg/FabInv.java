package com.jambonbeurre78.automation.mfg;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.ItemStackHandler;

/** Slots of a machine: 0 and 1 inputs, 2 tool, 3 USB key, 4 output. */
public class FabInv extends ItemStackHandler {
    public static final int IN_A = 0, IN_B = 1, TOOL = 2, KEY = 3, OUT = 4;

    private final MachineKind kind;
    private final java.util.function.Supplier<Level> level;
    private final Runnable changed;

    public FabInv(MachineKind kind, java.util.function.Supplier<Level> level, Runnable changed) {
        super(5);
        this.kind = kind;
        this.level = level;
        this.changed = changed;
    }

    @Override
    protected void onContentsChanged(int slot) { changed.run(); }

    @Override
    public int getSlotLimit(int slot) { return slot == TOOL || slot == KEY ? 1 : 64; }

    @Override
    public boolean isItemValid(int slot, ItemStack s) {
        switch (slot) {
            case TOOL: return s.getItem() instanceof MachineToolItem;
            case KEY: return s.getItem() instanceof ProgramKeyItem k && k.kind == kind;
            case OUT: return false;
            default: return acceptsInput(slot, s);
        }
    }

    /**
     * An input is accepted when it is an ingredient of a recipe of the machine and fits with what the other input slot holds (the other
     * slot is empty or holds another ingredient of the same recipe): pipes and robots can then never jam the two slots with one item.
     */
    private boolean acceptsInput(int slot, ItemStack s) {
        Level l = level.get();
        if (l == null || s.isEmpty()) return false;
        ItemStack other = getStackInSlot(slot == IN_A ? IN_B : IN_A);
        for (var h : l.getRecipeManager().getAllRecipesFor(Mfg.RECIPE_TYPE.get())) {
            MachiningRecipe r = h.value();
            if (r.kind() != kind || !r.accepts(s)) continue;
            if (other.isEmpty() || r.inputs().size() == 2 && inputsDiffer(r, s, other)) return true;
        }
        return false;
    }

    private static boolean inputsDiffer(MachiningRecipe r, ItemStack s, ItemStack other) {
        var a = r.inputs().get(0).ingredient();
        var b = r.inputs().get(1).ingredient();
        return a.test(s) && b.test(other) || b.test(s) && a.test(other);
    }
}
