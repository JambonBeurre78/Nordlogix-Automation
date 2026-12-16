package com.jambonbeurre78.automation.mfg;

import com.jambonbeurre78.automation.Automation;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import javax.annotation.Nullable;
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

    /** Sets the machine of the stack; a projection of another machine is dropped. */
    public static void setMachine(ItemStack s, String id) {
        CompoundTag t = s.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (!id.equals(t.getString("Machine"))) t.remove("Anchor");
        t.putString("Machine", id);
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
    }

    /** The plan of the stack: the machine with the hatch layout chosen in the plan screen (the default layout when none). */
    public static MfgPlan plan(ItemStack s) {
        String id = machine(s);
        CustomData d = s.get(DataComponents.CUSTOM_DATA);
        String code = d == null ? "" : d.copyTag().getCompound("Hatches").getString(id);
        return MfgPlan.of(id, code.isEmpty() ? null : code);
    }

    /** Turns one cell of the plan of the stack into a casing or a hatch (never the controller's). Returns false when the change is refused. */
    public static boolean setCell(ItemStack s, int cell, MfgPlan.Kind kind) {
        MfgPlan now = plan(s);
        MfgPlan next = now.with(cell, kind);
        if (next == now) return false;
        storeCode(s, now.layout.id, next.isCustom() ? next.code() : "");
        return true;
    }

    /** Puts the hatches of the machine back where the layout designed them. */
    public static void resetCells(ItemStack s) { storeCode(s, machine(s), ""); }

    private static void storeCode(ItemStack s, String machine, String code) {
        CompoundTag t = s.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        CompoundTag h = t.getCompound("Hatches");
        if (code.isEmpty()) h.remove(machine); else h.putString(machine, code);
        if (h.isEmpty()) t.remove("Hatches"); else t.put("Hatches", h);
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
    }

    /** Where the projected machine stands: its controller and the direction the controller faces. */
    public record Anchor(BlockPos ctrl, Direction facing) {}

    /** Farthest a player can stand from the projection to print it. */
    public static final double REACH = 24;

    @Nullable
    public static Anchor anchor(ItemStack s) {
        CustomData d = s.get(DataComponents.CUSTOM_DATA);
        if (d == null) return null;
        CompoundTag t = d.copyTag();
        if (!t.contains("Anchor")) return null;
        int[] a = t.getIntArray("Anchor");
        Direction f = Direction.byName(t.getString("Facing"));
        return a.length == 3 && f != null && f.getAxis().isHorizontal() ? new Anchor(new BlockPos(a[0], a[1], a[2]), f) : null;
    }

    public static void setAnchor(ItemStack s, @Nullable Anchor a) {
        CompoundTag t = s.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (a == null) { t.remove("Anchor"); t.remove("Facing"); }
        else { t.putIntArray("Anchor", new int[]{a.ctrl().getX(), a.ctrl().getY(), a.ctrl().getZ()}); t.putString("Facing", a.facing().getName()); }
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
    }

    /** Anchor of a machine whose front-bottom-centre cell is on {@code base}, the controller looking back at the player (like MDG's blueprint). */
    public static Anchor place(MbLayout l, BlockPos base, Direction look) {
        Direction f = look.getOpposite();
        BlockPos off = l.pos(BlockPos.ZERO, f, l.w / 2, 0, 0);
        return new Anchor(base.subtract(off), f);
    }

    /** Sets the machine of the plan in hand (main hand first). False for an unknown id or no plan in hand. */
    public static boolean select(Player player, String id) {
        if (!MbLayout.BY_ID.containsKey(id)) return false;
        ItemStack s = player.getMainHandItem().getItem() instanceof MfgPlanItem ? player.getMainHandItem() : player.getOffhandItem();
        if (!(s.getItem() instanceof MfgPlanItem)) return false;
        setMachine(s, id);
        player.displayClientMessage(Component.translatable("message.mcautomation.plan.machine", Component.translatable("gui.mcautomation.plan.machine." + id)), true);
        return true;
    }

    /** Sneak + click in the air: the next machine of the list. */
    public static void next(Player player) {
        ItemStack s = player.getMainHandItem().getItem() instanceof MfgPlanItem ? player.getMainHandItem() : player.getOffhandItem();
        if (!(s.getItem() instanceof MfgPlanItem)) return;
        int i = MbLayout.ORDER.indexOf(machine(s));
        select(player, MbLayout.ORDER.get((i + 1) % MbLayout.ORDER.size()));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack s = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) {
            if (!level.isClientSide) next(player);
        } else if (level.isClientSide) {
            Anchor a = anchor(s);
            com.jambonbeurre78.automation.client.MfgPlanScreen.open(machine(s), a == null ? null : a.ctrl(), a == null ? null : a.facing());
        }
        return InteractionResultHolder.sidedSuccess(s, level.isClientSide);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Level level = ctx.getLevel();
        Player player = ctx.getPlayer();
        ItemStack s = ctx.getItemInHand();
        BlockPos clicked = ctx.getClickedPos();
        if (player == null) return InteractionResult.PASS;
        if (player.isShiftKeyDown()) {
            if (!level.isClientSide) {
                setAnchor(s, null);
                player.displayClientMessage(Component.translatable("message.mcautomation.plan.cleared"), true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        // a controller: the plan screen opens on that machine and checks what is placed around it
        if (level.getBlockState(clicked).getBlock() instanceof ControllerBlock cb) {
            if (level.isClientSide) {
                com.jambonbeurre78.automation.client.MfgPlanScreen.open(cb.layout.id, clicked, level.getBlockState(clicked).getValue(FabBlock.FACING));
            } else {
                setMachine(s, cb.layout.id);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (anchor(s) == null) {
            MbLayout l = MbLayout.BY_ID.get(machine(s));
            BlockPos base = level.getBlockState(clicked).canBeReplaced() ? clicked : clicked.relative(ctx.getClickedFace());
            setAnchor(s, place(l, base, player.getDirection()));
            player.displayClientMessage(Component.translatable("message.mcautomation.plan.placed", Component.translatable("gui.mcautomation.plan.machine." + l.id)), true);
        } else {
            MfgPlanBuilder.startBuild(player, ctx.getHand());
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public Component getName(ItemStack s) {
        return Component.translatable(getDescriptionId(s), Component.translatable("gui.mcautomation.plan.machine." + machine(s)));
    }

    @Override
    public void appendHoverText(ItemStack s, TooltipContext ctx, java.util.List<Component> tip, net.minecraft.world.item.TooltipFlag flag) {
        MfgPlan plan = plan(s);
        if (plan == null) return;
        tip.add(Component.translatable("gui.mcautomation.plan.size", plan.layout.w, plan.layout.d, plan.layout.h).withStyle(ChatFormatting.GRAY));
        tip.add(Component.translatable("gui.mcautomation.plan.blocks", plan.total()).withStyle(ChatFormatting.DARK_GRAY));
        if (plan.isCustom()) tip.add(Component.translatable("gui.mcautomation.plan.custom").withStyle(ChatFormatting.DARK_AQUA));
    }
}
