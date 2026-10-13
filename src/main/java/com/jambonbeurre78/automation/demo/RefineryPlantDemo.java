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
    public static int lastCables, lastProbes;
    public static String lastInfo = "";
    private static final int FREQUENCY = 3;
    private static final String CABLE = "mekanism:elite_universal_cable";
    /** The motors the program drives, D0..D6, with where the refinery demo puts them (offset from the player, x / z). */
    private static final String[] NAMES = {"crude pump", "separator", "vacuum pump", "coker", "FCC blower", "gasoline pump", "diesel pump"};
    private static final int[][] WHERE = {{23, -3}, {29, -9}, {75, -9}, {66, -32}, {52, -32}, {20, -55}, {44, -55}};

    /** Where the build got to (shown if it fails). */
    private static String stage = "";


    static List<String> build(ServerLevel level, BlockPos p) {
        stage = "start";
        try {
            return buildInner(level, p);
        } catch (Throwable t) {
            org.slf4j.LoggerFactory.getLogger("mcautomation").error("refinery_plant failed at stage {}", stage, t);
            return List.of("ERREUR /mca demo refinery_plant a l'etape \"" + stage + "\" : " + t, "Envoie-moi cette ligne (et logs/latest.log si tu peux).");
        }
    }

    private static List<String> buildInner(ServerLevel level, BlockPos p) {
        if (!ModList.get().isLoaded("mekanismdieselgenerators") || !ModList.get().isLoaded("create") || !ModList.get().isLoaded("mekanism"))
            return List.of("Cette demo demande Mekanism Diesel Generators, Create et Mekanism.");
        stage = "refinery (mdg demo refinery_full)";
        // 1. the refinery itself
        // straight into MDG's builder (a nested /mdg command would only be queued and run after this one returns, wiping the control room)
        try {
            Class.forName("com.jambonbeurre78.mdg.compat.create.RefineryFullDemo").getMethod("build", ServerLevel.class, BlockPos.class).invoke(null, level, p);
        } catch (ReflectiveOperationException e) {
            return List.of("MDG : impossible de lancer la raffinerie complete (" + e + "). Il faut une version de Mekanism Diesel Generators avec /mdg demo refinery_full.");
        }
        int px = p.getX(), y = p.getY(), pz = p.getZ();

        stage = "scan motors";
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

        stage = "control room + power spur";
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

        stage = "field bus routing";
        // 5. the field bus runs through the whole plant: a terminal beside each motor, a data probe on the tanks, every one joined
        //    to the control room's cable row by a field cable path (a wireless modem pair only when no path exists)
        Router router = new Router(level, px - 6, y - 8, pz - 86, px + 108, y + 26, pz + 14);
        for (int x = 0; x <= 22; x++) router.net.add(s.at(x, 0, 1));
        int found = 0, wired = 0;
        for (int k = 0; k < NAMES.length; k++) {
            BlockPos m = motor[k];
            if (m == null) continue;
            BlockPos t = null;
            Direction td = Direction.NORTH;
            for (Direction d : Direction.values()) {
                BlockPos c = m.relative(d);
                if (router.free(c) && (d.getAxis() != Direction.Axis.Y || t == null)) {
                    t = c;
                    td = d;
                    if (d.getAxis() != Direction.Axis.Y) break;
                }
            }
            if (t == null) continue;
            level.setBlock(t, Automation.MOTOR_TERMINAL.get().defaultBlockState().setValue(MotorTerminalBlock.CHANNEL, k)
                    .setValue(MotorTerminalBlock.FACING, td.getAxis() == Direction.Axis.Y ? Direction.SOUTH : td.getOpposite()), Block.UPDATE_ALL);
            router.reserved.add(t);
            found++;
            if (router.connect(t)) wired++;
            else {
                // no path: a local cable stub and a modem on the cabinet's frequency
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    BlockPos c = t.relative(d), md = c.relative(d);
                    if (!router.free(c) || !router.free(md)) continue;
                    level.setBlock(c, Automation.FIELD_CABLE.get().defaultBlockState(), Block.UPDATE_ALL);
                    router.placed.add(c);
                    level.setBlock(md, Automation.MODEM.get().defaultBlockState().setValue(ModemBlock.FACING, d).setValue(ModemBlock.FREQUENCY, FREQUENCY), Block.UPDATE_ALL);
                    router.reserved.add(c);
                    router.reserved.add(md);
                    break;
                }
            }
        }
        if (found > wired) level.setBlock(s.at(10, 0, 2), Automation.MODEM.get().defaultBlockState().setValue(ModemBlock.FREQUENCY, FREQUENCY), Block.UPDATE_ALL);
        // data probes on the product tanks: diesel, gasoline, kerosene, heavy fuel (nearest fluid port of each to where the demo puts it)
        int[][] tanksAt = {{37, -60}, {19, -60}, {1, -60}, {10, -60}};
        int probes = 0;
        for (int ch = 0; ch < tanksAt.length; ch++) {
            BlockPos best = null;
            Direction bestSide = null;
            double bd = 1e9;
            for (BlockPos q : BlockPos.betweenClosed(px + tanksAt[ch][0] - 6, y, pz + tanksAt[ch][1] - 6, px + tanksAt[ch][0] + 6, y + 6, pz + tanksAt[ch][1] + 6)) {
                if (!level.getBlockState(q).hasBlockEntity()) continue;
                for (Direction d : Direction.values()) {
                    if (!router.free(q.relative(d))) continue;
                    var fh = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, q, d);
                    if (fh == null || fh.getTanks() == 0 || fh.getTankCapacity(0) < 50000) continue;
                    double dist = q.distSqr(new BlockPos(px + tanksAt[ch][0], q.getY(), pz + tanksAt[ch][1]));
                    if (dist < bd) {
                        bd = dist;
                        best = q.immutable();
                        bestSide = d;
                    }
                }
            }
            if (best == null) continue;
            BlockPos pp = best.relative(bestSide);
            level.setBlock(pp, Automation.PROBE.get().defaultBlockState()
                    .setValue(com.jambonbeurre78.automation.io.ProbeBlock.FACING, bestSide.getOpposite())
                    .setValue(com.jambonbeurre78.automation.io.ProbeBlock.CHANNEL, ch), Block.UPDATE_ALL);
            router.reserved.add(pp);
            probes++;
            router.connect(pp);
        }
        level.setBlock(s.at(18, 0, 2), Automation.LAPTOP.get().defaultBlockState().setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, Direction.NORTH), Block.UPDATE_ALL);
        s.connectCables();
        for (BlockPos c : router.placed) {
            BlockState st = level.getBlockState(c);
            if (st.getBlock() instanceof FieldCableBlock fc) level.setBlock(c, fc.connect(st, level, c), Block.UPDATE_ALL);
        }
        lastCables = router.placed.size();
        lastProbes = probes;

        stage = "ME bay";
        // ME bay (AE2): coupler on the cabinet head, powered from the V16 grid, watching the coker's coke and the Claus sulfur
        boolean me = false;
        if (powered && ModList.get().isLoaded("ae2")) {
            Ae2Bay.build(s, cable, "mekanismdieselgenerators:petroleum_coke", "mekanismdieselgenerators:sulfur");
            me = true;
        }

        stage = "program and drives";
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
        out.add("SALLE DE COMMANDE : armoire en X=" + lastHead.getX() + " Y=" + lastHead.getY() + " Z=" + lastHead.getZ() + " (a 5-6 blocs au sud de ta position de depart), 2 armoires + leviers + lampes + PC. Raffinerie au nord-est. /tp pour y aller.");
        out.add(powered ? "L'armoire est alimentee par le reseau des V16 (cable Mekanism), sans alimentation creative : attends que les V16 demarrent."
                : "ATTENTION : pas de passage libre pour le cable Mekanism, j'ai mis une alimentation creative en secours.");
        out.add("BUS DE COMMUNICATION + ALIM : " + lastCables + " cables de terrain poses dans toute la raffinerie, " + found + " bornes moteur (D0..D6 : " + String.join(", ", NAMES) + ") et " + lastProbes + " sondes de donnees sur les bacs. PC portable a cote de l'armoire : clic droit dessus = NX Studio.");
        if (me) out.add("Baie ME derriere l'armoire (AE2) : coupleur + acceptation d'energie sur le reseau des V16 + tiroir avec une cellule 4k. %MW8 = stock de coke, %MW9 = stock de soufre ; le coker s'arrete si le coke depasse 1000. Amene coke / soufre dans l'ME (bus d'import sur les coffres).");
        out.add("Leviers I0 = marche, I1 = arret, I2 = arret d'urgence. Sequence : pompe brut, separateur (+3 s), puis le reste (+8 s). Lampe rouge Q0 = alarme, verte Q1 = tout tourne.");
        return out;
    }

    /** Lays field cables through free cells (air or plain ground) to join a device to the bus. */
    private static final class Router {
        final ServerLevel level;
        final int x0, y0, z0, x1, y1, z1;
        final java.util.Set<BlockPos> net = new java.util.HashSet<>(), reserved = new java.util.HashSet<>();
        final List<BlockPos> placed = new ArrayList<>();

        Router(ServerLevel level, int x0, int y0, int z0, int x1, int y1, int z1) {
            this.level = level;
            this.x0 = x0; this.y0 = y0; this.z0 = z0; this.x1 = x1; this.y1 = y1; this.z1 = z1;
        }

        boolean free(BlockPos q) {
            return q.getX() >= x0 && q.getX() <= x1 && q.getY() >= y0 && q.getY() <= y1 && q.getZ() >= z0 && q.getZ() <= z1
                    && !reserved.contains(q) && !net.contains(q) && replaceable(level.getBlockState(q));
        }

        /** Joins the device at d to the bus: breadth first through free cells to one touching the bus, then the cables. */
        boolean connect(BlockPos d) {
            for (Direction dir : Direction.values()) if (net.contains(d.relative(dir))) return true;
            java.util.ArrayDeque<BlockPos> todo = new java.util.ArrayDeque<>();
            java.util.Map<BlockPos, BlockPos> from = new java.util.HashMap<>();
            for (Direction dir : Direction.values()) {
                BlockPos q = d.relative(dir);
                if (free(q)) {
                    from.put(q, d);
                    todo.add(q);
                }
            }
            BlockPos goal = null;
            while (!todo.isEmpty() && from.size() < 600_000) {
                BlockPos q = todo.poll();
                boolean touches = false;
                for (Direction dir : Direction.values()) if (net.contains(q.relative(dir))) { touches = true; break; }
                if (touches) {
                    goal = q;
                    break;
                }
                for (Direction dir : Direction.values()) {
                    BlockPos n = q.relative(dir);
                    if (!from.containsKey(n) && free(n)) {
                        from.put(n, q);
                        todo.add(n);
                    }
                }
            }
            if (goal == null) return false;
            for (BlockPos q = goal; !q.equals(d); q = from.get(q)) {
                level.setBlock(q, Automation.FIELD_CABLE.get().defaultBlockState(), Block.UPDATE_ALL);
                net.add(q);
                placed.add(q);
            }
            return true;
        }
    }

    /** Air or plain natural ground (never a machine, a pipe or a cable). */
    private static boolean replaceable(BlockState s) {
        if (s.isAir()) return true;
        return !s.hasBlockEntity() && "minecraft".equals(BuiltInRegistries.BLOCK.getKey(s.getBlock()).getNamespace())
                && s.getFluidState().isEmpty() && s.getBlock().defaultDestroyTime() >= 0 && s.getBlock().defaultDestroyTime() <= 3.5f;
    }
}
