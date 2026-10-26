package com.jambonbeurre78.automation.electrotech;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;

/** The buffer of a power cable: it hands FE on to every connected side except the ones it came from (so it never flows back). */
public class PowerCableBlockEntity extends BlockEntity {
    public static final int CAPACITY = 16_000, RATE = 8_000;
    private int energy, from;
    private final IEnergyStorage[] sides = new IEnergyStorage[6];

    public PowerCableBlockEntity(BlockPos pos, BlockState state) {
        super(Electrotech.POWER_CABLE_BE.get(), pos, state);
    }

    public int energy() { return energy; }

    public IEnergyStorage side(Direction d) {
        int i = d.ordinal();
        if (sides[i] == null) sides[i] = new IEnergyStorage() {
            @Override
            public int receiveEnergy(int max, boolean simulate) {
                if (!getBlockState().getValue(CableBlock.SIDE.get(d))) return 0;
                int n = Math.max(0, Math.min(Math.min(max, RATE), CAPACITY - energy));
                if (!simulate && n > 0) {
                    energy += n;
                    from |= 1 << i;
                    setChanged();
                }
                return n;
            }

            @Override public int extractEnergy(int max, boolean simulate) { return 0; }
            @Override public int getEnergyStored() { return energy; }
            @Override public int getMaxEnergyStored() { return CAPACITY; }
            @Override public boolean canExtract() { return false; }
            @Override public boolean canReceive() { return true; }
        };
        return sides[i];
    }

    public void tick() {
        if (level == null || energy <= 0) {
            from = 0;
            return;
        }
        BlockState s = getBlockState();
        int budget = Math.min(RATE, energy);
        for (Direction d : Direction.values()) {
            if (budget <= 0) break;
            if ((from >> d.ordinal() & 1) != 0 || !s.getValue(CableBlock.SIDE.get(d))) continue;
            BlockPos np = worldPosition.relative(d);
            if (!level.hasChunkAt(np)) continue;
            IEnergyStorage st = level.getCapability(Capabilities.EnergyStorage.BLOCK, np, d.getOpposite());
            if (st == null || !st.canReceive()) continue;
            int n = st.receiveEnergy(budget, false);
            energy -= n;
            budget -= n;
        }
        if (energy <= 0) from = 0;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        tag.putInt("Energy", energy);
        tag.putInt("From", from);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        energy = tag.getInt("Energy");
        from = tag.getInt("From");
    }
}
