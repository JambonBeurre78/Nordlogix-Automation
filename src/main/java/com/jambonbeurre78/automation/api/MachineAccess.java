package com.jambonbeurre78.automation.api;

import com.jambonbeurre78.automation.mfg.FabBlockEntity;
import com.jambonbeurre78.automation.mfg.MachiningRecipe;
import com.jambonbeurre78.automation.mfg.Mfg;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Implementation of {@link MachiningMachine} over a machine block entity. */
final class MachineAccess implements MachiningMachine {
    private final FabBlockEntity be;

    MachineAccess(FabBlockEntity be) { this.be = be; }

    static RecipeInfo info(RecipeHolder<MachiningRecipe> h) {
        MachiningRecipe r = h.value();
        List<InputInfo> in = new ArrayList<>();
        for (var s : r.inputs()) {
            String id = "?";
            boolean tag = false;
            JsonElement j = Ingredient.CODEC.encodeStart(JsonOps.INSTANCE, s.ingredient()).result().orElse(null);
            if (j != null && j.isJsonObject()) {
                var o = j.getAsJsonObject();
                if (o.has("tag")) { id = o.get("tag").getAsString(); tag = true; }
                else if (o.has("item")) id = o.get("item").getAsString();
            }
            in.add(new InputInfo(id, tag, s.count()));
        }
        return new RecipeInfo(h.id(), r.machine(), r.program(), List.copyOf(in), BuiltInRegistries.ITEM.getKey(r.result().getItem()), r.result().getCount(),
                r.ticks(), r.fe(), r.tool(), r.wear(), r.value());
    }

    @Override public String kind() { return be.kind.id(); }
    @Override public boolean isFormed() { return be.isFormed(); }
    @Override public Set<String> programs() { return Set.copyOf(be.keyPrograms()); }

    @Override
    public List<RecipeInfo> recipes() { return be.getLevel() == null ? List.of() : NordlogixApi.recipes(be.getLevel(), be.kind.id()); }

    @Override
    public List<RecipeInfo> runnableRecipes() {
        Set<String> p = be.keyPrograms();
        return recipes().stream().filter(r -> p.contains(r.program())).toList();
    }

    @Override
    public Status status() {
        return switch (be.status) {
            case FabBlockEntity.ST_RUN -> Status.RUNNING;
            case FabBlockEntity.ST_NO_KEY -> Status.NO_KEY;
            case FabBlockEntity.ST_NO_TOOL -> Status.NO_TOOL;
            case FabBlockEntity.ST_FULL -> Status.FULL;
            case FabBlockEntity.ST_NO_POWER -> Status.NO_POWER;
            case FabBlockEntity.ST_HOLD -> Status.HOLD;
            case FabBlockEntity.ST_NO_JOB -> Status.NO_JOB;
            case FabBlockEntity.ST_NOT_FORMED -> Status.NOT_FORMED;
            default -> Status.IDLE;
        };
    }

    @Nullable
    @Override
    public ResourceLocation currentRecipe() { return be.currentJob() == null ? null : be.currentJob().id(); }

    @Override public int progress() { return be.progressPercent(); }
    @Override public int energy() { return be.energyStored(); }
    @Override public void setEnabled(boolean on) { be.setApiEnabled(on); }
    @Override public boolean isEnabled() { return be.apiEnabled(); }

    @Override
    public CraftResult requestCraft(ResourceLocation item, long amount) {
        var it = BuiltInRegistries.ITEM.getOptional(item).orElse(null);
        boolean ok = be.craft.request(it, amount);
        return new CraftResult(ok, be.craft.state(), be.craft.detail());
    }

    @Override public void cancelCraft() { be.craft.reset(); }

    @Override
    public CraftInfo craft() {
        var c = be.craft;
        return new CraftInfo(c.item(), c.amount(), c.progress(), c.state(), c.detail());
    }
}
