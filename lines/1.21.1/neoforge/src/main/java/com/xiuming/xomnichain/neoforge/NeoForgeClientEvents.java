package com.xiuming.xomnichain.neoforge;

import com.xiuming.xomnichain.XOmniChain;
import com.xiuming.xomnichain.client.ClientChatLog;
import com.xiuming.xomnichain.client.ClientEvents;
import com.xiuming.xomnichain.client.HudRenderer;
import com.xiuming.xomnichain.client.OutlineRenderer;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

@EventBusSubscriber(modid = XOmniChain.MOD_ID, value = Dist.CLIENT)
public final class NeoForgeClientEvents
{
    private NeoForgeClientEvents()
    {
    }

    @SubscribeEvent
    public static void onLogin(ClientPlayerNetworkEvent.LoggingIn event)
    {
        ClientEvents.onLogin();
    }

    @SubscribeEvent
    public static void onScroll(InputEvent.MouseScrollingEvent event)
    {
        if (ClientEvents.onScroll(Minecraft.getInstance(), event.getScrollDeltaY()))
        {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event)
    {
        ClientEvents.onClientTick(Minecraft.getInstance());
    }

    @SubscribeEvent
    public static void onChat(ClientChatReceivedEvent event)
    {
        ClientChatLog.onChat(event.getMessage());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRenderGui(RenderGuiEvent.Post event)
    {
        HudRenderer.onRenderGui(Minecraft.getInstance(), event.getGuiGraphics());
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event)
    {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS)
        {
            OutlineRenderer.onRenderLevel(event.getPoseStack(), event.getCamera().getPosition());
        }
    }
}
