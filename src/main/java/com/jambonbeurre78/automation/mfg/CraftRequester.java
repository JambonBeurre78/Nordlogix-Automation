package com.jambonbeurre78.automation.mfg;

import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.CalculationStrategy;
import appeng.api.networking.crafting.ICraftingLink;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.crafting.ICraftingRequester;
import appeng.api.networking.crafting.ICraftingSimulationRequester;
import appeng.api.networking.IGridNode;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.crafting.CraftingLink;
import com.google.common.collect.ImmutableSet;
import com.jambonbeurre78.automation.api.CraftState;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

import javax.annotation.Nullable;
import java.util.concurrent.Future;

/**
 * Asks the ME network of a machine for an autocraft (the "prompting" of crafts): the machine is the requester of the job (AE2 delivers the
 * result to {@link #insertCraftedItems}, which stores it in the network). Driven by the NET words of the machine, the public API and the CC
 * peripheral. Independent of the pattern-provider path (ICraftingMachine), which stays as it was.
 */
public final class CraftRequester implements ICraftingRequester, ICraftingSimulationRequester {
    private final FabBlockEntity owner;
    private CraftState state = CraftState.IDLE;
    @Nullable
    private AEItemKey what;
    private long amount, delivered;
    @Nullable
    private Future<ICraftingPlan> calc;
    @Nullable
    private ICraftingLink link;
    /** Last failure, for people ("no_network", "not_craftable", "no_cpu", "cpu_busy", "missing:<item>x<n>"...), empty when none. */
    private String detail = "";

    CraftRequester(FabBlockEntity owner) { this.owner = owner; }

    public CraftState state() { return state; }

    public String detail() { return detail; }

    @Nullable
    public ResourceLocation item() { return what == null ? null : net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(what.getItem()); }

    public long amount() { return amount; }

    public long delivered() { return delivered; }

    /** 0..100: share of the requested amount that came back to the network (100 once done). */
    public int progress() {
        if (state == CraftState.DONE) return 100;
        return amount <= 0 || state == CraftState.IDLE ? 0 : (int) Math.min(99, delivered * 100 / amount);
    }

    private void set(CraftState s, String why) {
        detail = why;
        if (s == state) return;
        CraftState old = state;
        state = s;
        owner.setChanged();
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new com.jambonbeurre78.automation.api.event.CraftStateEvent(owner, old, s, item(), amount, why));
    }

    /** Starts a calculation of {@code amount} of the item. Returns false (with {@link #state} / {@link #detail} telling why) when it cannot start. */
    public boolean request(@Nullable Item item, long n) {
        if (state == CraftState.CALCULATING || state == CraftState.CRAFTING) return false;
        if (item == null || n < 1 || n > 1_000_000) { set(CraftState.ERROR, "bad_request"); return false; }
        IGrid grid = owner.grid();
        if (grid == null || owner.getLevel() == null) { set(CraftState.ERROR, "no_network"); return false; }
        AEItemKey key = AEItemKey.of(item);
        if (!grid.getCraftingService().isCraftable(key)) { what = key; amount = n; set(CraftState.ERROR, "not_craftable"); return false; }
        what = key;
        amount = n;
        delivered = 0;
        link = null;
        calc = grid.getCraftingService().beginCraftingCalculation(owner.getLevel(), this, key, n, CalculationStrategy.REPORT_MISSING_ITEMS);
        set(CraftState.CALCULATING, "");
        return true;
    }

    /** Cancels the calculation or the running job. */
    public void cancel() {
        if (calc != null) { calc.cancel(true); calc = null; }
        if (link != null) { link.cancel(); link = null; }
        if (state == CraftState.CALCULATING || state == CraftState.CRAFTING) set(CraftState.IDLE, "canceled");
    }

    /** Back to idle (forgets a done / failed request). */
    public void reset() {
        if (state == CraftState.CALCULATING || state == CraftState.CRAFTING) cancel();
        else set(CraftState.IDLE, "");
    }

    /** Called every tick of the machine (cheap: a field read unless a job is pending). */
    void tick() {
        if (state == CraftState.CALCULATING && calc != null && calc.isDone()) {
            try {
                finishCalculation(calc.get());
            } catch (Exception e) {
                set(CraftState.ERROR, "calculation_failed");
            }
            calc = null;
        } else if (state == CraftState.CRAFTING && link != null) {
            if (link.isCanceled()) { link = null; set(CraftState.IDLE, "canceled"); }
            else if (link.isDone()) { link = null; delivered = Math.max(delivered, amount); set(CraftState.DONE, ""); }
        }
    }

    private void finishCalculation(ICraftingPlan plan) {
        IGrid grid = owner.grid();
        if (grid == null) { set(CraftState.ERROR, "no_network"); return; }
        if (plan.simulation()) {
            StringBuilder sb = new StringBuilder("missing");
            for (var e : plan.missingItems()) sb.append(sb.length() == 7 ? ":" : ",").append(e.getKey().getId()).append('x').append(e.getLongValue());
            set(CraftState.MISSING, sb.toString());
            return;
        }
        var res = grid.getCraftingService().submitJob(plan, this, null, false, IActionSource.ofMachine(owner));
        if (res.successful()) {
            link = res.link();
            set(CraftState.CRAFTING, "");
            return;
        }
        switch (res.errorCode()) {
            case MISSING_INGREDIENT, INCOMPLETE_PLAN -> set(CraftState.MISSING, "missing");
            case NO_CPU_FOUND, NO_SUITABLE_CPU_FOUND, CPU_TOO_SMALL -> set(CraftState.BUSY, "no_cpu");
            default -> set(CraftState.BUSY, "cpu_busy");
        }
    }

    // ---- ICraftingRequester
    @Override
    public ImmutableSet<ICraftingLink> getRequestedJobs() { return link == null ? ImmutableSet.of() : ImmutableSet.of(link); }

    @Override
    public long insertCraftedItems(ICraftingLink l, AEKey key, long n, Actionable mode) {
        IGrid grid = owner.grid();
        if (grid == null || n <= 0) return 0;
        long in = grid.getStorageService().getInventory().insert(key, n, mode, IActionSource.ofMachine(owner));
        if (mode == Actionable.MODULATE && key.equals(what)) { delivered += in; owner.setChanged(); }
        return in;
    }

    @Override
    public void jobStateChange(ICraftingLink l) {
        if (l == link) tick();
    }

    @Nullable
    @Override
    public IGridNode getActionableNode() { return owner.getActionableNode(); }

    @Override
    public IActionSource getActionSource() { return IActionSource.ofMachine(owner); }

    @Nullable
    @Override
    public IGridNode getGridNode() { return owner.getActionableNode(); }

    // ---- persistence
    void save(CompoundTag tag, HolderLookup.Provider reg) {
        CompoundTag t = new CompoundTag();
        t.putString("State", state.name());
        t.putLong("Amount", amount);
        t.putLong("Delivered", delivered);
        t.putString("Detail", detail);
        if (what != null) t.put("What", what.toTagGeneric(reg));
        if (link != null) {
            CompoundTag l = new CompoundTag();
            link.writeToNBT(l);
            t.put("Link", l);
        }
        tag.put("Craft", t);
    }

    void load(CompoundTag tag, HolderLookup.Provider reg) {
        CompoundTag t = tag.getCompound("Craft");
        try { state = CraftState.valueOf(t.getString("State")); } catch (IllegalArgumentException e) { state = CraftState.IDLE; }
        amount = t.getLong("Amount");
        delivered = t.getLong("Delivered");
        detail = t.getString("Detail");
        AEKey k = t.contains("What") ? AEKey.fromTagGeneric(reg, t.getCompound("What")) : null;
        what = k instanceof AEItemKey ik ? ik : null;
        link = state == CraftState.CRAFTING && t.contains("Link") ? new CraftingLink(t.getCompound("Link"), this) : null;
        // a calculation does not survive a reload; a job without its link is lost
        if (state == CraftState.CALCULATING || state == CraftState.CRAFTING && link == null) { state = CraftState.IDLE; detail = "reload"; }
    }
}
