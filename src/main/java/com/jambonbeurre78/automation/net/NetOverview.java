package com.jambonbeurre78.automation.net;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;

/**
 * The model of the "Network overview" page of the engineering laptop: one {@link Row} per device (PLC, Redwell rack, patch cabinet,
 * drive, robot, machining controller), the grouping (ME grid, then sub-network) and the filters. Plain data and pure functions (no world
 * access), shared by the server (which builds and encodes the snapshot) and the client (which decodes, filters and draws it): unit tested.
 */
public final class NetOverview {
    private NetOverview() {}

    /** Most rows one snapshot carries (the packet stays small and bounded). */
    public static final int MAX_ROWS = 128;

    public static final String PLC = "plc", REDWELL = "redwell", PATCH = "patch", DRIVE = "drive", ROBOT = "robot", MACHINE = "machine";
    public static final String RUN = "run", STOP = "stop", FAULT = "fault", UP = "up", DOWN = "down", IDLE = "idle", OFFLINE = "offline";

    /**
     * One device. me / sub: index of the ME grid and of the sub-network (-1 = none, for a device that is out of reach). x y z and dim are
     * where the server saw it; dist is in blocks from the laptop (-1 = other dimension); seenAgo in ticks (0 = live).
     */
    public record Row(String id, String kind, String name, String ip, boolean fixed, String mac, int me, int sub, int hops, boolean up,
                      String cpu, String state, String fault, int scanUs, int tags, int tagLimit,
                      String dim, int x, int y, int z, int dist, long seenAgo, String owner, boolean locked, boolean mayControl, boolean inReach) {
        public boolean isPlc() { return kind.equals(PLC) || kind.equals(REDWELL); }

        /** The PLC may be told to run or stop by this player (the existing ownership / lock rules), and is in reach. */
        public boolean controllable() { return isPlc() && inReach && mayControl; }
    }

    /** The coarse state used by the filter: run, stop (stopped or idle), fault (fault or tunnel down), other (out of reach...). */
    public static String bucket(String state) {
        return switch (state) {
            case RUN, UP -> RUN;
            case STOP, IDLE -> STOP;
            case FAULT, DOWN -> FAULT;
            default -> "other";
        };
    }

    /** What the filter shows: me / sub = -1 for all; state "" for all, else a {@link #bucket}; text matches name, address, MAC, CPU, owner, kind. */
    public record Filter(int me, int sub, String state, String text) {
        public static final Filter ALL = new Filter(-1, -1, "", "");

        public boolean matches(Row r) {
            if (me >= 0 && r.me() != me) return false;
            if (sub >= 0 && r.sub() != sub) return false;
            if (!state.isEmpty() && !bucket(r.state()).equals(state)) return false;
            String q = text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
            if (q.isEmpty()) return true;
            for (String f : new String[]{r.name(), r.ip(), r.mac(), r.cpu(), r.owner(), r.kind(), r.state(), r.fault()})
                if (f != null && f.toLowerCase(Locale.ROOT).contains(q)) return true;
            return false;
        }
    }

    public static List<Row> filter(List<Row> rows, Filter f) {
        List<Row> out = new ArrayList<>();
        for (Row r : rows) if (f.matches(r)) out.add(r);
        return out;
    }

    private static int kindOrder(String k) {
        return switch (k) {
            case PATCH -> 0;
            case PLC, REDWELL -> 1;
            case MACHINE -> 2;
            case ROBOT -> 3;
            case DRIVE -> 4;
            default -> 5;
        };
    }

    private static final Comparator<Row> ORDER = Comparator.comparingInt((Row r) -> r.inReach() ? 0 : 1).thenComparingInt(Row::me).thenComparingInt(Row::sub)
            .thenComparingInt(r -> kindOrder(r.kind())).thenComparing(Row::name, String.CASE_INSENSITIVE_ORDER).thenComparingInt(Row::x).thenComparingInt(Row::z);

    /** A sub-network (or the devices out of reach, sub = -1) with its devices. */
    public record Sub(int me, int sub, List<Row> rows) {}

    /** An ME grid (me = -1: devices on a sub-network without an ME uplink, or out of reach) and its sub-networks. */
    public record Net(int me, List<Sub> subs) {
        public int count() {
            int n = 0;
            for (Sub s : subs) n += s.rows().size();
            return n;
        }
    }

    /** Groups rows by ME grid, then by sub-network, in a stable order. */
    public static List<Net> group(List<Row> rows) {
        List<Row> sorted = new ArrayList<>(rows);
        sorted.sort(ORDER);
        TreeMap<Integer, TreeMap<Integer, List<Row>>> m = new TreeMap<>();
        for (Row r : sorted) m.computeIfAbsent(r.inReach() ? r.me() : Integer.MAX_VALUE, k -> new TreeMap<>()).computeIfAbsent(r.sub(), k -> new ArrayList<>()).add(r);
        List<Net> out = new ArrayList<>();
        for (var e : m.entrySet()) {
            List<Sub> subs = new ArrayList<>();
            for (var s : e.getValue().entrySet()) subs.add(new Sub(e.getKey() == Integer.MAX_VALUE ? -1 : e.getKey(), s.getKey(), s.getValue()));
            out.add(new Net(e.getKey() == Integer.MAX_VALUE ? -1 : e.getKey(), subs));
        }
        return out;
    }

    /** One line of the table: a header of an ME grid (row == null, sub = -2), of a sub-network (row == null), or a device. */
    public record Line(int me, int sub, int count, Row row) {
        public boolean header() { return row == null; }
    }

    public static List<Line> lines(List<Row> rows, Filter f) {
        List<Line> out = new ArrayList<>();
        for (Net n : group(filter(rows, f))) {
            out.add(new Line(n.me(), -2, n.count(), null));
            for (Sub s : n.subs()) {
                out.add(new Line(s.me(), s.sub(), s.rows().size(), null));
                for (Row r : s.rows()) out.add(new Line(s.me(), s.sub(), 0, r));
            }
        }
        return out;
    }

    /** Counts by bucket: {run, stop, fault, other}. */
    public static int[] counts(List<Row> rows) {
        int[] c = new int[4];
        for (Row r : rows) {
            switch (bucket(r.state())) {
                case RUN -> c[0]++;
                case STOP -> c[1]++;
                case FAULT -> c[2]++;
                default -> c[3]++;
            }
        }
        return c;
    }

    /** The highest ME index and sub-network index present, +1 (how many values a filter cycles through). */
    public static int meCount(List<Row> rows) {
        int n = 0;
        for (Row r : rows) if (r.inReach()) n = Math.max(n, r.me() + 1);
        return n;
    }

    public static int subCount(List<Row> rows) {
        int n = 0;
        for (Row r : rows) if (r.inReach()) n = Math.max(n, r.sub() + 1);
        return n;
    }

    // ---- snapshot encoding (the "NetOv" tag of the laptop update)

    public static ListTag encode(List<Row> rows) {
        ListTag out = new ListTag();
        for (Row r : rows) {
            CompoundTag c = new CompoundTag();
            c.putString("Id", r.id());
            c.putString("K", r.kind());
            c.putString("N", r.name());
            c.putString("Ip", r.ip());
            c.putBoolean("Fx", r.fixed());
            c.putString("Mac", r.mac());
            c.putInt("Me", r.me());
            c.putInt("Sub", r.sub());
            c.putInt("Hops", r.hops());
            c.putBoolean("Up", r.up());
            c.putString("Cpu", r.cpu());
            c.putString("St", r.state());
            c.putString("Ft", r.fault());
            c.putInt("Scan", r.scanUs());
            c.putInt("Tags", r.tags());
            c.putInt("Cap", r.tagLimit());
            c.putString("Dim", r.dim());
            c.putInt("X", r.x());
            c.putInt("Y", r.y());
            c.putInt("Z", r.z());
            c.putInt("D", r.dist());
            c.putLong("Seen", r.seenAgo());
            c.putString("Ow", r.owner());
            c.putBoolean("Lk", r.locked());
            c.putBoolean("Ctl", r.mayControl());
            c.putBoolean("In", r.inReach());
            out.add(c);
        }
        return out;
    }

    public static List<Row> decode(ListTag list) {
        List<Row> out = new ArrayList<>();
        for (int i = 0; i < list.size() && out.size() < MAX_ROWS; i++) {
            CompoundTag c = list.getCompound(i);
            out.add(new Row(c.getString("Id"), c.getString("K"), c.getString("N"), c.getString("Ip"), c.getBoolean("Fx"), c.getString("Mac"),
                    c.getInt("Me"), c.getInt("Sub"), c.getInt("Hops"), c.getBoolean("Up"), c.getString("Cpu"), c.getString("St"), c.getString("Ft"),
                    c.getInt("Scan"), c.getInt("Tags"), c.getInt("Cap"), c.getString("Dim"), c.getInt("X"), c.getInt("Y"), c.getInt("Z"), c.getInt("D"),
                    c.getLong("Seen"), c.getString("Ow"), c.getBoolean("Lk"), c.getBoolean("Ctl"), c.getBoolean("In")));
        }
        return out;
    }
}
