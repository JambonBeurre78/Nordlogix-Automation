package com.jambonbeurre78.automation.demo;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.cabinet.ModuleKind;
import com.jambonbeurre78.automation.compat.FactoryCreate;
import com.jambonbeurre78.automation.io.IoBlock;
import com.jambonbeurre78.automation.robot.RobotConfig;
import com.jambonbeurre78.automation.robot.RobotProgram.Op;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

import static com.jambonbeurre78.automation.demo.Lessons.DOWN;
import static com.jambonbeurre78.automation.demo.Lessons.UP;
import static com.jambonbeurre78.automation.demo.Lessons.chestAt;
import static com.jambonbeurre78.automation.demo.Lessons.fill;
import static com.jambonbeurre78.automation.demo.Lessons.of;
import static com.jambonbeurre78.automation.demo.Lessons.placeRobot;
import static com.jambonbeurre78.automation.demo.Lessons.pt;
import static com.jambonbeurre78.automation.demo.Lessons.st;

/**
 * The two showcase demos: robot_factory (vanilla + Nordlogix only, four robots and one PLC) and mega_factory (the same idea with
 * whatever of Mekanism, Create and Mekanism Diesel Generators is loaded). Same local coordinates as {@link DemoKit}.
 */
public final class FactoryDemos {
    private FactoryDemos() {}

    public static final int WIDTH = 25, DEPTH = 9;

    /** What the last factory built (read by the game tests). */
    public static BlockPos rawChest, lineStart, lineEnd, ironBin, goldBin, lastTop;
    public static BlockPos[] furnaces = new BlockPos[3], pallets = new BlockPos[4], robots = new BlockPos[4];
    public static String lineKind = "none";
    /** mega_factory: what was built and what was skipped (block ids / mod names). */
    public static final List<String> built = new ArrayList<>(), skipped = new ArrayList<>();

    @Nullable
    static Block reg(String id) {
        ResourceLocation rl = ResourceLocation.parse(id);
        return BuiltInRegistries.BLOCK.containsKey(rl) ? BuiltInRegistries.BLOCK.get(rl) : null;
    }

    static boolean loaded(String mod) { return ModList.get().isLoaded(mod); }

    public static boolean megaAvailable() {
        return loaded("create") || loaded("mekanism") || loaded("mekanismdieselgenerators");
    }

    // ------------------------------------------------------------------ common decor
    /** Fences with a gate and lanterns, yellow / black safety stripes in front, tiles under the robots. */
    private static void decor(DemoKit k, int[] robotXs, int[] powerXs, int stackX) {
        int w = k.width;
        for (int x = -1; x <= w + 1; x++) {
            Block stripe = ((x + 1) / 2) % 2 == 0 ? Blocks.YELLOW_CONCRETE : Blocks.BLACK_CONCRETE;
            k.put(x, -1, DEPTH - 2, stripe);
            k.put(x, -1, DEPTH - 3, stripe);
        }
        for (int z = 2; z <= DEPTH - 1; z++) {
            k.put(-1, -1, z, z % 2 == 0 ? Blocks.YELLOW_CONCRETE : Blocks.BLACK_CONCRETE);
            k.put(w + 1, -1, z, z % 2 == 0 ? Blocks.YELLOW_CONCRETE : Blocks.BLACK_CONCRETE);
        }
        int gate = w / 2;
        for (int x = -1; x <= w + 1; x++) {
            if (x == gate) {
                k.put(x, 0, DEPTH - 1, Blocks.OAK_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.FACING, Direction.SOUTH));
                continue;
            }
            k.put(x, 0, DEPTH - 1, Blocks.OAK_FENCE);
        }
        for (int z = 2; z < DEPTH - 1; z++) {
            k.put(-1, 0, z, Blocks.OAK_FENCE);
            k.put(w + 1, 0, z, Blocks.OAK_FENCE);
        }
        for (int x : new int[]{-1, 5, gate - 1, gate + 1, w - 5, w + 1}) {
            k.put(x, 0, DEPTH - 1, Blocks.OAK_FENCE);
            k.put(x, 1, DEPTH - 1, Blocks.OAK_FENCE);
            k.put(x, 2, DEPTH - 1, Blocks.LANTERN);
        }
        k.put(-1, 1, 2, Blocks.OAK_FENCE);
        k.put(-1, 2, 2, Blocks.LANTERN);
        k.put(w + 1, 1, 2, Blocks.OAK_FENCE);
        k.put(w + 1, 2, 2, Blocks.LANTERN);
        for (int x : robotXs) k.put(x, -1, 3, Blocks.YELLOW_CONCRETE);
        for (int x : powerXs) k.put(x, -1, 3, Blocks.BLACK_CONCRETE);
        // the control desk: light tiles under the laptop and the E-stop
        for (int x = 0; x <= 2; x++)
            for (int z = 2; z <= 3; z++) k.put(x, -1, z, Blocks.LIGHT_GRAY_CONCRETE);
    }

    /** Q0.0 red, Q0.1 amber, Q0.2 green: three output modules in a column on the wall, a lamp in front of each with a coloured frame. */
    private static void stackLight(DemoKit k, int x) {
        Block[] caps = {Blocks.LIME_CONCRETE, Blocks.ORANGE_CONCRETE, Blocks.RED_CONCRETE};
        for (int y = 0; y < 3; y++) {
            int ch = 2 - y;
            k.cable(x, y, 1);
            k.put(x, y, 2, Automation.OUTPUT.get().defaultBlockState().setValue(IoBlock.CHANNEL, ch).setValue(IoBlock.FACING, Direction.SOUTH));
            k.put(x, y, 3, Blocks.REDSTONE_LAMP);
            k.put(x - 1, y, 3, caps[y]);
            k.put(x + 1, y, 3, caps[y]);
        }
        k.put(x, -1, 3, Blocks.BLACK_CONCRETE);
        k.put(x, 3, 3, Blocks.IRON_BLOCK);
    }

    private static void desk(DemoKit k) {
        k.input(2, 0);
        k.button(2, Blocks.RED_CONCRETE);
    }

    static ItemStack coal() { return of(Items.COAL, 64); }

    // ------------------------------------------------------------------ the transport line
    private static void straight(DemoKit k, int x0, int x1, int z, Block b, @Nullable Direction facing) {
        for (int x = x0; x <= x1; x++) {
            BlockState st = b.defaultBlockState();
            if (facing != null && b.getStateDefinition().getProperty("facing") instanceof DirectionProperty dp) st = st.setValue(dp, facing);
            k.put(x, 0, z, st);
        }
    }

    /**
     * The line from x0 to x1 at z: MDG item tubes with glass between two barrels if MDG is loaded, else Create belts into a depot,
     * else a row of hoppers. Sets lineStart (where a robot puts) and lineEnd (where a robot takes) and lineKind.
     */
    static void line(DemoKit k, int x0, int x1, int z) {
        lineStart = k.at(x0, 0, z);
        lineEnd = k.at(x1, 0, z);
        Block tube = reg("mekanismdieselgenerators:item_tube");
        if (loaded("mekanismdieselgenerators") && tube != null) {
            try {
                tubes(k, tube, x0, x1, z);
                lineKind = "tubes";
                return;
            } catch (ReflectiveOperationException | RuntimeException e) {
                org.slf4j.LoggerFactory.getLogger("mcautomation").warn("MDG item tubes not usable, falling back: {}", e.toString());
            }
        }
        if (loaded("create")) {
            try {
                if (FactoryCreate.beltLine(k.level, k.at(x0, 0, z), x1 - x0, Direction.NORTH)) {
                    lineKind = "belts";
                    return;
                }
            } catch (RuntimeException | LinkageError e) {
                org.slf4j.LoggerFactory.getLogger("mcautomation").warn("Create belts not usable, falling back: {}", e.toString());
            }
        }
        straight(k, x0, x1, z, Blocks.HOPPER, Direction.EAST);
        lineKind = "hoppers";
    }

    /** Reflection into MDG: tubes with a pull side on the first one and glass on the straight run. */
    private static void tubes(DemoKit k, Block tube, int x0, int x1, int z) throws ReflectiveOperationException {
        ServerLevel level = k.level;
        k.put(x0, 0, z, Blocks.BARREL);
        k.put(x1, 0, z, Blocks.BARREL);
        straight(k, x0 + 1, x1 - 1, z, tube, null);
        Class<?> blockCls = Class.forName("com.jambonbeurre78.mdg.itemtube.ItemTubeBlock");
        Class<?> beCls = Class.forName("com.jambonbeurre78.mdg.itemtube.ItemTubeBlockEntity");
        Class<?> modeCls = Class.forName("com.jambonbeurre78.mdg.itemtube.ItemTubeBlockEntity$Mode");
        var shaped = blockCls.getMethod("shaped", net.minecraft.world.level.BlockGetter.class, BlockPos.class, BlockState.class);
        BlockPos first = k.at(x0 + 1, 0, z);
        @SuppressWarnings({"unchecked", "rawtypes"})
        Object pull = Enum.valueOf((Class) modeCls, "PULL");
        beCls.getMethod("setMode", Direction.class, modeCls).invoke(level.getBlockEntity(first), Direction.WEST, pull);
        BooleanProperty glass = (BooleanProperty) tube.getStateDefinition().getProperty("glass");
        for (int pass = 0; pass < 2; pass++)
            for (int x = x0 + 1; x <= x1 - 1; x++) {
                BlockPos p = k.at(x, 0, z);
                BlockState s = (BlockState) shaped.invoke(null, level, p, level.getBlockState(p));
                if (pass == 1 && glass != null) s = s.setValue(glass, true);
                level.setBlock(p, s, Block.UPDATE_ALL);
            }
    }

    // ------------------------------------------------------------------ chat
    private static List<Component> chat(String name, int steps, List<Component> extra) {
        String p = "demo.mcautomation." + name + ".";
        List<Component> out = new ArrayList<>();
        out.add(Component.translatable("demo.mcautomation.placed").withStyle(ChatFormatting.GRAY));
        out.add(Component.translatable(p + "title").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        out.add(Component.translatable(p + "goal"));
        for (int i = 1; i <= steps; i++) out.add(Component.translatable(p + "step" + i));
        out.addAll(extra);
        out.add(Component.translatable(p + "try").withStyle(ChatFormatting.YELLOW));
        return out;
    }

    // ------------------------------------------------------------------ robot_factory
    public static List<Component> robotFactoryChat() {
        return chat("robot_factory", 6, List.of(Component.translatable("demo.mcautomation.robot_factory.line." + lineKind)));
    }

    /** Raw chest -> robot 1 -> 3 blast furnaces -> robot 2 -> line -> robot 3 sorts -> robot 4 palletizes into 4 chests; one PLC, one HMI. */
    static DemoKit robotFactory(ServerLevel level, BlockPos at) throws Exception {
        DemoKit k = new DemoKit(level, at, "robot_factory", WIDTH, DEPTH);
        k.cabinet(ModuleKind.PSU, ModuleKind.CPU, ModuleKind.NET, ModuleKind.DI8, ModuleKind.DO8);
        k.cables(0, WIDTH);
        decor(k, new int[]{5, 7, 16, 20}, new int[]{4, 8, 15, 21}, 24);
        desk(k);
        stackLight(k, 24);
        // stations, west to east at z = 4..5
        var raw = chestAt(k, 3, 4, Blocks.SMOOTH_STONE);
        fill(raw, of(Items.RAW_IRON, 8), of(Items.RAW_GOLD, 2));
        rawChest = k.at(3, 0, 4);
        for (int i = 0; i < 3; i++) {
            k.put(5 + i, 0, 5, Blocks.BLAST_FURNACE.defaultBlockState().setValue(net.minecraft.world.level.block.BlastFurnaceBlock.FACING, Direction.SOUTH));
            furnaces[i] = k.at(5 + i, 0, 5);
            if (level.getBlockEntity(furnaces[i]) instanceof AbstractFurnaceBlockEntity f) f.setItem(1, coal());
        }
        line(k, 9, 14, 4);
        chestAt(k, 18, 4, Blocks.BLUE_CONCRETE);
        chestAt(k, 17, 5, Blocks.ORANGE_CONCRETE);
        ironBin = k.at(18, 0, 4);
        goldBin = k.at(17, 0, 5);
        int[] pxs = {19, 20, 21, 22};
        for (int i = 0; i < 4; i++) {
            chestAt(k, pxs[i], 5, i % 2 == 0 ? Blocks.WHITE_CONCRETE : Blocks.LIGHT_GRAY_CONCRETE);
            pallets[i] = k.at(pxs[i], 0, 5);
        }
        var f = furnaces;
        robots[0] = placeRobot(k, 5, 4, "Loader", 1, new RobotConfig.Point[]{pt(rawChest, UP), pt(f[0], UP), pt(f[1], UP), pt(f[2], UP)},
                st(Op.PICK, 1, "", 2), st(Op.PLACE, 2, "", 0), st(Op.PICK, 1, "", 2), st(Op.PLACE, 3, "", 0),
                st(Op.PICK, 1, "", 2), st(Op.PLACE, 4, "", 0), st(Op.JUMP, 1, "", 0)).getBlockPos();
        robots[1] = placeRobot(k, 7, 8, "Unloader", 2, new RobotConfig.Point[]{pt(f[0], DOWN), pt(f[1], DOWN), pt(f[2], DOWN), pt(lineStart, UP)},
                st(Op.PICK_SKIP, 1, "", 0), st(Op.PLACE, 4, "", 0), st(Op.JUMP, 4, "", 0),
                st(Op.PICK_SKIP, 2, "", 0), st(Op.PLACE, 4, "", 0), st(Op.JUMP, 7, "", 0),
                st(Op.PICK_SKIP, 3, "", 0), st(Op.PLACE, 4, "", 0), st(Op.JUMP, 1, "", 0),
                st(Op.WAIT_TICKS, 20, "", 0), st(Op.JUMP, 1, "", 0)).getBlockPos();
        robots[2] = placeRobot(k, 16, 15, "Sorter", 3, new RobotConfig.Point[]{pt(lineEnd, UP), pt(ironBin, UP), pt(goldBin, UP)},
                st(Op.PICK_SKIP, 1, "minecraft:iron_ingot", 4), st(Op.PLACE, 2, "", 0), st(Op.JUMP, 1, "", 0),
                st(Op.PICK_SKIP, 1, "minecraft:gold_ingot", 4), st(Op.PLACE, 3, "", 0), st(Op.JUMP, 1, "", 0),
                st(Op.WAIT_TICKS, 20, "", 0), st(Op.JUMP, 1, "", 0)).getBlockPos();
        var pal = placeRobot(k, 20, 21, "Palletizer", 4, new RobotConfig.Point[]{pt(ironBin, UP), pt(pallets[0], UP), pt(pallets[1], UP), pt(pallets[2], UP), pt(pallets[3], UP)},
                st(Op.PICK, 1, "", 1), st(Op.PLACE, 2, "", 0), st(Op.WAIT_TICKS, 5, "", 0), st(Op.JUMP, 1, "", 0));
        robots[3] = pal.getBlockPos();
        var c = pal.cfg.copy();
        for (int p = 1; p < 4; p++) {
            c.program.steps[p][0] = st(Op.PICK, 1, "", 1);
            c.program.steps[p][1] = st(Op.PLACE, p + 2, "", 0);
            c.program.steps[p][2] = st(Op.WAIT_TICKS, 5, "", 0);
            c.program.steps[p][3] = st(Op.JUMP, 1, "", 0);
        }
        pal.setConfig(c.save());
        k.program("robot_factory", "FACTORY1");
        k.laptop(1, 2);
        k.hmi(8, 4, 3, DemoHmi.factory(), "FACTORY_HMI");
        k.sign(1, 2, 6);
        k.sign(2, 6, 6);
        k.sign(3, 12, 6);
        k.sign(4, 17, 6);
        k.sign(5, 21, 6);
        k.sign(6, 24, 6);
        return k;
    }

    // ------------------------------------------------------------------ mega_factory
    public static List<Component> megaChat() {
        return chat("mega_factory", 6, List.of(
                Component.translatable("demo.mcautomation.mega_factory.built", String.join(", ", built)),
                skipped.isEmpty() ? Component.translatable("demo.mcautomation.mega_factory.nothing_missing")
                        : Component.translatable("demo.mcautomation.mega_factory.missing", String.join(", ", skipped)).withStyle(ChatFormatting.RED),
                Component.translatable("demo.mcautomation.robot_factory.line." + lineKind)));
    }

    /** The face of a block from which `probe` can be inserted (UP if none). */
    private static int faceIn(ServerLevel level, BlockPos p, ItemStack probe) {
        for (Direction d : Direction.values()) {
            var h = level.getCapability(Capabilities.ItemHandler.BLOCK, p, d);
            if (h != null && ItemHandlerHelper.insertItem(h, probe, true).getCount() < probe.getCount()) return d.get3DDataValue();
        }
        return UP;
    }

    /** The output face of a Mekanism machine: has slots, refuses the input and refuses an energy tablet (that is the energy slot). */
    private static int faceOut(ServerLevel level, BlockPos p, ItemStack probe) {
        ItemStack tablet = ItemStack.EMPTY;
        ResourceLocation rl = ResourceLocation.parse("mekanism:energy_tablet");
        if (BuiltInRegistries.ITEM.containsKey(rl)) tablet = new ItemStack(BuiltInRegistries.ITEM.get(rl));
        for (Direction d : Direction.values()) {
            var h = level.getCapability(Capabilities.ItemHandler.BLOCK, p, d);
            if (h == null || h.getSlots() == 0) continue;
            if (ItemHandlerHelper.insertItem(h, probe, true).getCount() < probe.getCount()) continue;
            if (!tablet.isEmpty() && ItemHandlerHelper.insertItem(h, tablet, true).getCount() < tablet.getCount()) continue;
            return d.get3DDataValue();
        }
        return DOWN;
    }

    /** A machine block from the registry facing the player; null (and noted in `skipped`) when absent. */
    @Nullable
    private static Block machine(DemoKit k, String id, int x, int z) {
        Block b = reg(id);
        if (b == null) {
            skipped.add(id);
            return null;
        }
        BlockState st = b.defaultBlockState();
        if (b.getStateDefinition().getProperty("facing") instanceof DirectionProperty dp && dp.getPossibleValues().contains(Direction.SOUTH)) st = st.setValue(dp, Direction.SOUTH);
        BlockPos pos = k.at(x, 0, z);
        k.level.setBlock(pos, st, Block.UPDATE_ALL);
        b.setPlacedBy(k.level, pos, st, null, ItemStack.EMPTY);
        built.add(id);
        mekSides(k.level, pos);
        return b;
    }

    /**
     * A Mekanism machine placed by code starts with every side set to NONE (no item or energy capability on any face): give it the usual
     * layout, left = item input, right = item output, top and back = energy input. Reflection only, nothing else of Mekanism is linked.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void mekSides(ServerLevel level, BlockPos pos) {
        try {
            var be = level.getBlockEntity(pos);
            Object cfg = be.getClass().getMethod("getConfig").invoke(be);
            Class<?> tt = Class.forName("mekanism.common.lib.transmitter.TransmissionType");
            Class<?> dt = Class.forName("mekanism.common.tile.component.config.DataType");
            Class<?> rs = Class.forName("mekanism.api.RelativeSide");
            Object item = Enum.valueOf((Class) tt, "ITEM"), energy = Enum.valueOf((Class) tt, "ENERGY");
            Object[][] plan = {{item, "INPUT", "LEFT"}, {item, "OUTPUT", "RIGHT"}, {energy, "INPUT", "TOP"}, {energy, "INPUT", "BACK"}};
            for (Object[] e : plan) {
                Object info = cfg.getClass().getMethod("getConfig", tt).invoke(cfg, e[0]);
                if (info == null) continue;
                Object side = Enum.valueOf((Class) rs, (String) e[2]);
                info.getClass().getMethod("setDataType", dt, rs).invoke(info, Enum.valueOf((Class) dt, (String) e[1]), side);
                cfg.getClass().getMethod("sideChanged", tt, rs).invoke(cfg, e[0], side);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger("mcautomation").warn("Mekanism side configuration not applied: {}", e.toString());
        }
    }

    /** Power for a machine: demo power blocks on top of it and behind it, when free. */
    private static void feed(DemoKit k, int x, int z) {
        k.power(x, 1, z);
        if (k.level.getBlockState(k.at(x, 0, z - 1)).isAir()) k.power(x, 0, z - 1);
    }

    /** Mekanism machines expose their item sides only once they have ticked: point the robots at the right faces then. */
    private static void reprobe(ServerLevel level, BlockPos ra, BlockPos rb, BlockPos chamber, BlockPos smelter, boolean press) {
        if (!(level.getBlockEntity(ra) instanceof com.jambonbeurre78.automation.robot.RobotBlockEntity a) || !(level.getBlockEntity(rb) instanceof com.jambonbeurre78.automation.robot.RobotBlockEntity b)) return;
        ItemStack ore = new ItemStack(Items.IRON_ORE);
        ItemStack dust = new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse("mekanism:dust_iron")).orElse(Items.IRON_NUGGET));
        var ca = a.cfg.copy();
        ca.points[1] = pt(chamber, faceIn(level, chamber, ore));
        ca.points[2] = pt(chamber, faceOut(level, chamber, ore));
        ca.points[3] = pt(smelter, faceIn(level, smelter, dust));
        a.setConfig(ca.save());
        var cb = b.cfg.copy();
        cb.points[0] = pt(smelter, faceOut(level, smelter, dust));
        b.setConfig(cb.save());
    }

    static DemoKit megaFactory(ServerLevel level, BlockPos at) throws Exception {
        built.clear();
        skipped.clear();
        DemoKit k = new DemoKit(level, at, "mega_factory", WIDTH, DEPTH);
        k.cabinet(ModuleKind.PSU, ModuleKind.CPU, ModuleKind.NET, ModuleKind.DI8, ModuleKind.DO8);
        k.cables(0, WIDTH);
        decor(k, new int[]{5, 8, 19}, new int[]{4, 9, 18}, 24);
        desk(k);
        stackLight(k, 24);
        boolean mek = loaded("mekanism"), create = loaded("create");
        if (!mek) skipped.add("mekanism");
        if (!create) skipped.add("create");
        if (!loaded("mekanismdieselgenerators")) skipped.add("mekanismdieselgenerators");
        else built.add("mekanismdieselgenerators:item_tube");
        // power: a Mekanism energy cube (creative if there is one); the robots and machines are fed by demo power blocks beside them
        Block cube = reg("mekanism:creative_energy_cube");
        if (cube == null) cube = reg("mekanism:ultimate_energy_cube");
        if (cube != null) {
            k.put(22, 0, 6, cube);
            built.add(BuiltInRegistries.BLOCK.getKey(cube).toString());
        } else if (mek) skipped.add("mekanism:creative_energy_cube");
        k.power(22, 0, 5);
        // raw chest, the processing stage (Mekanism enrichment chamber + energized smelter, else a blast furnace), RA between them
        var ore = chestAt(k, 3, 4, Blocks.SMOOTH_STONE);
        fill(ore, of(Items.IRON_ORE, 8));
        rawChest = k.at(3, 0, 4);
        Block chamber = mek ? machine(k, "mekanism:enrichment_chamber", 4, 5) : null;
        Block smelter = mek && chamber != null ? machine(k, "mekanism:energized_smelter", 6, 5) : null;
        boolean chain = chamber != null && smelter != null;
        BlockPos pChamber = k.at(4, 0, 5), pSmelter = k.at(6, 0, 5);
        int chamberIn = UP, chamberOut = DOWN, smelterIn = UP, smelterOut = DOWN;
        if (chain) {
            feed(k, 4, 5);
            feed(k, 6, 5);
        } else {
            if (chamber != null) k.put(4, 0, 5, Blocks.AIR);
            k.put(6, 0, 5, Blocks.BLAST_FURNACE.defaultBlockState().setValue(net.minecraft.world.level.block.BlastFurnaceBlock.FACING, Direction.SOUTH));
            if (level.getBlockEntity(pSmelter) instanceof AbstractFurnaceBlockEntity f) f.setItem(1, coal());
            built.add("minecraft:blast_furnace");
        }
        // press station (Create) between RB and the line, else RB puts straight on the line
        boolean press = false;
        if (create) {
            try {
                press = FactoryCreate.pressStation(level, k.at(10, 0, 5));
            } catch (RuntimeException | LinkageError e) {
                org.slf4j.LoggerFactory.getLogger("mcautomation").warn("Create press not usable: {}", e.toString());
            }
            if (press) {
                built.add("create:mechanical_press");
                built.add("create:creative_motor");
            } else skipped.add("create:mechanical_press");
        }
        line(k, 10, 17, 4);
        if (lineKind.equals("belts")) built.add("create:belt");
        BlockPos[] pal = new BlockPos[3];
        for (int i = 0; i < 3; i++) {
            chestAt(k, 19 + i, 5, i % 2 == 0 ? Blocks.WHITE_CONCRETE : Blocks.LIGHT_GRAY_CONCRETE);
            pal[i] = k.at(19 + i, 0, 5);
            pallets[i] = pal[i];
        }
        pallets[3] = null;
        // RA loads / transfers
        var a = new ArrayList<com.jambonbeurre78.automation.robot.RobotProgram.Step>();
        RobotConfig.Point[] aPts;
        if (chain) {
            aPts = new RobotConfig.Point[]{pt(rawChest, UP), pt(pChamber, chamberIn), pt(pChamber, chamberOut), pt(pSmelter, smelterIn)};
            a.add(st(Op.PICK_SKIP, 1, "minecraft:iron_ore", 4)); a.add(st(Op.PLACE, 2, "", 0)); a.add(st(Op.JUMP, 1, "", 0));
            a.add(st(Op.PICK_SKIP, 3, "", 0)); a.add(st(Op.PLACE, 4, "", 0)); a.add(st(Op.JUMP, 1, "", 0));
            a.add(st(Op.WAIT_TICKS, 20, "", 0)); a.add(st(Op.JUMP, 1, "", 0));
        } else {
            aPts = new RobotConfig.Point[]{pt(rawChest, UP), pt(pSmelter, UP)};
            a.add(st(Op.PICK, 1, "minecraft:iron_ore", 4)); a.add(st(Op.PLACE, 2, "", 0)); a.add(st(Op.WAIT_TICKS, 20, "", 0)); a.add(st(Op.JUMP, 1, "", 0));
        }
        robots[0] = placeRobot(k, 5, 4, "Feeder", 1, aPts, a.toArray(new com.jambonbeurre78.automation.robot.RobotProgram.Step[0])).getBlockPos();
        // RB unloads the smelter, through the press if there is one, onto the line
        var b = new ArrayList<com.jambonbeurre78.automation.robot.RobotProgram.Step>();
        RobotConfig.Point[] bPts;
        if (press) {
            bPts = new RobotConfig.Point[]{pt(pSmelter, smelterOut), pt(k.at(10, 0, 5), UP), pt(lineStart, UP)};
            // one ingot at a time: put it on the depot, wait for the press to make the sheet, take it to the line
            b.add(st(Op.PICK_SKIP, 1, "", 0)); b.add(st(Op.PLACE, 2, "", 0)); b.add(st(Op.JUMP, 6, "", 0));
            b.add(st(Op.WAIT_TICKS, 20, "", 0)); b.add(st(Op.JUMP, 1, "", 0));
            b.add(st(Op.PICK, 2, "create:iron_sheet", 0)); b.add(st(Op.PLACE, 3, "", 0)); b.add(st(Op.JUMP, 1, "", 0));
        } else {
            bPts = new RobotConfig.Point[]{pt(pSmelter, smelterOut), pt(lineStart, UP)};
            b.add(st(Op.PICK_SKIP, 1, "", 0)); b.add(st(Op.PLACE, 2, "", 0)); b.add(st(Op.JUMP, 1, "", 0));
            b.add(st(Op.WAIT_TICKS, 20, "", 0)); b.add(st(Op.JUMP, 1, "", 0));
        }
        if (chain) {
            BlockPos ra = robots[0], rb = k.at(8, 0, 3);
            boolean hasPress = press;
            CompleteDemo.later(10, () -> reprobe(level, ra, rb, pChamber, pSmelter, hasPress));
        }
        robots[1] = placeRobot(k, 8, 9, "Unloader", 2, bPts, b.toArray(new com.jambonbeurre78.automation.robot.RobotProgram.Step[0])).getBlockPos();
        robots[2] = placeRobot(k, 19, 18, "Palletizer", 3, new RobotConfig.Point[]{pt(lineEnd, UP), pt(pal[0], UP), pt(pal[1], UP), pt(pal[2], UP)},
                st(Op.PICK, 1, "", 1), st(Op.PLACE, 2, "", 0), st(Op.PICK, 1, "", 1), st(Op.PLACE, 3, "", 0),
                st(Op.PICK, 1, "", 1), st(Op.PLACE, 4, "", 0), st(Op.JUMP, 1, "", 0)).getBlockPos();
        robots[3] = null;
        k.program("mega_factory", "MEGA1");
        k.laptop(1, 2);
        k.hmi(12, 4, 3, DemoHmi.mega(), "MEGA_HMI");
        k.sign(1, 2, 6);
        k.sign(2, 5, 6);
        k.sign(3, 10, 6);
        k.sign(4, 13, 6);
        k.sign(5, 20, 6);
        k.sign(6, 24, 6);
        return k;
    }
}
