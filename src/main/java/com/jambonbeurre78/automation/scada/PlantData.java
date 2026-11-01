package com.jambonbeurre78.automation.scada;

import appeng.api.networking.IGrid;
import com.jambonbeurre78.automation.cabinet.SectionBlockEntity;
import com.jambonbeurre78.automation.part.NetworkAdapterPart;
import com.jambonbeurre78.automation.plc.Operand;
import com.jambonbeurre78.automation.plc.Plc;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * What a HMI panel or the SCADA view shows of an ME network (server side): every PLC with its named tags, every machine
 * watched by a coupler with its levels, the alarms (tags whose comment holds "#alarm" and which are on), a trend of the
 * first PLC's first words and an alarm log. Sent to the client as NBT; {@link History} keeps the trend and the log.
 */
public final class PlantData {
    private PlantData() {}

    public static final int TREND = 60, LOG = 24;

    /** Trend samples and alarm log of one panel (or laptop). */
    public static final class History {
        final float[][] trend = new float[4][TREND];
        int n;
        final List<String[]> log = new ArrayList<>();
        final java.util.Set<String> active = new java.util.HashSet<>();
        long last = -1;
    }

    public static List<SectionBlockEntity> heads(IGrid grid) {
        List<SectionBlockEntity> heads = new ArrayList<>();
        for (SectionBlockEntity h : grid.getMachines(SectionBlockEntity.class)) if (h.isHead() && !h.isRemoved()) heads.add(h);
        heads.sort(Comparator.comparing(SectionBlockEntity::getBlockPos));
        return heads;
    }

    public static CompoundTag build(IGrid grid, Level level, History hist) {
        CompoundTag t = new CompoundTag();
        List<SectionBlockEntity> heads = heads(grid);
        ListTag plcs = new ListTag();
        List<String> alarmsNow = new ArrayList<>();
        for (int k = 0; k < heads.size(); k++) {
            SectionBlockEntity h = heads.get(k);
            Plc p = h.plc;
            CompoundTag c = new CompoundTag();
            c.putLong("Pos", h.getBlockPos().asLong());
            c.putString("N", SectionBlockEntity.nameOf(heads, k));
            c.putBoolean("Run", p.running);
            c.putInt("Fault", h.fault().ordinal());
            c.putInt("Energy", h.energy());
            ListTag tags = new ListTag();
            for (var e : p.tags.entrySet()) {
                int op = e.getKey(), area = Operand.area(op);
                CompoundTag g = new CompoundTag();
                g.putInt("Op", op);
                g.putString("N", e.getValue()[0]);
                g.putString("C", e.getValue()[1]);
                var ty = p.tagType(op);
                boolean numeric = !ty.isBit();
                g.putBoolean("Num", numeric);
                g.putString("Ty", ty.label);
                float tv = p.tagValue(op);
                g.putFloat("V", tv);
                if (numeric) g.putString("S", ty.format(tv));   // shown by its data type: 16#00FF, T#1s, 12.50
                boolean alarm = e.getValue()[1].toLowerCase().contains("#alarm");
                g.putBoolean("Alarm", alarm);
                if (alarm && !numeric && p.bit(op)) alarmsNow.add(SectionBlockEntity.nameOf(heads, k) + "  " + e.getValue()[0]);
                if (area == Operand.M) g.putBoolean("Btn", true);
                tags.add(g);
            }
            c.put("Tags", tags);
            plcs.add(c);
        }
        t.put("Plcs", plcs);
        // machines watched by couplers
        ListTag units = new ListTag();
        List<NetworkAdapterPart> adapters = new ArrayList<>(grid.getMachines(NetworkAdapterPart.class));
        adapters.sort(Comparator.comparing((NetworkAdapterPart a) -> a.hostPos()).thenComparing(NetworkAdapterPart::getSide));
        for (NetworkAdapterPart a : adapters) {
            BlockPos tp = a.target();
            if (!level.hasChunkAt(tp)) continue;
            CompoundTag u = new CompoundTag();
            // the machine by its name in the programs, its run state, its main level and its rate
            var sig = a.signals();
            String main = null;
            for (String k : sig.keySet()) if (k.endsWith("_LVL") && !k.startsWith("FLUID")) { main = k; break; }
            float lvl = main != null ? sig.get(main).floatValue() : sig.getOrDefault("FLUID_LVL", 0.0).floatValue();
            u.putString("N", a.unitName());
            u.putBoolean("Run", sig.getOrDefault("RUNNING", 0.0) != 0);
            u.putBoolean("Trip", sig.getOrDefault("TRIPPED", 0.0) != 0);
            StringBuilder v = new StringBuilder();
            if (main != null) v.append(main, 0, main.length() - 4).append(' ').append(Math.round(lvl)).append('%');
            if (sig.containsKey("RATE")) v.append(v.length() > 0 ? "  " : "").append(Math.round(sig.get("RATE"))).append(" mB/t");
            else if (sig.containsKey("RPM")) v.append(v.length() > 0 ? "  " : "").append(Math.round(sig.get("RPM"))).append(" rpm");
            else if (sig.containsKey("KW")) v.append(v.length() > 0 ? "  " : "").append(Math.round(sig.get("KW"))).append(" kW");
            u.putString("V", v.toString());
            float[] w = a.words();
            u.putFloat("E", w[0]);
            u.putFloat("F", w[1]);
            u.putFloat("P", lvl);
            u.putFloat("I", w[3]);
            u.putBoolean("Sup", com.jambonbeurre78.automation.compat.MdgMotors.supervised(level, tp));
            units.add(u);
        }
        t.put("Units", units);
        // trend (fill level of the first four watched machines, %) once a second, and the alarm log
        long now = level.getGameTime();
        if (now / 20 != hist.last) {
            hist.last = now / 20;
            for (int i = 0; i < 4; i++) {
                System.arraycopy(hist.trend[i], 1, hist.trend[i], 0, TREND - 1);
                hist.trend[i][TREND - 1] = i < units.size() ? units.getCompound(i).getFloat("P") : 0;
            }
            hist.n = Math.min(TREND, hist.n + 1);
            String time = String.format(java.util.Locale.ROOT, "%02d:%02d", (now / 1200) % 60, (now / 20) % 60);
            for (String a : alarmsNow) if (hist.active.add(a)) hist.log.add(0, new String[]{time, a, "1"});
            for (String a : new ArrayList<>(hist.active)) if (!alarmsNow.contains(a)) {
                hist.active.remove(a);
                hist.log.add(0, new String[]{time, a, "0"});
            }
            while (hist.log.size() > LOG) hist.log.remove(hist.log.size() - 1);
        }
        ListTag tr = new ListTag();
        for (int i = 0; i < 4; i++) {
            CompoundTag c = new CompoundTag();
            int[] bits = new int[TREND];
            for (int j = 0; j < TREND; j++) bits[j] = Float.floatToIntBits(hist.trend[i][j]);
            c.putIntArray("V", bits);
            tr.add(c);
        }
        t.put("Trend", tr);
        t.putInt("TrendN", hist.n);
        ListTag log = new ListTag();
        for (String[] l : hist.log) {
            CompoundTag c = new CompoundTag();
            c.putString("T", l[0]);
            c.putString("A", l[1]);
            c.putBoolean("On", l[2].equals("1"));
            log.add(c);
        }
        t.put("Log", log);
        ListTag act = new ListTag();
        for (String a : alarmsNow) act.add(net.minecraft.nbt.StringTag.valueOf(a));
        t.put("Alarms", act);
        return t;
    }

    /** Operator action from a panel: toggles a named M bit of PLC k (a push button). */
    public static void press(IGrid grid, int plc, int op, boolean on) {
        List<SectionBlockEntity> heads = heads(grid);
        if (plc < 0 || plc >= heads.size() || Operand.area(op) != Operand.M) return;
        Plc p = heads.get(plc).plc;
        if (!p.tags.containsKey(op)) return;
        p.mem[Operand.index(op)] = on;
    }
}
