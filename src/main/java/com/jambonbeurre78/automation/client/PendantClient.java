package com.jambonbeurre78.automation.client;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.robot.PendantRollPayload;
import com.jambonbeurre78.automation.robot.TeachPendantItem;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Sneak + scroll wheel with the teach pendant in hand turns the tool roll of the next taught points (instead of the hotbar). */
@EventBusSubscriber(modid = Automation.MODID, value = Dist.CLIENT)
public final class PendantClient {
    private PendantClient() {}

    @SubscribeEvent
    public static void scroll(InputEvent.MouseScrollingEvent event) {
        Minecraft mc = Minecraft.getInstance();
        var p = mc.player;
        if (p == null || mc.screen != null || !p.isShiftKeyDown() || event.getScrollDeltaY() == 0) return;
        if (!(p.getMainHandItem().getItem() instanceof TeachPendantItem) && !(p.getOffhandItem().getItem() instanceof TeachPendantItem)) return;
        event.setCanceled(true);
        PacketDistributor.sendToServer(new PendantRollPayload(event.getScrollDeltaY() > 0 ? 1 : -1));
    }
}
