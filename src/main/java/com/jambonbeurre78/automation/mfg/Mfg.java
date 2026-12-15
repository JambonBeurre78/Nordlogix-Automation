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
            () -> BlockEntityType.Builder.of(FabBlockEntity::new, MACHINES.values().stream().map(DeferredBlock::get).toArray(net.minecraft.world.level.block.Block[]::new)).build(null));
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
        RECIPE_TYPES.register(bus);
        SERIALIZERS.register(bus);
    }

    public static void addToTab(CreativeModeTab.Output out) {
        for (var m : MACHINE_ITEMS.values()) out.accept(m.get());
        out.accept(KEY_BLANK.get());
        for (var i : ITEMS.values()) if (i != KEY_BLANK) out.accept(i.get());
    }

    public static void registerCapabilities(RegisterCapabilitiesEvent e) {
        e.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, BE.get(), (be, side) -> be.energyIn);
        e.registerBlockEntity(Capabilities.ItemHandler.BLOCK, BE.get(), (be, side) -> be.handler);
        e.registerBlockEntity(appeng.api.AECapabilities.CRAFTING_MACHINE, BE.get(), (be, side) -> be);
    }
}
