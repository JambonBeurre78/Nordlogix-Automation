package com.jambonbeurre78.automation.cabinet;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** A rack module (power supply, CPU, I/O card, drive), installed in a cabinet section from the rack screen. */
public class RackModuleItem extends Item {
    public final ModuleKind kind;

    public RackModuleItem(Properties p, ModuleKind kind) {
        super(p.stacksTo(16));
        this.kind = kind;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.translatable("item.mcautomation.module_" + kind.id + ".desc").withStyle(ChatFormatting.GRAY));
        if (kind.supply > 0) tip.add(Component.translatable("tooltip.mcautomation.supply", kind.supply).withStyle(ChatFormatting.DARK_GREEN));
        else tip.add(Component.translatable("tooltip.mcautomation.draw", kind.draw).withStyle(ChatFormatting.DARK_GRAY));
        if (kind == ModuleKind.CPU && Hardware.hasProgram(stack))
            tip.add(Component.translatable("tooltip.mcautomation.program").withStyle(ChatFormatting.AQUA));
    }
}
