package com.jambonbeurre78.automation.electrotech;

import com.jambonbeurre78.automation.electrotech.core.Comp;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.config.IPluginConfig;

import java.util.Locale;

/**
 * Jade (optional): looking at a wiring cabinet shows its devices and wires and its buffer; with the door open, the device
 * under the cursor with its state (coil energised, contacts, overload heat ...) and the terminal it points at. The state
 * comes from the copy of the block entity the client holds, which carries every device state.
 */
@WailaPlugin
public final class ElectrotechJade implements IWailaPlugin {
    static final ResourceLocation UID = Electrotech.id("electrotech_cabinet");

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.registerBlockComponent(Cabinet.INSTANCE, CabinetBlock.class);
    }

    enum Cabinet implements IBlockComponentProvider {
        INSTANCE;

        @Override
        public ResourceLocation getUid() { return UID; }

        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            CabinetBlockEntity be = CabinetBlock.originEntity(accessor.getLevel(), accessor.getPosition(), accessor.getBlockState());
            if (be == null) return;
            tooltip.add(Component.translatable("electrotech.jade.cabinet", be.comps.size(), be.wires.size()));
            tooltip.add(Component.translatable(be.isOpen() ? "electrotech.jade.door_open" : "electrotech.jade.door_closed").withStyle(ChatFormatting.GRAY));
            tooltip.add(Component.translatable("electrotech.jade.energy", be.energy()).withStyle(ChatFormatting.GOLD));
            for (Comp c : be.comps)
                if (c.type.kind == com.jambonbeurre78.automation.electrotech.core.ComponentType.Kind.CPU)
                    tooltip.add(Component.translatable("electrotech.jade.plc", Component.translatable(c.pos == 1 ? "electrotech.state.run" : "electrotech.state.stop")));
            var player = accessor.getPlayer();
            double[] uv = Interact.look(be, player, be.isOpen());
            if (uv == null) return;
            int[] t = be.isOpen() ? Geometry.terminalAt(be.kind(), be.comps, uv[0], uv[1], Interact.REACH) : null;
            if (t != null) {
                Comp c = be.comps.get(t[0]);
                tooltip.add(Component.translatable("electrotech.jade.device", Component.translatable("electrotech.component." + c.type.id), describe(c)));
                tooltip.add(Component.translatable("electrotech.jade.terminal", c.terminalName(t[1]), wiresOn(be, c, t[1])).withStyle(ChatFormatting.AQUA));
                return;
            }
            int[] cell = Geometry.cellAt(be.kind(), uv[0], uv[1]);
            Comp c = cell == null ? null : Geometry.compAt(be.comps, cell[0], cell[1]);
            if (c != null && (be.isOpen() || c.type.panel))
                tooltip.add(Component.translatable("electrotech.jade.device", Component.translatable("electrotech.component." + c.type.id), describe(c)));
        }

        private static String wiresOn(CabinetBlockEntity be, Comp c, int term) {
            int n = 0;
            for (var w : be.wires) if (w.touches(be.id(), c.id, term)) n++;
            return n + " x";
        }
    }

    static Component state(String key, Object... a) {
        return Component.translatable("electrotech.state." + key, a);
    }

    /** One line on the state of a device. */
    static Component describe(Comp c) {
        return switch (c.type.kind) {
            case RELAY, CONTACTOR -> state(c.coil ? "coil_on" : "coil_off");
            case LAMP -> state(c.coil ? "lit" : "unlit");
            case PB_NO, PB_NC -> state(c.pressed > 0 ? "pressed" : "released");
            case ESTOP -> state(c.latched ? "latched" : "released");
            case SEL2, SEL3, KEY -> state("position", c.pos);
            case POT -> state("level", c.setting);
            case TIMER -> state("timer", c.setting, state(c.mode == 0 ? "on_delay" : "off_delay").getString() + ", " + state(c.out ? "contact_on" : "contact_off").getString());
            case OVERLOAD -> c.tripped ? state("tripped").copy().withStyle(ChatFormatting.RED) : state("heat", Math.round(c.heat * 100), c.setting);
            case MCB -> c.tripped ? state("tripped").copy().withStyle(ChatFormatting.RED) : state(c.pos > 0 ? "closed" : "open");
            case FUSE -> c.tripped ? state("tripped").copy().withStyle(ChatFormatting.RED) : state("ok");
            case PSU -> c.tripped ? state("supply_short").copy().withStyle(ChatFormatting.RED) : state(c.powered ? "supply_on" : "supply_off");
            case CPU -> Component.empty().append(state(c.pos == 1 ? "run" : "stop")).append(", ").append(state(c.powered ? "powered" : "unpowered"));
            case DQ -> Component.empty().append(state(c.powered ? "powered" : "unpowered")).append(", ")
                    .append(state("bits", String.format(Locale.ROOT, "%8s", Integer.toBinaryString(c.bits)).replace(' ', '0')));
            case DI, AI, AQ -> state(c.powered ? "powered" : "unpowered");
            default -> state("ok");
        };
    }
}
