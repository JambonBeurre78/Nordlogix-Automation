package com.jambonbeurre78.automation.lang;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.jambonbeurre78.automation.iec.StError;
import com.jambonbeurre78.automation.iec.StMsgs;
import com.jambonbeurre78.automation.iec.StProgram;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The lang files stay in step: same keys, same %s arguments, and the ST error table is the English file. */
class LangTest {
    private static JsonObject lang(String name) throws IOException {
        try (var in = LangTest.class.getResourceAsStream("/assets/mcautomation/lang/" + name + ".json")) {
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static final Pattern ARG = Pattern.compile("%(?:\\d+\\$)?s");

    private static int args(String s) {
        Matcher m = ARG.matcher(s);
        int n = 0;
        while (m.find()) n++;
        return n;
    }

    @Test
    void bothLanguagesHaveTheSameKeys() throws IOException {
        var en = lang("en_us");
        var fr = lang("fr_fr");
        var onlyEn = new TreeSet<>(en.keySet());
        onlyEn.removeAll(fr.keySet());
        var onlyFr = new TreeSet<>(fr.keySet());
        onlyFr.removeAll(en.keySet());
        assertTrue(onlyEn.isEmpty(), "missing from fr_fr: " + onlyEn);
        assertTrue(onlyFr.isEmpty(), "missing from en_us: " + onlyFr);
    }

    @Test
    void translationsTakeTheSameArguments() throws IOException {
        var en = lang("en_us");
        var fr = lang("fr_fr");
        for (String k : en.keySet())
            assertEquals(args(en.get(k).getAsString()), args(fr.get(k).getAsString()), "arguments of " + k);
    }

    @Test
    void stMessagesAreTheEnglishFile() throws IOException {
        var en = lang("en_us");
        for (var e : StMsgs.EN.entrySet()) {
            String k = "st.mcautomation." + e.getKey();
            assertTrue(en.has(k), "en_us lacks " + k);
            assertEquals(e.getValue(), en.get(k).getAsString(), k);
        }
    }

    @Test
    void errorsCarryTheirKeyAndEnglishText() {
        String[] bad = {
                "x := ;", "VAR a : FOO; END_VAR", "a := 1;", "VAR a : INT; END_VAR a := 1.5;", "VAR a : BOOL; END_VAR a := 3;",
                "IF 1 THEN END_IF;", "VAR a : INT; END_VAR a = 3;", "VAR a : INT; a : INT; END_VAR", "VAR t : TON; END_VAR t(FOO := 1);",
                "VAR a : INT; END_VAR a := ABS();", "\"nope\" := 1;", "VAR a : INT; END_VAR a := 16#ZZ;", "VAR a : INT; END_VAR a := T#5q;"};
        int seen = 0;
        for (String src : bad) {
            var p = StProgram.compile(src, com.jambonbeurre78.automation.iec.IoBridge.NONE);
            for (StError e : p.errors()) {
                seen++;
                assertTrue(StMsgs.EN.containsKey(e.key), "no English text for key " + e.key + " (" + src + ")");
                assertNotEquals(e.key, e.getMessage());
                assertFalse(e.getMessage().contains("%s"), e.getMessage());
            }
        }
        assertTrue(seen >= 8, "only " + seen + " errors seen");
    }

    @Test
    void nestedHintIsFormatted() {
        assertEquals("cannot put a REAL into a INT (use REAL_TO_INT)",
                StMsgs.format("mismatch", "REAL", "INT", new StError.Msg("hint_real_int")));
        assertEquals("expected an address like %I0.0 after AT", StMsgs.format("expected_addr"));
    }
}
