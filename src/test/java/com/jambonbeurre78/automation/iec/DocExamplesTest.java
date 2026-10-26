package com.jambonbeurre78.automation.iec;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** The examples of docs/ST_LANGUAGE.md compile and run a scan without a fault. */
class DocExamplesTest {
    @Test
    void everyExampleCompilesAndRuns() throws Exception {
        Path dir = Path.of(System.getProperty("user.dir"));
        while (dir != null && !Files.exists(dir.resolve("docs/ST_LANGUAGE.md"))) dir = dir.getParent();
        assertNotNull(dir, "docs/ST_LANGUAGE.md not found from " + DocExamplesTest.class.getProtectionDomain().getCodeSource().getLocation() + " cwd " + System.getProperty("user.dir"));
        String doc = Files.readString(dir.resolve("docs/ST_LANGUAGE.md"));
        Matcher m = Pattern.compile("```iecst\\n(.*?)```", Pattern.DOTALL).matcher(doc);
        int n = 0;
        while (m.find()) {
            n++;
            // the examples read %I0.0 etc: a bridge with bits
            IoBridge io = new IoBridge() {
                @Override public Ref address(String a) {
                    return new Ref() {
                        public Type type() { return Type.BOOL; }
                        public double get() { return 0; }
                    };
                }
            };
            StProgram p = StProgram.compile(m.group(1), io);
            assertTrue(p.ok(), () -> "example " + p.source + "\n" + p.errors());
            p.scan(50);
            p.scan(50);
            assertNull(p.fault(), () -> "fault in example: " + p.fault());
        }
        assertTrue(n >= 5, "examples found: " + n);
    }
}
