package com.jambonbeurre78.automation.demo;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.cabinet.CabinetSectionBlock;
import com.jambonbeurre78.automation.cabinet.Hardware;
import com.jambonbeurre78.automation.cabinet.ModuleKind;
import com.jambonbeurre78.automation.plc.Plc;
import com.jambonbeurre78.automation.cabinet.SectionBlockEntity;
import com.jambonbeurre78.automation.io.IoBlock;
import com.jambonbeurre78.automation.io.MotorTerminalBlock;
import com.jambonbeurre78.automation.net.bus.FieldCableBlock;
import com.jambonbeurre78.automation.plc.Templates;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.neoforged.fml.ModList;

import static com.jambonbeurre78.automation.plc.Operand.*;

import java.util.ArrayList;
import java.util.List;

/**
 * Ready-made installations for /mca demo: a cabinet with its rack, a field cable fed by a creative power feed, field
 * modules, a program loaded and running. Everything is built north of the player (cabinet facing south, towards them).
 */
public final class Demos {
    private Demos() {}

    public static final List<String> NAMES = List.of("traffic_light", "conveyor", "mdg_motors", "refinery", "refinery_plant");

    static final class Site {
        final ServerLevel level;
        final BlockPos o;
        final List<BlockPos> cables = new ArrayList<>();

        Site(ServerLevel level, BlockPos o) {
            this.level = level;
            this.o = o;
        }

        BlockPos at(int x, int y, int z) {
            return o.offset(x, y, z);
        }

        void clear(int x0, int x1, int z0, int z1) {
            for (int x = x0; x <= x1; x++)
                for (int z = z0; z <= z1; z++)
                    for (int y = 0; y <= 5; y++) level.setBlock(at(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }

        /** n sections side by side along +x, front towards south, the head at x = 0. */
        SectionBlockEntity cabinet(int n) {
            for (int i = 0; i < n; i++) {
                BlockState s = Automation.SECTION.get().defaultBlockState().setValue(CabinetSectionBlock.FACING, Direction.SOUTH)
                        .setValue(CabinetSectionBlock.LEFT, i > 0).setValue(CabinetSectionBlock.RIGHT, i < n - 1);
                level.setBlock(at(i, 0, 0), s, Block.UPDATE_ALL);
                level.setBlock(at(i, 1, 0), s.setValue(CabinetSectionBlock.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_ALL);
            }
            return (SectionBlockEntity) level.getBlockEntity(at(0, 0, 0));
        }

        void mount(int section, ModuleKind... kinds) {
            SectionBlockEntity s = (SectionBlockEntity) level.getBlockEntity(at(section, 0, 0));
            for (int i = 0; i < kinds.length; i++) s.slots.setStackInSlot(i, new ItemStack(Automation.module(kinds[i])));
        }

        /** Field cable along the front (z = 1) from x0 to x1 with a creative power feed at its west end. */
        void cable(int x0, int x1) {
            for (int x = x0; x <= x1; x++) cableAt(at(x, 0, 1));
            level.setBlock(at(x0 - 1, 0, 1), Automation.POWER_FEED.get().defaultBlockState(), Block.UPDATE_ALL);
        }

        void cableAt(BlockPos p) {
            level.setBlock(p, Automation.FIELD_CABLE.get().defaultBlockState(), Block.UPDATE_ALL);
            cables.add(p);
        }

        /** Gives every cable the arms its neighbours call for (blocks set one after the other do not all see each other). */
        void connectCables() {
            for (BlockPos p : cables) {
                BlockState s = level.getBlockState(p);
                if (s.getBlock() instanceof FieldCableBlock c) level.setBlock(p, c.connect(s, level, p), Block.UPDATE_ALL);
            }
        }

        void io(int x, int z, boolean output, int channel) {
            level.setBlock(at(x, 0, z), (output ? Automation.OUTPUT.get() : Automation.INPUT.get()).defaultBlockState()
                    .setValue(IoBlock.CHANNEL, channel).setValue(IoBlock.FACING, Direction.SOUTH), Block.UPDATE_ALL);
        }

        void lever(int x, int z) {
            level.setBlock(at(x, 0, z), Blocks.LEVER.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.LeverBlock.FACE, net.minecraft.world.level.block.state.properties.AttachFace.FLOOR)
                    .setValue(net.minecraft.world.level.block.LeverBlock.FACING, Direction.SOUTH), Block.UPDATE_ALL);
        }

        void put(int x, int y, int z, Block b) {
            level.setBlock(at(x, y, z), b.defaultBlockState(), Block.UPDATE_ALL);
        }

        void terminal(int x, int z, int channel) {
            level.setBlock(at(x, 0, z), Automation.MOTOR_TERMINAL.get().defaultBlockState()
                    .setValue(MotorTerminalBlock.CHANNEL, channel).setValue(MotorTerminalBlock.FACING, Direction.SOUTH), Block.UPDATE_ALL);
        }

        /** Template program into the head, powered, running. */
        void run(SectionBlockEntity head, int template) {
            Templates.load(head.plc, template);
            head.energyIn.receiveEnergy(SectionBlockEntity.CAPACITY, false);
            head.programChanged();
            head.plc.running = true;
            head.sync();
        }
    }

    /** Builds the demo; returns the lines to tell the player, or null for an unknown demo. */
    public static List<String> build(ServerLevel level, BlockPos player, String name) {
        Site s = new Site(level, player.offset(0, 0, -7));
        return switch (name) {
            case "traffic_light" -> trafficLight(s);
            case "conveyor" -> conveyor(s);
            case "mdg_motors" -> mdgMotors(s);
            case "refinery" -> refinery(s);
            case "refinery_plant" -> RefineryPlantDemo.build(level, player);
            default -> null;
        };
    }

    private static List<String> trafficLight(Site s) {
        s.clear(-3, 14, 0, 6);
        SectionBlockEntity head = s.cabinet(1);
        s.mount(0, ModuleKind.PSU, ModuleKind.CPU, ModuleKind.DI8, ModuleKind.DO8);
        s.cable(-1, 9);
        s.io(3, 2, false, 0);
        s.lever(3, 3);
        Block[] wool = {Blocks.LIME_WOOL, Blocks.YELLOW_WOOL, Blocks.RED_WOOL};
        for (int i = 0; i < 3; i++) {
            s.io(5 + 2 * i, 2, true, i);
            s.put(5 + 2 * i, 0, 3, Blocks.REDSTONE_LAMP);
            s.put(5 + 2 * i, 1, 3, wool[i]);
        }
        s.connectCables();
        s.run(head, 2);
        return List.of("Feu tricolore : leve I0 (devant le module vert, a gauche) = marche.",
                "Vert 5 s, orange 2 s, rouge 5 s. Clic droit sur l'armoire > Programme pour voir l'echelle, ou pose le PC portable sur le cable.");
    }

    private static List<String> conveyor(Site s) {
        s.clear(-3, 14, 0, 8);
        SectionBlockEntity head = s.cabinet(2);
        s.mount(0, ModuleKind.PSU, ModuleKind.CPU, ModuleKind.DI8, ModuleKind.DO8);
        s.mount(1, ModuleKind.VFD);
        s.cable(-1, 12);
        for (int i = 0; i < 3; i++) {
            s.io(3 + 2 * i, 2, false, i);
            s.lever(3 + 2 * i, 3);
        }
        s.io(10, 2, true, 0);
        s.put(10, 0, 3, Blocks.REDSTONE_LAMP);
        s.terminal(8, 2, 0);
        boolean create = ModList.get().isLoaded("create");
        if (create) {
            placeBlock(s, 8, 3, "create:creative_motor", "facing", "south");
            placeBlock(s, 8, 4, "create:shaft", "axis", "z");
            placeBlock(s, 8, 5, "create:shaft", "axis", "z");
            placeBlock(s, 8, 6, "create:encased_fan", "facing", "south");
        }
        s.connectCables();
        s.run(head, 4);
        return List.of("Convoyeur : leves I0 = marche, I1 = arret, I2 = vitesse rapide ; lampe = D0 tourne.",
                create ? "La borne moteur (D0) regle la vitesse du moteur Create devant elle."
                        : "Sans Create : la borne moteur sort un signal redstone proportionnel a la vitesse.");
    }

    private static void placeBlock(Site s, int x, int z, String block, String prop, String value) {
        Block b = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(block));
        BlockState st = b.defaultBlockState();
        var p = b.getStateDefinition().getProperty(prop);
        if (p != null) st = withValue(st, p, value);
        s.level.setBlock(s.at(x, 0, z), st, Block.UPDATE_ALL);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static BlockState withValue(BlockState st, net.minecraft.world.level.block.state.properties.Property p, String value) {
        java.util.Optional<?> v = p.getValue(value);
        return v.isPresent() ? st.setValue(p, (Comparable) v.get()) : st;
    }

    /** Three small three-phase motors of Mekanism Diesel Generators (1, 2, 3 blocks long), each on its own drive. */
    private static List<String> mdgMotors(Site s) {
        if (!ModList.get().isLoaded("mekanismdieselgenerators") || !ModList.get().isLoaded("create"))
            return List.of("Cette demo demande Mekanism Diesel Generators et Create.");
        s.clear(-3, 22, 0, 8);
        SectionBlockEntity head = s.cabinet(2);
        s.mount(0, ModuleKind.PSU, ModuleKind.CPU, ModuleKind.DI8, ModuleKind.DO8);
        s.mount(1, ModuleKind.VFD, ModuleKind.VFD, ModuleKind.VFD, ModuleKind.PSU);
        s.cable(-1, 20);
        // I0 start, I1 stop, I2 fast, Q0 lamp
        for (int i = 0; i < 3; i++) {
            s.io(3 + 2 * i, 2, false, i);
            s.lever(3 + 2 * i, 3);
        }
        s.io(9, 2, true, 0);
        s.put(9, 0, 3, Blocks.REDSTONE_LAMP);
        // drive ends at x = 12, 16, 20 (lengths 1, 2, 3); shaft east, body to the west; terminal north, power feed south
        int[] drive = {12, 16, 20};
        for (int k = 0; k < 3; k++) {
            int x = drive[k], len = k + 1;
            s.terminal(x, 2, k);
            placeSmallMotor(s, x, 3, len);
            s.put(x, 0, 4, Automation.POWER_FEED.get());
            placeBlock(s, x + 1, 3, "create:shaft", "axis", "x");
            placeBlock(s, x + 2, 3, "create:encased_fan", "facing", "east");
        }
        s.connectCables();
        // program: I0 start / I1 stop with self-hold on M0, the three drives run on M0, I2 selects speed 2, Q0 = D0 running
        var p = head.plc;
        p.clearProgram();
        Plc.cellRow(p, 0, 0, Plc.NO, of(I, 0), Plc.NC, of(I, 1));
        Plc.cellRow(p, 0, 1, Plc.NO, of(M, 0), Plc.NC, of(I, 1));
        Plc.cellOut(p, 0, Plc.COIL, of(M, 0), 0);
        for (int k = 0; k < 3; k++) {
            Plc.cellRow(p, 1 + k, 0, Plc.NO, of(M, 0));
            Plc.cellOut(p, 1 + k, Plc.COIL, of(D, k), 0);
            Plc.cellRow(p, 4 + k, 0, Plc.NO, of(I, 2));
            Plc.cellOut(p, 4 + k, Plc.COIL, of(S, k), 0);
        }
        Plc.cellRow(p, 7, 0, Plc.NO, of(D, 0));
        Plc.cellOut(p, 7, Plc.COIL, of(Q, 0), 0);
        // speeds: the longer the motor, the faster (rpm), speed 2 = full
        int[][] speeds = {{64, 128}, {128, 192}, {192, 256}};
        for (int k = 0; k < 3; k++) {
            var vfd = head.slots == null ? null : ((SectionBlockEntity) s.level.getBlockEntity(s.at(1, 0, 0))).slots.getStackInSlot(k);
            Hardware.setDriveParam(vfd, Hardware.SPEED1, speeds[k][0]);
            Hardware.setDriveParam(vfd, Hardware.SPEED2, speeds[k][1]);
        }
        head.energyIn.receiveEnergy(SectionBlockEntity.CAPACITY, false);
        head.programChanged();
        p.running = true;
        head.sync();
        return List.of("3 petits moteurs MDG (1, 2 et 3 blocs) pilotes par les variateurs D0, D1, D2 via des bornes moteur.",
                "Leves I0 = marche, I1 = arret, I2 = grande vitesse. Vitesses 1 : 64 / 128 / 192 tr/min, vitesse 2 : 128 / 192 / 256 (a regler dans le programme de l'armoire).");
    }

    /** Refinery start-up sequence (resources/mcautomation_ai/examples/refinery_startup.json): 4 drives, 2 FE units, alarm. */
    private static List<String> refinery(Site s) {
        boolean mdg = ModList.get().isLoaded("mekanismdieselgenerators") && ModList.get().isLoaded("create");
        s.clear(-3, 24, 0, 8);
        SectionBlockEntity head = s.cabinet(2);
        s.mount(0, ModuleKind.PSU, ModuleKind.CPU, ModuleKind.DI8, ModuleKind.DO8);
        s.mount(1, ModuleKind.VFD, ModuleKind.VFD, ModuleKind.VFD, ModuleKind.VFD, ModuleKind.PSU);
        s.cable(-1, 22);
        // I0 start, I1 stop, I2 ESD, I3 product tank full
        for (int i = 0; i < 4; i++) {
            s.io(3 + 2 * i, 2, false, i);
            s.lever(3 + 2 * i, 3);
        }
        // Q0 furnace, Q1 column, Q2 alarm, Q3 all running
        Block[] wool = {Blocks.ORANGE_WOOL, Blocks.LIGHT_BLUE_WOOL, Blocks.RED_WOOL, Blocks.LIME_WOOL};
        for (int i = 0; i < 4; i++) {
            s.io(13 + 2 * i, 2, true, i);
            s.put(13 + 2 * i, 0, 3, Blocks.REDSTONE_LAMP);
            s.put(13 + 2 * i, 1, 3, wool[i]);
        }
        // drives: terminal at z = 5, small motor behind it (MDG + Create) or a lamp
        int[] len = {3, 2, 2, 1};
        for (int k = 0; k < 4; k++) {
            int x = 3 + 4 * k;
            s.terminal(x, 5, k);
            if (mdg) {
                placeSmallMotor(s, x, 6, len[k]);
                s.put(x, 0, 7, Automation.POWER_FEED.get());
                placeBlock(s, x + 1, 6, "create:shaft", "axis", "x");
            } else s.put(x, 0, 6, Blocks.REDSTONE_LAMP);
        }
        s.connectCables();
        try {
            String text = new String(Demos.class.getResourceAsStream("/mcautomation_ai/examples/refinery_startup.json").readAllBytes(),
                    java.nio.charset.StandardCharsets.UTF_8);
            head.plc.loadProgram(com.jambonbeurre78.automation.station.ProjectFile.read(text).programTag());
        } catch (Exception e) {
            return List.of("Demo raffinerie : programme illisible (" + e.getMessage() + ").");
        }
        for (int k = 0; k < 4; k++) {
            ItemStack vfd = ((SectionBlockEntity) s.level.getBlockEntity(s.at(1, 0, 0))).slots.getStackInSlot(k);
            Hardware.setDriveParam(vfd, Hardware.SPEED1, 256);
            Hardware.setDriveParam(vfd, Hardware.SPEED2, 256);
            Hardware.setDriveParam(vfd, Hardware.RAMP, 100);
        }
        head.energyIn.receiveEnergy(SectionBlockEntity.CAPACITY, false);
        head.programChanged();
        head.plc.running = true;
        head.sync();
        return List.of("Raffinerie, sequence de demarrage : leviers I0 = marche, I1 = arret, I2 = arret d'urgence, I3 = bac plein.",
                "Pompe brut D0, puis separateur D1 (+3 s), four Q0 et refroidisseur D2 (+5 s), colonne Q1 et pompe a vide D3 (+8 s) ; Q3 = tout tourne, Q2 = alarme.",
                "Le programme est dans le jar (mcautomation_ai/examples/refinery_startup.json) : branche D0..D3 sur les moteurs de ta raffinerie MDG, Q0/Q1 sur ses interrupteurs.");
    }

    private static void placeSmallMotor(Site s, int x, int z, int length) {
        Direction facing = Direction.EAST;
        Block drive = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("mekanismdieselgenerators:small_motor_" + length));
        Block body = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("mekanismdieselgenerators:small_motor_body"));
        BlockState ds = drive.defaultBlockState();
        var f = drive.getStateDefinition().getProperty("facing");
        if (f != null) ds = withValue(ds, f, "east");
        s.level.setBlock(s.at(x, 0, z), ds, Block.UPDATE_ALL);
        for (int k = 1; k < length; k++) {
            BlockState bs = body.defaultBlockState();
            bs = withValue(bs, body.getStateDefinition().getProperty("facing"), "east");
            bs = withValue(bs, body.getStateDefinition().getProperty("size"), String.valueOf(length));
            bs = withValue(bs, body.getStateDefinition().getProperty("part"), String.valueOf(k));
            s.level.setBlock(s.at(x - k, 0, z), bs, Block.UPDATE_ALL);
        }
    }
}
