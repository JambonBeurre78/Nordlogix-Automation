package com.jambonbeurre78.automation.robot;

import net.minecraft.core.BlockPos;

/**
 * The robot models: everything that differs between the sizes is here (reach, size of the arm, cost and speed of a move), so the checks of the
 * reach, the renderer (inverse kinematics), the pendant, NX Studio and Jade all read it from one place.
 */
public enum RobotModel {
    /** RA-6: the medium robot, 3 blocks around the base, 1 below to 3 above. */
    RA_6("ra_6", "RA-6", 3, 1, 3, 1f, 1, 1f),
    /** RA-12: the large robot, 6 blocks around the base, 2 below to 5 above; the arm is the medium one scaled by 2, 3 times the FE per move, 1.5 times slower. */
    RA_12("ra_12", "RA-12", 6, 2, 5, 2f, 3, 1.5f, Family.INDUSTRIAL, 0.7f, 10),
    /** RA-3: the compact industrial arm, 2 blocks around the base, 1 below to 2 above, quick and cheap. Appended after the RA-12: the ordinal is sent to clients. */
    RA_3("ra_3", "RA-3", 2, 1, 2, 0.67f, 1, 0.8f, Family.INDUSTRIAL, 1.2f, 6),
    /** CX-3 and CX-6: collaborative arms (slimmer, round joint rings, no rear motor housing), slower and gentler than the industrial ones. */
    CX_3("cx_3", "CX-3", 2, 1, 2, 0.67f, 1, 1.3f, Family.COBOT, 0.95f, 6),
    CX_6("cx_6", "CX-6", 3, 1, 3, 1f, 1, 1.3f, Family.COBOT, 0.8f, 6),
    /** GA-8: the general purpose arm, 4 blocks around the base, 1 below to 4 above. */
    GA_8("ga_8", "GA-8", 4, 1, 4, 1.33f, 2, 1.2f, Family.GENERIC, 0.85f, 8);

    /** The three looks (palette of the swatch texture and a few shape differences): industrial = white with yellow, cobot = white with blue, generic = blue-grey with white. */
    public enum Family {
        INDUSTRIAL("robot"), COBOT("robot_cobot"), GENERIC("robot_generic");
        public final String texture;

        Family(String texture) { this.texture = texture; }
    }

    public final String id, label;
    /** Horizontal reach (blocks, centre to centre), and how far below / above the base block a point may be. */
    public final int reach, below, above;
    /** Size of the arm model compared with the medium robot. */
    public final float scale;
    /** FE per move (times the server config robotMoveFe) and the factor on the ticks of a move. */
    public final int feFactor;
    public final float slow;
    public final Family family;
    /** Width of the arm parts compared with their length (RA-12: slimmer than a plain x2), and the top of the fixed base block model in 1/16 block. */
    public final float thick;
    public final int baseTop;

    RobotModel(String id, String label, int reach, int below, int above, float scale, int feFactor, float slow) {
        this(id, label, reach, below, above, scale, feFactor, slow, Family.INDUSTRIAL, 1f, 8);
    }

    RobotModel(String id, String label, int reach, int below, int above, float scale, int feFactor, float slow, Family family, float thick, int baseTop) {
        this.id = id;
        this.label = label;
        this.reach = reach;
        this.below = below;
        this.above = above;
        this.scale = scale;
        this.feFactor = feFactor;
        this.slow = slow;
        this.family = family;
        this.thick = thick;
        this.baseTop = baseTop;
    }

    public static RobotModel byOrdinal(int i) {
        return i >= 0 && i < values().length ? values()[i] : RA_6;
    }

    /** Within the reach of a base block: not the base itself, nor the column under it. */
    public boolean inReach(BlockPos base, BlockPos p) {
        int dx = p.getX() - base.getX(), dz = p.getZ() - base.getZ(), dy = p.getY() - base.getY();
        return dx * dx + dz * dz <= reach * reach && dy >= -below && dy <= above && !(dx == 0 && dz == 0 && dy <= 0);
    }

    /** The ticks of a move for this model (the configured ticks, slower for a big arm). */
    public int moveTicks(int configured) {
        return Math.max(4, Math.round(configured * slow));
    }
}
