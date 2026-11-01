package com.jambonbeurre78.automation.iec;

import static org.junit.jupiter.api.Assertions.*;

import com.jambonbeurre78.automation.plc.Plc;
import com.jambonbeurre78.automation.station.ProjectFile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The lessons that exist in Structured Text and in LAD (and FBD) behave the same on scripted inputs. */
class LessonLanguagesTest {
    /** Memory bits compared: M0.0..M1.7 for the first lessons (the LAD ones keep helpers in M2), M0.0..M2.5 for the robot lessons (they use M2.x for HMI tags). */
    private static int memTo = 16;

    private interface Script { void set(Plc p, int k, boolean[] in); }

    @org.junit.jupiter.api.BeforeEach
    void resetMem() { memTo = 16; }

    private static Plc load(String name) throws Exception {
        String text = new String(LessonLanguagesTest.class.getResourceAsStream("/mcautomation_ai/demos/" + name + ".json").readAllBytes(), StandardCharsets.UTF_8);
        Plc p = ProjectFile.read(text);
        p.select(0);
        p.running = true;
        return p;
    }

    private static List<String> run(Plc p, int scans, int mwCount, Script script) {
        boolean[] in = new boolean[32];
        assertTrue(p.stErrors().isEmpty(), p.stErrors().toString());
        List<String> log = new ArrayList<>();
        for (int k = 0; k < scans; k++) {
            java.util.Arrays.fill(in, false);
            script.set(p, k, in);
            p.scan(in);
            StringBuilder b = new StringBuilder();
            for (int q = 0; q < 8; q++) b.append(p.out[q] ? '1' : '0');
            b.append(' ');
            for (int q = 0; q < memTo; q++) b.append(p.mem[q] ? '1' : '0');
            for (int q = 0; q < mwCount; q++) b.append(' ').append(p.mw[q]);
            for (int q = 0; q < 16; q++) b.append(' ').append(p.qw[q]);
            log.add(b.toString());
        }
        return log;
    }

    private List<String> same(String lesson, String variant, int scans, int mwCount, Script script) throws Exception {
        Plc st = load(lesson), other = load(variant);
        List<String> a = run(st, scans, mwCount, script);
        List<String> b = run(other, scans, mwCount, script);
        for (int k = 0; k < a.size(); k++)
            if (!a.get(k).equals(b.get(k))) fail(variant + " differs from " + lesson + " at scan " + k + ":\n" + a.get(k) + "\n" + b.get(k)
                    + "\nbefore: " + (k > 0 ? a.get(k - 1) + " | " + b.get(k - 1) : ""));
        assertTrue(new java.util.HashSet<>(a).size() > 3, variant + ": the scenario must do something");
        assertEquals(0, com.jambonbeurre78.automation.station.Compiler.check(other).errors, variant);
        return a;
    }

    /** True when output bit q (0-7) or memory bit m was ever on in a log line (the scenario really reached that state). */
    private static boolean everQ(List<String> log, int q) { return log.stream().anyMatch(l -> l.charAt(q) == '1'); }

    private static boolean everM(List<String> log, int m) { return log.stream().anyMatch(l -> l.charAt(9 + m) == '1'); }

    @Test
    void counter() throws Exception {
        same("counter", "counter_lad", 80, 2, (p, k, in) -> {
            p.mem[0] = k % 4 == 1 && k < 24;
            p.mem[1] = k >= 30 && k % 6 == 1 && k < 40;
            p.mem[2] = k == 60;
        });
    }

    @Test
    void trafficLight() throws Exception {
        same("traffic", "traffic_lad", 900, 0, (p, k, in) -> {
            in[0] = k >= 20 && k < 23 || k >= 450 && k < 452;
            in[1] = k >= 600 && k < 700;
        });
    }

    @Test
    void analog() throws Exception {
        for (String v : new String[] {"analog_lad", "analog_fbd"})
            same("analog", v, 60, 1, (p, k, in) -> {
                p.iw[0] = (k / 3) % 16;
                p.iw[1] = (k * 5) % 16;
                in[0] = k >= 30;
            });
    }

    @Test
    void drive() throws Exception {
        same("drive", "drive_lad", 80, 2, (p, k, in) -> {
            p.mem[0] = k == 3 || k == 60;
            p.mem[1] = k == 40;
            p.mem[2] = k == 52;
            p.mem[3] = k > 20 && k < 25;
            p.iw[8] = k < 10 ? 1 : k < 30 ? 7 : k < 36 ? 8 + 256 * 2 : 1;
            p.iw[9] = k * 2;
        });
    }

    @Test
    void robot() throws Exception {
        same("robot", "robot_lad", 120, 2, (p, k, in) -> {
            p.mem[0] = k == 2;
            p.mem[1] = k == 100;
            p.mem[2] = k == 110;
            int step = k / 6 % 5 + 1;
            p.iw[8] = k < 2 ? 1 : 2 + 32;
            p.iw[9] = step;
            p.iw[10] = step == 4 ? 3 : 0;
        });
    }

    /** The status words of robot n (0-3) as a robot would send them: running, waiting on some steps, a step number, a held count. */
    private static void robot(Plc p, int n, int step, boolean waiting, int held) {
        p.iw[8 + 3 * n] = 2 + (waiting ? 16 : 0) + (held > 0 ? 32 : 0);
        p.iw[9 + 3 * n] = step;
        p.iw[10 + 3 * n] = held;
    }

    @Test
    void robotSort() throws Exception {
        memTo = 22;
        same("robot_sort", "robot_sort_lad", 300, 5, (p, k, in) -> {
            p.mem[0] = k == 2 || k == 200;
            p.mem[1] = k == 150;
            p.mem[2] = k == 240;
            int step = k / 3 % 9 + 1;
            robot(p, 0, step, step % 3 == 0, step == 2 || step == 5 || step == 8 ? 1 + k % 4 : 0);
        });
    }

    @Test
    void robotPalletize() throws Exception {
        memTo = 22;
        var log = same("robot_palletize", "robot_palletize_lad", 500, 6, (p, k, in) -> {
            p.mem[0] = k == 2;
            p.mem[1] = k == 5000;
            p.mem[2] = k == 450;
            in[0] = k == 470;
            int step = k % 4 < 2 ? 1 : 2;
            robot(p, 0, step, step == 1, step == 2 ? 1 : 0);
        });
        assertTrue(everM(log, 12) && everQ(log, 0), "the four pallets were filled: Pallet_Full and the lamp");
    }

    @Test
    void robotTending() throws Exception {
        memTo = 22;
        int[] st = new int[2];
        var log = same("robot_tending", "robot_tending_lad", 1200, 2, (p, k, in) -> {
            p.mem[0] = k == 2 || k == 400;
            p.mem[1] = k == 380;
            p.mem[2] = k == 650;
            // a little robot: steps 1-2 pick, step 3 waits for the PLC's input 1 (bit 12 of the control word it was sent), 4-5 unload (step 5 places 2 items), 6 loops
            if (k == 0) st[0] = st[1] = 0;
            if (st[0] == 0) st[0] = 1;
            st[1]++;
            boolean go = ((int) p.qw[8] >> 12 & 1) != 0;
            switch (st[0]) {
                case 1, 2 -> { if (st[1] > 15) { st[0]++; st[1] = 0; } }
                case 3 -> { if (go) { st[0] = 4; st[1] = 0; } }
                case 4, 5 -> { if (st[1] > 10) { st[0]++; st[1] = 0; } }
                default -> { if (st[1] > 5) { st[0] = 1; st[1] = 0; } }
            }
            robot(p, 0, st[0], st[0] == 3 && !go, st[0] == 5 ? 2 : 0);
        });
        assertTrue(everM(log, 12), "Machine_Done came on");
        assertTrue(everM(log, 13), "Machine_Busy came on");
    }

    @Test
    void robotCell() throws Exception {
        memTo = 22;
        var log = same("robot_cell", "robot_cell_lad", 500, 2, (p, k, in) -> {
            p.mem[0] = k == 2 || k == 300;
            p.mem[1] = k == 280;
            p.mem[2] = k == 200 || k == 440;
            p.mem[3] = k == 250;
            int a = k / 5 % 4 + 1, b = k / 7 % 3 + 1;
            robot(p, 0, a, a == 2, a == 3 ? 4 : 0);
            robot(p, 1, b, b == 1, b == 3 ? 4 : 0);
        });
        assertTrue(everM(log, 16) && everM(log, 17), "both robots were let in to the buffer");
        assertTrue(everM(log, 15), "the e-stop came on");
    }

    @Test
    void robotFactory() throws Exception {
        memTo = 22;
        var log = same("robot_factory", "robot_factory_lad", 700, 6, (p, k, in) -> {
            p.mem[0] = k == 2 || k == 500;
            p.mem[1] = k == 400;
            p.mem[2] = k == 450;
            p.mem[3] = k == 480;
            in[0] = k == 650;
            int s1 = k / 3 % 6 + 1, s2 = k / 4 % 8 + 1, s3 = k / 5 % 5 + 1, s4 = k % 4 < 2 ? 1 : 2;
            robot(p, 0, s1, s1 == 1, s1 == 2 || s1 == 4 || s1 == 6 ? 1 : 0);
            robot(p, 1, s2, s2 == 3, s2 == 2 || s2 == 5 || s2 == 8 ? 1 : 0);
            robot(p, 2, s3, false, s3 == 2 || s3 == 5 ? 1 : 0);
            robot(p, 3, s4, false, s4 == 2 ? 1 : 0);
        });
        assertTrue(everM(log, 9) && everQ(log, 2) && everQ(log, 1), "the line ran (green light), the e-stop raised the alarm");
        assertTrue(everM(log, 14) && everM(log, 18), "robots 1 and 3 were running");
    }

    @Test
    void sensors() throws Exception {
        var log = same("sensors", "sensors_lad", 120, 2, (p, k, in) -> {
            for (int i = 0; i < 6; i++) in[i] = (k / (3 + 2 * i)) % 2 == 1;
            p.iw[5] = (k * 7) % 101;
            p.mem[0] = k == 100;
        });
        assertTrue(everQ(log, 5), "the level lamp lit");
    }

    @Test
    void encoder() throws Exception {
        var log = same("encoder", "encoder_lad", 100, 5, (p, k, in) -> {
            p.mem[0] = k == 3;
            p.mem[1] = k == 80;
            p.mem[2] = k == 50;
            p.mem[3] = k == 60;
            p.iw[8] = k < 10 ? 1 : 3;
            p.iw[11] = k < 40 ? 1 : 1 + 4 + 8;      // enabled, then count >= compare and counting up
            p.iw[12] = k * 3;
            p.iw[13] = k * 11;
            p.iw[0] = (k * 13) % 360;
        });
        assertTrue(log.stream().anyMatch(l -> l.contains(" 1000.0")), "the preset value 1000 reaches %QW11");
        assertTrue(everM(log, 9), "compare bit seen");
    }

    @Test
    void servo() throws Exception {
        var log = same("servo", "servo_lad", 160, 4, (p, k, in) -> {
            p.mem[0] = k > 2;                               // Power
            p.mem[1] = k == 30;                             // Reset
            p.mem[2] = k == 6;                              // Home
            p.mem[3] = k == 140;                            // Stop
            p.mem[4] = k == 40;
            p.mem[5] = k == 60 || k == 100;
            p.mem[6] = k == 80;
            p.mem[7] = k == 120;
            p.iw[8] = k < 3 ? 0 : k < 40 ? 1 + 32 + 64 : k < 90 ? 1 + 32 + 2 : 1 + 32 + 4 + 16;
            p.iw[9] = k % 50;
            p.iw[10] = k * 3;
        });
        assertTrue(log.stream().anyMatch(l -> l.contains(" 90.0")) && log.stream().anyMatch(l -> l.contains(" 270.0")), "targets 90 and 270 were chosen");
    }
}
