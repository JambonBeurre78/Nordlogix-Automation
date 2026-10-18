package com.jambonbeurre78.automation.demo;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.cabinet.Hardware;
import com.jambonbeurre78.automation.cabinet.ModuleKind;
import com.jambonbeurre78.automation.compat.ae2.Ae2Compat;
import com.jambonbeurre78.automation.plc.Operand;
import com.jambonbeurre78.automation.plc.Plc;
import com.jambonbeurre78.automation.plc.Templates;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

import java.util.ArrayList;
import java.util.List;

/** Ready-made kits for /mca demo: a chest with everything to build, the program already on the CPU. */
public final class Demos {
    private Demos() {}

    public static final List<String> NAMES = List.of("w50_kit", "refinery_plant");

    public static List<String> build(ServerLevel level, BlockPos at, String name) {
        if (name.equals("refinery_plant")) return RefineryPlantDemo.build(level, at);
        if (!name.equals("w50_kit")) return null;
        BlockPos p = at.north(2);
        level.setBlock(p, Blocks.CHEST.defaultBlockState(), Block.UPDATE_ALL);
        if (!(level.getBlockEntity(p) instanceof ChestBlockEntity chest)) return null;
        List<ItemStack> kit = new ArrayList<>();
        kit.add(new ItemStack(Automation.SECTION_ITEM.get(), 2));
        kit.add(new ItemStack(Automation.module(ModuleKind.PSU), 2));
        kit.add(w50Cpu());
        kit.add(new ItemStack(Automation.module(ModuleKind.DI8)));
        kit.add(new ItemStack(Automation.module(ModuleKind.DO8)));
        kit.add(new ItemStack(Automation.INPUT_ITEM.get(), 2));
        kit.add(new ItemStack(Automation.OUTPUT_ITEM.get(), 1));
        kit.add(new ItemStack(Ae2Compat.ADAPTER.get(), 8));
        kit.add(new ItemStack(Automation.LAPTOP_ITEM.get()));
        var cable = BuiltInRegistries.ITEM.get(ResourceLocation.parse("ae2:fluix_glass_cable"));
        kit.add(new ItemStack(cable, 64));
        kit.add(new ItemStack(cable, 64));
        for (int i = 0; i < kit.size(); i++) chest.setItem(i, kit.get(i));
        return List.of("Coffre pose au nord : armoire, CPU deja programme (W50 plant supervision), coupleurs et cables ME.",
                "Pose un coupleur sur chaque machine de la centrale (W50, separateur d'huile, purificateur, booster) : tant que",
                "l'automate tourne sans defaut, chaque machine surveillee marche 40 % mieux. I0 = marche, I1 = arret, Q0 = centrale en marche.");
    }

    /** A CPU card holding the plant program: start / stop with self-hold, named tags. */
    public static ItemStack w50Cpu() {
        Plc p = new Plc();
        p.noBlocks();
        Templates.load(p, 0);
        p.titles[0] = "W50 plant supervision: start / stop";
        p.tags.put(Operand.of(Operand.I, 0), new String[]{"Start", "start button"});
        p.tags.put(Operand.of(Operand.I, 1), new String[]{"Stop", "stop button (NC wiring)"});
        p.tags.put(Operand.of(Operand.Q, 0), new String[]{"Plant_on", "plant running, couplers supervise the machines"});
        ItemStack cpu = new ItemStack(Automation.module(ModuleKind.CPU));
        Hardware.writeProgram(cpu, p);
        return cpu;
    }
}
