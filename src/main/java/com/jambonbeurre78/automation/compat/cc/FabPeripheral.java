package com.jambonbeurre78.automation.compat.cc;

import com.jambonbeurre78.automation.api.MachiningMachine;
import com.jambonbeurre78.automation.api.NordlogixApi;
import com.jambonbeurre78.automation.api.event.CraftStateEvent;
import com.jambonbeurre78.automation.api.event.JobFinishedEvent;
import com.jambonbeurre78.automation.mfg.FabBlockEntity;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.peripheral.IComputerAccess;
import dan200.computercraft.api.peripheral.IPeripheral;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.NeoForge;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A part-making machine as a ComputerCraft peripheral ("nx_machine"): the Lua view of {@link MachiningMachine} (see docs/API.md). Events queued on
 * the attached computers: "nx_craft" (name, state, item, amount, detail) and "nx_job" (name, recipe id).
 */
public class FabPeripheral implements IPeripheral {
    private static final Map<FabBlockEntity, Set<IComputerAccess>> ATTACHED = new ConcurrentHashMap<>();
    private final FabBlockEntity be;
    private final MachiningMachine m;

    public FabPeripheral(FabBlockEntity be) {
        this.be = be;
        this.m = NordlogixApi.of(be);
    }

    /** Subscribes the event bridge (called once when ComputerCraft is present). */
    static void listen() {
        NeoForge.EVENT_BUS.addListener(CraftStateEvent.class, e -> fire(e.machine, "nx_craft", e.to.id(), e.item == null ? "" : e.item.toString(), e.amount, e.detail));
        NeoForge.EVENT_BUS.addListener(JobFinishedEvent.class, e -> fire(e.machine, "nx_job", e.recipe.toString()));
    }

    private static void fire(FabBlockEntity be, String event, Object... args) {
        var set = ATTACHED.get(be);
        if (set == null) return;
        for (IComputerAccess c : set) {
            Object[] a = new Object[args.length + 1];
            a[0] = c.getAttachmentName();
            System.arraycopy(args, 0, a, 1, args.length);
            c.queueEvent(event, a);
        }
    }

    @Override public String getType() { return "nx_machine"; }

    @Override
    public boolean equals(@Nullable IPeripheral other) { return other instanceof FabPeripheral o && o.be == be; }

    @Override
    public void attach(IComputerAccess c) { ATTACHED.computeIfAbsent(be, k -> ConcurrentHashMap.newKeySet()).add(c); }

    @Override
    public void detach(IComputerAccess c) {
        var s = ATTACHED.get(be);
        if (s != null && s.remove(c) && s.isEmpty()) ATTACHED.remove(be);
    }

    @LuaFunction public final int getApiVersion() { return NordlogixApi.VERSION; }
    @LuaFunction(mainThread = true) public final String getKind() { return m.kind(); }
    @LuaFunction(mainThread = true) public final boolean isFormed() { return m.isFormed(); }
    @LuaFunction(mainThread = true) public final String getStatus() { return m.status().name().toLowerCase(java.util.Locale.ROOT); }
    @LuaFunction(mainThread = true) public final int getProgress() { return m.progress(); }
    @LuaFunction(mainThread = true) public final int getEnergy() { return m.energy(); }
    @LuaFunction(mainThread = true) public final boolean isEnabled() { return m.isEnabled(); }
    @LuaFunction(mainThread = true) public final void start() { m.start(); }
    @LuaFunction(mainThread = true) public final void stop() { m.stop(); }

    @Nullable
    @LuaFunction(mainThread = true)
    public final String getCurrentRecipe() { return m.currentRecipe() == null ? null : m.currentRecipe().toString(); }

    /** Programs on the key: a list of ids. */
    @LuaFunction(mainThread = true)
    public final List<String> getPrograms() { return new ArrayList<>(new java.util.TreeSet<>(m.programs())); }

    /** Recipes of this machine kind: a list of tables { id, program, inputs = { { id, tag, count } }, output, count, ticks, fe, tool, wear, value }. */
    @LuaFunction(mainThread = true)
    public final List<Map<String, Object>> getRecipes(@Nullable Boolean onlyRunnable) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (var r : Boolean.TRUE.equals(onlyRunnable) ? m.runnableRecipes() : m.recipes()) {
            Map<String, Object> t = new LinkedHashMap<>();
            t.put("id", r.id().toString());
            t.put("program", r.program());
            List<Map<String, Object>> ins = new ArrayList<>();
            for (var i : r.inputs()) ins.add(Map.of("id", i.id(), "tag", i.tag(), "count", i.count()));
            t.put("inputs", ins);
            t.put("output", r.output().toString());
            t.put("count", r.outputCount());
            t.put("ticks", r.ticks());
            t.put("fe", r.fe());
            t.put("tool", r.tool());
            t.put("wear", r.wear());
            t.put("value", r.value());
            out.add(t);
        }
        return out;
    }

    /** Asks the ME network for an autocraft: returns ok, state, detail. */
    @LuaFunction(mainThread = true)
    public final Map<String, Object> requestCraft(String item, long amount) throws LuaException {
        ResourceLocation id = ResourceLocation.tryParse(item);
        if (id == null) throw new LuaException("bad item id '" + item + "'");
        var r = m.requestCraft(id, amount);
        return Map.of("ok", r.accepted(), "state", r.state().id(), "detail", r.detail());
    }

    @LuaFunction(mainThread = true)
    public final void cancelCraft() { m.cancelCraft(); }

    /** { item, amount, progress, state, detail } of the last craft request. */
    @LuaFunction(mainThread = true)
    public final Map<String, Object> getCraft() {
        var c = m.craft();
        Map<String, Object> t = new LinkedHashMap<>();
        t.put("item", c.item() == null ? "" : c.item().toString());
        t.put("amount", c.amount());
        t.put("progress", c.progress());
        t.put("state", c.state().id());
        t.put("detail", c.detail());
        return t;
    }
}
