package com.jambonbeurre78.automation.api.event;

import com.jambonbeurre78.automation.api.CraftState;
import com.jambonbeurre78.automation.mfg.FabBlockEntity;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.Event;

import javax.annotation.Nullable;

/** Posted on the NeoForge event bus (server side) when the autocraft request of a machine changes state. */
public class CraftStateEvent extends Event {
    public final FabBlockEntity machine;
    public final CraftState from, to;
    @Nullable
    public final ResourceLocation item;
    public final long amount;
    /** Why (missing items, "cpu_busy", "no_network"...), empty when nothing special. */
    public final String detail;

    public CraftStateEvent(FabBlockEntity machine, CraftState from, CraftState to, @Nullable ResourceLocation item, long amount, String detail) {
        this.machine = machine;
        this.from = from;
        this.to = to;
        this.item = item;
        this.amount = amount;
        this.detail = detail;
    }
}
