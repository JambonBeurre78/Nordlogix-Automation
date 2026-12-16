package com.jambonbeurre78.automation.compat.emi;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.mfg.FabMenu;
import com.jambonbeurre78.automation.mfg.MachineKind;
import com.jambonbeurre78.automation.mfg.MachiningRecipe;
import com.jambonbeurre78.automation.mfg.Mfg;
import com.jambonbeurre78.automation.mfg.ProgramKeyItem;
import dev.emi.emi.api.EmiEntrypoint;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiPlayerInventory;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.recipe.handler.EmiCraftContext;
import dev.emi.emi.api.recipe.handler.StandardRecipeHandler;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.WidgetHolder;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.RecipeHolder;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * EMI (optional, found by its annotation only when EMI is installed; EMI also feeds JEI-style viewers through its own bridges): one recipe
 * category per machine kind with every machining recipe (inputs, output, program key, tool, time, energy, process value), the machines as
 * workstations, and "fill" of the machine GUI from the recipe screen (EMI's standard handler: it moves the inputs from the inventory).
 */
@EmiEntrypoint
public final class NxEmiPlugin implements EmiPlugin {
    private static final Map<MachineKind, EmiRecipeCategory> CATEGORIES = new EnumMap<>(MachineKind.class);

    @Override
    public void register(EmiRegistry reg) {
        for (MachineKind k : MachineKind.values()) {
            EmiRecipeCategory cat = new EmiRecipeCategory(Automation.id("machining/" + k.id()), EmiStack.of(Mfg.MACHINE_ITEMS.get(k).get())) {
                @Override
                public Component getName() { return Component.translatable("emi.category.mcautomation.machining", Component.translatable("block.mcautomation." + k.blockId)); }
            };
            CATEGORIES.put(k, cat);
            reg.addCategory(cat);
            reg.addWorkstation(cat, EmiStack.of(Mfg.MACHINE_ITEMS.get(k).get()));
            for (var e : Mfg.CONTROLLERS.entrySet())
                if (e.getValue().get().layout.kind == k) reg.addWorkstation(cat, EmiStack.of(Mfg.CONTROLLER_ITEMS.get(e.getKey()).get()));
        }
        for (RecipeHolder<MachiningRecipe> h : reg.getRecipeManager().getAllRecipesFor(Mfg.RECIPE_TYPE.get())) {
            MachineKind k = h.value().kind();
            if (k != null) reg.addRecipe(new MachiningEmiRecipe(CATEGORIES.get(k), h));
        }
        reg.addRecipeHandler(Mfg.MENU.get(), new Handler());
    }

    /** Fills the machine's input slots from the player's inventory. */
    private static final class Handler implements StandardRecipeHandler<FabMenu> {
        @Override public List<Slot> getInputSources(FabMenu m) { return new ArrayList<>(m.slots.subList(5, m.slots.size())); }
        @Override public List<Slot> getCraftingSlots(FabMenu m) { return List.of(m.slots.get(0), m.slots.get(1)); }
        @Override public boolean supportsRecipe(EmiRecipe r) { return r instanceof MachiningEmiRecipe; }
        @Override public EmiPlayerInventory getInventory(AbstractContainerScreen<FabMenu> s) { return StandardRecipeHandler.super.getInventory(s); }
        @Override public boolean canCraft(EmiRecipe r, EmiCraftContext<FabMenu> c) {
            return r instanceof MachiningEmiRecipe m && c.getScreenHandler().kind == m.kind() && StandardRecipeHandler.super.canCraft(r, c);
        }
    }

    private static final class MachiningEmiRecipe implements EmiRecipe {
        private final EmiRecipeCategory category;
        private final RecipeHolder<MachiningRecipe> holder;
        private final List<EmiIngredient> inputs = new ArrayList<>(), catalysts = new ArrayList<>();
        private final EmiStack output;

        MachiningEmiRecipe(EmiRecipeCategory category, RecipeHolder<MachiningRecipe> holder) {
            this.category = category;
            this.holder = holder;
            MachiningRecipe r = holder.value();
            for (var s : r.inputs()) inputs.add(EmiIngredient.of(s.ingredient(), s.count()));
            output = EmiStack.of(r.result());
            List<EmiStack> keys = new ArrayList<>();
            for (var i : Mfg.ITEMS.values()) if (i.get() instanceof ProgramKeyItem k && k.kind == r.kind() && k.has(r.program())) keys.add(EmiStack.of(k));
            if (!keys.isEmpty()) catalysts.add(EmiIngredient.of(keys));
            if (!r.tool().isEmpty()) {
                Item t = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(r.tool())).orElse(null);
                if (t != null) catalysts.add(EmiStack.of(t));
            }
        }

        MachineKind kind() { return holder.value().kind(); }

        @Override public EmiRecipeCategory getCategory() { return category; }
        @Override public ResourceLocation getId() { return holder.id(); }
        @Override public List<EmiIngredient> getInputs() { return inputs; }
        @Override public List<EmiIngredient> getCatalysts() { return catalysts; }
        @Override public List<EmiStack> getOutputs() { return List.of(output); }
        @Override public int getDisplayWidth() { return 120; }
        @Override public int getDisplayHeight() { return 66; }
        @Override public RecipeHolder<?> getBackingRecipe() { return holder; }

        @Override
        public void addWidgets(WidgetHolder w) {
            MachiningRecipe r = holder.value();
            for (int i = 0; i < inputs.size(); i++) w.addSlot(inputs.get(i), i * 18, 0);
            w.addSlot(catalysts.isEmpty() ? EmiStack.EMPTY : catalysts.get(0), 0, 22).catalyst(true);
            w.addSlot(catalysts.size() < 2 ? EmiStack.EMPTY : catalysts.get(1), 18, 22).catalyst(true);
            w.addFillingArrow(50, 8, r.ticks() * 50);
            w.addSlot(output, 84, 4).large(true).recipeContext(this);
            w.addText(Component.translatable("emi.mcautomation.machining.program", Component.translatable("program.mcautomation." + r.program())).getVisualOrderText(), 0, 46, 0xFFFFFF, true);
            w.addText(Component.translatable("emi.mcautomation.machining.time", String.format("%.1f", r.ticks() / 20.0), r.fe()).getVisualOrderText(), 0, 56, 0xAAAAAA, false);
            if (r.value() > 0)
                w.addText(Component.translatable("emi.mcautomation.machining.value", r.value(), r.kind().unit).getVisualOrderText(), 60, 56, 0xAAAAAA, false);
            if (!r.tool().isEmpty()) w.addTooltipText(List.of(Component.translatable("emi.mcautomation.machining.tool", r.wear())), 18, 22, 18, 18);
        }
    }
}
