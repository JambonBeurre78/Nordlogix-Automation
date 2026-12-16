package com.jambonbeurre78.automation.net;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** /mca demo net_demo: every chat line and sign line exists in en and fr, and a sign line fits a sign. */
class NetDemoLangTest {
    private static JsonObject lang(String name) throws IOException {
        try (var in = NetDemoLangTest.class.getResourceAsStream("/assets/mcautomation/lang/" + name + ".json")) {
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test
    void textsExistAndFit() throws IOException {
        for (String l : new String[]{"en_us", "fr_fr"}) {
            var j = lang(l);
            String p = "demo.mcautomation.net_demo.";
            for (String k : new String[]{"desc", "title", "try"}) assertTrue(j.has(p + k), l + " misses " + k);
            for (int i = 1; i <= 6; i++) assertTrue(j.has(p + "step" + i), l + " misses step" + i);
            for (int s = 1; s <= 9; s++)
                for (int i = 0; i < 4; i++) {
                    String k = p + "s" + s + ".l" + i;
                    assertTrue(j.has(k), l + " misses " + k);
                    assertTrue(j.get(k).getAsString().length() <= 18, l + " " + k + " too long for a sign: " + j.get(k).getAsString());
                }
        }
    }
}
