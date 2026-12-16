package com.jambonbeurre78.automation.api;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.jambonbeurre78.automation.mfg.MachiningRecipe;
import com.jambonbeurre78.automation.mfg.Mfg;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.resources.ResourceLocation;

import java.util.Optional;

/** Reads / writes the JSON of a machining recipe (the schema of docs/API.md), the same one datapacks, KubeJS {@code event.custom} and CraftTweaker {@code addJsonRecipe} use. */
public final class MachiningJson {
    private MachiningJson() {}

    /** Parses a recipe JSON (with or without the "type" member). Empty with the codec error in {@code error[0]} when invalid. */
    public static Optional<MachiningRecipe> parse(JsonElement json, HolderLookup.Provider reg, String[] error) {
        var res = Mfg.SERIALIZER.get().codec().codec().parse(RegistryOps.create(JsonOps.INSTANCE, reg), json);
        if (error != null && error.length > 0) error[0] = res.error().map(e -> e.message()).orElse("");
        return res.result();
    }

    /** The JSON of a recipe, "type" included. */
    public static JsonObject toJson(MachiningRecipe r, HolderLookup.Provider reg) {
        JsonElement e = Mfg.SERIALIZER.get().codec().codec().encodeStart(RegistryOps.create(JsonOps.INSTANCE, reg), r).getOrThrow();
        JsonObject o = new JsonObject();
        o.addProperty("type", "mcautomation:machining");
        e.getAsJsonObject().entrySet().forEach(en -> o.add(en.getKey(), en.getValue()));
        return o;
    }

    /** Parses a recipe the way the recipe manager does (file JSON), giving a holder. */
    public static RecipeHolder<MachiningRecipe> holder(ResourceLocation id, JsonObject json, HolderLookup.Provider reg) {
        return parse(json, reg, null).map(r -> new RecipeHolder<>(id, r)).orElseThrow(() -> new IllegalArgumentException("invalid machining recipe " + id));
    }
}
