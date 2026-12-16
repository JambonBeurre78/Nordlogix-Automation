package com.jambonbeurre78.automation;

import com.jambonbeurre78.automation.cabinet.CabinetSectionBlock;
import com.jambonbeurre78.automation.cabinet.ModuleKind;
import com.jambonbeurre78.automation.cabinet.RackModuleItem;
import com.jambonbeurre78.automation.cabinet.SectionBlockEntity;
import com.jambonbeurre78.automation.menu.CabinetMenu;
import com.jambonbeurre78.automation.menu.RackMenu;
import com.jambonbeurre78.automation.net.PlcActionPayload;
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

/** Nordlogix Automation: industrial controller cabinets. */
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
    /** Redwell RX: the second PLC family (cards of the two families do not mix, the tags are shared like between Nordlogix PLCs). */
    public static final DeferredBlock<com.jambonbeurre78.automation.cabinet.RedwellCabinetBlock> RX_CABINET = BLOCKS.register("redwell_cabinet",
            () -> new com.jambonbeurre78.automation.cabinet.RedwellCabinetBlock(steel()));
    public static final DeferredBlock<com.jambonbeurre78.automation.cabinet.RedwellChassisBlock> RX_CHASSIS = BLOCKS.register("redwell_chassis",
            () -> new com.jambonbeurre78.automation.cabinet.RedwellChassisBlock(steel()));
    public static final DeferredBlock<com.jambonbeurre78.automation.io.IoBlock> INPUT = BLOCKS.register("input_module", () -> new com.jambonbeurre78.automation.io.IoBlock(steel(), false));
    public static final DeferredBlock<com.jambonbeurre78.automation.io.IoBlock> OUTPUT = BLOCKS.register("output_module", () -> new com.jambonbeurre78.automation.io.IoBlock(steel(), true));
    public static final DeferredBlock<com.jambonbeurre78.automation.io.AnalogBlock> ANALOG_IN = BLOCKS.register("analog_input_module", () -> new com.jambonbeurre78.automation.io.AnalogBlock(steel(), false));
    public static final DeferredBlock<com.jambonbeurre78.automation.io.AnalogBlock> ANALOG_OUT = BLOCKS.register("analog_output_module", () -> new com.jambonbeurre78.automation.io.AnalogBlock(steel(), true));
    public static final DeferredBlock<com.jambonbeurre78.automation.io.MotorTerminalBlock> MOTOR_TERMINAL = BLOCKS.register("motor_terminal", () -> new com.jambonbeurre78.automation.io.MotorTerminalBlock(steel()));
    public static final DeferredBlock<com.jambonbeurre78.automation.io.LightControllerBlock> LIGHT_CONTROLLER = BLOCKS.register("light_controller", () -> new com.jambonbeurre78.automation.io.LightControllerBlock(steel()));
    public static final DeferredItem<BlockItem> LIGHT_CONTROLLER_ITEM = ITEMS.registerSimpleBlockItem(LIGHT_CONTROLLER);
    public static final DeferredItem<BlockItem> INPUT_ITEM = ITEMS.registerSimpleBlockItem(INPUT);
    public static final DeferredItem<BlockItem> OUTPUT_ITEM = ITEMS.registerSimpleBlockItem(OUTPUT);
    public static final DeferredItem<BlockItem> ANALOG_IN_ITEM = ITEMS.registerSimpleBlockItem(ANALOG_IN);
    public static final DeferredItem<BlockItem> ANALOG_OUT_ITEM = ITEMS.registerSimpleBlockItem(ANALOG_OUT);
    public static final DeferredItem<BlockItem> MOTOR_TERMINAL_ITEM = ITEMS.registerSimpleBlockItem(MOTOR_TERMINAL);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.jambonbeurre78.automation.io.ModuleNode>> MODULE_BE =
            BLOCK_ENTITIES.register("module", () -> BlockEntityType.Builder.of(com.jambonbeurre78.automation.io.ModuleNode::new,
                    INPUT.get(), OUTPUT.get(), ANALOG_IN.get(), ANALOG_OUT.get(), MOTOR_TERMINAL.get(), LIGHT_CONTROLLER.get()).build(null));

    public static final DeferredBlock<com.jambonbeurre78.automation.hmi.HmiPanelBlock> HMI_PANEL = BLOCKS.register("hmi_panel",
            () -> new com.jambonbeurre78.automation.hmi.HmiPanelBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GRAY).strength(1.5f).sound(SoundType.METAL).noOcclusion()));
    public static final DeferredItem<BlockItem> HMI_ITEM = ITEMS.registerSimpleBlockItem(HMI_PANEL);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.jambonbeurre78.automation.hmi.HmiPanelBlockEntity>> HMI_BE =
            BLOCK_ENTITIES.register("hmi_panel", () -> BlockEntityType.Builder.of(com.jambonbeurre78.automation.hmi.HmiPanelBlockEntity::new, HMI_PANEL.get()).build(null));
    public static final DeferredHolder<MenuType<?>, MenuType<com.jambonbeurre78.automation.hmi.HmiMenu>> HMI_MENU =
            MENUS.register("hmi_panel", () -> IMenuTypeExtension.create(com.jambonbeurre78.automation.hmi.HmiMenu::new));

    public static final DeferredBlock<com.jambonbeurre78.automation.drive.DriveBlock> DRIVE = BLOCKS.register("drive",
            () -> new com.jambonbeurre78.automation.drive.DriveBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_GRAY).strength(1.5f).sound(SoundType.METAL).noOcclusion()));
    public static final DeferredItem<BlockItem> DRIVE_ITEM = ITEMS.registerSimpleBlockItem(DRIVE);
    public static final DeferredBlock<com.jambonbeurre78.automation.drive.BrakeResistorBlock> BRAKE_RESISTOR = BLOCKS.register("brake_resistor",
            () -> new com.jambonbeurre78.automation.drive.BrakeResistorBlock(steel()));
    public static final DeferredItem<BlockItem> BRAKE_RESISTOR_ITEM = ITEMS.registerSimpleBlockItem(BRAKE_RESISTOR);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.jambonbeurre78.automation.drive.DriveBlockEntity>> DRIVE_BE =
            BLOCK_ENTITIES.register("drive", () -> BlockEntityType.Builder.of(com.jambonbeurre78.automation.drive.DriveBlockEntity::new, DRIVE.get()).build(null));

    public static final DeferredBlock<com.jambonbeurre78.automation.robot.RobotBlock> ROBOT_ARM = BLOCKS.register("robot_arm",
            () -> new com.jambonbeurre78.automation.robot.RobotBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_ORANGE).strength(3.5f, 6f)
                    .sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion()));
    public static final DeferredItem<BlockItem> ROBOT_ARM_ITEM = ITEMS.registerSimpleBlockItem(ROBOT_ARM);
    /** RA-12: the large robot, reach 6 blocks (see RobotModel). */
    public static final DeferredBlock<com.jambonbeurre78.automation.robot.RobotBlock> ROBOT_ARM_LARGE = BLOCKS.register("robot_arm_large",
            () -> new com.jambonbeurre78.automation.robot.RobotBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_ORANGE).strength(4f, 7f)
                    .sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion(), com.jambonbeurre78.automation.robot.RobotModel.RA_12));
    public static final DeferredItem<BlockItem> ROBOT_ARM_LARGE_ITEM = ITEMS.registerSimpleBlockItem(ROBOT_ARM_LARGE);
    // the rest of the range (0.34): compact RA-3, collaborative CX-3 / CX-6, general purpose GA-8 (see RobotModel); ids of the first two sizes are unchanged
    public static final DeferredBlock<com.jambonbeurre78.automation.robot.RobotBlock> ROBOT_ARM_MINI = robot("robot_arm_mini", com.jambonbeurre78.automation.robot.RobotModel.RA_3, 3f);
    public static final DeferredItem<BlockItem> ROBOT_ARM_MINI_ITEM = ITEMS.registerSimpleBlockItem(ROBOT_ARM_MINI);
    public static final DeferredBlock<com.jambonbeurre78.automation.robot.RobotBlock> COBOT_ARM_SMALL = robot("cobot_arm_small", com.jambonbeurre78.automation.robot.RobotModel.CX_3, 3f);
    public static final DeferredItem<BlockItem> COBOT_ARM_SMALL_ITEM = ITEMS.registerSimpleBlockItem(COBOT_ARM_SMALL);
    public static final DeferredBlock<com.jambonbeurre78.automation.robot.RobotBlock> COBOT_ARM = robot("cobot_arm", com.jambonbeurre78.automation.robot.RobotModel.CX_6, 3.5f);
    public static final DeferredItem<BlockItem> COBOT_ARM_ITEM = ITEMS.registerSimpleBlockItem(COBOT_ARM);
    public static final DeferredBlock<com.jambonbeurre78.automation.robot.RobotBlock> ROBOT_ARM_GENERAL = robot("robot_arm_general", com.jambonbeurre78.automation.robot.RobotModel.GA_8, 4f);
    public static final DeferredItem<BlockItem> ROBOT_ARM_GENERAL_ITEM = ITEMS.registerSimpleBlockItem(ROBOT_ARM_GENERAL);

    private static DeferredBlock<com.jambonbeurre78.automation.robot.RobotBlock> robot(String id, com.jambonbeurre78.automation.robot.RobotModel model, float strength) {
        return BLOCKS.register(id, () -> new com.jambonbeurre78.automation.robot.RobotBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_GRAY).strength(strength, 6f)
                .sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion(), model));
    }

    public static final DeferredItem<com.jambonbeurre78.automation.robot.TeachPendantItem> TEACH_PENDANT = ITEMS.register("teach_pendant",
            () -> new com.jambonbeurre78.automation.robot.TeachPendantItem(new net.minecraft.world.item.Item.Properties().stacksTo(1)));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.jambonbeurre78.automation.robot.RobotBlockEntity>> ROBOT_BE =
            BLOCK_ENTITIES.register("robot_arm", () -> BlockEntityType.Builder.of(com.jambonbeurre78.automation.robot.RobotBlockEntity::new, ROBOT_ARM.get(), ROBOT_ARM_LARGE.get(),
                    ROBOT_ARM_MINI.get(), COBOT_ARM_SMALL.get(), COBOT_ARM.get(), ROBOT_ARM_GENERAL.get()).build(null));

    // sensors and encoders (0.32), ideas by Ratrix1234: one block per kind, one block entity type
    public static final java.util.Map<com.jambonbeurre78.automation.sensor.SensorKind, DeferredBlock<com.jambonbeurre78.automation.sensor.SensorBlock>> SENSORS =
            new java.util.EnumMap<>(com.jambonbeurre78.automation.sensor.SensorKind.class);
    public static final java.util.Map<com.jambonbeurre78.automation.sensor.SensorKind, DeferredItem<BlockItem>> SENSOR_ITEMS =
            new java.util.EnumMap<>(com.jambonbeurre78.automation.sensor.SensorKind.class);

    static {
        for (var k : com.jambonbeurre78.automation.sensor.SensorKind.values()) {
            var b = BLOCKS.register(k.id, () -> new com.jambonbeurre78.automation.sensor.SensorBlock(
                    BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GRAY).strength(2f, 4f).sound(SoundType.METAL).noOcclusion(), k));
            SENSORS.put(k, b);
            SENSOR_ITEMS.put(k, ITEMS.registerSimpleBlockItem(b));
        }
    }

    /** The permanent magnet a Hall sensor detects (held, dropped or in an item frame). */
    public static final DeferredItem<net.minecraft.world.item.Item> MAGNET = ITEMS.registerSimpleItem("magnet");
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.jambonbeurre78.automation.sensor.SensorNode>> SENSOR_BE =
            BLOCK_ENTITIES.register("sensor", () -> BlockEntityType.Builder.of(com.jambonbeurre78.automation.sensor.SensorNode::new,
                    SENSORS.values().stream().map(DeferredBlock::get).toArray(net.minecraft.world.level.block.Block[]::new)).build(null));

    public static final DeferredBlock<com.jambonbeurre78.automation.demo.DemoPowerBlock> DEMO_POWER = BLOCKS.register("demo_power",
            () -> new com.jambonbeurre78.automation.demo.DemoPowerBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_YELLOW).strength(1.5f).sound(SoundType.METAL)));
    public static final DeferredItem<BlockItem> DEMO_POWER_ITEM = ITEMS.registerSimpleBlockItem(DEMO_POWER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.jambonbeurre78.automation.demo.DemoPowerBlock.Entity>> DEMO_POWER_BE =
            BLOCK_ENTITIES.register("demo_power", () -> BlockEntityType.Builder.of(com.jambonbeurre78.automation.demo.DemoPowerBlock.Entity::new, DEMO_POWER.get()).build(null));

    public static final DeferredBlock<com.jambonbeurre78.automation.station.LaptopBlock> LAPTOP = BLOCKS.register("laptop",
            () -> new com.jambonbeurre78.automation.station.LaptopBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GRAY)
                    .strength(1f).sound(SoundType.METAL).noOcclusion()));

    public static final DeferredItem<BlockItem> LAPTOP_ITEM = ITEMS.registerSimpleBlockItem(LAPTOP);
    public static final DeferredItem<BlockItem> SECTION_ITEM = ITEMS.registerSimpleBlockItem(SECTION);
    public static final DeferredItem<BlockItem> RX_CABINET_ITEM = ITEMS.registerSimpleBlockItem(RX_CABINET);
    public static final DeferredItem<BlockItem> RX_CHASSIS_ITEM = ITEMS.registerSimpleBlockItem(RX_CHASSIS);
    /** Redwell RX cards by item id: rx_psu, rx_cpu_1..3, rx_di8, rx_do8, rx_ai4, rx_aq4. */
    public static final java.util.Map<String, DeferredItem<RackModuleItem>> RX_CARDS = new java.util.LinkedHashMap<>();
    public static final java.util.Map<ModuleKind, DeferredItem<RackModuleItem>> MODULES = new java.util.EnumMap<>(ModuleKind.class);

    static {
        for (ModuleKind k : ModuleKind.values())
            MODULES.put(k, ITEMS.register("module_" + k.id, () -> new RackModuleItem(new net.minecraft.world.item.Item.Properties(), k)));
    }

    static {
        rx("rx_psu", ModuleKind.PSU, 0);
        for (int t = 1; t <= 3; t++) rx("rx_cpu_" + t, ModuleKind.CPU, t);
        rx("rx_di8", ModuleKind.DI8, 0);
        rx("rx_do8", ModuleKind.DO8, 0);
        rx("rx_ai4", ModuleKind.AI4, 0);
        rx("rx_aq4", ModuleKind.AQ4, 0);
    }

    private static void rx(String id, ModuleKind k, int tier) {
        RX_CARDS.put(id, ITEMS.register(id, () -> new RackModuleItem(new net.minecraft.world.item.Item.Properties(), k,
                com.jambonbeurre78.automation.cabinet.Family.REDWELL, tier)));
    }

    public static RackModuleItem module(ModuleKind k) {
        return MODULES.get(k).get();
    }

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SectionBlockEntity>> SECTION_BE =
            BLOCK_ENTITIES.register("cabinet_section", () -> BlockEntityType.Builder.of(SectionBlockEntity::new, SECTION.get(), RX_CABINET.get(), RX_CHASSIS.get()).build(null));

    public static final DeferredBlock<com.jambonbeurre78.automation.net.bus.PatchCabinetBlock> PATCH_CABINET = BLOCKS.register("patch_cabinet",
            () -> new com.jambonbeurre78.automation.net.bus.PatchCabinetBlock(steel().noOcclusion()));
    public static final DeferredItem<BlockItem> PATCH_CABINET_ITEM = ITEMS.registerSimpleBlockItem(PATCH_CABINET);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.jambonbeurre78.automation.net.bus.PatchCabinetBlockEntity>> PATCH_BE =
            BLOCK_ENTITIES.register("patch_cabinet", () -> BlockEntityType.Builder.of(com.jambonbeurre78.automation.net.bus.PatchCabinetBlockEntity::new, PATCH_CABINET.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.jambonbeurre78.automation.station.LaptopBlockEntity>> LAPTOP_BE =
            BLOCK_ENTITIES.register("laptop", () -> BlockEntityType.Builder.of(com.jambonbeurre78.automation.station.LaptopBlockEntity::new, LAPTOP.get()).build(null));
    public static final DeferredHolder<MenuType<?>, MenuType<com.jambonbeurre78.automation.station.LaptopMenu>> LAPTOP_MENU =
            MENUS.register("laptop", () -> IMenuTypeExtension.create(com.jambonbeurre78.automation.station.LaptopMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<com.jambonbeurre78.automation.net.bus.PatchMenu>> PATCH_MENU =
            MENUS.register("patch_cabinet", () -> IMenuTypeExtension.create(com.jambonbeurre78.automation.net.bus.PatchMenu::new));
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
                out.accept(RX_CABINET_ITEM.get());
                out.accept(RX_CHASSIS_ITEM.get());
                for (var m : RX_CARDS.values()) out.accept(m.get());
                out.accept(INPUT_ITEM.get());
                out.accept(OUTPUT_ITEM.get());
                out.accept(ANALOG_IN_ITEM.get());
                out.accept(ANALOG_OUT_ITEM.get());
                out.accept(MOTOR_TERMINAL_ITEM.get());
                out.accept(LIGHT_CONTROLLER_ITEM.get());
                out.accept(PATCH_CABINET_ITEM.get());
                for (var part : com.jambonbeurre78.automation.compat.ae2.Ae2Compat.partItems()) out.accept(part.get());
                out.accept(LAPTOP_ITEM.get());
                out.accept(HMI_ITEM.get());
                out.accept(DRIVE_ITEM.get());
                out.accept(BRAKE_RESISTOR_ITEM.get());
                out.accept(ROBOT_ARM_ITEM.get());
                out.accept(ROBOT_ARM_LARGE_ITEM.get());
                out.accept(ROBOT_ARM_MINI_ITEM.get());
                out.accept(COBOT_ARM_SMALL_ITEM.get());
                out.accept(COBOT_ARM_ITEM.get());
                out.accept(ROBOT_ARM_GENERAL_ITEM.get());
                out.accept(TEACH_PENDANT.get());
                for (var sensor : SENSOR_ITEMS.values()) out.accept(sensor.get());
                out.accept(MAGNET.get());
                out.accept(DEMO_POWER_ITEM.get());
                com.jambonbeurre78.automation.mfg.Mfg.addToTab(out);
            }).build());

    public Automation(IEventBus modBus, net.neoforged.fml.ModContainer container) {
        com.jambonbeurre78.automation.mfg.Mfg.init(modBus);
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.SERVER, Config.SPEC);
        modBus.addListener((net.neoforged.fml.event.config.ModConfigEvent e) -> {
            if (e.getConfig().getSpec() == Config.SPEC) Config.apply();
        });
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        MENUS.register(modBus);
        TABS.register(modBus);
        if (net.neoforged.fml.ModList.get().isLoaded("computercraft")) com.jambonbeurre78.automation.io.Peripherals.ACCESS = new com.jambonbeurre78.automation.compat.cc.NativePeripherals();
        com.jambonbeurre78.automation.compat.ae2.Ae2Compat.init(modBus);
        modBus.addListener(Automation::registerPayloads);
        modBus.addListener(Automation::registerCapabilities);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.tick.ServerTickEvent.Post e) ->
                com.jambonbeurre78.automation.part.NetworkAdapterPart.watchAll(e.getServer().getTickCount()));
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.RegisterCommandsEvent e) ->
                com.jambonbeurre78.automation.command.AutomationCommands.register(e.getDispatcher()));
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        var r = event.registrar("1");
        r.playToServer(PlcActionPayload.TYPE, PlcActionPayload.CODEC, PlcActionPayload::handle);
        r.playToServer(com.jambonbeurre78.automation.hmi.HmiConfigPayload.TYPE, com.jambonbeurre78.automation.hmi.HmiConfigPayload.CODEC,
                com.jambonbeurre78.automation.hmi.HmiConfigPayload::handle);
        r.playToServer(com.jambonbeurre78.automation.drive.DrivePayload.TYPE, com.jambonbeurre78.automation.drive.DrivePayload.CODEC,
                com.jambonbeurre78.automation.drive.DrivePayload::handle);
        r.playToServer(com.jambonbeurre78.automation.robot.RobotPayload.TYPE, com.jambonbeurre78.automation.robot.RobotPayload.CODEC,
                com.jambonbeurre78.automation.robot.RobotPayload::handle);
        r.playToServer(com.jambonbeurre78.automation.sensor.SensorPayload.TYPE, com.jambonbeurre78.automation.sensor.SensorPayload.CODEC,
                com.jambonbeurre78.automation.sensor.SensorPayload::handle);
        r.playToServer(com.jambonbeurre78.automation.robot.PendantRollPayload.TYPE, com.jambonbeurre78.automation.robot.PendantRollPayload.CODEC,
                com.jambonbeurre78.automation.robot.PendantRollPayload::handle);
        r.playToServer(com.jambonbeurre78.automation.hmi.HmiPayload.TYPE, com.jambonbeurre78.automation.hmi.HmiPayload.CODEC, com.jambonbeurre78.automation.hmi.HmiPayload::handle);
        r.playToServer(com.jambonbeurre78.automation.station.LaptopProjectPayload.TYPE, com.jambonbeurre78.automation.station.LaptopProjectPayload.CODEC,
                com.jambonbeurre78.automation.station.LaptopProjectPayload::handle);
        r.playToServer(com.jambonbeurre78.automation.station.LaptopPayload.TYPE, com.jambonbeurre78.automation.station.LaptopPayload.CODEC,
                com.jambonbeurre78.automation.station.LaptopPayload::handle);
        r.playToServer(com.jambonbeurre78.automation.mfg.MfgPlanSelectPayload.TYPE, com.jambonbeurre78.automation.mfg.MfgPlanSelectPayload.CODEC,
                com.jambonbeurre78.automation.mfg.MfgPlanSelectPayload::handle);
        r.playToServer(com.jambonbeurre78.automation.mfg.MfgPlanCellPayload.TYPE, com.jambonbeurre78.automation.mfg.MfgPlanCellPayload.CODEC,
                com.jambonbeurre78.automation.mfg.MfgPlanCellPayload::handle);
        r.playToServer(com.jambonbeurre78.automation.mfg.MfgPlanBuildPayload.TYPE, com.jambonbeurre78.automation.mfg.MfgPlanBuildPayload.CODEC,
                com.jambonbeurre78.automation.mfg.MfgPlanBuildPayload::handle);
    }

    private static void registerCapabilities(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event) {
        var energy = net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK;
        // a cabinet section takes energy for its whole cabinet (into the head's buffer)
        event.registerBlock(energy, (level, pos, state, be, side) -> {
            SectionBlockEntity head = SectionBlockEntity.headOf(level, CabinetSectionBlock.lower(pos, state));
            return head == null ? null : head.energyIn;
        }, SECTION.get());
        event.registerBlockEntity(energy, DRIVE_BE.get(), (be, side) -> be.energyIn);
        event.registerBlockEntity(energy, ROBOT_BE.get(), (be, side) -> be.energyIn);
        com.jambonbeurre78.automation.mfg.Mfg.registerCapabilities(event);
        if (net.neoforged.fml.ModList.get().isLoaded("computercraft")) com.jambonbeurre78.automation.compat.cc.PlcCompat.register(event);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
