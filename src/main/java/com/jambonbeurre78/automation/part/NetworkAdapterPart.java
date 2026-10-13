package com.jambonbeurre78.automation.part;

import appeng.api.parts.IPartItem;
import appeng.api.parts.IPartModel;
import appeng.parts.PartModel;
import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.cabinet.SectionBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * The network adapter: clipped on an ME cable against any machine, it works like a PoE port. DATA: the machine is a peripheral
 * (named like ComputerCraft names it, "basicEnergyCube_0"...) and its energy, fluid and item levels are read into the
 * cabinet's words. POWER: the cabinets are fed with strong current from outside and the adapter hands energy on to the machine
 * (FE), up to {@link #POE_FE_PER_TICK} per tick, so every machine and motor on the network is powered through the cable.
 */
public class NetworkAdapterPart extends AutoPart {
    /** Energy handed to the machine per tick at most. */
    public static final int POE_FE_PER_TICK = 4096;
    public static final ResourceLocation MODEL_ID = Automation.id("block/part/adapter_0_0");
    private static final IPartModel MODEL = new PartModel(MODEL_ID);

    public NetworkAdapterPart(IPartItem<?> item) {
        super(item, "network_adapter");
    }

    @Override
    public IPartModel getStaticModels() {
        return MODEL;
    }

    public static ResourceLocation[] models() {
        return new ResourceLocation[]{MODEL_ID};
    }

    /** energy %, fluid mB (all tanks), fluid % of the capacity, item count (all slots) of the machine faced. */
    public float[] words() {
        float[] w = new float[4];
        var level = world();
        BlockPos t = target();
        if (level == null || !level.hasChunkAt(t)) return w;
        Direction side = faceOfTarget();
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

    /** PoE: takes energy from the cabinet and gives it to the machine. Returns what was handed over. */
    public int powerTarget(SectionBlockEntity cabinet) {
        var level = world();
        BlockPos t = target();
        if (level == null || !level.hasChunkAt(t)) return 0;
        IEnergyStorage e = level.getCapability(Capabilities.EnergyStorage.BLOCK, t, faceOfTarget());
        if (e == null) e = level.getCapability(Capabilities.EnergyStorage.BLOCK, t, null);
        if (e == null || !e.canReceive()) return 0;
        int want = e.receiveEnergy(POE_FE_PER_TICK, true);
        if (want <= 0) return 0;
        int got = cabinet.drawPoe(want);
        return got <= 0 ? 0 : e.receiveEnergy(got, false);
    }

    @Override
    public boolean onUseWithoutItem(Player player, Vec3 pos) {
        if (!player.level().isClientSide) {
            float[] w = words();
            player.displayClientMessage(Component.translatable("message.mcautomation.adapter.reads", player.level().getBlockState(target()).getBlock().getName(),
                    String.format(java.util.Locale.ROOT, "%.0f", w[0]), String.format(java.util.Locale.ROOT, "%.0f", w[1]),
                    String.format(java.util.Locale.ROOT, "%.0f", w[2]), String.format(java.util.Locale.ROOT, "%.0f", w[3])), false);
        }
        return true;
    }
}
