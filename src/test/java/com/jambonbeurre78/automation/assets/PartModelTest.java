package com.jambonbeurre78.automation.assets;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

/** The digital input / output and stock reader parts share the network adapter's (import bus) geometry and keep their own front plate. */
class PartModelTest {
    private static JsonObject load(String name) throws Exception {
        try (var in = PartModelTest.class.getResourceAsStream("/assets/mcautomation/models/block/part/" + name + "_0_0.json");
             var r = new java.io.InputStreamReader(in)) {
            return JsonParser.parseReader(r).getAsJsonObject();
        }
    }

    @Test
    void partsUseTheAdapterGeometryWithTheirOwnFront() throws Exception {
        JsonArray base = load("adapter").getAsJsonArray("elements");
        for (String n : new String[] {"input", "output", "stock"}) {
            JsonObject m = load(n);
            JsonArray els = m.getAsJsonArray("elements");
            assertEquals(base.size(), els.size(), n);
            for (int i = 0; i < base.size(); i++) {
                assertEquals(base.get(i).getAsJsonObject().get("from"), els.get(i).getAsJsonObject().get("from"), n + " element " + i);
                assertEquals(base.get(i).getAsJsonObject().get("to"), els.get(i).getAsJsonObject().get("to"), n + " element " + i);
            }
            assertEquals("mcautomation:part/" + n, m.getAsJsonObject("textures").get("front").getAsString());
            assertEquals("mcautomation:part/import_bus_sides", m.getAsJsonObject("textures").get("sides").getAsString());
        }
    }
}
