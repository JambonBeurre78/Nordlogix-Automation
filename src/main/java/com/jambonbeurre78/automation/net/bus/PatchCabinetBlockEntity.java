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
public class PatchCabinetBlockEntity extends GridBlockEntity {
    public PatchCabinetBlockEntity(BlockPos pos, BlockState state) {
        super(Automation.PATCH_BE.get(), pos, state, "patch_cabinet");
    }

    public boolean upper() {
        return getBlockState().getValue(PatchCabinetBlock.HALF) == DoubleBlockHalf.UPPER;
    }

    @Override
    protected Set<Direction> exposedSides() {
        EnumSet<Direction> s = EnumSet.of(Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST);
        s.add(upper() ? Direction.UP : Direction.DOWN);
        return s;
    }

    /** The other half of this cabinet. */
    @Nullable
    private PatchCabinetBlockEntity partner() {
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
}
