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
            assertEquals(0, plan.count(Kind.CASING), l.id + ": the new layouts use no old machine casing");
            int air = plan.count(Kind.AIR), struct = 0;
            for (Kind k : Kind.values()) if (k.isStruct()) struct += plan.count(k);
            assertEquals(plan.total() - 1 - ports - air, struct, l.id + ": the rest is structure blocks");
            assertTrue(air > 0, l.id + ": hollow room");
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
                    assertEquals(MfgPlan.base(l, l.cellIndex(x, y, z)), k, l.id);
                    assertNotEquals(Kind.CASING, k, l.id);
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
            for (int i = 0; i < l.cells() && casing < 0; i++) if (i != ctrl && def.kind(i % l.w, i / l.w % l.d, i / (l.w * l.d)).hatchCapable()) casing = i;
            assertTrue(casing >= 0, l.id + " has a casing cell");
            Kind base = def.kind(casing % l.w, casing / l.w % l.d, casing / (l.w * l.d));
            MfgPlan more = def.with(casing, Kind.PORT_ITEM_IN);
            assertTrue(more.isCustom(), l.id);
            assertEquals(Kind.PORT_ITEM_IN, more.kind(casing % l.w, casing / l.w % l.d, casing / (l.w * l.d)));
            assertEquals(def.count(base) - 1, more.count(base));
            assertEquals(def.groupCount("item_in") + 1, more.groupCount("item_in"));
            assertEquals(def.count(Kind.CONTROLLER), more.count(Kind.CONTROLLER));
            // the layout code is kept by the plan item and read back
            assertEquals(more.code(), MfgPlan.of(l.id, more.code()).code());
            // putting the cell back gives the default plan again
            assertSame(def, more.with(casing, base), l.id);
            // the controller cell cannot be changed
            assertSame(def, def.with(ctrl, Kind.PORT_FE), l.id);
            assertSame(def, def.with(ctrl, Kind.PLATED), l.id);
            // only plated, frame and stainless cells take a hatch: a glass, a coil or an air cell does not
            for (int i = 0; i < l.cells(); i++) {
                Kind k = def.kind(i % l.w, i / l.w % l.d, i / (l.w * l.d));
                if (!k.hatchCapable() && !k.isPort() && k != Kind.CONTROLLER) assertSame(def, def.with(i, Kind.PORT_FE), l.id + " " + k);
            }
        }
    }

    @Test
    void movingAHatchKeepsThePlanValidAndTooManyDoNot() {
        MfgPlan def = MfgPlan.of("vmc");
        MbLayout l = def.layout;
        MbLayout.Port fe = l.ports.stream().filter(p -> p.type().equals("fe")).findFirst().orElseThrow();
        int from = l.cellIndex(fe.x(), fe.y(), fe.z());
        int to = -1;
        for (int i = 0; i < l.cells() && to < 0; i++) if (i != from && def.kind(i % l.w, i / l.w % l.d, i / (l.w * l.d)).hatchCapable()) to = i;
        Kind feBase = def.baseKind(fe.x(), fe.y(), fe.z());
        MfgPlan moved = def.with(to, Kind.PORT_FE).with(from, feBase);
        assertTrue(moved.valid(), "the energy hatch moved to another casing cell");
        assertEquals(1, moved.groupCount("fe"));
        assertNull(moved.port(to % l.w, to / l.w % l.d, to / (l.w * l.d)), "no default entry there");
        // no energy hatch at all, or three of them, is refused
        assertFalse(def.with(from, feBase).valid());
        MfgPlan three = def;
        int placed = 0;
        for (int i = 0; i < l.cells() && placed < 2; i++) {
            int x = i % l.w, y = i / l.w % l.d, z = i / (l.w * l.d);
            if (three.kind(x, y, z).hatchCapable()) { three = three.with(i, Kind.PORT_FE); placed++; }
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
                if (!plan.baseKind(x, y, z).hatchCapable()) continue;
                StringBuilder m = new StringBuilder();
                if (y == 0) m.append('n');
                if (y == l.d - 1) m.append('s');
                if (x == 0) m.append('e');
                if (x == l.w - 1) m.append('w');
                if (z == l.h - 1) m.append('u');
                if (m.length() == 0 && z == 0) m.append('d');
                assertTrue(m.length() > 0, l.id + " cell " + x + y + z + " has an outside face");
                int mask = l.exteriorMask(x, y, z);
                assertEquals(m.toString().chars().map(c -> switch (c) { case 'n' -> 1; case 's' -> 2; case 'e' -> 4; case 'w' -> 8; case 'u' -> 16; default -> 32; }).sum(), mask, l.id + ": block state mask");
                for (Kind k : Kind.values()) if (k.isPort())
                    assertNotNull(MfgPlanTest.class.getResource("/assets/mcautomation/models/block/mb/hatch_" + k.id + "_" + m + ".json"), l.id + " " + k.id + " " + m);
            }
        }
    }

    /** The approved Modern Industrialization style layouts (dist/previews/nlx_mfg_multiblock/mi_style_layout.md): size, then the count of each structure block. */
    private static final String[][] APPROVED = {
            // id, size, controller, counts (key=n ...), hatches (type:x,y,z ...)
            {"vmc", "5x4x5", "2,0,1", "plated=26 frame=12 stain=12 pipe=6 gear=3 filt=2 vent=2 bed=6 glass=14", "item_in:0,0,0 item_out:4,0,0 fluid:4,1,0 fe:4,2,0 net:4,1,1"},
            {"turning", "5x4x4", "2,0,1", "plated=25 frame=10 stain=12 heat=1 pipe=4 gear=1 vent=2 bed=4 glass=9", "item_in:0,0,0 item_out:4,0,0 fluid:4,1,0 fe:4,2,0 net:4,1,1"},
            {"laser", "5x5x4", "2,0,1", "plated=21 frame=12 stain=15 gear=1 filt=5 vent=2 bed=9 coill=6 glass=13", "item_in:1,0,0 item_out:3,0,0 fluid_in:4,1,0 fluid:4,3,0 fe:4,1,1 net:4,1,3"},
            {"fdm", "5x5x5", "2,0,1", "plated=36 frame=17 stain=14 heat=3 vent=1 bed=2 plinth=1 arm=1 glass=23", "item_out:0,0,0 item_in:4,4,1 fe:4,1,0 net:4,0,0"},
            {"sls", "5x4x5", "2,0,1", "plated=24 frame=14 stain=11 heat=4 vent=2 bed=6 coilh=10 glass=11", "item_out:0,0,0 item_in:0,1,4 fluid_in:4,1,0 fe:4,2,0 net:4,3,2"},
            {"brake", "5x4x4", "2,0,1", "plated=23 frame=10 stain=13 pipe=6 vent=1 bed=6 glass=9", "item_in:0,0,0 item_out:4,0,0 fluid:4,1,0 fe:4,2,0 net:4,1,1"},
            {"wire", "5x4x4", "2,0,1", "plated=25 frame=10 stain=12 pipe=4 gear=2 vent=2 bed=1 coilc=6 glass=9", "item_in:0,0,0 item_out:4,0,0 fluid_in:4,1,0 fe:4,2,0 net:4,1,1"},
            {"inject", "5x4x4", "2,0,1", "plated=25 frame=11 stain=12 heat=3 pipe=4 gear=1 vent=1 bed=4 coilh=2 glass=9", "item_out:0,0,0 item_in:1,1,3 fluid:4,1,0 fe:4,2,0 net:4,1,1"},
    };

    @Test
    void layoutsAreTheApprovedModernIndustrializationStyleDesign() {
        for (String[] a : APPROVED) {
            MbLayout l = MbLayout.BY_ID.get(a[0]);
            assertNotNull(l, a[0]);
            assertEquals(a[1], l.w + "x" + l.d + "x" + l.h, a[0]);
            assertEquals(a[2], l.cx + "," + l.cy + "," + l.cz, a[0] + " controller in the middle of the front face");
            assertFalse(l.legacy, a[0]);
            // structure counts of the preview count the cells a hatch replaces as casing: add the hatches back to their base kind
            java.util.Map<String, Integer> want = new java.util.LinkedHashMap<>();
            for (String kv : a[3].split(" ")) want.put(kv.split("=")[0], Integer.parseInt(kv.split("=")[1]));
            java.util.Map<String, Integer> got = new java.util.LinkedHashMap<>();
            MfgPlan plan = MfgPlan.of(a[0]);
            for (int i = 0; i < l.cells(); i++) {
                Kind k = MfgPlan.base(l, i);
                if (k == Kind.AIR || i == l.cellIndex(l.cx, l.cy, l.cz)) continue;
                MbLayout.Port p = l.portOfCell(i);
                if (p != null) continue; // hatch cells are listed separately
                got.merge(k.id, 1, Integer::sum);
            }
            assertEquals(want, got, a[0] + " structure blocks");
            java.util.List<String> hs = new java.util.ArrayList<>();
            for (MbLayout.Port p : l.ports) hs.add(MbLayout.hatchType(p) + ":" + p.x() + "," + p.y() + "," + p.z());
            assertEquals(java.util.Arrays.asList(a[4].split(" ")).stream().sorted().toList(), hs.stream().sorted().toList(), a[0] + " hatch positions");
            assertTrue(plan.valid(), a[0]);
        }
    }

    @Test
    void theOldLayoutOfEveryMachineIsKept() {
        String[] sizes = {"3x2x3", "3x2x2", "3x3x2", "3x2x2", "3x2x2", "3x2x2", "3x2x2", "3x2x2"};
        int i = 0;
        for (String id : MbLayout.ORDER) {
            MbLayout o = MbLayout.LEGACY.get(id), n = MbLayout.BY_ID.get(id);
            assertNotNull(o, id);
            assertTrue(o.legacy && !n.legacy, id);
            assertSame(o, n.legacyShape, id);
            assertEquals(sizes[i++], o.w + "x" + o.d + "x" + o.h, id);
            assertEquals(MbLayout.ORDER.indexOf(id) + 1, o.machineIndex(), id + ": block state of the old shape");
            assertEquals(MbLayout.NEW_FORMED, n.machineIndex(), id + ": block state of the new shape");
            assertSame(o, MbLayout.ofMachineIndex(o.machineIndex()));
            assertNull(MbLayout.ofMachineIndex(n.machineIndex()));
            assertEquals("c", String.valueOf(o.cellChar(0)), id + ": the old shape is made of machine casing");
        }
    }

    @Test
    void everyStructureBlockHasItsAssetsRecipeAndNames() throws Exception {
        try (var in = MfgPlanTest.class.getResourceAsStream("/data/mcautomation/mfg/layouts.json")) {
            JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (var e : root.getAsJsonObject("palette").entrySet()) {
                Kind k = Kind.ofCode(e.getKey().charAt(0));
                assertNotNull(k, "palette char " + e.getKey());
                assertEquals(e.getValue().getAsString(), k.id, "palette " + e.getKey());
            }
        }
        assertEquals(15, Mfg.STRUCT_KEYS.size());
        for (String key : Mfg.STRUCT_KEYS) {
            Kind k = Kind.valueOf(key.toUpperCase(java.util.Locale.ROOT));
            assertTrue(k.isStruct(), key);
            String id = Mfg.structBlockId(key);
            for (String path : new String[]{"/assets/mcautomation/blockstates/" + id + ".json", "/assets/mcautomation/models/item/" + id + ".json",
                    "/assets/mcautomation/models/block/mb/mi_" + key + ".json", "/data/mcautomation/recipe/" + id + ".json", "/data/mcautomation/loot_table/blocks/" + id + ".json"})
                assertNotNull(MfgPlanTest.class.getResource(path), path);
            for (String lang : new String[]{"en_us", "fr_fr"}) {
                try (var in = MfgPlanTest.class.getResourceAsStream("/assets/mcautomation/lang/" + lang + ".json")) {
                    JsonObject o = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                    assertTrue(o.has("block.mcautomation." + id), lang + " " + id);
                    assertTrue(o.has("tip.mcautomation." + id + ".what"), lang + " " + id);
                    assertTrue(o.has("gui.mcautomation.plan.kind." + key), lang + " " + key);
                }
            }
        }
        for (String m : MbLayout.ORDER) {
            String pic = m;
            for (String path : new String[]{"/assets/mcautomation/textures/block/mfg/mb/mi_ctl_" + pic + ".png", "/assets/mcautomation/textures/block/mfg/mb/mi_ctl_" + pic + "_on.png",
                    "/assets/mcautomation/models/block/mb/mi_" + m + "_controller.json", "/assets/mcautomation/models/block/mb/mi_" + m + "_controller_on.json"})
                assertNotNull(MfgPlanTest.class.getResource(path), path);
        }
    }
}
