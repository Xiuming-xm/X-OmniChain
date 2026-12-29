package com.xiuming.xomnichain.forge;

import com.xiuming.xomnichain.client.ClientChatLog;
import com.xiuming.xomnichain.client.ClientEvents;
import com.xiuming.xomnichain.client.HudRenderer;
import com.xiuming.xomnichain.client.OutlineRenderer;
import net.minecraft.client.Minecraft;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;

final class ForgeClientEvents
{
    private ForgeClientEvents()
    {
    }

    static void register()
    {
        IEventBus bus = MinecraftForge.EVENT_BUS;

        bus.addListener((ClientPlayerNetworkEvent.LoggingIn event) -> ClientEvents.onLogin());
        bus.addListener((InputEvent.MouseScrollingEvent event) ->
        {
            if (ClientEvents.onScroll(Minecraft.getInstance(), event.getScrollDelta()))
            {
                event.setCanceled(true);
            }
        });
        bus.addListener((TickEvent.ClientTickEvent event) ->
        {
            if (event.phase == TickEvent.Phase.END)
            {
                ClientEvents.onClientTick(Minecraft.getInstance());
            }
        });
        bus.addListener((ClientChatReceivedEvent event) -> ClientChatLog.onChat(event.getMessage()));
        bus.addListener(EventPriority.LOWEST, false, RenderGuiEvent.Post.class,
                event -> HudRenderer.onRenderGui(Minecraft.getInstance(), event.getGuiGraphics()));
        bus.addListener((RenderLevelStageEvent event) ->
        {
            if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS)
            {
                OutlineRenderer.onRenderLevel(event.getPoseStack(), event.getCamera().getPosition());
            }
        });
    }
}
