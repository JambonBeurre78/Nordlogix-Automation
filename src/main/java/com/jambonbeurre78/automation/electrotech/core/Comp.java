package com.jambonbeurre78.automation.electrotech.core;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

/** A device mounted in a cabinet: its place on the plate and its state (what the solver and the renderer read). */
public final class Comp {
    public final int id;
    public final ComponentType type;
    /** Lower left cell and level on the mounting plate. */
    public int cx, level;

    // ---- state
    /** Coil / lamp energised (relay, contactor, timer, lamp). */
    public boolean coil;
    /** Ticks a pushbutton stays pressed after a click. */
    public int pressed;
    /** Emergency stop pressed (latched), key / selector position, breaker closed (1). */
    public boolean latched;
    public int pos;
    /** Timer: the delayed contact, ticks counted, mode (0 on-delay, 1 off-delay). */
    public boolean out;
    public int ticks, mode;
    /** The dial: timer seconds, overload / breaker / fuse FE per tick per phase, potentiometer level 0..15. */
    public int setting;
    /** Overload tripped, breaker tripped, fuse blown, supply short-circuit trip. */
    public boolean tripped;
    public float heat;
    /** Supply output on / module powered (as of the last evaluation). */
    public boolean powered;
    /** Outputs of a DQ card (bit per channel), analog outputs of an AQ card, the program running on a CPU. */
    public int bits;
    public final int[] q = new int[4];
    public boolean running;
    /** FE per tick that went through the device last tick (overload, breaker, fuse). */
    public float flow;
    /** Card number among the cards of its kind in the cabinet (set by the solver): I0.x, I1.x ... */
    public int ord;
    /** What a Mekanism Diesel Generators motor next to a motor output reports: speed (rpm), winding temperature (degC), its own trip. */
    public float motorRpm, motorTemp;
    public boolean motorTrip;
    /** The rack module item of a PLC device (it carries the program of a CPU). */
    public ItemStack stack = ItemStack.EMPTY;

    public Comp(int id, ComponentType type, int cx, int level) {
        this.id = id;
        this.type = type;
        this.cx = cx;
        this.level = level;
        reset();
    }

    /** Factory defaults. */
    public void reset() {
        coil = latched = out = tripped = powered = running = false;
        pressed = ticks = bits = 0;
        heat = flow = 0;
        pos = type.kind == ComponentType.Kind.MCB || type.kind == ComponentType.Kind.CPU ? 1 : 0;
        mode = 0;
        setting = switch (type.kind) {
            case TIMER -> 3;
            case OVERLOAD -> 1000;
            case MCB -> 3000;
            case FUSE -> 3000;
            case POT -> 8;
            default -> 0;
        };
        java.util.Arrays.fill(q, 0);
    }

    /** The model variant to draw (0 .. type.states - 1). */
    public int variant() {
        return switch (type.kind) {
            case LAMP, RELAY, CONTACTOR -> coil ? 1 : 0;
            case TIMER -> out ? 1 : 0;
            case PB_NO, PB_NC -> pressed > 0 ? 1 : 0;
            case ESTOP -> latched ? 1 : 0;
            case SEL2, KEY -> pos > 0 ? 1 : 0;
            case SEL3 -> Math.max(0, Math.min(2, pos));
            case MCB -> tripped ? 2 : pos > 0 ? 1 : 0;
            case OVERLOAD, FUSE -> tripped ? 1 : 0;
            case PSU, CPU, MAINS, MOTOR, MOTOR6, CORES, TERMINAL, DI, DQ, AI, AQ, POT -> type.states > 1 ? (powered ? 1 : 0) : 0;
        };
    }

    /** Cells this device covers (inclusive upper bounds are cx + w - 1, level + h - 1). */
    public boolean overlaps(int ox, int ol, int ow, int oh) {
        return cx < ox + ow && ox < cx + type.w && level < ol + oh && ol < level + type.h;
    }

    public String terminalName(int i) {
        String n = type.terms[i].name();
        switch (type.kind) {
            case DI: return i == 0 ? n : "I" + ord + "." + (i - 1);
            case DQ: return i < 2 ? n : "Q" + ord + "." + (i - 2);
            case AI: return "IW" + (4 * ord + (i % 4)) + (i < 4 ? "+" : "-");
            case AQ: return "QW" + (4 * ord + (i % 4)) + (i < 4 ? "+" : "-");
            default: return n;
        }
    }

    public CompoundTag save(HolderLookup.Provider reg) {
        CompoundTag t = new CompoundTag();
        t.putInt("Id", id);
        t.putString("Type", type.id);
        t.putInt("Cx", cx);
        t.putInt("Lv", level);
        t.putBoolean("Coil", coil);
        t.putInt("Pressed", pressed);
        t.putBoolean("Latched", latched);
        t.putInt("Pos", pos);
        t.putBoolean("Out", out);
        t.putInt("Ticks", ticks);
        t.putInt("Mode", mode);
        t.putInt("Setting", setting);
        t.putBoolean("Tripped", tripped);
        t.putFloat("Heat", heat);
        t.putBoolean("Powered", powered);
        t.putInt("Bits", bits);
        t.putIntArray("Q", q);
        t.putBoolean("Running", running);
        t.putFloat("Flow", flow);
        t.putInt("Ord", ord);
        t.putFloat("MRpm", motorRpm);
        t.putFloat("MTemp", motorTemp);
        t.putBoolean("MTrip", motorTrip);
        if (!stack.isEmpty()) t.put("Stack", stack.save(reg));
        return t;
    }

    public static Comp load(CompoundTag t, HolderLookup.Provider reg) {
        ComponentType type = ComponentType.byId(t.getString("Type"));
        if (type == null) return null;
        Comp c = new Comp(t.getInt("Id"), type, t.getInt("Cx"), t.getInt("Lv"));
        c.coil = t.getBoolean("Coil");
        c.pressed = t.getInt("Pressed");
        c.latched = t.getBoolean("Latched");
        c.pos = t.getInt("Pos");
        c.out = t.getBoolean("Out");
        c.ticks = t.getInt("Ticks");
        c.mode = t.getInt("Mode");
        c.setting = t.getInt("Setting");
        c.tripped = t.getBoolean("Tripped");
        c.heat = t.getFloat("Heat");
        c.powered = t.getBoolean("Powered");
        c.bits = t.getInt("Bits");
        int[] q = t.getIntArray("Q");
        System.arraycopy(q, 0, c.q, 0, Math.min(q.length, 4));
        c.running = t.getBoolean("Running");
        c.flow = t.getFloat("Flow");
        c.ord = t.getInt("Ord");
        c.motorRpm = t.getFloat("MRpm");
        c.motorTemp = t.getFloat("MTemp");
        c.motorTrip = t.getBoolean("MTrip");
        if (t.contains("Stack")) c.stack = ItemStack.parseOptional(reg, t.getCompound("Stack"));
        return c;
    }
}
