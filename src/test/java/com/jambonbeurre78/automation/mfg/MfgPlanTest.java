package com.jambonbeurre78.automation.mfg;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.jambonbeurre78.automation.mfg.MfgPlan.Kind;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

/** The machine plans are derived from layouts.json: every machine must give a valid plan whose block counts match the layout cells. */
class MfgPlanTest {
    @Test
    void everyMachineHasAPlan() {
        assertEquals(8, MbLayout.ORDER.size(), "the 8 machining multiblocks");
        assertEquals(MbLayout.ORDER.size(), MfgPlan.all().size());
        for (String id : MbLayout.ORDER) assertNotNull(MfgPlan.of(id), id);
        assertNull(MfgPlan.of("nope"));
    }

    @Test
    void blockCountsMatchTheLayoutCells() {
        for (MfgPlan plan : MfgPlan.all()) {
            MbLayout l = plan.layout;
            int sum = 0;
            for (Kind k : Kind.values()) sum += plan.count(k);
            assertEquals(l.w * l.d * l.h, plan.total(), l.id);
            assertEquals(plan.total(), sum, l.id + ": counts add up to the box");
            assertEquals(1, plan.count(Kind.CONTROLLER), l.id + ": one controller");
            int ports = 0;
            for (Kind k : Kind.values()) if (k.isPort()) ports += plan.count(k);
            assertEquals(l.ports.size(), ports, l.id + ": one port cell per port");
            assertEquals(plan.total() - 1 - ports, plan.count(Kind.CASING), l.id + ": the rest is casing");
        }
    }

    @Test
    void everyCellMatchesItsLayoutRole() {
        for (MfgPlan plan : MfgPlan.all()) {
            MbLayout l = plan.layout;
            assertTrue(l.cx >= 0 && l.cx < l.w && l.cy >= 0 && l.cy < l.d && l.cz >= 0 && l.cz < l.h, l.id + ": controller inside the box");
            for (int z = 0; z < l.h; z++) for (int y = 0; y < l.d; y++) for (int x = 0; x < l.w; x++) {
                MbLayout.Port p = l.portAt(x, y, z);
                Kind k = plan.kind(x, y, z);
                if (x == l.cx && y == l.cy && z == l.cz) {
                    assertEquals(Kind.CONTROLLER, k, l.id);
                    assertNull(p, l.id + ": the controller cell is no port");
                } else if (p != null) {
                    assertEquals(Kind.ofPort(p), k, l.id);
                    assertSame(p, plan.port(x, y, z));
                } else {
                    assertEquals(Kind.CASING, k, l.id);
                }
            }
            for (MbLayout.Port p : l.ports) assertTrue(p.x() >= 0 && p.x() < l.w && p.y() >= 0 && p.y() < l.d && p.z() >= 0 && p.z() < l.h, l.id + ": port inside the box");
        }
    }

    @Test
    void everyMachineIsNamedInBothLanguages() throws Exception {
        for (String lang : new String[]{"en_us", "fr_fr"}) {
            try (var in = MfgPlanTest.class.getResourceAsStream("/assets/mcautomation/lang/" + lang + ".json")) {
                JsonObject o = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                for (String id : MbLayout.ORDER) assertTrue(o.has("gui.mcautomation.plan.machine." + id), lang + " " + id);
                for (Kind k : Kind.values()) assertTrue(o.has("gui.mcautomation.plan.kind." + k.id), lang + " " + k.id);
                for (MfgPlan plan : MfgPlan.all()) for (MbLayout.Port p : plan.layout.ports) {
                    assertTrue(o.has("gui.mcautomation.plan.io." + p.io()), lang + " io " + p.io());
                    assertTrue(o.has("gui.mcautomation.plan.face." + p.face()), lang + " face " + p.face());
                }
                assertTrue(o.has("item.mcautomation.mfg_plan"), lang);
            }
        }
    }

    @Test
    void defaultHatchLayoutIsWithinTheLimits() {
        for (MfgPlan plan : MfgPlan.all()) {
            assertTrue(plan.valid(), plan.layout.id + ": the designed hatches are accepted");
            assertFalse(plan.isCustom(), plan.layout.id);
            for (String g : MbLayout.GROUPS) {
                int[] lim = plan.layout.limit(g);
                assertTrue(lim[0] <= lim[1], plan.layout.id + " " + g);
                assertTrue(plan.groupCount(g) >= lim[0] && plan.groupCount(g) <= lim[1], plan.layout.id + " " + g + " " + plan.groupCount(g));
            }
            assertEquals(1, plan.layout.limit("fe")[0], plan.layout.id + ": power is required");
            assertEquals(1, plan.layout.limit("item_in")[0], plan.layout.id);
            assertEquals(1, plan.layout.limit("item_out")[0], plan.layout.id);
        }
    }

    @Test
    void anyCasingCellCanBecomeAHatch() {
        for (MfgPlan def : MfgPlan.all()) {
            MbLayout l = def.layout;
            int ctrl = l.cellIndex(l.cx, l.cy, l.cz);
            int casing = -1;
            for (int i = 0; i < l.cells() && casing < 0; i++) if (i != ctrl && def.kind(i % l.w, i / l.w % l.d, i / (l.w * l.d)) == Kind.CASING) casing = i;
            assertTrue(casing >= 0, l.id + " has a casing cell");
            MfgPlan more = def.with(casing, Kind.PORT_ITEM_IN);
            assertTrue(more.isCustom(), l.id);
            assertEquals(Kind.PORT_ITEM_IN, more.kind(casing % l.w, casing / l.w % l.d, casing / (l.w * l.d)));
            assertEquals(def.count(Kind.CASING) - 1, more.count(Kind.CASING));
            assertEquals(def.groupCount("item_in") + 1, more.groupCount("item_in"));
            assertEquals(def.count(Kind.CONTROLLER), more.count(Kind.CONTROLLER));
            // the layout code is kept by the plan item and read back
            assertEquals(more.code(), MfgPlan.of(l.id, more.code()).code());
            // putting the cell back gives the default plan again
            assertSame(def, more.with(casing, Kind.CASING), l.id);
            // the controller cell cannot be changed
            assertSame(def, def.with(ctrl, Kind.PORT_FE), l.id);
            assertSame(def, def.with(ctrl, Kind.CASING), l.id);
        }
    }

    @Test
    void movingAHatchKeepsThePlanValidAndTooManyDoNot() {
        MfgPlan def = MfgPlan.of("vmc");
        MbLayout l = def.layout;
        MbLayout.Port fe = l.ports.stream().filter(p -> p.type().equals("fe")).findFirst().orElseThrow();
        int from = l.cellIndex(fe.x(), fe.y(), fe.z());
        int to = -1;
        for (int i = 0; i < l.cells() && to < 0; i++) if (i != from && def.kind(i % l.w, i / l.w % l.d, i / (l.w * l.d)) == Kind.CASING) to = i;
        MfgPlan moved = def.with(to, Kind.PORT_FE).with(from, Kind.CASING);
        assertTrue(moved.valid(), "the energy hatch moved to another casing cell");
        assertEquals(1, moved.groupCount("fe"));
        assertNull(moved.port(to % l.w, to / l.w % l.d, to / (l.w * l.d)), "no default entry there");
        // no energy hatch at all, or three of them, is refused
        assertFalse(def.with(from, Kind.CASING).valid());
        MfgPlan three = def;
        int placed = 0;
        for (int i = 0; i < l.cells() && placed < 2; i++) {
            int x = i % l.w, y = i / l.w % l.d, z = i / (l.w * l.d);
            if (three.kind(x, y, z) == Kind.CASING) { three = three.with(i, Kind.PORT_FE); placed++; }
        }
        assertEquals(3, three.groupCount("fe"));
        assertFalse(three.valid());
        // a bidirectional bus counts for both item groups
        MfgPlan both = def.with(to, Kind.PORT_ITEM);
        assertEquals(def.groupCount("item_in") + 1, both.groupCount("item_in"));
        assertEquals(def.groupCount("item_out") + 1, both.groupCount("item_out"));
    }

    @Test
    void anInvalidCodeFallsBackToTheDefaultPlan() {
        MfgPlan def = MfgPlan.of("fdm");
        assertSame(def, MfgPlan.of("fdm", null));
        assertSame(def, MfgPlan.of("fdm", "short"));
        assertSame(def, MfgPlan.of("fdm", "?".repeat(def.total())));
        assertSame(def, MfgPlan.of("fdm", "c".repeat(def.total())), "no controller in the code");
        assertSame(def, MfgPlan.of("fdm", def.code()));
    }

    @Test
    void everyHatchHasItsAssetsAndNames() throws Exception {
        java.util.Set<String> legacy = java.util.Set.of("fe", "item", "fluid", "net");
        for (Kind k : Kind.values()) {
            if (!k.isPort()) continue;
            String id = legacy.contains(k.id) ? "machine_port_" + k.id : "machine_hatch_" + k.id;
            for (String path : new String[]{"/assets/mcautomation/blockstates/" + id + ".json", "/assets/mcautomation/models/item/" + id + ".json",
                    "/assets/mcautomation/models/block/mb/hatch_" + k.id + ".json", "/assets/mcautomation/textures/block/mfg/mb/hatch_" + k.id + ".png",
                    "/data/mcautomation/recipe/" + id + ".json", "/data/mcautomation/loot_table/blocks/" + id + ".json"})
                assertNotNull(MfgPlanTest.class.getResource(path), path);
            for (String lang : new String[]{"en_us", "fr_fr"}) {
                try (var in = MfgPlanTest.class.getResourceAsStream("/assets/mcautomation/lang/" + lang + ".json")) {
                    JsonObject o = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                    assertTrue(o.has("block.mcautomation." + id), lang + " " + id);
                    assertTrue(o.has("tip.mcautomation." + id + ".what"), lang + " " + id);
                    for (String g : MbLayout.GROUPS) assertTrue(o.has("gui.mcautomation.plan.group." + g), lang + " " + g);
                }
            }
        }
    }

    @Test
    void everyCellHasAnOverlayForEachHatch() {
        // the formed model of a hatch is the machine cell plus a plate on its outside faces: a model exists for each outside face set of each machine
        for (MfgPlan plan : MfgPlan.all()) {
            MbLayout l = plan.layout;
            for (int z = 0; z < l.h; z++) for (int y = 0; y < l.d; y++) for (int x = 0; x < l.w; x++) {
                StringBuilder m = new StringBuilder();
                if (y == 0) m.append('n');
                if (y == l.d - 1) m.append('s');
                if (x == 0) m.append('e');
                if (x == l.w - 1) m.append('w');
                if (z == l.h - 1) m.append('u');
                if (m.length() == 0 && z == 0) m.append('d');
                assertTrue(m.length() > 0, l.id + " cell " + x + y + z + " has an outside face");
                for (Kind k : Kind.values()) if (k.isPort())
                    assertNotNull(MfgPlanTest.class.getResource("/assets/mcautomation/models/block/mb/hatch_" + k.id + "_" + m + ".json"), l.id + " " + k.id + " " + m);
            }
        }
    }
}
