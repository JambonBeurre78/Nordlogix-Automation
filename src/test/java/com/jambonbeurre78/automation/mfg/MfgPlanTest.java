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
                    assertEquals(Kind.ofPort(p.type()), k, l.id);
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
}
