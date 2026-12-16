package com.jambonbeurre78.automation.compat.jade;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.api.MachiningMachine;
import com.jambonbeurre78.automation.api.NordlogixApi;
import com.jambonbeurre78.automation.mfg.FabBlock;
import com.jambonbeurre78.automation.mfg.FabBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.config.IPluginConfig;

import java.util.Locale;

/** Jade (optional): looking at a machining machine (or the controller of a multiblock) shows its status, program, recipe, progress and autocraft request. */
@WailaPlugin
public final class NxMachineJadePlugin implements IWailaPlugin {
    static final ResourceLocation UID = Automation.id("machine");

    @Override
    public void register(IWailaCommonRegistration registration) {
        registration.registerBlockDataProvider(Data.INSTANCE, FabBlockEntity.class);
    }

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.registerBlockComponent(View.INSTANCE, FabBlock.class);
    }

    enum Data implements IServerDataProvider<BlockAccessor> {
        INSTANCE;

        @Override
        public ResourceLocation getUid() { return UID; }

        @Override
        public void appendServerData(CompoundTag data, BlockAccessor accessor) {
            if (!(accessor.getBlockEntity() instanceof FabBlockEntity be)) return;
            MachiningMachine m = NordlogixApi.of(be);
            data.putString("Status", m.status().name().toLowerCase(Locale.ROOT));
            data.putInt("Progress", m.progress());
            data.putString("Programs", String.join(",", new java.util.TreeSet<>(m.programs())));
            if (m.currentRecipe() != null) data.putString("Recipe", m.currentRecipe().toString());
            var c = m.craft();
            data.putString("Craft", c.state().id());
            if (c.item() != null) data.putString("CraftItem", c.item().toString());
            data.putLong("CraftAmount", c.amount());
            data.putInt("CraftProgress", c.progress());
            data.putBoolean("Held", !m.isEnabled());
        }
    }

    enum View implements IBlockComponentProvider {
        INSTANCE;

        @Override
        public ResourceLocation getUid() { return UID; }

        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            var d = accessor.getServerData();
            if (!d.contains("Status")) return;
            String st = d.getString("Status");
            tooltip.add(Component.translatable("jade.mcautomation.machine.status", Component.translatable("jade.mcautomation.machine.st." + st))
                    .withStyle(st.equals("running") ? ChatFormatting.GREEN : ChatFormatting.GRAY));
            String progs = d.getString("Programs");
            if (!progs.isEmpty()) {
                var list = Component.empty();
                String sep = "";
                for (String p : progs.split(",")) { list.append(sep).append(Component.translatable("program.mcautomation." + p)); sep = ", "; }
                tooltip.add(Component.translatable("jade.mcautomation.machine.programs", list).withStyle(ChatFormatting.YELLOW));
            }
            if (d.contains("Recipe")) tooltip.add(Component.translatable("jade.mcautomation.machine.recipe", d.getString("Recipe"), d.getInt("Progress")));
            if (d.getBoolean("Held")) tooltip.add(Component.translatable("jade.mcautomation.machine.held").withStyle(ChatFormatting.RED));
            String craft = d.getString("Craft");
            if (!craft.isEmpty() && !craft.equals("idle"))
                tooltip.add(Component.translatable("jade.mcautomation.machine.craft", d.getLong("CraftAmount"), d.getString("CraftItem"),
                        Component.translatable("jade.mcautomation.machine.craft." + craft), d.getInt("CraftProgress")).withStyle(ChatFormatting.AQUA));
        }
    }
}
