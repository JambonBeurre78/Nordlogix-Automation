package com.jambonbeurre78.automation;

import com.jambonbeurre78.automation.cabinet.CabinetBlock;
import com.jambonbeurre78.automation.cabinet.CabinetBlockEntity;
import com.jambonbeurre78.automation.io.IoBlock;
import com.jambonbeurre78.automation.menu.CabinetMenu;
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

    public static final DeferredBlock<CabinetBlock> CABINET = BLOCKS.register("nordlogix_cabinet", () -> new CabinetBlock(steel()));
    public static final DeferredBlock<IoBlock> INPUT = BLOCKS.register("input_module", () -> new IoBlock(steel(), false));
    public static final DeferredBlock<IoBlock> OUTPUT = BLOCKS.register("output_module", () -> new IoBlock(steel(), true));

    public static final DeferredItem<BlockItem> CABINET_ITEM = ITEMS.registerSimpleBlockItem(CABINET);
    public static final DeferredItem<BlockItem> INPUT_ITEM = ITEMS.registerSimpleBlockItem(INPUT);
    public static final DeferredItem<BlockItem> OUTPUT_ITEM = ITEMS.registerSimpleBlockItem(OUTPUT);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CabinetBlockEntity>> CABINET_BE =
            BLOCK_ENTITIES.register("cabinet", () -> BlockEntityType.Builder.of(CabinetBlockEntity::new, CABINET.get()).build(null));

    public static final DeferredHolder<MenuType<?>, MenuType<CabinetMenu>> CABINET_MENU =
            MENUS.register("cabinet", () -> IMenuTypeExtension.create(CabinetMenu::new));

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.mcautomation"))
            .icon(() -> new ItemStack(CABINET_ITEM.get()))
            .displayItems((p, out) -> {
                out.accept(CABINET_ITEM.get());
                out.accept(INPUT_ITEM.get());
                out.accept(OUTPUT_ITEM.get());
            }).build());

    public Automation(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        MENUS.register(modBus);
        TABS.register(modBus);
        modBus.addListener(Automation::registerPayloads);
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(PlcActionPayload.TYPE, PlcActionPayload.CODEC, PlcActionPayload::handle);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
