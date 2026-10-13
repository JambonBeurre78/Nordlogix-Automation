package com.jambonbeurre78.automation.compat.ae2;

import appeng.api.networking.GridHelper;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IGridNodeListener;
import appeng.api.networking.IInWorldGridNodeHost;
import appeng.api.networking.IManagedGridNode;
import appeng.api.stacks.AEItemKey;
import com.jambonbeurre78.automation.io.WordSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/** Grid node of the ME coupler and the 8 watched items. */
public class MeCouplerBlockEntity extends BlockEntity implements IInWorldGridNodeHost, WordSource {
    public static final int WORDS = 8;
    private static final IGridNodeListener<MeCouplerBlockEntity> LISTENER = new IGridNodeListener<>() {
        @Override
        public void onSaveChanges(MeCouplerBlockEntity owner, IGridNode node) {
            owner.setChanged();
        }
    };

    private final IManagedGridNode node = GridHelper.createManagedNode(this, LISTENER)
            .setIdlePowerUsage(0.5).setInWorldNode(true).setTagName("me_coupler");
    private final List<Item> watched = new ArrayList<>();

    public MeCouplerBlockEntity(BlockPos pos, BlockState state) {
        super(Ae2Compat.COUPLER_BE.get(), pos, state);
    }

    private Direction back() {
        return getBlockState().getValue(HorizontalDirectionalBlock.FACING).getOpposite();
    }

    @Override
    public void onLoad() {
        super.onLoad();
        node.setExposedOnSides(EnumSet.of(back()));
        GridHelper.onFirstTick(this, be -> be.node.create(be.level, be.worldPosition));
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        node.destroy();
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        node.destroy();
    }

    @Nullable
    @Override
    public IGridNode getGridNode(Direction dir) {
        return dir == back() ? node.getNode() : null;
    }

    // ---- the ME grid seen by the automation bus
    public boolean online() {
        return node.isReady() && node.isOnline() && node.getGrid() != null;
    }

    /** Whether an ME controller is on the grid: then the bus only crosses it through a patch cabinet. */
    public boolean hasController() {
        var grid = node.getGrid();
        return grid != null && grid.getPathingService().getControllerState() != appeng.api.networking.pathing.ControllerState.NO_CONTROLLER;
    }

    /** Every network adapter on the same grid. */
    public java.util.Set<MeCouplerBlockEntity> gridAdapters() {
        var grid = node.getGrid();
        return grid == null ? java.util.Set.of() : grid.getMachines(MeCouplerBlockEntity.class);
    }

    // ---- watched items
    /** Index of the word the item is watched on, -1 if there is no room. */
    public int watch(Item item) {
        int i = watched.indexOf(item);
        if (i >= 0) return i;
        if (watched.size() >= WORDS) return -1;
        watched.add(item);
        setChanged();
        return watched.size() - 1;
    }

    public void clearWatched() {
        watched.clear();
        setChanged();
    }

    public long stock(int i) {
        if (i >= watched.size() || !node.isReady()) return 0;
        var grid = node.getGrid();
        if (grid == null || !node.isOnline()) return 0;
        return grid.getStorageService().getCachedInventory().get(AEItemKey.of(watched.get(i)));
    }

    @Override
    public float[] words() {
        float[] w = new float[WORDS];
        for (int i = 0; i < watched.size(); i++) w[i] = stock(i);
        return w;
    }

    public MutableComponent describe() {
        MutableComponent c = Component.translatable(node.isOnline() ? "message.mcautomation.me_coupler.online" : "message.mcautomation.me_coupler.offline");
        for (int i = 0; i < watched.size(); i++)
            c.append(Component.literal("\n %MW" + (8 + i) + " = ")).append(watched.get(i).getDescription()).append(Component.literal(" : " + stock(i)));
        if (watched.isEmpty()) c.append(Component.literal("\n")).append(Component.translatable("message.mcautomation.me_coupler.none"));
        return c;
    }

    // ---- NBT
    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        node.saveToNBT(tag);
        ListTag l = new ListTag();
        for (Item it : watched) l.add(StringTag.valueOf(BuiltInRegistries.ITEM.getKey(it).toString()));
        tag.put("Watched", l);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        node.loadFromNBT(tag);
        watched.clear();
        for (var t : tag.getList("Watched", 8)) {
            Item it = BuiltInRegistries.ITEM.get(ResourceLocation.parse(t.getAsString()));
            if (it != net.minecraft.world.item.Items.AIR && watched.size() < WORDS) watched.add(it);
        }
    }
}
