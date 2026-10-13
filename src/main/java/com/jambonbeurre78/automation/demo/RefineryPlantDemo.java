package com.jambonbeurre78.automation.demo;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.cabinet.Hardware;
import com.jambonbeurre78.automation.cabinet.ModuleKind;
import com.jambonbeurre78.automation.cabinet.SectionBlockEntity;
import com.jambonbeurre78.automation.io.MotorTerminalBlock;
import com.jambonbeurre78.automation.net.bus.FieldCableBlock;
import com.jambonbeurre78.automation.net.bus.ModemBlock;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * /mca demo refinery_plant: the whole MDG refinery (/mdg demo refinery_full: 15 units, piped, powered by two V16 gensets) with a
 * control room and a PLC that starts its motors in sequence. The cabinet takes its power from the V16 grid through a Mekanism
 * cable (no creative power feed), the W22 motors are reached by motor terminals wired to wireless modems.
 */
public final class RefineryPlantDemo {
    private RefineryPlantDemo() {}

    /** Head of the last control room built (for tests). */
    public static BlockPos lastHead;
    public static final BlockPos[] lastMotors = new BlockPos[7];
    public static BlockPos lastTap;
    public static String lastInfo = "";
    private static final int FREQUENCY = 3;
    private static final String CABLE = "mekanism:elite_universal_cable";
    /** The motors the program drives, D0..D6, with where the refinery demo puts them (offset from the player, x / z). */
    private static final String[] NAMES = {"crude pump", "separator", "vacuum pump", "coker", "FCC blower", "gasoline pump", "diesel pump"};
    private static final int[][] WHERE = {{23, -3}, {29, -9}, {75, -9}, {66, -32}, {52, -32}, {20, -55}, {44, -55}};

    static List<String> build(ServerLevel level, BlockPos p) {
        if (!ModList.get().isLoaded("mekanismdieselgenerators") || !ModList.get().isLoaded("create") || !ModList.get().isLoaded("mekanism"))
            return List.of("Cette demo demande Mekanism Diesel Generators, Create et Mekanism.");
        // 1. the refinery itself
        var server = level.getServer();
        var src = new CommandSourceStack(CommandSource.NULL, Vec3.atBottomCenterOf(p), Vec2.ZERO, level, 4, "demo", Component.literal("demo"), server, null);
        server.getCommands().performPrefixedCommand(src, "mdg demo refinery_full");
        int px = p.getX(), y = p.getY(), pz = p.getZ();

        // 2. the motors with a speed setting, matched to the units
        List<BlockPos> scroll = new ArrayList<>();
        for (BlockPos q : BlockPos.betweenClosed(px - 4, y - 7, pz - 82, px + 104, y + 24, pz + 2))
            if (level.getBlockState(q).hasBlockEntity() && com.jambonbeurre78.automation.compat.CreateSpeed.hasScroll(level, q)) scroll.add(q.immutable());
        BlockPos[] motor = new BlockPos[NAMES.length];
        record Pair(int unit, BlockPos m, double d) {}
        List<Pair> pairs = new ArrayList<>();
        for (int u = 0; u < NAMES.length; u++)
            for (BlockPos m : scroll) pairs.add(new Pair(u, m, Math.hypot(m.getX() - px - WHERE[u][0], m.getZ() - pz - WHERE[u][1])));
        pairs.sort(Comparator.comparingDouble(Pair::d));
        java.util.Set<BlockPos> used = new java.util.HashSet<>();
        for (Pair pr : pairs)
            if (pr.d < 16 && motor[pr.unit] == null && used.add(pr.m)) motor[pr.unit] = pr.m;

        // 3. power: a Mekanism cable of the V16 grid, run south to the control room
        Block cable = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(CABLE));
        List<BlockPos> grid = new ArrayList<>();
        for (BlockPos q : BlockPos.betweenClosed(px - 4, y - 7, pz - 82, px + 104, y + 3, pz + 2))
            if (level.getBlockState(q).is(cable)) grid.add(q.immutable());
        if (grid.isEmpty()) return List.of("Raffinerie posee, mais aucun cable Mekanism trouve : pas de salle de commande.");
        int zEnd = pz + 6;
        BlockPos tap = null;
        List<BlockPos> spur = null;
        grid.sort(Comparator.comparingInt((BlockPos q) -> -q.getZ()).thenComparingInt(q -> Math.abs(q.getX() - px - 50)));
        for (BlockPos c : grid) {
            if (c.getZ() >= zEnd) continue;
            List<BlockPos> line = new ArrayList<>();
            boolean ok = true;
            for (int z = c.getZ() + 1; z <= zEnd && ok; z++) {
                BlockPos q = new BlockPos(c.getX(), c.getY(), z);
                ok = replaceable(level.getBlockState(q));
                line.add(q);
            }
            for (int yy = c.getY(); yy != y && ok; yy += Integer.signum(y - c.getY())) {
                BlockPos q = new BlockPos(c.getX(), yy + Integer.signum(y - c.getY()), zEnd);
                ok = replaceable(level.getBlockState(q));
                line.add(q);
            }
            if (ok) {
                tap = c;
                spur = line;
                break;
            }
        }
        if (spur == null) return List.of("Raffinerie posee, mais pas de passage libre pour le cable d'alimentation de la salle de commande.");
        for (BlockPos q : spur) level.setBlock(q, cable.defaultBlockState(), Block.UPDATE_ALL);
        lastTap = tap;
        int cx = tap.getX();
        lastInfo = "tap " + tap.toShortString() + " spur " + spur.size() + " end " + spur.get(spur.size() - 1).toShortString() + " floor y " + y + " grid " + grid.size();

        // 4. the control room: cabinet row at z = zEnd - 1, field cable row at zEnd, starting against the spur end
        Demos.Site s = new Demos.Site(level, new BlockPos(cx + 1, y, zEnd - 1));
        s.clear(0, 24, -1, 4);
        for (int x = 0; x <= 24; x++) for (int z = -1; z <= 4; z++) level.setBlock(s.at(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        // the clear above removed nothing of the spur: rebuild its end
        level.setBlock(s.at(-1, 0, 1), cable.defaultBlockState(), Block.UPDATE_ALL);
        SectionBlockEntity head = s.cabinet(2);
        lastHead = s.at(0, 0, 0);
        System.arraycopy(motor, 0, lastMotors, 0, motor.length);
        s.mount(0, ModuleKind.PSU, ModuleKind.CPU, ModuleKind.DI8, ModuleKind.DO8, ModuleKind.VFD, ModuleKind.VFD, ModuleKind.VFD, ModuleKind.VFD);
        s.mount(1, ModuleKind.PSU, ModuleKind.PSU, ModuleKind.VFD, ModuleKind.VFD, ModuleKind.VFD);
        for (int x = 0; x <= 22; x++) s.cableAt(s.at(x, 0, 1));
        for (int i = 0; i < 3; i++) {
            s.io(3 + 2 * i, 2, false, i);
            s.lever(3 + 2 * i, 3);
        }
        for (int i = 0; i < 2; i++) {
            s.io(13 + 2 * i, 2, true, i);
            s.put(13 + 2 * i, 0, 3, Blocks.REDSTONE_LAMP);
            s.put(13 + 2 * i, 1, 3, i == 0 ? Blocks.RED_WOOL : Blocks.LIME_WOOL);
        }
        level.setBlock(s.at(10, 0, 2), Automation.MODEM.get().defaultBlockState().setValue(ModemBlock.FREQUENCY, FREQUENCY), Block.UPDATE_ALL);

        // 5. a terminal, a field cable and a modem beside each motor
        List<BlockPos> cables = new ArrayList<>();
        int found = 0;
        for (int k = 0; k < NAMES.length; k++) {
            BlockPos m = motor[k];
            if (m == null) continue;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos t = m.relative(d), c = m.relative(d, 2), md = m.relative(d, 3);
                if (!replaceable(level.getBlockState(t)) || !replaceable(level.getBlockState(c)) || !replaceable(level.getBlockState(md))) continue;
                level.setBlock(t, Automation.MOTOR_TERMINAL.get().defaultBlockState().setValue(MotorTerminalBlock.CHANNEL, k).setValue(MotorTerminalBlock.FACING, d.getOpposite()), Block.UPDATE_ALL);
                level.setBlock(c, Automation.FIELD_CABLE.get().defaultBlockState(), Block.UPDATE_ALL);
                cables.add(c);
                level.setBlock(md, Automation.MODEM.get().defaultBlockState().setValue(ModemBlock.FACING, d).setValue(ModemBlock.FREQUENCY, FREQUENCY), Block.UPDATE_ALL);
                found++;
                break;
            }
        }
        s.connectCables();
        for (BlockPos c : cables) {
            BlockState st = level.getBlockState(c);
            if (st.getBlock() instanceof FieldCableBlock fc) level.setBlock(c, fc.connect(st, level, c), Block.UPDATE_ALL);
        }

        // 6. the program and the drives
        try {
            String text = new String(RefineryPlantDemo.class.getResourceAsStream("/mcautomation_ai/examples/refinery_plant.json").readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            head.plc.loadProgram(com.jambonbeurre78.automation.station.ProjectFile.read(text).programTag());
        } catch (Exception e) {
            return List.of("Raffinerie posee, programme illisible (" + e.getMessage() + ").");
        }
        int[] drive = new int[7];
        for (int sct = 0, k = 0; sct < 2; sct++)
            for (int slot = 0; slot < 8; slot++) {
                ItemStack st = ((SectionBlockEntity) level.getBlockEntity(s.at(sct, 0, 0))).slots.getStackInSlot(slot);
                if (st.getItem() instanceof com.jambonbeurre78.automation.cabinet.RackModuleItem m && m.kind == ModuleKind.VFD && k < 7) {
                    Hardware.setDriveParam(st, Hardware.SPEED1, 256);
                    Hardware.setDriveParam(st, Hardware.SPEED2, 256);
                    Hardware.setDriveParam(st, Hardware.RAMP, 100);
                    k++;
                }
            }
        head.programChanged();
        head.plc.running = true;
        head.sync();
        List<String> out = new ArrayList<>();
        out.add("Raffinerie complete (V16 au gazole) + salle de commande au sud-ouest : l'armoire est alimentee par le reseau des V16 (cable Mekanism), sans alimentation creative.");
        out.add(found + " moteurs relies par bornes + modems (D0..D6) : " + String.join(", ", NAMES) + ".");
        out.add("Leviers I0 = marche, I1 = arret, I2 = arret d'urgence. Sequence : pompe brut, separateur (+3 s), puis le reste (+8 s). Lampe rouge Q0 = alarme, verte Q1 = tout tourne.");
        return out;
    }

    private static boolean replaceable(BlockState s) {
        return s.isAir() || s.is(Blocks.SAND) || s.is(Blocks.SANDSTONE) || s.is(Blocks.STONE) || s.is(Blocks.SMOOTH_STONE) || s.is(Blocks.DIRT)
                || s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.GRAVEL) || s.is(Blocks.DEEPSLATE) || s.is(Blocks.COBBLESTONE);
    }
}
