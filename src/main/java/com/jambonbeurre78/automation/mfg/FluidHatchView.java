package com.jambonbeurre78.automation.mfg;

import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** A fluid input hatch (fill only) or fluid output hatch (drain only) over the coolant tank of the controller. */
public record FluidHatchView(IFluidHandler tank, boolean canFill, boolean canDrain) implements IFluidHandler {
    @Override public int getTanks() { return tank.getTanks(); }
    @Override public FluidStack getFluidInTank(int i) { return tank.getFluidInTank(i); }
    @Override public int getTankCapacity(int i) { return tank.getTankCapacity(i); }
    @Override public boolean isFluidValid(int i, FluidStack s) { return canFill && tank.isFluidValid(i, s); }
    @Override public int fill(FluidStack s, FluidAction a) { return canFill ? tank.fill(s, a) : 0; }
    @Override public FluidStack drain(FluidStack s, FluidAction a) { return canDrain ? tank.drain(s, a) : FluidStack.EMPTY; }
    @Override public FluidStack drain(int n, FluidAction a) { return canDrain ? tank.drain(n, a) : FluidStack.EMPTY; }
}
