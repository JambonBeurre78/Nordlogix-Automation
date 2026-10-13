package com.jambonbeurre78.automation;

import com.jambonbeurre78.automation.cabinet.CabinetSectionBlock;
import com.jambonbeurre78.automation.cabinet.ModuleKind;
import com.jambonbeurre78.automation.cabinet.RackModuleItem;
import com.jambonbeurre78.automation.cabinet.SectionBlockEntity;
import com.jambonbeurre78.automation.io.IoBlock;
import com.jambonbeurre78.automation.io.MotorTerminalBlock;
import com.jambonbeurre78.automation.menu.CabinetMenu;
import com.jambonbeurre78.automation.menu.RackMenu;
import com.jambonbeurre78.automation.net.PlcActionPayload;
import com.jambonbeurre78.automation.net.bus.FieldCableBlock;
import com.jambonbeurre78.automation.net.bus.ModemBlock;
import com.jambonbeurre78.automation.net.bus.BusNetwork;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Minecraft Automation (working name): industrial controller cabinets. Prototype. */
@Mod(Automation.MODID)
public final class Automation {
    public static final String MODID = "mcautomation";

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MODID);
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, MODID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    private static BlockBehaviour.Properties steel() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.5f, 6f).sound(SoundType.METAL)
                .requiresCorrectToolForDrops().noOcclusion();
    }

    public static final DeferredBlock<CabinetSectionBlock> SECTION = BLOCKS.register("cabinet_section", () -> new CabinetSectionBlock(steel()));
    public static final DeferredBlock<IoBlock> INPUT = BLOCKS.register("input_module", () -> new IoBlock(steel(), false));
    public static final DeferredBlock<IoBlock> OUTPUT = BLOCKS.register("output_module", () -> new IoBlock(steel(), true));
    public static final DeferredBlock<com.jambonbeurre78.automation.io.AnalogBlock> ANALOG_IN = BLOCKS.register("analog_input_module", () -> new com.jambonbeurre78.automation.io.AnalogBlock(steel(), false));
    public static final DeferredBlock<com.jambonbeurre78.automation.io.AnalogBlock> ANALOG_OUT = BLOCKS.register("analog_output_module", () -> new com.jambonbeurre78.automation.io.AnalogBlock(steel(), true));
    public static final DeferredBlock<MotorTerminalBlock> MOTOR_TERMINAL = BLOCKS.register("motor_terminal", () -> new MotorTerminalBlock(steel()));

    public static final DeferredBlock<FieldCableBlock> FIELD_CABLE = BLOCKS.register("field_cable",
            () -> new FieldCableBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GRAY).strength(0.6f).sound(SoundType.WOOL).noOcclusion(), false));
    public static final DeferredBlock<FieldCableBlock> FIELD_CABLE_DENSE = BLOCKS.register("field_cable_dense",
            () -> new FieldCableBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GRAY).strength(0.8f).sound(SoundType.WOOL).noOcclusion(), true));
    public static final DeferredBlock<ModemBlock> MODEM = BLOCKS.register("wireless_modem", () -> new ModemBlock(steel()));
    /** Creative only: endless energy for the field cables, to test without an energy mod. */
    public static final DeferredBlock<com.jambonbeurre78.automation.power.PowerFeedBlock> POWER_FEED = BLOCKS.register("creative_power_feed",
            () -> new com.jambonbeurre78.automation.power.PowerFeedBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED).strength(-1f, 3600000f)));

    public static final DeferredBlock<com.jambonbeurre78.automation.station.LaptopBlock> LAPTOP = BLOCKS.register("laptop",
            () -> new com.jambonbeurre78.automation.station.LaptopBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GRAY)
                    .strength(1f).sound(SoundType.METAL).noOcclusion()));

    public static final DeferredItem<BlockItem> LAPTOP_ITEM = ITEMS.registerSimpleBlockItem(LAPTOP);
    public static final DeferredItem<BlockItem> SECTION_ITEM = ITEMS.registerSimpleBlockItem(SECTION);
    public static final DeferredItem<com.jambonbeurre78.automation.net.bus.CableItem> FIELD_CABLE_ITEM = ITEMS.register("field_cable",
            () -> new com.jambonbeurre78.automation.net.bus.CableItem(FIELD_CABLE.get(), new net.minecraft.world.item.Item.Properties()));
    public static final DeferredItem<com.jambonbeurre78.automation.net.bus.CableItem> FIELD_CABLE_DENSE_ITEM = ITEMS.register("field_cable_dense",
            () -> new com.jambonbeurre78.automation.net.bus.CableItem(FIELD_CABLE_DENSE.get(), new net.minecraft.world.item.Item.Properties()));
    public static final DeferredItem<BlockItem> MODEM_ITEM = ITEMS.registerSimpleBlockItem(MODEM);
    public static final DeferredItem<BlockItem> POWER_FEED_ITEM = ITEMS.registerSimpleBlockItem(POWER_FEED);
    public static final DeferredItem<BlockItem> INPUT_ITEM = ITEMS.registerSimpleBlockItem(INPUT);
    public static final DeferredItem<BlockItem> OUTPUT_ITEM = ITEMS.registerSimpleBlockItem(OUTPUT);
    public static final DeferredItem<BlockItem> ANALOG_IN_ITEM = ITEMS.registerSimpleBlockItem(ANALOG_IN);
    public static final DeferredItem<BlockItem> ANALOG_OUT_ITEM = ITEMS.registerSimpleBlockItem(ANALOG_OUT);
    public static final DeferredItem<BlockItem> MOTOR_TERMINAL_ITEM = ITEMS.registerSimpleBlockItem(MOTOR_TERMINAL);
    public static final java.util.Map<ModuleKind, DeferredItem<RackModuleItem>> MODULES = new java.util.EnumMap<>(ModuleKind.class);

    static {
        for (ModuleKind k : ModuleKind.values())
            MODULES.put(k, ITEMS.register("module_" + k.id, () -> new RackModuleItem(new net.minecraft.world.item.Item.Properties(), k)));
    }

    public static RackModuleItem module(ModuleKind k) {
        return MODULES.get(k).get();
    }

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SectionBlockEntity>> SECTION_BE =
            BLOCK_ENTITIES.register("cabinet_section", () -> BlockEntityType.Builder.of(SectionBlockEntity::new, SECTION.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ModemBlock.ModemBlockEntity>> MODEM_BE =
            BLOCK_ENTITIES.register("wireless_modem", () -> BlockEntityType.Builder.of(ModemBlock.ModemBlockEntity::new, MODEM.get()).build(null));

    public static final DeferredBlock<com.jambonbeurre78.automation.net.bus.PatchCabinetBlock> PATCH_CABINET = BLOCKS.register("patch_cabinet",
            () -> new com.jambonbeurre78.automation.net.bus.PatchCabinetBlock(steel().noOcclusion()));
    public static final DeferredItem<BlockItem> PATCH_CABINET_ITEM = ITEMS.registerSimpleBlockItem(PATCH_CABINET);
    public static final DeferredBlock<com.jambonbeurre78.automation.io.ProbeBlock> PROBE = BLOCKS.register("data_probe", () -> new com.jambonbeurre78.automation.io.ProbeBlock(steel().noOcclusion()));
    public static final DeferredItem<BlockItem> PROBE_ITEM = ITEMS.registerSimpleBlockItem(PROBE);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.jambonbeurre78.automation.io.ProbeBlockEntity>> PROBE_BE =
            BLOCK_ENTITIES.register("data_probe", () -> BlockEntityType.Builder.of(com.jambonbeurre78.automation.io.ProbeBlockEntity::new, PROBE.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.jambonbeurre78.automation.power.PowerFeedBlock.Entity>> POWER_FEED_BE =
            BLOCK_ENTITIES.register("creative_power_feed", () -> BlockEntityType.Builder.of(com.jambonbeurre78.automation.power.PowerFeedBlock.Entity::new, POWER_FEED.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.jambonbeurre78.automation.station.LaptopBlockEntity>> LAPTOP_BE =
            BLOCK_ENTITIES.register("laptop", () -> BlockEntityType.Builder.of(com.jambonbeurre78.automation.station.LaptopBlockEntity::new, LAPTOP.get()).build(null));
    public static final DeferredHolder<MenuType<?>, MenuType<com.jambonbeurre78.automation.station.LaptopMenu>> LAPTOP_MENU =
            MENUS.register("laptop", () -> IMenuTypeExtension.create(com.jambonbeurre78.automation.station.LaptopMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<CabinetMenu>> CABINET_MENU =
            MENUS.register("cabinet", () -> IMenuTypeExtension.create(CabinetMenu::new));
    public static final DeferredHolder<MenuType<?>, MenuType<RackMenu>> RACK_MENU =
            MENUS.register("rack", () -> IMenuTypeExtension.create(RackMenu::new));

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.mcautomation"))
            .icon(() -> new ItemStack(SECTION_ITEM.get()))
            .displayItems((p, out) -> {
                out.accept(SECTION_ITEM.get());
                for (var m : MODULES.values()) out.accept(m.get());
                out.accept(INPUT_ITEM.get());
                out.accept(OUTPUT_ITEM.get());
                out.accept(ANALOG_IN_ITEM.get());
                out.accept(ANALOG_OUT_ITEM.get());
                out.accept(MOTOR_TERMINAL_ITEM.get());
                for (var item : java.util.List.of(FIELD_CABLE_ITEM.get(), FIELD_CABLE_DENSE_ITEM.get()))
                    for (var c : com.jambonbeurre78.automation.net.bus.CableColor.values())
                        out.accept(com.jambonbeurre78.automation.net.bus.CableItem.of(item, c));
                out.accept(MODEM_ITEM.get());
                out.accept(PROBE_ITEM.get());
                out.accept(PATCH_CABINET_ITEM.get());
                if (net.neoforged.fml.ModList.get().isLoaded("computercraft")) com.jambonbeurre78.automation.io.Peripherals.ACCESS = new com.jambonbeurre78.automation.compat.cc.NativePeripherals();
        out.accept(com.jambonbeurre78.automation.compat.ae2.Ae2Compat.COUPLER_ITEM.get());
                out.accept(LAPTOP_ITEM.get());
                out.accept(POWER_FEED_ITEM.get());
            }).build());

    public Automation(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        MENUS.register(modBus);
        TABS.register(modBus);
        com.jambonbeurre78.automation.compat.ae2.Ae2Compat.init(modBus);
        modBus.addListener(Automation::registerPayloads);
        modBus.addListener(Automation::registerCapabilities);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.RegisterCommandsEvent e) ->
                com.jambonbeurre78.automation.command.AutomationCommands.register(e.getDispatcher()));
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        var r = event.registrar("1");
        r.playToServer(PlcActionPayload.TYPE, PlcActionPayload.CODEC, PlcActionPayload::handle);
        r.playToServer(com.jambonbeurre78.automation.station.LaptopProjectPayload.TYPE, com.jambonbeurre78.automation.station.LaptopProjectPayload.CODEC,
                com.jambonbeurre78.automation.station.LaptopProjectPayload::handle);
        r.playToServer(com.jambonbeurre78.automation.station.LaptopPayload.TYPE, com.jambonbeurre78.automation.station.LaptopPayload.CODEC,
                com.jambonbeurre78.automation.station.LaptopPayload::handle);
    }

    private static final net.neoforged.neoforge.energy.IEnergyStorage ENDLESS = new net.neoforged.neoforge.energy.IEnergyStorage() {
        @Override public int receiveEnergy(int max, boolean simulate) { return 0; }
        @Override public int extractEnergy(int max, boolean simulate) { return max; }
        @Override public int getEnergyStored() { return Integer.MAX_VALUE; }
        @Override public int getMaxEnergyStored() { return Integer.MAX_VALUE; }
        @Override public boolean canExtract() { return true; }
        @Override public boolean canReceive() { return false; }
    };

    private static void registerCapabilities(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event) {
        var energy = net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK;
        // a cabinet section takes energy for its whole cabinet (into the head's buffer)
        event.registerBlock(energy, (level, pos, state, be, side) -> {
            SectionBlockEntity head = SectionBlockEntity.headOf(level, CabinetSectionBlock.lower(pos, state));
            return head == null ? null : head.energyIn;
        }, SECTION.get());
        // a field cable takes energy pushed by generators and hands it to the cabinets on its network
        event.registerBlock(energy, (level, pos, state, be, side) -> new net.neoforged.neoforge.energy.IEnergyStorage() {
            @Override
            public int receiveEnergy(int max, boolean simulate) {
                int done = 0;
                for (var s : BusNetwork.of(level, pos).sections) {
                    if (done >= max || !level.hasChunkAt(s)) break;
                    SectionBlockEntity head = SectionBlockEntity.headOf(level, s);
                    if (head != null) done += head.energyIn.receiveEnergy(max - done, simulate);
                }
                return done;
            }

            @Override public int extractEnergy(int max, boolean simulate) { return 0; }
            @Override public int getEnergyStored() { return 0; }
            @Override public int getMaxEnergyStored() { return 0; }
            @Override public boolean canExtract() { return false; }
            @Override public boolean canReceive() { return true; }
        }, FIELD_CABLE.get(), FIELD_CABLE_DENSE.get());
        event.registerBlock(energy, (level, pos, state, be, side) -> ENDLESS, POWER_FEED.get());
        if (net.neoforged.fml.ModList.get().isLoaded("computercraft")) com.jambonbeurre78.automation.compat.cc.PlcCompat.register(event);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
