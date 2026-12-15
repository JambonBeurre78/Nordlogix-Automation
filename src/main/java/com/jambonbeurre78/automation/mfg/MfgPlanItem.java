package com.jambonbeurre78.automation.mfg;

import com.jambonbeurre78.automation.Automation;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * Machine plan. One item for the 8 machining multiblocks, the machine is chosen in its screen and kept in the stack (custom data "Machine").
 * Right click in the air: the plan screen. Right click a controller: the screen opens on that machine and checks the blocks placed around
 * it (placed / missing / wrong, per layer), and the missing cells are outlined in the world while the plan is held and the controller looked at.
 * The structure itself comes from {@link MfgPlan}.
 */
public class MfgPlanItem extends Item {
    public static final DeferredItem<MfgPlanItem> PLAN = Automation.ITEMS.register("mfg_plan", () -> new MfgPlanItem(new Item.Properties().stacksTo(1)));

    public MfgPlanItem(Properties p) {
        super(p);
    }

    /** Forces the class (and so the registration above) to load before the item register is attached to the mod bus. */
    public static void touch() {}

    public static String machine(ItemStack s) {
        CustomData d = s.get(DataComponents.CUSTOM_DATA);
        String id = d == null ? "" : d.copyTag().getString("Machine");
        return MbLayout.BY_ID.containsKey(id) ? id : MbLayout.ORDER.get(0);
    }

    public static void setMachine(ItemStack s, String id) {
        CompoundTag t = s.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        t.putString("Machine", id);
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
    }

    /** Sets the machine of the plan in hand (main hand first). False for an unknown id or no plan in hand. */
    public static boolean select(Player player, String id) {
        if (!MbLayout.BY_ID.containsKey(id)) return false;
        ItemStack s = player.getMainHandItem().getItem() instanceof MfgPlanItem ? player.getMainHandItem() : player.getOffhandItem();
        if (!(s.getItem() instanceof MfgPlanItem)) return false;
        setMachine(s, id);
        return true;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack s = player.getItemInHand(hand);
        if (level.isClientSide) com.jambonbeurre78.automation.client.MfgPlanScreen.open(machine(s), null, null);
        return InteractionResultHolder.sidedSuccess(s, level.isClientSide);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Level level = ctx.getLevel();
        if (!(level.getBlockState(ctx.getClickedPos()).getBlock() instanceof ControllerBlock cb)) return InteractionResult.PASS;
        if (level.isClientSide) {
            com.jambonbeurre78.automation.client.MfgPlanScreen.open(cb.layout.id, ctx.getClickedPos(),
                    level.getBlockState(ctx.getClickedPos()).getValue(FabBlock.FACING));
        } else {
            setMachine(ctx.getItemInHand(), cb.layout.id);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public Component getName(ItemStack s) {
        return Component.translatable(getDescriptionId(s), Component.translatable("gui.mcautomation.plan.machine." + machine(s)));
    }

    @Override
    public void appendHoverText(ItemStack s, TooltipContext ctx, java.util.List<Component> tip, net.minecraft.world.item.TooltipFlag flag) {
        MfgPlan plan = MfgPlan.of(machine(s));
        if (plan == null) return;
        tip.add(Component.translatable("gui.mcautomation.plan.size", plan.layout.w, plan.layout.d, plan.layout.h).withStyle(ChatFormatting.GRAY));
        tip.add(Component.translatable("gui.mcautomation.plan.blocks", plan.total()).withStyle(ChatFormatting.DARK_GRAY));
    }
}
