package com.jambonbeurre78.automation.hmi;

import appeng.api.networking.IGrid;
import com.jambonbeurre78.automation.cabinet.SectionBlockEntity;
import com.jambonbeurre78.automation.part.NetworkAdapterPart;
import com.jambonbeurre78.automation.plc.Operand;
import com.jambonbeurre78.automation.plc.Plc;
import com.jambonbeurre78.automation.scada.PlantData;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The tags a HMI screen reads and writes, resolved on the ME network of the panel: "PLC.Tag" (a PLC by its name or PLC_n,
 * a tag by its name or an address such as %MW2), a bare tag name (the first PLC that has it) or "UNIT.KEY" (a signal of a
 * machine watched by a network coupler, read only). A HMI reads every tag of a PLC, shared or not, like a real panel; it
 * writes only memory bits and words (%M, %MW, %QW), never inputs or the machines themselves.
 */
public final class HmiTags {
    private final List<SectionBlockEntity> heads;
    private final Map<String, NetworkAdapterPart> units = new HashMap<>();

    public HmiTags(IGrid grid) {
        heads = PlantData.heads(grid);
        List<NetworkAdapterPart> adapters = new ArrayList<>(grid.getMachines(NetworkAdapterPart.class));
        adapters.sort(Comparator.comparing(NetworkAdapterPart::hostPos));
        for (NetworkAdapterPart a : adapters) {
            String n = a.unitName().toUpperCase(Locale.ROOT), u = n;
            for (int k = 2; units.containsKey(u); k++) u = n + "_" + k;
            units.put(u, a);
        }
    }

    /** A resolved tag: an operand of a PLC, or a coupler signal. */
    public record Ref(@Nullable Plc plc, int op, @Nullable NetworkAdapterPart unit, String key) {
        public float read() {
            if (unit != null) return (float) unit.signal(key);
            if (plc == null) return 0;
            return plc.tagValue(op);
        }

        /** The data type of the tag in the PLC's tag table (null for a machine signal). */
        @Nullable
        public com.jambonbeurre78.automation.plc.TagType type() {
            return plc == null || unit != null ? null : plc.tagType(op);
        }

        /** The value as text by its data type (16#00FF, T#1s, 12.50), empty for a plain number / bit. */
        public String text() {
            var t = type();
            return t == null || t.isBit() || t == com.jambonbeurre78.automation.plc.TagType.REAL ? "" : t.format(read());
        }

        public boolean writable() {
            if (plc == null) return false;
            int a = Operand.area(op);
            return a == Operand.M || a == Operand.MW || a == Operand.QW;
        }

        public boolean numeric() {
            return unit != null ? !Plc.BOOL_SIGNALS.contains(key) : Operand.numeric(op);
        }

        public void write(float v) {
            if (!writable()) return;
            if (Operand.area(op) == Operand.M) plc.mem[Operand.index(op)] = v != 0;
            else plc.setValue(op, v);
        }
    }

    @Nullable
    private Plc plc(String name) {
        for (int k = 0; k < heads.size(); k++) if (SectionBlockEntity.nameOf(heads, k).equalsIgnoreCase(name)) return heads.get(k).plc;
        if (name.toUpperCase(Locale.ROOT).startsWith("PLC_")) try {
            int n = Integer.parseInt(name.substring(4)) - 1;
            if (n >= 0 && n < heads.size()) return heads.get(n).plc;
        } catch (NumberFormatException ignored) { }
        return null;
    }

    @Nullable
    private static Integer op(Plc p, String key) {
        Integer op = p.findTag(key);
        if (op != null) return op;
        int a = Plc.parseAddress(key);
        return a < 0 ? null : a;
    }

    @Nullable
    public Ref resolve(String tag) {
        String t = tag.trim();
        if (t.isEmpty()) return null;
        int dot = t.indexOf('.');
        // "%M0.1" alone: an address of the first PLC (its dot is not a PLC separator)
        if (dot > 0 && !t.startsWith("%")) {
            String a = t.substring(0, dot), b = t.substring(dot + 1);
            Plc p = plc(a);
            if (p != null) {
                Integer op = op(p, b);
                return op == null ? null : new Ref(p, op, null, b);
            }
            NetworkAdapterPart u = units.get(a.toUpperCase(Locale.ROOT));
            if (u != null) return new Ref(null, -1, u, b.toUpperCase(Locale.ROOT));
            return null;
        }
        for (SectionBlockEntity h : heads) {
            Integer op = h.plc.findTag(t);
            if (op != null) return new Ref(h.plc, op, null, t);
        }
        if (!heads.isEmpty()) {
            int a = Plc.parseAddress(t);
            if (a >= 0) return new Ref(heads.get(0).plc, a, null, t);
        }
        return null;
    }
}
