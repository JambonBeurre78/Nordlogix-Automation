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
    private interface Script { void set(Plc p, int k, boolean[] in); }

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
            for (int q = 8; q < 16; q++) b.append(p.mem[q] ? '1' : '0');
            for (int q = 0; q < mwCount; q++) b.append(' ').append(p.mw[q]);
            for (int q = 0; q < 10; q++) b.append(' ').append(p.qw[q]);
            log.add(b.toString());
        }
        return log;
    }

    private void same(String lesson, String variant, int scans, int mwCount, Script script) throws Exception {
        Plc st = load(lesson), other = load(variant);
        List<String> a = run(st, scans, mwCount, script);
        List<String> b = run(other, scans, mwCount, script);
        for (int k = 0; k < a.size(); k++)
            if (!a.get(k).equals(b.get(k))) fail(variant + " differs from " + lesson + " at scan " + k + ":\n" + a.get(k) + "\n" + b.get(k)
                    + "\nbefore: " + (k > 0 ? a.get(k - 1) + " | " + b.get(k - 1) : ""));
        assertTrue(new java.util.HashSet<>(a).size() > 3, variant + ": the scenario must do something");
        assertEquals(0, com.jambonbeurre78.automation.station.Compiler.check(other).errors, variant);
    }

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
}
