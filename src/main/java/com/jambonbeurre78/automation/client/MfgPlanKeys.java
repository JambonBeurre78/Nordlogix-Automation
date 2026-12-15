package com.jambonbeurre78.automation.client;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.mfg.MfgPlanBuildPayload;
import com.jambonbeurre78.automation.mfg.MfgPlanItem;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** Print key of the machine plan (B, acts only with the plan in hand) and the hint of the aimed ghost cell above the hotbar. */
@EventBusSubscriber(modid = Automation.MODID, value = Dist.CLIENT)
public final class MfgPlanKeys {
    private MfgPlanKeys() {}

    public static final KeyMapping PRINT = new KeyMapping("key.mcautomation.mfg_plan_print", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, "key.categories.mcautomation");

    private static Component shown;
    private static int shownTicks;

    @SubscribeEvent
    public static void register(RegisterKeyMappingsEvent e) { e.register(PRINT); }

    public static boolean holding(Minecraft mc) {
        return mc.player != null && (mc.player.getMainHandItem().getItem() instanceof MfgPlanItem || mc.player.getOffhandItem().getItem() instanceof MfgPlanItem);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        var h = MfgPlanOverlay.hovered;
        if (h != null && (!h.equals(shown) || ++shownTicks >= 40)) { mc.gui.setOverlayMessage(h, false); shownTicks = 0; }
        shown = h;
        while (PRINT.consumeClick()) if (holding(mc)) PacketDistributor.sendToServer(MfgPlanBuildPayload.INSTANCE);
    }
}
