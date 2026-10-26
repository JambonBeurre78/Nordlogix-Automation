package com.jambonbeurre78.automation.electrotech;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;

/**
 * The crimping pliers: click a terminal, then another one, to run a wire between them (it uses a wire item of the chosen
 * colour). Sneak + click on a terminal cuts the newest wire on it; sneak + click on a device takes it off its place.
 * Right click in the air: next wire colour; sneak + right click in the air: switches to the tester (shows live / 0 V / floating
 * and lights the whole circuit of the terminal you click) and back.
 */
public class WiringToolItem extends Item {
    public WiringToolItem(Properties p) {
        super(p.stacksTo(1));
    }

    public static int color(ItemStack s) {
        return Math.floorMod(tag(s).getInt("Color"), 4);
    }

    public static boolean tester(ItemStack s) {
        return tag(s).getBoolean("Tester");
    }

    /** The terminal clicked first: {host position (long), device id, terminal}, or null. */
    @Nullable
    public static long[] pending(ItemStack s) {
        CompoundTag t = tag(s);
        return t.contains("Pending") ? t.getLongArray("Pending") : null;
    }

    public static void setPending(ItemStack s, @Nullable long[] p) {
        CustomData.update(DataComponents.CUSTOM_DATA, s, t -> {
            if (p == null) t.remove("Pending");
            else t.putLongArray("Pending", p);
        });
    }

    private static CompoundTag tag(ItemStack s) {
        CustomData d = s.get(DataComponents.CUSTOM_DATA);
        return d == null ? new CompoundTag() : d.copyTag();
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack s = player.getItemInHand(hand);
        if (level.isClientSide) return InteractionResultHolder.success(s);
        setPending(s, null);
        if (player.isShiftKeyDown()) {
            boolean t = !tester(s);
            CustomData.update(DataComponents.CUSTOM_DATA, s, tag -> tag.putBoolean("Tester", t));
            player.displayClientMessage(Component.translatable(t ? "electrotech.tool.tester" : "electrotech.tool.wiring"), true);
        } else {
            int c = (color(s) + 1) % 4;
            CustomData.update(DataComponents.CUSTOM_DATA, s, tag -> tag.putInt("Color", c));
            player.displayClientMessage(Component.translatable("electrotech.tool.color", Component.translatable("electrotech.color." + com.jambonbeurre78.automation.electrotech.core.Wire.COLOR_NAME[c])), true);
        }
        return InteractionResultHolder.consume(s);
    }
}
