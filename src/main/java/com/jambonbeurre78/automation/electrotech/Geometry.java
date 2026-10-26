package com.jambonbeurre78.automation.electrotech;

import com.jambonbeurre78.automation.electrotech.core.Comp;
import com.jambonbeurre78.automation.electrotech.core.ComponentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;

/** Where things are in a cabinet, in the world and on the plate: the same maths for the renderer and for the clicks. */
public final class Geometry {
    private Geometry() {}

    /** Horizontal direction to the right of the cabinet seen from its front (the front faces `facing`). */
    public static Direction right(Direction facing) {
        return facing.getOpposite().getClockWise();
    }

    /** Lower left corner of the front plane of the cabinet whose origin (lower left) block is `origin`. */
    public static Vec3 frontCorner(BlockPos origin, Direction facing, CabinetKind kind) {
        Vec3 c = Vec3.atCenterOf(origin).add(0, -0.5, 0);
        Direction r = right(facing);
        return c.add(facing.getStepX() * (kind.depth / 16.0 - 0.5), 0, facing.getStepZ() * (kind.depth / 16.0 - 0.5))
                .add(-r.getStepX() * 0.5, 0, -r.getStepZ() * 0.5);
    }

    /** The world position of the point (u, v) px at `depth` px behind the front plane. */
    public static Vec3 point(BlockPos origin, Direction facing, CabinetKind kind, double u, double v, double depth) {
        Vec3 p = frontCorner(origin, facing, kind);
        Direction r = right(facing);
        return p.add(r.getStepX() * u / 16.0 - facing.getStepX() * depth / 16.0, v / 16.0, r.getStepZ() * u / 16.0 - facing.getStepZ() * depth / 16.0);
    }

    /** The world position of a terminal of a device. */
    public static Vec3 terminal(BlockPos origin, Direction facing, CabinetKind kind, Comp c, int term) {
        ComponentType.Term t = c.type.terms[term];
        return point(origin, facing, kind, kind.cellU(c.cx) + t.u(), kind.levelV(c.level) + t.v(), kind.terminalDepth());
    }

    /**
     * Where the line of sight meets the plane `depth` px behind the front plane, as (u, v) px, or null when it does not go
     * that way. This is how a click is turned into a place on the plate, whatever block of the cabinet was hit.
     */
    @Nullable
    public static double[] pick(BlockPos origin, Direction facing, CabinetKind kind, Vec3 eye, Vec3 look, double depth) {
        Vec3 p = frontCorner(origin, facing, kind).subtract(eye);   // from the eye to the corner
        Direction r = right(facing);
        double ex = -(p.x * r.getStepX() + p.z * r.getStepZ()) * 16, ey = -p.y * 16, ez = -(p.x * facing.getStepX() + p.z * facing.getStepZ()) * 16;
        double dx = look.x * r.getStepX() + look.z * r.getStepZ(), dy = look.y, dz = look.x * facing.getStepX() + look.z * facing.getStepZ();
        if (dz >= -1e-6) return null;
        double t = (-depth - ez) / dz;
        if (t < 0) return null;
        return new double[]{ex + t * dx, ey + t * dy};
    }

    /** The cell (cx, level) under a point of the plate, or null outside the grid. */
    @Nullable
    public static int[] cellAt(CabinetKind kind, double u, double v) {
        int cx = (int) Math.floor((u - kind.uBase) / 2.0), lv = (int) Math.floor((v - kind.vBase) / 6.0);
        if (cx < 0 || cx >= kind.cells || lv < 0 || lv >= kind.levels) return null;
        return new int[]{cx, lv};
    }

    /** The device whose body covers the cell, or null. */
    @Nullable
    public static Comp compAt(List<Comp> comps, int cx, int level) {
        for (Comp c : comps) if (c.overlaps(cx, level, 1, 1)) return c;
        return null;
    }

    /** The terminal nearest to (u, v) within `reach` px, as {comp index in list, terminal}, or null. */
    @Nullable
    public static int[] terminalAt(CabinetKind kind, List<Comp> comps, double u, double v, double reach) {
        double best = reach * reach;
        int[] out = null;
        for (int i = 0; i < comps.size(); i++) {
            Comp c = comps.get(i);
            for (int k = 0; k < c.type.terms.length; k++) {
                ComponentType.Term t = c.type.terms[k];
                double du = kind.cellU(c.cx) + t.u() - u, dv = kind.levelV(c.level) + t.v() - v, d = du * du + dv * dv;
                if (d <= best) {
                    best = d;
                    out = new int[]{i, k};
                }
            }
        }
        return out;
    }
}
