package com.jambonbeurre78.automation.api;

import com.jambonbeurre78.automation.api.event.CraftStateEvent;
import com.jambonbeurre78.automation.api.event.JobFinishedEvent;
import com.jambonbeurre78.automation.mfg.FabBlockEntity;
import com.jambonbeurre78.automation.mfg.MachineKind;
import com.jambonbeurre78.automation.mfg.MachiningRecipe;
import com.jambonbeurre78.automation.mfg.MbPart;
import com.jambonbeurre78.automation.mfg.Mfg;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Nordlogix public API, version {@value #VERSION}. Stable within a major version: methods are only added. Everything else in
 * {@code com.jambonbeurre78.automation} is internal. Events ({@link CraftStateEvent}, {@link JobFinishedEvent}) are posted on the NeoForge bus.
 * See docs/API.md.
 */
public final class NordlogixApi {
    private NordlogixApi() {}

    /** Major version of this API (bumped on a breaking change). */
    public static final int VERSION = 1;

    /**
     * The machine at a position: a single block machine, the controller of a multiblock, or any formed part of one (casing, ports).
     * Null when there is none (or the multiblock is not formed). Server side only.
     */
    @Nullable
    public static MachiningMachine machineAt(Level level, BlockPos pos) {
        if (level.isClientSide || !level.hasChunkAt(pos)) return null;
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof MbPart part && !(be instanceof FabBlockEntity)) {
            BlockPos c = part.controllerPos();
            be = c == null || !level.hasChunkAt(c) ? null : level.getBlockEntity(c);
        }
        return be instanceof FabBlockEntity f ? of(f) : null;
    }

    /** Wraps a machine block entity (for code that already holds one). */
    public static MachiningMachine of(FabBlockEntity be) { return new MachineAccess(be); }

    /** Every machining recipe of a machine kind id ("lathe"...), or of all kinds when the id is null. Includes recipes added by datapacks / KubeJS / CraftTweaker. */
    public static List<MachiningMachine.RecipeInfo> recipes(Level level, @Nullable String kind) {
        List<MachiningMachine.RecipeInfo> out = new ArrayList<>();
        for (var h : level.getRecipeManager().getAllRecipesFor(Mfg.RECIPE_TYPE.get())) {
            MachiningRecipe r = h.value();
            if (kind == null || kind.equals(r.machine())) out.add(MachineAccess.info(h));
        }
        out.sort(java.util.Comparator.comparing(i -> i.id().toString()));
        return out;
    }

    /** The machine kind ids, in a stable order. */
    public static List<String> kinds() {
        List<String> out = new ArrayList<>();
        for (MachineKind k : MachineKind.values()) out.add(k.id());
        return out;
    }
}
