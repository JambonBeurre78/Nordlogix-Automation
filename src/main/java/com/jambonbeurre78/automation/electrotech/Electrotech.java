package com.jambonbeurre78.automation.electrotech;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.electrotech.core.ComponentType;
import com.jambonbeurre78.automation.electrotech.core.Wire;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.EnumMap;
import java.util.Map;

/**
 * Hand-wired electrotechnics: wiring cabinets, DIN-rail devices and a wiring tool, an alternative to the PLC (or its
 * partner: the PLC's own cards go on the same rails). Everything of the module lives in this package and registers
 * itself here; the rest of Nordlogix is reached through {@link PlcBridge} only, so the module can become a mod of its own.
 * Idea of hand-wired control panels: Ratrix1234 (Discord).
 */
public final class Electrotech {
    private Electrotech() {}

    public static final String MODID = Automation.MODID;
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MODID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    public static final Map<CabinetKind, DeferredBlock<CabinetBlock>> CABINETS = new EnumMap<>(CabinetKind.class);
    public static final Map<CabinetKind, DeferredItem<BlockItem>> CABINET_ITEMS = new EnumMap<>(CabinetKind.class);
    public static final Map<ComponentType, DeferredItem<ComponentItem>> COMPONENT_ITEMS = new EnumMap<>(ComponentType.class);
    @SuppressWarnings("unchecked")
    public static final DeferredItem<WireItem>[] WIRE_ITEMS = new DeferredItem[4];
    public static final DeferredItem<WiringToolItem> TOOL;
    public static final DeferredItem<ConfiguratorItem> CONFIGURATOR;
    public static final DeferredBlock<ControlCableBlock> CONTROL_CABLE;
    public static final DeferredBlock<PowerCableBlock> POWER_CABLE;
    public static final DeferredItem<BlockItem> CONTROL_CABLE_ITEM, POWER_CABLE_ITEM;
    public static final DeferredRegister<net.minecraft.world.inventory.MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, MODID);
    public static final DeferredRegister<com.mojang.serialization.MapCodec<? extends net.neoforged.neoforge.common.conditions.ICondition>> CONDITIONS =
            DeferredRegister.create(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.CONDITION_CODECS, MODID);

    static {
        for (CabinetKind k : CabinetKind.values()) {
            var b = BLOCKS.register("electrotech_" + k.id, () -> new CabinetBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                    .strength(3f, 6f).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion().dynamicShape(), k));
            CABINETS.put(k, b);
            CABINET_ITEMS.put(k, ITEMS.registerSimpleBlockItem(b));
        }
        for (ComponentType t : ComponentType.values())
            if (!t.isRack()) COMPONENT_ITEMS.put(t, ITEMS.register("electrotech_" + t.id, () -> new ComponentItem(new Item.Properties(), t)));
        for (int c = 0; c < 4; c++) {
            int col = c;
            WIRE_ITEMS[c] = ITEMS.register("electrotech_wire_" + Wire.COLOR_NAME[c], () -> new WireItem(new Item.Properties(), col));
        }
        CONTROL_CABLE = BLOCKS.register("electrotech_control_cable", () -> new ControlCableBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GRAY).strength(0.4f).sound(SoundType.WOOL).noOcclusion()));
        POWER_CABLE = BLOCKS.register("electrotech_power_cable", () -> new PowerCableBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(0.4f).sound(SoundType.WOOL).noOcclusion()));
        CONTROL_CABLE_ITEM = ITEMS.registerSimpleBlockItem(CONTROL_CABLE);
        POWER_CABLE_ITEM = ITEMS.registerSimpleBlockItem(POWER_CABLE);
        CONFIGURATOR = ITEMS.register("electrotech_configurator", () -> new ConfiguratorItem(new Item.Properties()));
        TOOL = ITEMS.register("electrotech_wiring_tool", () -> new WiringToolItem(new Item.Properties()));
    }

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CabinetBlockEntity>> CABINET_BE = BLOCK_ENTITIES.register("electrotech_cabinet",
            () -> BlockEntityType.Builder.of(CabinetBlockEntity::new, CABINETS.values().stream().map(DeferredBlock::get).toArray(CabinetBlock[]::new)).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PowerCableBlockEntity>> POWER_CABLE_BE = BLOCK_ENTITIES.register("electrotech_power_cable",
            () -> BlockEntityType.Builder.of(PowerCableBlockEntity::new, POWER_CABLE.get()).build(null));
    public static final DeferredHolder<net.minecraft.world.inventory.MenuType<?>, net.minecraft.world.inventory.MenuType<FaceMenu>> FACE_MENU =
            MENUS.register("electrotech_faces", () -> net.neoforged.neoforge.common.extensions.IMenuTypeExtension.create(FaceMenu::new));
    static {
        CONDITIONS.register("electrotech_cable", () -> CableCondition.CODEC);
    }

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("electrotech", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.mcautomation.electrotech"))
            .icon(() -> new ItemStack(CABINET_ITEMS.get(CabinetKind.FLOOR_CABINET).get()))
            .displayItems((p, out) -> {
                if (!ElectrotechConfig.enabled("module")) return;      // module off: the tab is empty, so hidden
                for (var i : CABINET_ITEMS.values()) out.accept(i.get());
                out.accept(TOOL.get());
                out.accept(CONFIGURATOR.get());
                if (ElectrotechConfig.enabled("control")) out.accept(CONTROL_CABLE_ITEM.get());
                if (ElectrotechConfig.enabled("power")) out.accept(POWER_CABLE_ITEM.get());
                for (var w : WIRE_ITEMS) out.accept(w.get());
                for (var i : COMPONENT_ITEMS.values()) out.accept(i.get());
            }).build());

    /** Called from the mod constructor. */
    public static void init(IEventBus modBus, net.neoforged.fml.ModContainer container) {
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.COMMON, ElectrotechConfig.SPEC, "mcautomation-electrotech.toml");
        MENUS.register(modBus);
        CONDITIONS.register(modBus);
        modBus.addListener((net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent e) ->
                e.registrar("electrotech1").playToServer(FacePayload.TYPE, FacePayload.CODEC, FacePayload::handle));
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        TABS.register(modBus);
        modBus.addListener(Electrotech::capabilities);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.RegisterCommandsEvent e) -> {
            if (ElectrotechConfig.enabled("module")) Demo.register(e.getDispatcher());
        });
    }

    private static void capabilities(RegisterCapabilitiesEvent event) {
        for (var b : CABINETS.values())
            event.registerBlock(Capabilities.EnergyStorage.BLOCK, (level, pos, state, be, side) -> {
                CabinetBlockEntity o = CabinetBlock.originEntity(level, pos, state);
                if (o == null) return null;
                if (side == null) return o.energyIn;
                // current comes in only on the faces mapped to FE in
                Object[] f = CabinetBlockEntity.faceOf(level, pos, side);
                return f != null && o.mode((Face) f[1]) == FaceMode.FE_IN ? o.energyIn : null;
            }, b.get());
        event.registerBlock(Capabilities.EnergyStorage.BLOCK, (level, pos, state, be, side) ->
                be instanceof PowerCableBlockEntity c && side != null ? c.side(side) : null, POWER_CABLE.get());
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
