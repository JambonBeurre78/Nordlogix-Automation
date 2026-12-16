package com.jambonbeurre78.automation.net.bus;

import appeng.api.networking.IGrid;
import appeng.api.networking.pathing.ControllerState;
import appeng.api.stacks.AEItemKey;
import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.grid.GridBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

import javax.annotation.Nullable;
import java.util.EnumSet;
import java.util.Set;

/**
 * One half of a patch cabinet. The LOWER half is a node of the automation sub-network (cables on its sides and its bottom), the
 * UPPER half a node of the ME network it hangs off (cables on its sides and its top): the two are separate networks. Only
 * data goes across: the stock of the ME network is readable from the sub-network.
 */
public class PatchCabinetBlockEntity extends GridBlockEntity implements com.jambonbeurre78.automation.net.NetDevice {
    private final com.jambonbeurre78.automation.net.NetIdentity netId = new com.jambonbeurre78.automation.net.NetIdentity();

    public PatchCabinetBlockEntity(BlockPos pos, BlockState state) {
        super(Automation.PATCH_BE.get(), pos, state, "patch_cabinet");
    }

    // ---- network level 1: the address of the patch cabinet (kept by its lower half; made only when something needs it)
    @Override
    public com.jambonbeurre78.automation.net.NetIdentity netIdentity() {
        if (upper()) {
            PatchCabinetBlockEntity p = partner();
            if (p != null) return p.netId;
        }
        return netId;
    }

    @Override public String netKind() { return "patch"; }
    @Override public String netName() { return ""; }
    @Override public BlockPos netPos() { return upper() ? worldPosition.below() : worldPosition; }

    @Override
    public boolean sameDevice(net.minecraft.world.level.block.entity.BlockEntity other) {
        return other == partner();
    }

    @Override
    public void netChanged() {
        setChanged();
    }

    @Override
    public String netState() {
        PatchCabinetBlockEntity low = upper() ? partner() : this;
        IGrid me = low == null ? null : low.uplink();
        return me != null && com.jambonbeurre78.automation.net.NetTopology.tunnelUp(low, me) ? "up" : "down";
    }

    @Override
    protected void saveAdditional(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        netId.save(tag);
    }

    @Override
    protected void loadAdditional(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        netId.load(tag);
    }

    public boolean upper() {
        return getBlockState().getValue(PatchCabinetBlock.HALF) == DoubleBlockHalf.UPPER;
    }

    /**
     * The lower half is the automation sub-network: its front, its sides and its bottom take cables. The upper half is the ME
     * uplink: its back and its top only. So a cable's side decides which network it joins, never both.
     */
    @Override
    protected Set<Direction> exposedSides() {
        Direction front = getBlockState().getValue(PatchCabinetBlock.FACING), back = front.getOpposite();
        EnumSet<Direction> s = EnumSet.noneOf(Direction.class);
        if (upper()) {
            s.add(back);
            s.add(Direction.UP);
        } else {
            for (Direction d : Direction.Plane.HORIZONTAL) if (d != back) s.add(d);
            s.add(Direction.DOWN);
        }
        return s;
    }

    /** The other half of this cabinet. */
    @Nullable
    public PatchCabinetBlockEntity partner() {
        if (level == null) return null;
        return level.getBlockEntity(upper() ? worldPosition.below() : worldPosition.above()) instanceof PatchCabinetBlockEntity p ? p : null;
    }

    /** The ME network above the cabinet (seen from the lower half; null if there is none or this is the upper half). */
    @Nullable
    public IGrid uplink() {
        if (upper()) return grid();
        PatchCabinetBlockEntity p = partner();
        return p == null ? null : p.grid();
    }

    public boolean uplinkHasController() {
        IGrid g = uplink();
        return g != null && g.getPathingService().getControllerState() != ControllerState.NO_CONTROLLER;
    }

    /** Stock of an item in the ME network the cabinet is plugged into (0 if none). */
    public long uplinkStock(Item item) {
        IGrid g = uplink();
        return g == null ? 0 : g.getStorageService().getCachedInventory().get(AEItemKey.of(item));
    }

    /** The architecture the cabinet shows: the ME uplink, then the automation sub-network with its PLC cabinets in chain order. */
    public net.minecraft.nbt.CompoundTag architecture() {
        var t = new net.minecraft.nbt.CompoundTag();
        PatchCabinetBlockEntity low = upper() ? partner() : this;
        IGrid up = low == null ? null : low.uplink();
        t.putBoolean("UpOnline", up != null);
        t.putBoolean("UpController", low != null && low.uplinkHasController());
        t.putInt("UpNodes", up == null ? 0 : up.size());
        IGrid sub = low == null ? null : low.grid();
        var list = new net.minecraft.nbt.ListTag();
        int di = 0, dq = 0, ai = 0, aq = 0, mt = 0, ad = 0, st = 0;
        if (sub != null) {
            var heads = new java.util.ArrayList<com.jambonbeurre78.automation.cabinet.SectionBlockEntity>();
            for (var h : sub.getMachines(com.jambonbeurre78.automation.cabinet.SectionBlockEntity.class)) if (h.isHead() && !h.isRemoved()) heads.add(h);
            heads.sort(java.util.Comparator.comparing(com.jambonbeurre78.automation.cabinet.SectionBlockEntity::getBlockPos));
            for (var h : heads) {
                var c = new net.minecraft.nbt.CompoundTag();
                c.putLong("Pos", h.getBlockPos().asLong());
                c.putInt("Fault", h.fault().ordinal());
                c.putBoolean("Run", h.plc.running);
                c.putInt("Sections", h.sectionCount());
                list.add(c);
            }
            for (var m : sub.getMachines(com.jambonbeurre78.automation.io.ModuleNode.class)) {
                if (m.isLightController()) dq++;
                else if (m.isDigital()) { if (m.isOutput()) dq++; else di++; }
                else if (m.isAnalog()) { if (m.isOutput()) aq++; else ai++; }
                else mt++;
            }
            ad = sub.getMachines(com.jambonbeurre78.automation.part.NetworkAdapterPart.class).size();
            st = sub.getMachines(com.jambonbeurre78.automation.part.StockPart.class).size()
                    + sub.getMachines(com.jambonbeurre78.automation.part.DigitalPart.class).size() * 0;
            for (var d : sub.getMachines(com.jambonbeurre78.automation.part.DigitalPart.class)) { if (d.output) dq++; else di++; }
        }
        t.put("Cabinets", list);
        t.putIntArray("Counts", new int[]{di, dq, ai, aq, mt, ad, st});
        return t;
    }

    public void open(net.minecraft.world.entity.player.Player player) {
        if (player instanceof net.minecraft.server.level.ServerPlayer sp) {
            var tag = architecture();
            sp.openMenu(new net.minecraft.world.SimpleMenuProvider((id, inv, p) -> new PatchMenu(id, inv, tag),
                    net.minecraft.network.chat.Component.translatable("block.mcautomation.patch_cabinet")), buf -> buf.writeNbt(tag));
        }
    }
}
