package com.jambonbeurre78.automation.mfg;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;

/** Casing and hatch (energy, item bus, fluid) of a multiblock: forwards the capabilities of its type to the controller. */
public class PartBlockEntity extends BlockEntity implements MbPart {
    @Nullable
    private BlockPos controller;

    public PartBlockEntity(BlockPos pos, BlockState state) {
        super(Mfg.PART_BE.get(), pos, state);
    }

    @Nullable
    @Override
    public BlockPos controllerPos() { return controller; }

    @Override
    public void setController(@Nullable BlockPos pos) {
        controller = pos;
        setChanged();
    }

    public String type() { return ((MbPartBlock) getBlockState().getBlock()).type; }

    /** The formed controller of this part, or null. */
    @Nullable
    public FabBlockEntity controller() {
        return MbPartBlock.controllerOf(level, controller);
    }

    /** The default layout entry at this cell when it is the same sort of port (null for a casing, an unformed block or a hatch placed elsewhere). */
    @Nullable
    public MbLayout.Port port() {
        int m = getBlockState().getValue(MbPartBlock.MACHINE);
        if (m == 0 || m >= MbLayout.NEW_FORMED) return null; // the new layouts name their hatches by type (item_in, item_out, fluid_in, ...)
        MbLayout.Port port = MbLayout.LEGACY.get(MbLayout.ORDER.get(m - 1)).portOfCell(getBlockState().getValue(MbPartBlock.CELL));
        // a hatch may stand on any casing cell: the layout entry only applies when it is the same sort of port
        return port != null && port.type().equals(type().startsWith("item") ? "item" : type()) ? port : null;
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
