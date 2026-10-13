package com.jambonbeurre78.automation.io;

import com.jambonbeurre78.automation.Automation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;

/** What a data probe reads on the machine it faces. Never loads a chunk. */
public class ProbeBlockEntity extends BlockEntity implements WordSource {
    /** Words per probe, and where probe 0 starts. */
    public static final int WORDS = 4, FIRST = 16;

    public ProbeBlockEntity(BlockPos pos, BlockState state) {
        super(Automation.PROBE_BE.get(), pos, state);
    }

    @Override
    public int base() {
        return FIRST + WORDS * getBlockState().getValue(ProbeBlock.CHANNEL);
    }

    private Direction facing() {
        return getBlockState().getValue(ProbeBlock.FACING);
    }

    /** energy %, fluid mB (all tanks), fluid % of the capacity, item count (all slots). */
    @Override
    public float[] words() {
        float[] w = new float[WORDS];
        if (level == null) return w;
        BlockPos t = worldPosition.relative(facing());
        if (!level.hasChunkAt(t)) return w;
        Direction side = facing().getOpposite();
        IEnergyStorage e = level.getCapability(Capabilities.EnergyStorage.BLOCK, t, side);
        if (e == null) e = level.getCapability(Capabilities.EnergyStorage.BLOCK, t, null);
        if (e != null && e.getMaxEnergyStored() > 0) w[0] = 100f * e.getEnergyStored() / e.getMaxEnergyStored();
        IFluidHandler f = level.getCapability(Capabilities.FluidHandler.BLOCK, t, side);
        if (f == null) f = level.getCapability(Capabilities.FluidHandler.BLOCK, t, null);
        if (f != null) {
            long amount = 0, cap = 0;
            for (int i = 0; i < f.getTanks(); i++) {
                amount += f.getFluidInTank(i).getAmount();
                cap += f.getTankCapacity(i);
            }
            w[1] = amount;
            w[2] = cap > 0 ? 100f * amount / cap : 0;
        }
        IItemHandler it = level.getCapability(Capabilities.ItemHandler.BLOCK, t, side);
        if (it == null) it = level.getCapability(Capabilities.ItemHandler.BLOCK, t, null);
        if (it != null) {
            long n = 0;
            for (int i = 0; i < it.getSlots(); i++) n += it.getStackInSlot(i).getCount();
            w[3] = n;
        }
        return w;
    }

    public MutableComponent describe() {
        BlockPos t = worldPosition.relative(facing());
        MutableComponent c = Component.translatable("message.mcautomation.probe.reads", base() , level == null ? "?" : level.getBlockState(t).getBlock().getName());
        float[] w = words();
        int b = base();
        c.append(Component.literal(String.format(java.util.Locale.ROOT, "\n %%MW%d energy %.0f %%  |  %%MW%d fluid %.0f mB  |  %%MW%d fluid %.0f %%  |  %%MW%d items %.0f", b, w[0], b + 1, w[1], b + 2, w[2], b + 3, w[3])));
        return c;
    }
}
