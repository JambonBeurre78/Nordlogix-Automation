package com.jambonbeurre78.automation.mfg;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;
import java.util.Set;

/**
 * A USB key holding part programs for one kind of machine (turning a shaft, routing a board...). A machine only runs the recipes
 * whose program is on its key. The keys can be copied with a blank key (shapeless recipe), are found in village chests and, being
 * the tutorial of the process, list the real parameters of each program in their tooltip.
 */
public class ProgramKeyItem extends Item {
    public final MachineKind kind;
    public final Set<String> programs;

    public ProgramKeyItem(Properties p, MachineKind kind, Set<String> programs) {
        super(p.stacksTo(16));
        this.kind = kind;
        this.programs = programs;
    }

    public boolean has(String program) { return programs.contains(program); }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.translatable("tooltip.mcautomation.key.machine", Component.translatable("block.mcautomation." + kind.blockId)).withStyle(net.minecraft.ChatFormatting.GRAY));
        for (String p : programs) {
            tip.add(Component.translatable("program.mcautomation." + p).withStyle(net.minecraft.ChatFormatting.YELLOW));
            tip.add(Component.translatable("program.mcautomation." + p + ".params").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
        }
    }
}
