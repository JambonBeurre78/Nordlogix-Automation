package com.jambonbeurre78.automation.robot;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import javax.annotation.Nullable;

/**
 * The parameters of a robot (its config page in NX Studio): name, device number on the network card, speed, who commands it,
 * the 8 taught points and the 4 programs.
 */
public final class RobotConfig {
    public static final int POINTS = 8, MAX_ADDRESS = 8, GROUND = 6;
    /** Control: the PLC when the network card reaches it, or only the keypad / pendant. */
    public static final int CTRL_AUTO = 0, CTRL_KEYPAD = 1;

    /**
     * A taught point: a block and the face its inventory is used from (a Direction's ordinal), or GROUND = pick up / drop at that cell.
     * The tool arrives perpendicular to that face (from above for the top face and the ground, from below for the bottom face, sideways
     * otherwise); {@code roll} turns the gripper about the tool axis, in degrees (0 = the default orientation of the face; old points have 0).
     */
    public record Point(BlockPos pos, int side, int roll) {
        public Point {
            roll = Math.floorMod(roll, 360);
        }

        public Point(BlockPos pos, int side) { this(pos, side, 0); }

        public CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putInt("X", pos.getX());
            t.putInt("Y", pos.getY());
            t.putInt("Z", pos.getZ());
            t.putInt("S", side);
            if (roll != 0) t.putInt("R", roll);
            return t;
        }

        static Point load(CompoundTag p) {
            return new Point(new BlockPos(p.getInt("X"), p.getInt("Y"), p.getInt("Z")), p.getInt("S"), p.contains("R") ? p.getInt("R") : 0);
        }
    }

    public String name = "";
    /** Device number 1..8 (a slot of the network card, shared with the drives); 0 = the next free one, by position. */
    public int address = 0;
    /** Ticks of one move at 100 %, and the speed (%) used when the PLC gives no override word. */
    public int moveTicks = 20, overridePct = 100;
    public int control = CTRL_AUTO;
    public final Point[] points = new Point[POINTS];
    /** The HOME position the arm goes to on a (re)start: a taught position (the face is only used to place the gripper), or null = the arm folded upright. */
    @Nullable
    public Point home;
    /** On homing: drop the held item at the base instead of keeping it for the next PLACE (default: keep). */
    public boolean homeDrop;
    public final RobotProgram program = new RobotProgram();

    /** Reach: within 3 blocks (centre to centre, horizontally) and from 1 below to 3 above the base block; not the base itself. */
    public static boolean inReach(BlockPos base, BlockPos p) {
        return RobotModel.RA_6.inReach(base, p);
    }

    /** The same for a robot model (RA-12 reaches 6 blocks, 2 down to 5 up). */
    public static boolean inReach(RobotModel model, BlockPos base, BlockPos p) {
        return model.inReach(base, p);
    }

    public static int clampTicks(int v) { return Math.max(4, Math.min(200, v)); }

    public static int clampPct(int v) { return Math.max(10, Math.min(300, v)); }

    public void clamp() {
        if (name == null) name = "";
        name = name.length() > 24 ? name.substring(0, 24) : name;
        address = Math.max(0, Math.min(MAX_ADDRESS, address));
        moveTicks = clampTicks(moveTicks);
        overridePct = clampPct(overridePct);
        control = Math.max(CTRL_AUTO, Math.min(CTRL_KEYPAD, control));
        for (int i = 0; i < POINTS; i++)
            if (points[i] != null && (points[i].side < 0 || points[i].side > GROUND)) points[i] = new Point(points[i].pos, GROUND, points[i].roll);
        if (home != null && (home.side < 0 || home.side > GROUND)) home = new Point(home.pos, GROUND, home.roll);
        program.clamp();
    }

    @Nullable
    public Point point(int n) { return n >= 1 && n <= POINTS ? points[n - 1] : null; }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putString("Name", name);
        t.putInt("Addr", address);
        t.putInt("Ticks", moveTicks);
        t.putInt("Ovr", overridePct);
        t.putInt("Ctrl", control);
        ListTag pts = new ListTag();
        for (Point p : points) pts.add(p == null ? new CompoundTag() : p.save());
        t.put("Points", pts);
        if (home != null) t.put("Home", home.save());
        t.putBoolean("HomeDrop", homeDrop);
        t.put("Prog", program.save());
        return t;
    }

    public void load(CompoundTag t) {
        RobotConfig d = new RobotConfig();
        name = t.contains("Name") ? t.getString("Name") : d.name;
        address = t.contains("Addr") ? t.getInt("Addr") : d.address;
        moveTicks = t.contains("Ticks") ? t.getInt("Ticks") : d.moveTicks;
        overridePct = t.contains("Ovr") ? t.getInt("Ovr") : d.overridePct;
        control = t.contains("Ctrl") ? t.getInt("Ctrl") : d.control;
        ListTag pts = t.getList("Points", Tag.TAG_COMPOUND);
        for (int i = 0; i < POINTS; i++) {
            CompoundTag p = i < pts.size() ? pts.getCompound(i) : new CompoundTag();
            points[i] = p.contains("X") ? Point.load(p) : null;
        }
        CompoundTag h = t.getCompound("Home");
        home = h.contains("X") ? Point.load(h) : null;
        homeDrop = t.getBoolean("HomeDrop");
        program.load(t.getList("Prog", Tag.TAG_COMPOUND));
        clamp();
    }

    public RobotConfig copy() {
        RobotConfig c = new RobotConfig();
        c.load(save());
        return c;
    }
}
