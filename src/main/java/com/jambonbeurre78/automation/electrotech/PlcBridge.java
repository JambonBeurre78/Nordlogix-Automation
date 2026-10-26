package com.jambonbeurre78.automation.electrotech;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.cabinet.Hardware;
import com.jambonbeurre78.automation.cabinet.ModuleKind;
import com.jambonbeurre78.automation.cabinet.RackModuleItem;
import com.jambonbeurre78.automation.electrotech.core.Comp;
import com.jambonbeurre78.automation.electrotech.core.ComponentType;
import com.jambonbeurre78.automation.electrotech.core.PlcPort;
import com.jambonbeurre78.automation.plc.Plc;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;

/**
 * The one place where the electrotechnics module touches the rest of Nordlogix: the rack modules (PSU, CPU, DI, DQ, AI, AQ)
 * are the very same items and the controller is the very same {@link Plc}, only wired by hand inside a wiring cabinet.
 * Split the module into its own mod and this is the class to give an implementation of.
 */
public final class PlcBridge {
    private PlcBridge() {}

    /** The device a rack module item becomes in a cabinet, or null when it cannot be hand-wired (drives). */
    @Nullable
    public static ComponentType typeOf(ItemStack stack) {
        if (!(stack.getItem() instanceof RackModuleItem m)) return null;
        for (ComponentType t : ComponentType.values()) if (m.kind.id.equals(t.rack)) return t;
        return null;
    }

    /** The rack module item of a device type (null for the devices of the module itself). */
    @Nullable
    public static Item itemOf(ComponentType type) {
        if (type.rack == null) return null;
        for (ModuleKind k : ModuleKind.values()) if (k.id.equals(type.rack)) return Automation.module(k);
        return null;
    }

    /** A controller of a cabinet: the program is on the CPU module, the cards are the terminals. */
    public static final class Rack implements PlcPort {
        public final Plc plc = new Plc();
        private ItemStack loaded = ItemStack.EMPTY;

        @Override
        public boolean scan(Comp cpu, boolean powered, boolean[] in, float[] iw, boolean[] out, float[] qw) {
            if (cpu.stack != loaded) {
                loaded = cpu.stack;
                boolean run = plc.running;
                if (loaded.isEmpty()) plc.clearProgram();
                else Hardware.readProgram(loaded, plc);
                plc.running = run;
            }
            boolean run = powered && cpu.pos == 1 && !cpu.stack.isEmpty();
            if (!run) {
                if (plc.running) plc.stop();
                java.util.Arrays.fill(out, false);
                java.util.Arrays.fill(qw, 0f);
                return false;
            }
            plc.running = true;
            System.arraycopy(iw, 0, plc.iw, 0, Math.min(iw.length, plc.iw.length));
            boolean[] o = plc.scan(in);
            System.arraycopy(o, 0, out, 0, Math.min(o.length, out.length));
            System.arraycopy(plc.qw, 0, qw, 0, Math.min(qw.length, plc.qw.length));
            return true;
        }
    }
}
