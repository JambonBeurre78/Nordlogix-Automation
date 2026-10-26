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
        // what it does, its draw and channels: client/ItemTips (Shift for the details)
        if (kind == ModuleKind.CPU && Hardware.hasProgram(stack))
            tip.add(Component.translatable("tooltip.mcautomation.program").withStyle(ChatFormatting.AQUA));
    }
}
