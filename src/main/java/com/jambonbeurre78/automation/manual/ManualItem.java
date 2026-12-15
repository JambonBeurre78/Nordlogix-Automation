package com.jambonbeurre78.automation.manual;

import com.jambonbeurre78.automation.Automation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.registries.DeferredItem;

/** The Nordlogix manual: right click opens the chapter screen (client only, no data kept in the stack). */
public class ManualItem extends Item {
    public static final DeferredItem<ManualItem> MANUAL = Automation.ITEMS.register("manual", () -> new ManualItem(new Item.Properties().stacksTo(1)));

    public ManualItem(Properties p) {
        super(p);
    }

    /** Forces the class (and so the registration above) to load before the item register is attached to the mod bus. */
    public static void touch() {}

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack s = player.getItemInHand(hand);
        if (level.isClientSide) com.jambonbeurre78.automation.client.ManualScreen.open();
        return InteractionResultHolder.sidedSuccess(s, level.isClientSide);
    }
}
