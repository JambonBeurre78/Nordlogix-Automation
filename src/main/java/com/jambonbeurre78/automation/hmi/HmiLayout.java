package com.jambonbeurre78.automation.hmi;

import com.jambonbeurre78.automation.Automation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/**
 * Panels side by side on one wall (same facing, a full rectangle) make one big screen, like ComputerCraft monitors. The
 * top-left panel seen from the front is the master: it holds the screens, runs the panel and draws the whole face.
 * Computed from the block states only, so the client and the server agree without any sync.
 */
public record HmiLayout(BlockPos master, Direction facing, int cols, int rows) {
    public static final int MAX_COLS = 8, MAX_ROWS = 6;
    /** Screen pixels per block. */
    public static final int CELL = 64;
    /** Bezel around the whole screen, in blocks. */
    public static final float BEZEL = 1 / 16f;

    /** The viewer's right when looking at a panel facing f. */
    public static Direction right(Direction f) {
        return f.getCounterClockWise();
    }

    private static boolean same(BlockGetter level, BlockPos p, Direction f) {
        BlockState s = level.getBlockState(p);
        return s.is(Automation.HMI_PANEL.get()) && s.getValue(HmiPanelBlock.FACING) == f;
    }

    public static HmiLayout of(BlockGetter level, BlockPos pos) {
        BlockState s = level.getBlockState(pos);
        if (!s.is(Automation.HMI_PANEL.get())) return new HmiLayout(pos, Direction.NORTH, 1, 1);
        Direction f = s.getValue(HmiPanelBlock.FACING), r = right(f);
        // top-left: as far left, then as far up as panels go
        BlockPos t = pos;
        for (int i = 0; i < MAX_COLS && same(level, t.relative(r.getOpposite()), f); i++) t = t.relative(r.getOpposite());
        for (int i = 0; i < MAX_ROWS && same(level, t.above(), f); i++) t = t.above();
        int cols = 1, rows = 1;
        while (cols < MAX_COLS && same(level, t.relative(r, cols), f)) cols++;
        while (rows < MAX_ROWS && same(level, t.below(rows), f)) rows++;
        // a hole or a ragged edge: every panel stays on its own
        for (int c = 0; c < cols; c++)
            for (int y = 0; y < rows; y++)
                if (!same(level, t.relative(r, c).below(y), f)) return new HmiLayout(pos, f, 1, 1);
        // the panel must be inside the rectangle (the walk can leave it on a bigger ragged wall)
        int dc = (int) Math.round(Vec3.atLowerCornerOf(pos.subtract(t)).dot(Vec3.atLowerCornerOf(r.getNormal())));
        int dy = t.getY() - pos.getY();
        if (dc < 0 || dc >= cols || dy < 0 || dy >= rows) return new HmiLayout(pos, f, 1, 1);
        return new HmiLayout(t, f, cols, rows);
    }

    public int width() { return cols * CELL; }

    public int height() { return rows * CELL; }

    public boolean isMaster(BlockPos p) { return master.equals(p); }

    public Iterable<BlockPos> members() {
        java.util.List<BlockPos> out = new java.util.ArrayList<>();
        Direction r = right(facing);
        for (int c = 0; c < cols; c++) for (int y = 0; y < rows; y++) out.add(master.relative(r, c).below(y));
        return out;
    }

    /** Pixels per block along x and y (the bezel eats a little). */
    public float kx() { return (cols - 2 * BEZEL) / width(); }

    public float ky() { return (rows - 2 * BEZEL) / height(); }

    /** Screen pixel under a point of the world on the face, or null when it is outside the screen. */
    @Nullable
    public float[] pixel(Vec3 hit) {
        Vec3 c = Vec3.atCenterOf(master);
        Vec3 r = Vec3.atLowerCornerOf(right(facing).getNormal());
        float u = (float) ((hit.subtract(c).dot(r) + 0.5 - BEZEL) / kx());
        float v = (float) ((c.y + 0.5 - BEZEL - hit.y) / ky());
        if (u < 0 || v < 0 || u >= width() || v >= height()) return null;
        return new float[]{u, v};
    }
}
