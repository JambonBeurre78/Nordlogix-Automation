package com.jambonbeurre78.automation.cabinet;

import com.jambonbeurre78.automation.plc.Plc;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.ArrayList;
import java.util.List;

/**
 * What is mounted in a cabinet, read from the rack slots of its sections (left to right, top rail then bottom rail):
 * supply and draw on the backplane, the CPU, the channels opened by the cards, the drives, and the resulting fault.
 * The program lives on the CPU module itself (like a memory card), the drive settings on each drive.
 */
public final class Hardware {
    public enum Fault { NONE, NO_PSU, NO_CPU, TWO_CPU, OVERLOAD, NO_POWER, ON_CONTROLLER, TOO_MANY,
        /** Redwell: the program holds more tags than the CPU tier can (appended last: the ordinal is stored). */
        OVERSIZE }

    public final int supply, draw, cpuSlot, cpuTier, inputs, outputs, analogIn, analogOut, netSlots;
    /** Network cards and high speed counter cards in the rack: drives and robots need a NET card, encoders an HSC card (both give slots). */
    public final int netCards, hscCards;
    /** Global slot index of each drive, in rail order: drive k = D(k). */
    public final List<Integer> drives = new ArrayList<>();
    public final Fault fault;

    public static final int MAX_CARDS = 4, MAX_DRIVES = 8;
    /** FE per tick per ampere drawn on the backplane, and drawn by a drive at full speed. */
    public static final int FE_PER_AMP = 2, DRIVE_FE = 32;

    public Hardware(List<ItemStack> slots) {
        int sup = 0, dr = 0, cpu = -1, tier = 0, cpus = 0, di = 0, dq = 0, ai = 0, aq = 0, nets = 0, hscs = 0;
        for (int i = 0; i < slots.size(); i++) {
            if (!(slots.get(i).getItem() instanceof RackModuleItem m)) continue;
            sup += m.kind.supply;
            dr += m.kind.draw;
            switch (m.kind) {
                case CPU -> { cpus++; if (cpu < 0) { cpu = i; tier = m.tier; } }
                case DI8 -> di++;
                case DO8 -> dq++;
                case AI4 -> ai++;
                case AQ4 -> aq++;
                case NET -> nets++;
                case HSC -> hscs++;
                case VFD -> { if (drives.size() < MAX_DRIVES) drives.add(i); }
                default -> { }
            }
        }
        supply = sup;
        draw = dr;
        cpuSlot = cpu;
        cpuTier = tier;
        inputs = Math.min(di, MAX_CARDS) * 8;
        outputs = Math.min(dq, MAX_CARDS) * 8;
        analogIn = Math.min(ai, 2) * 4;
        analogOut = Math.min(aq, 2) * 4;
        int maxCards = com.jambonbeurre78.automation.drive.DriveBus.MAX_CARDS;
        netCards = Math.min(nets, maxCards);
        hscCards = Math.min(hscs, maxCards - netCards);
        netSlots = (netCards + hscCards) * com.jambonbeurre78.automation.drive.DriveBus.SLOTS_PER_CARD;
        fault = sup == 0 ? Fault.NO_PSU : cpus == 0 ? Fault.NO_CPU : cpus > 1 ? Fault.TWO_CPU : dr > sup ? Fault.OVERLOAD : Fault.NONE;
    }

    /**
     * Tags a CPU holds. Nordlogix: the engine limit. Redwell RX CPUs step by memory: RX-1 64, RX-2 128, RX-3 256 (the same as
     * Nordlogix, which is the top of the range; RX has the cheaper steps). The scan stays one per tick on every tier (the timers of
     * the engine count scans), so the tier is a memory limit, not a scan time.
     */
    public static int tagCap(int tier) {
        return tier <= 0 ? Plc.MAX_TAGS : Math.min(Plc.MAX_TAGS, 64 << (Math.min(tier, 3) - 1));
    }

    public boolean ok() { return fault == Fault.NONE; }

    // ---- program on the CPU
    public static boolean hasProgram(ItemStack cpu) {
        CustomData d = cpu.get(DataComponents.CUSTOM_DATA);
        return d != null && d.contains("Program");
    }

    public static void readProgram(ItemStack cpu, Plc plc) {
        CustomData d = cpu.get(DataComponents.CUSTOM_DATA);
        CompoundTag t = d == null ? new CompoundTag() : d.copyTag().getCompound("Program");
        plc.loadProgram(t);
    }

    public static void writeProgram(ItemStack cpu, Plc plc) {
        CompoundTag p = new CompoundTag();
        plc.saveProgram(p);
        CustomData.update(DataComponents.CUSTOM_DATA, cpu, t -> t.put("Program", p));
    }

    // ---- drive settings on the drive: speed 1 and 2 in rpm (-256..256), ramp in ticks (0 to full speed)
    public static final int SPEED1 = 0, SPEED2 = 1, RAMP = 2;
    private static final String[] KEYS = {"Speed1", "Speed2", "Ramp"};
    private static final int[] DEFAULTS = {128, 256, 60};

    public static int driveParam(ItemStack vfd, int p) {
        CustomData d = vfd.get(DataComponents.CUSTOM_DATA);
        CompoundTag t = d == null ? null : d.copyTag();
        return t != null && t.contains(KEYS[p]) ? t.getInt(KEYS[p]) : DEFAULTS[p];
    }

    public static void setDriveParam(ItemStack vfd, int p, int v) {
        int c = p == RAMP ? Math.max(0, Math.min(v, 600)) : Math.max(-256, Math.min(v, 256));
        CustomData.update(DataComponents.CUSTOM_DATA, vfd, t -> t.putInt(KEYS[p], c));
    }
}
