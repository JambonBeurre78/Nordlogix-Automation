package com.jambonbeurre78.automation.client;

import com.jambonbeurre78.automation.Automation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = Automation.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    private ClientSetup() {}

    @SubscribeEvent
    public static void screens(RegisterMenuScreensEvent event) {
        event.register(Automation.CABINET_MENU.get(), CabinetScreen::new);
    }
}
