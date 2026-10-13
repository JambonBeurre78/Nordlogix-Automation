package com.jambonbeurre78.automation.net.bus;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Network adapters (blocks implementing {@link BusUplink}) carry the automation bus over another network (the AE2 grid), set by
 * the compat when that mod is loaded. Rule of the grid: when it has a controller, an adapter only bridges if its own field
 * network has a patch cabinet ({@link PatchCabinetBlock}); without a controller it bridges freely.
 */
public final class Uplinks {
    private Uplinks() {}

    public interface Access {
        /** The other adapters on the same grid as this one (empty when it is not on a powered grid). */
        List<BlockPos> partners(Level level, BlockPos adapter);

        /** Whether the adapter may carry the bus: its grid is online and, if it has a controller, `patchInScope` is true. */
        boolean allowed(Level level, BlockPos adapter, boolean patchInScope);
    }

    public static Access ACCESS;
}
