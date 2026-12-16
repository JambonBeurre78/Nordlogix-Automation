package com.jambonbeurre78.automation.net;

import com.jambonbeurre78.automation.net.NetOverview.Filter;
import com.jambonbeurre78.automation.net.NetOverview.Row;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The network overview model: grouping by ME grid and sub-network, filters, counts, and the snapshot encoding. */
class NetOverviewTest {
    private static Row plc(String name, int me, int sub, String state, String ip) {
        return new Row("id-" + name, NetOverview.PLC, name, ip, false, "02:00:00:00:00:01", me, sub, sub, true, "NX-1200", state, state.equals("fault") ? "no_cpu" : "",
                120, 10, 256, "minecraft:overworld", sub * 10, 64, 0, 5, 0, "Alice", false, true, true);
    }

    private static Row dev(String kind, int me, int sub, String state) {
        return new Row("pos:" + kind + sub, kind, "", "", false, "", me, sub, 0, true, "", state, "", 0, 0, 0, "minecraft:overworld", 1, 2, 3, 7, 0, "", false, false, true);
    }

    private static Row out(String name) {
        return new Row("id-" + name, NetOverview.PLC, name, "10.77.0.9", false, "", -1, -1, 0, false, "", NetOverview.OFFLINE, "", 0, 0, 0, "minecraft:overworld", 0, 0, 0, -1, 600, "", false, false, false);
    }

    private static List<Row> sample() {
        List<Row> r = new ArrayList<>();
        r.add(plc("CELL", 1, 3, "run", "10.40.1.10"));
        r.add(plc("TANK", 0, 1, "stop", "10.77.0.3"));
        r.add(plc("CMD", 0, 0, "run", "10.10.1.10"));
        r.add(plc("MACH", 0, 2, "fault", "10.30.1.10"));
        r.add(dev(NetOverview.ROBOT, 1, 3, "run"));
        r.add(dev(NetOverview.PATCH, 0, 0, "up"));
        r.add(out("OLD"));
        return r;
    }

    @Test
    void groupsByMeGridThenSubNetwork() {
        var g = NetOverview.group(sample());
        assertEquals(3, g.size(), "ME 1, ME 2 and the devices out of reach");
        assertEquals(0, g.get(0).me());
        assertEquals(List.of(0, 1, 2), g.get(0).subs().stream().map(NetOverview.Sub::sub).toList());
        assertEquals(1, g.get(1).me());
        assertEquals(-1, g.get(2).me(), "out of reach goes last");
        // inside a sub-network: the patch cabinet first, then PLCs by name
        var sub0 = g.get(0).subs().get(0).rows();
        assertEquals(NetOverview.PATCH, sub0.get(0).kind());
        assertEquals("CMD", sub0.get(1).name());
        // a PLC then the robot in sub-network 3
        var sub3 = g.get(1).subs().get(0).rows();
        assertEquals(List.of("CELL", ""), sub3.stream().map(Row::name).toList());
        assertEquals(7, g.stream().mapToInt(NetOverview.Net::count).sum());
    }

    @Test
    void selectingASubNetworkListsOnlyItsDevices() {
        var rows = NetOverview.filter(sample(), new Filter(-1, 3, "", ""));
        assertEquals(2, rows.size());
        assertTrue(rows.stream().allMatch(r -> r.sub() == 3));
        assertEquals(1, NetOverview.filter(sample(), new Filter(0, 2, "", "")).size());
        assertEquals(0, NetOverview.filter(sample(), new Filter(1, 2, "", "")).size());
    }

    @Test
    void stateFilterUsesBuckets() {
        var all = sample();
        assertEquals(4, NetOverview.filter(all, new Filter(-1, -1, "run", "")).size(), "two PLCs, the robot, the tunnel that is up");
        assertEquals(1, NetOverview.filter(all, new Filter(-1, -1, "fault", "")).size());
        assertEquals(1, NetOverview.filter(all, new Filter(-1, -1, "stop", "")).size());
        assertEquals(1, NetOverview.filter(all, new Filter(-1, -1, "other", "")).size(), "offline is neither run, stop nor fault");
        assertEquals("run", NetOverview.bucket("up"));
        assertEquals("fault", NetOverview.bucket("down"));
        assertEquals("stop", NetOverview.bucket("idle"));
    }

    @Test
    void textSearchMatchesNameAddressCpuAndOwner() {
        var all = sample();
        assertEquals(1, NetOverview.filter(all, new Filter(-1, -1, "", "mach")).size());
        assertEquals(1, NetOverview.filter(all, new Filter(-1, -1, "", "10.40.1")).size());
        assertEquals(4, NetOverview.filter(all, new Filter(-1, -1, "", "ALICE")).size(), "case-insensitive; the four PLCs that have an owner");
        assertEquals(4, NetOverview.filter(all, new Filter(-1, -1, "", "nx-1200")).size());
        assertEquals(1, NetOverview.filter(all, new Filter(-1, -1, "", "robot")).size());
        assertEquals(sample().size(), NetOverview.filter(all, new Filter(-1, -1, "", "  ")).size());
        // filters combine
        assertEquals(1, NetOverview.filter(all, new Filter(0, -1, "run", "cmd")).size());
        assertEquals(0, NetOverview.filter(all, new Filter(1, -1, "run", "cmd")).size());
    }

    @Test
    void linesHaveHeadersAndOnlyFilteredDevices() {
        var lines = NetOverview.lines(sample(), new Filter(-1, -1, "fault", ""));
        assertEquals(3, lines.size(), "ME header, sub-network header, one PLC");
        assertTrue(lines.get(0).header() && lines.get(0).sub() == -2);
        assertTrue(lines.get(1).header() && lines.get(1).sub() == 2 && lines.get(1).count() == 1);
        assertEquals("MACH", lines.get(2).row().name());
        assertTrue(NetOverview.lines(sample(), new Filter(-1, -1, "", "zzz")).isEmpty());
    }

    @Test
    void countsAndFilterRanges() {
        assertArrayEquals(new int[]{4, 1, 1, 1}, NetOverview.counts(sample()), "run (PLC, PLC, robot, patch up), stop, fault, other");
        assertEquals(2, NetOverview.meCount(sample()));
        assertEquals(4, NetOverview.subCount(sample()));
    }

    @Test
    void snapshotEncodingRoundTrips() {
        var rows = sample();
        assertEquals(rows, NetOverview.decode(NetOverview.encode(rows)));
        var many = new ArrayList<Row>();
        for (int i = 0; i < NetOverview.MAX_ROWS + 40; i++) many.add(plc("P" + i, 0, 0, "run", ""));
        assertEquals(NetOverview.MAX_ROWS, NetOverview.decode(NetOverview.encode(many)).size(), "a decoded snapshot is bounded");
    }

    @Test
    void controlNeedsAPlcInReach() {
        assertTrue(plc("A", 0, 0, "run", "").controllable());
        assertFalse(out("B").controllable());
        assertFalse(dev(NetOverview.ROBOT, 0, 0, "run").controllable());
    }
}
