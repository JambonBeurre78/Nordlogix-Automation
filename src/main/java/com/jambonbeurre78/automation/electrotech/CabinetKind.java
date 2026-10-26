package com.jambonbeurre78.automation.electrotech;

/**
 * The sizes of wiring cabinet. A cabinet fills bw x bh blocks (its back against the back of the blocks, depth px deep); its
 * mounting plate is a grid of `cells` (2 px wide) by `levels` (6 px high) starting at (uBase, vBase) px from the lower left of
 * the front. Frame: u to the right seen from the front, v up, depth into the cabinet from the front plane.
 */
public enum CabinetKind {
    WALL_BOX("wall_box", 1, 1, 8, 2, 6, 2, 2, false),
    WALL_CABINET("wall_cabinet", 1, 1, 8, 1, 7, 2, 2, true),
    FLOOR_CABINET("floor_cabinet", 1, 2, 16, 1, 7, 4, 4, false),
    DOUBLE_CABINET("double_cabinet", 2, 2, 16, 1, 15, 4, 4, false);

    public final String id;
    public final int bw, bh, depth, uBase, cells, vBase, levels;
    /** The door has a window: the devices show from outside. */
    public final boolean window;
    /** Depth of the mounting plate surface, and how far the devices stand out of it. */
    public static final int DEVICE_DEPTH = 5;

    CabinetKind(String id, int bw, int bh, int depth, int uBase, int cells, int vBase, int levels, boolean window) {
        this.id = id;
        this.bw = bw;
        this.bh = bh;
        this.depth = depth;
        this.uBase = uBase;
        this.cells = cells;
        this.vBase = vBase;
        this.levels = levels;
        this.window = window;
    }

    public int plateDepth() { return depth - 2; }

    /** Depth of the front of the devices (where the terminals are). */
    public int terminalDepth() { return plateDepth() - DEVICE_DEPTH; }

    /** u (px) of the left edge of a cell, v (px) of the bottom of a level. */
    public float cellU(int cx) { return uBase + 2f * cx; }

    public float levelV(int level) { return vBase + 6f * level; }

    public static CabinetKind byId(String id) {
        for (CabinetKind k : values()) if (k.id.equals(id)) return k;
        return null;
    }
}
