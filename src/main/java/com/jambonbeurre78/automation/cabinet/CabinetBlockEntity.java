package com.jambonbeurre78.automation.cabinet;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.io.IoBlock;
import com.jambonbeurre78.automation.menu.CabinetMenu;
import com.jambonbeurre78.automation.plc.Plc;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * The controller in the cabinet (on cell 0): its program and memory, the I/O modules linked to it, and the viewers whose
 * screens keep the doors open. Scans once per tick in RUN.
 */
public class CabinetBlockEntity extends BlockEntity implements MenuProvider {
    /** Radius in which I/O modules link to a cabinet. */
    public static final int LINK_RADIUS = 16;
    /** Loaded cabinets per level, for the modules looking for the nearest one (never loads a chunk). */
    private static final Map<Level, Set<BlockPos>> LOADED = Collections.synchronizedMap(new WeakHashMap<>());

    public final Plc plc = new Plc();
    private final List<BlockPos> modules = new ArrayList<>();
    private int viewers, syncTimer;
    private int lastSent = -1;
    private boolean firstTick = true;

    public CabinetBlockEntity(BlockPos pos, BlockState state) {
        super(Automation.CABINET_BE.get(), pos, state);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide) LOADED.computeIfAbsent(level, l -> Collections.synchronizedSet(new java.util.HashSet<>())).add(worldPosition);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        unregister();
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        unregister();
    }

    private void unregister() {
        if (level == null) return;
        Set<BlockPos> s = LOADED.get(level);
        if (s != null) s.remove(worldPosition);
    }

    /** The loaded cabinet closest to pos within the link radius, or null. */
    @Nullable
    public static CabinetBlockEntity nearest(Level level, BlockPos pos) {
        Set<BlockPos> s = LOADED.get(level);
        if (s == null) return null;
        CabinetBlockEntity best = null;
        double bd = Double.MAX_VALUE;
        synchronized (s) {
            for (BlockPos p : s) {
                double d = p.distSqr(pos);
                if (d <= LINK_RADIUS * LINK_RADIUS && d < bd && level.hasChunkAt(p) && level.getBlockEntity(p) instanceof CabinetBlockEntity be) {
                    best = be;
                    bd = d;
                }
            }
        }
        return best;
    }

    public void addModule(BlockPos p) {
        if (!modules.contains(p)) {
            modules.add(p.immutable());
            setChanged();
        }
    }

    public int moduleCount() { return modules.size(); }

    /** Links every I/O module within the radius (when the cabinet is placed). */
    public void linkNearbyModules() {
        if (level == null) return;
        for (BlockPos p : BlockPos.betweenClosed(worldPosition.offset(-LINK_RADIUS, -LINK_RADIUS, -LINK_RADIUS),
                worldPosition.offset(LINK_RADIUS, LINK_RADIUS, LINK_RADIUS))) {
            if (level.hasChunkAt(p) && level.getBlockState(p).getBlock() instanceof IoBlock) addModule(p);
        }
    }

    public void serverTick() {
        if (level == null) return;
        // modules placed by other means (commands, schematics) are picked up every 5 seconds
        if (firstTick || level.getGameTime() % 100 == Math.floorMod(worldPosition.hashCode(), 100)) {
            firstTick = false;
            linkNearbyModules();
        }
        boolean[] inputs = new boolean[8];
        List<BlockPos> outputs = new ArrayList<>();
        for (var it = modules.iterator(); it.hasNext(); ) {
            BlockPos p = it.next();
            if (!level.hasChunkAt(p)) continue;
            BlockState s = level.getBlockState(p);
            if (!(s.getBlock() instanceof IoBlock io)) {
                it.remove();
                setChanged();
                continue;
            }
            if (io.output) {
                outputs.add(p);
            } else {
                boolean sig = level.hasNeighborSignal(p);
                inputs[s.getValue(IoBlock.CHANNEL)] |= sig;
                if (s.getValue(IoBlock.LIT) != sig) level.setBlock(p, s.setValue(IoBlock.LIT, sig), Block.UPDATE_CLIENTS);
            }
        }
        boolean[] out = plc.scan(inputs);
        for (BlockPos p : outputs) {
            BlockState s = level.getBlockState(p);
            boolean on = out[s.getValue(IoBlock.CHANNEL)];
            if (s.getValue(IoBlock.LIT) != on) level.setBlock(p, s.setValue(IoBlock.LIT, on), Block.UPDATE_ALL);
        }
        // sync the live state: every 2 ticks while someone watches, at once when an output changes, else once a second
        int sig = 0;
        for (int i = 0; i < 8; i++) sig |= (plc.out[i] ? 1 : 0) << i | (plc.in[i] ? 1 : 0) << (8 + i);
        if (sig != lastSent || ++syncTimer >= (viewers > 0 ? 2 : 20)) {
            lastSent = sig;
            syncTimer = 0;
            sync();
        }
    }

    public void sync() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    // ---- screen and doors
    public void openFor(Player player) {
        if (player instanceof ServerPlayer sp) sp.openMenu(this, buf -> buf.writeBlockPos(worldPosition));
    }

    public void viewerAdded() {
        if (viewers++ == 0 && level != null) CabinetBlock.setOpen(level, worldPosition, true);
    }

    public void viewerRemoved() {
        viewers = Math.max(0, viewers - 1);
        if (viewers == 0 && level != null && !isRemoved()) CabinetBlock.setOpen(level, worldPosition, false);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.mcautomation.nordlogix_cabinet");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return new CabinetMenu(id, inv, worldPosition);
    }

    // ---- NBT
    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        CompoundTag prog = new CompoundTag();
        plc.saveProgram(prog);
        tag.put("Program", prog);
        CompoundTag st = new CompoundTag();
        plc.saveState(st);
        tag.put("State", st);
        ListTag l = new ListTag();
        for (BlockPos p : modules) l.add(NbtUtils.writeBlockPos(p));
        tag.put("Modules", l);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        plc.loadProgram(tag.getCompound("Program"));
        plc.loadState(tag.getCompound("State"));
        modules.clear();
        for (Tag t : tag.getList("Modules", Tag.TAG_INT_ARRAY)) {
            int[] a = ((net.minecraft.nbt.IntArrayTag) t).getAsIntArray();
            if (a.length == 3) modules.add(new BlockPos(a[0], a[1], a[2]));
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider reg) {
        CompoundTag t = new CompoundTag();
        saveAdditional(t, reg);
        return t;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
