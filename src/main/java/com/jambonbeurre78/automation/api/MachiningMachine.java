package com.jambonbeurre78.automation.api;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Set;

/**
 * A part-making machine (lathe, mill, laser, printers, press brake, wire drawer, injection press, PCB press, reflow oven; single block or the
 * controller of a multiblock), seen through the stable API. Get one with {@link NordlogixApi#machineAt}. Server side only; call on the server thread.
 */
public interface MachiningMachine {
    /** Machine kind id as used in recipes ("lathe", "mill", "laser", "fdm", "sls", "brake", "wire", "inject", "press", "reflow"). */
    String kind();

    /** False while a multiblock is not complete. */
    boolean isFormed();

    /** Id of the part programs on the USB key in the machine (empty without a key or with a key of another kind). */
    Set<String> programs();

    /** Every machining recipe of this machine kind (all programs). */
    List<RecipeInfo> recipes();

    /** The recipes whose program is on the key now. */
    List<RecipeInfo> runnableRecipes();

    /** Current machine status. */
    Status status();

    /** The recipe being worked on, or null. */
    @Nullable
    ResourceLocation currentRecipe();

    /** Progress of the current job, 0..100. */
    int progress();

    /** Stored energy of the machine, FE. */
    int energy();

    /** Lets the machine work (default) or holds it, like the NET enable bit. A hold keeps the job and its progress. */
    void setEnabled(boolean on);

    boolean isEnabled();

    /** Alias of {@code setEnabled(true)}: the machine starts the first runnable recipe for its inputs by itself. */
    default void start() { setEnabled(true); }

    /** Alias of {@code setEnabled(false)}. */
    default void stop() { setEnabled(false); }

    // ---- autocraft through the machine's ME network link

    /** Asks the ME network for an autocraft of {@code amount} of an item. The result lands in the network storage. */
    CraftResult requestCraft(ResourceLocation item, long amount);

    /** Cancels the running calculation / job, or forgets a finished / failed request. */
    void cancelCraft();

    /** State, progress and detail of the last craft request. */
    CraftInfo craft();

    enum Status { IDLE, RUNNING, NO_KEY, NO_TOOL, FULL, NO_POWER, HOLD, NO_JOB, NOT_FORMED }

    /** Result of {@link #requestCraft}: accepted (calculation started) or refused with the state and reason. */
    record CraftResult(boolean accepted, CraftState state, String detail) {}

    /** The craft request: item, amount asked, progress 0..100, state and detail ("missing:minecraft:ironx12", "cpu_busy", "no_network"...). */
    record CraftInfo(@Nullable ResourceLocation item, long amount, int progress, CraftState state, String detail) {}

    /** One input of a recipe: an item id, or a tag id when {@code tag} is true, and its count. */
    record InputInfo(String id, boolean tag, int count) {}

    /** A machining recipe, flattened. {@code tool} is empty when none is needed; {@code value} is the process value (rpm, W, C...) in the machine's unit. */
    record RecipeInfo(ResourceLocation id, String machine, String program, List<InputInfo> inputs, ResourceLocation output, int outputCount,
                      int ticks, int fe, String tool, int wear, int value) {}
}
