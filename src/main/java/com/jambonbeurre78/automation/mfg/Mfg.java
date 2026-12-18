package com.jambonbeurre78.automation.mfg;

import com.jambonbeurre78.automation.Automation;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Manufacturing: part-making machines (lathe, mill, ...), their USB program keys, tools and the parts they make. See docs/MANUFACTURING.md. */
public final class Mfg {
    private Mfg() {}

    private static final DeferredRegister<RecipeType<?>> RECIPE_TYPES = DeferredRegister.create(Registries.RECIPE_TYPE, Automation.MODID);
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, Automation.MODID);

    public static final DeferredHolder<RecipeType<?>, RecipeType<MachiningRecipe>> RECIPE_TYPE =
            RECIPE_TYPES.register("machining", () -> RecipeType.simple(Automation.id("machining")));
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<MachiningRecipe>> SERIALIZER =
            SERIALIZERS.register("machining", MachiningRecipe.Serializer::new);

    public static final Map<MachineKind, DeferredBlock<FabBlock>> MACHINES = new EnumMap<>(MachineKind.class);
    public static final Map<MachineKind, DeferredItem<BlockItem>> MACHINE_ITEMS = new EnumMap<>(MachineKind.class);
    /** Keys, tools and parts by id, in creative tab order. */
    public static final Map<String, DeferredItem<? extends Item>> ITEMS = new LinkedHashMap<>();

    public static final Map<String, DeferredBlock<ControllerBlock>> CONTROLLERS = new java.util.LinkedHashMap<>();
    public static final Map<String, DeferredItem<BlockItem>> CONTROLLER_ITEMS = new java.util.LinkedHashMap<>();
    public static final DeferredBlock<MbPartBlock> CASING;
    public static final Map<String, DeferredBlock<MbPartBlock>> PORTS = new java.util.LinkedHashMap<>();
    public static final DeferredItem<BlockItem> CASING_ITEM;
    /** The structure blocks of the new (Modern Industrialization style) layouts, by key. */
    public static final Map<String, DeferredBlock<MbStructBlock>> STRUCT = new java.util.LinkedHashMap<>();
    public static final Map<String, DeferredItem<BlockItem>> STRUCT_ITEMS = new java.util.LinkedHashMap<>();
    /** Keys of the structure blocks (the palette of layouts.json); a hatch may replace plated, frame and stain. */
    public static final List<String> STRUCT_KEYS = List.of("plated", "frame", "stain", "heat", "pipe", "gear", "filt", "vent", "glass", "bed", "coilc", "coilh", "coill", "plinth", "arm");
    public static final Map<String, DeferredItem<BlockItem>> PORT_ITEMS = new java.util.LinkedHashMap<>();

    /**
     * The hatch types, in creative tab order. fe = energy hatch, item_in / item_out = item input / output bus, item = bidirectional bus (the old item port),
     * fluid_in / fluid_out = fluid input / output hatch, fluid = coolant hatch (the old fluid port: fills and drains the tank), net = network / data hatch.
     * A hatch goes on any casing cell of a machine, see {@link MbLayout#check}.
     */
    public static final List<String> HATCHES = List.of("fe", "item_in", "item_out", "item", "fluid_in", "fluid_out", "fluid", "net");

    /** Block id of a hatch type: the four first ones keep the ids of the ports they replace (worlds and recipes that used them keep working). */
    public static String hatchBlockId(String type) {
        return switch (type) {
            case "fe", "item", "fluid", "net" -> "machine_port_" + type;
            default -> "machine_hatch_" + type;
        };
    }

    private static BlockBehaviour.Properties partProps() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_GRAY).strength(3.5f, 6f).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion();
    }

    /** Block id of a structure key. */
    public static String structBlockId(String key) {
        return switch (key) {
            case "plated" -> "mfg_plated_casing";
            case "frame" -> "mfg_frame_column";
            case "stain" -> "mfg_stainless_casing";
            case "heat" -> "mfg_heatproof_casing";
            case "pipe" -> "mfg_pipe_casing";
            case "gear" -> "mfg_gearbox_casing";
            case "filt" -> "mfg_filter_casing";
            case "vent" -> "mfg_vent_casing";
            case "glass" -> "mfg_glass";
            case "bed" -> "mfg_bed_block";
            case "coilc" -> "mfg_copper_coil";
            case "coilh" -> "mfg_heating_coil";
            case "coill" -> "mfg_optics_coil";
            case "plinth" -> "mfg_robot_plinth";
            case "arm" -> "mfg_robot_arm";
            default -> throw new IllegalArgumentException(key);
        };
    }

    private static BlockBehaviour.Properties structProps(String key) {
        var p = partProps();
        if (key.equals("glass")) p = p.isValidSpawn((s, l, pos, e) -> false).isRedstoneConductor((s, l, pos) -> false).isSuffocating((s, l, pos) -> false).isViewBlocking((s, l, pos) -> false);
        if (key.equals("coilh")) p = p.lightLevel(s -> 6);
        if (key.equals("coill")) p = p.lightLevel(s -> 4);
        return p;
    }

    static {
        for (String k : STRUCT_KEYS) {
            var b = Automation.BLOCKS.register(structBlockId(k), () -> new MbStructBlock(structProps(k), k));
            STRUCT.put(k, b);
            STRUCT_ITEMS.put(k, Automation.ITEMS.registerSimpleBlockItem(b));
        }
        CASING = Automation.BLOCKS.register("machine_casing", () -> new MbPartBlock(partProps(), "casing"));
        CASING_ITEM = Automation.ITEMS.registerSimpleBlockItem(CASING);
        for (String t : HATCHES) {
            var b = Automation.BLOCKS.register(hatchBlockId(t), () -> new MbPartBlock(partProps(), t));
            PORTS.put(t, b);
            PORT_ITEMS.put(t, Automation.ITEMS.registerSimpleBlockItem(b));
        }
        for (MbLayout l : MbLayout.BY_ID.values()) {
            var b = Automation.BLOCKS.register(l.id + "_controller", () -> new ControllerBlock(partProps().lightLevel(s -> s.getValue(FabBlock.RUNNING) ? 5 : 0), l));
            CONTROLLERS.put(l.id, b);
            CONTROLLER_ITEMS.put(l.id, Automation.ITEMS.registerSimpleBlockItem(b));
        }
    }

    public static final DeferredItem<Item> KEY_BLANK = item("key_blank", () -> new Item(new Item.Properties().stacksTo(16)));

    static {
        for (MachineKind k : MachineKind.values()) {
            var b = Automation.BLOCKS.register(k.blockId, () -> new FabBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_GRAY)
                    .strength(3.5f, 6f).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion()
                    .lightLevel(s -> s.getValue(FabBlock.RUNNING) ? 5 : 0), k));
            MACHINES.put(k, b);
            MACHINE_ITEMS.put(k, Automation.ITEMS.registerSimpleBlockItem(b));
        }
        // USB keys: the part programs of each machine (program ids are recipe "program" values)
        key("key_lathe_shaft", MachineKind.LATHE, "shaft", "rotor");
        key("key_lathe_gear", MachineKind.LATHE, "gear");
        key("key_mill_housing", MachineKind.MILL, "housing", "heatsink");
        key("key_laser_sheet", MachineKind.LASER, "lamination", "blank");
        key("key_fdm_print", MachineKind.FDM, "casing", "printed_gear");
        key("key_sls_metal", MachineKind.SLS, "precision");
        key("key_brake_bend", MachineKind.BRAKE, "enclosure");
        key("key_wire_draw", MachineKind.WIRE, "copper_wire");
        key("key_inject_mould", MachineKind.INJECT, "casing_mould");
        key("key_pcb_press", MachineKind.PRESS, "clad");
        key("key_mill_pcb", MachineKind.MILL, "route");
        key("key_reflow", MachineKind.REFLOW, "reflow");
        // wearing tools
        tool("turning_insert", 128);
        tool("end_mill", 96);
        tool("laser_lens", 160);
        tool("print_nozzle", 256);
        tool("bending_die", 200);
        tool("drawing_die", 256);
        tool("mould_die", 512);
        // parts
        for (String p : List.of("steel_shaft", "rotor", "gear_set", "motor_housing", "heat_sink", "lamination_stack", "steel_blank", "steel_sheet", "filament", "plastic_casing", "printed_gear", "metal_powder", "argon_canister", "precision_housing", "enclosure_shell", "copper_wire", "pcb_substrate", "copper_clad_board", "etched_board", "solder_paste", "smd_kit", "pcb_board",
                "motor_micro", "motor_small", "motor_medium", "servo_motor", "stepper_motor", "servo_driver", "stepper_driver")) item(p, () -> new Item(new Item.Properties()));
    }

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FabBlockEntity>> BE = Automation.BLOCK_ENTITIES.register("fab_machine",
            () -> BlockEntityType.Builder.of(FabBlockEntity::new, java.util.stream.Stream.concat(MACHINES.values().stream(), CONTROLLERS.values().stream())
                    .map(b -> (net.minecraft.world.level.block.Block) b.get()).toArray(net.minecraft.world.level.block.Block[]::new)).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PartBlockEntity>> PART_BE = Automation.BLOCK_ENTITIES.register("fab_part",
            () -> BlockEntityType.Builder.of(PartBlockEntity::new, java.util.stream.Stream.concat(java.util.stream.Stream.concat(java.util.stream.Stream.of(CASING.get()), STRUCT.values().stream().map(b -> b.get())),
                    PORTS.entrySet().stream().filter(e -> !e.getKey().equals("net")).map(e -> e.getValue().get())).toArray(net.minecraft.world.level.block.Block[]::new)).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<NetPortBlockEntity>> NET_BE = Automation.BLOCK_ENTITIES.register("fab_net_port",
            () -> BlockEntityType.Builder.of(NetPortBlockEntity::new, PORTS.get("net").get()).build(null));
    public static final DeferredHolder<MenuType<?>, MenuType<FabMenu>> MENU = Automation.MENUS.register("fab_machine", () -> IMenuTypeExtension.create(FabMenu::new));

    private static <T extends Item> DeferredItem<T> item(String id, java.util.function.Supplier<T> s) {
        DeferredItem<T> d = Automation.ITEMS.register(id, s);
        ITEMS.put(id, d);
        return d;
    }

    private static void key(String id, MachineKind kind, String... programs) {
        Set<String> set = new java.util.LinkedHashSet<>(List.of(programs));
        item(id, () -> new ProgramKeyItem(new Item.Properties(), kind, set));
    }

    private static void tool(String id, int durability) {
        item(id, () -> new MachineToolItem(durability));
    }

    public static void init(IEventBus bus) {
        MfgPlanItem.touch();
        com.jambonbeurre78.automation.manual.ManualItem.touch();
        RECIPE_TYPES.register(bus);
        SERIALIZERS.register(bus);
    }

    public static void addToTab(CreativeModeTab.Output out) {
        for (var m : MACHINE_ITEMS.values()) out.accept(m.get());
        for (var m : CONTROLLER_ITEMS.values()) out.accept(m.get());
        out.accept(CASING_ITEM.get());
        for (var m : STRUCT_ITEMS.values()) out.accept(m.get());
        for (var m : PORT_ITEMS.values()) out.accept(m.get());
        out.accept(MfgPlanItem.PLAN.get());
        out.accept(com.jambonbeurre78.automation.manual.ManualItem.MANUAL.get());
        out.accept(KEY_BLANK.get());
        for (var i : ITEMS.values()) if (i != KEY_BLANK) out.accept(i.get());
    }

    public static void registerCapabilities(RegisterCapabilitiesEvent e) {
        // single block machines expose everything themselves; a multiblock controller only through its ports
        e.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, BE.get(), (be, side) -> be.layout == null ? be.energyIn : null);
        e.registerBlockEntity(Capabilities.ItemHandler.BLOCK, BE.get(), (be, side) -> be.layout == null ? be.handler : null);
        e.registerBlockEntity(appeng.api.AECapabilities.CRAFTING_MACHINE, BE.get(), (be, side) -> be.layout == null ? be : null);
        e.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, PART_BE.get(), (p, side) -> {
            if (!p.type().equals("fe")) return null;
            var c = p.controller();
            return c == null ? null : c.energyIn;
        });
        e.registerBlockEntity(Capabilities.ItemHandler.BLOCK, PART_BE.get(), (p, side) -> {
            var c = p.controller();
            if (c == null) return null;
            return switch (p.type()) {
                case "item_in" -> c.inputHandler;
                case "item_out" -> c.outputHandler;
                case "item" -> c.handlerFor(p.port());
                default -> null;
            };
        });
        e.registerBlockEntity(Capabilities.FluidHandler.BLOCK, PART_BE.get(), (p, side) -> {
            var c = p.controller();
            if (c == null) return null;
            return switch (p.type()) {
                case "fluid" -> c.coolant;
                case "fluid_in" -> new FluidHatchView(c.coolant, true, false);
                case "fluid_out" -> new FluidHatchView(c.coolant, false, true);
                default -> null;
            };
        });
        e.registerBlockEntity(appeng.api.AECapabilities.CRAFTING_MACHINE, PART_BE.get(), (p, side) -> {
            var port = p.port();
            var c = p.controller();
            if (c == null) return null;
            return switch (p.type()) {
                case "item_in" -> c;
                case "item" -> port != null && port.io().equals("out") ? null : c;
                default -> null;
            };
        });
    }
}
