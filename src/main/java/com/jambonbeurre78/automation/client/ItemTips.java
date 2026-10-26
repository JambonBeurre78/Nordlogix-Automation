package com.jambonbeurre78.automation.client;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.cabinet.RackModuleItem;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/**
 * Tooltips of every item of the mod: what it does, always; its power draw and channels while Shift is held. The lines are
 * tip.mcautomation.&lt;item&gt;.what / .power / .channels (rack modules: the .desc line, the supply / draw in amperes and
 * .channels).
 */
@EventBusSubscriber(modid = Automation.MODID, value = Dist.CLIENT)
public final class ItemTips {
    private ItemTips() {}

    @SubscribeEvent
    public static void tooltip(ItemTooltipEvent e) {
        var key = BuiltInRegistries.ITEM.getKey(e.getItemStack().getItem());
        if (!key.getNamespace().equals(Automation.MODID)) return;
        String id = key.getPath();
        var tip = e.getToolTip();
        if (e.getItemStack().getItem() instanceof RackModuleItem m) {
            tip.add(Component.translatable("item.mcautomation.module_" + m.kind.id + ".desc").withStyle(ChatFormatting.GRAY));
            if (!Screen.hasShiftDown()) {
                tip.add(Component.translatable("tooltip.mcautomation.shift").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
                return;
            }
            tip.add(m.kind.supply > 0 ? Component.translatable("tooltip.mcautomation.supply", m.kind.supply).withStyle(ChatFormatting.DARK_GREEN)
                    : Component.translatable("tooltip.mcautomation.draw", m.kind.draw).withStyle(ChatFormatting.GOLD));
            tip.add(Component.translatable("tooltip.mcautomation.channels_label", Component.translatable("tip.mcautomation.module_" + m.kind.id + ".channels"))
                    .withStyle(ChatFormatting.AQUA));
            return;
        }
        String base = "tip.mcautomation." + id;
        if (!I18n.exists(base + ".what")) return;
        tip.add(Component.translatable(base + ".what").withStyle(ChatFormatting.GRAY));
        if (!Screen.hasShiftDown()) {
            tip.add(Component.translatable("tooltip.mcautomation.shift").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
            return;
        }
        tip.add(Component.translatable("tooltip.mcautomation.power_label", Component.translatable(base + ".power")).withStyle(ChatFormatting.GOLD));
        tip.add(Component.translatable("tooltip.mcautomation.channels_label", Component.translatable(base + ".channels")).withStyle(ChatFormatting.AQUA));
    }
}
