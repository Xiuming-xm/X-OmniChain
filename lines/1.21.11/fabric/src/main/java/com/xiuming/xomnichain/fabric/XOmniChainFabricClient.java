package com.xiuming.xomnichain.fabric;

import com.xiuming.xcore.fabric.XCoreConfigScreen;
import com.xiuming.xomnichain.XOmniChain;
import com.xiuming.xomnichain.client.ClientChatLog;
import com.xiuming.xomnichain.client.ClientEvents;
import com.xiuming.xomnichain.client.HudRenderer;
import com.xiuming.xomnichain.client.OutlineRenderer;
import com.xiuming.xomnichain.client.config.XocConfigManager;
import com.xiuming.xomnichain.client.config.XocUiSelfCheck;
import com.xiuming.xomnichain.net.XocNet;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

public final class XOmniChainFabricClient implements ClientModInitializer
{
    @Override
    public void onInitializeClient()
    {
        XocConfigManager.init(FabricLoader.getInstance().getConfigDir());
        XocConfigManager.installScreenFactory(
                (store, parent, titleKey) -> new XCoreConfigScreen(store, parent, titleKey));

        if (XocConfigManager.isAvailable())
        {
            XocUiSelfCheck.install();
        }

        ClientPlayNetworking.registerGlobalReceiver(FabricXocPayload.ID, (payload, context) ->
                context.client().execute(() ->
                        XocNet.dispatch(payload.messageType(), payload.data(), true, null)));

        ClientTickEvents.END_CLIENT_TICK.register(ClientEvents::onClientTick);
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> ClientEvents.onLogin());

        ClientReceiveMessageEvents.GAME.register((message, overlay) -> ClientChatLog.onChat(message));
        ClientReceiveMessageEvents.CHAT.register((message, signedMessage, sender, params, timestamp) ->
                ClientChatLog.onChat(message));

        HudRenderCallback.EVENT.register((graphics, tickCounter) ->
                HudRenderer.onRenderGui(Minecraft.getInstance(), graphics));
        WorldRenderEvents.AFTER_ENTITIES.register(context ->
                OutlineRenderer.onRenderLevel(context.matrices(),
                        Minecraft.getInstance().gameRenderer.getMainCamera().position()));
    }
}
