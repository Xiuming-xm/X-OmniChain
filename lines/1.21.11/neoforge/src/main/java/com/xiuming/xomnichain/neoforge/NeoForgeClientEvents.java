package com.xiuming.xomnichain.neoforge;

import com.xiuming.xomnichain.client.ClientChatLog;
import com.xiuming.xomnichain.client.ClientEvents;
import com.xiuming.xomnichain.client.HudRenderer;
import com.xiuming.xomnichain.client.OutlineRenderer;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;

final class NeoForgeClientEvents
{
    private NeoForgeClientEvents()
    {
    }

    static void register()
    {
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn event) -> ClientEvents.onLogin());
        NeoForge.EVENT_BUS.addListener((InputEvent.MouseScrollingEvent event) ->
        {
            if (ClientEvents.onScroll(Minecraft.getInstance(), event.getScrollDeltaY()))
            {
                event.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) ->
                ClientEvents.onClientTick(Minecraft.getInstance()));

        NeoForge.EVENT_BUS.addListener((ClientChatReceivedEvent.System event) ->
                ClientChatLog.onChat(event.getMessage()));
        NeoForge.EVENT_BUS.addListener((ClientChatReceivedEvent.Player event) ->
                ClientChatLog.onChat(event.getMessage()));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, RenderGuiEvent.Post.class,
                event -> HudRenderer.onRenderGui(Minecraft.getInstance(), event.getGuiGraphics()));

        NeoForge.EVENT_BUS.addListener((RenderLevelStageEvent.AfterTranslucentBlocks event) ->
                OutlineRenderer.onRenderLevel(event.getPoseStack(),
                        Minecraft.getInstance().gameRenderer.getMainCamera().position()));
    }
}
