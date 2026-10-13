package com.jambonbeurre78.automation.compat.ae2;

import appeng.api.AECapabilities;
import com.jambonbeurre78.automation.Automation;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Applied Energistics 2 compatibility, only set up when AE2 is loaded (see {@link Automation}). */
public final class Ae2Compat {
    private Ae2Compat() {}

    public static final String MODID = "ae2";
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Automation.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Automation.MODID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Automation.MODID);

    public static final DeferredBlock<MeCouplerBlock> COUPLER = BLOCKS.register("me_coupler", () -> new MeCouplerBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.METAL).strength(2.0f, 6.0f).requiresCorrectToolForDrops().noOcclusion()));
    public static final DeferredItem<BlockItem> COUPLER_ITEM = ITEMS.registerSimpleBlockItem(COUPLER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MeCouplerBlockEntity>> COUPLER_BE =
            BLOCK_ENTITIES.register("me_coupler", () -> BlockEntityType.Builder.of(MeCouplerBlockEntity::new, COUPLER.get()).build(null));

    public static void init(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        modBus.addListener(Ae2Compat::capabilities);
        com.jambonbeurre78.automation.net.bus.Uplinks.ACCESS = new com.jambonbeurre78.automation.net.bus.Uplinks.Access() {
            @Override
            public java.util.List<net.minecraft.core.BlockPos> partners(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos adapter) {
                java.util.List<net.minecraft.core.BlockPos> out = new java.util.ArrayList<>();
                if (!(level.getBlockEntity(adapter) instanceof MeCouplerBlockEntity be) || !be.online()) return out;
                for (var other : be.gridAdapters()) if (!other.getBlockPos().equals(adapter) && other.getLevel() == level) out.add(other.getBlockPos());
                return out;
            }

            @Override
            public boolean allowed(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos adapter, boolean patchInScope) {
                return level.getBlockEntity(adapter) instanceof MeCouplerBlockEntity be && be.online() && (!be.hasController() || patchInScope);
            }
        };
    }

    private static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, COUPLER_BE.get(), (be, ctx) -> be);
    }
}
