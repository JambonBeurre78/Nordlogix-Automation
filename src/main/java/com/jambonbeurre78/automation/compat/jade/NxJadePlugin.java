package com.jambonbeurre78.automation.compat.jade;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.cabinet.CabinetSectionBlock;
import com.jambonbeurre78.automation.cabinet.SectionBlockEntity;
import com.jambonbeurre78.automation.io.AnalogBlock;
import com.jambonbeurre78.automation.io.IoBlock;
import com.jambonbeurre78.automation.io.LightControllerBlock;
import com.jambonbeurre78.automation.io.ModuleNode;
import com.jambonbeurre78.automation.io.MotorTerminalBlock;
import com.jambonbeurre78.automation.robot.RobotBlock;
import com.jambonbeurre78.automation.robot.RobotBlockEntity;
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
    static final ResourceLocation ROBOT_UID = Automation.id("robot");
    static final ResourceLocation SENSOR_UID = Automation.id("sensor");

    @Override
    public void register(IWailaCommonRegistration registration) {
        registration.registerBlockDataProvider(ModuleData.INSTANCE, ModuleNode.class);
        registration.registerBlockDataProvider(RobotData.INSTANCE, RobotBlockEntity.class);
        registration.registerBlockDataProvider(SensorData.INSTANCE, com.jambonbeurre78.automation.sensor.SensorNode.class);
    }

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.registerBlockComponent(Cabinet.INSTANCE, CabinetSectionBlock.class);
        registration.registerBlockComponent(Module.INSTANCE, IoBlock.class);
        registration.registerBlockComponent(Module.INSTANCE, AnalogBlock.class);
        registration.registerBlockComponent(Module.INSTANCE, MotorTerminalBlock.class);
        registration.registerBlockComponent(Module.INSTANCE, LightControllerBlock.class);
        registration.registerBlockComponent(Robot.INSTANCE, RobotBlock.class);
        registration.registerBlockComponent(Sensor.INSTANCE, com.jambonbeurre78.automation.sensor.SensorBlock.class);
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

    /** Server side: state, program, step, gripper content and energy of a robot. */
    enum RobotData implements IServerDataProvider<BlockAccessor> {
        INSTANCE;

        @Override
        public ResourceLocation getUid() { return ROBOT_UID; }

        @Override
        public void appendServerData(CompoundTag data, BlockAccessor accessor) {
            if (!(accessor.getBlockEntity() instanceof RobotBlockEntity r)) return;
            data.putString("Name", r.displayName());
            data.putInt("Status", r.statusWord());
            data.putInt("Prog", r.program());
            data.putInt("Step", r.logic.stepWord());
            data.putInt("Held", r.heldCount());
            data.putString("HeldName", r.heldName());
            data.putInt("Energy", r.energy());
            data.putBoolean("Net", r.networked());
            data.putString("Model", r.model().label);
            data.putInt("Reach", r.model().reach);
        }
    }

    enum Robot implements IBlockComponentProvider {
        INSTANCE;

        @Override
        public ResourceLocation getUid() { return ROBOT_UID; }

        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            var d = accessor.getServerData();
            if (!d.contains("Status")) return;
            int st = d.getInt("Status"), code = st >> 8 & 0xFF;
            tooltip.add(Component.translatable("jade.mcautomation.robot", d.getString("Name")));
            tooltip.add(Component.translatable("jade.mcautomation.robot.model", d.getString("Model"), d.getInt("Reach")).withStyle(ChatFormatting.DARK_GRAY));
            if (code != 0) tooltip.add(Component.translatable("nx.mcautomation.robot.fault." + code).withStyle(ChatFormatting.RED));
            else tooltip.add(Component.translatable((st & 4) != 0 ? "nx.mcautomation.robot.state.done" : (st & 16) != 0 ? "nx.mcautomation.robot.state.waiting"
                    : (st & 2) != 0 ? "nx.mcautomation.robot.state.running" : "nx.mcautomation.robot.state.ready").withStyle((st & 2) != 0 ? ChatFormatting.GREEN : ChatFormatting.GRAY));
            tooltip.add(Component.translatable("jade.mcautomation.robot.program", d.getInt("Prog") + 1, d.getInt("Step"))
                    .append(Component.literal("  ")).append(Component.translatable(d.getBoolean("Net") ? "nx.mcautomation.robot.plc" : "nx.mcautomation.robot.local")));
            tooltip.add(d.getInt("Held") > 0 ? Component.translatable("jade.mcautomation.robot.holding", d.getInt("Held"), d.getString("HeldName"))
                    : Component.translatable("nx.mcautomation.robot.empty"));
            tooltip.add(Component.translatable("jade.mcautomation.robot.energy", d.getInt("Energy")).withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    /** Server side: what a sensor or encoder reads. */
    enum SensorData implements IServerDataProvider<BlockAccessor> {
        INSTANCE;

        @Override
        public ResourceLocation getUid() { return SENSOR_UID; }

        @Override
        public void appendServerData(CompoundTag data, BlockAccessor accessor) {
            if (!(accessor.getBlockEntity() instanceof com.jambonbeurre78.automation.sensor.SensorNode s)) return;
            var k = s.kind();
            data.putString("Name", s.displayName());
            data.putInt("Ch", s.channel());
            data.putBoolean("Dig", k.digital);
            data.putBoolean("Ana", k.analog);
            data.putBoolean("Cnt", k.counter);
            data.putBoolean("On", s.digital());
            data.putFloat("Val", s.analog());
            data.putBoolean("Src", s.hasSource());
            data.putLong("Count", s.hsc.count);
            data.putInt("Rpm", (int) Math.round(s.rpm()));
            data.putBoolean("NeedsSrc", k == com.jambonbeurre78.automation.sensor.SensorKind.LEVEL || k == com.jambonbeurre78.automation.sensor.SensorKind.TEMPERATURE);
        }
    }

    enum Sensor implements IBlockComponentProvider {
        INSTANCE;

        @Override
        public ResourceLocation getUid() { return SENSOR_UID; }

        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            var d = accessor.getServerData();
            if (!d.contains("Name")) return;
            int ch = d.getInt("Ch");
            tooltip.add(Component.translatable("jade.mcautomation.sensor", d.getString("Name")));
            if (d.getBoolean("Dig")) tooltip.add(Component.literal("%I" + ch / 8 + "." + ch % 8 + "  ").append(Component.translatable(d.getBoolean("On")
                    ? "nx.mcautomation.sensor.on" : "nx.mcautomation.sensor.off")).withStyle(d.getBoolean("On") ? ChatFormatting.GREEN : ChatFormatting.GRAY));
            if (d.getBoolean("Ana")) tooltip.add(d.getBoolean("NeedsSrc") && !d.getBoolean("Src") ? Component.translatable("jade.mcautomation.sensor.nosource").withStyle(ChatFormatting.GRAY)
                    : Component.translatable("jade.mcautomation.sensor.value", String.format(Locale.ROOT, "%.1f", d.getFloat("Val"))));
            if (d.getBoolean("Cnt")) tooltip.add(Component.translatable("jade.mcautomation.sensor.count", d.getLong("Count"), d.getInt("Rpm")));
        }
    }
}
