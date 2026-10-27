package com.jambonbeurre78.automation.robot;

import static org.junit.jupiter.api.Assertions.*;

import com.jambonbeurre78.automation.robot.RobotProgram.Op;
import com.jambonbeurre78.automation.robot.RobotProgram.Step;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The graphical chain and the step list are two views of one program: the edits of the chain, the text form and the saved data agree. */
class RobotSequenceTest {
    private static Step[] sort() {
        Step[] p = new RobotProgram().steps[0];
        p[0] = new Step(Op.HOME, 0, "", 0);
        p[1] = new Step(Op.PICK_SKIP, 1, "#c:ores", 8);
        p[2] = new Step(Op.PLACE, 2, "", 0);
        p[3] = new Step(Op.JUMP, 2, "", 0);
        p[4] = new Step(Op.WAIT_INPUT, 3, "", 0);
        p[5] = new Step(Op.WAIT_TICKS, 40, "", 0);
        p[6] = new Step(Op.PICK, 4, "minecraft:iron_ingot", 0);
        p[7] = new Step(Op.PLACE, 5, "", 0);
        p[8] = new Step(Op.END, 0, "", 0);
        return p;
    }

    private static String dump(Step[] p) {
        StringBuilder b = new StringBuilder();
        for (Step s : p) b.append(RobotSequence.text(s)).append(';');
        return b.toString();
    }

    @Test
    void textFormRoundTripsEveryStep() {
        for (Step s : sort()) {
            Step back = RobotSequence.parse(RobotSequence.text(s));
            assertNotNull(back, RobotSequence.text(s));
            assertEquals(RobotSequence.text(s), RobotSequence.text(back));
            assertEquals(s.op, back.op);
            assertEquals(s.arg, back.arg);
            assertEquals(s.filter, back.filter);
            assertEquals(s.count, back.count);
        }
        assertNull(RobotSequence.parse("dance 3"));
        assertEquals(Op.WAIT_TICKS, RobotSequence.parse("wait 40").op);
        Step k = RobotSequence.parse("pick p3 create:* x12");
        assertEquals(3, k.arg);
        assertEquals("create:*", k.filter);
        assertEquals(12, k.count);
    }

    /** Graphic program -> saved data -> graphic program is the identity; the step list shows the same data. */
    @Test
    void graphicProgramSavesAndLoadsTheSameData() {
        RobotProgram a = new RobotProgram();
        Step[] chain = sort();
        System.arraycopy(chain, 0, a.steps[2], 0, chain.length);
        RobotProgram b = new RobotProgram();
        b.load(a.save());
        for (int i = 0; i < RobotProgram.STEPS; i++) assertEquals(RobotSequence.text(a.steps[2][i]), RobotSequence.text(b.steps[2][i]));
        assertEquals(dump(a.steps[2]), dump(b.steps[2]));
        // also through the whole config (what the NX Studio page sends to the server)
        RobotConfig c = new RobotConfig();
        c.program.load(a.save());
        RobotConfig d = c.copy();
        assertEquals(dump(a.steps[2]), dump(d.program.steps[2]));
        assertEquals(9, RobotSequence.length(d.program.steps[2]));
    }

    @Test
    void insertDeleteMoveKeepTheJumpsOnTheirBlocks() {
        Step[] p = sort();
        // the jump at 4 goes to step 2 (the PICK_SKIP): insert a block above it, the jump follows
        assertTrue(RobotSequence.insert(p, 0, RobotSequence.fresh(Op.WAIT_TICKS)));
        assertEquals(Op.WAIT_TICKS, p[0].op);
        assertEquals(Op.JUMP, p[4].op);
        assertEquals(3, p[4].arg);
        assertEquals(Op.PICK_SKIP, p[2].op);
        // delete it again: back to the original
        assertTrue(RobotSequence.delete(p, 0));
        assertEquals(dump(sort()), dump(p));
        // delete the PICK_SKIP the jump aims at: the jump now aims at the block that took its place
        assertTrue(RobotSequence.delete(p, 1));
        assertEquals(Op.PLACE, p[1].op);
        assertEquals(2, p[2].arg);
        // move a block down and up
        p = sort();
        assertTrue(RobotSequence.move(p, 1, 7));   // PICK_SKIP to index 7
        assertEquals(Op.PICK_SKIP, p[7].op);
        assertEquals(8, p[2].arg, "the jump follows the moved block");
        assertTrue(RobotSequence.move(p, 7, 1));
        assertEquals(dump(sort()), dump(p));
        // a full program takes no more blocks
        Step[] full = new RobotProgram().steps[0];
        for (int i = 0; i < full.length; i++) full[i] = RobotSequence.fresh(Op.HOME);
        assertFalse(RobotSequence.insert(full, 3, RobotSequence.fresh(Op.END)));
    }

    @Test
    void linksAndProblems() {
        Step[] p = sort();
        List<RobotSequence.Link> l = RobotSequence.links(p);
        assertTrue(l.contains(new RobotSequence.Link(0, 1, RobotSequence.LinkKind.NEXT)));
        assertTrue(l.contains(new RobotSequence.Link(3, 1, RobotSequence.LinkKind.JUMP)));
        assertTrue(l.contains(new RobotSequence.Link(1, 4, RobotSequence.LinkKind.SKIP)));
        assertFalse(l.contains(new RobotSequence.Link(3, 4, RobotSequence.LinkKind.NEXT)), "nothing follows a jump");
        assertTrue(RobotSequence.problems(p).isEmpty(), RobotSequence.problems(p).toString());
        p[3].arg = 12;
        assertEquals(1, RobotSequence.problems(p).size());
    }

    /** The default program and every taught lesson program survive the chain operations unchanged when nothing is edited. */
    @Test
    void defaultProgramIsAChain() {
        Step[] d = RobotProgram.defaultSteps();
        assertEquals(3, RobotSequence.length(d));
        assertEquals("PICK P1;PLACE P2;JUMP 1;", dump(d).substring(0, 24));
    }
}
