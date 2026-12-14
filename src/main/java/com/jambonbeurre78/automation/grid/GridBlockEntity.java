package com.jambonbeurre78.automation.grid;

import appeng.api.networking.GridHelper;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IGridNodeListener;
import appeng.api.networking.IInWorldGridNodeHost;
import appeng.api.networking.IManagedGridNode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.Set;

/** A block entity that is a node of an ME network (cabinet sections, the laptop, the patch cabinet): AE2 cables plug straight into it. */
public abstract class GridBlockEntity extends BlockEntity implements IInWorldGridNodeHost {
    private static final IGridNodeListener<GridBlockEntity> LISTENER = new IGridNodeListener<>() {
        @Override
        public void onSaveChanges(GridBlockEntity owner, IGridNode node) {
            owner.setChanged();
        }
    };

    protected final IManagedGridNode node;

    protected GridBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, String tag) {
        super(type, pos, state);
        node = GridHelper.createManagedNode(this, LISTENER).setFlags().setIdlePowerUsage(0).setInWorldNode(true).setTagName(tag);
    }

    /** The sides cables may plug into. */
    protected abstract Set<Direction> exposedSides();

    @Override
    public void onLoad() {
        super.onLoad();
        node.setExposedOnSides(exposedSides());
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
        return exposedSides().contains(dir) ? node.getNode() : null;
    }

    /** Whether this block's node is powered and booted (its ME network has energy): the tunnel of a patch cabinet is up only then. */
    public boolean nodeActive() {
        var n = node.getNode();
        return node.isReady() && n != null && n.isActive();
    }

    /** The ME network this block is on (null while it is not in one yet). */
    @Nullable
    public IGrid grid() {
        return node.isReady() ? node.getGrid() : null;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        node.saveToNBT(tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        node.loadFromNBT(tag);
    }
}
