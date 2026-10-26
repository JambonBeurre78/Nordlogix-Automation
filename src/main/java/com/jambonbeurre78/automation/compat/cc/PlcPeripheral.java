package com.jambonbeurre78.automation.compat.cc;

import com.jambonbeurre78.automation.cabinet.SectionBlockEntity;
import com.jambonbeurre78.automation.plc.Operand;
import com.jambonbeurre78.automation.plc.Plc;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.peripheral.IPeripheral;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The cabinet as a ComputerCraft peripheral ("nx_plc"), on every section of the cabinet. A computer touching it (or
 * reaching it through a wired modem) can read and write the tags and run the bridge to the other peripherals:
 * publishPeripherals() tells NX Studio what the computer sees, getBindings() hands back what to read / write.
 */
public class PlcPeripheral implements IPeripheral {
    private final SectionBlockEntity head;

    public PlcPeripheral(SectionBlockEntity head) {
        this.head = head;
    }

    @Override
    public String getType() {
        return "nx_plc";
    }

    @Override
    public boolean equals(@Nullable IPeripheral other) {
        return other instanceof PlcPeripheral o && o.head == head;
    }

    private Plc plc() {
        return head.plc;
    }

    private int operand(String name) throws LuaException {
        Integer op = plc().findTag(name);
        if (op == null) op = com.jambonbeurre78.automation.station.ProjectFile.address(name);
        if (op == null) throw new LuaException("no tag or address '" + name + "'");
        return op;
    }

    /** RUN or STOP. */
    @LuaFunction(mainThread = true)
    public final String getMode() {
        return plc().running ? "RUN" : "STOP";
    }

    /** Puts the controller to RUN (a warm restart: RETAIN variables are kept) or STOP; refused with a fault. */
    @LuaFunction(mainThread = true)
    public final boolean setRun(boolean run) {
        if (run && !head.hardware().ok()) return false;
        if (run) plc().start(false);
        else plc().stop();
        head.sync();
        return plc().running == run;
    }

    /** Puts the controller to RUN with a cold restart: every variable of the programs, RETAIN ones too, gets its start value. */
    @LuaFunction(mainThread = true)
    public final boolean runCold() {
        if (!head.hardware().ok()) return false;
        plc().start(true);
        head.sync();
        return plc().running;
    }

    /** NONE, NO_PSU, NO_CPU, TWO_CPU, OVERLOAD or NO_POWER. */
    @LuaFunction(mainThread = true)
    public final String getFault() {
        return head.fault().name();
    }

    @LuaFunction(mainThread = true)
    public final long getScans() {
        return plc().scans;
    }

    /** Every tag: { name, address, type, value, comment }. */
    @LuaFunction(mainThread = true)
    public final List<Map<String, Object>> getTags() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (var e : plc().tags.entrySet()) {
            Map<String, Object> t = new LinkedHashMap<>();
            t.put("name", e.getValue()[0]);
            t.put("address", Operand.address(e.getKey()));
            t.put("type", Operand.type(e.getKey()));
            t.put("value", read(e.getKey()));
            if (!e.getValue()[1].isEmpty()) t.put("comment", e.getValue()[1]);
            out.add(t);
        }
        return out;
    }

    private Object read(int op) {
        Plc p = plc();
        return Operand.numeric(op) ? (Object) (double) p.value(op) : (Object) p.bit(op);
    }

    /** Value of a tag (by name or address): a number for words (%MW, %IW, %QW), a boolean for bits. */
    @LuaFunction(mainThread = true)
    public final Object readTag(String name) throws LuaException {
        return read(operand(name));
    }

    /** Writes a bit (%M) or a word (%MW) from outside; other areas belong to the program and the hardware. */
    @LuaFunction(mainThread = true)
    public final void writeTag(String name, Object value) throws LuaException {
        int op = operand(name);
        int i = Operand.index(op);
        boolean truth = value instanceof Boolean b ? b : value instanceof Number n && n.doubleValue() != 0;
        double num = value instanceof Number n ? n.doubleValue() : value instanceof Boolean b ? (b ? 1 : 0) : Double.NaN;
        switch (Operand.area(op)) {
            case Operand.M -> plc().mem[i] = truth;
            case Operand.MW -> {
                if (Double.isNaN(num) || Double.isInfinite(num)) throw new LuaException("a number is expected");
                plc().mw[i] = (float) num;
            }
            default -> throw new LuaException("'" + name + "' is read only from outside (only %M bits and %MW words can be written)");
        }
    }

    /** What the bridge has to do: { peripheral, method, tag, dir = "in" | "out" } per binding set up in NX Studio. */
    @LuaFunction(mainThread = true)
    public final List<Map<String, Object>> getBindings() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (String[] b : plc().binds) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("peripheral", b[0]);
            m.put("method", b[1]);
            m.put("tag", b[3]);
            m.put("dir", b[2]);
            out.add(m);
        }
        return out;
    }

    /** The peripherals the computer sees: a list of { name, type, methods = { "getEnergy", ... } }, shown in NX Studio. */
    @LuaFunction(mainThread = true)
    public final void publishPeripherals(Map<?, ?> list) {
        List<String[]> out = new ArrayList<>();
        List<List<String>> methods = new ArrayList<>();
        for (int i = 1; i <= list.size() && out.size() < SectionBlockEntity.MAX_CC_PERIPHERALS; i++) {
            if (!(list.get((double) i) instanceof Map<?, ?> m)) continue;
            String name = String.valueOf(m.get("name")), type = String.valueOf(m.get("type"));
            List<String> ms = new ArrayList<>();
            if (m.get("methods") instanceof Map<?, ?> mm)
                for (int j = 1; j <= mm.size() && ms.size() < SectionBlockEntity.MAX_CC_METHODS; j++) ms.add(String.valueOf(mm.get((double) j)));
            out.add(new String[]{Plc.clean(name), Plc.clean(type)});
            methods.add(ms);
        }
        head.setCcPeripherals(out, methods);
    }
}
