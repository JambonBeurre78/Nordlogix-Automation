package com.jambonbeurre78.automation.compat.ae2;

import appeng.api.AECapabilities;
import appeng.api.parts.PartModels;
import appeng.items.parts.PartItem;
import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.part.AnalogPart;
import com.jambonbeurre78.automation.part.DigitalPart;
import com.jambonbeurre78.automation.part.MotorTerminalPart;
import com.jambonbeurre78.automation.part.NetworkAdapterPart;
import com.jambonbeurre78.automation.part.StockPart;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Everything that plugs into the ME network: the small peripherals (parts clipped on a cable, like AE2's buses) and the cabinets as nodes. */
public final class Ae2Compat {
    private Ae2Compat() {}

    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Automation.MODID);

    public static final DeferredItem<PartItem<NetworkAdapterPart>> ADAPTER = ITEMS.register("network_adapter",
            () -> new PartItem<>(new Item.Properties(), NetworkAdapterPart.class, NetworkAdapterPart::new));
    public static final DeferredItem<PartItem<DigitalPart>> DIGITAL_IN = ITEMS.register("digital_input",
            () -> new PartItem<>(new Item.Properties(), DigitalPart.class, i -> new DigitalPart(i, false)));
    public static final DeferredItem<PartItem<DigitalPart>> DIGITAL_OUT = ITEMS.register("digital_output",
            () -> new PartItem<>(new Item.Properties(), DigitalPart.class, i -> new DigitalPart(i, true)));
    public static final DeferredItem<PartItem<AnalogPart>> ANALOG_IN = ITEMS.register("analog_input",
            () -> new PartItem<>(new Item.Properties(), AnalogPart.class, i -> new AnalogPart(i, false)));
    public static final DeferredItem<PartItem<AnalogPart>> ANALOG_OUT = ITEMS.register("analog_output",
            () -> new PartItem<>(new Item.Properties(), AnalogPart.class, i -> new AnalogPart(i, true)));
    public static final DeferredItem<PartItem<MotorTerminalPart>> TERMINAL = ITEMS.register("motor_terminal",
            () -> new PartItem<>(new Item.Properties(), MotorTerminalPart.class, MotorTerminalPart::new));
    public static final DeferredItem<PartItem<StockPart>> STOCK = ITEMS.register("stock_reader",
            () -> new PartItem<>(new Item.Properties(), StockPart.class, StockPart::new));

    /** Every part item, for the creative tab. */
    public static java.util.List<DeferredItem<? extends Item>> partItems() {
        return java.util.List.of(ADAPTER, DIGITAL_IN, DIGITAL_OUT, ANALOG_IN, ANALOG_OUT, TERMINAL, STOCK);
    }

    public static void init(IEventBus modBus) {
        ITEMS.register(modBus);
        PartModels.registerModels(NetworkAdapterPart.models());
        PartModels.registerModels(DigitalPart.models());
        PartModels.registerModels(AnalogPart.models());
        PartModels.registerModels(MotorTerminalPart.models());
        PartModels.registerModels(StockPart.models());
        modBus.addListener(Ae2Compat::capabilities);
    }

    /** The cabinet sections, the laptop and the patch cabinet are nodes AE2 cables connect to. */
    private static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, Automation.SECTION_BE.get(), (be, ctx) -> be);
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, Automation.LAPTOP_BE.get(), (be, ctx) -> be);
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, Automation.PATCH_BE.get(), (be, ctx) -> be);
    }
}
