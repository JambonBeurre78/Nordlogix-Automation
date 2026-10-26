package com.jambonbeurre78.automation.electrotech.client;

import com.jambonbeurre78.automation.electrotech.Electrotech;
import com.jambonbeurre78.automation.electrotech.core.ComponentType;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;

/** Client side of the electrotechnics module: the device models and the renderer of the cabinets. */
@EventBusSubscriber(modid = Electrotech.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ElectrotechClient {
    private ElectrotechClient() {}

    public static ModelResourceLocation model(ComponentType t, int variant) {
        return ModelResourceLocation.standalone(Electrotech.id("block/electrotech/comp/" + t.id + "_" + Math.max(0, Math.min(variant, t.states - 1))));
    }

    @SubscribeEvent
    public static void models(ModelEvent.RegisterAdditional e) {
        for (ComponentType t : ComponentType.values())
            for (int v = 0; v < t.states; v++) e.register(model(t, v));
    }

    @SubscribeEvent
    public static void screens(net.neoforged.neoforge.client.event.RegisterMenuScreensEvent e) {
        e.register(Electrotech.FACE_MENU.get(), FaceScreen::new);
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers e) {
        e.registerBlockEntityRenderer(Electrotech.CABINET_BE.get(), CabinetRenderer::new);
    }
}
