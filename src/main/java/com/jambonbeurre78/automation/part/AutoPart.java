package com.jambonbeurre78.automation.part;

import appeng.api.parts.IPartCollisionHelper;
import appeng.api.parts.IPartItem;
import appeng.api.util.AECableType;
import appeng.parts.AEBasePart;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

/**
 * A small peripheral that clips on an ME cable like AE2's own buses: it joins the ME network (no channel used, no AE power
 * needed: the cabinets feed the devices) and looks at the block the cable has on its side. The cabinets find these parts
 * with grid.getMachines(AutoPart.class).
 */
public abstract class AutoPart extends AEBasePart {
    protected AutoPart(IPartItem<?> item, String tag) {
        super(item);
        getMainNode().setFlags().setIdlePowerUsage(0).setTagName(tag);
    }

    /** The cable block the part sits on. */
    public BlockPos hostPos() {
        return getBlockEntity().getBlockPos();
    }

    /** The block the part faces (a machine, a lamp, a lever, a motor). */
    public BlockPos target() {
        return hostPos().relative(getSide());
    }

    public Level world() {
        return getLevel();
    }

    /** Direction from the target block back to the part (the face of the machine the part touches). */
    public Direction faceOfTarget() {
        return getSide().getOpposite();
    }

    @Override
    public float getCableConnectionLength(AECableType cable) {
        return 4;
    }

    /** Body 4 px thick like an import bus: a 2 px head, a neck on the cable (z = 16 is the outside). */
    @Override
    public void getBoxes(IPartCollisionHelper bch) {
        bch.addBox(6, 6, 11, 10, 10, 14);
        bch.addBox(4, 4, 14, 12, 12, 16);
    }
}
