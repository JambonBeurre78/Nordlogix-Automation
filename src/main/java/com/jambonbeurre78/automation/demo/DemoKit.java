package com.jambonbeurre78.automation.demo;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.cabinet.CabinetSectionBlock;
import com.jambonbeurre78.automation.cabinet.ModuleKind;
import com.jambonbeurre78.automation.cabinet.SectionBlockEntity;
import com.jambonbeurre78.automation.hmi.HmiPanelBlock;
import com.jambonbeurre78.automation.hmi.HmiPanelBlockEntity;
import com.jambonbeurre78.automation.io.AnalogBlock;
import com.jambonbeurre78.automation.io.IoBlock;
import com.jambonbeurre78.automation.plc.Plc;
import com.jambonbeurre78.automation.station.LaptopBlockEntity;
import com.jambonbeurre78.automation.station.ProjectFile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.entity.SignText;

import javax.annotation.Nullable;
import java.nio.charset.StandardCharsets;

/**
 * The building blocks of the lesson demos. Local coordinates: x east, y up (0 = the player's feet), z south; the cabinet is at
 * z = 0 facing south, the ME cable row at z = 1, the field modules at z = 2, buttons / levers at z = 3, step signs at z = 4
 * and the player stands at z = 6. Only the demo footprint is cleared (air above, a floor of smooth stone below).
 */
final class DemoKit {
    final ServerLevel level;
    final String demo;
    final BlockPos o;
    @Nullable
    SectionBlockEntity head;
    @Nullable
    LaptopBlockEntity laptop;
    @Nullable
    Plc program;
    int width;

    DemoKit(ServerLevel level, BlockPos at, String demo, int width) {
        this(level, at, demo, width, 5);
    }

    /** A demo whose footprint is `depth` deep (z = 0..depth): the origin is set back so that the player at `at` stands just in front of it. */
    DemoKit(ServerLevel level, BlockPos at, String demo, int width, int depth) {
        this.level = level;
        this.demo = demo;
        this.width = width;
        this.o = at.offset(-width / 2, 0, -depth - 1);
        for (int x = -2; x <= width + 2; x++)
            for (int z = -2; z <= depth; z++) {
                for (int y = 0; y <= 6; y++) level.setBlock(at(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                level.setBlock(at(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
    }

    BlockPos at(int x, int y, int z) { return o.offset(x, y, z); }

    void put(int x, int y, int z, BlockState s) { level.setBlock(at(x, y, z), s, Block.UPDATE_ALL); }

    void put(int x, int y, int z, Block b) { put(x, y, z, b.defaultBlockState()); }

    // ---- the rack
    /** One cabinet section at x = 0 with these modules, fed by a demo power block on its west side. */
    SectionBlockEntity cabinet(ModuleKind... kinds) {
        BlockState st = Automation.SECTION.get().defaultBlockState().setValue(CabinetSectionBlock.FACING, Direction.SOUTH)
                .setValue(CabinetSectionBlock.LEFT, false).setValue(CabinetSectionBlock.RIGHT, false);
        put(0, 0, 0, st);
        put(0, 1, 0, st.setValue(CabinetSectionBlock.HALF, DoubleBlockHalf.UPPER));
        head = (SectionBlockEntity) level.getBlockEntity(at(0, 0, 0));
        for (int i = 0; i < kinds.length; i++) head.slots.setStackInSlot(i, new ItemStack(Automation.module(kinds[i])));
        power(-1, 0, 0);
        return head;
    }

    void power(int x, int y, int z) { put(x, y, z, Automation.DEMO_POWER.get()); }

    /** ME cables along the cable row (z = 1). */
    void cables(int x0, int x1) {
        for (int x = x0; x <= x1; x++) RefineryPlantDemo.meCable(level, at(x, 0, 1));
    }

    void cable(int x, int y, int z) { RefineryPlantDemo.meCable(level, at(x, y, z)); }

    // ---- field devices
    void input(int x, int channel) {
        put(x, 0, 2, Automation.INPUT.get().defaultBlockState().setValue(IoBlock.CHANNEL, channel).setValue(IoBlock.FACING, Direction.SOUTH));
    }

    void output(int x, int channel) {
        put(x, 0, 2, Automation.OUTPUT.get().defaultBlockState().setValue(IoBlock.CHANNEL, channel).setValue(IoBlock.FACING, Direction.SOUTH));
    }

    void analog(int x, int y, int channel, boolean out) {
        put(x, y, 2, (out ? Automation.ANALOG_OUT : Automation.ANALOG_IN).get().defaultBlockState()
                .setValue(AnalogBlock.CHANNEL, channel).setValue(AnalogBlock.FACING, Direction.SOUTH));
    }

    /** A stone button on a coloured floor tile, right in front of the input module at x. */
    void button(int x, Block tile) {
        put(x, -1, 3, tile);
        put(x, 0, 3, Blocks.STONE_BUTTON.defaultBlockState().setValue(ButtonBlock.FACE, AttachFace.FLOOR).setValue(ButtonBlock.FACING, Direction.SOUTH));
    }

    void lever(int x, Block tile, boolean on) {
        put(x, -1, 3, tile);
        put(x, 0, 3, Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR).setValue(LeverBlock.FACING, Direction.SOUTH)
                .setValue(LeverBlock.POWERED, on));
    }

    /** A redstone lamp on top of the output module at x, with a coloured cap saying what it means. */
    void lamp(int x, Block cap) {
        put(x, 1, 2, Blocks.REDSTONE_LAMP);
        put(x, 2, 2, cap);
    }

    BlockPos buttonPos(int x) { return at(x, 0, 3); }

    // ---- signs
    /** Step sign n of this demo at (x, z): "Step n" and the three lines demo.mcautomation.<demo>.sign<n>.l1..l3. */
    void sign(int n, int x, int z) {
        BlockPos p = at(x, 0, z);
        level.setBlock(p, Blocks.OAK_SIGN.defaultBlockState().setValue(StandingSignBlock.ROTATION, 0), Block.UPDATE_ALL);
        if (!(level.getBlockEntity(p) instanceof SignBlockEntity sign)) return;
        SignText t = new SignText().setMessage(0, Component.translatable("demo.mcautomation.sign.step", n).withStyle(net.minecraft.ChatFormatting.BOLD));
        for (int i = 1; i <= 3; i++) t = t.setMessage(i, Component.translatable("demo.mcautomation." + demo + ".sign" + n + ".l" + i));
        sign.setText(t, true);
        sign.setWaxed(true);
        sign.setChanged();
        level.sendBlockUpdated(p, level.getBlockState(p), level.getBlockState(p), Block.UPDATE_ALL);
    }

    // ---- laptop, HMI, program
    /** The laptop at (x, z) with the demo project open (an empty project when there is no program). */
    void laptop(int x, int z) {
        BlockPos p = at(x, 0, z);
        level.setBlock(p, Automation.LAPTOP.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH), Block.UPDATE_ALL);
        laptop = (LaptopBlockEntity) level.getBlockEntity(p);
        if (program != null && laptop != null) {
            laptop.project.copyProgramFrom(program);
            laptop.setChanged();
            laptop.sync();
        }
    }

    /** cols x rows HMI panels on the wall at z = 0 from x0, bottom row at y = 1, a pedestal and a cable under the first column. */
    @Nullable
    HmiPanelBlockEntity hmi(int x0, int cols, int rows, CompoundTag cfg, String name) {
        for (int c = 0; c < cols; c++) {
            put(x0 + c, 0, 0, Blocks.POLISHED_ANDESITE);
            for (int y = 1; y <= rows; y++)
                put(x0 + c, y, 0, Automation.HMI_PANEL.get().defaultBlockState().setValue(HmiPanelBlock.FACING, Direction.SOUTH));
            for (int y = 0; y <= rows + 1; y++) put(x0 + c, y, -1, Blocks.POLISHED_ANDESITE);
        }
        // the cable of the cable row goes up to the pedestal's front: the panels join the network through the cell below the first one
        put(x0, 0, 0, Blocks.AIR);
        cable(x0, 0, 0);
        if (level.getBlockEntity(at(x0, rows, 0)) instanceof HmiPanelBlockEntity p) {
            HmiPanelBlockEntity m = p.master();
            m.setConfig(cfg);
            m.setName(name);
            return m;
        }
        return null;
    }

    /** Loads a project resource (mcautomation_ai/demos/<name>.json) onto the CPU, in RUN. */
    void program(String resource, @Nullable String plcName) throws Exception {
        LessonView.used = false;
        if (!LessonView.view.equals("st") && DemoKit.class.getResource("/mcautomation_ai/demos/" + resource + "_" + LessonView.view + ".json") != null) {
            resource = resource + "_" + LessonView.view;
            LessonView.used = true;
        }
        String text = new String(DemoKit.class.getResourceAsStream("/mcautomation_ai/demos/" + resource + ".json").readAllBytes(), StandardCharsets.UTF_8);
        program = ProjectFile.read(text);
        head.plc.loadProgram(program.programTag());
        if (plcName != null) head.setPlcName(plcName);
        head.programChanged();
        head.plc.running = true;
        head.sync();
    }
}
