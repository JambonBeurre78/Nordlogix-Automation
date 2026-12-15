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
        event.register(Automation.PATCH_MENU.get(), PatchScreen::new);
        event.register(Automation.HMI_MENU.get(), HmiScreen::new);
        event.register(com.jambonbeurre78.automation.mfg.Mfg.MENU.get(), FabScreen::new);
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(Automation.SECTION_BE.get(), SectionRenderer::new);
        event.registerBlockEntityRenderer(Automation.HMI_BE.get(), HmiPanelRenderer::new);
        event.registerBlockEntityRenderer(Automation.ROBOT_BE.get(), RobotRenderer::new);
    }
}
