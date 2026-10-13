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

        // 3. the control room, right next to the player (south-west corner of the plant): cabinet row at z = zEnd - 1,
        //    field cable row at zEnd, a Mekanism cable of the V16 grid brought to its west end
        Block cable = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(CABLE));
        int zEnd = pz + 6, cx = px - 4;
        Demos.Site s = new Demos.Site(level, new BlockPos(cx + 1, y, zEnd - 1));
        s.clear(0, 24, -1, 4);
        for (int x = -1; x <= 24; x++) for (int z = -1; z <= 5; z++) level.setBlock(s.at(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        boolean powered = false;
        List<BlockPos> grid = new ArrayList<>();
        for (BlockPos q : BlockPos.betweenClosed(px - 4, y - 7, pz - 82, px + 104, y + 3, pz + 2))
            if (level.getBlockState(q).is(cable)) grid.add(q.immutable());
        grid.sort(Comparator.comparingInt((BlockPos q) -> -q.getZ()).thenComparingInt(q -> Math.abs(q.getX() - cx)));
        int zRow = zEnd + 4;
        for (BlockPos c : grid) {
            // south along the cable's column, west / east along z = zRow, then up / down and north to the cabinet's west end
            List<BlockPos> line = new ArrayList<>();
            for (int z = c.getZ() + 1; z <= zRow; z++) line.add(new BlockPos(c.getX(), c.getY(), z));
            for (int x = c.getX(); x != cx; x += Integer.signum(cx - c.getX())) line.add(new BlockPos(x + Integer.signum(cx - c.getX()), c.getY(), zRow));
            for (int yy = c.getY(); yy != y; yy += Integer.signum(y - c.getY())) line.add(new BlockPos(cx, yy + Integer.signum(y - c.getY()), zRow));
            for (int z = zRow - 1; z >= zEnd; z--) line.add(new BlockPos(cx, y, z));
            if (c.getZ() >= zRow || !line.stream().allMatch(q -> replaceable(level.getBlockState(q)))) continue;
            for (BlockPos q : line) level.setBlock(q, cable.defaultBlockState(), Block.UPDATE_ALL);
            lastTap = c;
            lastInfo = "tap " + c.toShortString() + " spur " + line.size() + " grid " + grid.size();
            powered = true;
            break;
        }
        if (!powered) {
            lastTap = new BlockPos(cx, y, zEnd);
            lastInfo = "no free path, grid " + grid.size();
            level.setBlock(s.at(-1, 0, 1), Automation.POWER_FEED.get().defaultBlockState(), Block.UPDATE_ALL);
        }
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

        // ME bay (AE2): coupler on the cabinet head, powered from the V16 grid, watching the coker's coke and the Claus sulfur
        boolean me = false;
        if (powered && ModList.get().isLoaded("ae2")) {
            Ae2Bay.build(s, cable, "mekanismdieselgenerators:petroleum_coke", "mekanismdieselgenerators:sulfur");
            me = true;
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
        out.add("SALLE DE COMMANDE : juste au SUD de toi (a 5-6 blocs, a partir de ta position), les 2 armoires + leviers + lampes. La raffinerie est au nord-est.");
        out.add(powered ? "L'armoire est alimentee par le reseau des V16 (cable Mekanism), sans alimentation creative : attends que les V16 demarrent."
                : "ATTENTION : pas de passage libre pour le cable Mekanism, j'ai mis une alimentation creative en secours.");
        out.add(found + " moteurs relies par bornes + modems (D0..D6) : " + String.join(", ", NAMES) + ".");
        if (me) out.add("Baie ME derriere l'armoire (AE2) : coupleur + acceptation d'energie sur le reseau des V16 + tiroir avec une cellule 4k. %MW8 = stock de coke, %MW9 = stock de soufre ; le coker s'arrete si le coke depasse 1000. Amene coke / soufre dans l'ME (bus d'import sur les coffres).");
        out.add("Leviers I0 = marche, I1 = arret, I2 = arret d'urgence. Sequence : pompe brut, separateur (+3 s), puis le reste (+8 s). Lampe rouge Q0 = alarme, verte Q1 = tout tourne.");
        return out;
    }

    /** Air or plain natural ground (never a machine, a pipe or a cable). */
    private static boolean replaceable(BlockState s) {
        if (s.isAir()) return true;
        return !s.hasBlockEntity() && "minecraft".equals(BuiltInRegistries.BLOCK.getKey(s.getBlock()).getNamespace())
                && s.getFluidState().isEmpty() && s.getBlock().defaultDestroyTime() >= 0 && s.getBlock().defaultDestroyTime() <= 3.5f;
    }
}
