package com.jambonbeurre78.automation.client;

import com.jambonbeurre78.automation.Automation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = Automation.MODID, value = Dist.CLIENT)
public final class ClientSetup {
    private ClientSetup() {}

    @SubscribeEvent
    public static void screens(RegisterMenuScreensEvent event) {
        event.register(Automation.CABINET_MENU.get(), CabinetScreen::new);
        event.register(Automation.RACK_MENU.get(), RackScreen::new);
        event.register(Automation.LAPTOP_MENU.get(), LaptopScreen::new);
    }

    /** Cable jackets take the colour of their line. */
    @SubscribeEvent
    public static void blockColors(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Block event) {
        event.register((state, level, pos, tint) -> tint == 0
                        ? state.getValue(com.jambonbeurre78.automation.net.bus.FieldCableBlock.COLOR).tint() : 0xFFFFFF,
                Automation.FIELD_CABLE.get(), Automation.FIELD_CABLE_DENSE.get());
    }

    @SubscribeEvent
    public static void itemColors(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Item event) {
        event.register((stack, tint) -> tint == 0
                        ? 0xFF000000 | com.jambonbeurre78.automation.net.bus.CableItem.color(stack).tint() : 0xFFFFFFFF,
                Automation.FIELD_CABLE_ITEM.get(), Automation.FIELD_CABLE_DENSE_ITEM.get());
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(Automation.SECTION_BE.get(), SectionRenderer::new);
    }
}
