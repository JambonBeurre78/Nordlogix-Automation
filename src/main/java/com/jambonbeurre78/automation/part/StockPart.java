package com.jambonbeurre78.automation.part;

import appeng.api.parts.IPartItem;
import appeng.api.parts.IPartModel;
import appeng.parts.PartModel;
import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.net.bus.PatchCabinetBlockEntity;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * The ME stock reader: on the cable of an automation sub-network, it gives the cabinet the stock of up to 8 items of the ME network
 * the patch cabinet is plugged into (%MW8..%MW15). Sneak + right click with an item watches it, sneak + empty hand forgets them
 * all, right click lists the stocks.
 */
public class StockPart extends AutoPart {
    public static final int WORDS = 8;
    public static final ResourceLocation MODEL_ID = Automation.id("block/part/stock_0_0");
    private static final IPartModel MODEL = new PartModel(MODEL_ID);
    private final List<Item> watched = new ArrayList<>();

    public StockPart(IPartItem<?> item) {
        super(item, "stock_reader");
    }

    @Override
    public IPartModel getStaticModels() {
        return MODEL;
    }

    public static ResourceLocation[] models() {
        return new ResourceLocation[]{MODEL_ID};
    }

    private long stock(int i) {
        var grid = getMainNode().getGrid();
        if (grid == null || i >= watched.size()) return 0;
        for (PatchCabinetBlockEntity p : grid.getMachines(PatchCabinetBlockEntity.class)) {
            if (p.upper()) continue;
            long v = p.uplinkStock(watched.get(i));
            if (v > 0) return v;
        }
        return 0;
    }

    public float[] words() {
        float[] w = new float[WORDS];
        for (int i = 0; i < watched.size(); i++) w[i] = stock(i);
        return w;
    }

    @Override
    public boolean onUseItemOn(ItemStack held, Player player, InteractionHand hand, Vec3 pos) {
        if (!player.isShiftKeyDown() || held.isEmpty()) return false;
        if (!player.level().isClientSide) {
            int i = watched.indexOf(held.getItem());
            if (i < 0 && watched.size() < WORDS) {
                watched.add(held.getItem());
                i = watched.size() - 1;
            }
            getHost().markForSave();
            player.displayClientMessage(i < 0 ? Component.translatable("message.mcautomation.stock.full")
                    : Component.translatable("message.mcautomation.stock.watching", held.getHoverName(), "%MW" + (8 + i)), true);
        }
        return true;
    }

    @Override
    public boolean onUseWithoutItem(Player player, Vec3 pos) {
        if (player.level().isClientSide) return true;
        if (player.isShiftKeyDown()) {
            watched.clear();
            getHost().markForSave();
            player.displayClientMessage(Component.translatable("message.mcautomation.stock.cleared"), true);
            return true;
        }
        var c = Component.translatable(watched.isEmpty() ? "message.mcautomation.stock.none" : "message.mcautomation.stock.online");
        for (int i = 0; i < watched.size(); i++)
            c.append(Component.literal("\n %MW" + (8 + i) + " = ")).append(watched.get(i).getDescription()).append(Component.literal(" : " + stock(i)));
        player.displayClientMessage(c, false);
        return true;
    }

    @Override
    public void writeToNBT(CompoundTag data, HolderLookup.Provider reg) {
        super.writeToNBT(data, reg);
        ListTag l = new ListTag();
        for (Item it : watched) l.add(StringTag.valueOf(BuiltInRegistries.ITEM.getKey(it).toString()));
        data.put("Watched", l);
    }

    @Override
    public void readFromNBT(CompoundTag data, HolderLookup.Provider reg) {
        super.readFromNBT(data, reg);
        watched.clear();
        for (var t : data.getList("Watched", 8)) {
            Item it = BuiltInRegistries.ITEM.get(ResourceLocation.parse(t.getAsString()));
            if (it != net.minecraft.world.item.Items.AIR && watched.size() < WORDS) watched.add(it);
        }
    }
}
