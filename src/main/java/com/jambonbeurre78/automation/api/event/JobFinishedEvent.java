package com.jambonbeurre78.automation.api.event;

import com.jambonbeurre78.automation.mfg.FabBlockEntity;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.Event;

/** Posted on the NeoForge event bus (server side) when a machine finishes a machining job (one part made). */
public class JobFinishedEvent extends Event {
    public final FabBlockEntity machine;
    public final ResourceLocation recipe;

    public JobFinishedEvent(FabBlockEntity machine, ResourceLocation recipe) {
        this.machine = machine;
        this.recipe = recipe;
    }
}
