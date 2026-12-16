package com.jambonbeurre78.automation.api;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.jambonbeurre78.automation.mfg.MachineKind;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** docs/API.md stays true: its JSON example has the schema fields and a real machine id, the craft state codes are the documented ones. */
class ApiDocTest {
    private static String doc() throws Exception {
        Path dir = Path.of(System.getProperty("user.dir"));
        while (dir != null && !Files.exists(dir.resolve("docs/API.md"))) dir = dir.getParent();
        assertNotNull(dir, "docs/API.md not found");
        return Files.readString(dir.resolve("docs/API.md"));
    }

    @Test
    void documentedRecipeJsonHasTheSchema() throws Exception {
        String doc = doc();
        int a = doc.indexOf("```json") + 7, b = doc.indexOf("```", a);
        JsonObject o = JsonParser.parseString(doc.substring(a, b)).getAsJsonObject();
        assertEquals("mcautomation:machining", o.get("type").getAsString());
        for (String k : Set.of("machine", "program", "inputs", "result", "ticks")) assertTrue(o.has(k), "missing " + k);
        assertNotNull(MachineKind.byId(o.get("machine").getAsString()));
        int n = o.getAsJsonArray("inputs").size();
        assertTrue(n >= 1 && n <= 2);
        assertTrue(o.getAsJsonObject("result").has("id") && o.getAsJsonObject("result").has("count"));
    }

    @Test
    void everyMachineKindIsDocumented() throws Exception {
        String doc = doc();
        for (MachineKind k : MachineKind.values()) assertTrue(doc.contains(k.id()), k.id());
    }

    @Test
    void craftStateCodesFitThreeBits() {
        int i = 0;
        for (CraftState s : CraftState.values()) assertEquals(i++, s.code);
        assertTrue(i <= 8);
    }
}
