package com.jambonbeurre78.automation.mfg;

import appeng.api.networking.GridHelper;
import appeng.api.networking.IGridConnection;
import appeng.api.networking.IGridNode;
import com.jambonbeurre78.automation.grid.GridBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.EnumSet;
import java.util.Set;

/** The network port of a multiblock: an ME node (cables plug in on every side) linked to the controller's node, so the controller is on the network and the NET card sees it. */
public class NetPortBlockEntity extends GridBlockEntity implements MbPart {
    @Nullable
    private BlockPos controller;
    @Nullable
    private IGridConnection link;

    public NetPortBlockEntity(BlockPos pos, BlockState state) {
        super(Mfg.NET_BE.get(), pos, state, "fabport");
    }

    @Override
    protected Set<Direction> exposedSides() { return EnumSet.allOf(Direction.class); }

    @Nullable
    @Override
    public BlockPos controllerPos() { return controller; }

    @Override
    public void setController(@Nullable BlockPos pos) {
        if (pos == null) unlink();
        controller = pos;
        setChanged();
    }

    /** Links this port's node to the controller's (called by the controller while the machine is formed). */
    public void ensureLink(@Nullable IGridNode ctrlNode) {
        IGridNode mine = node.getNode();
        if (link != null || ctrlNode == null || mine == null || !node.isReady()) return;
        try {
            link = GridHelper.createConnection(mine, ctrlNode);
        } catch (IllegalStateException | IllegalArgumentException e) {
            // already connected (a cable path exists): nothing to do
        }
    }

    public void unlink() {
        if (link != null) {
            try { link.destroy(); } catch (RuntimeException ignored) {}
            link = null;
        }
    }

    public boolean linked() { return link != null; }

    @Override
    public void setRemoved() {
        unlink();
        super.setRemoved();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        if (controller != null) tag.putLong("Controller", controller.asLong());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        controller = tag.contains("Controller") ? BlockPos.of(tag.getLong("Controller")) : null;
    }
}
