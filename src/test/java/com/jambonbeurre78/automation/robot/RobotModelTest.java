package com.jambonbeurre78.automation.robot;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

/** The robot models: the reach is a property of the model, the RA-6 is unchanged. */
class RobotModelTest {
    private static final BlockPos BASE = new BlockPos(10, 64, 10);

    @Test
    void ra6KeepsItsReach() {
        for (int dx = -5; dx <= 5; dx++)
            for (int dz = -5; dz <= 5; dz++)
                for (int dy = -3; dy <= 5; dy++) {
                    BlockPos p = BASE.offset(dx, dy, dz);
                    boolean old = dx * dx + dz * dz <= 9 && dy >= -1 && dy <= 3 && !(dx == 0 && dz == 0 && dy <= 0);
                    assertEquals(old, RobotConfig.inReach(BASE, p), dx + "," + dy + "," + dz);
                    assertEquals(old, RobotModel.RA_6.inReach(BASE, p));
                }
    }

    @Test
    void ra12ReachesSixBlocksTwoDownFiveUp() {
        assertTrue(RobotModel.RA_12.inReach(BASE, BASE.offset(6, 0, 0)));
        assertTrue(RobotModel.RA_12.inReach(BASE, BASE.offset(4, 5, 4)));   // 5.66 blocks, 5 up
        assertTrue(RobotModel.RA_12.inReach(BASE, BASE.offset(0, -2, 3)));
        assertFalse(RobotModel.RA_12.inReach(BASE, BASE.offset(7, 0, 0)));
        assertFalse(RobotModel.RA_12.inReach(BASE, BASE.offset(5, 0, 4)));  // 6.4 blocks
        assertFalse(RobotModel.RA_12.inReach(BASE, BASE.offset(1, 6, 0)));
        assertFalse(RobotModel.RA_12.inReach(BASE, BASE.offset(1, -3, 0)));
        assertFalse(RobotModel.RA_12.inReach(BASE, BASE.below()), "not the column under the base");
        assertFalse(RobotModel.RA_12.inReach(BASE, BASE));
        assertFalse(RobotModel.RA_6.inReach(BASE, BASE.offset(6, 0, 0)));
    }

    @Test
    void ra12IsBiggerCostsMoreAndIsSlower() {
        assertEquals(2f, RobotModel.RA_12.scale);
        assertEquals(1f, RobotModel.RA_6.scale);
        assertEquals(3, RobotModel.RA_12.feFactor);
        assertEquals(20, RobotModel.RA_6.moveTicks(20));
        assertEquals(30, RobotModel.RA_12.moveTicks(20));
        assertEquals(RobotModel.RA_12, RobotModel.byOrdinal(1));
        assertEquals(RobotModel.RA_6, RobotModel.byOrdinal(99));
    }
}
