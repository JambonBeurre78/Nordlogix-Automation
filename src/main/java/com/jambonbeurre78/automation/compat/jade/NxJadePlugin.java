package com.jambonbeurre78.automation.compat.jade;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.cabinet.CabinetSectionBlock;
import com.jambonbeurre78.automation.cabinet.SectionBlockEntity;
import com.jambonbeurre78.automation.io.AnalogBlock;
import com.jambonbeurre78.automation.io.IoBlock;
import com.jambonbeurre78.automation.io.LightControllerBlock;
import com.jambonbeurre78.automation.io.ModuleNode;
import com.jambonbeurre78.automation.io.MotorTerminalBlock;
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

/**
 * Jade (optional, found by its annotation only when Jade is installed): looking at a PLC cabinet shows its name,
 * RUN / STOP, fault, scan time and the ME channels it uses (from the synced copy of the head section); looking at a field
 * module shows its channel and the state / value it reads or drives (sent by the server).
 */
@WailaPlugin
public final class NxJadePlugin implements IWailaPlugin {
    static final ResourceLocation CABINET_UID = Automation.id("cabinet");
    static final ResourceLocation MODULE_UID = Automation.id("module");

    @Override
    public void register(IWailaCommonRegistration registration) {
        registration.registerBlockDataProvider(ModuleData.INSTANCE, ModuleNode.class);
    }

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.registerBlockComponent(Cabinet.INSTANCE, CabinetSectionBlock.class);
        registration.registerBlockComponent(Module.INSTANCE, IoBlock.class);
        registration.registerBlockComponent(Module.INSTANCE, AnalogBlock.class);
        registration.registerBlockComponent(Module.INSTANCE, MotorTerminalBlock.class);
        registration.registerBlockComponent(Module.INSTANCE, LightControllerBlock.class);
    }

    /** What a cabinet shows, from its head section (either half of any section of the cabinet). */
    enum Cabinet implements IBlockComponentProvider {
        INSTANCE;

        @Override
        public ResourceLocation getUid() { return CABINET_UID; }

        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            var level = accessor.getLevel();
            var head = SectionBlockEntity.headOf(level, CabinetSectionBlock.lower(accessor.getPosition(), accessor.getBlockState()));
            if (head == null) return;
            tooltip.add(Component.translatable("jade.mcautomation.plc", head.customName().isEmpty() ? "PLC" : head.customName()));
            tooltip.add(Component.translatable(head.plc.running ? "jade.mcautomation.run" : "jade.mcautomation.stop")
                    .withStyle(head.plc.running ? ChatFormatting.GREEN : ChatFormatting.GOLD));
            tooltip.add(Component.translatable("screen.mcautomation.fault." + head.fault().name().toLowerCase(Locale.ROOT)).withStyle(
                    head.fault() == com.jambonbeurre78.automation.cabinet.Hardware.Fault.NONE ? ChatFormatting.GRAY : ChatFormatting.RED));
            tooltip.add(Component.translatable("jade.mcautomation.scan", String.format(Locale.ROOT, "%.2f", head.scanMicros() / 1000.0)));
            tooltip.add(Component.translatable("jade.mcautomation.channels", head.channelsUsed()));
            if (head.ownerId() != null)
                tooltip.add(Component.translatable(head.isLocked() ? "jade.mcautomation.owner_locked" : "jade.mcautomation.owner", head.ownerName()).withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    /** Server side: the channel, kind and live value of a field module. */
    enum ModuleData implements IServerDataProvider<BlockAccessor> {
        INSTANCE;

        @Override
        public ResourceLocation getUid() { return MODULE_UID; }

        @Override
        public void appendServerData(CompoundTag data, BlockAccessor accessor) {
            if (!(accessor.getBlockEntity() instanceof ModuleNode m)) return;
            data.putString("Kind", m.kindName());
            data.putInt("Ch", m.channel());
            if (m.isAnalog()) {
                data.putInt("Mode", m.mode());
                data.putFloat("Lo", m.lo());
                data.putFloat("Hi", m.hi());
                int p = m.isOutput() ? m.getBlockState().getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.POWER) : m.strength();
                data.putInt("Power", p);
                data.putFloat("Value", m.scaleIn(p));
            } else if (m.isDigital()) {
                data.putBoolean("On", m.isOutput() ? m.getBlockState().getValue(IoBlock.LIT) : m.signal());
            } else if (m.isTerminal()) {
                data.putInt("Power", m.getBlockState().getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.POWER));
            }
        }
    }

    enum Module implements IBlockComponentProvider {
        INSTANCE;

        @Override
        public ResourceLocation getUid() { return MODULE_UID; }

        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            var d = accessor.getServerData();
            if (!d.contains("Kind")) return;
            String kind = d.getString("Kind");
            int ch = d.getInt("Ch");
            switch (kind) {
                case "DI", "DQ" -> {
                    tooltip.add(Component.translatable("jade.mcautomation.module." + kind, (kind.equals("DI") ? "%I" : "%Q") + (ch / 8) + "." + (ch % 8)));
                    boolean on = d.getBoolean("On");
                    tooltip.add(Component.translatable(on ? "jade.mcautomation.on" : "jade.mcautomation.off").withStyle(on ? ChatFormatting.GREEN : ChatFormatting.GRAY));
                }
                case "AI", "AQ" -> {
                    tooltip.add(Component.translatable("jade.mcautomation.module." + kind, (kind.equals("AI") ? "%IW" : "%QW") + ch));
                    int mode = d.getInt("Mode");
                    String v = mode == ModuleNode.RAW ? Integer.toString(d.getInt("Power")) : String.format(Locale.ROOT, "%.1f", d.getFloat("Value"));
                    tooltip.add(Component.translatable("jade.mcautomation.value", v, d.getInt("Power")));
                    tooltip.add(Component.translatable(mode == ModuleNode.PERCENT ? "message.mcautomation.analog.percent" : mode == ModuleNode.RANGE
                            ? "message.mcautomation.analog.range" : "message.mcautomation.analog.raw", d.getFloat("Lo"), d.getFloat("Hi")).withStyle(ChatFormatting.DARK_GRAY));
                }
                case "TERM" -> {
                    tooltip.add(Component.translatable("jade.mcautomation.module.TERM", "D" + ch));
                    tooltip.add(Component.translatable("jade.mcautomation.value", d.getInt("Power"), d.getInt("Power")));
                }
                default -> tooltip.add(Component.translatable("jade.mcautomation.module.LIGHT", ch));
            }
        }
    }
}
