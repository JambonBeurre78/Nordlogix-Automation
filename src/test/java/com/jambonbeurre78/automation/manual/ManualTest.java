package com.jambonbeurre78.automation.manual;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.jambonbeurre78.automation.iec.IoBridge;
import com.jambonbeurre78.automation.iec.StProgram;
import com.jambonbeurre78.automation.iec.Type;
import com.jambonbeurre78.automation.mfg.MbLayout;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** The Nordlogix manual: every machine has a chapter in en and fr, every key exists, every example program compiles and scans. */
class ManualTest {
    private static JsonObject lang(String name) throws IOException {
        try (var in = ManualTest.class.getResourceAsStream("/assets/mcautomation/lang/" + name + ".json")) {
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test
    void everyMachineHasAChapter() {
        Set<String> ids = new HashSet<>();
        for (var c : Manual.CHAPTERS) assertTrue(ids.add(c.id()), "duplicate chapter " + c.id());
        for (String m : MbLayout.ORDER) {
            assertTrue(ids.contains(m), "no manual chapter for machine " + m);
            assertTrue(Manual.CHAPTERS.stream().filter(c -> c.id().equals(m)).findFirst().get().example(), "no example program for " + m);
        }
        for (String f : new String[]{"intro", "plan", "keys", "use", "net", "ae2", "tending", "motors", "robots", "sensors", "redwell", "plc"})
            assertTrue(ids.contains(f), "no chapter " + f);
    }

    @Test
    void everyChapterHasTextInBothLanguages() throws IOException {
        for (String l : new String[]{"en_us", "fr_fr"}) {
            var j = lang(l);
            for (var c : Manual.CHAPTERS) {
                for (String k : new String[]{c.titleKey(), c.bodyKey()}) {
                    assertTrue(j.has(k), l + " misses " + k);
                    assertFalse(j.get(k).getAsString().isBlank(), l + " empty " + k);
                }
            }
            for (String k : new String[]{"item.mcautomation.manual", "tip.mcautomation.manual.what", "tip.mcautomation.manual.power", "tip.mcautomation.manual.channels",
                    "gui.mcautomation.manual.title", "gui.mcautomation.manual.chapters", "gui.mcautomation.manual.prev", "gui.mcautomation.manual.next",
                    "gui.mcautomation.manual.example", "gui.mcautomation.manual.page"})
                assertTrue(j.has(k), l + " misses " + k);
        }
    }

    @Test
    void examplesCompileAndRun() {
        IoBridge io = new IoBridge() {
            final java.util.Map<String, Double> mem = new java.util.HashMap<>();

            Ref ref(String key, Type t) {
                return new Ref() {
                    public Type type() { return t; }
                    public double get() { return mem.getOrDefault(key, 0.0); }
                    public void set(double v) { mem.put(key, v); }
                };
            }

            @Override public Ref address(String a) {
                boolean word = a.length() > 1 && (a.charAt(1) == 'W');
                return ref("%" + a, word ? Type.INT : Type.BOOL);
            }

            @Override public Ref address(String a, Type want) {
                boolean word = a.length() > 1 && a.charAt(1) == 'W';
                return word && want != null && want.isReal() ? ref("%" + a, want) : address(a);
            }

            @Override public Ref tag(String n) {
                boolean bool = n.contains(".") && !n.endsWith("_R") || n.startsWith("HMI_") || n.startsWith("Lamp_") || n.startsWith("Rob_") || n.startsWith("Machine_")
                        || n.startsWith("Coolant_") || n.startsWith("I0_");
                return ref(n, bool ? Type.BOOL : Type.REAL);
            }
        };
        int n = 0;
        for (var c : Manual.CHAPTERS) {
            if (!c.example()) continue;
            String src = Manual.example(c.id());
            assertNotNull(src, "missing example file for " + c.id());
            StProgram p = StProgram.compile(src, io);
            assertTrue(p.ok(), () -> c.id() + ": " + p.errors());
            p.scan(50);
            p.scan(50);
            assertNull(p.fault(), () -> c.id() + " fault " + p.fault());
            n++;
        }
        assertTrue(n >= 12, "examples: " + n);
    }

    @Test
    void docsHaveEveryChapter() throws IOException {
        Path dir = Path.of(System.getProperty("user.dir"));
        while (dir != null && !Files.exists(dir.resolve("docs/TUTORIALS_MACHINES.md"))) dir = dir.getParent();
        assertNotNull(dir, "docs not found");
        String en = Files.readString(dir.resolve("docs/TUTORIALS_MACHINES.md"));
        String fr = Files.readString(dir.resolve("docs/TUTORIALS_MACHINES_fr.md"));
        var langEn = lang("en_us");
        var langFr = lang("fr_fr");
        for (var c : Manual.CHAPTERS) {
            assertTrue(en.contains("## " + langEn.get(c.titleKey()).getAsString()), "docs en: " + c.id());
            assertTrue(fr.contains("## " + langFr.get(c.titleKey()).getAsString()), "docs fr: " + c.id());
        }
    }
}
