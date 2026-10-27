package com.jambonbeurre78.automation.electrotech;

import com.jambonbeurre78.automation.electrotech.core.Comp;
import com.jambonbeurre78.automation.electrotech.core.ComponentType;
import com.jambonbeurre78.automation.electrotech.core.PlcPort;
import com.jambonbeurre78.automation.electrotech.core.Site;
import com.jambonbeurre78.automation.electrotech.core.Solver;
import com.jambonbeurre78.automation.electrotech.core.Wire;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

import static com.jambonbeurre78.automation.electrotech.core.ComponentType.*;
import static org.junit.jupiter.api.Assertions.*;

/** The solver (no Minecraft level needed), the geometry of clicks, and the tables the assets and texts are generated from. */
class ElectrotechTest {
    /** A cabinet without a level: devices, wires, a number of FE. */
    static class Fake implements Site {
        final long id;
        final List<Comp> comps = new ArrayList<>();
        final List<Wire> wires = new ArrayList<>();
        int energy = 1_000_000_000, taken;
        int next = 1;

        Fake(long id) { this.id = id; }

        Comp add(ComponentType t) { Comp c = new Comp(next++, t, 0, 0); comps.add(c); return c; }

        void wire(Comp a, String ta, Comp b, String tb) { wires.add(Wire.of(id, a.id, a.type.index(ta), id, b.id, b.type.index(tb), Wire.BLUE)); }

        @Override public long id() { return id; }
        @Override public List<Comp> comps() { return comps; }
        @Override public List<Wire> wires() { return wires; }
        @Override public int energy() { return energy; }
        @Override public int extract(int max) { int n = Math.min(max, energy); energy -= n; return n; }
        @Override public int push(int comp, int max) { taken += max; return max; }
        @Override public PlcPort plc() { return null; }
    }

    private static void run(Fake f, int n) {
        for (int i = 0; i < n; i++) Solver.evaluate(List.of(f));
    }

    @Test
    void sealInCircuitHoldsAndStops() {
        Fake f = new Fake(1);
        Comp psu = f.add(PSU24), start = f.add(PB_START), stop = f.add(PB_STOP), k1 = f.add(CONTACTOR);
        f.wire(psu, "L+", stop, "11");
        f.wire(stop, "12", start, "13");
        f.wire(start, "14", k1, "A1");
        f.wire(k1, "13", stop, "12");
        f.wire(k1, "14", k1, "A1");
        f.wire(k1, "A2", psu, "M");
        run(f, 3);
        assertFalse(k1.coil);
        start.pressed = Solver.PRESS_TICKS;
        run(f, 3);
        assertTrue(k1.coil);
        run(f, 20);
        assertTrue(k1.coil, "sealed in");
        stop.pressed = Solver.PRESS_TICKS;
        run(f, 3);
        assertFalse(k1.coil);
        run(f, 20);
        assertFalse(k1.coil, "stays off");
    }

    @Test
    void coilAndLampNeedBothLegs() {
        Fake f = new Fake(1);
        Comp psu = f.add(PSU24), lamp = f.add(LAMP_RED);
        f.wire(psu, "L+", lamp, "X1");
        run(f, 2);
        assertFalse(lamp.coil, "one leg only");
        f.wire(lamp, "X2", psu, "M");
        run(f, 2);
        assertTrue(lamp.coil);
        psu.tripped = false;
        f.energy = 0;
        run(f, 2);
        assertFalse(lamp.coil, "no FE, no 24 V");
    }

    @Test
    void shortCircuitTripsTheSupply() {
        Fake f = new Fake(1);
        Comp psu = f.add(PSU24), t = f.add(TERMINAL);
        f.wire(psu, "L+", t, "1");
        f.wire(t, "2", psu, "M");
        run(f, 3);
        assertTrue(psu.tripped);
        assertFalse(psu.powered);
    }

    @Test
    void thermalOverloadTripsAboveItsSettingOnly() {
        Fake f = new Fake(1);
        Comp mains = f.add(MAINS), ol = f.add(OVERLOAD), motor = f.add(MOTOR);
        for (int k = 1; k <= 3; k++) {
            f.wire(mains, "L" + k, ol, "L" + k);
            f.wire(ol, "T" + k, motor, k == 1 ? "U" : k == 2 ? "V" : "W");
        }
        ol.setting = 2500;
        run(f, 100);
        assertFalse(ol.tripped, "2000 per phase is under 2500");
        assertTrue(f.taken > 0, "FE flowed");
        ol.setting = 250;
        run(f, 100);
        assertTrue(ol.tripped);
        int before = f.taken;
        run(f, 5);
        assertEquals(before, f.taken, "nothing flows through a tripped overload");
    }

    @Test
    void geometryRoundTripsForEveryFacing() {
        for (CabinetKind k : CabinetKind.values())
            for (Direction f : new Direction[]{Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST}) {
                BlockPos o = new BlockPos(10, 64, -20);
                Comp c = new Comp(1, CONTACTOR, 1, 0);
                int term = c.type.index("T2");
                Vec3 target = Geometry.terminal(o, f, k, c, term);
                Vec3 eye = target.add(Vec3.atLowerCornerOf(f.getNormal()).scale(1.7)).add(0.3, 0.2, 0.25);
                double[] uv = Geometry.pick(o, f, k, eye, target.subtract(eye).normalize(), k.terminalDepth());
                assertNotNull(uv, k + " " + f);
                assertEquals(k.cellU(1) + c.type.terms[term].u(), uv[0], 1e-6, k + " " + f);
                assertEquals(k.levelV(0) + c.type.terms[term].v(), uv[1], 1e-6, k + " " + f);
                int[] hit = Geometry.terminalAt(k, List.of(c), uv[0], uv[1], 1.0);
                assertNotNull(hit);
                assertEquals(term, hit[1]);
                // looking away from the front sees nothing
                assertNull(Geometry.pick(o, f, k, eye, new Vec3(f.getStepX(), 0, f.getStepZ()), k.terminalDepth()));
            }
    }

    @Test
    void everyDeviceFitsAndHasUniqueTerminals() {
        for (ComponentType t : ComponentType.values()) {
            assertTrue(t.w <= 15 && t.h <= 4, t.id);
            var names = new HashSet<String>();
            for (var tm : t.terms) {
                assertTrue(names.add(tm.name()), t.id + " twice " + tm.name());
                assertTrue(tm.u() > 0 && tm.u() < 2 * t.w && tm.v() > 0 && tm.v() < 6 * t.h, t.id + " " + tm.name() + " outside the body");
            }
            // terminals must be told apart by the cursor: 1.5 px at least
            for (int i = 0; i < t.terms.length; i++)
                for (int j = i + 1; j < t.terms.length; j++)
                    assertTrue(Math.hypot(t.terms[i].u() - t.terms[j].u(), t.terms[i].v() - t.terms[j].v()) >= 1.9, t.id + " " + t.terms[i].name() + " / " + t.terms[j].name());
            assertEquals(t, ComponentType.byId(t.id));
        }
        for (CabinetKind k : CabinetKind.values()) assertTrue(k.cells >= 6 && k.levels >= 2);
    }

    @Test
    void facesTurnWithTheCabinet() {
        for (Direction f : new Direction[]{Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST})
            for (Face face : Face.values()) assertEquals(face, Face.of(f, face.global(f)));
        assertEquals(Direction.WEST, Face.LEFT.global(Direction.SOUTH));
        assertTrue(Face.LEFT.outer(CabinetKind.DOUBLE_CABINET, 0, 1) && !Face.LEFT.outer(CabinetKind.DOUBLE_CABINET, 1, 1));
        assertTrue(Face.TOP.outer(CabinetKind.FLOOR_CABINET, 0, 1) && !Face.TOP.outer(CabinetKind.FLOOR_CABINET, 0, 0));
    }

    @Test
    void moduleAndCablesOffByDefault() {
        // the module is on hold: off by default, and its cables with it
        assertFalse(ElectrotechConfig.enabled("module"));
        assertFalse(ElectrotechConfig.enabled("control"));
        assertFalse(ElectrotechConfig.enabled("power"));
    }

    @Test
    void controlCoresJoinAcrossCabinetsOfOneCable() {
        Fake a = new Fake(1) {
            @Override public long[] coreNets(int comp) { return new long[]{77}; }
        }, b = new Fake(2) {
            @Override public long[] coreNets(int comp) { return new long[]{77}; }
        };
        Comp psu = a.add(PSU24), ca = a.add(CORES), lamp = b.add(LAMP_RED), cb = b.add(CORES);
        a.wire(psu, "L+", ca, "1");
        b.wire(cb, "1", lamp, "X1");
        // the lamp's other leg to the supply's 0 V through core 2
        a.wire(psu, "M", ca, "2");
        b.wire(lamp, "X2", cb, "2");
        Solver.evaluate(List.of(a, b));
        Solver.evaluate(List.of(a, b));
        assertTrue(lamp.coil, "24 V went through the cable cores");
    }

    private static JsonObject json(String path) throws Exception {
        try (var in = ElectrotechTest.class.getResourceAsStream(path)) {
            assertNotNull(in, "missing " + path);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test
    void assetsAndTextsExistForEveryDevice() throws Exception {
        JsonObject en = json("/assets/mcautomation/lang/en_us.json"), fr = json("/assets/mcautomation/lang/fr_fr.json");
        for (ComponentType t : ComponentType.values()) {
            for (int v = 0; v < t.states; v++) json("/assets/mcautomation/models/block/electrotech/comp/" + t.id + "_" + v + ".json");
            assertTrue(en.has("electrotech.component." + t.id) && fr.has("electrotech.component." + t.id), t.id);
            if (!t.isRack()) {
                json("/assets/mcautomation/models/item/electrotech_" + t.id + ".json");
                json("/data/mcautomation/recipe/electrotech_" + t.id + ".json");
                for (String part : new String[]{"what", "power", "channels"})
                    assertTrue(en.has("tip.mcautomation.electrotech_" + t.id + "." + part) && fr.has("tip.mcautomation.electrotech_" + t.id + "." + part), t.id + " " + part);
            }
        }
        for (CabinetKind k : CabinetKind.values()) {
            json("/assets/mcautomation/blockstates/electrotech_" + k.id + ".json");
            json("/data/mcautomation/loot_table/blocks/electrotech_" + k.id + ".json");
            json("/data/mcautomation/recipe/electrotech_" + k.id + ".json");
            assertTrue(en.has("block.mcautomation.electrotech_" + k.id) && fr.has("block.mcautomation.electrotech_" + k.id), k.id);
            for (String s : new String[]{"closed", "open"})
                for (int x = 0; x < 2; x++) for (int y = 0; y < 2; y++) json("/assets/mcautomation/models/block/electrotech/" + k.id + "_" + s + "_" + x + "_" + y + ".json");
        }
        // every message key the code uses is in both files
        for (String key : new String[]{"electrotech.msg.no_room", "electrotech.msg.wired", "electrotech.tool.tester", "electrotech.potential.short", "electrotech.jade.cabinet"})
            assertTrue(en.has(key) && fr.has(key), key);
    }
}
