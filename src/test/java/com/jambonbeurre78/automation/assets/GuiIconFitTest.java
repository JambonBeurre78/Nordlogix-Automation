package com.jambonbeurre78.automation.assets;

import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/** Every item model must fit the 16x16 inventory slot (tools/check_gui_fit.py projects the display.gui transform). */
class GuiIconFitTest {
    @Test
    void everyInventoryIconFitsItsSlot() throws Exception {
        File script = new File("tools/check_gui_fit.py");
        Assumptions.assumeTrue(script.exists(), "run from the project root");
        Process p = null;
        for (String py : new String[] {"python3", "python"}) {
            try {
                p = new ProcessBuilder(py, script.getPath()).redirectErrorStream(true).start();
                break;
            } catch (java.io.IOException e) {
                // try the next interpreter
            }
        }
        Assumptions.assumeTrue(p != null, "no python interpreter");
        String out = new String(p.getInputStream().readAllBytes());
        assertTrue(p.waitFor(60, TimeUnit.SECONDS), "checker timed out");
        assertEquals(0, p.exitValue(), "inventory icons stick out of the slot:\n" + out);
    }
}
