package com.jambonbeurre78.automation.mfg;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import com.mojang.serialization.Codec;

import java.util.ArrayList;
import java.util.List;

/**
 * A machining job: what a machine of a kind makes from one or two inputs, with a given part program (on the USB key), a tool that
 * wears and a process value (spindle rpm, laser watts, temperature). Data driven: a modpack can add or replace recipes.
 * <pre>{"type":"mcautomation:machining","machine":"lathe","program":"shaft","inputs":[{"ingredient":{"tag":"c:ingots/iron"},"count":1}],
 *  "result":{"id":"mcautomation:steel_shaft","count":1},"ticks":80,"fe":40,"tool":"mcautomation:turning_insert","wear":1,"value":2400}</pre>
 */
public record MachiningRecipe(String machine, String program, List<SizedIngredient> inputs, ItemStack result, int ticks, int fe, String tool,
                              int wear, int value) implements Recipe<FabInput> {

    public MachineKind kind() { return MachineKind.byId(machine); }

    /** Does this stack fit an ingredient of the recipe? */
    public boolean accepts(ItemStack s) {
        for (SizedIngredient i : inputs) if (i.ingredient().test(s)) return true;
        return false;
    }

    /**
     * Which slot feeds which ingredient (a, b), or null when the two inputs do not satisfy the recipe. Ingredients and slots are matched in either
     * order; every input slot must be used by an ingredient and have its count.
     */
    public int[] assign(FabInput in) {
        ItemStack[] s = {in.a(), in.b()};
        int n = inputs.size();
        int used = (s[0].isEmpty() ? 0 : 1) + (s[1].isEmpty() ? 0 : 1);
        if (used != n) return null;
        if (n == 1) {
            int slot = s[0].isEmpty() ? 1 : 0;
            return inputs.get(0).test(s[slot]) ? new int[]{slot, -1} : null;
        }
        if (inputs.get(0).test(s[0]) && inputs.get(1).test(s[1])) return new int[]{0, 1};
        if (inputs.get(0).test(s[1]) && inputs.get(1).test(s[0])) return new int[]{1, 0};
        return null;
    }

    @Override
    public boolean matches(FabInput in, Level level) { return assign(in) != null; }

    @Override
    public ItemStack assemble(FabInput in, HolderLookup.Provider reg) { return result.copy(); }

    @Override
    public boolean canCraftInDimensions(int w, int h) { return true; }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider reg) { return result; }

    @Override
    public boolean isSpecial() { return true; }

    @Override
    public RecipeSerializer<?> getSerializer() { return Mfg.SERIALIZER.get(); }

    @Override
    public RecipeType<?> getType() { return Mfg.RECIPE_TYPE.get(); }

    public static final class Serializer implements RecipeSerializer<MachiningRecipe> {
        private static final MapCodec<MachiningRecipe> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.STRING.fieldOf("machine").forGetter(MachiningRecipe::machine),
                Codec.STRING.fieldOf("program").forGetter(MachiningRecipe::program),
                SizedIngredient.NESTED_CODEC.listOf(1, 2).fieldOf("inputs").forGetter(MachiningRecipe::inputs),
                ItemStack.STRICT_CODEC.fieldOf("result").forGetter(MachiningRecipe::result),
                Codec.INT.fieldOf("ticks").forGetter(MachiningRecipe::ticks),
                Codec.INT.optionalFieldOf("fe", 40).forGetter(MachiningRecipe::fe),
                Codec.STRING.optionalFieldOf("tool", "").forGetter(MachiningRecipe::tool),
                Codec.INT.optionalFieldOf("wear", 1).forGetter(MachiningRecipe::wear),
                Codec.INT.optionalFieldOf("value", 0).forGetter(MachiningRecipe::value)
        ).apply(i, MachiningRecipe::new));

        private static final StreamCodec<RegistryFriendlyByteBuf, MachiningRecipe> STREAM = StreamCodec.of((buf, r) -> {
            ByteBufCodecs.STRING_UTF8.encode(buf, r.machine);
            ByteBufCodecs.STRING_UTF8.encode(buf, r.program);
            buf.writeVarInt(r.inputs.size());
            for (SizedIngredient s : r.inputs) SizedIngredient.STREAM_CODEC.encode(buf, s);
            ItemStack.STREAM_CODEC.encode(buf, r.result);
            buf.writeVarInt(r.ticks);
            buf.writeVarInt(r.fe);
            ByteBufCodecs.STRING_UTF8.encode(buf, r.tool);
            buf.writeVarInt(r.wear);
            buf.writeVarInt(r.value);
        }, buf -> {
            String machine = ByteBufCodecs.STRING_UTF8.decode(buf), program = ByteBufCodecs.STRING_UTF8.decode(buf);
            int n = buf.readVarInt();
            List<SizedIngredient> in = new ArrayList<>();
            for (int k = 0; k < n; k++) in.add(SizedIngredient.STREAM_CODEC.decode(buf));
            ItemStack result = ItemStack.STREAM_CODEC.decode(buf);
            int ticks = buf.readVarInt(), fe = buf.readVarInt();
            String tool = ByteBufCodecs.STRING_UTF8.decode(buf);
            return new MachiningRecipe(machine, program, in, result, ticks, fe, tool, buf.readVarInt(), buf.readVarInt());
        });

        @Override
        public MapCodec<MachiningRecipe> codec() { return CODEC; }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, MachiningRecipe> streamCodec() { return STREAM; }
    }
}
