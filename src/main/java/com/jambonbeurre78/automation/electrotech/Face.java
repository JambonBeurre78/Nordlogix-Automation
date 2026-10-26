package com.jambonbeurre78.automation.electrotech;

import net.minecraft.core.Direction;

/** The six outer faces of a cabinet, in its own frame (they turn with the block): what the front is, is where the door is. */
public enum Face {
    FRONT, BACK, LEFT, RIGHT, TOP, BOTTOM;

    /** The world direction of the face of a cabinet whose front faces `facing`. */
    public Direction global(Direction facing) {
        Direction right = Geometry.right(facing);
        return switch (this) {
            case FRONT -> facing;
            case BACK -> facing.getOpposite();
            case LEFT -> right.getOpposite();
            case RIGHT -> right;
            case TOP -> Direction.UP;
            case BOTTOM -> Direction.DOWN;
        };
    }

    public static Face of(Direction facing, Direction world) {
        for (Face f : values()) if (f.global(facing) == world) return f;
        return FRONT;
    }

    /** Whether the face of the part (dx, dy) of a cabinet of this kind is on the outside of the whole cabinet. */
    public boolean outer(CabinetKind k, int dx, int dy) {
        return switch (this) {
            case LEFT -> dx == 0;
            case RIGHT -> dx == k.bw - 1;
            case BOTTOM -> dy == 0;
            case TOP -> dy == k.bh - 1;
            default -> true;
        };
    }
}
